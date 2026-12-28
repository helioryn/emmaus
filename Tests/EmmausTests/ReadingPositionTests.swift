import XCTest
@testable import Emmaus

final class ReadingPositionTests: XCTestCase {

    func testReadingPositionDefaultsToNull() throws {
        let dir = FileManager.default.temporaryDirectory
            .appendingPathComponent("emmaus-readingpos-\(UUID().uuidString)", isDirectory: true)
        try FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        addTeardownBlock { try? FileManager.default.removeItem(at: dir) }
        let store = UserStore(path: dir.appendingPathComponent("user.db"))
        XCTAssertNil(store.readingPosition(book: 43, chapter: 1))
    }

    func testReadingPositionRoundTripsThroughSetSetting() throws {
        let dir = FileManager.default.temporaryDirectory
            .appendingPathComponent("emmaus-readingpos-\(UUID().uuidString)", isDirectory: true)
        try FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        addTeardownBlock { try? FileManager.default.removeItem(at: dir) }
        let file = dir.appendingPathComponent("user.db")
        let first = UserStore(path: file)
        first.setReadingPosition(book: 43, chapter: 1, index: 7, offset: 120)
        let second = UserStore(path: file)
        let pos2 = second.readingPosition(book: 43, chapter: 1)
        XCTAssertEqual(7, pos2?.0)
        XCTAssertEqual(120, pos2?.1)
    }

    func testReadingPositionSurvivesRestartAndIsPerChapter() throws {
        let dir = FileManager.default.temporaryDirectory
            .appendingPathComponent("emmaus-readingpos-\(UUID().uuidString)", isDirectory: true)
        try FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        addTeardownBlock { try? FileManager.default.removeItem(at: dir) }
        let file = dir.appendingPathComponent("user.db")
        let store = UserStore(path: file)
        store.setReadingPosition(book: 1, chapter: 1, index: 3, offset: 40)
        store.setReadingPosition(book: 1, chapter: 2, index: 0, offset: 0)
        XCTAssertNil(store.readingPosition(book: 43, chapter: 1))
        let p1 = store.readingPosition(book: 1, chapter: 1)
        XCTAssertEqual(3, p1?.0)
        XCTAssertEqual(40, p1?.1)
        let p2 = store.readingPosition(book: 1, chapter: 2)
        XCTAssertEqual(0, p2?.0)
        XCTAssertEqual(0, p2?.1)

        let reopened = UserStore(path: file)
        let r1 = reopened.readingPosition(book: 1, chapter: 1)
        XCTAssertEqual(3, r1?.0)
        XCTAssertEqual(40, r1?.1)
        let r2 = reopened.readingPosition(book: 1, chapter: 2)
        XCTAssertEqual(0, r2?.0)
        XCTAssertEqual(0, r2?.1)
        XCTAssertNil(reopened.readingPosition(book: 43, chapter: 1))
    }
}
