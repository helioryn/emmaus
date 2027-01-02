package com.btaylor.emmaus.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** What Sync needs from the app's personal-data store. */
interface SyncBackend {
    /** Current personal data as a Sync document. */
    fun currentDoc(): JSONObject
    /** Replace personal data with [doc]. Must persist before returning true. */
    fun applyDoc(doc: JSONObject): Boolean
    fun defaultDeviceName(): String
}

data class PairedDevice(
    val deviceId: String,
    val name: String,
    val publicKey: String,
    val lastSyncAt: Long = 0L
)

/** Encrypted snapshot history enabling diff-based three-way merges. */
class SnapshotStore(private val syncDir: File) {
    private val dir = File(syncDir, "snapshots")
    private val historyFile = File(syncDir, "history.json")
    private val maxSnapshots = 200

    private data class Entry(val id: String, val createdAt: Long)

    private fun loadHistory(): MutableList<Entry> {
        val out = ArrayList<Entry>()
        if (!historyFile.isFile) return out
        try {
            val arr = JSONArray(historyFile.readText())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("id")
                if (id.isNotBlank()) out.add(Entry(id, o.optLong("createdAt")))
            }
        } catch (_: Exception) {
            // A damaged local history is treated as empty; data sync still works from scratch.
        }
        return out
    }

    private fun saveHistory(entries: List<Entry>) {
        val arr = JSONArray()
        for (e in entries) arr.put(JSONObject().put("id", e.id).put("createdAt", e.createdAt))
        SyncStore.atomicWrite(historyFile, arr.toString())
    }

    private fun fileFor(id: String): File = File(dir, id.replace(Regex("[^A-Za-z0-9_-]"), "_") + ".json.gz")

    @Synchronized
    fun ids(): List<String> = loadHistory().map { it.id }

    @Synchronized
    fun record(doc: JSONObject, id: String? = null): String {
        val actualId = id ?: SyncDoc.hash(doc)
        recordWithId(doc, actualId)
        return actualId
    }

    @Synchronized
    fun recordWithId(doc: JSONObject, id: String) {
        if (id.isBlank()) return
        dir.mkdirs()
        val target = fileFor(id)
        if (!target.isFile) {
            val gz = SyncCrypto.gzip(SyncDoc.canonical(doc).toByteArray(Charsets.UTF_8))
            target.writeBytes(gz)
        }
        val entries = loadHistory()
        val existing = entries.firstOrNull { it.id == id }
        val created = existing?.createdAt ?: System.currentTimeMillis()
        entries.removeAll { it.id == id }
        entries.add(0, Entry(id, created))
        if (entries.size > maxSnapshots) {
            val dropped = entries.drop(maxSnapshots)
            for (d in dropped) fileFor(d.id).delete()
        }
        saveHistory(entries.take(maxSnapshots))
    }

    @Synchronized
    fun load(id: String): JSONObject? {
        val file = fileFor(id)
        if (!file.isFile) return null
        return try {
            val raw = SyncCrypto.gunzip(file.readBytes()) ?: return null
            JSONObject(String(raw, Charsets.UTF_8))
        } catch (_: Exception) {
            null
        }
    }

    @Synchronized
    fun latestCommon(remoteIds: Collection<String>): String? {
        val wanted = remoteIds.toSet()
        for (e in loadHistory()) {
            if (e.id in wanted && fileFor(e.id).isFile) return e.id
        }
        return null
    }

    @Synchronized
    fun baseFor(remoteIds: Collection<String>): JSONObject {
        val id = latestCommon(remoteIds)
        val doc = id?.let { load(it) }
        return doc ?: SyncDoc.empty()
    }
}

data class MergePlan(
    val local: JSONObject,
    val base: JSONObject,
    val remote: JSONObject,
    val outcome: SyncDoc.Outcome,
    val remoteDeviceId: String,
    val remoteDeviceName: String,
    val remoteSnapshotId: String,
    val remoteSnapshotIds: List<String>
) {
    fun resolved(resolutions: Map<String, Pair<String, String?>>): JSONObject =
        SyncDoc.applyResolutions(outcome.doc, outcome.conflicts, resolutions)
}

