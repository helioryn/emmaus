package com.btaylor.emmaus.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

/** Cross-language vectors: Swift CryptoKit signs/seals/encrypts, Kotlin verifies/opens/decrypts. */
class SyncInteropTest {
    private val swiftPub = "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEFCp16WpkPKd7HJxng0RaADzk8ormQ6QtpR/zUKGDNacZ/p9ajAP6lltp2v2Vprjd79sE4ms0NrXy86Pg9j8Nfg=="
    private val swiftSig = "MEUCIQCFXNZ6qSWsQHMWx5zOZ0VWC2H8tZRT3if8cpkXIOrNuwIgRqmTp9eUKi7Lr8ria+F4trDYaIGUgrPFqUAwCc1DHBY="
    private val swiftSealN = "WW8H4BhF4itC+WnX"
    private val swiftSealC = "MKahORva7naF7lmoO45j4sCLhrUgKaNPo+Y="
    private val swiftSyncKey = "AwgNEhccISYrMDU6P0RJTlNYXWJnbHF2e4CFio+UmZ4="
    private val swiftEnvelope = "{\"data\":\"LtBEhK6sjAeehtzblO7NHXAgCGfXlCxNxMSx8ee258agsQnkPmIrbM+e2Pd4D6URXFWB7WylwhyL\\/Ql7wKYP1D4UV4EiOKuwSbcC+qwg6QToOYsJGRxePBahJPNwSPfp5J0HUmP5EUujPw==\",\"format\":\"emmaus-sync-file\",\"nonce\":\"2NcvvjrsBmPx0Pq0\",\"version\":1}"

    @Test fun verifiesSwiftSignature() {
        assertTrue(SyncCrypto.verify(
            SyncCrypto.decodePublic(swiftPub),
            "emmaus-interop".toByteArray(),
            swiftSig
        ))
    }

    @Test fun opensSwiftSealedBox() {
        val key = ByteArray(32) { (it + 1).toByte() }
        val sealed = JSONObject().put("n", swiftSealN).put("c", swiftSealC)
        val opened = SyncCrypto.open(key, sealed)
        assertEquals("swift-seal", String(opened!!))
    }

    @Test fun decryptsSwiftEnvelope() {
        val key = Base64.getDecoder().decode(swiftSyncKey)
        val payload = SyncCrypto.decryptPayload(key, swiftEnvelope)
        assertEquals("Swift", payload?.getString("deviceName"))
        assertEquals("probe-swift", payload?.getString("deviceId"))
    }

    @Test fun verifyHelloTranscriptMatchesSwiftCanonical() {
        val hello = JSONObject()
            .put("type", "hello").put("version", 1).put("deviceId", "a").put("deviceName", "Mac")
            .put("pubKey", "x").put("ephemeral", "y").put("nonce", "n")
            .put("snapshotIds", org.json.JSONArray().put("s1").put("s2"))
        assertEquals(
            "{\"deviceId\":\"a\",\"deviceName\":\"Mac\",\"ephemeral\":\"y\",\"nonce\":\"n\",\"pubKey\":\"x\",\"snapshotIds\":[\"s1\",\"s2\"],\"type\":\"hello\",\"version\":1}",
            SyncDoc.canonical(hello)
        )
    }
}
