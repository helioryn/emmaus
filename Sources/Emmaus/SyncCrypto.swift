import Foundation
import CryptoKit
import Security

/// End-to-end encryption for Emmaus Sync on macOS: P-256 identity signing
/// keys, ephemeral P-256 ECDH, ECDSA signatures (DER, matching Java), HKDF,
/// AES-256-GCM, a human-readable base32 sync key, and sync-file envelopes.
/// Wire-compatible with the Android/desktop Kotlin implementation.
enum SyncCrypto {
    struct Identity {
        let signingKey: P256.Signing.PrivateKey
        var privateKeyBase64: String { signingKey.rawRepresentation.base64EncodedString() }
        var publicKeyBase64: String { SyncCrypto.x509(signingKey.publicKey.x963Representation).base64EncodedString() }
    }

    struct Invite {
        let host: String
        let port: Int
        let deviceId: String
    }

    private static let base32Alphabet = Array("ABCDEFGHIJKLMNOPQRSTUVWXYZ234567")

    // MARK: Keys and X.509 wrappers

    static func newIdentity() -> Identity {
        Identity(signingKey: P256.Signing.PrivateKey())
    }

    static func identity(privateKeyBase64: String, publicKeyBase64: String) -> Identity? {
        guard let raw = Data(base64Encoded: privateKeyBase64),
              let key = try? P256.Signing.PrivateKey(rawRepresentation: raw) else { return nil }
        _ = publicKeyBase64
        return Identity(signingKey: key)
    }

    /// Wrap a 65-byte uncompressed P-256 point in X.509 SubjectPublicKeyInfo.
    static func x509(_ x963: Data) -> Data {
        let prefix = Data([
            0x30, 0x59, 0x30, 0x13, 0x06, 0x07, 0x2a, 0x86, 0x48, 0xce, 0x3d, 0x02, 0x01,
            0x06, 0x08, 0x2a, 0x86, 0x48, 0xce, 0x3d, 0x03, 0x01, 0x07, 0x03, 0x42, 0x00
        ])
        return prefix + x963
    }

    /// Extract the 65-byte uncompressed point from an X.509 P-256 public key.
    static func point(fromX509 data: Data) -> Data? {
        guard data.count >= 65 else { return nil }
        return data.suffix(65)
    }

    static func publicKey(x509Base64: String) -> P256.Signing.PublicKey? {
        guard let data = Data(base64Encoded: x509Base64), let point = point(fromX509: data) else { return nil }
        return try? P256.Signing.PublicKey(x963Representation: point)
    }

    static func agreementPublicKey(x509Base64: String) -> P256.KeyAgreement.PublicKey? {
        guard let data = Data(base64Encoded: x509Base64), let point = point(fromX509: data) else { return nil }
        return try? P256.KeyAgreement.PublicKey(x963Representation: point)
    }

    // MARK: Sign / verify / ECDH

    static func sign(_ identity: Identity, _ data: Data) -> String {
        guard let signature = try? identity.signingKey.signature(for: data) else { return "" }
        return signature.derRepresentation.base64EncodedString()
    }

    static func verify(publicKeyBase64: String, data: Data, signatureBase64: String) -> Bool {
        guard let publicKey = publicKey(x509Base64: publicKeyBase64),
              let signatureData = Data(base64Encoded: signatureBase64),
              let signature = try? P256.Signing.ECDSASignature(derRepresentation: signatureData) else { return false }
        return publicKey.isValidSignature(signature, for: data)
    }

    static func ecdh(privateKey: P256.KeyAgreement.PrivateKey, publicKeyBase64: String) -> Data? {
        guard let publicKey = agreementPublicKey(x509Base64: publicKeyBase64) else { return nil }
        guard let secret = try? privateKey.sharedSecretFromKeyAgreement(with: publicKey) else { return nil }
        return secret.withUnsafeBytes { Data($0) }
    }

    static func hkdfSha256(ikm: Data, salt: Data = Data(), info: Data, length: Int = 32) -> Data {
        let key = HKDF<SHA256>.deriveKey(
            inputKeyMaterial: SymmetricKey(data: ikm),
            salt: salt,
            info: info,
            outputByteCount: length
        )
        return key.withUnsafeBytes { Data($0) }
    }

    // MARK: Random, base64, hashing

    static func randomBytes(_ count: Int) -> Data {
        var bytes = [UInt8](repeating: 0, count: count)
        _ = SecRandomCopyBytes(kSecRandomDefault, count, &bytes)
        return Data(bytes)
    }

    static func sha256(_ data: Data) -> Data {
        Data(SHA256.hash(data: data))
    }

    static func hex(_ data: Data) -> String {
        data.map { String(format: "%02x", $0) }.joined()
    }

    // MARK: Sync key (base32 groups) and QR text

    static func newSyncKey() -> Data { randomBytes(32) }

    static func encodeSyncKey(_ key: Data) -> String {
        let encoded = base32Encode(key)
        var groups: [String] = ["EMMAUS"]
        var index = encoded.startIndex
        while index < encoded.endIndex {
            let end = encoded.index(index, offsetBy: 4, limitedBy: encoded.endIndex) ?? encoded.endIndex
            groups.append(String(encoded[index..<end]))
            index = end
        }
        return groups.joined(separator: "-")
    }

    static func decodeSyncKey(_ text: String) -> Data? {
        var raw = text.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
        if raw.hasPrefix("EMMAUS-") { raw.removeFirst("EMMAUS-".count) }
        let cleaned = raw.filter { base32Alphabet.contains($0) }
        guard cleaned.count >= 52, let data = base32Decode(cleaned), data.count == 32 else { return nil }
        return data
    }