class SyncConfig(
    var deviceId: String,
    var deviceName: String,
    var syncKey: String,
    val paired: MutableList<PairedDevice>
) {
    var folderPath: String = ""
    var folderEnabled: Boolean = false
    var folderAuto: Boolean = false
    var lastSyncAt: Long = 0L

    fun pairedList(): List<PairedDevice> = paired.toList()

    fun toJson(): JSONObject {
        val arr = JSONArray()
        for (p in paired) arr.put(JSONObject()
            .put("deviceId", p.deviceId).put("name", p.name)
            .put("publicKey", p.publicKey).put("lastSyncAt", p.lastSyncAt))
        return JSONObject()
            .put("deviceId", deviceId)
            .put("deviceName", deviceName)
            .put("syncKey", syncKey)
            .put("paired", arr)
            .put("folderPath", folderPath)
            .put("folderEnabled", folderEnabled)
            .put("folderAuto", folderAuto)
            .put("lastSyncAt", lastSyncAt)
    }

    companion object {
        fun fromJson(o: JSONObject, fallbackName: String): SyncConfig {
            val id = o.optString("deviceId").takeIf { it.isNotBlank() }
                ?: java.util.UUID.randomUUID().toString()
            val name = o.optString("deviceName").takeIf { it.isNotBlank() } ?: fallbackName.ifBlank { "Device" }
            val key = o.optString("syncKey").takeIf { it.isNotBlank() } ?: SyncCrypto.encodeSyncKey(SyncCrypto.newSyncKey())
            val paired = ArrayList<PairedDevice>()
            o.optJSONArray("paired")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val p = arr.optJSONObject(i) ?: continue
                    val pid = p.optString("deviceId").takeIf { it.isNotBlank() } ?: continue
                    paired.add(PairedDevice(pid, p.optString("name"), p.optString("publicKey"), p.optLong("lastSyncAt")))
                }
            }
            val c = SyncConfig(id, name, key, paired)
            c.folderPath = o.optString("folderPath")
            c.folderEnabled = o.optBoolean("folderEnabled", false)
            c.folderAuto = o.optBoolean("folderAuto", false)
            c.lastSyncAt = o.optLong("lastSyncAt")
            return c
        }
    }
}

/**
 * Shared sync state for Android and the Compose desktop app: identity, sync
 * key, paired devices, snapshot history, encrypted sync files/folders and
 * merge plans. Nearby transport lives in [NearbySync].
 */
class SyncStore(val rootDir: File, val backend: SyncBackend) {
    val syncDir = File(rootDir, "sync")
    val snapshots = SnapshotStore(syncDir)
    private val configFile = File(syncDir, "config.json")
    private val identityFile = File(syncDir, "identity.json")
    val identity: SyncCrypto.Identity by lazy {
        try {
            if (identityFile.isFile) {
                val root = JSONObject(identityFile.readText())
                val priv = root.optString("privateKey")
                val pub = root.optString("publicKey")
                if (priv.isNotBlank() && pub.isNotBlank()) {
                    SyncCrypto.Identity(priv, pub)
                } else {
                    createIdentity()
                }
            } else {
                createIdentity()
            }
        } catch (_: Exception) {
            createIdentity()
        }
    }
    val config: SyncConfig

    init {
        syncDir.mkdirs()
        val defaultName = try { backend.defaultDeviceName() } catch (_: Exception) { "Device" }
        config = if (configFile.isFile) {
            try {
                SyncConfig.fromJson(JSONObject(configFile.readText()), defaultName)
            } catch (_: Exception) {
                SyncConfig.fromJson(JSONObject(), defaultName)
            }
        } else {
            SyncConfig.fromJson(JSONObject(), defaultName)
        }
        save()
    }

    private fun createIdentity(): SyncCrypto.Identity {
        val id = SyncCrypto.newIdentity()
        syncDir.mkdirs()
        atomicWrite(identityFile, JSONObject().put("privateKey", id.privateKey).put("publicKey", id.publicKey).toString(2))
        try {
            java.nio.file.Files.setPosixFilePermissions(identityFile.toPath(), java.nio.file.attribute.PosixFilePermissions.fromString("rw-------"))
        } catch (_: Exception) {
            // Non-POSIX filesystem: local app storage permissions still apply.
        }
        return id
    }

    @Synchronized
    fun save() {
        syncDir.mkdirs()
        atomicWrite(configFile, config.toJson().toString(2))
    }

    fun syncKeyBytes(): ByteArray =
        SyncCrypto.decodeSyncKey(config.syncKey) ?: SyncCrypto.newSyncKey().also {
            config.syncKey = SyncCrypto.encodeSyncKey(it)
            save()
        }

    fun setSyncKey(raw: String): Boolean {
        val key = SyncCrypto.parseSyncKeyQr(raw) ?: return false
        config.syncKey = SyncCrypto.encodeSyncKey(key)
        save()
        return true
    }

    fun setSyncKeyBytes(key: ByteArray) {
        config.syncKey = SyncCrypto.encodeSyncKey(key)
        save()
    }

