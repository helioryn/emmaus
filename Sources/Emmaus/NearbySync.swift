import Foundation
import Darwin
import CryptoKit

struct NearbyPeer: Identifiable, Equatable {
    let deviceId: String
    let name: String
    let host: String
    let port: Int
    let lastSeen: Int64
    var id: String { deviceId }
}

protocol NearbySyncListener: AnyObject {
    func onPeersChanged(_ peers: [NearbyPeer])
    func onConfirm(_ session: NearbySession)
    func onPlanReady(_ session: NearbySession, plan: MergePlan)
    func onCompleted(_ message: String)
    func onFailed(_ message: String)
    func onProgress(_ message: String)
}

final class NearbySession {
    let role: String
    let peerId: String
    let peerName: String
    let sas: String
    let trusted: Bool
    let publicKey: String
    var plan: MergePlan?

    private let lock = NSLock()
    private var confirmed: Bool?
    private var resolutions: [String: (String, String?)]?
    private let confirmSem = DispatchSemaphore(value: 0)
    private let planSem = DispatchSemaphore(value: 0)

    init(role: String, peerId: String, peerName: String, sas: String, trusted: Bool, publicKey: String) {
        self.role = role
        self.peerId = peerId
        self.peerName = peerName
        self.sas = sas
        self.trusted = trusted
        self.publicKey = publicKey
    }

    func confirm() {
        lock.lock()
        if confirmed == nil { confirmed = true }
        lock.unlock()
        confirmSem.signal()
    }

    func cancel() {
        lock.lock()
        if confirmed == nil { confirmed = false }
        resolutions = nil
        lock.unlock()
        confirmSem.signal()
        planSem.signal()
    }

    func applyResolutions(_ values: [String: (String, String?)]) {
        lock.lock()
        resolutions = values
        lock.unlock()
        planSem.signal()
    }

    func awaitConfirm(timeout: TimeInterval = 120) -> Bool {
        _ = confirmSem.wait(timeout: .now() + timeout)
        lock.lock()
        let value = confirmed == true
        lock.unlock()
        return value
    }

    func awaitResolutions(timeout: TimeInterval = 300) -> [String: (String, String?)]? {
        _ = planSem.wait(timeout: .now() + timeout)
        lock.lock()
        let value = resolutions
        lock.unlock()
        return value
    }
}

/// Account-free Nearby Sync on macOS: UDP broadcast discovery, a signed P-256
/// ECDH handshake with a 6-digit code, and encrypted frames over TCP. Wire
/// compatible with the Kotlin implementation in Android/desktop.
final class NearbySync {
    private let store: SwiftSyncStore
    private weak var listener: NearbySyncListener?
    private let queue = DispatchQueue(label: "emmaus.nearby")

    private var running = false
    private var serverFd: Int32 = -1
    private var udpFd: Int32 = -1
    private var acceptThread: Thread?
    private var discoveryThread: Thread?
    private var announceThread: Thread?
    private var peers: [String: NearbyPeer] = [:]
    private let peersLock = NSLock()

    init(store: SwiftSyncStore, listener: NearbySyncListener) {
        self.store = store
        self.listener = listener
    }

    var serverPort: Int {
        serverFd >= 0 ? portOf(serverFd) : 0
    }

    func invite() -> String? {
        let port = serverPort
        guard port > 0 else { return nil }
        return SyncCrypto.encodeInvite(host: NearbySync.localIPv4(), port: port, deviceId: store.deviceId)
    }

    func start() {
        queue.async { [weak self] in
            guard let self, !self.running else { return }
            self.running = true
            if !self.openServer() {
                self.dispatchFailed("Nearby Sync could not start")
                self.running = false
                return
            }
            self.openDiscovery()
        }
    }

