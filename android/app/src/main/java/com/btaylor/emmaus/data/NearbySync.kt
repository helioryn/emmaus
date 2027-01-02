package com.btaylor.emmaus.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Account-free Nearby Sync: local-network discovery, a signed ECDH handshake
 * with a 6-digit confirmation code, and an encrypted exchange of sync documents
 * with diff-merge. The device that initiates selects the peer and resolves any
 * conflicts; the other device confirms the pairing code and receives the merged
 * document. No internet, no server, no account.
 */
class NearbySync(private val store: SyncStore, private val listener: Listener) {
    interface Listener {
        fun onPeersChanged(peers: List<Peer>)
        fun onConfirm(session: NearbySession)
        fun onPlanReady(session: NearbySession, plan: MergePlan)
        fun onCompleted(message: String)
        fun onFailed(message: String)
        fun onProgress(message: String)
    }

    data class Peer(val deviceId: String, val name: String, val host: String, val port: Int, val lastSeen: Long)

    class NearbySession(
        val role: String,
        val peerId: String,
        val peerName: String,
        val sas: String,
        val trusted: Boolean,
        val publicKey: String
    ) {
        private val confirmLatch = CountDownLatch(1)
        private val planLatch = CountDownLatch(1)
        @Volatile private var confirmed: Boolean? = null
        @Volatile private var resolutions: Map<String, Pair<String, String?>>? = null
        @Volatile var plan: MergePlan? = null

        fun confirm() {
            if (confirmed == null) confirmed = true
            confirmLatch.countDown()
        }

        fun cancel() {
            if (confirmed == null) confirmed = false
            resolutions = null
            confirmLatch.countDown()
            planLatch.countDown()
        }

        fun applyResolutions(values: Map<String, Pair<String, String?>>) {
            resolutions = values
            planLatch.countDown()
        }

        internal fun awaitConfirm(): Boolean {
            confirmLatch.await(120, TimeUnit.SECONDS)
            return confirmed == true
        }

        internal fun awaitResolutions(): Map<String, Pair<String, String?>>? {
            planLatch.await(300, TimeUnit.SECONDS)
            return resolutions
        }
    }

    private val running = AtomicBoolean(false)
    @Volatile private var serverSocket: ServerSocket? = null
    @Volatile private var udpSocket: DatagramSocket? = null
    private var acceptThread: Thread? = null
    private var discoveryThread: Thread? = null
    private var publisherThread: Thread? = null
    private val clientExecutor = Executors.newCachedThreadPool()
    private val peers = LinkedHashMap<String, Peer>()

    val serverPort: Int get() = serverSocket?.localPort ?: 0

    fun invite(): String? {
        val port = serverPort
        if (port <= 0) return null
        return SyncCrypto.encodeInvite(localIpv4(), port, store.config.deviceId)
    }