    fun regenerateSyncKey() {
        config.syncKey = SyncCrypto.encodeSyncKey(SyncCrypto.newSyncKey())
        config.paired.clear()
        save()
    }

    fun setDeviceName(name: String) {
        val clean = name.trim().take(60)
        if (clean.isNotEmpty()) {
            config.deviceName = clean
            save()
        }
    }

    fun rememberPaired(deviceId: String, name: String, publicKey: String, at: Long = System.currentTimeMillis()) {
        if (deviceId.isBlank() || deviceId == config.deviceId) return
        config.paired.removeAll { it.deviceId == deviceId }
        config.paired.add(PairedDevice(deviceId, name, publicKey, at))
        save()
    }

    fun forgetPaired(deviceId: String) {
        config.paired.removeAll { it.deviceId == deviceId }
        save()
    }

    fun isTrusted(deviceId: String, publicKey: String): Boolean =
        config.paired.any { it.deviceId == deviceId && it.publicKey == publicKey }

    fun currentDoc(): JSONObject = backend.currentDoc()

    /** Records the current data as a snapshot and returns the outgoing payload. */
    @Synchronized
    fun buildPayload(): JSONObject {
        val doc = currentDoc()
        val snapshotId = snapshots.record(doc)
        val ids = JSONArray()
        for (id in snapshots.ids()) ids.put(id)
        return JSONObject()
            .put("format", "emmaus-sync-payload")
            .put("version", 1)
            .put("deviceId", config.deviceId)
            .put("deviceName", config.deviceName)
            .put("currentSnapshotId", snapshotId)
            .put("snapshotIds", ids)
            .put("doc", doc)
    }

    private fun snapshotIdsOf(payload: JSONObject): List<String> {
        val out = ArrayList<String>()
        val arr = payload.optJSONArray("snapshotIds") ?: return out
        for (i in 0 until arr.length()) {
            val id = arr.optString(i)
            if (id.isNotBlank()) out.add(id)
        }
        return out
    }

    private fun mergeWithRemote(working: JSONObject, payload: JSONObject, baseOverride: JSONObject? = null): MergePlan {
        val remoteDoc = payload.optJSONObject("doc") ?: SyncDoc.empty()
        val remoteIds = snapshotIdsOf(payload)
        val base = baseOverride ?: snapshots.baseFor(remoteIds)
        val outcome = SyncDoc.merge(base, working, remoteDoc)
        return MergePlan(
            local = working,
            base = base,
            remote = remoteDoc,
            outcome = outcome,
            remoteDeviceId = payload.optString("deviceId"),
            remoteDeviceName = payload.optString("deviceName").ifBlank { "Device" },
            remoteSnapshotId = payload.optString("currentSnapshotId"),
            remoteSnapshotIds = remoteIds
        )
    }

    @Synchronized
    fun planFromPayload(payload: JSONObject): MergePlan {
        // Make sure the local current state is in history before comparing.
        snapshots.record(currentDoc())
        return mergeWithRemote(currentDoc(), payload)
    }

    /** Applies resolved conflicts, stores both snapshots and records the paired device. */
    @Synchronized
    fun applyPlan(plan: MergePlan, resolutions: Map<String, Pair<String, String?>> = emptyMap()): JSONObject? {
        val merged = plan.resolved(resolutions)
        if (!backend.applyDoc(merged)) return null
        if (plan.remoteSnapshotId.isNotBlank()) {
            snapshots.recordWithId(plan.remote, plan.remoteSnapshotId)
        }
        snapshots.record(merged)
        if (plan.remoteDeviceId.isNotBlank() && plan.remoteDeviceId != config.deviceId) {
            val known = config.paired.firstOrNull { it.deviceId == plan.remoteDeviceId }
            if (known != null) {
                config.paired.removeAll { it.deviceId == plan.remoteDeviceId }
                config.paired.add(known.copy(name = plan.remoteDeviceName, lastSyncAt = System.currentTimeMillis()))
                save()
            }
        }
        config.lastSyncAt = System.currentTimeMillis()
        save()
        return merged
    }

    /** Applies a merged document pushed by a peer (server side of Nearby sync). */
    @Synchronized
    fun applyMergedDoc(merged: JSONObject, peerId: String, peerName: String, peerPublicKey: String, mergedSnapshotId: String): Boolean {
        if (!backend.applyDoc(merged)) return false
        val id = mergedSnapshotId.ifBlank { SyncDoc.hash(merged) }
        snapshots.recordWithId(merged, id)
        if (peerId.isNotBlank() && peerId != config.deviceId && peerPublicKey.isNotBlank()) {
            rememberPaired(peerId, peerName, peerPublicKey)
        }
        config.lastSyncAt = System.currentTimeMillis()
        save()
        return true
    }

