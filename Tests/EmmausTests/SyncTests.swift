import XCTest
import CryptoKit
@testable import Emmaus

private final class TestSyncBackend: SyncBackendProtocol {
    var doc: [String: Any]
    var deviceName: String
    init(_ doc: [String: Any] = SyncDoc.empty(), name: String = "Test device") {
        self.doc = doc
        self.deviceName = name
    }
    func currentDoc() -> [String: Any] { doc }
    func applyDoc(_ doc: [String: Any]) -> Bool {
        self.doc = doc
        return true
    }
    func defaultDeviceName() -> String { deviceName }
}

private func makeNoteDoc(key: String, body: String, updated: Int64 = 1) -> [String: Any] {
    var doc = SyncDoc.empty()
    SyncDoc.putRecord(&doc, collection: "notes", key: key, value: ["body": body, "created": updated, "updated": updated])
    return doc
}

private func tempDir(_ prefix: String) -> URL {
    let url = FileManager.default.temporaryDirectory.appendingPathComponent("\(prefix)-\(UUID().uuidString)", isDirectory: true)
    try? FileManager.default.createDirectory(at: url, withIntermediateDirectories: true)
    return url
}

final class SyncTests: XCTestCase {
    // MARK: Diff3

    func testDiff3CleanNonOverlappingEdits() {
        let base = "Line one\nLine two\nLine three\nLine four\n"
        let local = "Line one\nLine two (mine)\nLine three\nLine four\n"
        let remote = "Line one\nLine two\nLine three (theirs)\nLine four\n"
        let result = SyncDiff3.merge(base: base, local: local, remote: remote)
        XCTAssertEqual(result.conflicts, 0)
        XCTAssertEqual(result.text, "Line one\nLine two (mine)\nLine three (theirs)\nLine four\n")
    }

    func testDiff3SameLineConflictHasMarkers() {
        let result = SyncDiff3.merge(base: "Title\nBody\n", local: "Title\nMine\n", remote: "Title\nTheirs\n")
        XCTAssertEqual(result.conflicts, 1)
        XCTAssertTrue(result.text.contains("<<<<<<< yours"))
        XCTAssertTrue(result.text.contains("Mine"))
        XCTAssertTrue(result.text.contains("======="))
        XCTAssertTrue(result.text.contains("Theirs"))
        XCTAssertTrue(result.text.contains(">>>>>>> theirs"))
    }

    func testDiff3InsertBothEndsAndOneSideUnchanged() {
        let base = "one\ntwo\nthree\n"
        XCTAssertEqual(SyncDiff3.merge(base: base, local: "zero\none\ntwo\nthree\n", remote: "one\ntwo\nthree\nfour\n").text,
                       "zero\none\ntwo\nthree\nfour\n")
        XCTAssertEqual(SyncDiff3.merge(base: base, local: base, remote: "a\nb\n").text, "a\nb\n")
        XCTAssertEqual(SyncDiff3.merge(base: base, local: "a\nb\n", remote: base).text, "a\nb\n")
    }

    // MARK: Crypto and canonical JSON

    func testCanonicalJSONMatchesKotlinFixture() {
        let sample: [String: Any] = [
            "type": "hello", "version": 1, "deviceId": "a", "deviceName": "Mac",
            "pubKey": "x", "ephemeral": "y", "nonce": "n", "snapshotIds": ["s1", "s2"]
        ]
        XCTAssertEqual(
            SyncJSON.canonical(sample),
            "{\"deviceId\":\"a\",\"deviceName\":\"Mac\",\"ephemeral\":\"y\",\"nonce\":\"n\",\"pubKey\":\"x\",\"snapshotIds\":[\"s1\",\"s2\"],\"type\":\"hello\",\"version\":1}"
        )
    }

