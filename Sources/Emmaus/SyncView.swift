import SwiftUI
import AppKit
import UniformTypeIdentifiers

extension NearbySession: Identifiable {
    public var id: String { "\(role)-\(peerId)-\(sas)" }
}

/// Observable state and background orchestration for macOS Sync.
final class MacSyncController: ObservableObject, NearbySyncListener {
    let store: SwiftSyncStore
    @Published var peers: [NearbyPeer] = []
    @Published var status: String = ""
    @Published var error: String = ""
    @Published var busy: Bool = false
    @Published var confirmSession: NearbySession?
    @Published var pendingPlan: MergePlan?
    @Published var pendingKind: String = ""
    @Published var nearbyInvite: String = ""
    @Published var nearbyOn: Bool = false
    @Published var otherOpen: Bool = false
    private var nearby: NearbySync?
    private var pendingSession: NearbySession?

    init(user: UserStore) {
        store = SwiftSyncStore(rootDir: AppPaths.supportDirectory, backend: MacSyncBackend(user: user))
    }

    func startNearby() {
        guard nearby == nil else { return }
        let engine = NearbySync(store: store, listener: self)
        nearby = engine
        engine.start()
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.15) {
            self.nearbyOn = engine.serverPort > 0
            self.nearbyInvite = engine.invite() ?? ""
        }
    }

    func stopNearby() {
        nearby?.stop()
        nearby = nil
        nearbyOn = false
        peers = []
    }

    func setDeviceName(_ name: String) { store.setDeviceName(name) }

    func connectPeer(_ peer: NearbyPeer) {
        guard let nearby else { return }
        busy = true
        error = ""
        status = "Connecting to \(peer.name)…"
        nearby.connect(host: peer.host, port: peer.port)
    }

    func connectInvite(_ text: String) {
        guard let nearby, !text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else { return }
        busy = true
        error = ""
        status = "Connecting…"
        nearby.connectInvite(text)
    }

    func answerConfirm(match: Bool) {
        guard let session = confirmSession else { return }
        confirmSession = nil
        if match {
            busy = true
            status = "Confirming with \(session.peerName)…"
            session.confirm()
        } else {
            busy = false
            status = "Sync cancelled"
            session.cancel()
        }
    }

    func applyPending(resolutions: [String: (String, String?)]) {
        guard let plan = pendingPlan else { return }
        let kind = pendingKind
        let session = pendingSession
        pendingPlan = nil
        pendingSession = nil
        busy = true
        error = ""
        status = "Merging…"
        switch kind {
        case "nearby":
            session?.applyResolutions(resolutions)
        case "file":
            DispatchQueue.global(qos: .userInitiated).async {
                let merged = self.store.applyPlan(plan, resolutions: resolutions)
                DispatchQueue.main.async {
                    self.busy = false
                    self.status = merged != nil ? "Merged from sync file" : ""
                    if merged == nil { self.error = "Could not save the merged data" }
                }
            }
        case "folder":
            DispatchQueue.global(qos: .userInitiated).async {
                let ok = self.store.applyFolderPlan(plan, resolutions: resolutions)
                DispatchQueue.main.async {
                    self.busy = false
                    self.status = ok ? "Synced from folder" : ""
                    if !ok { self.error = "Could not save the merged data" }
                }
            }
        default: break
        }
    }

    func cancelPending() {
        if pendingKind == "nearby" { pendingSession?.cancel() }
        pendingPlan = nil
        pendingSession = nil
        busy = false
        status = "Sync cancelled"
    }

    func exportFile() {
        let panel = NSSavePanel()
        panel.title = "Export encrypted sync file"
        let formatter = DateFormatter()
        formatter.dateFormat = "yyyy-MM-dd"
        panel.nameFieldStringValue = "Emmaus-sync-\(formatter.string(from: Date())).emmaussync"
        panel.allowedContentTypes = [UTType.data]
        guard panel.runModal() == .OK, let url = panel.url else { return }
        let dest = url.pathExtension == "emmaussync" ? url : url.appendingPathExtension("emmaussync")
        busy = true
        error = ""
        DispatchQueue.global(qos: .userInitiated).async {
            let ok = self.store.exportSyncFile(to: dest)
            DispatchQueue.main.async {
                self.busy = false
                if ok {
                    self.status = "Encrypted sync file written to \(dest.path)"
                } else {
                    self.error = "Could not write the sync file"
                }
            }
        }
    }

    func importFile() {
        let panel = NSOpenPanel()
        panel.title = "Import encrypted sync file"
        panel.allowsMultipleSelection = false
        panel.canChooseDirectories = false
        guard panel.runModal() == .OK, let url = panel.url else { return }
        busy = true
        error = ""
        status = "Reading \(url.lastPathComponent)…"
        DispatchQueue.global(qos: .userInitiated).async {
            let plan = self.store.planFromSyncFile(url)
            DispatchQueue.main.async {
                self.busy = false
                if let plan {
                    self.pendingKind = "file"
                    self.pendingSession = nil
                    self.pendingPlan = plan
                    self.status = plan.outcome.conflicts.isEmpty ? "Ready to merge" : "\(plan.outcome.conflicts.count) change(s) need your decision"
                } else {
                    self.error = "That file is not an Emmaus sync file for this sync key"
                    self.status = ""
                }
            }
        }
    }

    func chooseFolder() {
        let panel = NSOpenPanel()
        panel.title = "Choose a sync folder"
        panel.canChooseFiles = false
        panel.canChooseDirectories = true
        panel.canCreateDirectories = true
        panel.allowsMultipleSelection = false
        guard panel.runModal() == .OK, let url = panel.url else { return }
        store.folderPath = url.path
        store.save()
        objectWillChange.send()
    }

    func setFolder(_ path: String) {
        store.folderPath = path
        store.save()
    }

    func setFolderEnabled(_ enabled: Bool) {
        store.folderEnabled = enabled
        store.save()
        objectWillChange.send()
    }

    func setFolderAuto(_ auto: Bool) {
        store.folderAuto = auto
        store.save()
        objectWillChange.send()
    }

    func syncFolder() {
        guard store.folderEnabled, !store.folderPath.isEmpty else { return }
        busy = true
        error = ""
        status = "Checking sync folder…"
        DispatchQueue.global(qos: .userInitiated).async {
            if let plan = self.store.planFromFolder() {
                DispatchQueue.main.async {
                    self.busy = false
                    self.pendingKind = "folder"
                    self.pendingSession = nil
                    self.pendingPlan = plan
                    self.status = plan.outcome.conflicts.isEmpty ? "Ready to merge" : "\(plan.outcome.conflicts.count) change(s) need your decision"
                }
            } else {
                self.store.writeFolderSnapshot()
                DispatchQueue.main.async {
                    self.busy = false
                    self.status = "Sync folder is up to date"
                }
            }
        }
    }

    func forgetPaired(_ deviceId: String) {
        store.forgetPaired(deviceId)
        objectWillChange.send()
    }

    func applySyncKey(_ text: String) -> Bool {
        let ok = store.setSyncKey(text)
        if ok {
            status = "Sync key saved"
            error = ""
        } else {
            error = "That is not a valid Emmaus sync key"
        }
        return ok
    }

    func regenerateKey() {
        store.regenerateSyncKey()
        status = "New sync key created — other devices must re-enter it"
        objectWillChange.send()
    }

    func copyToClipboard(_ text: String) {
        NSPasteboard.general.clearContents()
        NSPasteboard.general.setString(text, forType: .string)
    }

    // NearbySyncListener

    func onPeersChanged(_ peers: [NearbyPeer]) {
        self.peers = peers
    }

    func onConfirm(_ session: NearbySession) {
        error = ""
        confirmSession = session
    }

    func onPlanReady(_ session: NearbySession, plan: MergePlan) {
        pendingSession = session
        pendingPlan = plan
        pendingKind = "nearby"
        busy = false
        status = plan.outcome.conflicts.isEmpty ? "Ready to merge" : "\(plan.outcome.conflicts.count) change(s) need your decision"
    }

    func onCompleted(_ message: String) {
        busy = false
        pendingPlan = nil
        pendingSession = nil
        confirmSession = nil
        status = message
        error = ""
        objectWillChange.send()
    }

    func onFailed(_ message: String) {
        busy = false
        pendingPlan = nil
        pendingSession = nil
        confirmSession = nil
        error = message
    }

    func onProgress(_ message: String) {
        status = message
    }
}

