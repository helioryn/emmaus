import XCTest
@testable import Emmaus

/// The Home activity card is only as good as the day counting behind it.
final class ActivityTests: XCTestCase {

    private func makeStore() throws -> UserStore {
        let dir = FileManager.default.temporaryDirectory
            .appendingPathComponent("emmaus-activity-\(UUID().uuidString)", isDirectory: true)
        try FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        addTeardownBlock { try? FileManager.default.removeItem(at: dir) }
        return UserStore(path: dir.appendingPathComponent("user.db"))
    }

    func testReadingADayCountsItOnce() throws {
        let store = try makeStore()
        store.recordHistory(book: 43, chapter: 1)
        store.recordHistory(book: 43, chapter: 1)

        XCTAssertEqual(store.readingDaysTotal, 1)
        XCTAssertEqual(store.readingDaysThisYear, 1)
        XCTAssertTrue(store.didRead(on: Date()))
        XCTAssertEqual(store.streak, 1)
    }

    func testRecentActivityEndsTodayAndMarksReadDays() throws {
        let store = try makeStore()
        store.recordHistory(book: 43, chapter: 1)

        let days = store.recentActivity(14)

        XCTAssertEqual(days.count, 14)
        XCTAssertEqual(days.last?.read, true)
        XCTAssertTrue(days.dropLast().allSatisfy { !$0.read })
        let calendar = Calendar.current
        XCTAssertTrue(calendar.isDate(days.last!.date, inSameDayAs: Date()))
        for (earlier, later) in zip(days, days.dropFirst()) {
            XCTAssertLessThan(earlier.date, later.date)
        }
    }

    func testNoReadingDaysIsAnEmptyRhythm() throws {
        let store = try makeStore()

        XCTAssertEqual(store.readingDaysTotal, 0)
        XCTAssertEqual(store.readingDaysThisYear, 0)
        XCTAssertFalse(store.didRead(on: Date()))
        XCTAssertEqual(store.streak, 0)
    }

    func testAppOpensCountOncePerCall() throws {
        let store = try makeStore()
        XCTAssertEqual(store.appOpens, 0)

        store.recordAppOpen()
        store.recordAppOpen()

        XCTAssertEqual(store.appOpens, 2)
    }
}