    func testCryptoSignVerifyEcdhSealOpenAndKeys() throws {
        let a = SyncCrypto.newIdentity()
        let b = SyncCrypto.newIdentity()
        let data = Data("emmaus-sync-test".utf8)
        let sig = SyncCrypto.sign(a, data)
        XCTAssertTrue(SyncCrypto.verify(publicKeyBase64: a.publicKeyBase64, data: data, signatureBase64: sig))
        XCTAssertFalse(SyncCrypto.verify(publicKeyBase64: b.publicKeyBase64, data: data, signatureBase64: sig))

        let privA = P256.KeyAgreement.PrivateKey()
        let privB = P256.KeyAgreement.PrivateKey()
        let pubB = SyncCrypto.x509(privB.publicKey.x963Representation).base64EncodedString()
        let pubA = SyncCrypto.x509(privA.publicKey.x963Representation).base64EncodedString()
        let s1 = SyncCrypto.ecdh(privateKey: privA, publicKeyBase64: pubB)
        let s2 = SyncCrypto.ecdh(privateKey: privB, publicKeyBase64: pubA)
        XCTAssertNotNil(s1)
        XCTAssertEqual(s1, s2)

        let key = SyncCrypto.newSyncKey()
        let sealed = SyncCrypto.seal(key: key, plaintext: Data("hello".utf8))
        XCTAssertEqual(SyncCrypto.open(key: key, sealed: sealed).map { String(decoding: $0, as: UTF8.self) }, "hello")
        XCTAssertNil(SyncCrypto.open(key: SyncCrypto.newSyncKey(), sealed: sealed))
        XCTAssertNil(SyncCrypto.open(key: key, sealed: ["n": sealed["n"]!, "c": Data("bad".utf8).base64EncodedString()]))

        let text = SyncCrypto.encodeSyncKey(key)
        XCTAssertTrue(text.hasPrefix("EMMAUS-"))
        XCTAssertEqual(SyncCrypto.decodeSyncKey(text), key)
        XCTAssertEqual(SyncCrypto.parseSyncKeyQr(SyncCrypto.syncKeyQr(key)), key)

        let invite = SyncCrypto.encodeInvite(host: "192.168.1.9", port: 45679, deviceId: "abc")
        let parsed = SyncCrypto.parseInvite(invite)
        XCTAssertEqual(parsed?.host, "192.168.1.9")
        XCTAssertEqual(parsed?.port, 45679)
        XCTAssertEqual(parsed?.deviceId, "abc")
    }

    func testEncryptedPayloadRoundTrip() {
        let key = SyncCrypto.newSyncKey()
        let payload: [String: Any] = ["hello": "world", "n": 42]
        let text = SyncCrypto.encryptPayload(syncKey: key, payload: payload)!
        let back = SyncCrypto.decryptPayload(syncKey: key, text: text)
        XCTAssertEqual(back?["hello"] as? String, "world")
        XCTAssertNil(SyncCrypto.decryptPayload(syncKey: SyncCrypto.newSyncKey(), text: text))
    }

    // MARK: Merge document

    func testMergeNonOverlappingAndDiff3Clean() {
        let base = makeNoteDoc(key: "43-1-1", body: "Title\nLine two\nLine three\n")
        var local = base
        SyncDoc.putRecord(&local, collection: "notes", key: "43-1-1", value: ["body": "My title\nLine two\nLine three\n", "created": 1, "updated": 2])
        var remote = base
        SyncDoc.putRecord(&remote, collection: "notes", key: "43-1-1", value: ["body": "Title\nLine two\nTheir line three\n", "created": 1, "updated": 3])
        let out = SyncDoc.merge(base: base, local: local, remote: remote)
        XCTAssertTrue(out.conflicts.isEmpty)
        let note = SyncDoc.collection(out.doc, "notes")["43-1-1"] as? [String: Any]
        XCTAssertEqual(note?["body"] as? String, "My title\nLine two\nTheir line three\n")
        XCTAssertEqual(SyncJSON.int64(note?["updated"]), 3)
        XCTAssertEqual(out.summary.changed, 1)
    }

