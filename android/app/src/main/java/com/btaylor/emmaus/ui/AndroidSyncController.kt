package com.btaylor.emmaus.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.DocumentsContract
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.btaylor.emmaus.data.AndroidSyncBackend
import com.btaylor.emmaus.data.MergePlan
import com.btaylor.emmaus.data.NearbySync
import com.btaylor.emmaus.data.SyncCrypto
import com.btaylor.emmaus.data.SyncDoc
import com.btaylor.emmaus.data.SyncStore
import com.btaylor.emmaus.data.UserStore
import org.json.JSONObject
import java.io.File

/**
 * Compose state and background orchestration for the Android Sync screen.
 * All UI-visible fields are updated on the main thread.
 */
class AndroidSyncController(
    private val context: Context,
    user: UserStore,
    private val onSynced: () -> Unit = {}
) {
    val sync = SyncStore(context.filesDir, AndroidSyncBackend(user))
    private val main = Handler(Looper.getMainLooper())
    private val resolver = context.contentResolver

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
    private var nearby: NearbySync? = null

    private val folderStateFile = File(sync.syncDir, "android-folder-state.json")
    private var pendingFolderDocId: String? = null
    private var pendingFolderName: String? = null
    private var pendingFolderModified: Long = 0L

    private fun ui(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else main.post { try { block() } catch (_: Exception) {} }
    }

    private val listener = object : NearbySync.Listener {
        override fun onPeersChanged(peers: List<NearbySync.Peer>) = ui { this@AndroidSyncController.peers = peers }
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
        nearbyInvite = n.invite() ?: ""
        if (sync.config.folderEnabled && sync.config.folderAuto && sync.config.folderPath.startsWith("content://")) {
            syncFolder()
        }
    }

    fun stopNearby() {
        nearby?.stop()
        nearby = null
        nearbyOn = false
        peers = emptyList()
    }

    fun setDeviceName(name: String) = sync.setDeviceName(name)

    fun connectToPeer(peer: NearbySync.Peer) {
        val n = nearby ?: return
        busy = true
        error = ""
        status = "Connecting to ${peer.name}…"
        n.connect(peer.host, peer.port)
    }

    fun connectInvite(text: String) {
        val n = nearby ?: return
        if (text.isBlank()) return
        busy = true
        error = ""
        status = "Connecting…"
        n.connectInvite(text)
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

    fun resolutionsOf(plan: MergePlan): Map<String, Pair<String, String?>> {
        // Only called after conflict choices are converted by the screen.
        return emptyMap()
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
            "nearby" -> session?.applyResolutions(resolutions)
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
                val merged = sync.applyPlan(plan, resolutions)
                var ok = merged != null
                if (ok) {
                    ok = writeFolderOwnSnapshot()
                    markFolderPeerSeen()
                }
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

    // Sync file (SAF)

    private fun writeTextToUri(uri: Uri, text: String): Boolean {
        return try {
            resolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray(Charsets.UTF_8)) } ?: return false
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun readTextFromUri(uri: Uri): String? {
        return try {
            resolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
        } catch (_: Exception) {
            null
        }
    }

    fun exportToUri(uri: Uri) {
        busy = true
        error = ""
        Thread {
            val ok = try {
                val payload = sync.buildPayload()
                val text = SyncCrypto.encryptPayload(sync.syncKeyBytes(), payload)
                writeTextToUri(uri, text)
            } catch (_: Exception) {
                false
            }
            ui {
                busy = false
                if (ok) {
                    sync.config.lastSyncAt = System.currentTimeMillis()
                    sync.save()
                    status = "Encrypted sync file saved"
                } else {
                    error = "Could not write the sync file"
                }
            }
        }.apply { isDaemon = true; start() }
    }

    fun importFromUri(uri: Uri) {
        busy = true
        error = ""
        status = "Reading sync file…"
        Thread {
            val plan = try {
                val text = readTextFromUri(uri)
                val payload = text?.let { SyncCrypto.decryptPayload(sync.syncKeyBytes(), it) }
                if (payload != null && payload.optString("format") == "emmaus-sync-payload") sync.planFromPayload(payload) else null
            } catch (_: Exception) {
                null
            }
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

    // Sync folder (SAF tree URI)

    fun setFolderUri(uri: Uri) {
        sync.config.folderPath = uri.toString()
        sync.config.folderEnabled = true
        sync.save()
    }

    fun clearFolder() {
        sync.config.folderPath = ""
        sync.config.folderEnabled = false
        sync.save()
    }

    fun setFolderEnabled(enabled: Boolean) {
        sync.config.folderEnabled = enabled
        sync.save()
    }

    fun setFolderAuto(auto: Boolean) {
        sync.config.folderAuto = auto
        sync.save()
    }

    private fun treeUri(): Uri? = try {
        Uri.parse(sync.config.folderPath)
    } catch (_: Exception) {
        null
    }

    private data class Child(val docId: String, val name: String, val modified: Long)

    private fun children(tree: Uri): List<Child> {
        val out = ArrayList<Child>()
        return try {
            val parentId = DocumentsContract.getTreeDocumentId(tree)
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentId)
            resolver.query(
                childrenUri,
                arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_LAST_MODIFIED
                ),
                null, null, null
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    val id = cursor.getString(0) ?: continue
                    val name = cursor.getString(1) ?: continue
                    out.add(Child(id, name, cursor.getLong(2)))
                }
            }
            out
        } catch (_: Exception) {
            out
        }
    }

    private fun folderState(): MutableMap<String, Long> {
        val out = LinkedHashMap<String, Long>()
        try {
            if (folderStateFile.isFile) {
                val root = JSONObject(folderStateFile.readText())
                for (k in root.keys()) out[k] = root.optLong(k)
            }
        } catch (_: Exception) {
            // ignore
        }
        return out
    }

    private fun saveFolderState(state: Map<String, Long>) {
        try {
            val root = JSONObject()
            for ((k, v) in state) root.put(k, v)
            folderStateFile.parentFile?.mkdirs()
            folderStateFile.writeText(root.toString())
        } catch (_: Exception) {
            // ignore
        }
    }

    private fun markFolderPeerSeen() {
        val id = pendingFolderDocId ?: return
        val name = pendingFolderName ?: return
        val state = folderState()
        state[name] = pendingFolderModified
        saveFolderState(state)
        pendingFolderDocId = null
        pendingFolderName = null
    }

    private fun writeFolderOwnSnapshot(): Boolean {
        val tree = treeUri() ?: return false
        return try {
            val payload = sync.buildPayload()
            val text = SyncCrypto.encryptPayload(sync.syncKeyBytes(), payload)
            val name = "${sync.config.deviceId}.emmaussync"
            val existing = children(tree).firstOrNull { it.name == name }
            val target = if (existing != null) {
                DocumentsContract.buildDocumentUriUsingTree(tree, existing.docId)
            } else {
                DocumentsContract.createDocument(resolver, tree, "application/octet-stream", name)
                    ?: return false
            }
            writeTextToUri(target, text)
        } catch (_: Exception) {
            false
        }
    }

    fun syncFolder() {
        val tree = treeUri() ?: return
        if (!sync.config.folderEnabled) return
        busy = true
        error = ""
        status = "Checking sync folder…"
        Thread {
            var plan: MergePlan? = null
            try {
                val state = folderState()
                val files = children(tree)
                    .filter { it.name.endsWith(".emmaussync") && it.name != "${sync.config.deviceId}.emmaussync" }
                    .sortedByDescending { it.modified }
                for (f in files) {
                    if (state[f.name] == f.modified) continue
                    val uri = DocumentsContract.buildDocumentUriUsingTree(tree, f.docId)
                    val text = readTextFromUri(uri) ?: continue
                    val payload = SyncCrypto.decryptPayload(sync.syncKeyBytes(), text) ?: continue
                    if (payload.optString("format") != "emmaus-sync-payload") continue
                    val p = sync.planFromPayload(payload)
                    pendingFolderDocId = f.docId
                    pendingFolderName = f.name
                    pendingFolderModified = f.modified
                    plan = p
                    break
                }
                if (plan == null) writeFolderOwnSnapshot()
            } catch (_: Exception) {
                // handled below
            }
            val found = plan
            ui {
                busy = false
                if (found == null) {
                    status = "Sync folder is up to date"
                } else {
                    pendingKind = "folder"
                    pendingSession = null
                    pendingPlan = found
                    status = if (found.outcome.conflicts.isEmpty()) "Ready to merge" else "${found.outcome.conflicts.size} change(s) need your decision"
                }
            }
        }.apply { isDaemon = true; start() }
    }

    fun forgetPaired(deviceId: String) = sync.forgetPaired(deviceId)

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

    fun copyToClipboard(label: String, text: String) {
        try {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText(label, text))
        } catch (_: Exception) {
            // Clipboard unavailable.
        }
    }
}
