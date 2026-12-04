package com.btaylor.emmaus.notifications

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class ReminderNotificationTest {

    @get:Rule
    val notifications: GrantPermissionRule =
        GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS)

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun postsTheDailyNotification() {
        val file = File(context.filesDir, "user.json")
        val backup = if (file.exists()) file.readText() else null
        val manager = context.getSystemService(NotificationManager::class.java)
        try {
            file.writeText(
                """{"settings":{"reminders":"1","activePlan":"bible-year"},"planDays":{}}"""
            )
            Reminders.notifyNow(context)
            // Posting is asynchronous; the notification can lag the call by a moment.
            val deadline = System.currentTimeMillis() + 3_000
            while (manager.activeNotifications.none { it.id == 1001 } && System.currentTimeMillis() < deadline) {
                Thread.sleep(100)
            }
            assertTrue(manager.activeNotifications.any { it.id == 1001 })
        } finally {
            manager.cancel(1001)
            if (backup != null) file.writeText(backup) else file.delete()
        }
    }
}
