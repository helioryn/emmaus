package com.btaylor.emmaus.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

class SyncTransportTest {
    private class FakeBackend(initial: JSONObject = SyncDoc.fromUserJson(JSONObject()), var name: String = "Test device") : SyncBackend {
        var doc: JSONObject = SyncDoc.deepCopy(initial) as JSONObject
        override fun currentDoc(): JSONObject = SyncDoc.deepCopy(doc) as JSONObject
        override fun applyDoc(doc: JSONObject): Boolean {
            this.doc = SyncDoc.deepCopy(doc) as JSONObject
            return true
        }
        override fun defaultDeviceName(): String = name
    }

    private fun tempDir(prefix: String): File = Files.createTempDirectory(prefix).toFile()

    private fun noteDoc(key: String, body: String, updated: Long = 1L): JSONObject {
        val doc = SyncDoc.empty()
        SyncDoc.collection(doc, "notes").put(key, JSONObject().put("body", body).put("created", updated).put("updated", updated))
        return doc
    }

    // Crypto

    @Test fun cryptoSignVerifyAndEcdh() {
        val a = SyncCrypto.newIdentity()
        val b = SyncCrypto.newIdentity()
        val data = "emmaus-sync-test".toByteArray()
        val sig = SyncCrypto.sign(SyncCrypto.decodePrivate(a.privateKey), data)
        assertTrue(SyncCrypto.verify(SyncCrypto.decodePublic(a.publicKey), data, sig))
        assertFalse(SyncCrypto.verify(SyncCrypto.decodePublic(b.publicKey), data, sig))
        val kpA = SyncCrypto.newP256()
        val kpB = SyncCrypto.newP256()
        val s1 = SyncCrypto.ecdh(kpA.private, kpB.public)
        val s2 = SyncCrypto.ecdh(kpB.private, kpA.public)
        assertTrue(s1.contentEquals(s2))
        val derived = SyncCrypto.hkdfSha256(s1, ByteArray(0), "info".toByteArray(), 32)
        assertEquals(32, derived.size)
        assertEquals("000000", SyncCrypto.sasCode(derived).let { if (it.length == 6) "000000" else "bad" })
    }

    @Test fun cryptoSealOpenAndSyncKeyRoundTrip() {
        val key = SyncCrypto.newSyncKey()
        val sealed = SyncCrypto.seal(key, "hello".toByteArray())
        assertEquals("hello", String(SyncCrypto.open(key, sealed)!!))
        val tampered = JSONObject(sealed.toString()).put("c", SyncCrypto.b64("bad".toByteArray()))
        assertNull(SyncCrypto.open(key, tampered))
        assertNull(SyncCrypto.open(SyncCrypto.newSyncKey(), sealed))
        val text = SyncCrypto.encodeSyncKey(key)
        assertTrue(text.startsWith("EMMAUS-"))
        val decoded = SyncCrypto.decodeSyncKey(text)
        assertNotNull(decoded)
        assertTrue(decoded!!.contentEquals(key))
        val qr = SyncCrypto.syncKeyQr(key)
        assertTrue(SyncCrypto.parseSyncKeyQr(qr)!!.contentEquals(key))
        val invite = SyncCrypto.encodeInvite("192.168.1.9", 45679, "abc")
        val parsed = SyncCrypto.parseInvite(invite)
        assertNotNull(parsed)
        assertEquals("192.168.1.9", parsed!!.host)
        assertEquals(45679, parsed.port)
        assertEquals("abc", parsed.deviceId)
        assertNull(SyncCrypto.parseInvite("not an invite"))
    }

    @Test fun encryptedPayloadRoundTripRejectsWrongKey() {
        val key = SyncCrypto.newSyncKey()
        val payload = JSONObject().put("hello", "world").put("n", 42)
        val text = SyncCrypto.encryptPayload(key, payload)
        val back = SyncCrypto.decryptPayload(key, text)
        assertEquals("world", back!!.getString("hello"))
        assertNull(SyncCrypto.decryptPayload(SyncCrypto.newSyncKey(), text))
        assertNull(SyncCrypto.decryptPayload(key, "{}"))
    }

