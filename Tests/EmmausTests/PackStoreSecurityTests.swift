import XCTest
import SQLite3
@testable import Emmaus

/// Path and catalogue validation for pack installs.
final class PackStoreSecurityTests: XCTestCase {
    private var root: URL!

    override func setUpWithError() throws {
        root = FileManager.default.temporaryDirectory
            .appendingPathComponent("emmaus-pack-security-\(UUID().uuidString)", isDirectory: true)
        try FileManager.default.createDirectory(at: root, withIntermediateDirectories: true)
    }

    override func tearDownWithError() throws {
        if let root { try? FileManager.default.removeItem(at: root) }
    }

    private func makePack(named name: String, translation: String, verses: Int = 1) throws -> URL {
        let file = root.appendingPathComponent(name)
        let db = try Database(path: file.path, readonly: false)
        try db.run("CREATE TABLE meta(key TEXT PRIMARY KEY, value TEXT)")
        try db.run("INSERT INTO meta VALUES('schema','1')")
        try db.run("INSERT INTO meta VALUES('translation',?)", [translation])
        try db.run("CREATE TABLE verses(translation TEXT, book INT, chapter INT, verse INT, text TEXT)")
        if verses > 0 {
            try db.run("INSERT INTO verses VALUES(?,1,1,1,'test verse')", [translation])
        }
        // Real packs ship as single self-contained files (built with
        // journal_mode=OFF). `Database` opens read-write in WAL mode, whose
        // committed rows can stay in a `-wal` sidecar that `install` does not
        // copy, so leave the fixture in rollback-journal mode and sidecar-free.
        XCTAssertTrue(
            db.exec("PRAGMA journal_mode=DELETE;"),
            "fixture should checkpoint out of WAL mode"
        )
        XCTAssertFalse(
            FileManager.default.fileExists(atPath: file.path + "-wal"),
            "fixture should not need a WAL sidecar"
        )
        return file
    }

    func testRejectsUnsafeTranslationCodes() throws {
        let packsDir = root.appendingPathComponent("packs", isDirectory: true)
        let store = PackStore(directory: packsDir)
        let badCodes = ["../bible", "../user", "web", "W", "ABCDEFGHI", "WEB/..", "W E B"]
        for bad in badCodes {
            let source = try makePack(named: "bad-\(UUID().uuidString).db", translation: bad)
            XCTAssertNil(PackStore.open(source, requireNameMatch: false), "open should reject \(bad)")
            XCTAssertThrowsError(try store.install(from: source), "install should reject \(bad)")
            XCTAssertFalse(
                FileManager.default.fileExists(atPath: root.appendingPathComponent("bible.db").path),
                "traversal must not write bible.db outside packs"
            )
            XCTAssertFalse(
                FileManager.default.fileExists(atPath: root.appendingPathComponent("user.db").path),
                "traversal must not write user.db outside packs"
            )
            XCTAssertTrue(store.installed().isEmpty)
        }
    }

    func testRejectsCatalogueMismatchAndAcceptsMatchingDownload() throws {
        let packsDir = root.appendingPathComponent("packs", isDirectory: true)
        let store = PackStore(directory: packsDir)
        let source = try makePack(named: "WEB-download.db", translation: "WEB", verses: 2)

        XCTAssertThrowsError(try store.install(from: source, expectedCode: "ASV")) { error in
            guard let packError = error as? PackError,
                  case .unexpectedCode(let expected, let actual) = packError else {
                return XCTFail("unexpected error: \(error)")
            }
            XCTAssertEqual(expected, "ASV")
            XCTAssertEqual(actual, "WEB")
        }
        XCTAssertFalse(store.isInstalled("WEB"))
        XCTAssertFalse(
            FileManager.default.fileExists(atPath: packsDir.appendingPathComponent("WEB.db").path)
        )

        XCTAssertEqual(try store.install(from: source, expectedCode: "WEB"), "WEB")
        XCTAssertTrue(store.isInstalled("WEB"))
        XCTAssertTrue(
            FileManager.default.fileExists(atPath: packsDir.appendingPathComponent("WEB.db").path)
        )
        XCTAssertEqual(store.codes(), ["WEB"])
    }

    func testImportsWithAnyFilenameStillInstall() throws {
        let packsDir = root.appendingPathComponent("packs", isDirectory: true)
        let store = PackStore(directory: packsDir)
        let source = try makePack(named: "ARB(1).db", translation: "ZZV")
        XCTAssertEqual(try store.install(from: source), "ZZV")
        XCTAssertTrue(store.isInstalled("ZZV"))
        XCTAssertTrue(
            FileManager.default.fileExists(atPath: packsDir.appendingPathComponent("ZZV.db").path)
        )
    }

