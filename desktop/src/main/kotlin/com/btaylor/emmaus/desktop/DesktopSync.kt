package com.btaylor.emmaus.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.btaylor.emmaus.data.MergePlan
import com.btaylor.emmaus.data.NearbySync
import com.btaylor.emmaus.data.SyncBackend
import com.btaylor.emmaus.data.SyncDoc
import com.btaylor.emmaus.data.SyncStore
import org.json.JSONObject
import java.awt.FileDialog
import java.awt.Frame
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import javax.swing.JFileChooser
import javax.swing.SwingUtilities

/** SyncBackend over the desktop user.json store; data changes run on the Swing EDT. */
class DesktopSyncBackend(private val store: DesktopUserStore) : SyncBackend {
    private fun <T> onEdt(fallback: T, block: () -> T): T {
        if (SwingUtilities.isEventDispatchThread()) return block()
        val result = AtomicReference<T>(fallback)
        val latch = CountDownLatch(1)
        SwingUtilities.invokeLater {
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

    override fun currentDoc(): JSONObject = onEdt(SyncDoc.empty()) {
        try {
            SyncDoc.fromUserJson(JSONObject(store.exportJson()))
        } catch (_: Exception) {
            SyncDoc.empty()
        }
    }

    override fun applyDoc(doc: JSONObject): Boolean = onEdt(false) {
        try {
            store.applySyncJson(SyncDoc.toUserJson(doc).toString())
        } catch (_: Exception) {
            false
        }
    }

    override fun defaultDeviceName(): String = try {
        val host = java.net.InetAddress.getLocalHost().hostName
        host?.takeIf { it.isNotBlank() } ?: "Desktop"
    } catch (_: Exception) {
        "Desktop"
    }
}

class DesktopSyncController(
    private val userStore: DesktopUserStore,
    val onSynced: () -> Unit = {}
) {
    val sync = SyncStore(userStore.storageFile.absoluteFile.parentFile ?: File("."), DesktopSyncBackend(userStore))

    var peers by mutableStateOf<List<NearbySync.Peer>>(emptyList())
    var status by mutableStateOf("")
    var error by mutableStateOf("")
    var busy by mutableStateOf(false)
    var confirmSession by mutableStateOf<NearbySync.NearbySession?>(null)
    var pendingPlan by mutableStateOf<MergePlan?>(null)
    var pendingKind by mutableStateOf("")
    private var pendingSession: NearbySync.NearbySession? = null
    var nearbyInvite by mutableStateOf("")
    var nearbyOn by mutableStateOf(false)
    var otherOpen by mutableStateOf(false)
    var exportResult by mutableStateOf("")
    private var nearby: NearbySync? = null

    private fun ui(block: () -> Unit) {
        SwingUtilities.invokeLater {
            try { block() } catch (_: Exception) {}
        }
    }

    private val listener = object : NearbySync.Listener {
        override fun onPeersChanged(peers: List<NearbySync.Peer>) = ui { this@DesktopSyncController.peers = peers }
        override fun onConfirm(session: NearbySync.NearbySession) = ui {
            error = ""
            confirmSession = session
        }
        override fun onPlanReady(session: NearbySync.NearbySession, plan: MergePlan) = ui {
            pendingSession = session
            pendingPlan = plan
            pendingKind = "nearby"
            busy = false
            status = if (plan.outcome.conflicts.isEmpty()) "Ready to merge" else "${plan.outcome.conflicts.size} change(s) need your decision"
        }
        override fun onCompleted(message: String) = ui {
            busy = false
            pendingPlan = null
            pendingSession = null
            confirmSession = null
            status = message
            error = ""
            exportResult = message
            onSynced()
        }
        override fun onFailed(message: String) = ui {
            busy = false
            pendingPlan = null
            pendingSession = null
            confirmSession = null
            error = message
        }
        override fun onProgress(message: String) = ui { status = message }
    }

    fun startNearby() {
        if (nearby != null) return
        val n = NearbySync(sync, listener)
        nearby = n
        n.start()
        nearbyOn = n.serverPort > 0
        refreshInvite()
        if (sync.config.folderEnabled && sync.config.folderAuto) syncFolder()
    }

    fun stopNearby() {
        nearby?.stop()
        nearby = null
        nearbyOn = false
        peers = emptyList()
    }

    private fun refreshInvite() {
        nearbyInvite = nearby?.invite() ?: ""
    }

    fun setDeviceName(name: String) {
        sync.setDeviceName(name)
    }

    fun connectToPeer(peer: NearbySync.Peer) {
        val n = nearby ?: return
        busy = true
        error = ""
        status = "Connecting to ${peer.name}…"
        n.connect(peer.host, peer.port)
    }

    fun connectInvite(text: String) {
        val n = nearby ?: return
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        busy = true
        error = ""
        status = "Connecting…"
        n.connectInvite(trimmed)
    }

    fun answerConfirm(match: Boolean) {
        val s = confirmSession ?: return
        confirmSession = null
        if (match) {
            busy = true
            status = "Confirming with ${s.peerName}…"
            s.confirm()
        } else {
            busy = false
            status = "Sync cancelled"
            s.cancel()
        }
    }

    fun applyPending(resolutions: Map<String, Pair<String, String?>>) {
        val plan = pendingPlan ?: return
        val kind = pendingKind
        val session = pendingSession
        pendingPlan = null
        pendingSession = null
        busy = true
        error = ""
        status = "Merging…"
        when (kind) {
            "nearby" -> {
                session?.applyResolutions(resolutions)
            }
            "file" -> Thread {
                val merged = sync.applyPlan(plan, resolutions)
                ui {
                    busy = false
                    if (merged != null) {
                        status = "Merged from sync file"
                        onSynced()
                    } else {
                        error = "Could not save the merged data"
                    }
                }
            }.apply { isDaemon = true; start() }
            "folder" -> Thread {
                val ok = sync.applyFolderPlan(plan, resolutions)
                ui {
                    busy = false
                    if (ok) {
                        status = "Synced from folder"
                        onSynced()
                    } else {
                        error = "Could not save the merged data"
                    }
                }
            }.apply { isDaemon = true; start() }
        }
    }

    fun cancelPending() {
        val kind = pendingKind
        val session = pendingSession
        pendingPlan = null
        pendingSession = null
        if (kind == "nearby") session?.cancel()
        busy = false
        status = "Sync cancelled"
    }

    fun exportFile(owner: Frame?) {
        val dialog = FileDialog(owner, "Export encrypted sync file", FileDialog.SAVE)
        val stamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        dialog.file = "Emmaus-sync-$stamp.emmaussync"
        dialog.setFilenameFilter { _, name -> name.endsWith(".emmaussync") }
        dialog.isVisible = true
        val dir = dialog.directory ?: return
        var name = dialog.file ?: return
        if (!name.endsWith(".emmaussync")) name += ".emmaussync"
        val dest = File(dir, name)
        busy = true
        error = ""
        Thread {
            val ok = sync.exportSyncFile(dest)
            ui {
                busy = false
                if (ok) {
                    status = "Encrypted sync file written to ${dest.absolutePath}"
                    exportResult = dest.absolutePath
                } else {
                    error = "Could not write ${dest.name}"
                }
            }
        }.apply { isDaemon = true; start() }
    }

    fun importFile(owner: Frame?) {
        val dialog = FileDialog(owner, "Import encrypted sync file", FileDialog.LOAD)
        dialog.setFilenameFilter { _, name -> name.endsWith(".emmaussync") }
        dialog.isVisible = true
        val dir = dialog.directory ?: return
        val name = dialog.file ?: return
        val file = File(dir, name)
        busy = true
        error = ""
        status = "Reading ${file.name}…"
        Thread {
            val plan = sync.planFromSyncFile(file)
            ui {
                busy = false
                if (plan == null) {
                    error = "That file is not an Emmaus sync file for this sync key"
                    status = ""
                } else {
                    pendingKind = "file"
                    pendingSession = null
                    pendingPlan = plan
                    status = if (plan.outcome.conflicts.isEmpty()) "Ready to merge" else "${plan.outcome.conflicts.size} change(s) need your decision"
                }
            }
        }.apply { isDaemon = true; start() }
    }

    fun setFolder(path: String) {
        sync.config.folderPath = path.trim()
        sync.save()
    }

    fun chooseFolder() {
        try {
            val chooser = JFileChooser()
            chooser.fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
            chooser.dialogTitle = "Choose a sync folder (iCloud Drive, Drive, Syncthing…)"
            if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
                setFolder(chooser.selectedFile.absolutePath)
            }
        } catch (_: Exception) {
            error = "Could not open the folder chooser"
        }
    }

    fun setFolderEnabled(enabled: Boolean) {
        sync.config.folderEnabled = enabled
        sync.save()
    }

    fun setFolderAuto(auto: Boolean) {
        sync.config.folderAuto = auto
        sync.save()
    }

    fun syncFolder() {
        if (!sync.config.folderEnabled || sync.config.folderPath.isBlank()) return
        busy = true
        error = ""
        status = "Checking sync folder…"
        Thread {
            val plan = sync.planFromFolder()
            if (plan == null) {
                sync.writeFolderSnapshot()
                ui {
                    busy = false
                    status = "Sync folder is up to date"
                }
            } else {
                ui {
                    busy = false
                    pendingKind = "folder"
                    pendingSession = null
                    pendingPlan = plan
                    status = if (plan.outcome.conflicts.isEmpty()) "Ready to merge" else "${plan.outcome.conflicts.size} change(s) need your decision"
                }
            }
        }.apply { isDaemon = true; start() }
    }

    fun forgetPaired(deviceId: String) {
        sync.forgetPaired(deviceId)
    }

    fun applySyncKey(text: String): Boolean {
        val ok = sync.setSyncKey(text)
        if (ok) {
            status = "Sync key saved"
            error = ""
        } else {
            error = "That is not a valid Emmaus sync key"
        }
        return ok
    }

    fun regenerateKey() {
        sync.regenerateSyncKey()
        status = "New sync key created — other devices must re-enter it"
    }

    fun copyToClipboard(text: String) {
        try {
            Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(text), null)
        } catch (_: Exception) {
            // Clipboard may be unavailable in a headless session.
        }
    }
}