private struct SyncCardView<Content: View>: View {
    let title: String
    let subtitle: String?
    let theme: Theme
    @ViewBuilder let content: () -> Content

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            VStack(alignment: .leading, spacing: 2) {
                SectionLabel(text: title, theme: theme)
                if let subtitle {
                    Text(subtitle).font(.system(size: 11)).foregroundColor(theme.secondary)
                }
            }
            content()
        }
        .padding(18)
        .background(RoundedRectangle(cornerRadius: 13).fill(theme.card))
        .overlay(RoundedRectangle(cornerRadius: 13).strokeBorder(theme.border.opacity(0.7), lineWidth: 0.7))
    }
}

private struct SyncPillButton: View {
    let label: String
    var primary: Bool = false
    var enabled: Bool = true
    let theme: Theme
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            Text(label)
                .font(.system(size: 11.5, weight: primary ? .semibold : .regular))
                .foregroundColor(primary ? theme.bg : theme.ink)
                .padding(.horizontal, 12)
                .padding(.vertical, 6)
                .background(RoundedRectangle(cornerRadius: 8).fill(primary ? theme.accent : theme.card))
                .overlay(RoundedRectangle(cornerRadius: 8).strokeBorder(primary ? theme.accent : theme.border, lineWidth: 0.7))
                .opacity(enabled ? 1 : 0.45)
        }
        .buttonStyle(.plain)
        .disabled(!enabled)
    }
}

