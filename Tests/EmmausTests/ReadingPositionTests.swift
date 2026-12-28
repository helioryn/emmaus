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
        XCTAssertEqual((7, 120), second.readingPosition(book: 43, chapter: 1))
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
        XCTAssertEqual((3, 40), store.readingPosition(book: 1, chapter: 1))
        XCTAssertEqual((0, 0), store.readingPosition(book: 1, chapter: 2))

        let reopened = UserStore(path: file)
        XCTAssertEqual((3, 40), reopened.readingPosition(book: 1, chapter: 1))
        XCTAssertEqual((0, 0), reopened.readingPosition(book: 1, chapter: 2))
        XCTAssertNil(reopened.readingPosition(book: 43, chapter: 1))
    }
}
