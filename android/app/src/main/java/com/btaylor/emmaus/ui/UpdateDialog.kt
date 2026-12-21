package com.btaylor.emmaus.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.btaylor.emmaus.AppViewModel
import com.btaylor.emmaus.R

@Composable
fun UpdateDialog(vm: AppViewModel) {
    val update = vm.availableUpdate ?: return
    val c = Emmaus.colors
    val notes = update.notes.trim().take(600)
    AlertDialog(
        onDismissRequest = { if (!vm.updateDownloading) vm.dismissUpdate() },
        containerColor = c.surface,
        title = {
            Text(
                stringResource(R.string.update_available_title, update.version),
                color = c.ink,
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            Column {
                if (notes.isNotBlank()) {
                    Text(notes, color = c.muted, fontSize = 11.sp, lineHeight = 16.sp)
                    Spacer(Modifier.height(10.dp))
                }
                Text(
                    stringResource(R.string.update_cert_note),
                    color = c.muted,
                    fontSize = 9.5.sp,
                    lineHeight = 13.sp
                )
                if (vm.updateDownloading) {
                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = { vm.updateProgress },
                        modifier = Modifier.fillMaxWidth().height(3.dp),
                        color = c.accent,
                        trackColor = c.border
                    )
                    Text(
                        stringResource(R.string.common_percent, (vm.updateProgress * 100).toInt()),
                        color = c.muted,
                        fontSize = 9.5.sp,
                        modifier = Modifier.height(18.dp)
                    )
                }
                vm.updateError?.let { error ->
                    Spacer(Modifier.height(8.dp))
                    Text(error, color = c.red, fontSize = 10.sp)
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !vm.updateDownloading,
                onClick = { vm.installUpdate() }
            ) {
                Text(stringResource(if (vm.updateDownloading) R.string.common_action_downloading else R.string.update_download_install))
            }
        },
        dismissButton = {
            TextButton(
                enabled = !vm.updateDownloading,
                onClick = { vm.dismissUpdate() }
            ) { Text(stringResource(R.string.common_action_later)) }
        }
    )
}
