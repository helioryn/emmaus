import XCTest
@testable import Emmaus

final class SermonTests: XCTestCase {

    // MARK: Templates

    func testEachTemplateScaffoldsItsOwnShape() {
        for template in SermonTemplate.allCases {
            let sermon = template.scaffold()
            XCTAssertEqual(sermon.points.count, template.points.count, template.title)
            XCTAssertTrue(sermon.points.allSatisfy { $0.heading.isEmpty && $0.notes.isEmpty })
            XCTAssertEqual(sermon.template, template.rawValue)
            XCTAssertFalse(sermon.dateISO.isEmpty)
        }
    }

    func testTemplatesHaveDistinctPrompts() {
        let counts = Set(SermonTemplate.allCases.map { $0.points.count })
        XCTAssertGreaterThan(counts.count, 1)
        XCTAssertTrue(SermonTemplate.funeral.points.contains { $0.heading == "Commendation" })
    }

    // MARK: References

    func testRangeParsing() throws {
        let range = try XCTUnwrap(SermonBuilder.parseRange("John 15:1-11"))
        XCTAssertEqual(range.book, 43)
        XCTAssertEqual(range.chapter, 15)
        XCTAssertEqual(range.start, 1)
        XCTAssertEqual(range.end, 11)

        let chapter = try XCTUnwrap(SermonBuilder.parseRange("Psalm 23"))
        XCTAssertEqual(chapter.book, 19)
        XCTAssertEqual(chapter.chapter, 23)
        XCTAssertNil(chapter.start)

        let epistle = try XCTUnwrap(SermonBuilder.parseRange("1 Cor 13:4-7"))
        XCTAssertEqual(epistle.book, 46)
        XCTAssertEqual(epistle.start, 4)
        XCTAssertEqual(epistle.end, 7)

        XCTAssertNil(SermonBuilder.parseRange("not a reference"))
    }

    // MARK: Timing

    func testWordCountAndSpeakingTime() {
        var sermon = Sermon()
        sermon.title = "Abide"
        sermon.bigIdea = String(repeating: "word ", count: 260)
        sermon.points = [SermonPoint(heading: "One", notes: String(repeating: "word ", count: 130))]
        let stats = SermonBuilder.wordStats(sermon)
        XCTAssertEqual(stats.words, 392)
        XCTAssertEqual(stats.minutes, 3)
    }

    // MARK: Export

    func testMarkdownCarriesTheOutlineAndText() {
        var sermon = SermonTemplate.expository.scaffold(reference: "John 15:1-4")
        sermon.title = "The True Vine"
        sermon.series = "Abide"
        sermon.bigIdea = "Fruit comes from staying connected."
        sermon.fallenCondition = "We would rather produce than abide."
        sermon.christConnection = "Christ is the vine we failed to be."
        sermon.points[0].heading = "The vine"
        sermon.points[0].notes = "Israel as the vine; Jesus as the true one."
        sermon.points[0].transition = "But a vine is only as good as its branches."
        let markdown = SermonBuilder.markdown(sermon, translationName: "BSB")
        XCTAssertTrue(markdown.hasPrefix("# The True Vine"))
        XCTAssertTrue(markdown.contains("**Text:** John 15:1-4 · BSB"))
        XCTAssertTrue(markdown.contains("## Big idea"))
        XCTAssertTrue(markdown.contains("### 1. The vine"))
        XCTAssertTrue(markdown.contains("Israel as the vine"))
        XCTAssertTrue(markdown.contains("## Fallen condition"))
        XCTAssertTrue(markdown.contains("## Christ connection"))
        XCTAssertTrue(markdown.contains("*But a vine is only as good as its branches.*"))
    }

    func testMarkdownSkipsEmptySections() {
        let sermon = SermonTemplate.expository.scaffold()
        let markdown = SermonBuilder.markdown(sermon, translationName: "BSB")
        XCTAssertFalse(markdown.contains("## Prayer"))
        XCTAssertFalse(markdown.contains("## Outline"))
    }

    // MARK: Storage