    // Encrypted sync file

    @Synchronized
    fun exportSyncFile(dest: File): Boolean {
        return try {
            val payload = buildPayload()
            val text = SyncCrypto.encryptPayload(syncKeyBytes(), payload)
            dest.absoluteFile.parentFile?.mkdirs()
            atomicWrite(dest, text)
            config.lastSyncAt = System.currentTimeMillis()
            save()
            true
        } catch (_: Exception) {
            false
        }
    }

    @Synchronized
    fun planFromSyncFile(file: File): MergePlan? {
        return try {
            val text = file.readText()
            val payload = SyncCrypto.decryptPayload(syncKeyBytes(), text) ?: return null
            if (payload.optString("format") != "emmaus-sync-payload") return null
            planFromPayload(payload)
        } catch (_: Exception) {
            null
        }
    }

    @Synchronized
    fun importSyncFile(file: File, resolutions: Map<String, Pair<String, String?>> = emptyMap()): Boolean {
        val plan = planFromSyncFile(file) ?: return false
        return applyPlan(plan, resolutions) != null
    }

    // User-configured sync folder (desktop folder path, or any mounted folder)

    fun folderFile(deviceId: String = config.deviceId): File = File(config.folderPath, "$deviceId.emmaussync")

    @Synchronized
    fun writeFolderSnapshot(): Boolean {
        if (!config.folderEnabled || config.folderPath.isBlank()) return false
        val folder = File(config.folderPath)
        if (!folder.isDirectory) return false
        return exportSyncFile(folderFile())
    }

    private val folderStateFile = File(syncDir, "folder-state.json")
    private var pendingFolderFile: String? = null

    private fun folderState(): MutableMap<String, Long> {
        val out = LinkedHashMap<String, Long>()
        if (!folderStateFile.isFile) return out
        try {
            val root = JSONObject(folderStateFile.readText())
            for (k in root.keys()) out[k] = root.optLong(k)
        } catch (_: Exception) {
            // Ignore a corrupt local folder-sync marker; files are idempotent.
        }
        return out
    }

    private fun saveFolderState(state: Map<String, Long>) {
        val root = JSONObject()
        for ((k, v) in state) root.put(k, v)
        atomicWrite(folderStateFile, root.toString())
    }

    /** Newest peer file in the configured folder that has not been merged yet. */
    @Synchronized
    fun planFromFolder(): MergePlan? {
        val folder = File(config.folderPath)
        if (!config.folderEnabled || !folder.isDirectory) return null
        val state = folderState()
        val candidates = folder.listFiles { f ->
            f.isFile && f.name.endsWith(".emmaussync") && f.name != "${config.deviceId}.emmaussync" &&
                (state[f.name] ?: -1L) != f.lastModified()
        }?.sortedByDescending { it.lastModified() } ?: emptyList()
        for (file in candidates) {
            val payload = try {
                SyncCrypto.decryptPayload(syncKeyBytes(), file.readText())
            } catch (_: Exception) {
                null
            } ?: continue
            if (payload.optString("format") != "emmaus-sync-payload") continue
            val plan = planFromPayload(payload)
            pendingFolderFile = file.name
            return plan
        }
        return null
    }

    @Synchronized
    fun applyFolderPlan(plan: MergePlan, resolutions: Map<String, Pair<String, String?>> = emptyMap()): Boolean {
        val merged = applyPlan(plan, resolutions) ?: return false
        val folder = File(config.folderPath)
        val name = pendingFolderFile
        if (name != null) {
            val file = File(folder, name)
            if (file.isFile) {
                val state = folderState()
                state[name] = file.lastModified()
                saveFolderState(state)
            }
            pendingFolderFile = null
        }
        // Our updated file replaces the previous snapshot so peers pick up the merge.
        if (folder.isDirectory) {
            try {
                exportSyncFile(folderFile())
            } catch (_: Exception) {
                // Applying locally succeeded; the next sync writes the updated file.
            }
        }
        return merged.length() > 0
    }

    companion object {
        fun atomicWrite(file: File, text: String) {
            file.absoluteFile.parentFile?.mkdirs()
            val tmp = File(file.absoluteFile.parentFile, file.name + ".tmp")
            tmp.writeText(text)
            if (!tmp.renameTo(file)) {
                file.writeText(text)
                tmp.delete()
            }
        }

        fun timestampLabel(ms: Long): String {
            if (ms <= 0L) return "Never"
            return SimpleDateFormat("d MMM yyyy, HH:mm", Locale.getDefault()).format(Date(ms))
        }
    }
}