@Composable
private fun SyncButton(label: String, primary: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val c = Emmaus.colors
    val bg = if (primary) c.accent else c.surface
    val fg = if (primary) c.background else c.ink
    Box(
        Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (enabled) bg else bg.copy(alpha = 0.45f))
            .border(0.7.dp, if (primary) bg else c.border, RoundedCornerShape(10.dp))
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = fg.copy(alpha = if (enabled) 1f else 0.55f), fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun SyncChip(label: String, active: Boolean, onClick: () -> Unit) {
    val c = Emmaus.colors
    Box(
        Modifier
            .clip(RoundedCornerShape(99.dp))
            .background(if (active) c.accent.copy(alpha = 0.14f) else c.surface)
            .border(0.7.dp, if (active) c.accent else c.border, RoundedCornerShape(99.dp))
            .clickable { onClick() }
            .padding(horizontal = 11.dp, vertical = 5.dp)
    ) {
        Text(label, color = if (active) c.accent else c.ink, fontSize = 12.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal)
    }
}

private fun conflictValue(value: Any?): String {
    return when (value) {
        null, JSONObject.NULL -> "deleted"
        is String -> value
        else -> SyncDoc.canonical(value)
    }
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
    val kind = when (c.kind) { "text" -> "text conflict"; "delete" -> "deleted on one device, edited on the other"; else -> "changed on both devices" }
    return "${index + 1}. $ref$path — $kind"
}

@Composable
private fun MergePlanDialog(controller: DesktopSyncController) {
    val plan = controller.pendingPlan ?: return
    val c = Emmaus.colors
    var choices by remember(plan) { mutableStateOf(plan.outcome.conflicts.associate { it.id to "local" }) }
    val customTexts = remember(plan) { mutableStateMapOf<String, String>() }
    Dialog(onDismissRequest = { controller.cancelPending() }) {
        Column(
            Modifier
                .widthIn(max = 760.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(c.surface)
                .border(0.7.dp, c.border, RoundedCornerShape(16.dp))
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Merge changes from ${plan.remoteDeviceName}", color = c.ink, fontSize = 22.sp, fontFamily = ReadingFont, fontWeight = FontWeight.SemiBold)
            val s = plan.outcome.summary
            Text(
                "${s.added} added · ${s.changed} changed · ${s.removed} removed on this device" +
                    if (plan.outcome.conflicts.isNotEmpty()) " · ${plan.outcome.conflicts.size} need a decision" else " · no conflicts",
                color = c.muted, fontSize = 13.sp
            )
            Column(
                Modifier.weight(1f, fill = false).heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                for (i in plan.outcome.conflicts.indices) {
                    val conflict = plan.outcome.conflicts[i]
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.surfaceAlt).padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(conflictTitle(plan, i), color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Column(Modifier.weight(1f)) {
                                Text("YOURS", color = c.muted, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                                Text(conflictValue(conflict.local).take(900), color = c.ink, fontSize = 12.5.sp, lineHeight = 18.sp)
                            }
                            Column(Modifier.weight(1f)) {
                                Text("THEIRS", color = c.muted, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                                Text(conflictValue(conflict.remote).take(900), color = c.ink, fontSize = 12.5.sp, lineHeight = 18.sp)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            SyncChip("Keep mine", choices[conflict.id] == "local") { choices = choices + (conflict.id to "local") }
                            SyncChip("Use theirs", choices[conflict.id] == "remote") { choices = choices + (conflict.id to "remote") }
                            if (conflict.kind == "text") {
                                SyncChip("Edit merged text", choices[conflict.id] == "custom") {
                                    if (!customTexts.containsKey(conflict.id)) {
                                        customTexts[conflict.id] = conflict.local as? String ?: ""
                                    }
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
                            if (conflict.preview != null) {
                                Text("Your text and their text around the overlapping lines; edit freely.", color = c.muted, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.weight(1f))
                SyncButton("Cancel") { controller.cancelPending() }
                SyncButton("Apply merge", primary = true) {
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
            }
        }
    }
}

@Composable
private fun ConfirmDialog(controller: DesktopSyncController) {
    val session = controller.confirmSession ?: return
    val c = Emmaus.colors
    Dialog(onDismissRequest = { controller.answerConfirm(false) }) {
        Column(
            Modifier.widthIn(max = 420.dp).clip(RoundedCornerShape(16.dp)).background(c.surface).border(0.7.dp, c.border, RoundedCornerShape(16.dp)).padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Sync with ${session.peerName}?", color = c.ink, fontSize = 22.sp, fontFamily = ReadingFont, fontWeight = FontWeight.SemiBold)
            Text("Check that the other device shows the same code. This protects the sync from an impostor on the network.", color = c.muted, fontSize = 13.sp)
            Text(
                session.sas.chunked(3).joinToString(" "),
                color = c.accent,
                fontSize = 40.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 4.sp,
                modifier = Modifier.padding(vertical = 6.dp)
            )
            Text("Both devices must show this code. Nothing has been sent yet.", color = c.muted, fontSize = 12.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SyncButton("Cancel") { controller.answerConfirm(false) }
                SyncButton("Codes match", primary = true) { controller.answerConfirm(true) }
            }
        }
    }
}

@Composable
fun DesktopSyncScreen(
    store: DesktopUserStore,
    onOpenSettings: () -> Unit,
    onImported: () -> Unit
) {
    val c = Emmaus.colors
    val controller = remember { DesktopSyncController(store, onImported) }
    var deviceName by remember { mutableStateOf(controller.sync.config.deviceName) }
    var inviteInput by remember { mutableStateOf("") }
    var keyInput by remember { mutableStateOf("") }

    DisposableEffect(Unit) {
        controller.startNearby()
        onDispose { controller.stopNearby() }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 40.dp, vertical = 30.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Sync", color = c.ink, fontFamily = ReadingFont, fontSize = 32.sp, fontWeight = FontWeight.SemiBold)
                Text("Sync your notes, highlights, readings and settings directly between your devices. No account, no server, no telemetry.", color = c.muted, fontSize = 14.5.sp)
            }
            SyncButton("Settings") { onOpenSettings() }
        }

        if (controller.status.isNotBlank()) {
            Text(controller.status, color = c.accent, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
        if (controller.error.isNotBlank()) {
            Text(controller.error, color = c.red, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }

        // Nearby Sync — default
        SettingsCard(
            "Nearby Sync",
            "Both devices open Sync on the same Wi-Fi. Pick the other device, check the 6-digit code on both, and merge. Nothing leaves your local network."
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("This device is called", color = c.muted, fontSize = 12.sp)
                OutlinedTextField(
                    value = deviceName,
                    onValueChange = { deviceName = it.take(60) },
                    singleLine = true,
                    modifier = Modifier.width(240.dp)
                )
                SyncButton("Save name") { controller.setDeviceName(deviceName) }
                Spacer(Modifier.weight(1f))
                SyncChip(if (controller.nearbyOn) "Nearby is on" else "Nearby is off", controller.nearbyOn) {
                    if (controller.nearbyOn) controller.stopNearby() else controller.startNearby()
                }
            }
            if (controller.nearbyOn) {
                Text("Devices on this network", color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                if (controller.peers.isEmpty()) {
                    Text("Looking for other Emmaus devices… open Sync on your other device too.", color = c.muted, fontSize = 13.sp)
                } else {
                    for (peer in controller.peers) {
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.surfaceAlt).padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(peer.name, color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                Text("${peer.host}:${peer.port}", color = c.muted, fontSize = 11.5.sp)
                            }
                            SyncButton("Sync with ${peer.name}", primary = true, enabled = !controller.busy) {
                                controller.connectToPeer(peer)
                            }
                        }
                    }
                }
                if (controller.nearbyInvite.isNotBlank()) {
                    Text("Or share an invite (for networks that block device discovery)", color = c.ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(controller.nearbyInvite, color = c.muted, fontSize = 11.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.weight(1f))
                        SyncButton("Copy invite") { controller.copyToClipboard(controller.nearbyInvite) }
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
                SyncButton("Connect", enabled = inviteInput.isNotBlank() && controller.nearbyOn && !controller.busy) {
                    controller.connectInvite(inviteInput)
                    inviteInput = ""
                }
            }
        }

        // Paired devices
        SettingsCard("Paired devices", "Devices you have confirmed before can sync again without checking a code.") {
            val paired = controller.sync.config.pairedList()
            if (paired.isEmpty()) {
                Text("No paired devices yet. Pair one above.", color = c.muted, fontSize = 13.sp)
            } else {
                for (p in paired) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(p.name, color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Text("Last synced: ${SyncStore.timestampLabel(p.lastSyncAt)}", color = c.muted, fontSize = 12.sp)
                        }
                        SyncButton("Forget") { controller.forgetPaired(p.deviceId) }
                    }
                }
            }
        }

        // Other ways — opt-in, user configured
        SettingsCard("Other ways to sync", "Optional and off until you configure them. Nearby Sync stays the default.") {
            SyncButton(if (controller.otherOpen) "Hide other ways" else "Show other ways") { controller.otherOpen = !controller.otherOpen }
            if (controller.otherOpen) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Encrypted sync file", color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text("Send an encrypted file with AirDrop, Quick Share, email or a drive. The other device imports it and merges. You need the same Sync Key on both devices.", color = c.muted, fontSize = 13.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SyncButton("Export sync file…", enabled = !controller.busy) { controller.exportFile(null) }
                        SyncButton("Import sync file…", enabled = !controller.busy) { controller.importFile(null) }
                    }
                    if (controller.exportResult.isNotBlank()) {
                        Text("Last export: ${controller.exportResult}", color = c.muted, fontSize = 11.5.sp)
                    }

                    Text("Sync folder", color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text("Point both devices at the same folder in iCloud Drive, Google Drive, Syncthing or Nextcloud. Emmaus writes only encrypted snapshots there; the folder provider never sees your notes.", color = c.muted, fontSize = 13.sp)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = controller.sync.config.folderPath,
                            onValueChange = { controller.setFolder(it) },
                            label = { Text("Sync folder path") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        SyncButton("Choose…") { controller.chooseFolder() }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SyncChip("Folder sync enabled", controller.sync.config.folderEnabled) {
                            controller.setFolderEnabled(!controller.sync.config.folderEnabled)
                        }
                        SyncChip("Sync automatically when Sync opens", controller.sync.config.folderAuto) {
                            controller.setFolderAuto(!controller.sync.config.folderAuto)
                        }
                        SyncButton("Sync folder now", enabled = controller.sync.config.folderEnabled && controller.sync.config.folderPath.isNotBlank() && !controller.busy) {
                            controller.syncFolder()
                        }
                    }

                    Text("Sync Key", color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text("The key encrypts sync files and folder snapshots. Treat it like a password; anyone with it can read synced files.", color = c.muted, fontSize = 13.sp)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(controller.sync.config.syncKey, color = c.muted, fontSize = 11.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.weight(1f))
                        SyncButton("Copy key") { controller.copyToClipboard(controller.sync.config.syncKey) }
                        SyncButton("Reset key") {
                            controller.regenerateKey()
                            keyInput = controller.sync.config.syncKey
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = keyInput,
                            onValueChange = { keyInput = it },
                            label = { Text("Enter a Sync Key from another device") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        SyncButton("Use key") {
                            if (controller.applySyncKey(keyInput)) keyInput = ""
                        }
                    }
                }
            }
        }

        Text("What syncs: notes, highlights, bookmarks, tags, reading plans and progress, memory practice, reading log, history, milestones, journeys, threads, sermons, sermon notes and all settings. Bible text and translation packs stay downloadable; they are not personal data.", color = c.muted, fontSize = 12.sp)
    }

    if (controller.confirmSession != null) ConfirmDialog(controller)
    if (controller.pendingPlan != null) MergePlanDialog(controller)
}