    func testMergeTextConflictAndResolution() {
        let base = makeNoteDoc(key: "43-1-1", body: "Title\nBody\n")
        var local = base
        SyncDoc.putRecord(&local, collection: "notes", key: "43-1-1", value: ["body": "Title\nMine\n", "created": 1, "updated": 2])
        var remote = base
        SyncDoc.putRecord(&remote, collection: "notes", key: "43-1-1", value: ["body": "Title\nTheirs\n", "created": 1, "updated": 3])
        let out = SyncDoc.merge(base: base, local: local, remote: remote)
        XCTAssertEqual(out.conflicts.count, 1)
        let c = out.conflicts[0]
        XCTAssertEqual(c.kind, "text")
        XCTAssertEqual(c.path, ["body"])
        let resolved = SyncDoc.applyResolutions(out.doc, conflicts: out.conflicts, resolutions: [c.id: ("custom", "Title\nMerged\n")])
        let note = SyncDoc.collection(resolved, "notes")["43-1-1"] as? [String: Any]
        XCTAssertEqual(note?["body"] as? String, "Title\nMerged\n")
    }

    func testMergeDeletionsTagsAndDeleteVsEdit() {
        var base = makeNoteDoc(key: "43-1-1", body: "A")
        SyncDoc.putRecord(&base, collection: "highlights", key: "43-1-1", value: ["color": 1])
        var local = base
        local = SyncDoc.merge(base: nil, local: local, remote: local).doc
        SyncDoc.putCollection(&local, "notes", [:])
        SyncDoc.putCollection(&local, "highlights", [:])
        let out = SyncDoc.merge(base: base, local: local, remote: base)
        XCTAssertTrue(out.conflicts.isEmpty)
        XCTAssertNil(SyncDoc.collection(out.doc, "notes")["43-1-1"])
        XCTAssertNil(SyncDoc.collection(out.doc, "highlights")["43-1-1"])

        var edited = base
        SyncDoc.putRecord(&edited, collection: "notes", key: "43-1-1", value: ["body": "Edited remotely", "created": 1, "updated": 9])
        let conflict = SyncDoc.merge(base: base, local: local, remote: edited)
        XCTAssertEqual(conflict.conflicts.count, 1)
        XCTAssertEqual(conflict.conflicts[0].kind, "delete")
        let keepRemote = SyncDoc.applyResolutions(conflict.doc, conflicts: conflict.conflicts, resolutions: [conflict.conflicts[0].id: ("remote", nil)])
        XCTAssertNotNil(SyncDoc.collection(keepRemote, "notes")["43-1-1"])

        var tagsBase = SyncDoc.empty()
        SyncDoc.putRecord(&tagsBase, collection: "noteTags", key: "43-1-1", value: ["tags": ["creation"]])
        var tagsLocal = tagsBase
        SyncDoc.putRecord(&tagsLocal, collection: "noteTags", key: "43-1-1", value: ["tags": ["creation", "logos"]])
        var tagsRemote = tagsBase
        SyncDoc.putRecord(&tagsRemote, collection: "noteTags", key: "43-1-1", value: ["tags": ["creation", "prayer"]])
        let tagsOut = SyncDoc.merge(base: tagsBase, local: tagsLocal, remote: tagsRemote)
        XCTAssertTrue(tagsOut.conflicts.isEmpty)
        let tags = (SyncDoc.collection(tagsOut.doc, "noteTags")["43-1-1"] as? [String: Any])?["tags"] as? [String]
        XCTAssertEqual(tags, ["creation", "logos", "prayer"])
    }

    // MARK: Sync file and folder

