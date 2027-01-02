package com.btaylor.emmaus.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.btaylor.emmaus.AppViewModel
import com.btaylor.emmaus.data.MergePlan
import com.btaylor.emmaus.data.NearbySync
import com.btaylor.emmaus.data.SyncDoc
import com.btaylor.emmaus.data.SyncStore
import org.json.JSONObject

@Composable
private fun SyncCard(title: String, subtitle: String? = null, content: @Composable () -> Unit) {
    val c = Emmaus.colors
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(c.surface)
            .border(0.7.dp, c.border, RoundedCornerShape(16.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(title, color = c.accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp)
        if (!subtitle.isNullOrBlank()) {
            Text(subtitle, color = c.muted, fontSize = 12.5.sp, lineHeight = 18.sp)
        }
        content()
    }
}

@Composable
private fun Primary(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    val c = Emmaus.colors
    Button(
        onClick = onClick,
        enabled = enabled,
        colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.background),
        shape = RoundedCornerShape(10.dp)
    ) { Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
}

@Composable
private fun Secondary(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    val c = Emmaus.colors
    OutlinedButton(onClick = onClick, enabled = enabled, shape = RoundedCornerShape(10.dp)) {
        Text(label, color = if (enabled) c.ink else c.muted, fontSize = 13.sp)
    }
}

private fun conflictValue(value: Any?): String = when (value) {
    null, JSONObject.NULL -> "deleted"
    is String -> value
    else -> SyncDoc.canonical(value)
}

private fun conflictTitle(plan: MergePlan, index: Int): String {
    val c = plan.outcome.conflicts[index]
    val ref = when (c.collection) {
        "notes", "highlights", "bookmarks", "noteTags" -> {
            val p = c.key.split("-")
            if (p.size == 3) "verse ${p[0]}:${p[1]}:${p[2]}" else c.key
        }
        "sermons" -> "sermon"
        "sermonNotes" -> "sermon note"
        else -> c.collection.replace(Regex("([a-z])([A-Z])"), "$1 $2").lowercase()
    }
    val path = if (c.path.isEmpty()) "" else " · ${c.path.joinToString(".")}"
    val kind = when (c.kind) {
        "text" -> "text conflict"
        "delete" -> "deleted on one device, edited on the other"
        else -> "changed on both devices"
    }
    return "${index + 1}. $ref$path — $kind"
}

@Composable
private fun MergeDialog(controller: AndroidSyncController) {
    val plan = controller.pendingPlan ?: return
    val c = Emmaus.colors
    var choices by remember(plan) { mutableStateOf(plan.outcome.conflicts.associate { it.id to "local" }) }
    val customTexts = remember(plan) { mutableStateMapOf<String, String>() }
    AlertDialog(
        onDismissRequest = { controller.cancelPending() },
        containerColor = c.surface,
        title = { Text("Merge changes from ${plan.remoteDeviceName}", color = c.ink, fontFamily = ReadingFont, fontSize = 20.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val s = plan.outcome.summary
                Text(
                    "${s.added} added · ${s.changed} changed · ${s.removed} removed on this device" +
                        if (plan.outcome.conflicts.isNotEmpty()) " · ${plan.outcome.conflicts.size} need a decision" else " · no conflicts",
                    color = c.muted, fontSize = 12.5.sp
                )
                for (i in plan.outcome.conflicts.indices) {
                    val conflict = plan.outcome.conflicts[i]
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.surfaceAlt).padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(conflictTitle(plan, i), color = c.ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Column(Modifier.weight(1f)) {
                                Text("YOURS", color = c.muted, fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold)
                                Text(conflictValue(conflict.local).take(600), color = c.ink, fontSize = 12.sp, lineHeight = 17.sp)
                            }
                            Column(Modifier.weight(1f)) {
                                Text("THEIRS", color = c.muted, fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold)
                                Text(conflictValue(conflict.remote).take(600), color = c.ink, fontSize = 12.sp, lineHeight = 17.sp)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                            FilterChipCompat("Keep mine", choices[conflict.id] == "local") { choices = choices + (conflict.id to "local") }
                            FilterChipCompat("Use theirs", choices[conflict.id] == "remote") { choices = choices + (conflict.id to "remote") }
                            if (conflict.kind == "text") {
                                FilterChipCompat("Edit merged text", choices[conflict.id] == "custom") {
                                    if (!customTexts.containsKey(conflict.id)) customTexts[conflict.id] = conflict.local as? String ?: ""
                                    choices = choices + (conflict.id to "custom")
                                }
                            }
                        }
                        if (conflict.kind == "text" && choices[conflict.id] == "custom") {
                            OutlinedTextField(
                                value = customTexts[conflict.id] ?: (conflict.local as? String ?: ""),
                                onValueChange = { customTexts[conflict.id] = it },
                                label = { Text("Merged text") },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Primary("Apply merge") {
                val resolutions = plan.outcome.conflicts.associate { conflict ->
                    val choice = choices[conflict.id] ?: "local"
                    conflict.id to if (choice == "custom") {
                        "custom" to (customTexts[conflict.id] ?: (conflict.local as? String ?: ""))
                    } else {
                        choice to null
                    }
                }
                controller.applyPending(resolutions)
            }
        },
        dismissButton = { TextButton(onClick = { controller.cancelPending() }) { Text("Cancel", color = c.muted) } }
    )
}

@Composable
private fun FilterChipCompat(label: String, active: Boolean, onClick: () -> Unit) {
    val c = Emmaus.colors
    Box(
        Modifier
            .clip(RoundedCornerShape(99.dp))
            .background(if (active) c.accent.copy(alpha = 0.14f) else c.surface)
            .border(0.7.dp, if (active) c.accent else c.border, RoundedCornerShape(99.dp))
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        Text(label, color = if (active) c.accent else c.ink, fontSize = 11.5.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal)
    }
}

@Composable
private fun ConfirmDialog(controller: AndroidSyncController) {
    val session = controller.confirmSession ?: return
    val c = Emmaus.colors
    AlertDialog(
        onDismissRequest = { controller.answerConfirm(false) },
        containerColor = c.surface,
        title = { Text("Sync with ${session.peerName}?", color = c.ink, fontFamily = ReadingFont, fontSize = 20.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Check that the other device shows the same code. This protects the sync from an impostor on the network.", color = c.muted, fontSize = 13.sp)
                Text(
                    session.sas.chunked(3).joinToString(" "),
                    color = c.accent,
                    fontSize = 36.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 3.sp
                )
                Text("Nothing has been sent yet.", color = c.muted, fontSize = 11.5.sp)
            }
        },
        confirmButton = { Primary("Codes match") { controller.answerConfirm(true) } },
        dismissButton = { TextButton(onClick = { controller.answerConfirm(false) }) { Text("Cancel", color = c.muted) } }
    )
}

@Composable
fun SyncScreen(vm: AppViewModel) {
    val c = Emmaus.colors
    val context = LocalContext.current
    val controller = remember { AndroidSyncController(context.applicationContext, vm.user) { vm.refreshFromUserAfterSync() } }
    var deviceName by remember { mutableStateOf(controller.sync.config.deviceName) }
    var inviteInput by remember { mutableStateOf("") }
    var keyInput by remember { mutableStateOf("") }

    val createDoc = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        uri?.let { controller.exportToUri(it) }
    }
    val openDoc = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { controller.importFromUri(it) }
    }
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            } catch (_: Exception) {
                // Some providers do not offer persistable permissions; the folder still works this session.
            }
            controller.setFolderUri(uri)
        }
    }

    DisposableEffect(Unit) {
        controller.startNearby()
        onDispose { controller.stopNearby() }
    }

    Column(
        Modifier.fillMaxSize().background(c.background).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { vm.syncOpen = false }) { Text("← Settings", color = c.accent, fontSize = 14.sp) }
            Spacer(Modifier.weight(1f))
        }
        Text("Sync", color = c.ink, fontFamily = ReadingFont, fontSize = 30.sp, fontWeight = FontWeight.SemiBold)
        Text(
            "Sync your notes, highlights, readings and settings directly between your devices. No account, no server, no telemetry.",
            color = c.muted, fontSize = 14.sp, lineHeight = 20.sp
        )
        if (controller.status.isNotBlank()) Text(controller.status, color = c.accent, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        if (controller.error.isNotBlank()) Text(controller.error, color = c.red, fontSize = 13.sp, fontWeight = FontWeight.Medium)

        SyncCard(
            "Nearby Sync",
            "Both devices open Sync on the same Wi-Fi. Pick the other device, check the 6-digit code on both, and merge. Nothing leaves your local network."
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = deviceName,
                    onValueChange = { deviceName = it.take(60) },
                    label = { Text("This device") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Secondary("Save") { controller.setDeviceName(deviceName) }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChipCompat(if (controller.nearbyOn) "Nearby is on" else "Nearby is off", controller.nearbyOn) {
                    if (controller.nearbyOn) controller.stopNearby() else controller.startNearby()
                }
                Text(if (controller.nearbyOn) "Looking for devices on this Wi-Fi…" else "Nearby is off", color = c.muted, fontSize = 12.sp)
            }
            if (controller.nearbyOn) {
                if (controller.peers.isEmpty()) {
                    Text("Open Sync on your other device too; it will appear here.", color = c.muted, fontSize = 12.5.sp)
                } else {
                    for (peer in controller.peers) {
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.surfaceAlt).padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(peer.name, color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                Text("${peer.host}:${peer.port}", color = c.muted, fontSize = 11.sp)
                            }
                            Primary("Sync", enabled = !controller.busy) { controller.connectToPeer(peer) }
                        }
                    }
                }
                if (controller.nearbyInvite.isNotBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            controller.nearbyInvite,
                            color = c.muted,
                            fontSize = 10.5.sp,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Secondary("Copy invite") { controller.copyToClipboard("Emmaus Sync invite", controller.nearbyInvite) }
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = inviteInput,
                    onValueChange = { inviteInput = it },
                    label = { Text("Paste an invite from another device") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Secondary("Connect", enabled = inviteInput.isNotBlank() && controller.nearbyOn && !controller.busy) {
                    controller.connectInvite(inviteInput)
                    inviteInput = ""
                }
            }
        }

        SyncCard("Paired devices", "Devices you have confirmed can sync again without checking a code.") {
            val paired = controller.sync.config.pairedList()
            if (paired.isEmpty()) {
                Text("No paired devices yet. Pair one above.", color = c.muted, fontSize = 12.5.sp)
            } else {
                for (p in paired) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(p.name, color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Text("Last synced: ${SyncStore.timestampLabel(p.lastSyncAt)}", color = c.muted, fontSize = 11.5.sp)
                        }
                        Secondary("Forget") { controller.forgetPaired(p.deviceId) }
                    }
                }
            }
        }

        SyncCard("Other ways to sync", "Optional and off until you configure them. Nearby Sync stays the default.") {
            Secondary(if (controller.otherOpen) "Hide other ways" else "Show other ways") { controller.otherOpen = !controller.otherOpen }
            if (controller.otherOpen) {
                Text("Encrypted sync file", color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    "Save an encrypted .emmaussync file and send it by AirDrop-equivalent share, email or a drive. The other device imports it and merges. Both devices need the same Sync Key.",
                    color = c.muted, fontSize = 12.5.sp, lineHeight = 18.sp
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Secondary("Export…", enabled = !controller.busy) { createDoc.launch("Emmaus-sync.emmaussync") }
                    Secondary("Import…", enabled = !controller.busy) { openDoc.launch(arrayOf("*/*")) }
                }

                Spacer(Modifier.height(4.dp))
                Text("Sync folder", color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    "Choose a folder in Files, Google Drive, Syncthing or Nextcloud. Emmaus writes only encrypted snapshots there; the provider never sees your notes.",
                    color = c.muted, fontSize = 12.5.sp, lineHeight = 18.sp
                )
                val folder = controller.sync.config.folderPath
                Text(
                    if (folder.isBlank()) "No folder chosen" else folder,
                    color = c.muted, fontSize = 10.5.sp, maxLines = 2, overflow = TextOverflow.Ellipsis
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Secondary("Choose folder…") { folderPicker.launch(null) }
                    if (folder.isNotBlank()) Secondary("Clear") { controller.clearFolder() }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Folder sync enabled", color = c.ink, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    Switch(
                        checked = controller.sync.config.folderEnabled,
                        onCheckedChange = { controller.setFolderEnabled(it) },
                        colors = SwitchDefaults.colors(checkedTrackColor = c.accent)
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Sync automatically when Sync opens", color = c.ink, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    Switch(
                        checked = controller.sync.config.folderAuto,
                        onCheckedChange = { controller.setFolderAuto(it) },
                        colors = SwitchDefaults.colors(checkedTrackColor = c.accent)
                    )
                }
                Secondary(
                    "Sync folder now",
                    enabled = controller.sync.config.folderEnabled && folder.isNotBlank() && !controller.busy
                ) { controller.syncFolder() }

                Spacer(Modifier.height(4.dp))
                Text("Sync Key", color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    "The key encrypts sync files and folder snapshots. Treat it like a password; anyone with it can read synced files.",
                    color = c.muted, fontSize = 12.5.sp, lineHeight = 18.sp
                )
                Text(controller.sync.config.syncKey, color = c.muted, fontSize = 10.5.sp, fontFamily = FontFamily.Monospace, maxLines = 2)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Secondary("Copy key") { controller.copyToClipboard("Emmaus Sync key", controller.sync.config.syncKey) }
                    Secondary("Reset key") {
                        controller.regenerateKey()
                        keyInput = controller.sync.config.syncKey
                    }
                }
                OutlinedTextField(
                    value = keyInput,
                    onValueChange = { keyInput = it },
                    label = { Text("Enter a Sync Key from another device") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Secondary("Use key") { if (controller.applySyncKey(keyInput)) keyInput = "" }
            }
        }
        Text(
            "What syncs: notes, highlights, bookmarks, tags, reading plans and progress, memory practice, reading log, history, milestones, journeys, threads, sermons, sermon notes and all settings. Bible text and translation packs stay downloadable; they are not personal data.",
            color = c.muted, fontSize = 11.5.sp, lineHeight = 17.sp
        )
        Spacer(Modifier.height(24.dp))
    }

    if (controller.confirmSession != null) ConfirmDialog(controller)
    if (controller.pendingPlan != null) MergeDialog(controller)
}