    func stop() {
        queue.async { [weak self] in
            guard let self, self.running else { return }
            self.running = false
            if self.serverFd >= 0 {
                shutdown(self.serverFd, SHUT_RDWR)
                Darwin.close(self.serverFd)
                self.serverFd = -1
            }
            if self.udpFd >= 0 {
                shutdown(self.udpFd, SHUT_RDWR)
                Darwin.close(self.udpFd)
                self.udpFd = -1
            }
            self.peersLock.lock()
            self.peers.removeAll()
            self.peersLock.unlock()
            self.dispatchPeers([])
        }
    }

    func connect(host: String, port: Int) {
        let h = host.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !h.isEmpty, (1...65535).contains(port) else {
            dispatchFailed("Invalid sync address")
            return
        }
        let thread = Thread { [weak self] in self?.runClient(host: h, port: port) }
        thread.name = "emmaus-sync-client"
        thread.start()
    }

    func connectInvite(_ text: String) {
        guard let invite = SyncCrypto.parseInvite(text) else {
            dispatchFailed("That is not an Emmaus Sync invite")
            return
        }
        connect(host: invite.host, port: invite.port)
    }

    // MARK: Main-thread dispatch

    private func onMain(_ block: @escaping () -> Void) {
        if Thread.isMainThread { block() } else { DispatchQueue.main.async(execute: block) }
    }

    private func dispatchPeers(_ list: [NearbyPeer]) {
        onMain { [weak self] in self?.listener?.onPeersChanged(list) }
    }

    private func dispatchFailed(_ message: String) {
        onMain { [weak self] in self?.listener?.onFailed(message) }
    }

    private func dispatchProgress(_ message: String) {
        onMain { [weak self] in self?.listener?.onProgress(message) }
    }

    private func dispatchCompleted(_ message: String) {
        onMain { [weak self] in self?.listener?.onCompleted(message) }
    }

    // MARK: Sockets

    private func setNoSigPipe(_ fd: Int32) {
        var one: Int32 = 1
        _ = setsockopt(fd, SOL_SOCKET, SO_NOSIGPIPE, &one, socklen_t(MemoryLayout<Int32>.size))
    }

    private func portOf(_ fd: Int32) -> Int {
        var addr = sockaddr_in()
        var len = socklen_t(MemoryLayout<sockaddr_in>.size)
        let rc = withUnsafeMutablePointer(to: &addr) {
            $0.withMemoryRebound(to: sockaddr.self, capacity: 1) {
                getsockname(fd, $0, &len)
            }
        }
        return rc == 0 ? Int(UInt16(bigEndian: addr.sin_port)) : 0
    }

    private func openServer() -> Bool {
        let fd = socket(AF_INET, SOCK_STREAM, 0)
        guard fd >= 0 else { return false }
        var one: Int32 = 1
        _ = setsockopt(fd, SOL_SOCKET, SO_REUSEADDR, &one, socklen_t(MemoryLayout<Int32>.size))
        var addr = sockaddr_in()
        addr.sin_len = UInt8(MemoryLayout<sockaddr_in>.size)
        addr.sin_family = sa_family_t(AF_INET)
        addr.sin_port = 0
        addr.sin_addr = in_addr(s_addr: INADDR_ANY)
        let bound = withUnsafePointer(to: &addr) {
            $0.withMemoryRebound(to: sockaddr.self, capacity: 1) {
                bind(fd, $0, socklen_t(MemoryLayout<sockaddr_in>.size))
            }
        }
        guard bound == 0, listen(fd, 8) == 0 else {
            Darwin.close(fd)
            return false
        }
        serverFd = fd
        let thread = Thread { [weak self] in self?.acceptLoop() }
        thread.name = "emmaus-sync-server"
        thread.start()
        acceptThread = thread
        return true
    }

    private func acceptLoop() {
        while running {
            let fd = serverFd
            if fd < 0 { break }
            var addr = sockaddr_in()
            var len = socklen_t(MemoryLayout<sockaddr_in>.size)
            let client = withUnsafeMutablePointer(to: &addr) {
                $0.withMemoryRebound(to: sockaddr.self, capacity: 1) {
                    accept(fd, $0, &len)
                }
            }
            if client < 0 { break }
            setNoSigPipe(client)
            let thread = Thread { [weak self] in
                self?.handleServer(client)
                Darwin.close(client)
            }
            thread.name = "emmaus-sync-peer"
            thread.start()
        }
    }