    // Store / file sync

    @Test fun syncFileMergesNonOverlappingChangesAndKeepsSnapshots() {
        val dirA = tempDir("emmaus-sync-a")
        val dirB = tempDir("emmaus-sync-b")
        val docA = noteDoc("43-1-1", "From A")
        val docB = noteDoc("19-23-1", "From B")
        val backendA = FakeBackend(docA, "Mac")
        val backendB = FakeBackend(docB, "Phone")
        val storeA = SyncStore(dirA, backendA)
        val storeB = SyncStore(dirB, backendB)
        storeB.setSyncKey(storeA.config.syncKey)
        val file = File(dirA, "out.emmaussync")
        assertTrue(storeA.exportSyncFile(file))
        val plan = storeB.planFromSyncFile(file)
        assertNotNull(plan)
        assertEquals(0, plan!!.outcome.conflicts.size)
        val merged = storeB.applyPlan(plan, emptyMap())
        assertNotNull(merged)
        assertEquals("From A", SyncDoc.collection(backendB.doc, "notes").getJSONObject("43-1-1").getString("body"))
        assertEquals("From B", SyncDoc.collection(backendB.doc, "notes").getJSONObject("19-23-1").getString("body"))
        // Both sides have the merged snapshot id in history after the next exchange.
        val mergedId = SyncDoc.hash(merged!!)
        assertTrue(storeB.snapshots.ids().contains(mergedId))
        // B exports the merged doc; A should have no conflicts and receive the union.
        val backFile = File(dirB, "back.emmaussync")
        assertTrue(storeB.exportSyncFile(backFile))
        val planA = storeA.planFromSyncFile(backFile)
        assertNotNull(planA)
        assertEquals(0, planA!!.outcome.conflicts.size)
        assertNotNull(storeA.applyPlan(planA, emptyMap()))
        assertEquals("From B", SyncDoc.collection(backendA.doc, "notes").getJSONObject("19-23-1").getString("body"))

        // Wrong key fails closed.
        val storeC = SyncStore(tempDir("emmaus-sync-c"), FakeBackend())
        assertNull(storeC.planFromSyncFile(file))
    }

    @Test fun syncFileDiffMergesTextAndReportsConflict() {
        val base = noteDoc("43-1-1", "Title\nLine two\nLine three\n")
        val backendA = FakeBackend(base)
        val backendB = FakeBackend(base)
        val storeA = SyncStore(tempDir("emmaus-sync-ta"), backendA)
        val storeB = SyncStore(tempDir("emmaus-sync-tb"), backendB)
        storeB.setSyncKey(storeA.config.syncKey)

        // Seed common snapshot by exchanging once.
        val seed = File(storeA.syncDir, "seed.emmaussync")
        assertTrue(storeA.exportSyncFile(seed))
        val seedPlan = storeB.planFromSyncFile(seed)!!
        assertNotNull(storeB.applyPlan(seedPlan, emptyMap()))

        // Non-overlapping line edits merge cleanly.
        SyncDoc.collection(backendA.doc, "notes").getJSONObject("43-1-1").put("body", "My title\nLine two\nLine three\n")
        SyncDoc.collection(backendB.doc, "notes").getJSONObject("43-1-1").put("body", "Title\nLine two\nTheir line three\n")
        val fileA = File(storeA.syncDir, "a2.emmaussync")
        assertTrue(storeA.exportSyncFile(fileA))
        val plan = storeB.planFromSyncFile(fileA)!!
        assertEquals(0, plan.outcome.conflicts.size)
        val merged = storeB.applyPlan(plan, emptyMap())!!
        assertEquals("My title\nLine two\nTheir line three\n", SyncDoc.collection(merged, "notes").getJSONObject("43-1-1").getString("body"))

        // Same-line edits conflict; the user can keep mine/use theirs/edit a merged result.
        SyncDoc.collection(backendA.doc, "notes").getJSONObject("43-1-1").put("body", "Mine\nLine two\nLine three\n")
        SyncDoc.collection(backendB.doc, "notes").getJSONObject("43-1-1").put("body", "Theirs title\nLine two\nTheir line three\n")
        val fileA2 = File(storeA.syncDir, "a3.emmaussync")
        assertTrue(storeA.exportSyncFile(fileA2))
        val conflictPlan = storeB.planFromSyncFile(fileA2)!!
        assertEquals(1, conflictPlan.outcome.conflicts.size)
        val c = conflictPlan.outcome.conflicts[0]
        assertEquals("text", c.kind)
        val resolved = storeB.applyPlan(conflictPlan, mapOf(c.id to ("custom" to "Merged title\nLine two\nLine three\n")))!!
        assertEquals("Merged title\nLine two\nLine three\n", SyncDoc.collection(resolved, "notes").getJSONObject("43-1-1").getString("body"))
    }

