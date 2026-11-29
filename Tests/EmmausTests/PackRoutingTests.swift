import XCTest
@testable import Emmaus

/// Exercises the core-only + pack split. Skips unless `dist/packs` exists.
final class PackRoutingTests: XCTestCase {
    private func packsDirectory() throws -> URL {
        let url = URL(fileURLWithPath: FileManager.default.currentDirectoryPath)
            .appendingPathComponent("dist/packs")
        guard FileManager.default.fileExists(atPath: url.appendingPathComponent("core.db").path) else {
            throw XCTSkip("run python3 tools/build_packs.py first")
        }
        return url
    }

    private func store(packs: Bool) throws -> BibleStore {
        let dir = try packsDirectory()
        let db = try Database(path: dir.appendingPathComponent("core.db").path, readonly: true)
        return BibleStore(db: db, packs: packs ? PackStore(directory: dir) : nil)
    }

    func testCoreTranslationLoadsWithoutPacks() throws {
        let store = try store(packs: false)
        XCTAssertNotNil(store.chapter(translation: "KJV", book: 43, chapter: 1))
        XCTAssertFalse(store.needsPack("KJV"))
    }

    func testMissingPackIsReported() throws {
        let store = try store(packs: false)
        XCTAssertTrue(store.needsPack("LUT"))
        XCTAssertFalse(store.isInstalled("LUT"))
        XCTAssertNil(store.chapter(translation: "LUT", book: 43, chapter: 1))
    }

    func testPackChapterAndSearchWork() throws {
        let store = try store(packs: true)
        XCTAssertTrue(store.isInstalled("LUT"))
        XCTAssertNotNil(store.chapter(translation: "LUT", book: 43, chapter: 1))
        XCTAssertFalse(store.search("Liebe", translation: "LUT").isEmpty)
        XCTAssertFalse(store.search("love", translation: "KJV").isEmpty)
    }

    func testOriginalLanguagesStayInCore() throws {
        let store = try store(packs: false)
        XCTAssertNotNil(store.chapter(translation: "HEB", book: 1, chapter: 1))
        XCTAssertFalse(store.needsPack("HEB"))
    }
}
