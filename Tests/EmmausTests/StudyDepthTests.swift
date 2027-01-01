import XCTest
@testable import Emmaus

final class StudyDepthTests: XCTestCase {

    // MARK: Hebrew parsing

    func testHebrewVerbDecodes() throws {
        let plain = try XCTUnwrap(Morphology.hebrew("Vqp3ms"))
        XCTAssertTrue(plain.contains("qal"))
        XCTAssertTrue(plain.contains("perfect"))
        XCTAssertTrue(plain.contains("3rd person"))
        XCTAssertTrue(plain.contains("masculine"))
        XCTAssertTrue(plain.contains("singular"))
    }

    func testHebrewNounDecodes() throws {
        let plain = try XCTUnwrap(Morphology.hebrew("Ncfsa"))
        XCTAssertTrue(plain.contains("noun"))
        XCTAssertTrue(plain.contains("common"))
        XCTAssertTrue(plain.contains("feminine"))
        XCTAssertTrue(plain.contains("singular"))
        XCTAssertTrue(plain.contains("absolute"))
    }

    func testHebrewPrefixesAreNamed() throws {
        let plain = try XCTUnwrap(Morphology.hebrew("HVqp3ms"))
        XCTAssertTrue(plain.contains("verb"))
        XCTAssertTrue(plain.contains("qal"))
        XCTAssertEqual(Morphology.hebrew("HC"), "conjunction")
        XCTAssertEqual(Morphology.hebrew("HTd"), "article")
    }

    // MARK: Greek parsing

    func testGreekVerbUsesTheLibraryExpansion() throws {
        let store = BibleStore(db: try openLibraryDatabase())
        let plain = try XCTUnwrap(Morphology.plainEnglish("V-IAI-3S", bible: store))
        XCTAssertTrue(plain.contains("imperfect"))
        XCTAssertTrue(plain.contains("active"))
        XCTAssertTrue(plain.contains("indicative"))
        XCTAssertTrue(plain.contains("3rd person"))
    }

    func testCompoundGreekCodesAreJoined() throws {
        let store = BibleStore(db: try openLibraryDatabase())
        let plain = try XCTUnwrap(Morphology.plainEnglish("T-GSM;N-GSM", bible: store))
        XCTAssertTrue(plain.contains("genitive"))
        XCTAssertTrue(plain.contains("·"))
    }

    func testFilterPattern() {
        let none = Morphology.GreekFilter()
        XCTAssertEqual(none.sqlPattern(), "V-___%")
        let aoristPassiveParticiple = Morphology.GreekFilter(tense: "A", voice: "P", mood: "P")
        XCTAssertEqual(aoristPassiveParticiple.sqlPattern(), "V-APP%")
        XCTAssertTrue(none.isEmpty)
    }

    func testMorphologySearchReturnsOccurrences() throws {
        let store = BibleStore(db: try openLibraryDatabase())
        guard store.db.scalarInt("SELECT COUNT(*) FROM occurrences WHERE morph != ''") > 0 else {
            throw XCTSkip("Greek morphology occurrences are supplied by optional study packs, not the core library")
        }
        let results = store.morphologicalOccurrences(pattern: "V-APP%", book: nil, limit: 20)
        XCTAssertFalse(results.isEmpty)
        XCTAssertTrue(results.allSatisfy { $0.morph.hasPrefix("V-APP") })
    }

    // MARK: Adaptive plans

    func testGeneratedPlanCoversEveryChapterOnce() {
        let books = DemoBooks.all
        let definition = PlanLibrary.Definition(id: "custom", name: "Your plan",
                                                subtitle: "NT in 90 days", days: 90, bookRange: 40...66)
        let plan = PlanLibrary.plan(for: definition, books: books)
        XCTAssertEqual(plan.days.count, 90)
        let chapters = plan.days.flatMap { $0.readings }
        let expected = books.filter { (40...66).contains($0.id) }.reduce(0) { $0 + max(1, $1.chapters) }
        XCTAssertEqual(chapters.count, expected)
        XCTAssertEqual(Set(chapters.map { "\($0.book):\($0.chapter)" }).count, expected)
        XCTAssertTrue(plan.days.allSatisfy { !$0.readings.isEmpty })
    }

    // MARK: One search box

    func testCommentarySearchFindsItsQuery() throws {
        let store = BibleStore(db: try openLibraryDatabase())
        let hits = store.searchCommentary("love", limit: 5)
        XCTAssertFalse(hits.isEmpty)
        XCTAssertTrue(hits.allSatisfy { $0.body.localizedCaseInsensitiveContains("love") })
        XCTAssertFalse(hits.first?.work.isEmpty ?? true)
    }

    func testCommentarySearchIgnoresWhitespace() throws {
        let store = BibleStore(db: try openLibraryDatabase())
        XCTAssertTrue(store.searchCommentary("   ").isEmpty)
    }

    // MARK: Tags and backlinks

    @MainActor
    func testTagsRoundTrip() throws {
        let dir = FileManager.default.temporaryDirectory
            .appendingPathComponent("emmaus-tags-\(UUID().uuidString)", isDirectory: true)
        try FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        addTeardownBlock { try? FileManager.default.removeItem(at: dir) }
        let user = UserStore(path: dir.appendingPathComponent("user.db"))

        user.addTag("Prayer", book: 19, chapter: 23, verse: 1)
        user.addTag("prayer", book: 19, chapter: 23, verse: 1)
        let key = VerseKey(book: 19, chapter: 23, verse: 1)
        XCTAssertEqual(user.tags(for: key), ["prayer"])
        XCTAssertEqual(user.allTags, ["prayer"])

        let reopened = UserStore(path: dir.appendingPathComponent("user.db"))
        XCTAssertEqual(reopened.tags(for: key), ["prayer"])

        reopened.removeTag("prayer", book: 19, chapter: 23, verse: 1)
        XCTAssertTrue(reopened.tags(for: key).isEmpty)
    }

    @MainActor
    func testNotesMentioningAReference() throws {
        let dir = FileManager.default.temporaryDirectory
            .appendingPathComponent("emmaus-backlinks-\(UUID().uuidString)", isDirectory: true)
        try FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        addTeardownBlock { try? FileManager.default.removeItem(at: dir) }
        let user = UserStore(path: dir.appendingPathComponent("user.db"))
        user.saveNote(book: 1, chapter: 1, verse: 1, body: "Compare John 3:16 on this point.")
        user.saveNote(book: 43, chapter: 3, verse: 16, body: "The verse itself.")

        let mentions = user.notesMentioning("John 3:16", excluding: VerseKey(book: 43, chapter: 3, verse: 16))
        XCTAssertEqual(mentions.count, 1)
        XCTAssertEqual(mentions.first?.book, 1)
    }

    // MARK: Gloss reader data

    func testChapterGlossesGroupByVerse() throws {
        let store = BibleStore(db: try openLibraryDatabase())
        let glosses = store.chapterGlosses(book: 1, chapter: 1)
        XCTAssertFalse(glosses.isEmpty)
        XCTAssertFalse(glosses[1]?.isEmpty ?? true)
    }
}
