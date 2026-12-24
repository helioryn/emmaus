import XCTest
@testable import Emmaus

/// Study desk v1: shared catalogue/era grouping (matching the desktop
/// `DesktopStudyTest`), work selection, range/label helpers, recently-read
/// persistence and the commentary queries (works, counts, neighbours across
/// gaps/chapters/books, scoped search).
final class StudyDeskTests: XCTestCase {
    private let books = [
        Book(id: 43, name: "John", short: "John", osis: "John", testament: "NT", genre: "Gospels", chapters: 21, sort: 43),
        Book(id: 44, name: "Acts", short: "Acts", osis: "Acts", testament: "NT", genre: "History", chapters: 28, sort: 44),
    ]

    private func entry(_ work: String, _ book: Int, _ chapter: Int, _ start: Int, _ end: Int, _ body: String) -> CommentaryEntry {
        CommentaryEntry(id: "\(work)-\(book)-\(chapter)-\(start)-\(end)", work: work, book: book,
                        chapter: chapter, verseStart: start, verseEnd: end, body: body)
    }

    // MARK: - Catalogue and grouping

    func testCatalogueGroupsShippedWorksByEraWithAuthorAndDates() {
        let shipped = [
            "geneva", "lightfoot", "matthew-henry", "john-gill",
            "jamieson-fausset-brown", "scofield", "tyndale",
        ]
        let groups = StudyDesk.groupedWorks(shipped)
        XCTAssertEqual(groups.map { $0.era }, [.reformation, .puritans, .eighteenthNineteenth, .modern])
        XCTAssertEqual(groups.first?.works.map { $0.id }, ["geneva"])
        XCTAssertEqual(groups.first { $0.era == .puritans }?.works.map { $0.id },
                       ["lightfoot", "matthew-henry", "john-gill"])
        for info in groups.flatMap({ $0.works }) {
            XCTAssertFalse(info.author.isEmpty, "\(info.id) author")
            XCTAssertFalse(info.dates.isEmpty, "\(info.id) dates")
            XCTAssertFalse(info.about.isEmpty, "\(info.id) about")
            XCTAssertFalse(info.license.isEmpty, "\(info.id) license")
            XCTAssertTrue(info.sourceUrl.hasPrefix("https://"), "\(info.id) source")
            XCTAssertFalse(info.attribution.isEmpty, "\(info.id) attribution")
        }
        let gill = CommentaryCatalog.work("john-gill")
        XCTAssertEqual(gill?.author, "John Gill")
        XCTAssertEqual(gill?.dates, "1697–1771")
        XCTAssertEqual(gill?.era, .puritans)
        let lightfoot = CommentaryCatalog.work("lightfoot")
        XCTAssertEqual(lightfoot?.dates, "1602–1675")
    }

    func testUnknownWorksAreKeptInOtherGroupAndSortLast() {
        let groups = StudyDesk.groupedWorks(["zeta-work", "tyndale", "alpha-work"])
        XCTAssertEqual(groups.map { $0.era }, [.modern, .other])
        XCTAssertEqual(groups.last?.works.map { $0.id }, ["alpha-work", "zeta-work"])
        XCTAssertEqual(StudyDesk.workName("alpha-work"), "Alpha Work")
        // Catalogue (library) order: Puritans before Modern; unknown last.
        XCTAssertEqual(
            StudyDesk.sortWorks(["lightfoot", "alpha-work", "tyndale", "john-gill"]),
            ["lightfoot", "john-gill", "tyndale", "alpha-work"]
        )
        // Reading preference order keeps Tyndale first when choosing a default work.
        XCTAssertEqual(
            StudyDesk.sortByPreference(["lightfoot", "alpha-work", "tyndale", "john-gill"]),
            ["tyndale", "john-gill", "lightfoot", "alpha-work"]
        )
    }

    func testTyndaleAttributionKeepsCopyrightAndLicence() {
        let copy = CommentaryCatalog.tyndaleAttribution
        XCTAssertTrue(copy.contains("Tyndale Open Study Notes"))
        XCTAssertTrue(copy.contains("Copyright © 2022 by Tyndale House Publishers"))
        XCTAssertTrue(copy.contains("CC BY-SA 4.0"))
        XCTAssertTrue(copy.contains("https://creativecommons.org/licenses/by-sa/4.0/"))
        XCTAssertTrue(copy.contains("https://tyndaleopenresources.com/"))
    }