    private func openDiscovery() {
        let recvFd = socket(AF_INET, SOCK_DGRAM, 0)
        guard recvFd >= 0 else { return }
        var one: Int32 = 1
        _ = setsockopt(recvFd, SOL_SOCKET, SO_REUSEADDR, &one, socklen_t(MemoryLayout<Int32>.size))
        _ = setsockopt(recvFd, SOL_SOCKET, SO_BROADCAST, &one, socklen_t(MemoryLayout<Int32>.size))
        var addr = sockaddr_in()
        addr.sin_len = UInt8(MemoryLayout<sockaddr_in>.size)
        addr.sin_family = sa_family_t(AF_INET)
        addr.sin_port = UInt16(45678).bigEndian
        addr.sin_addr = in_addr(s_addr: INADDR_ANY)
        let bound = withUnsafePointer(to: &addr) {
            $0.withMemoryRebound(to: sockaddr.self, capacity: 1) {
                bind(recvFd, $0, socklen_t(MemoryLayout<sockaddr_in>.size))
            }
        }
        guard bound == 0 else {
            Darwin.close(recvFd)
            return
        }
        var timeout = timeval(tv_sec: 1, tv_usec: 0)
        _ = setsockopt(recvFd, SOL_SOCKET, SO_RCVTIMEO, &timeout, socklen_t(MemoryLayout<timeval>.size))
        udpFd = recvFd
        let thread = Thread { [weak self] in self?.discoveryLoop(recvFd) }
        thread.name = "emmaus-sync-discovery"
        thread.start()
        discoveryThread = thread

        let announce = Thread { [weak self] in self?.announceLoop() }
        announce.name = "emmaus-sync-announce"
        announce.start()
        announceThread = announce
    }

    private func discoveryLoop(_ fd: Int32) {
        var buffer = [UInt8](repeating: 0, count: 4096)
        while running {
            var from = sockaddr_in()
            var fromLen = socklen_t(MemoryLayout<sockaddr_in>.size)
            let count = buffer.withUnsafeMutableBytes { raw -> Int in
                withUnsafeMutablePointer(to: &from) { fromPtr in
                    fromPtr.withMemoryRebound(to: sockaddr.self, capacity: 1) {
                        recvfrom(fd, raw.baseAddress, raw.count, 0, $0, &fromLen)
                    }
                }
            }
            if count <= 0 {
                if !running { break }
                continue
            }
            let data = Data(buffer.prefix(count))
            guard let obj = SyncJSON.parse(data: data),
                  obj["app"] as? String == "emmaus-sync",
                  SyncJSON.int(obj["version"]) == 1 else { continue }
            let id = obj["deviceId"] as? String ?? ""
            guard !id.isEmpty, id != store.deviceId else { continue }
            let port = SyncJSON.int(obj["port"])
            guard (1...65535).contains(port) else { continue }
            var hostBuf = [CChar](repeating: 0, count: Int(INET_ADDRSTRLEN))
            var sin = from.sin_addr
            _ = withUnsafePointer(to: &sin) { ptr in
                ptr.withMemoryRebound(to: CChar.self, capacity: MemoryLayout<in_addr>.size) {
                    inet_ntop(AF_INET, $0, &hostBuf, socklen_t(INET_ADDRSTRLEN))
                }
            }
            let host = String(cString: hostBuf)
            let peer = NearbyPeer(
                deviceId: id,
                name: (obj["deviceName"] as? String).flatMap { $0.isEmpty ? nil : $0 } ?? "Device",
                host: host, port: port, lastSeen: Int64(Date().timeIntervalSince1970 * 1000)
            )
            peersLock.lock()
            peers[id] = peer
            let now = Int64(Date().timeIntervalSince1970 * 1000)
            peers = peers.filter { now - $0.value.lastSeen <= 9000 }
            let list = peers.values.sorted { $0.name.lowercased() < $1.name.lowercased() }
            peersLock.unlock()
            dispatchPeers(list)
        }
    }