    @Test fun syncFileRoundTripsEverythingIncludingSermonsAndTags() {
        val root = JSONObject()
        root.put("notes", JSONObject().put("43-1-1", "Note A"))
        root.put("noteTimes", JSONObject().put("43-1-1", 10L))
        root.put("highlights", JSONObject().put("43-1-1", 3))
        root.put("bookmarks", JSONObject().put("43-1-1", true))
        root.put("noteTags", JSONObject().put("43-1-1", org.json.JSONArray().put("logos")))
        root.put("planDays", JSONObject().put("bible-year:1", 20L))
        root.put("settings", JSONObject().put("theme", "night"))
        root.put("sermonNotes", org.json.JSONArray().put(SermonNotes.toJson(SermonNote(id = "n1", title = "Sermon", entries = listOf(SermonNoteEntry(id = "e1", text = "Point", created = 1L)), updated = 5.0))))
        val backendA = FakeBackend(SyncDoc.fromUserJson(root))
        val backendB = FakeBackend(SyncDoc.fromUserJson(JSONObject()))
        val storeA = SyncStore(tempDir("emmaus-sync-all-a"), backendA)
        val storeB = SyncStore(tempDir("emmaus-sync-all-b"), backendB)
        storeB.setSyncKey(storeA.config.syncKey)
        val file = File(storeA.syncDir, "all.emmaussync")
        assertTrue(storeA.exportSyncFile(file))
        val plan = storeB.planFromSyncFile(file)!!
        assertNotNull(storeB.applyPlan(plan, emptyMap()))
        val userJson = SyncDoc.toUserJson(backendB.doc)
        assertEquals("Note A", userJson.getJSONObject("notes").getString("43-1-1"))
        assertEquals(3, userJson.getJSONObject("highlights").getInt("43-1-1"))
        assertTrue(userJson.getJSONObject("bookmarks").getBoolean("43-1-1"))
        assertEquals("logos", userJson.getJSONObject("noteTags").getJSONArray("43-1-1").getString(0))
        assertEquals("night", userJson.getJSONObject("settings").getString("theme"))
        assertEquals("Sermon", userJson.getJSONArray("sermonNotes").getJSONObject(0).getString("title"))
        assertEquals("Point", userJson.getJSONArray("sermonNotes").getJSONObject(0).getJSONArray("entries").getJSONObject(0).getString("text"))
    }

