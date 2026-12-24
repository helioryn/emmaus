import XCTest
@testable import Emmaus

/// Personal data must survive a corrupt file and must never be mistaken for
/// "nothing found". Mirrors the checks in tools/smoke.swift for CI under Xcode.
@MainActor
final class StorageRecoveryTests: XCTestCase {

    private func scratchDirectory() throws -> URL {
        let dir = FileManager.default.temporaryDirectory
            .appendingPathComponent("emmaus-recovery-\(UUID().uuidString)", isDirectory: true)
        try FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        addTeardownBlock { try? FileManager.default.removeItem(at: dir) }
        return dir
    }

    func testHealthyNotebookReopensWithoutError() throws {
        let dir = try scratchDirectory()
        let path = dir.appendingPathComponent("user.db")
        let first = UserStore(path: path)
        first.saveNote(book: 43, chapter: 1, verse: 1, body: "In the beginning")
        XCTAssertNil(first.lastError)

        let reopened = UserStore(path: path)
        XCTAssertEqual(reopened.note(book: 43, chapter: 1, verse: 1)?.body, "In the beginning")
        XCTAssertNil(reopened.lastError)
    }

    func testCorruptNotebookIsKeptAsCopyAndReplaced() throws {
        let dir = try scratchDirectory()
        let path = dir.appendingPathComponent("user.db")
        try Data("this is not a sqlite database".utf8).write(to: path)

        let recovered = UserStore(path: path)

        XCTAssertTrue(recovered.lastError?.contains("could not be read") == true)
        let entries = try FileManager.default.contentsOfDirectory(atPath: dir.path)
        XCTAssertTrue(entries.contains { $0.hasPrefix("user.db.unreadable-") })

        recovered.saveNote(book: 43, chapter: 1, verse: 2, body: "After recovery")
        XCTAssertEqual(recovered.note(book: 43, chapter: 1, verse: 2)?.body, "After recovery")
        let afterRecovery = UserStore(path: path)
        XCTAssertEqual(afterRecovery.note(book: 43, chapter: 1, verse: 2)?.body, "After recovery")
        XCTAssertNil(afterRecovery.lastError)
    }

    func testPersonalDirectoryAndDatabaseAreOwnerOnly() throws {
        let dir = try scratchDirectory()
        let userDir = dir.appendingPathComponent("Emmaus", isDirectory: true)
        let path = userDir.appendingPathComponent("user.db")
        let store = UserStore(path: path)
        store.saveNote(book: 43, chapter: 1, verse: 1, body: "Private note")

        let dirAttrs = try FileManager.default.attributesOfItem(atPath: userDir.path)
        XCTAssertEqual((dirAttrs[.posixPermissions] as? NSNumber)?.intValue ?? -1, 0o700)

        let attrs = try FileManager.default.attributesOfItem(atPath: path.path)
        XCTAssertEqual((attrs[.posixPermissions] as? NSNumber)?.intValue ?? -1, 0o600)
        for suffix in ["-wal", "-shm"] {
            let sidecar = path.path + suffix
            guard FileManager.default.fileExists(atPath: sidecar) else { continue }
            let sidecarAttrs = try FileManager.default.attributesOfItem(atPath: sidecar)
            XCTAssertEqual((sidecarAttrs[.posixPermissions] as? NSNumber)?.intValue ?? -1, 0o600)
        }
    }

    func testSearchOfHealthyLibraryReportsNoError() throws {
        let store = BibleStore(db: try openLibraryDatabase())
        let outcome = store.searchReportingErrors("love", translation: "KJV")
        XCTAssertNil(outcome.error)
        XCTAssertFalse(outcome.hits.isEmpty)
    }

    func testSearchWithNoMatchIsNotAnError() throws {
        let store = BibleStore(db: try openLibraryDatabase())
        let outcome = store.searchReportingErrors("zzqqxxnotaword", translation: "KJV")
        XCTAssertTrue(outcome.hits.isEmpty)
        XCTAssertNil(outcome.error)
    }
}
