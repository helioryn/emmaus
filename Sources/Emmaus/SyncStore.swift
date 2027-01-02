import Foundation

protocol SyncBackendProtocol {
    func currentDoc() -> [String: Any]
    func applyDoc(_ doc: [String: Any]) -> Bool
    func defaultDeviceName() -> String
}

struct PairedDevice: Codable, Equatable {
    var deviceId: String
    var name: String
    var publicKey: String
    var lastSyncAt: Int64 = 0
}

/// Encrypted snapshot history enabling diff-based three-way merges (macOS).
final class SwiftSnapshotStore {
    private let dir: URL
    private let historyFile: URL
    private let maxSnapshots = 200
    private let queue = DispatchQueue(label: "emmaus.sync.snapshots")

    private struct Entry: Codable {
        var id: String
        var createdAt: Int64
    }

    init(syncDir: URL) {
        dir = syncDir.appendingPathComponent("snapshots", isDirectory: true)
        historyFile = syncDir.appendingPathComponent("history.json")
    }

    private func loadHistory() -> [Entry] {
        guard let data = try? Data(contentsOf: historyFile),
              let list = try? JSONDecoder().decode([Entry].self, from: data) else { return [] }
        return list
    }

    private func saveHistory(_ entries: [Entry]) {
        guard let data = try? JSONEncoder().encode(entries) else { return }
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        try? data.write(to: historyFile, options: .atomic)
        AppPaths.restrictFile(historyFile)
    }

    private func fileFor(_ id: String) -> URL {
        let safe = id.map { ch -> Character in
            ch.isLetter || ch.isNumber || ch == "_" || ch == "-" ? ch : "_"
        }
        return dir.appendingPathComponent(String(safe) + ".json")
    }

    func ids() -> [String] {
        queue.sync {
            let entries = loadHistory()
            return entries.map { $0.id }
        }
    }

    @discardableResult
    func record(_ doc: [String: Any], id: String? = nil) -> String {
        let actual = id ?? SyncDoc.hash(doc)
        recordWithId(doc, id: actual)
        return actual
    }

    func recordWithId(_ doc: [String: Any], id: String) {
        guard !id.isEmpty else { return }
        queue.sync {
            try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
            let target = fileFor(id)
            if !FileManager.default.fileExists(atPath: target.path) {
                let text = SyncJSON.canonical(doc)
                try? text.data(using: .utf8)?.write(to: target, options: .atomic)
                AppPaths.restrictFile(target)
            }
            var entries = loadHistory()
            let existing = entries.first { $0.id == id }
            let created = existing?.createdAt ?? Int64(Date().timeIntervalSince1970 * 1000)
            entries.removeAll { $0.id == id }
            entries.insert(Entry(id: id, createdAt: created), at: 0)
            if entries.count > maxSnapshots {
                for dropped in entries[maxSnapshots...] {
                    try? FileManager.default.removeItem(at: fileFor(dropped.id))
                }
                entries = Array(entries.prefix(maxSnapshots))
            }
            saveHistory(entries)
        }
    }

    func load(_ id: String) -> [String: Any]? {
        queue.sync {
            guard let data = try? Data(contentsOf: fileFor(id)),
                  let text = String(data: data, encoding: .utf8) else { return nil }
            return SyncJSON.parse(text)
        }
    }

    func latestCommon(_ remoteIds: [String]) -> String? {
        let wanted = Set(remoteIds)
        return queue.sync {
            for entry in loadHistory() {
                if wanted.contains(entry.id) && FileManager.default.fileExists(atPath: fileFor(entry.id).path) {
                    return entry.id
                }
            }
            return nil
        }
    }

    func baseFor(_ remoteIds: [String]) -> [String: Any] {
        if let id = latestCommon(remoteIds), let doc = load(id) { return doc }
        return SyncDoc.empty()
    }
}

struct MergePlan {
    let local: [String: Any]
    let base: [String: Any]
    let remote: [String: Any]
    let outcome: SyncDoc.Outcome
    let remoteDeviceId: String
    let remoteDeviceName: String
    let remoteSnapshotId: String
    let remoteSnapshotIds: [String]

    func resolved(_ resolutions: [String: (String, String?)]) -> [String: Any] {
        SyncDoc.applyResolutions(outcome.doc, conflicts: outcome.conflicts, resolutions: resolutions)
    }
}

final class SwiftSyncStore {
    let rootDir: URL
    let backend: SyncBackendProtocol
    let syncDir: URL
    let snapshots: SwiftSnapshotStore
    private let configFile: URL
    private let identityFile: URL
    private let folderStateFile: URL
    private var pendingFolderFile: String?