private func conflictText(_ value: Any?) -> String {
    guard let value, !(value is NSNull) else { return "deleted" }
    if let string = value as? String { return string }
    return SyncJSON.canonical(value)
}

private func conflictTitle(_ plan: MergePlan, _ index: Int) -> String {
    let c = plan.outcome.conflicts[index]
    let ref: String
    switch c.collection {
    case "notes", "highlights", "bookmarks", "noteTags":
        let p = c.key.split(separator: "-")
        ref = p.count == 3 ? "verse \(p[0]):\(p[1]):\(p[2])" : c.key
    case "sermons": ref = "sermon"
    case "sermonNotes": ref = "sermon note"
    default: ref = c.collection
    }
    let path = c.path.isEmpty ? "" : " · " + c.path.joined(separator: ".")
    let kind: String
    switch c.kind {
    case "text": kind = "text conflict"
    case "delete": kind = "deleted on one device, edited on the other"
    default: kind = "changed on both devices"
    }
    return "\(index + 1). \(ref)\(path) — \(kind)"
}

struct SyncView: View {
    @EnvironmentObject var app: AppState
    @EnvironmentObject var user: UserStore
    @Environment(\.dismiss) private var dismiss
    @State private var controller: MacSyncController?
    @State private var deviceName = ""
    @State private var inviteInput = ""
    @State private var keyInput = ""

    var body: some View {
        let t = app.theme
        ZStack {
            t.bg.ignoresSafeArea()
            if let controller {
                content(controller, t)
            } else {
                ProgressView().onAppear {
                    let c = MacSyncController(user: user)
                    deviceName = c.store.deviceName
                    controller = c
                    c.startNearby()
                }
            }
        }
        .frame(minWidth: 700, minHeight: 660)
        .onDisappear { controller?.stopNearby() }
    }

    @ViewBuilder
    private func content(_ c: MacSyncController, _ t: Theme) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            HStack {
                Button("← Settings") { dismiss() }
                    .buttonStyle(.plain)
                    .font(.system(size: 12, weight: .medium))
                    .foregroundColor(t.accent)
                Spacer()
            }
            .padding(.horizontal, 26)
            .padding(.top, 16)
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    Text("Sync")
                        .font(Typography.reading(size: 30, serif: true, weight: .semibold))
                        .foregroundColor(t.ink)
                    Text("Sync your notes, highlights, readings and settings directly between your devices. No account, no server, no telemetry.")
                        .font(.system(size: 12.5))
                        .foregroundColor(t.secondary)
                    if !c.status.isEmpty {
                        Text(c.status).font(.system(size: 12, weight: .medium)).foregroundColor(t.accent)
                    }
                    if !c.error.isEmpty {
                        Text(c.error).font(.system(size: 12, weight: .medium)).foregroundColor(t.red)
                    }

