package com.btaylor.emmaus.data

import android.os.Build
import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/** SyncBackend over the Android user.json store; mutations run on the main thread. */
class AndroidSyncBackend(private val user: UserStore) : SyncBackend {
    private val main = Handler(Looper.getMainLooper())

    private fun <T> onMainThread(fallback: T, block: () -> T): T {
        if (Looper.myLooper() == Looper.getMainLooper()) return block()
        val result = AtomicReference<T>(fallback)
        val latch = CountDownLatch(1)
        main.post {
            try {
                result.set(block())
            } catch (_: Exception) {
                // keep fallback
            } finally {
                latch.countDown()
            }
        }
        latch.await(15, TimeUnit.SECONDS)
        return result.get()
    }

    override fun currentDoc(): JSONObject = onMainThread(SyncDoc.empty()) {
        try {
            SyncDoc.fromUserJson(JSONObject(user.exportJson()))
        } catch (_: Exception) {
            SyncDoc.empty()
        }
    }

    override fun applyDoc(doc: JSONObject): Boolean = onMainThread(false) {
        try {
            user.applySyncJson(SyncDoc.toUserJson(doc).toString())
        } catch (_: Exception) {
            false
        }
    }

    override fun defaultDeviceName(): String =
        Build.MODEL?.takeIf { it.isNotBlank() } ?: "Android device"
}