    @Test fun syncFolderMergesPeerFilesAndWritesOwn() {
        val folder = tempDir("emmaus-sync-folder")
        val backendA = FakeBackend(noteDoc("43-1-1", "A"))
        val backendB = FakeBackend(noteDoc("19-23-1", "B"))
        val storeA = SyncStore(tempDir("emmaus-sync-fa"), backendA)
        val storeB = SyncStore(tempDir("emmaus-sync-fb"), backendB)
        storeB.setSyncKey(storeA.config.syncKey)
        for (s in listOf(storeA, storeB)) {
            s.config.folderPath = folder.absolutePath
            s.config.folderEnabled = true
            s.save()
        }
        assertTrue(storeA.writeFolderSnapshot())
        assertTrue(storeB.writeFolderSnapshot())
        val planB = storeB.planFromFolder()
        assertNotNull(planB)
        assertEquals(0, planB!!.outcome.conflicts.size)
        assertTrue(storeB.applyFolderPlan(planB, emptyMap()))
        assertEquals("A", SyncDoc.collection(backendB.doc, "notes").getJSONObject("43-1-1").getString("body"))
        assertEquals("B", SyncDoc.collection(backendB.doc, "notes").getJSONObject("19-23-1").getString("body"))
        val planA = storeA.planFromFolder()
        assertNotNull(planA)
        assertEquals(0, planA!!.outcome.conflicts.size)
        assertTrue(storeA.applyFolderPlan(planA, emptyMap()))
        assertEquals("B", SyncDoc.collection(backendA.doc, "notes").getJSONObject("19-23-1").getString("body"))
        // Nothing new to merge after convergence.
        assertNull(storeA.planFromFolder())
    }

    // Nearby

    @Test fun nearbyLoopbackSyncsAndPairsDevices() {
        val backendA = FakeBackend(noteDoc("43-1-1", "A note"), "Phone")
        val backendB = FakeBackend(noteDoc("19-23-1", "B note"), "Laptop")
        val storeA = SyncStore(tempDir("emmaus-near-a"), backendA)
        val storeB = SyncStore(tempDir("emmaus-near-b"), backendB)
        val doneA = CountDownLatch(1)
        val doneB = CountDownLatch(1)
        val failedA = AtomicReference<String?>(null)
        val server = NearbySync(storeB, object : NearbySync.Listener {
            override fun onPeersChanged(peers: List<NearbySync.Peer>) {}
            override fun onConfirm(session: NearbySync.NearbySession) { session.confirm() }
            override fun onPlanReady(session: NearbySync.NearbySession, plan: MergePlan) { session.applyResolutions(emptyMap()) }
            override fun onCompleted(message: String) { doneB.countDown() }
            override fun onFailed(message: String) { failedA.set("server: $message"); doneB.countDown() }
            override fun onProgress(message: String) {}
        })
        server.start()
        assertTrue(server.serverPort > 0)
        val client = NearbySync(storeA, object : NearbySync.Listener {
            override fun onPeersChanged(peers: List<NearbySync.Peer>) {}
            override fun onConfirm(session: NearbySync.NearbySession) {
                assertEquals(6, session.sas.length)
                assertEquals("Laptop", session.peerName)
                session.confirm()
            }
            override fun onPlanReady(session: NearbySync.NearbySession, plan: MergePlan) {
                session.applyResolutions(emptyMap())
            }
            override fun onCompleted(message: String) { doneA.countDown() }
            override fun onFailed(message: String) { failedA.set("client: $message"); doneA.countDown() }
            override fun onProgress(message: String) {}
        })
        client.connect("127.0.0.1", server.serverPort)
        assertTrue(doneA.await(20, TimeUnit.SECONDS))
        assertTrue(doneB.await(20, TimeUnit.SECONDS))
        assertEquals(null, failedA.get())
        assertEquals("A note", SyncDoc.collection(backendB.doc, "notes").getJSONObject("43-1-1").getString("body"))
        assertEquals("B note", SyncDoc.collection(backendA.doc, "notes").getJSONObject("19-23-1").getString("body"))
        assertTrue(storeA.isTrusted(storeB.config.deviceId, storeB.identity.publicKey))
        assertTrue(storeB.isTrusted(storeA.config.deviceId, storeA.identity.publicKey))
        client.stop()
        server.stop()
    }
}