    @MainActor
    func testSermonRoundTripsAndDeletes() throws {
        let dir = FileManager.default.temporaryDirectory
            .appendingPathComponent("emmaus-sermons-\(UUID().uuidString)", isDirectory: true)
        try FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        addTeardownBlock { try? FileManager.default.removeItem(at: dir) }
        let user = UserStore(path: dir.appendingPathComponent("user.db"))

        var sermon = SermonTemplate.narrative.scaffold()
        sermon.title = "The storm"
        sermon.points[0].heading = "The crossing"
        sermon.points[0].notes = "Jesus asleep in the boat."
        sermon.fallenCondition = "The storm feels like God is absent."
        sermon.christConnection = "The one who sleeps is the one who calms the sea."
        sermon.audience = "The family who lost sleep this week."
        sermon.response = "Wake him; ask him to save us."
        XCTAssertTrue(user.saveSermon(sermon))

        let reopened = UserStore(path: dir.appendingPathComponent("user.db"))
        let saved = try XCTUnwrap(reopened.sermons.first)
        XCTAssertEqual(saved.title, "The storm")
        XCTAssertEqual(saved.points.count, 3)
        XCTAssertEqual(saved.points[0].heading, "The crossing")
        XCTAssertEqual(saved.points[0].notes, "Jesus asleep in the boat.")
        XCTAssertEqual(saved.points[0].transition, "")
        XCTAssertEqual(saved.fallenCondition, "The storm feels like God is absent.")
        XCTAssertEqual(saved.christConnection, "The one who sleeps is the one who calms the sea.")
        XCTAssertEqual(saved.audience, "The family who lost sleep this week.")
        XCTAssertEqual(saved.response, "Wake him; ask him to save us.")

        reopened.deleteSermon(saved.id)
        XCTAssertTrue(reopened.sermons.isEmpty)
    }

    // MARK: From the library

    func testPassageLoadsTextAndHelps() throws {
        let store = BibleStore(db: try openLibraryDatabase())
        let result = try XCTUnwrap(SermonBuilder.passage("John 15:1-4", translation: "BSB", bible: store))
        XCTAssertEqual(result.Verses.count, 4)
        XCTAssertTrue(result.Verses.allSatisfy { !$0.1.isEmpty })
        XCTAssertFalse(result.CrossRefs.isEmpty)
    }

    func testChapterReferenceLoadsTheWholeChapter() throws {
        let store = BibleStore(db: try openLibraryDatabase())
        let result = try XCTUnwrap(SermonBuilder.passage("Psalm 117", translation: "BSB", bible: store))
        XCTAssertEqual(result.Verses.count, 2)
    }

    @MainActor
    func testLegacySermonTableGainsNewColumns() throws {
        let dir = FileManager.default.temporaryDirectory
            .appendingPathComponent("emmaus-sermon-migrate-\(UUID().uuidString)", isDirectory: true)
        try FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        addTeardownBlock { try? FileManager.default.removeItem(at: dir) }
        let path = dir.appendingPathComponent("user.db")

        let legacy = try Database(path: path.path, readonly: false)
        legacy.exec("""
            CREATE TABLE sermons(id TEXT PRIMARY KEY, title TEXT, series TEXT, date_iso TEXT,
            template TEXT, reference TEXT, big_idea TEXT, introduction TEXT, points TEXT,
            illustration TEXT, application TEXT, conclusion TEXT, prayer TEXT, notes TEXT,
            status TEXT, updated REAL)
            """)
        legacy.exec("INSERT INTO sermons(id,title,points,status,updated) VALUES('old','Old sermon','[]','draft',0)")

        let user = UserStore(path: path)
        let saved = try XCTUnwrap(user.sermons.first)
        XCTAssertEqual(saved.title, "Old sermon")
        XCTAssertEqual(saved.fallenCondition, "")

        var updated = saved
        updated.fallenCondition = "We fear the storm."
        XCTAssertTrue(user.saveSermon(updated))
        let reopened = UserStore(path: path)
        XCTAssertEqual(reopened.sermons.first?.fallenCondition, "We fear the storm.")
    }

    // MARK: Editor sizing

    func testEditorHeightGrowsWithText() {
        let oneLine = GrowingTextEditor.measuredHeight(
            text: "The vine", width: 400, fontSize: 13, serif: true
        )
        let paragraph = GrowingTextEditor.measuredHeight(
            text: String(repeating: "word ", count: 120), width: 400, fontSize: 13, serif: true
        )
        XCTAssertGreaterThan(paragraph, oneLine)
        XCTAssertGreaterThan(oneLine, 0)
    }
}
