import XCTest
@testable import Emmaus

final class ReadingSpeedTests: XCTestCase {
    private func scratchDirectory() throws -> URL {
        let dir = FileManager.default.temporaryDirectory
            .appendingPathComponent("emmaus-speed-\(UUID().uuidString)", isDirectory: true)
        try FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        addTeardownBlock { try? FileManager.default.removeItem(at: dir) }
        return dir
    }

    func testDefaultIsMeaningfullySlowerThanTheOldChapterRate() {
        let rate = ReadingSpeed.chapterRate(ReadingSpeed.standard)
        XCTAssertEqual(rate, ReadingSpeed.chapterBaseRate * 0.75, accuracy: 0.0001)
        XCTAssertLessThan(rate, ReadingSpeed.chapterBaseRate * 0.85)
    }

    func testRangeReachesSlowerAndFasterThanToday() {
        XCTAssertLessThan(ReadingSpeed.minimum, ReadingSpeed.standard)
        XCTAssertGreaterThan(ReadingSpeed.maximum, 1.0)
        XCTAssertLessThan(ReadingSpeed.chapterRate(ReadingSpeed.minimum),
                          ReadingSpeed.chapterRate(ReadingSpeed.standard))
        XCTAssertGreaterThan(ReadingSpeed.chapterRate(ReadingSpeed.maximum),
                             ReadingSpeed.chapterRate(1.0))
    }

    func testWordsAndSlowWordsScaleWithTheSetting() {
        XCTAssertEqual(ReadingSpeed.wordRate(ReadingSpeed.standard), 0.38 * 0.75, accuracy: 0.0001)
        XCTAssertEqual(ReadingSpeed.wordRate(ReadingSpeed.standard, slow: true), 0.27 * 0.75, accuracy: 0.0001)
        XCTAssertLessThan(ReadingSpeed.wordRate(1.0, slow: true),
                          ReadingSpeed.wordRate(1.0, slow: false))
        XCTAssertLessThan(ReadingSpeed.wordRate(ReadingSpeed.standard, slow: true),
                          ReadingSpeed.wordRate(ReadingSpeed.standard, slow: false))
    }

    func testClampingSnapsToStepAndBounds() {
        XCTAssertEqual(ReadingSpeed.clamped(0.1), 0.6)
        XCTAssertEqual(ReadingSpeed.clamped(9.0), 1.3)
        XCTAssertEqual(ReadingSpeed.clamped(0.77), 0.75)
        XCTAssertEqual(ReadingSpeed.clamped(0.78), 0.8)
        XCTAssertEqual(ReadingSpeed.clamped(.nan), ReadingSpeed.standard)
        XCTAssertEqual(ReadingSpeed.clamped(.infinity), ReadingSpeed.standard)
        XCTAssertEqual(ReadingSpeed.label(0.75), "0.75×")
        XCTAssertEqual(ReadingSpeed.label(1.0), "1.00×")
    }

    func testStoredValueRoundTripsAndGarbageFallsBackToTheDefault() throws {
        XCTAssertEqual(ReadingSpeed.fromSetting(nil), ReadingSpeed.standard)
        XCTAssertEqual(ReadingSpeed.fromSetting(""), ReadingSpeed.standard)
        XCTAssertEqual(ReadingSpeed.fromSetting("fast"), ReadingSpeed.standard)
        XCTAssertEqual(ReadingSpeed.fromSetting("0.1"), 0.6)
        XCTAssertEqual(ReadingSpeed.fromSetting("5"), 1.3)

        let dir = try scratchDirectory()
        let path = dir.appendingPathComponent("user.db")
        let first = UserStore(path: path)
        first.setSetting("readingSpeed", ReadingSpeed.storageValue(0.9))

        let reopened = UserStore(path: path)
        XCTAssertEqual(ReadingSpeed.fromSetting(reopened.string("readingSpeed")), 0.9)
    }

    func testPresetsOfferSlowerDefaultOriginalAndFaster() {
        XCTAssertEqual(ReadingSpeed.presets.map(\.multiplier), [0.6, 0.75, 1.0, 1.25])
        XCTAssertTrue(ReadingSpeed.presets.contains { $0.multiplier == ReadingSpeed.standard })
    }
}