                    SyncCardView(title: "Nearby Sync", subtitle: "Both devices open Sync on the same Wi-Fi. Pick the other device, check the 6-digit code on both, and merge. Nothing leaves your local network.", theme: t) {
                        HStack(spacing: 8) {
                            Text("This device").font(.system(size: 11.5)).foregroundColor(t.secondary)
                            TextField("Device name", text: $deviceName)
                                .textFieldStyle(.roundedBorder)
                                .frame(width: 220)
                            SyncPillButton(label: "Save name", theme: t) { c.setDeviceName(deviceName) }
                            Spacer()
                            Toggle("Nearby is on", isOn: Binding(get: { c.nearbyOn }, set: { on in
                                if on { c.startNearby() } else { c.stopNearby() }
                            }))
                            .toggleStyle(.switch)
                            .font(.system(size: 11.5))
                        }
                        if c.nearbyOn {
                            Text("Devices on this network").font(.system(size: 12, weight: .semibold)).foregroundColor(t.ink)
                            if c.peers.isEmpty {
                                Text("Looking for other Emmaus devices… open Sync on your other device too.").font(.system(size: 11.5)).foregroundColor(t.secondary)
                            } else {
                                ForEach(c.peers) { peer in
                                    HStack {
                                        VStack(alignment: .leading, spacing: 1) {
                                            Text(peer.name).font(.system(size: 12.5, weight: .semibold)).foregroundColor(t.ink)
                                            Text("\(peer.host):\(peer.port)").font(.system(size: 10)).foregroundColor(t.secondary)
                                        }
                                        Spacer()
                                        SyncPillButton(label: "Sync with \(peer.name)", primary: true, enabled: !c.busy, theme: t) { c.connectPeer(peer) }
                                    }
                                    .padding(10)
                                    .background(RoundedRectangle(cornerRadius: 10).fill(t.bg2))
                                }
                            }
                            if !c.nearbyInvite.isEmpty {
                                HStack(spacing: 8) {
                                    Text(c.nearbyInvite)
                                        .font(.system(size: 9, design: .monospaced))
                                        .foregroundColor(t.secondary)
                                        .lineLimit(2)
                                        .truncationMode(.middle)
                                    Spacer()
                                    SyncPillButton(label: "Copy invite", theme: t) { c.copyToClipboard(c.nearbyInvite) }
                                }
                            }
                        }
                        HStack(spacing: 8) {
                            TextField("Paste an invite from another device", text: $inviteInput)
                                .textFieldStyle(.roundedBorder)
                            SyncPillButton(label: "Connect", enabled: !inviteInput.isEmpty && c.nearbyOn && !c.busy, theme: t) {
                                c.connectInvite(inviteInput)
                                inviteInput = ""
                            }
                        }
                    }

                    SyncCardView(title: "Paired devices", subtitle: "Devices you have confirmed before can sync again without checking a code.", theme: t) {
                        if c.store.paired.isEmpty {
                            Text("No paired devices yet. Pair one above.").font(.system(size: 11.5)).foregroundColor(t.secondary)
                        } else {
                            ForEach(c.store.paired, id: \.deviceId) { p in
                                HStack {
                                    VStack(alignment: .leading, spacing: 1) {
                                        Text(p.name).font(.system(size: 12.5, weight: .semibold)).foregroundColor(t.ink)
                                        Text("Last synced: \(SwiftSyncStore.timestampLabel(p.lastSyncAt))").font(.system(size: 10.5)).foregroundColor(t.secondary)
                                    }
                                    Spacer()
                                    SyncPillButton(label: "Forget", theme: t) { c.forgetPaired(p.deviceId) }
                                }
                            }
                        }
                    }