    var deviceId: String
    var deviceName: String
    var syncKey: String
    var paired: [PairedDevice]
    var folderPath: String = ""
    var folderEnabled: Bool = false
    var folderAuto: Bool = false
    var lastSyncAt: Int64 = 0

    private var cachedIdentity: SyncCrypto.Identity?

    init(rootDir: URL, backend: SyncBackendProtocol) {
        self.rootDir = rootDir
        self.backend = backend
        syncDir = rootDir.appendingPathComponent("sync", isDirectory: true)
        snapshots = SwiftSnapshotStore(syncDir: syncDir)
        configFile = syncDir.appendingPathComponent("config.json")
        identityFile = syncDir.appendingPathComponent("identity.json")
        folderStateFile = syncDir.appendingPathComponent("folder-state.json")
        try? FileManager.default.createDirectory(at: syncDir, withIntermediateDirectories: true)
        AppPaths.restrictDirectory(rootDir)

        var loaded: [String: Any] = [:]
        if let data = try? Data(contentsOf: configFile),
           let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any] {
            loaded = obj
        }
        let fallbackName = backend.defaultDeviceName()
        let id = (loaded["deviceId"] as? String).flatMap { $0.isEmpty ? nil : $0 } ?? UUID().uuidString
        let name = (loaded["deviceName"] as? String).flatMap { $0.isEmpty ? nil : $0 } ?? (fallbackName.isEmpty ? "Mac" : fallbackName)
        let key = (loaded["syncKey"] as? String).flatMap { $0.isEmpty ? nil : $0 } ?? SyncCrypto.encodeSyncKey(SyncCrypto.newSyncKey())
        deviceId = id
        deviceName = name
        syncKey = key
        paired = []
        if let list = loaded["paired"] as? [[String: Any]] {
            for item in list {
                guard let pid = item["deviceId"] as? String, !pid.isEmpty else { continue }
                paired.append(PairedDevice(
                    deviceId: pid,
                    name: item["name"] as? String ?? "Device",
                    publicKey: item["publicKey"] as? String ?? "",
                    lastSyncAt: SyncJSON.int64(item["lastSyncAt"])
                ))
            }
        }
        folderPath = loaded["folderPath"] as? String ?? ""
        folderEnabled = SyncJSON.bool(loaded["folderEnabled"])
        folderAuto = SyncJSON.bool(loaded["folderAuto"])
        lastSyncAt = SyncJSON.int64(loaded["lastSyncAt"])
        save()
    }

    var identity: SyncCrypto.Identity {
        if let cachedIdentity { return cachedIdentity }
        if let data = try? Data(contentsOf: identityFile),
           let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
           let priv = obj["privateKey"] as? String,
           let pub = obj["publicKey"] as? String,
           let id = SyncCrypto.identity(privateKeyBase64: priv, publicKeyBase64: pub) {
            cachedIdentity = id
            return id
        }
        let id = SyncCrypto.newIdentity()
        let obj: [String: Any] = ["privateKey": id.privateKeyBase64, "publicKey": id.publicKeyBase64]
        if let data = try? JSONSerialization.data(withJSONObject: obj, options: [.prettyPrinted]) {
            try? data.write(to: identityFile, options: .atomic)
            AppPaths.restrictFile(identityFile)
        }
        cachedIdentity = id
        return id
    }

    func save() {
        var obj: [String: Any] = [
            "deviceId": deviceId,
            "deviceName": deviceName,
            "syncKey": syncKey,
            "folderPath": folderPath,
            "folderEnabled": folderEnabled,
            "folderAuto": folderAuto,
            "lastSyncAt": lastSyncAt
        ]
        obj["paired"] = paired.map { p -> [String: Any] in
            ["deviceId": p.deviceId, "name": p.name, "publicKey": p.publicKey, "lastSyncAt": p.lastSyncAt]
        }
        if let data = try? JSONSerialization.data(withJSONObject: obj, options: [.prettyPrinted]) {
            try? data.write(to: configFile, options: .atomic)
            AppPaths.restrictFile(configFile)
        }
    }

    func syncKeyBytes() -> Data {
        if let data = SyncCrypto.decodeSyncKey(syncKey) { return data }
        let fresh = SyncCrypto.newSyncKey()
        syncKey = SyncCrypto.encodeSyncKey(fresh)
        save()
        return fresh
    }

    func setSyncKey(_ raw: String) -> Bool {
        guard let key = SyncCrypto.parseSyncKeyQr(raw) else { return false }
        syncKey = SyncCrypto.encodeSyncKey(key)
        save()
        return true
    }

    func regenerateSyncKey() {
        syncKey = SyncCrypto.encodeSyncKey(SyncCrypto.newSyncKey())
        paired = []
        save()
    }

    func setDeviceName(_ name: String) {
        let clean = String(name.trimmingCharacters(in: .whitespacesAndNewlines).prefix(60))
        if !clean.isEmpty {
            deviceName = clean
            save()
        }
    }

    func rememberPaired(deviceId: String, name: String, publicKey: String, at: Int64 = Int64(Date().timeIntervalSince1970 * 1000)) {
        guard !deviceId.isEmpty, deviceId != self.deviceId else { return }
        paired.removeAll { $0.deviceId == deviceId }
        paired.append(PairedDevice(deviceId: deviceId, name: name, publicKey: publicKey, lastSyncAt: at))
        save()
    }

    func forgetPaired(_ deviceId: String) {
        paired.removeAll { $0.deviceId == deviceId }
        save()
    }

    func isTrusted(deviceId: String, publicKey: String) -> Bool {
        paired.contains { $0.deviceId == deviceId && $0.publicKey == publicKey }
    }

    // Payloads and merges

    func buildPayload() -> [String: Any] {
        let doc = backend.currentDoc()
        let snapshotId = snapshots.record(doc)
        return [
            "format": "emmaus-sync-payload",
            "version": 1,
            "deviceId": deviceId,
            "deviceName": deviceName,
            "currentSnapshotId": snapshotId,
            "snapshotIds": snapshots.ids(),
            "doc": doc
        ]
    }

    private func snapshotIds(_ payload: [String: Any]) -> [String] {
        (payload["snapshotIds"] as? [Any] ?? []).compactMap { $0 as? String }.filter { !$0.isEmpty }
    }

    private func mergeWithRemote(working: [String: Any], payload: [String: Any], baseOverride: [String: Any]? = nil) -> MergePlan {
        let remoteDoc = payload["doc"] as? [String: Any] ?? SyncDoc.empty()
        let remoteIds = snapshotIds(payload)
        let base = baseOverride ?? snapshots.baseFor(remoteIds)
        let outcome = SyncDoc.merge(base: base, local: working, remote: remoteDoc)
        return MergePlan(
            local: working, base: base, remote: remoteDoc, outcome: outcome,
            remoteDeviceId: payload["deviceId"] as? String ?? "",
            remoteDeviceName: (payload["deviceName"] as? String).flatMap { $0.isEmpty ? nil : $0 } ?? "Device",
            remoteSnapshotId: payload["currentSnapshotId"] as? String ?? "",
            remoteSnapshotIds: remoteIds
        )
    }

    func planFromPayload(_ payload: [String: Any]) -> MergePlan {
        snapshots.record(backend.currentDoc())
        return mergeWithRemote(working: backend.currentDoc(), payload: payload)
    }

    @discardableResult
    func applyPlan(_ plan: MergePlan, resolutions: [String: (String, String?)] = [:]) -> [String: Any]? {
        let merged = plan.resolved(resolutions)
        guard backend.applyDoc(merged) else { return nil }
        if !plan.remoteSnapshotId.isEmpty {
            snapshots.recordWithId(plan.remote, id: plan.remoteSnapshotId)
        }
        snapshots.record(merged)
        if !plan.remoteDeviceId.isEmpty, plan.remoteDeviceId != deviceId,
           let index = paired.firstIndex(where: { $0.deviceId == plan.remoteDeviceId }) {
            paired[index].name = plan.remoteDeviceName
            paired[index].lastSyncAt = Int64(Date().timeIntervalSince1970 * 1000)
            save()
        }
        lastSyncAt = Int64(Date().timeIntervalSince1970 * 1000)
        save()
        return merged
    }

    @discardableResult
    func applyMergedDoc(_ merged: [String: Any], peerId: String, peerName: String, peerPublicKey: String, mergedSnapshotId: String) -> Bool {
        guard backend.applyDoc(merged) else { return false }
        let id = mergedSnapshotId.isEmpty ? SyncDoc.hash(merged) : mergedSnapshotId
        snapshots.recordWithId(merged, id: id)
        if !peerId.isEmpty, peerId != deviceId, !peerPublicKey.isEmpty {
            rememberPaired(deviceId: peerId, name: peerName, publicKey: peerPublicKey)
        }
        lastSyncAt = Int64(Date().timeIntervalSince1970 * 1000)
        save()
        return true
    }

    // Encrypted sync file

    func exportSyncFile(to dest: URL) -> Bool {
        let payload = buildPayload()
        guard let text = SyncCrypto.encryptPayload(syncKey: syncKeyBytes(), payload: payload) else { return false }
        do {
            try FileManager.default.createDirectory(at: dest.deletingLastPathComponent(), withIntermediateDirectories: true)
            try Data(text.utf8).write(to: dest, options: .atomic)
            lastSyncAt = Int64(Date().timeIntervalSince1970 * 1000)
            save()
            return true
        } catch {
            return false
        }
    }

    func planFromSyncFile(_ file: URL) -> MergePlan? {
        guard let text = try? String(contentsOf: file, encoding: .utf8),
              let payload = SyncCrypto.decryptPayload(syncKey: syncKeyBytes(), text: text),
              payload["format"] as? String == "emmaus-sync-payload" else { return nil }
        return planFromPayload(payload)
    }

    // Sync folder

    func folderFile(deviceId: String? = nil) -> URL {
        URL(fileURLWithPath: folderPath).appendingPathComponent("\(deviceId ?? self.deviceId).emmaussync")
    }

    private func folderState() -> [String: Int64] {
        guard let data = try? Data(contentsOf: folderStateFile),
              let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else { return [:] }
        var out: [String: Int64] = [:]
        for (k, v) in obj { out[k] = SyncJSON.int64(v) }
        return out
    }

    private func saveFolderState(_ state: [String: Int64]) {
        if let data = try? JSONSerialization.data(withJSONObject: state) {
            try? data.write(to: folderStateFile, options: .atomic)
        }
    }

    @discardableResult
    func writeFolderSnapshot() -> Bool {
        guard folderEnabled, !folderPath.isEmpty else { return false }
        let folder = URL(fileURLWithPath: folderPath)
        var isDir: ObjCBool = false
        guard FileManager.default.fileExists(atPath: folder.path, isDirectory: &isDir), isDir.boolValue else { return false }
        return exportSyncFile(to: folderFile())
    }

    func planFromFolder() -> MergePlan? {
        guard folderEnabled, !folderPath.isEmpty else { return nil }
        let folder = URL(fileURLWithPath: folderPath)
        guard let files = try? FileManager.default.contentsOfDirectory(at: folder, includingPropertiesForKeys: [.contentModificationDateKey]) else { return nil }
        let state = folderState()
        let candidates = files.filter { url in
            url.lastPathComponent.hasSuffix(".emmaussync") && url.lastPathComponent != "\(deviceId).emmaussync"
        }.sorted { a, b in
            let da = (try? a.resourceValues(forKeys: [.contentModificationDateKey]).contentModificationDate) ?? .distantPast
            let db = (try? b.resourceValues(forKeys: [.contentModificationDateKey]).contentModificationDate) ?? .distantPast
            return da > db
        }
        for file in candidates {
            let name = file.lastPathComponent
            let modified = Int64(((try? file.resourceValues(forKeys: [.contentModificationDateKey]).contentModificationDate) ?? .distantPast).timeIntervalSince1970 * 1000)
            if state[name] == modified { continue }
            guard let text = try? String(contentsOf: file, encoding: .utf8),
                  let payload = SyncCrypto.decryptPayload(syncKey: syncKeyBytes(), text: text),
                  payload["format"] as? String == "emmaus-sync-payload" else { continue }
            let plan = planFromPayload(payload)
            pendingFolderFile = name
            return plan
        }
        return nil
    }

    @discardableResult
    func applyFolderPlan(_ plan: MergePlan, resolutions: [String: (String, String?)] = [:]) -> Bool {
        guard let merged = applyPlan(plan, resolutions: resolutions) else { return false }
        let folder = URL(fileURLWithPath: folderPath)
        if let name = pendingFolderFile {
            let file = folder.appendingPathComponent(name)
            if let modified = (try? file.resourceValues(forKeys: [.contentModificationDateKey]).contentModificationDate) {
                var state = folderState()
                state[name] = Int64(modified.timeIntervalSince1970 * 1000)
                saveFolderState(state)
            }
            pendingFolderFile = nil
        }
        if !folderPath.isEmpty { writeFolderSnapshot() }
        return !merged.isEmpty
    }

    // Paired label helper

    static func timestampLabel(_ ms: Int64) -> String {
        if ms <= 0 { return "Never" }
        let formatter = DateFormatter()
        formatter.dateStyle = .medium
        formatter.timeStyle = .short
        return formatter.string(from: Date(timeIntervalSince1970: Double(ms) / 1000.0))
    }
}
