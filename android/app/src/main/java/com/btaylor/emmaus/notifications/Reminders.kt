package com.btaylor.emmaus.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.btaylor.emmaus.MainActivity
import com.btaylor.emmaus.R
import com.btaylor.emmaus.data.PlanDefinition
import com.btaylor.emmaus.data.PlanLibrary
import com.btaylor.emmaus.data.UserStore
import com.btaylor.emmaus.ui.planName
import org.json.JSONObject
import java.io.File
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

/** Small public-domain rotation; enough for a daily line without opening the library. */
data class DailyVerse(val reference: String, val text: String)

object DailyVerses {
    private val verses = listOf(
        DailyVerse("John 3:16", "For God so loved the world, that he gave his only begotten Son."),
        DailyVerse("Psalm 23:1", "The LORD is my shepherd; I shall not want."),
        DailyVerse("Psalm 46:10", "Be still, and know that I am God."),
        DailyVerse("Proverbs 3:5", "Trust in the LORD with all thine heart."),
        DailyVerse("Isaiah 40:31", "They that wait upon the LORD shall renew their strength."),
        DailyVerse("Matthew 11:28", "Come unto me, all ye that labour and are heavy laden."),
        DailyVerse("Romans 8:28", "All things work together for good to them that love God."),
        DailyVerse("Philippians 4:6", "Be careful for nothing; but in every thing by prayer."),
        DailyVerse("Joshua 1:9", "Be strong and of a good courage; be not afraid."),
        DailyVerse("Psalm 119:105", "Thy word is a lamp unto my feet, and a light unto my path."),
        DailyVerse("Lamentations 3:23", "Great is thy faithfulness."),
        DailyVerse("Micah 6:8", "To do justly, and to love mercy, and to walk humbly with thy God."),
        DailyVerse("John 14:6", "I am the way, the truth, and the life."),
        DailyVerse("2 Timothy 1:7", "God hath not given us the spirit of fear; but of power, and of love.")
    )

    fun today(): DailyVerse = verses[(LocalDate.now().toEpochDay() % verses.size).toInt()]
}

object Reminders {
    const val CHANNEL = "daily"
    private const val WORK = "emmaus-daily-reminder"

    fun enabled(user: UserStore): Boolean =
        user.boolSetting("reminders", false) || user.boolSetting("verseOfDay", false)

    fun schedule(context: Context) {
        val user = UserStore(context)
        val manager = WorkManager.getInstance(context)
        if (!enabled(user)) {
            manager.cancelUniqueWork(WORK)
            return
        }
        val hour = user.intSetting("reminderHour", 8)
        val minute = user.intSetting("reminderMinute", 0)
        val delay = delayUntil(hour, minute)
        val request = PeriodicWorkRequestBuilder<ReminderWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(delay, TimeUnit.MINUTES)
            .build()
        manager.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    fun delayUntil(hour: Int, minute: Int): Long {
        val now = LocalDateTime.now()
        var next = now.toLocalDate().atTime(hour.coerceIn(0, 23), minute.coerceIn(0, 59))
        if (!next.isAfter(now)) next = next.plusDays(1)
        return maxOf(1, Duration.between(now, next).toMinutes())
    }

    fun notifyNow(context: Context) {
        val snapshot = Snapshot.read(context)
        if (!snapshot.planOn && !snapshot.verseOn) return

        val definition = reminderPlan(snapshot) ?: PlanLibrary.definitions.first()
        val day = minOf(snapshot.completed + 1, definition.days)
        val verse = DailyVerses.today()
        val title = if (snapshot.planOn) {
            context.getString(R.string.reminder_plan_day_title, day, planName(context, definition))
        } else {
            context.getString(R.string.home_verse_for_today)
        }
        val text = when {
            snapshot.verseOn -> context.getString(R.string.reminder_verse_text, verse.reference, verse.text)
            snapshot.completed >= definition.days ->
                context.getString(R.string.reminder_plan_complete)
            else -> context.getString(R.string.reminder_plan_progress, snapshot.completed, definition.days)
        }
        post(context, title, text)
    }

    /** Resolves the stored plan, including a user-built "custom" plan. */
    private fun reminderPlan(snapshot: Snapshot): PlanDefinition? {
        PlanLibrary.definition(snapshot.planId)?.let { return it }
        if (snapshot.planId != PlanLibrary.CUSTOM_PLAN_ID) return null
        val scope = PlanLibrary.parseScope(snapshot.customScope) ?: return null
        if (snapshot.customDays <= 0) return null
        return PlanLibrary.customDefinition(scope, snapshot.customDays)
    }

    /** Reads only what a notification needs, without opening the full user store. */
    private data class Snapshot(
        val planOn: Boolean,
        val verseOn: Boolean,
        val planId: String,
        val completed: Int,
        val customScope: String,
        val customDays: Int
    ) {
        companion object {
            fun read(context: Context): Snapshot {
                val root = runCatching {
                    JSONObject(File(context.filesDir, "user.json").readText())
                }.getOrNull()
                val settings = root?.optJSONObject("settings")
                val planId = settings?.optString("activePlan")?.takeIf { it.isNotBlank() } ?: "bible-year"
                val completed = root?.optJSONObject("planDays")?.keys()
                    ?.asSequence()
                    ?.count { it.startsWith("$planId:") }
                    ?: 0
                return Snapshot(
                    planOn = settings?.optString("reminders") == "1",
                    verseOn = settings?.optString("verseOfDay") == "1",
                    planId = planId,
                    completed = completed,
                    customScope = settings?.optString("customPlan.scope").orEmpty(),
                    customDays = settings?.optString("customPlan.days")?.toIntOrNull() ?: 0
                )
            }
        }
    }

    fun post(context: Context, title: String, text: String) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        createChannel(context)
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
        NotificationManagerCompat.from(context).notify(1001, notification)
    }

    private fun createChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL,
            context.getString(R.string.reminder_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = context.getString(R.string.reminder_channel_description)
        }
        manager.createNotificationChannel(channel)
    }
}

class ReminderWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        runCatching { Reminders.notifyNow(applicationContext) }
        return Result.success()
    }
}