    func testSyncFileRoundTripAndConflict() {
        let backendA = TestSyncBackend(makeNoteDoc(key: "43-1-1", body: "Title\nLine two\nLine three\n"), name: "Mac")
        let backendB = TestSyncBackend(makeNoteDoc(key: "19-23-1", body: "From B"), name: "Phone")
        let storeA = SwiftSyncStore(rootDir: tempDir("swift-sync-a"), backend: backendA)
        let storeB = SwiftSyncStore(rootDir: tempDir("swift-sync-b"), backend: backendB)
        XCTAssertTrue(storeB.setSyncKey(storeA.syncKey))
        let fileA = storeA.rootDir.appendingPathComponent("out.emmaussync")
        XCTAssertTrue(storeA.exportSyncFile(to: fileA))
        guard let plan = storeB.planFromSyncFile(fileA) else { return XCTFail("no plan") }
        XCTAssertTrue(plan.outcome.conflicts.isEmpty)
        XCTAssertNotNil(storeB.applyPlan(plan))
        XCTAssertEqual(SyncDoc.collection(backendB.doc, "notes")["43-1-1"].flatMap { ($0 as? [String: Any])?["body"] as? String }, "Title\nLine two\nLine three\n")
        XCTAssertEqual(SyncDoc.collection(backendB.doc, "notes")["19-23-1"].flatMap { ($0 as? [String: Any])?["body"] as? String }, "From B")

        // Wrong key fails closed.
        let storeC = SwiftSyncStore(rootDir: tempDir("swift-sync-c"), backend: TestSyncBackend())
        XCTAssertNil(storeC.planFromSyncFile(fileA))
    }

    func testSyncFolderMergesPeerFiles() {
        let folder = tempDir("swift-sync-folder")
        let backendA = TestSyncBackend(makeNoteDoc(key: "43-1-1", body: "A"), name: "A")
        let backendB = TestSyncBackend(makeNoteDoc(key: "19-23-1", body: "B"), name: "B")
        let storeA = SwiftSyncStore(rootDir: tempDir("swift-sync-fa"), backend: backendA)
        let storeB = SwiftSyncStore(rootDir: tempDir("swift-sync-fb"), backend: backendB)
        XCTAssertTrue(storeB.setSyncKey(storeA.syncKey))
        for store in [storeA, storeB] {
            store.folderPath = folder.path
            store.folderEnabled = true
            store.save()
        }
        XCTAssertTrue(storeA.writeFolderSnapshot())
        XCTAssertTrue(storeB.writeFolderSnapshot())
        guard let plan = storeB.planFromFolder() else { return XCTFail("no folder plan") }
        XCTAssertTrue(plan.outcome.conflicts.isEmpty)
        XCTAssertTrue(storeB.applyFolderPlan(plan))
        let mergedB = SyncDoc.collection(backendB.doc, "notes")
        XCTAssertNotNil(mergedB["43-1-1"])
        XCTAssertNotNil(mergedB["19-23-1"])
        XCTAssertNil(storeB.planFromFolder())
    }

    // MARK: user.db bridge

    func testUserStoreExportApplyRoundTrip() {
        let dir = tempDir("swift-user-sync")
        let urlA = dir.appendingPathComponent("a/user.db")
        let urlB = dir.appendingPathComponent("b/user.db")
        let userA = UserStore(path: urlA)
        userA.saveNote(book: 43, chapter: 1, verse: 1, body: "In the beginning")
        userA.setHighlight(book: 43, chapter: 1, verse: 1, color: 2)
        userA.toggleBookmark(book: 43, chapter: 1, verse: 1)
        userA.recordHistory(book: 43, chapter: 1)
        userA.addMemoryVerse(book: 43, chapter: 1, verse: 1, translation: "BSB")
        userA.followLocation(Location(book: 43, chapter: 1, verse: 1))
        userA.saveSermonNote(SermonNote(id: "n1", title: "Sunday", entries: [SermonNoteEntry(id: "e1", text: "Grace", created: 1)], updated: 5))
        userA.setSetting("theme", "sepia")
        let doc = SyncMacBridge.export(userA)
        XCTAssertEqual(SyncDoc.collection(doc, "notes").count, 1)
        XCTAssertEqual((SyncDoc.collection(doc, "settings")["theme"] as? [String: Any])?["value"] as? String, "sepia")

        let userB = UserStore(path: urlB)
        XCTAssertTrue(SyncMacBridge.apply(userB, doc: doc))
        XCTAssertEqual(userB.notes.values.first?.body, "In the beginning")
        XCTAssertEqual(userB.highlights.first?.value, 2)
        XCTAssertTrue(userB.bookmarks.count == 1)
        XCTAssertEqual(userB.settings["theme"], "sepia")
        XCTAssertEqual(userB.memoryVerses.count, 1)
        XCTAssertEqual(userB.threads.count, 1)
        XCTAssertEqual(userB.sermonNotes.first?.title, "Sunday")
        XCTAssertEqual(userB.sermonNotes.first?.entries.first?.text, "Grace")
        XCTAssertTrue(userB.completedDays.isEmpty)

        // Deleting a note in doc removes it on apply.
        var merged = doc
        SyncDoc.putCollection(&merged, "notes", [:])
        XCTAssertTrue(SyncMacBridge.apply(userB, doc: merged))
        XCTAssertTrue(userB.notes.isEmpty)
    }