    // MARK: - Work selection and ranges

    func testPickInitialWorkKeepsRequestedWorkOrPrefersOneCoveringTheVerse() {
        let available = ["tyndale", "john-gill", "lightfoot"]
        XCTAssertEqual(StudyDesk.pickInitialWork(available: available, covering: ["john-gill"], requested: "lightfoot"), "lightfoot")
        XCTAssertNil(StudyDesk.pickInitialWork(available: [], covering: ["john-gill"], requested: "lightfoot"))
        // Not available -> first catalogue-ordered work covering the verse.
        XCTAssertEqual(
            StudyDesk.pickInitialWork(available: available, covering: ["lightfoot", "john-gill"], requested: "missing"),
            "john-gill"
        )
        // None covering -> first available in reading preference order.
        XCTAssertEqual(StudyDesk.pickInitialWork(available: available, covering: [], requested: nil), "tyndale")
        XCTAssertEqual(StudyDesk.pickInitialWork(available: ["lightfoot"], covering: [], requested: nil), "lightfoot")
    }

    func testRangeLabelsReadNaturallyForSingleVersesAndRanges() {
        XCTAssertEqual(StudyDesk.rangeLabel(chapter: 3, verseStart: 16, verseEnd: 16), "3:16")
        XCTAssertEqual(StudyDesk.rangeLabel(chapter: 3, verseStart: 16, verseEnd: 18), "3:16–18")
        XCTAssertEqual(StudyDesk.rangeLabel(entry("john-gill", 43, 3, 1, 2, "body")), "3:1–2")
        XCTAssertEqual(StudyDesk.rangeLabel(CommentaryRangeRef(book: 43, chapter: 3, verseStart: 5, verseEnd: 6)), "3:5–6")
        XCTAssertEqual(StudyDesk.referenceLabel(books: books, book: 43, chapter: 3, verse: 16), "John 3:16")
        XCTAssertEqual(StudyDesk.chapterLabel(books: books, book: 43, chapter: 3), "John 3")
        XCTAssertEqual(CommentaryRangeRef(book: 43, chapter: 3, verseStart: 16, verseEnd: 18).label(books: books), "John 3:16–18")
        XCTAssertEqual(CommentaryRangeRef(book: 43, chapter: 3, verseStart: 16, verseEnd: 16).label(books: books), "John 3:16")
    }

    func testEntriesCoveringIncludesBothRangeEnds() {
        let list = [
            entry("work", 43, 3, 1, 2, "first"),
            entry("work", 43, 3, 5, 5, "second"),
            entry("work", 43, 3, 16, 18, "third"),
        ]
        XCTAssertTrue(StudyDesk.coversVerse(list, verse: 1))
        XCTAssertTrue(StudyDesk.coversVerse(list, verse: 2))
        XCTAssertFalse(StudyDesk.coversVerse(list, verse: 3))
        XCTAssertTrue(StudyDesk.coversVerse(list, verse: 17))
        XCTAssertFalse(StudyDesk.coversVerse(list, verse: 19))
        XCTAssertEqual(StudyDesk.entriesCovering(list, verse: 18).map { $0.body }, ["third"])
        XCTAssertTrue(StudyDesk.entriesCovering(list, verse: 4).isEmpty)
    }

    func testSnippetCollapsesWhitespaceAndShortensLongText() {
        XCTAssertEqual(StudyDesk.plainSnippet("  one\n\ntwo\t three  "), "one two three")
        XCTAssertEqual(StudyDesk.plainSnippet("one two three", limit: 7), "one two…")
        XCTAssertEqual(StudyDesk.plainSnippet("anything", limit: 0), "")
        XCTAssertEqual(StudyDesk.plainSnippet("short", limit: 200), "short")
    }