    private func announceLoop() {
        let fd = socket(AF_INET, SOCK_DGRAM, 0)
        guard fd >= 0 else { return }
        var one: Int32 = 1
        _ = setsockopt(fd, SOL_SOCKET, SO_BROADCAST, &one, socklen_t(MemoryLayout<Int32>.size))
        defer { Darwin.close(fd) }
        var target = sockaddr_in()
        target.sin_len = UInt8(MemoryLayout<sockaddr_in>.size)
        target.sin_family = sa_family_t(AF_INET)
        target.sin_port = UInt16(45678).bigEndian
        target.sin_addr = in_addr(s_addr: inet_addr("255.255.255.255"))
        while running {
            let port = serverPort
            if port > 0 {
                let obj: [String: Any] = [
                    "app": "emmaus-sync", "version": 1,
                    "deviceId": store.deviceId, "deviceName": store.deviceName,
                    "port": port
                ]
                if let data = try? JSONSerialization.data(withJSONObject: obj) {
                    _ = data.withUnsafeBytes { raw in
                        withUnsafePointer(to: &target) { ptr in
                            ptr.withMemoryRebound(to: sockaddr.self, capacity: 1) {
                                sendto(fd, raw.baseAddress, raw.count, 0, $0, socklen_t(MemoryLayout<sockaddr_in>.size))
                            }
                        }
                    }
                }
            }
            Thread.sleep(forTimeInterval: 2.0)
        }
    }

    // MARK: Framing

    private func sendFrame(_ fd: Int32, _ obj: [String: Any]) -> Bool {
        let data = Data(SyncJSON.canonical(obj).utf8)
        var length = UInt32(data.count).bigEndian
        let header = Data(bytes: &length, count: 4)
        return sendAll(fd, header) && sendAll(fd, data)
    }

    private func sendAll(_ fd: Int32, _ data: Data) -> Bool {
        data.withUnsafeBytes { raw -> Bool in
            guard let base = raw.baseAddress else { return true }
            var sent = 0
            while sent < raw.count {
                let n = Darwin.send(fd, base.advanced(by: sent), raw.count - sent, 0)
                if n <= 0 { return false }
                sent += n
            }
            return true
        }
    }

    private func recvExact(_ fd: Int32, _ count: Int) -> Data? {
        var data = Data(count: count)
        let ok = data.withUnsafeMutableBytes { raw -> Bool in
            guard let base = raw.baseAddress else { return true }
            var got = 0
            while got < count {
                let n = Darwin.recv(fd, base.advanced(by: got), count - got, 0)
                if n <= 0 { return false }
                got += n
            }
            return true
        }
        return ok ? data : nil
    }

    private func recvFrame(_ fd: Int32) -> [String: Any]? {
        guard let header = recvExact(fd, 4) else { return nil }
        let length = header.withUnsafeBytes { $0.loadUnaligned(as: UInt32.self) }.bigEndian
        guard length > 0, length <= 128 * 1024 * 1024 else { return nil }
        guard let body = recvExact(fd, Int(length)) else { return nil }
        return SyncJSON.parse(data: body)
    }

    private func sendSecure(_ fd: Int32, key: Data, _ inner: [String: Any]) -> Bool {
        let plain = Data(SyncJSON.canonical(inner).utf8)
        let sealed = SyncCrypto.seal(key: key, plaintext: plain)
        return sendFrame(fd, ["type": "secure", "n": sealed["n"] ?? "", "c": sealed["c"] ?? ""])
    }