    // MARK: Nearby loopback

    func testNearbyLoopbackSyncPairsDevices() {
        let backendA = TestSyncBackend(makeNoteDoc(key: "43-1-1", body: "A note"), name: "Phone")
        let backendB = TestSyncBackend(makeNoteDoc(key: "19-23-1", body: "B note"), name: "Laptop")
        let storeA = SwiftSyncStore(rootDir: tempDir("swift-near-a"), backend: backendA)
        let storeB = SwiftSyncStore(rootDir: tempDir("swift-near-b"), backend: backendB)
        let doneA = expectation(description: "client done")
        let doneB = expectation(description: "server done")
        let failed = NSMutableArray()

        final class Listener: NearbySyncListener {
            let confirmHandler: (NearbySession) -> Void
            let planHandler: (NearbySession, MergePlan) -> Void
            let completed: () -> Void
            let failed: (String) -> Void
            init(confirm: @escaping (NearbySession) -> Void,
                 plan: @escaping (NearbySession, MergePlan) -> Void,
                 completed: @escaping () -> Void,
                 failed: @escaping (String) -> Void) {
                self.confirmHandler = confirm
                self.planHandler = plan
                self.completed = completed
                self.failed = failed
            }
            func onPeersChanged(_ peers: [NearbyPeer]) {}
            func onConfirm(_ session: NearbySession) { confirmHandler(session) }
            func onPlanReady(_ session: NearbySession, plan: MergePlan) { planHandler(session, plan) }
            func onCompleted(_ message: String) { completed() }
            func onFailed(_ message: String) { failed(message) }
            func onProgress(_ message: String) {}
        }

        let serverListener = Listener(
            confirm: { $0.confirm() },
            plan: { session, _ in session.applyResolutions([:]) },
            completed: { doneB.fulfill() },
            failed: { message in failed.add("server: \(message)"); doneB.fulfill() }
        )
        let server = NearbySync(store: storeB, listener: serverListener)
        server.start()
        let deadline = Date().addingTimeInterval(3)
        while server.serverPort == 0 && Date() < deadline {
            RunLoop.current.run(until: Date().addingTimeInterval(0.05))
        }
        XCTAssertGreaterThan(server.serverPort, 0)

        let clientListener = Listener(
            confirm: { session in
                XCTAssertEqual(session.sas.count, 6)
                XCTAssertEqual(session.peerName, "Laptop")
                session.confirm()
            },
            plan: { session, _ in session.applyResolutions([:]) },
            completed: { doneA.fulfill() },
            failed: { message in failed.add("client: \(message)"); doneA.fulfill() }
        )
        let client = NearbySync(store: storeA, listener: clientListener)
        client.connect(host: "127.0.0.1", port: server.serverPort)
        wait(for: [doneA, doneB], timeout: 20)
        XCTAssertEqual(failed.count, 0, "\(failed)")
        XCTAssertEqual(SyncDoc.collection(backendB.doc, "notes")["43-1-1"].flatMap { ($0 as? [String: Any])?["body"] as? String }, "A note")
        XCTAssertEqual(SyncDoc.collection(backendA.doc, "notes")["19-23-1"].flatMap { ($0 as? [String: Any])?["body"] as? String }, "B note")
        XCTAssertTrue(storeA.isTrusted(deviceId: storeB.deviceId, publicKey: storeB.identity.publicKeyBase64))
        XCTAssertTrue(storeB.isTrusted(deviceId: storeA.deviceId, publicKey: storeA.identity.publicKeyBase64))
        client.stop()
        server.stop()
    }
}
