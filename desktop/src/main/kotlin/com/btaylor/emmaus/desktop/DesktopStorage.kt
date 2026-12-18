package com.btaylor.emmaus.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class StorageNoticeAction { RETRY, DISMISS_READ_ERROR }

/** The one storage banner to show, matching Android's priority: save error first. */
data class StorageNotice(val message: String, val action: StorageNoticeAction)

object DesktopStorageNotice {
    fun from(readError: String?, saveError: String?): StorageNotice? = when {
        saveError != null -> StorageNotice(saveError, StorageNoticeAction.RETRY)
        readError != null -> StorageNotice(readError, StorageNoticeAction.DISMISS_READ_ERROR)
        else -> null
    }
}

/**
 * App-shell banner for unreadable or unwritable `user.json`. It sits in normal
 * layout flow above every screen, so it never covers headers or dialogs.
 */
@Composable
fun DesktopStorageBanner(store: DesktopUserStore) {
    val notice = DesktopStorageNotice.from(store.readError, store.saveError) ?: return
    val c = Emmaus.colors
    val actionLabel = when (notice.action) {
        StorageNoticeAction.RETRY -> "Retry"
        StorageNoticeAction.DISMISS_READ_ERROR -> "OK"
    }
    val actionDescription = when (notice.action) {
        StorageNoticeAction.RETRY -> "Retry saving notes and settings"
        StorageNoticeAction.DISMISS_READ_ERROR -> "Dismiss storage warning"
    }
    Row(
        Modifier
            .fillMaxWidth()
            .background(c.red.copy(alpha = 0.10f))
            .padding(horizontal = 18.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            notice.message,
            color = c.red,
            fontSize = DesktopType.label,
            lineHeight = 20.sp,
            modifier = Modifier
                .weight(1f)
                .semantics { contentDescription = notice.message }
        )
        Spacer(Modifier.width(12.dp))
        Text(
            actionLabel,
            color = c.background,
            fontSize = DesktopType.label,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .clip(RoundedCornerShape(99.dp))
                .background(c.accent)
                .semantics {
                    role = Role.Button
                    contentDescription = actionDescription
                }
                .clickable(role = Role.Button) {
                    when (notice.action) {
                        StorageNoticeAction.RETRY -> store.retrySave()
                        StorageNoticeAction.DISMISS_READ_ERROR -> store.dismissReadError()
                    }
                }
                .padding(horizontal = 14.dp, vertical = 8.dp)
        )
    }
}
