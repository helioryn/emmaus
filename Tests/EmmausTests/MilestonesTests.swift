import XCTest
@testable import Emmaus

final class MilestonesTests: XCTestCase {

    private func user(_ name: String = "user.db") throws -> (UserStore, URL) {
        let dir = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        try FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        return (UserStore(path: dir.appendingPathComponent(name)), dir)
    }

    func testRhythmFindsBestStreakFullWeekAndSteadyPace() {
        let days: Set<String> = [
            "2026-01-05", "2026-01-06", "2026-01-07", "2026-01-08",
            "2026-01-09", "2026-01-10", "2026-01-11",
            "2026-01-20", "2026-01-21", "2026-01-22",
        ]
        let stats = ActivityRhythm.stats(days)
        XCTAssertEqual(stats.bestStreak, 7)
        XCTAssertTrue(stats.fullWeek)
        XCTAssertEqual(stats.steadyWeeks, 2)
    }

    func testComebackRequiresAGapOfTwoWeeks() {
        XCTAssertFalse(ActivityRhythm.stats(["2026-01-01", "2026-01-10"]).comeback)
        XCTAssertTrue(ActivityRhythm.stats(["2026-01-01", "2026-01-16"]).comeback)
    }

    func testMilestonesRewardShowingUpEncouragingly() {
        var snapshot = MilestoneSnapshot()
        snapshot.daysRead = 7
        snapshot.bestStreak = 7
        snapshot.notes = 10
        let eligible = Set(Milestones.eligible(snapshot).map(\.id))
        XCTAssertTrue(eligible.contains("first_light"))
        XCTAssertTrue(eligible.contains("week_road"))
        XCTAssertTrue(eligible.contains("seven_in_row"))
        XCTAssertTrue(eligible.contains("scribe_10"))
        XCTAssertFalse(eligible.contains("month_manna"))

        let progress = Milestones.progress(for: snapshot)
        let month = progress.first { $0.milestone.id == "month_manna" }
        XCTAssertEqual(month?.current, 7)
        XCTAssertEqual(month?.target, 30)
        XCTAssertEqual(month?.remaining, 23)
        XCTAssertEqual(month?.earned, false)
    }

    func testScriptureProgressCountsFinishedBooksAndGospels() {
        let books = [
            Book(id: 1, name: "Genesis", short: "Gen", osis: "Gen", testament: "OT", genre: "", chapters: 2, sort: 1),
            Book(id: 40, name: "Matthew", short: "Matt", osis: "Matt", testament: "NT", genre: "", chapters: 2, sort: 40),
        ]
        var read: [Int: Set<Int>] = [1: [1, 2], 40: [1]]
        XCTAssertEqual(ScriptureProgress.booksFinished(read, books: books), 1)
        XCTAssertTrue(ScriptureProgress.readBothTestaments(read, books: books))
        XCTAssertFalse(ScriptureProgress.newTestamentFinished(read, books: books))
        read[40] = [1, 2]
        XCTAssertTrue(ScriptureProgress.newTestamentFinished(read, books: books))
        XCTAssertEqual(ScriptureProgress.gospelsFinished(read, books: books), 1)
    }

    func testThreadsPersistAndReload() throws {
        let (store, dir) = try user()
        defer { try? FileManager.default.removeItem(at: dir) }
        let first = Location(book: 43, chapter: 3, verse: 16)
        let second = Location(book: 45, chapter: 5, verse: 8)
        store.followLocation(first)
        store.followLocation(first)
        store.followLocation(second)
        let active = try XCTUnwrap(store.activeThread)
        XCTAssertEqual(active.stops, [first, second])
        store.renameThread(active.id, title: "Grace")

        let reopened = UserStore(path: dir.appendingPathComponent("user.db"))
        XCTAssertEqual(reopened.activeThread?.title, "Grace")
        XCTAssertEqual(reopened.activeThread?.stops, [first, second])

        reopened.endActiveThread()
        XCTAssertNil(reopened.activeThread)
        XCTAssertEqual(reopened.threads.count, 1)
        reopened.activateThread(active.id)
        XCTAssertEqual(reopened.activeThread?.id, active.id)
        reopened.deleteThread(active.id)
        XCTAssertTrue(reopened.threads.isEmpty)
    }

    func testMilestonesBackfillQuietlyThenCelebrateNewOnes() throws {
        let (store, dir) = try user()
        defer { try? FileManager.default.removeItem(at: dir) }
        var snapshot = MilestoneSnapshot()
        snapshot.daysRead = 1
        XCTAssertTrue(store.syncMilestones(snapshot).isEmpty)
        XCTAssertTrue(store.earnedMilestones.contains("first_light"))
        XCTAssertTrue(store.seenMilestones.contains("first_light"))
        XCTAssertEqual(store.backfillCount, 1)

        snapshot.daysRead = 7
        let newly = store.syncMilestones(snapshot)
        XCTAssertEqual(newly.map(\.id), ["week_road"])
        XCTAssertFalse(store.seenMilestones.contains("week_road"))
        XCTAssertEqual(store.unseenMilestones().map(\.id), ["week_road"])
        store.markMilestoneSeen("week_road")
        XCTAssertTrue(store.unseenMilestones().isEmpty)
    }

    func testPathProgressCompletesAndPersists() throws {
        let (store, dir) = try user()
        defer { try? FileManager.default.removeItem(at: dir) }
        let path = try XCTUnwrap(GuidedPaths.path("i-am"))
        store.setPathStop(path.id, 0, done: true)
        store.togglePathStop(path.id, 1)
        XCTAssertEqual(store.completedPathStops(path), 2)
        XCTAssertFalse(store.isPathComplete(path))
        for index in path.stops.indices { store.setPathStop(path.id, index, done: true) }
        XCTAssertTrue(store.isPathComplete(path))
        XCTAssertEqual(store.completedPathCount(), 1)

        let reopened = UserStore(path: dir.appendingPathComponent("user.db"))
        XCTAssertTrue(reopened.isPathComplete(path))
    }

    func testGuidedPathsHaveUniqueIDsAndValidStops() {
        let ids = GuidedPaths.all.map(\.id)
        XCTAssertEqual(ids.count, Set(ids).count)
        for path in GuidedPaths.all {
            XCTAssertGreaterThanOrEqual(path.stops.count, 6)
            for stop in path.stops {
                XCTAssertTrue((1...66).contains(stop.book))
                XCTAssertGreaterThan(stop.chapter, 0)
            }
        }
    }
}