    private func openSecure(_ key: Data, _ frame: [String: Any]) -> [String: Any]? {
        guard frame["type"] as? String == "secure",
              let n = frame["n"] as? String, let c = frame["c"] as? String,
              let plain = SyncCrypto.open(key: key, sealed: ["n": n, "c": c]) else { return nil }
        return SyncJSON.parse(data: plain)
    }

    // MARK: Handshake helpers

    private func helloTranscript(_ hello: [String: Any]) -> Data {
        var copy = hello
        copy.removeValue(forKey: "sig")
        return Data(SyncJSON.canonical(copy).utf8)
    }

    private func makeHello(payload: [String: Any], ephemeralPublicX509: String, nonce: String) -> [String: Any] {
        var hello: [String: Any] = [
            "type": "hello", "version": 1,
            "deviceId": store.deviceId, "deviceName": store.deviceName,
            "pubKey": store.identity.publicKeyBase64,
            "ephemeral": ephemeralPublicX509,
            "nonce": nonce,
            "snapshotIds": payload["snapshotIds"] ?? [String]()
        ]
        let sig = SyncCrypto.sign(store.identity, helloTranscript(hello))
        hello["sig"] = sig
        return hello
    }

    private struct Handshake {
        let peerId: String
        let peerName: String
        let pubKey: String
        let trusted: Bool
    }

    private func verifyHello(_ remote: [String: Any]) -> Handshake? {
        guard remote["type"] as? String == "hello", SyncJSON.int(remote["version"]) == 1 else { return nil }
        let peerId = remote["deviceId"] as? String ?? ""
        guard !peerId.isEmpty, peerId != store.deviceId else { return nil }
        let rawPeerName = (remote["deviceName"] as? String).flatMap { $0.isEmpty ? nil : $0 } ?? "Device"
        let peerName = String(rawPeerName.prefix(60))
        guard let pubKey = remote["pubKey"] as? String, !pubKey.isEmpty,
              let eph = remote["ephemeral"] as? String, !eph.isEmpty,
              let nonce = remote["nonce"] as? String, !nonce.isEmpty,
              let sig = remote["sig"] as? String, !sig.isEmpty else { return nil }
        guard SyncCrypto.verify(publicKeyBase64: pubKey, data: helloTranscript(remote), signatureBase64: sig) else { return nil }
        return Handshake(peerId: peerId, peerName: peerName, pubKey: pubKey, trusted: store.isTrusted(deviceId: peerId, publicKey: pubKey))
    }

    private func deriveSessionKey(_ ephemeral: P256.KeyAgreement.PrivateKey, remoteHello: [String: Any], localNonce: String) -> Data? {
        guard let remoteEph = remoteHello["ephemeral"] as? String, let shared = SyncCrypto.ecdh(privateKey: ephemeral, publicKeyBase64: remoteEph) else { return nil }
        let nonceA = remoteHello["nonce"] as? String ?? ""
        let info = Data(("emmaus-nearby-v1|" + [nonceA, localNonce].sorted().joined(separator: "|")).utf8)
        return SyncCrypto.hkdfSha256(ikm: shared, salt: Data(), info: info, length: 32)
    }

    // MARK: Client and server