                    SyncCardView(title: "Other ways to sync", subtitle: "Optional and off until you configure them. Nearby Sync stays the default.", theme: t) {
                        SyncPillButton(label: c.otherOpen ? "Hide other ways" : "Show other ways", theme: t) { c.otherOpen.toggle() }
                        if c.otherOpen {
                            Text("Encrypted sync file").font(.system(size: 12.5, weight: .semibold)).foregroundColor(t.ink)
                            Text("Save an encrypted .emmaussync file and send it by AirDrop, email or a drive. The other device imports it and merges. Both devices need the same Sync Key.")
                                .font(.system(size: 11.5)).foregroundColor(t.secondary)
                            HStack(spacing: 8) {
                                SyncPillButton(label: "Export sync file…", enabled: !c.busy, theme: t) { c.exportFile() }
                                SyncPillButton(label: "Import sync file…", enabled: !c.busy, theme: t) { c.importFile() }
                            }
                            Text("Sync folder").font(.system(size: 12.5, weight: .semibold)).foregroundColor(t.ink)
                            Text("Point both devices at the same folder in iCloud Drive, Google Drive, Syncthing or Nextcloud. Emmaus writes only encrypted snapshots there; the provider never sees your notes.")
                                .font(.system(size: 11.5)).foregroundColor(t.secondary)
                            HStack(spacing: 8) {
                                TextField("Sync folder path", text: Binding(get: { c.store.folderPath }, set: { c.setFolder($0) }))
                                    .textFieldStyle(.roundedBorder)
                                SyncPillButton(label: "Choose…", theme: t) { c.chooseFolder() }
                            }
                            HStack(spacing: 14) {
                                Toggle("Folder sync enabled", isOn: Binding(get: { c.store.folderEnabled }, set: { c.setFolderEnabled($0) }))
                                Toggle("Sync automatically when Sync opens", isOn: Binding(get: { c.store.folderAuto }, set: { c.setFolderAuto($0) }))
                                Spacer()
                                SyncPillButton(label: "Sync folder now", enabled: c.store.folderEnabled && !c.store.folderPath.isEmpty && !c.busy, theme: t) { c.syncFolder() }
                            }
                            .toggleStyle(.switch)
                            .font(.system(size: 11))
                            Text("Sync Key").font(.system(size: 12.5, weight: .semibold)).foregroundColor(t.ink)
                            Text("The key encrypts sync files and folder snapshots. Treat it like a password; anyone with it can read synced files.")
                                .font(.system(size: 11.5)).foregroundColor(t.secondary)
                            HStack(spacing: 8) {
                                Text(c.store.syncKey)
                                    .font(.system(size: 9.5, design: .monospaced))
                                    .foregroundColor(t.secondary)
                                    .lineLimit(2)
                                    .textSelection(.enabled)
                                Spacer()
                                SyncPillButton(label: "Copy key", theme: t) { c.copyToClipboard(c.store.syncKey) }
                                SyncPillButton(label: "Reset key", theme: t) {
                                    c.regenerateKey()
                                    keyInput = c.store.syncKey
                                }
                            }
                            HStack(spacing: 8) {
                                TextField("Enter a Sync Key from another device", text: $keyInput)
                                    .textFieldStyle(.roundedBorder)
                                SyncPillButton(label: "Use key", theme: t) {
                                    if c.applySyncKey(keyInput) { keyInput = "" }
                                }
                            }
                        }
                    }
                    Text("What syncs: notes, highlights, bookmarks, tags, reading plans and progress, memory practice, reading log, history, milestones, journeys, threads, sermons, sermon notes and all settings. Bible text and translation packs stay downloadable; they are not personal data.")
                        .font(.system(size: 10.5)).foregroundColor(t.secondary)
                }
                .padding(.horizontal, 26)
                .padding(.vertical, 12)
            }
        }
        .background(t.bg)
        .sheet(item: Binding(get: { c.confirmSession }, set: { _ in })) { session in
            confirmSheet(session, c, t)
        }
        .sheet(isPresented: Binding(get: { c.pendingPlan != nil }, set: { if !$0 { c.cancelPending() } })) {
            if let plan = c.pendingPlan {
                mergeSheet(plan, c, t)
            }
        }
    }

    private func confirmSheet(_ session: NearbySession, _ c: MacSyncController, _ t: Theme) -> some View {
        VStack(spacing: 14) {
            Text("Sync with \(session.peerName)?")
                .font(Typography.reading(size: 22, serif: true, weight: .semibold))
                .foregroundColor(t.ink)
            Text("Check that the other device shows the same code. This protects the sync from an impostor on the network.")
                .font(.system(size: 12)).foregroundColor(t.secondary).multilineTextAlignment(.center)
            Text(session.sas.chunked(3).joined(separator: " "))
                .font(.system(size: 36, weight: .semibold, design: .monospaced))
                .foregroundColor(t.accent)
            Text("Both devices must show this code. Nothing has been sent yet.")
                .font(.system(size: 11)).foregroundColor(t.secondary)
            HStack(spacing: 10) {
                SyncPillButton(label: "Cancel", theme: t) { c.answerConfirm(match: false) }
                SyncPillButton(label: "Codes match", primary: true, theme: t) { c.answerConfirm(match: true) }
            }
        }
        .padding(28)
        .frame(width: 420)
        .background(t.card)
        .interactiveDismissDisabled()
    }

    private func mergeSheet(_ plan: MergePlan, _ c: MacSyncController, _ t: Theme) -> some View {
        MergeSheetView(plan: plan, controller: c, theme: t)
    }
}

private extension String {
    func chunked(_ size: Int) -> [String] {
        var out: [String] = []
        var index = startIndex
        while index < endIndex {
            let end = self.index(index, offsetBy: size, limitedBy: endIndex) ?? endIndex
            out.append(String(self[index..<end]))
            index = end
        }
        return out
    }
}

private struct MergeSheetView: View {
    let plan: MergePlan
    let controller: MacSyncController
    let theme: Theme
    @State private var choices: [String: String] = [:]
    @State private var customTexts: [String: String] = [:]