    // TEMPORARY diagnostic — remove before final commit.
    func testZZDiagnostic() throws {
        let sqlite = String(cString: sqlite3_libversion())
        let packsDir = root.appendingPathComponent("packs", isDirectory: true)
        _ = PackStore(directory: packsDir)
        let source = try makePack(named: "WEB-download.db", translation: "WEB", verses: 2)
        let rootFiles = (try? FileManager.default.contentsOfDirectory(atPath: root.path))?.sorted() ?? []
        let srcAttrs = try? FileManager.default.attributesOfItem(atPath: source.path)
        let srcSize = (srcAttrs?[.size] as? NSNumber)?.intValue ?? -1
        let staging = packsDir.appendingPathComponent(".incoming-diag.db")
        try FileManager.default.copyItem(at: source, to: staging)
        let packsFiles = (try? FileManager.default.contentsOfDirectory(atPath: packsDir.path))?.sorted() ?? []
        let stgAttrs = try? FileManager.default.attributesOfItem(atPath: staging.path)
        let stgSize = (stgAttrs?[.size] as? NSNumber)?.intValue ?? -1
        let validWEB = PackStore.isValidCode("WEB")
        let validZZV = PackStore.isValidCode("ZZV")
        let validBad = PackStore.isValidCode("../bible")
        let openSource = PackStore.open(source, requireNameMatch: false) != nil
        let openStaging = PackStore.open(staging, requireNameMatch: false) != nil
        XCTFail("DIAG1 sqlite=\(sqlite) root=\(root.path) rootFiles=\(rootFiles) srcSize=\(srcSize) stgSize=\(stgSize) packsFiles=\(packsFiles) validWEB=\(validWEB) validZZV=\(validZZV) validBad=\(validBad) openSource=\(openSource) openStaging=\(openStaging)")
        do {
            let ro = try Database(path: staging.path, readonly: true)
            let schema = ro.scalarString("SELECT value FROM meta WHERE key='schema'")
            let code = ro.scalarString("SELECT value FROM meta WHERE key='translation'")
            let verses = ro.scalarInt("SELECT COUNT(*) FROM verses WHERE translation=?", [code ?? "WEB"])
            let tables = ro.rows("SELECT name FROM sqlite_master WHERE type='table'").compactMap { $0["name"] as? String }
            XCTFail("DIAG2 schema=\(String(describing: schema)) code=\(String(describing: code)) verses=\(verses) tables=\(tables) lastError=\(String(describing: ro.lastError))")
        } catch {
            XCTFail("DIAG2 staging ro open threw: \(error)")
        }
        do {
            let ro = try Database(path: source.path, readonly: true)
            let schema = ro.scalarString("SELECT value FROM meta WHERE key='schema'")
            let code = ro.scalarString("SELECT value FROM meta WHERE key='translation'")
            let verses = ro.scalarInt("SELECT COUNT(*) FROM verses WHERE translation=?", [code ?? "WEB"])
            XCTFail("DIAG3 source ro: schema=\(String(describing: schema)) code=\(String(describing: code)) verses=\(verses) lastError=\(String(describing: ro.lastError))")
        } catch {
            XCTFail("DIAG3 source ro open threw: \(error)")
        }
    }
}

final class DatabaseHardeningTests: XCTestCase {
    private var root: URL!

    override func setUpWithError() throws {
        root = FileManager.default.temporaryDirectory
            .appendingPathComponent("emmaus-db-hardening-\(UUID().uuidString)", isDirectory: true)
        try FileManager.default.createDirectory(at: root, withIntermediateDirectories: true)
    }

    override func tearDownWithError() throws {
        if let root { try? FileManager.default.removeItem(at: root) }
    }

    func testEveryConnectionDisablesTrustedSchema() throws {
        let path = root.appendingPathComponent("test.db").path
        do {
            let rw = try Database(path: path, readonly: false)
            XCTAssertEqual(rw.scalarInt("PRAGMA trusted_schema"), 0)
            try rw.run("CREATE TABLE t(x INT)")
            try rw.run("INSERT INTO t VALUES(1)")
        }

        let ro = try Database(path: path, readonly: true)
        XCTAssertEqual(ro.scalarInt("PRAGMA trusted_schema"), 0)
        XCTAssertEqual(ro.scalarInt("SELECT x FROM t"), 1)
        XCTAssertThrowsError(try ro.run("INSERT INTO t VALUES(2)"))
        XCTAssertEqual(ro.scalarInt("SELECT COUNT(*) FROM t"), 1)
    }
}