    func testStudyControlsMeet44ptTargetAndNavigationIsWired() {
        XCTAssertGreaterThanOrEqual(StudyDesk.minTargetHeight, 44)
        XCTAssertEqual(AppSection.study.title, "Study desk")
        XCTAssertEqual(AppSection.study.rawValue, "study")
        XCTAssertTrue(AppSection.libraryTools.contains(.study))
        XCTAssertEqual(AppSection.chapterGuides.title, "Chapter guides")
    }

    // MARK: - Recently read works

    func testRecentRoundTripsAddsDedupesAndCapsTheList() {
        XCTAssertTrue(StudyDesk.parseRecent(nil).isEmpty)
        XCTAssertTrue(StudyDesk.parseRecent("not json").isEmpty)
        XCTAssertTrue(StudyDesk.parseRecent(#"[{"work":"","book":1,"chapter":1,"verse":1}]"#).isEmpty)

        var list: [RecentCommentary] = []
        for verse in 1...10 {
            list = StudyDesk.addRecent(list, work: "john-gill", book: 43, chapter: 3, verse: verse)
        }
        XCTAssertEqual(list.count, StudyDesk.maxRecent)
        XCTAssertEqual(list.first?.verse, 10)
        XCTAssertEqual(list.last?.verse, 3)

        // Same work + passage moves to the front instead of duplicating.
        list = StudyDesk.addRecent(list, work: "lightfoot", book: 43, chapter: 3, verse: 16)
        list = StudyDesk.addRecent(list, work: "john-gill", book: 43, chapter: 3, verse: 5)
        XCTAssertEqual(list.first, RecentCommentary(work: "john-gill", book: 43, chapter: 3, verse: 5))
        XCTAssertEqual(list.filter { $0.work == "john-gill" && $0.verse == 5 }.count, 1)
        XCTAssertEqual(list.count, StudyDesk.maxRecent)

        let decoded = StudyDesk.parseRecent(StudyDesk.encodeRecent(list))
        XCTAssertEqual(decoded, list)
        XCTAssertEqual(decoded.count, StudyDesk.maxRecent)

        // Malformed entries are skipped; duplicates are removed on read.
        let repaired = StudyDesk.parseRecent(#"""
            [{"work":"tyndale","book":43,"chapter":3,"verse":16},
             {"work":"tyndale","book":43,"chapter":3,"verse":16},
             {"work":"tyndale","book":0,"chapter":1,"verse":1}]
            """#)
        XCTAssertEqual(repaired, [RecentCommentary(work: "tyndale", book: 43, chapter: 3, verse: 16)])
        XCTAssertEqual(
            StudyDesk.recentLabel(books: books, item: RecentCommentary(work: "john-gill", book: 43, chapter: 3, verse: 5)),
            "John Gill · John 3:5"
        )
    }

    func testRecentlyReadPersistsInTheUserStoreSetting() throws {
        let directory = FileManager.default.temporaryDirectory
            .appendingPathComponent("emmaus-study-user-\(UUID().uuidString)", isDirectory: true)
        try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        addTeardownBlock { try? FileManager.default.removeItem(at: directory) }
        let url = directory.appendingPathComponent("user.db")
        let user = UserStore(path: url)
        XCTAssertTrue(StudyDesk.parseRecent(user.string(StudyDesk.recentSetting)).isEmpty)
        let list = StudyDesk.addRecent([], work: "john-gill", book: 43, chapter: 3, verse: 16)
        user.setSetting(StudyDesk.recentSetting, StudyDesk.encodeRecent(list))
        let reopened = UserStore(path: url)
        XCTAssertEqual(StudyDesk.parseRecent(reopened.string(StudyDesk.recentSetting)), list)
    }

    // MARK: - Database queries

    private func makeHandle() throws -> (BibleStore, URL) {
        let directory = FileManager.default.temporaryDirectory
            .appendingPathComponent("emmaus-study-desk-\(UUID().uuidString)", isDirectory: true)
        try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        addTeardownBlock { try? FileManager.default.removeItem(at: directory) }
        let db = try Database(path: directory.appendingPathComponent("core.db").path)
        try db.run("CREATE TABLE meta(key TEXT PRIMARY KEY, value TEXT)")
        try db.run("INSERT INTO meta(key,value) VALUES('schema','1')")
        try db.run("""
            CREATE TABLE translations(
              code TEXT PRIMARY KEY, name TEXT, short TEXT, language TEXT, lang_code TEXT,
              year TEXT, license TEXT, attribution TEXT, has_strongs INT DEFAULT 0,
              has_red INT DEFAULT 0, has_interlinear INT DEFAULT 0,
              source TEXT DEFAULT 'local', sort INT, direction TEXT DEFAULT 'ltr'
            )
            """)
        try db.run("INSERT INTO translations(code,name,short,language,lang_code,source,sort) VALUES('BSB','Berean Standard Bible','BSB','English','en','local',1)")
        try db.run("""
            CREATE TABLE books(
              id INTEGER PRIMARY KEY, name TEXT, short TEXT, osis TEXT, testament TEXT,
              genre TEXT, chapters INT, sort INT
            )
            """)
        try db.run("INSERT INTO books VALUES(43,'John','John','John','NT','Gospels',21,43)")
        try db.run("INSERT INTO books VALUES(44,'Acts','Acts','Acts','NT','History',28,44)")
        try db.run("""
            CREATE TABLE verses(
              translation TEXT, book INT, chapter INT, verse INT, text TEXT, tokens TEXT,
              has_red INT DEFAULT 0,
              PRIMARY KEY(translation, book, chapter, verse)
            ) WITHOUT ROWID
            """)
        try db.run("CREATE TABLE commentaries(work TEXT, book INT, chapter INT, verse_start INT, verse_end INT, body TEXT)")

        try db.run("INSERT INTO commentaries VALUES(?,?,?,?,?,?)",
                   ["john-gill", 43, 3, 1, 2, "Regeneration is a work of grace"])
        try db.run("INSERT INTO commentaries VALUES(?,?,?,?,?,?)",
                   ["john-gill", 43, 3, 5, 6, "John the Baptist was sent"])
        try db.run("INSERT INTO commentaries VALUES(?,?,?,?,?,?)",
                   ["john-gill", 43, 3, 16, 17, "God so loved the world"])
        try db.run("INSERT INTO commentaries VALUES(?,?,?,?,?,?)",
                   ["john-gill", 43, 4, 1, 3, "Christ and the Pharisees"])
        try db.run("INSERT INTO commentaries VALUES(?,?,?,?,?,?)",
                   ["john-gill", 44, 1, 1, 2, "The preface to Theophilus"])
        try db.run("INSERT INTO commentaries VALUES(?,?,?,?,?,?)",
                   ["lightfoot", 43, 3, 1, 1, "Nicodemus comes by night"])
        try db.run("INSERT INTO commentaries VALUES(?,?,?,?,?,?)",
                   ["lightfoot", 43, 3, 16, 16, "God so loved the world in Greek"])

        return (BibleStore(db: db), directory)
    }

    func testDatabaseListsWorksCountsEntriesAndChapterRows() throws {
        let (store, _) = try makeHandle()
        XCTAssertEqual(store.commentaryWorks(), ["john-gill", "lightfoot"])
        XCTAssertEqual(store.commentaryWorkCounts(), ["john-gill": 5, "lightfoot": 2])

        let atTwo = store.commentaryForWork("john-gill", book: 43, chapter: 3, verse: 2)
        XCTAssertEqual(atTwo.count, 1)
        XCTAssertEqual(atTwo.first?.verseStart, 1)
        XCTAssertEqual(atTwo.first?.verseEnd, 2)
        // Verse 3 has no entry even though entries surround it.
        XCTAssertTrue(store.commentaryForWork("john-gill", book: 43, chapter: 3, verse: 3).isEmpty)
        // A verse inside a multi-verse range matches too.
        XCTAssertEqual(store.commentaryForWork("john-gill", book: 43, chapter: 3, verse: 17).count, 1)
        XCTAssertEqual(store.commentaryForWork("lightfoot", book: 43, chapter: 3, verse: 16).first?.work, "lightfoot")

        let chapter = store.commentaryChapterForWork("john-gill", book: 43, chapter: 3)
        XCTAssertEqual(chapter.map { $0.verseStart }, [1, 5, 16])
        XCTAssertEqual(store.commentaryChapterForWork("lightfoot", book: 43, chapter: 3).count, 2)
        XCTAssertTrue(store.commentaryChapterForWork("lightfoot", book: 43, chapter: 4).isEmpty)

        let allAtTwo = store.commentary(book: 43, chapter: 3, verse: 2)
        XCTAssertEqual(allAtTwo.map { $0.work }, ["john-gill"])
    }

    func testNeighboursSkipGapsAndCrossChaptersAndBooks() throws {
        let (store, _) = try makeHandle()
        // Inside an entry, Previous/Next move to the previous/next entry, never itself.
        let atOne = store.commentaryNeighbors("john-gill", book: 43, chapter: 3, verse: 1)
        XCTAssertNil(atOne.previous)
        XCTAssertEqual(atOne.next, CommentaryRangeRef(book: 43, chapter: 3, verseStart: 5, verseEnd: 6))

        let atTwo = store.commentaryNeighbors("john-gill", book: 43, chapter: 3, verse: 2)
        XCTAssertNil(atTwo.previous)
        XCTAssertEqual(atTwo.next, CommentaryRangeRef(book: 43, chapter: 3, verseStart: 5, verseEnd: 6))

        // A gap verse lands on the nearest entries before/after it.
        let gap = store.commentaryNeighbors("john-gill", book: 43, chapter: 3, verse: 3)
        XCTAssertEqual(gap.previous, CommentaryRangeRef(book: 43, chapter: 3, verseStart: 1, verseEnd: 2))
        XCTAssertEqual(gap.next, CommentaryRangeRef(book: 43, chapter: 3, verseStart: 5, verseEnd: 6))

        // Next crosses into the following chapter.
        let atSeventeen = store.commentaryNeighbors("john-gill", book: 43, chapter: 3, verse: 17)
        XCTAssertEqual(atSeventeen.previous, CommentaryRangeRef(book: 43, chapter: 3, verseStart: 5, verseEnd: 6))
        XCTAssertEqual(atSeventeen.next, CommentaryRangeRef(book: 43, chapter: 4, verseStart: 1, verseEnd: 3))

        // Previous crosses back a chapter, and Next crosses into Acts.
        let atChapterFour = store.commentaryNeighbors("john-gill", book: 43, chapter: 4, verse: 1)
        XCTAssertEqual(atChapterFour.previous, CommentaryRangeRef(book: 43, chapter: 3, verseStart: 16, verseEnd: 17))
        XCTAssertEqual(atChapterFour.next, CommentaryRangeRef(book: 44, chapter: 1, verseStart: 1, verseEnd: 2))

        // First and last entries of a work have one-sided neighbours.
        let first = store.commentaryNeighbors("john-gill", book: 44, chapter: 1, verse: 1)
        XCTAssertEqual(first.previous, CommentaryRangeRef(book: 43, chapter: 4, verseStart: 1, verseEnd: 3))
        XCTAssertNil(first.next)

        let last = store.commentaryNeighbors("lightfoot", book: 43, chapter: 3, verse: 16)
        XCTAssertEqual(last.previous, CommentaryRangeRef(book: 43, chapter: 3, verseStart: 1, verseEnd: 1))
        XCTAssertNil(last.next)
    }

    func testSearchCanBeScopedToOneWorkOrAcrossAllWorks() throws {
        let (store, _) = try makeHandle()
        let all = store.searchCommentary("loved", limit: 10)
        XCTAssertEqual(Set(all.map { $0.work }), ["john-gill", "lightfoot"])
        let lightfootOnly = store.searchCommentary("loved", limit: 10, work: "lightfoot")
        XCTAssertEqual(lightfootOnly.map { $0.work }, ["lightfoot"])
        XCTAssertTrue(store.searchCommentary("loved", limit: 10, work: "unknown").isEmpty)
        XCTAssertTrue(store.searchCommentary("", limit: 10).isEmpty)
        XCTAssertTrue(store.searchCommentary("loved", limit: 0).isEmpty)
        // Literal '%' and '_' do not act as SQL wildcards.
        XCTAssertTrue(store.searchCommentary("%", limit: 10).isEmpty)
    }
}