    init(plan: MergePlan, controller: MacSyncController, theme: Theme) {
        self.plan = plan
        self.controller = controller
        self.theme = theme
        var initial: [String: String] = [:]
        for conflict in plan.outcome.conflicts { initial[conflict.id] = "local" }
        _choices = State(initialValue: initial)
    }

    var body: some View {
        let t = theme
        VStack(alignment: .leading, spacing: 12) {
            Text("Merge changes from \(plan.remoteDeviceName)")
                .font(Typography.reading(size: 22, serif: true, weight: .semibold))
                .foregroundColor(t.ink)
            let s = plan.outcome.summary
            Text("\(s.added) added · \(s.changed) changed · \(s.removed) removed on this device" +
                 (plan.outcome.conflicts.isEmpty ? " · no conflicts" : " · \(plan.outcome.conflicts.count) need a decision"))
                .font(.system(size: 12))
                .foregroundColor(t.secondary)
            ScrollView {
                VStack(alignment: .leading, spacing: 10) {
                    ForEach(Array(plan.outcome.conflicts.enumerated()), id: \.element.id) { index, conflict in
                        VStack(alignment: .leading, spacing: 6) {
                            Text(conflictTitle(plan, index))
                                .font(.system(size: 12.5, weight: .semibold))
                                .foregroundColor(t.ink)
                            HStack(alignment: .top, spacing: 10) {
                                VStack(alignment: .leading, spacing: 2) {
                                    Text("YOURS").font(.system(size: 9, weight: .semibold)).foregroundColor(t.secondary)
                                    Text(String(conflictText(conflict.local).prefix(700)))
                                        .font(.system(size: 11)).foregroundColor(t.ink).textSelection(.enabled)
                                }
                                .frame(maxWidth: .infinity, alignment: .leading)
                                VStack(alignment: .leading, spacing: 2) {
                                    Text("THEIRS").font(.system(size: 9, weight: .semibold)).foregroundColor(t.secondary)
                                    Text(String(conflictText(conflict.remote).prefix(700)))
                                        .font(.system(size: 11)).foregroundColor(t.ink).textSelection(.enabled)
                                }
                                .frame(maxWidth: .infinity, alignment: .leading)
                            }
                            HStack(spacing: 6) {
                                SyncPillButton(label: "Keep mine", primary: choices[conflict.id] == "local", theme: t) { choices[conflict.id] = "local" }
                                SyncPillButton(label: "Use theirs", primary: choices[conflict.id] == "remote", theme: t) { choices[conflict.id] = "remote" }
                                if conflict.kind == "text" {
                                    SyncPillButton(label: "Edit merged text", primary: choices[conflict.id] == "custom", theme: t) {
                                        if customTexts[conflict.id] == nil {
                                            customTexts[conflict.id] = (conflict.local as? String) ?? ""
                                        }
                                        choices[conflict.id] = "custom"
                                    }
                                }
                            }
                            if conflict.kind == "text" && choices[conflict.id] == "custom" {
                                TextEditor(text: Binding(
                                    get: { customTexts[conflict.id] ?? ((conflict.local as? String) ?? "") },
                                    set: { customTexts[conflict.id] = $0 }
                                ))
                                .font(.system(size: 11, design: .monospaced))
                                .frame(minHeight: 90)
                                .overlay(RoundedRectangle(cornerRadius: 6).strokeBorder(t.border, lineWidth: 0.7))
                            }
                        }
                        .padding(11)
                        .background(RoundedRectangle(cornerRadius: 11).fill(t.bg2))
                    }
                }
            }
            .frame(maxHeight: 430)
            HStack {
                Spacer()
                SyncPillButton(label: "Cancel", theme: t) { controller.cancelPending() }
                SyncPillButton(label: "Apply merge", primary: true, theme: t) {
                    var resolutions: [String: (String, String?)] = [:]
                    for conflict in plan.outcome.conflicts {
                        let choice = choices[conflict.id] ?? "local"
                        if choice == "custom" {
                            resolutions[conflict.id] = ("custom", customTexts[conflict.id] ?? ((conflict.local as? String) ?? ""))
                        } else {
                            resolutions[conflict.id] = (choice, nil)
                        }
                    }
                    controller.applyPending(resolutions: resolutions)
                }
            }
        }
        .padding(24)
        .frame(width: 720)
        .background(t.card)
        .interactiveDismissDisabled()
    }
}