    private func runClient(host: String, port: Int) {
        let fd = socket(AF_INET, SOCK_STREAM, 0)
        guard fd >= 0 else { dispatchFailed("Could not open a network socket"); return }
        setNoSigPipe(fd)
        defer { Darwin.close(fd) }
        var timeout = timeval(tv_sec: 30, tv_usec: 0)
        _ = setsockopt(fd, SOL_SOCKET, SO_RCVTIMEO, &timeout, socklen_t(MemoryLayout<timeval>.size))
        _ = setsockopt(fd, SOL_SOCKET, SO_SNDTIMEO, &timeout, socklen_t(MemoryLayout<timeval>.size))
        var addr = sockaddr_in()
        addr.sin_len = UInt8(MemoryLayout<sockaddr_in>.size)
        addr.sin_family = sa_family_t(AF_INET)
        addr.sin_port = UInt16(port).bigEndian
        let parsed = withUnsafeMutablePointer(to: &addr.sin_addr) { ptr in
            ptr.withMemoryRebound(to: CChar.self, capacity: 4) { inet_pton(AF_INET, host, $0) }
        }
        guard parsed == 1 else { dispatchFailed("Invalid host address"); return }
        let rc = withUnsafePointer(to: &addr) {
            $0.withMemoryRebound(to: sockaddr.self, capacity: 1) {
                Darwin.connect(fd, $0, socklen_t(MemoryLayout<sockaddr_in>.size))
            }
        }
        guard rc == 0 else { dispatchFailed("Could not reach the other device"); return }

        dispatchProgress("Connecting to \(host)…")
        let payload = store.buildPayload()
        let ephemeral = P256.KeyAgreement.PrivateKey()
        let nonce = SyncCrypto.randomBytes(16).base64EncodedString()
        let ephPub = SyncCrypto.x509(ephemeral.publicKey.x963Representation).base64EncodedString()
        guard sendFrame(fd, makeHello(payload: payload, ephemeralPublicX509: ephPub, nonce: nonce)),
              let remoteHello = recvFrame(fd),
              let handshake = verifyHello(remoteHello),
              let sessionKey = deriveSessionKey(ephemeral, remoteHello: remoteHello, localNonce: nonce) else {
            dispatchFailed("The other device sent an invalid handshake")
            return
        }
        let session = NearbySession(
            role: "client", peerId: handshake.peerId, peerName: handshake.peerName,
            sas: SyncCrypto.sasCode(sessionKey: sessionKey), trusted: handshake.trusted, publicKey: handshake.pubKey
        )
        if !session.trusted {
            onMain { [weak self] in self?.listener?.onConfirm(session) }
            if !session.awaitConfirm() {
                _ = sendFrame(fd, ["type": "cancel"])
                dispatchProgress("Sync cancelled")
                return
            }
        }
        guard sendFrame(fd, ["type": "confirm", "ok": true]) else { dispatchFailed("The other device stopped"); return }
        guard let confirm = recvFrame(fd), confirm["type"] as? String == "confirm", SyncJSON.bool(confirm["ok"]) else {
            dispatchFailed("Sync was cancelled by \(session.peerName)")
            return
        }
        dispatchProgress("Waiting for \(session.peerName)…")
        guard let frame = recvFrame(fd), let message = openSecure(sessionKey, frame),
              let remotePayload = message["payload"] as? [String: Any] else {
            dispatchFailed("Could not decrypt the sync data")
            return
        }
        let plan = store.planFromPayload(remotePayload)
        session.plan = plan
        onMain { [weak self] in self?.listener?.onPlanReady(session, plan: plan) }
        guard let resolutions = session.awaitResolutions() else {
            _ = sendSecure(fd, key: sessionKey, ["type": "cancel"])
            dispatchProgress("Sync cancelled")
            return
        }
        guard let merged = store.applyPlan(plan, resolutions: resolutions) else {
            dispatchFailed("Could not save synced data")
            return
        }
        let snapshotId = SyncDoc.hash(merged)
        guard sendSecure(fd, key: sessionKey, ["type": "merged", "doc": merged, "snapshotId": snapshotId]),
              let okFrame = recvFrame(fd), let ok = openSecure(sessionKey, okFrame), ok["type"] as? String == "ok" else {
            dispatchFailed("\(session.peerName) could not save the merged data")
            return
        }
        store.rememberPaired(deviceId: session.peerId, name: session.peerName, publicKey: session.publicKey)
        dispatchCompleted("Synced with \(session.peerName)")
    }