    fun start() {
        if (!running.compareAndSet(false, true)) return
        try {
            val ss = ServerSocket()
            ss.reuseAddress = true
            ss.bind(InetSocketAddress(0))
            serverSocket = ss
            acceptThread = Thread({ acceptLoop(ss) }, "emmaus-sync-server").apply { isDaemon = true; start() }
            startDiscovery()
        } catch (e: Exception) {
            running.set(false)
            listener.onFailed("Nearby Sync could not start: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    fun stop() {
        if (!running.compareAndSet(true, false)) return
        try { serverSocket?.close() } catch (_: Exception) {}
        serverSocket = null
        try { udpSocket?.close() } catch (_: Exception) {}
        udpSocket = null
        acceptThread?.interrupt()
        discoveryThread?.interrupt()
        publisherThread?.interrupt()
        synchronized(peers) {
            peers.clear()
        }
        listener.onPeersChanged(emptyList())
    }

    fun connect(host: String, port: Int) {
        val h = host.trim()
        if (h.isEmpty() || port !in 1..65535) {
            listener.onFailed("Invalid sync address")
            return
        }
        clientExecutor.execute { runClient(h, port) }
    }

    fun connectInvite(text: String) {
        val invite = SyncCrypto.parseInvite(text)
        if (invite == null) {
            listener.onFailed("That is not an Emmaus Sync invite")
            return
        }
        connect(invite.host, invite.port)
    }

    private fun startDiscovery() {
        val socket = DatagramSocket(null)
        socket.reuseAddress = true
        socket.broadcast = true
        socket.bind(InetSocketAddress(45678))
        udpSocket = socket
        discoveryThread = Thread({
            val buf = ByteArray(4096)
            while (running.get()) {
                try {
                    socket.soTimeout = 1000
                    val packet = DatagramPacket(buf, buf.size)
                    socket.receive(packet)
                    val text = String(packet.data, packet.offset, packet.length, Charsets.UTF_8)
                    val obj = JSONObject(text)
                    if (obj.optString("app") != "emmaus-sync") continue
                    if (obj.optInt("version") != 1) continue
                    val id = obj.optString("deviceId")
                    if (id.isBlank() || id == store.config.deviceId) continue
                    val port = obj.optInt("port", 0)
                    if (port !in 1..65535) continue
                    val host = packet.address.hostAddress ?: continue
                    synchronized(peers) {
                        peers[id] = Peer(id, obj.optString("deviceName").ifBlank { "Device" }, host, port, System.currentTimeMillis())
                    }
                } catch (_: SocketTimeoutException) {
                    // keep listening
                } catch (_: Exception) {
                    if (!running.get()) break
                }
                prunePeers()
            }
        }, "emmaus-sync-discovery").apply { isDaemon = true; start() }

        publisherThread = Thread({
            val out = DatagramSocket()
            out.broadcast = true
            try {
                while (running.get()) {
                    try {
                        val port = serverPort
                        if (port > 0) {
                            val obj = JSONObject()
                                .put("app", "emmaus-sync").put("version", 1)
                                .put("deviceId", store.config.deviceId)
                                .put("deviceName", store.config.deviceName)
                                .put("port", port)
                            val bytes = obj.toString().toByteArray(Charsets.UTF_8)
                            out.send(DatagramPacket(bytes, bytes.size, InetAddress.getByName("255.255.255.255"), 45678))
                        }
                    } catch (_: Exception) {
                        // Try again next interval; a missing network is not fatal.
                    }
                    try { Thread.sleep(2000) } catch (_: InterruptedException) { break }
                }
            } finally {
                try { out.close() } catch (_: Exception) {}
            }
        }, "emmaus-sync-announce").apply { isDaemon = true; start() }
    }

    private fun prunePeers() {
        val now = System.currentTimeMillis()
        val changed: Boolean
        val snapshot: List<Peer>
        synchronized(peers) {
            val before = peers.size
            peers.entries.removeAll { now - it.value.lastSeen > 9000 }
            changed = before != peers.size
            snapshot = peers.values.sortedBy { it.name.lowercase() }
        }
        if (changed) listener.onPeersChanged(snapshot)
    }

    private fun notifyPeers() {
        val snapshot = synchronized(peers) { peers.values.sortedBy { it.name.lowercase() } }
        listener.onPeersChanged(snapshot)
    }

    private fun acceptLoop(ss: ServerSocket) {
        while (running.get()) {
            try {
                val socket = ss.accept()
                Thread({ handleServer(socket) }, "emmaus-sync-peer").apply { isDaemon = true; start() }
            } catch (_: Exception) {
                if (!running.get()) break
            }
        }
    }

    private fun makeHello(payload: JSONObject, ephemeralPublic: String, nonce: String): JSONObject {
        val hello = JSONObject()
            .put("type", "hello")
            .put("version", 1)
            .put("deviceId", store.config.deviceId)
            .put("deviceName", store.config.deviceName)
            .put("pubKey", store.identity.publicKey)
            .put("ephemeral", ephemeralPublic)
            .put("nonce", nonce)
            .put("snapshotIds", payload.optJSONArray("snapshotIds") ?: JSONArray())
        val transcript = helloTranscript(hello)
        hello.put("sig", SyncCrypto.sign(SyncCrypto.decodePrivate(store.identity.privateKey), transcript))
        return hello
    }

    private fun helloTranscript(hello: JSONObject): ByteArray {
        val copy = JSONObject()
        for (k in hello.keys()) if (k != "sig") copy.put(k, hello.opt(k))
        return SyncDoc.canonical(copy).toByteArray(Charsets.UTF_8)
    }

    private data class Handshake(val peerId: String, val peerName: String, val pubKey: String, val sessionKey: ByteArray, val sas: String, val trusted: Boolean)

    private fun verifyHello(remote: JSONObject): Handshake? {
        if (remote.optString("type") != "hello" || remote.optInt("version") != 1) return null
        val peerId = remote.optString("deviceId")
        if (peerId.isBlank() || peerId == store.config.deviceId) return null
        val peerName = remote.optString("deviceName").ifBlank { "Device" }.take(60)
        val pubB64 = remote.optString("pubKey")
        val ephB64 = remote.optString("ephemeral")
        val nonce = remote.optString("nonce")
        val sig = remote.optString("sig")
        if (pubB64.isBlank() || ephB64.isBlank() || nonce.isBlank() || sig.isBlank()) return null
        val remotePub = try { SyncCrypto.decodePublic(pubB64) } catch (_: Exception) { return null }
        if (!SyncCrypto.verify(remotePub, helloTranscript(remote), sig)) return null
        return Handshake(peerId, peerName, pubB64, ByteArray(0), "", store.isTrusted(peerId, pubB64))
    }

    private fun deriveSession(localEphemeralPrivate: java.security.PrivateKey, remoteHello: JSONObject): ByteArray? {
        return try {
            val remoteEph = SyncCrypto.decodePublic(remoteHello.getString("ephemeral"))
            val shared = SyncCrypto.ecdh(localEphemeralPrivate, remoteEph)
            val nonceA = remoteHello.optString("nonce")
            val nonceB = localNonce
            val info = ("emmaus-nearby-v1|" + listOf(nonceA, nonceB).sorted().joinToString("|")).toByteArray(Charsets.UTF_8)
            SyncCrypto.hkdfSha256(shared, ByteArray(0), info, 32)
        } catch (_: Exception) {
            null
        }
    }

    // The local nonce is per-session, kept in a ThreadLocal because each connection has its own thread.
    private val localNonceHolder = ThreadLocal<String>()
    private val localNonce: String get() = localNonceHolder.get() ?: ""

    private fun runClient(host: String, port: Int) {
        var socket: Socket? = null
        try {
            listener.onProgress("Connecting to $host…")
            socket = Socket()
            socket.connect(InetSocketAddress(host, port), 5000)
            socket.soTimeout = 30000
            val out = DataOutputStream(BufferedOutputStream(socket.getOutputStream()))
            val input = DataInputStream(BufferedInputStream(socket.getInputStream()))

            val payload = store.buildPayload()
            val ephemeral = SyncCrypto.newP256()
            val nonce = SyncCrypto.b64(SyncCrypto.randomBytes(16))
            localNonceHolder.set(nonce)
            sendFrame(out, makeHello(payload, SyncCrypto.b64(ephemeral.public.encoded), nonce))
            val remoteHello = recvFrame(input) ?: throw IllegalStateException("The other device did not answer")
            val baseHandshake = verifyHello(remoteHello) ?: throw IllegalStateException("The other device sent an invalid handshake")
            val sessionKey = deriveSession(ephemeral.private, remoteHello) ?: throw IllegalStateException("Could not agree on a session key")
            val sas = SyncCrypto.sasCode(sessionKey)
            val session = NearbySession("client", baseHandshake.peerId, baseHandshake.peerName, sas, baseHandshake.trusted, baseHandshake.pubKey)
            if (!session.trusted) {
                listener.onConfirm(session)
                if (!session.awaitConfirm()) {
                    sendFrame(out, JSONObject().put("type", "cancel"))
                    return
                }
            }
            sendFrame(out, JSONObject().put("type", "confirm").put("ok", true))
            val serverConfirm = recvFrame(input) ?: throw IllegalStateException("The other device stopped")
            if (serverConfirm.optString("type") != "confirm" || !serverConfirm.optBoolean("ok", false)) {
                listener.onFailed("Sync was cancelled by ${session.peerName}")
                return
            }
            listener.onProgress("Waiting for ${session.peerName}…")
            val securePayload = recvFrame(input) ?: throw IllegalStateException("The other device stopped")
            val payloadMessage = openSecure(sessionKey, securePayload) ?: throw IllegalStateException("Could not decrypt the sync data")
            val remotePayload = payloadMessage.optJSONObject("payload") ?: throw IllegalStateException("Missing sync data")
            val plan = store.planFromPayload(remotePayload)
            session.plan = plan
            if (plan.outcome.conflicts.isEmpty()) {
                // Still show the preview/apply step; the UI decides.
                listener.onPlanReady(session, plan)
                val resolutions = session.awaitResolutions() ?: run {
                    sendSecure(out, sessionKey, JSONObject().put("type", "cancel"))
                    return
                }
                val merged = store.applyPlan(plan, resolutions) ?: throw IllegalStateException("Could not save synced data")
                val snapshotId = SyncDoc.hash(merged)
                sendSecure(out, sessionKey, JSONObject().put("type", "merged").put("doc", merged).put("snapshotId", snapshotId))
                val ok = recvSecure(input, sessionKey)
                if (ok?.optString("type") != "ok") {
                    listener.onFailed("${session.peerName} could not save the merged data")
                    return
                }
                store.rememberPaired(session.peerId, session.peerName, session.publicKey)
                listener.onCompleted("Synced with ${session.peerName}")
            } else {
                listener.onPlanReady(session, plan)
                val resolutions = session.awaitResolutions() ?: run {
                    sendSecure(out, sessionKey, JSONObject().put("type", "cancel"))
                    return
                }
                val merged = store.applyPlan(plan, resolutions) ?: throw IllegalStateException("Could not save synced data")
                val snapshotId = SyncDoc.hash(merged)
                sendSecure(out, sessionKey, JSONObject().put("type", "merged").put("doc", merged).put("snapshotId", snapshotId))
                val ok = recvSecure(input, sessionKey)
                if (ok?.optString("type") != "ok") {
                    listener.onFailed("${session.peerName} could not save the merged data")
                    return
                }
                store.rememberPaired(session.peerId, session.peerName, session.publicKey)
                listener.onCompleted("Synced with ${session.peerName}")
            }
        } catch (e: Exception) {
            listener.onFailed(e.message?.takeIf { it.isNotBlank() } ?: "Nearby Sync failed")
        } finally {
            localNonceHolder.remove()
            try { socket?.close() } catch (_: Exception) {}
        }
    }

    private fun handleServer(socket: Socket) {
        try {
            socket.soTimeout = 30000
            val out = DataOutputStream(BufferedOutputStream(socket.getOutputStream()))
            val input = DataInputStream(BufferedInputStream(socket.getInputStream()))
            val remoteHello = recvFrame(input) ?: return
            val handshake = verifyHello(remoteHello) ?: run {
                sendFrame(out, JSONObject().put("type", "cancel"))
                return
            }
            val payload = store.buildPayload()
            val ephemeral = SyncCrypto.newP256()
            val nonce = SyncCrypto.b64(SyncCrypto.randomBytes(16))
            localNonceHolder.set(nonce)
            sendFrame(out, makeHello(payload, SyncCrypto.b64(ephemeral.public.encoded), nonce))
            val sessionKey = deriveSession(ephemeral.private, remoteHello) ?: run {
                sendFrame(out, JSONObject().put("type", "cancel"))
                return
            }
            val sas = SyncCrypto.sasCode(sessionKey)
            val session = NearbySession("server", handshake.peerId, handshake.peerName, sas, handshake.trusted, handshake.pubKey)
            if (!session.trusted) {
                listener.onConfirm(session)
                if (!session.awaitConfirm()) {
                    sendFrame(out, JSONObject().put("type", "cancel"))
                    return
                }
            }
            sendFrame(out, JSONObject().put("type", "confirm").put("ok", true))
            val clientConfirm = recvFrame(input) ?: return
            if (clientConfirm.optString("type") != "confirm" || !clientConfirm.optBoolean("ok", false)) {
                listener.onFailed("Sync was cancelled by ${session.peerName}")
                return
            }
            listener.onProgress("Syncing with ${session.peerName}…")
            sendSecure(out, sessionKey, JSONObject().put("type", "payload").put("payload", payload))
            val mergedMessage = recvSecure(input, sessionKey)
            if (mergedMessage == null || mergedMessage.optString("type") != "merged") {
                listener.onProgress("Sync cancelled by ${session.peerName}")
                return
            }
            val merged = mergedMessage.optJSONObject("doc") ?: return
            val snapshotId = mergedMessage.optString("snapshotId")
            if (!store.applyMergedDoc(merged, handshake.peerId, handshake.peerName, handshake.pubKey, snapshotId)) {
                sendSecure(out, sessionKey, JSONObject().put("type", "error"))
                listener.onFailed("Could not save synced data")
                return
            }
            sendSecure(out, sessionKey, JSONObject().put("type", "ok"))
            listener.onCompleted("Synced with ${session.peerName}")
        } catch (_: Exception) {
            // Connection-level failures are silent on the listener side; the other device reports them.
        } finally {
            localNonceHolder.remove()
            try { socket.close() } catch (_: Exception) {}
        }
    }

    private fun sendFrame(out: DataOutputStream, obj: JSONObject) {
        val bytes = obj.toString().toByteArray(Charsets.UTF_8)
        out.writeInt(bytes.size)
        out.write(bytes)
        out.flush()
    }

    private fun recvFrame(input: DataInputStream): JSONObject? {
        return try {
            val len = input.readInt()
            if (len <= 0 || len > 128 * 1024 * 1024) return null
            val bytes = ByteArray(len)
            input.readFully(bytes)
            JSONObject(String(bytes, Charsets.UTF_8))
        } catch (_: Exception) {
            null
        }
    }

    private fun sendSecure(out: DataOutputStream, key: ByteArray, inner: JSONObject) {
        val bytes = SyncDoc.canonical(inner).toByteArray(Charsets.UTF_8)
        val sealed = SyncCrypto.seal(key, bytes)
        sendFrame(out, JSONObject().put("type", "secure").put("n", sealed.getString("n")).put("c", sealed.getString("c")))
    }

    private fun openSecure(key: ByteArray, frame: JSONObject): JSONObject? {
        if (frame.optString("type") != "secure") return null
        val bytes = SyncCrypto.open(key, JSONObject().put("n", frame.optString("n")).put("c", frame.optString("c"))) ?: return null
        return try {
            JSONObject(String(bytes, Charsets.UTF_8))
        } catch (_: Exception) {
            null
        }
    }

    private fun recvSecure(input: DataInputStream, key: ByteArray): JSONObject? {
        val frame = recvFrame(input) ?: return null
        return openSecure(key, frame)
    }

    private fun localIpv4(): String {
        try {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return "127.0.0.1"
            for (iface in interfaces) {
                if (!iface.isUp || iface.isLoopback) continue
                for (addr in iface.inetAddresses) {
                    if (!addr.isLoopbackAddress && addr.address.size == 4) {
                        val host = addr.hostAddress
                        if (!host.isNullOrBlank()) return host
                    }
                }
            }
        } catch (_: Exception) {
            // fall through
        }
        return "127.0.0.1"
    }
}