    static func syncKeyQr(_ key: Data) -> String { "emmaus-sync-key:\(base32Encode(key))" }

    static func parseSyncKeyQr(_ text: String) -> Data? {
        let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
        if trimmed.lowercased().hasPrefix("emmaus-sync-key:") {
            return decodeSyncKey(String(trimmed.dropFirst("emmaus-sync-key:".count)))
        }
        return decodeSyncKey(trimmed)
    }

    private static func base32Encode(_ data: Data) -> String {
        var out = ""
        var buffer: UInt64 = 0
        var bits = 0
        for byte in data {
            buffer = (buffer << 8) | UInt64(byte)
            bits += 8
            while bits >= 5 {
                bits -= 5
                out.append(base32Alphabet[Int((buffer >> UInt64(bits)) & 0x1F)])
            }
        }
        if bits > 0 {
            out.append(base32Alphabet[Int((buffer << UInt64(5 - bits)) & 0x1F)])
        }
        return out
    }

    private static func base32Decode(_ text: String) -> Data? {
        var out = Data()
        var buffer: UInt64 = 0
        var bits = 0
        for ch in text {
            guard let value = base32Alphabet.firstIndex(of: ch) else { continue }
            buffer = (buffer << 5) | UInt64(value)
            bits += 5
            if bits >= 8 {
                bits -= 8
                out.append(UInt8((buffer >> UInt64(bits)) & 0xFF))
            }
        }
        return out
    }

    // MARK: AES-GCM envelopes

    static func seal(key: Data, plaintext: Data) -> [String: Any] {
        let nonceData = randomBytes(12)
        let nonce = try! AES.GCM.Nonce(data: nonceData)
        let sealed = try! AES.GCM.seal(plaintext, using: SymmetricKey(data: key), nonce: nonce)
        let combined = Data(sealed.ciphertext) + Data(sealed.tag)
        return ["n": nonceData.base64EncodedString(), "c": combined.base64EncodedString()]
    }

    static func open(key: Data, sealed: [String: Any]) -> Data? {
        guard let nonceB64 = sealed["n"] as? String, let dataB64 = sealed["c"] as? String,
              let nonceData = Data(base64Encoded: nonceB64), let combined = Data(base64Encoded: dataB64),
              combined.count >= 16 else { return nil }
        let ciphertext = combined.prefix(combined.count - 16)
        let tag = combined.suffix(16)
        guard let nonce = try? AES.GCM.Nonce(data: nonceData),
              let box = try? AES.GCM.SealedBox(nonce: nonce, ciphertext: Data(ciphertext), tag: Data(tag)) else { return nil }
        return try? AES.GCM.open(box, using: SymmetricKey(data: key))
    }

    static func sasCode(sessionKey: Data) -> String {
        let digest = sha256(Data("emmaus-sas-v1|".utf8) + sessionKey)
        let bytes = [UInt8](digest)
        let value = (UInt64(bytes[0]) << 24) | (UInt64(bytes[1]) << 16) | (UInt64(bytes[2]) << 8) | UInt64(bytes[3])
        return String(format: "%06llu", value % 1_000_000)
    }

    static func fileKey(_ syncKey: Data) -> Data {
        hkdfSha256(ikm: syncKey, salt: Data(), info: Data("emmaus-sync-envelope-v1".utf8), length: 32)
    }

    static func encryptPayload(syncKey: Data, payload: [String: Any]) -> String? {
        guard let plain = SyncJSON.canonical(payload).data(using: .utf8) else { return nil }
        let sealed = seal(key: fileKey(syncKey), plaintext: plain)
        let root: [String: Any] = [
            "format": "emmaus-sync-file",
            "version": 1,
            "nonce": sealed["n"] ?? "",
            "data": sealed["c"] ?? ""
        ]
        guard let data = try? JSONSerialization.data(withJSONObject: root),
              let text = String(data: data, encoding: .utf8) else { return nil }
        return text
    }

    static func decryptPayload(syncKey: Data, text: String) -> [String: Any]? {
        guard let data = text.data(using: .utf8),
              let root = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              root["format"] as? String == "emmaus-sync-file",
              (root["version"] as? Int) == 1,
              let nonce = root["nonce"] as? String,
              let cipher = root["data"] as? String else { return nil }
        guard let plain = open(key: fileKey(syncKey), sealed: ["n": nonce, "c": cipher]) else { return nil }
        return try? JSONSerialization.jsonObject(with: plain) as? [String: Any]
    }

    // MARK: Invites

    static func encodeInvite(host: String, port: Int, deviceId: String) -> String {
        let raw: [String: Any] = ["v": 1, "host": host, "port": port, "id": deviceId]
        guard let data = try? JSONSerialization.data(withJSONObject: raw) else { return "" }
        return "emmaus-sync:v1:" + data.base64EncodedString().replacingOccurrences(of: "=", with: "")
    }

    static func parseInvite(_ text: String) -> Invite? {
        let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
        guard trimmed.hasPrefix("emmaus-sync:v1:") else { return nil }
        var body = String(trimmed.dropFirst("emmaus-sync:v1:".count))
        while body.count % 4 != 0 { body += "=" }
        guard let data = Data(base64Encoded: body),
              let raw = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              let host = raw["host"] as? String, !host.trimmingCharacters(in: .whitespaces).isEmpty,
              let port = raw["port"] as? Int, (1...65535).contains(port) else { return nil }
        return Invite(host: host, port: port, deviceId: raw["id"] as? String ?? "")
    }
}
