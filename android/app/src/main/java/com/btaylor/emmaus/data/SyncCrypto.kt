package com.btaylor.emmaus.data

import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.PublicKey
import java.security.SecureRandom
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * End-to-end encryption primitives for Emmaus Sync: P-256 identity keys and
 * ephemeral ECDH, ECDSA signatures, HKDF-SHA256, AES-256-GCM, a human-readable
 * sync key (base32 + QR), and the sync-file envelope. Java standard crypto only,
 * available on Android API 26+ and the JVM desktop app.
 */
object SyncCrypto {
    private val random = SecureRandom()

    data class Identity(val privateKey: String, val publicKey: String)
    data class Invite(val host: String, val port: Int, val deviceId: String)

    private const val BASE32 = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"

    fun newIdentity(): Identity {
        val kp = newP256()
        return Identity(b64(kp.private.encoded), b64(kp.public.encoded))
    }

    fun newP256(): KeyPair {
        val gen = KeyPairGenerator.getInstance("EC")
        gen.initialize(ECGenParameterSpec("secp256r1"), random)
        return gen.generateKeyPair()
    }

    fun decodePublic(b64: String): PublicKey =
        KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(unb64(b64)))

    fun decodePrivate(b64: String): PrivateKey =
        KeyFactory.getInstance("EC").generatePrivate(PKCS8EncodedKeySpec(unb64(b64)))

    fun ecdh(privateKey: PrivateKey, publicKey: PublicKey): ByteArray {
        val ka = KeyAgreement.getInstance("ECDH")
        ka.init(privateKey)
        ka.doPhase(publicKey, true)
        return ka.generateSecret()
    }

    fun hkdfSha256(ikm: ByteArray, salt: ByteArray, info: ByteArray, len: Int): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        val actualSalt = if (salt.isEmpty()) ByteArray(32) else salt
        mac.init(SecretKeySpec(actualSalt, "HmacSHA256"))
        val prk = mac.doFinal(ikm)
        mac.init(SecretKeySpec(prk, "HmacSHA256"))
        val out = ByteArrayOutputStream()
        var t = ByteArray(0)
        var counter = 1
        while (out.size() < len) {
            mac.reset()
            mac.update(t)
            mac.update(info)
            mac.update(counter.toByte())
            t = mac.doFinal()
            out.write(t)
            counter++
        }
        return out.toByteArray().copyOf(len)
    }

    fun sign(privateKey: PrivateKey, data: ByteArray): String {
        val signer = Signature.getInstance("SHA256withECDSA")
        signer.initSign(privateKey)
        signer.update(data)
        return b64(signer.sign())
    }

    fun verify(publicKey: PublicKey, data: ByteArray, signatureB64: String): Boolean {
        return try {
            val verifier = Signature.getInstance("SHA256withECDSA")
            verifier.initVerify(publicKey)
            verifier.update(data)
            verifier.verify(unb64(signatureB64))
        } catch (_: Exception) {
            false
        }
    }

    fun sha256(data: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(data)

    fun randomBytes(n: Int): ByteArray = ByteArray(n).also { random.nextBytes(it) }

    fun b64(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)
    fun unb64(text: String): ByteArray = Base64.getDecoder().decode(text)

    fun newSyncKey(): ByteArray = randomBytes(32)

    fun encodeSyncKey(key: ByteArray): String {
        val encoded = base32Encode(key)
        val groups = encoded.chunked(4)
        return (listOf("EMMAUS") + groups).joinToString("-")
    }

    fun decodeSyncKey(text: String): ByteArray? {
        var raw = text.trim().uppercase()
        if (raw.startsWith("EMMAUS-")) raw = raw.removePrefix("EMMAUS-")
        val cleaned = raw.filter { it in BASE32 }
        if (cleaned.length < 52) return null
        return try {
            base32Decode(cleaned).takeIf { it.size == 32 }
        } catch (_: Exception) {
            null
        }
    }

    fun syncKeyQr(key: ByteArray): String = "emmaus-sync-key:${base32Encode(key)}"

    fun parseSyncKeyQr(text: String): ByteArray? {
        val trimmed = text.trim()
        val body = if (trimmed.startsWith("emmaus-sync-key:", true)) trimmed.substringAfter(":") else trimmed
        return decodeSyncKey(body)
    }

    private fun base32Encode(bytes: ByteArray): String {
        val sb = StringBuilder()
        var buffer = 0L
        var bits = 0
        for (byte in bytes) {
            buffer = (buffer shl 8) or (byte.toLong() and 0xFF)
            bits += 8
            while (bits >= 5) {
                bits -= 5
                sb.append(BASE32[((buffer shr bits) and 0x1F).toInt()])
            }
        }
        if (bits > 0) sb.append(BASE32[((buffer shl (5 - bits)) and 0x1F).toInt()])
        return sb.toString()
    }

    private fun base32Decode(text: String): ByteArray {
        val out = ByteArrayOutputStream()
        var buffer = 0L
        var bits = 0
        for (ch in text) {
            val v = BASE32.indexOf(ch)
            if (v < 0) continue
            buffer = (buffer shl 5) or v.toLong()
            bits += 5
            if (bits >= 8) {
                bits -= 8
                out.write(((buffer shr bits) and 0xFF).toInt())
            }
        }
        return out.toByteArray()
    }

    fun seal(key: ByteArray, plaintext: ByteArray): JSONObject {
        val nonce = randomBytes(12)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
        val ciphertext = cipher.doFinal(plaintext)
        return JSONObject().put("n", b64(nonce)).put("c", b64(ciphertext))
    }

    fun open(key: ByteArray, sealed: JSONObject): ByteArray? {
        return try {
            val nonce = unb64(sealed.getString("n"))
            val ciphertext = unb64(sealed.getString("c"))
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
            cipher.doFinal(ciphertext)
        } catch (_: Exception) {
            null
        }
    }

    fun gzip(data: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        GZIPOutputStream(out).use { it.write(data) }
        return out.toByteArray()
    }

    fun gunzip(data: ByteArray): ByteArray? {
        return try {
            GZIPInputStream(ByteArrayInputStream(data)).use { it.readBytes() }
        } catch (_: Exception) {
            null
        }
    }

    fun sasCode(sessionKey: ByteArray): String {
        val digest = sha256(("emmaus-sas-v1|".toByteArray(Charsets.UTF_8) + sessionKey))
        val value = ((digest[0].toLong() and 0xFF) shl 24) or ((digest[1].toLong() and 0xFF) shl 16) or
            ((digest[2].toLong() and 0xFF) shl 8) or (digest[3].toLong() and 0xFF)
        return "%06d".format(value % 1_000_000L)
    }

    /** AES key for sync files/folders derived from the 256-bit sync key. */
    fun fileKey(syncKey: ByteArray): ByteArray = hkdfSha256(syncKey, ByteArray(0), "emmaus-sync-envelope-v1".toByteArray(Charsets.UTF_8), 32)

    fun encryptPayload(syncKey: ByteArray, payload: JSONObject): String {
        val plain = SyncDoc.canonical(payload).toByteArray(Charsets.UTF_8)
        val sealed = seal(fileKey(syncKey), plain)
        return JSONObject()
            .put("format", "emmaus-sync-file")
            .put("version", 1)
            .put("nonce", sealed.getString("n"))
            .put("data", sealed.getString("c"))
            .toString()
    }

    fun decryptPayload(syncKey: ByteArray, text: String): JSONObject? {
        return try {
            val root = JSONObject(text)
            if (root.optString("format") != "emmaus-sync-file") return null
            if (root.optInt("version", 0) != 1) return null
            val sealed = JSONObject().put("n", root.getString("nonce")).put("c", root.getString("data"))
            val plain = open(fileKey(syncKey), sealed) ?: return null
            JSONObject(String(plain, Charsets.UTF_8))
        } catch (_: Exception) {
            null
        }
    }

    fun encodeInvite(host: String, port: Int, deviceId: String): String {
        val raw = JSONObject().put("v", 1).put("host", host).put("port", port).put("id", deviceId).toString()
        return "emmaus-sync:v1:" + b64(raw.toByteArray(Charsets.UTF_8)).trimEnd('=')
    }

    fun parseInvite(text: String): Invite? {
        return try {
            val trimmed = text.trim()
            if (!trimmed.startsWith("emmaus-sync:v1:")) return null
            var body = trimmed.substringAfter("emmaus-sync:v1:")
            while (body.length % 4 != 0) body += "="
            val raw = String(unb64(body), Charsets.UTF_8)
            val root = JSONObject(raw)
            val host = root.optString("host").trim()
            val port = root.optInt("port", 0)
            if (host.isEmpty() || port !in 1..65535) return null
            Invite(host, port, root.optString("id"))
        } catch (_: Exception) {
            null
        }
    }

    fun urlEncode(s: String): String = URLEncoder.encode(s, "UTF-8")
    fun urlDecode(s: String): String = URLDecoder.decode(s, "UTF-8")
}