    private func handleServer(_ fd: Int32) {
        var timeout = timeval(tv_sec: 30, tv_usec: 0)
        _ = setsockopt(fd, SOL_SOCKET, SO_RCVTIMEO, &timeout, socklen_t(MemoryLayout<timeval>.size))
        _ = setsockopt(fd, SOL_SOCKET, SO_SNDTIMEO, &timeout, socklen_t(MemoryLayout<timeval>.size))
        guard let remoteHello = recvFrame(fd), let handshake = verifyHello(remoteHello) else {
            _ = sendFrame(fd, ["type": "cancel"])
            return
        }
        let payload = store.buildPayload()
        let ephemeral = P256.KeyAgreement.PrivateKey()
        let nonce = SyncCrypto.randomBytes(16).base64EncodedString()
        let ephPub = SyncCrypto.x509(ephemeral.publicKey.x963Representation).base64EncodedString()
        guard sendFrame(fd, makeHello(payload: payload, ephemeralPublicX509: ephPub, nonce: nonce)),
              let sessionKey = deriveSessionKey(ephemeral, remoteHello: remoteHello, localNonce: nonce) else {
            _ = sendFrame(fd, ["type": "cancel"])
            return
        }
        let session = NearbySession(
            role: "server", peerId: handshake.peerId, peerName: handshake.peerName,
            sas: SyncCrypto.sasCode(sessionKey: sessionKey), trusted: handshake.trusted, publicKey: handshake.pubKey
        )
        if !session.trusted {
            onMain { [weak self] in self?.listener?.onConfirm(session) }
            if !session.awaitConfirm() {
                _ = sendFrame(fd, ["type": "cancel"])
                return
            }
        }
        guard sendFrame(fd, ["type": "confirm", "ok": true]) else { return }
        guard let clientConfirm = recvFrame(fd), clientConfirm["type"] as? String == "confirm", SyncJSON.bool(clientConfirm["ok"]) else {
            dispatchFailed("Sync was cancelled by \(session.peerName)")
            return
        }
        dispatchProgress("Syncing with \(session.peerName)…")
        guard sendSecure(fd, key: sessionKey, ["type": "payload", "payload": payload]) else { return }
        guard let frame = recvFrame(fd), let mergedMessage = openSecure(sessionKey, frame),
              mergedMessage["type"] as? String == "merged",
              let merged = mergedMessage["doc"] as? [String: Any] else {
            dispatchProgress("Sync cancelled by \(session.peerName)")
            return
        }
        let snapshotId = mergedMessage["snapshotId"] as? String ?? ""
        if store.applyMergedDoc(merged, peerId: handshake.peerId, peerName: handshake.peerName, peerPublicKey: handshake.pubKey, mergedSnapshotId: snapshotId) {
            _ = sendSecure(fd, key: sessionKey, ["type": "ok"])
            dispatchCompleted("Synced with \(session.peerName)")
        } else {
            _ = sendSecure(fd, key: sessionKey, ["type": "error"])
            dispatchFailed("Could not save synced data")
        }
    }

    // MARK: Local IP

    static func localIPv4() -> String {
        var address: String?
        var ifaddr: UnsafeMutablePointer<ifaddrs>?
        guard getifaddrs(&ifaddr) == 0, let first = ifaddr else { return "127.0.0.1" }
        defer { freeifaddrs(ifaddr) }
        var ptr: UnsafeMutablePointer<ifaddrs>? = first
        while let current = ptr {
            defer { ptr = current.pointee.ifa_next }
            guard let sa = current.pointee.ifa_addr, sa.pointee.sa_family == UInt8(AF_INET) else { continue }
            let flags = Int32(current.pointee.ifa_flags)
            if (flags & IFF_LOOPBACK) != 0 || (flags & IFF_UP) == 0 { continue }
            var host = [CChar](repeating: 0, count: Int(NI_MAXHOST))
            if getnameinfo(sa, socklen_t(sa.pointee.sa_len), &host, socklen_t(host.count), nil, 0, NI_NUMERICHOST) == 0 {
                let text = String(cString: host)
                if !text.isEmpty && !text.hasPrefix("169.254.") {
                    address = text
                    break
                }
            }
        }
        return address ?? "127.0.0.1"
    }
}
