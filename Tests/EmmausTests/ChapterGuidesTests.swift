import XCTest
@testable import Emmaus

/// Chapter guides: shared model semantics (matching the desktop
/// `DesktopChapterGuides` tests), verse-range clamping, attribution order and
/// the guide-table queries plus older-library fallbacks.
final class ChapterGuidesTests: XCTestCase {
    private let books = [
        Book(id: 43, name: "John", short: "John", osis: "John", testament: "NT", genre: "Gospels", chapters: 21, sort: 43),
        Book(id: 45, name: "Romans", short: "Romans", osis: "Rom", testament: "NT", genre: "Epistles", chapters: 16, sort: 45),
    ]

    private func chapterRow(
        book: Int = 43,
        chapter: Int = 3,
        section: String,
        position: Int,
        body: String,
        detail: String? = nil,
        source: String = "matthew-henry"
    ) -> GuideRow {
        GuideRow(book: book, chapter: chapter, section: section, position: position,
                 body: body, detail: detail, source: source)
    }

    // MARK: - Pure helpers

    func testRangeParsingAndClampingFollowTheStoredDetail() {
        XCTAssertEqual(ChapterGuides.parseRange("1-17"), 1...17)
        XCTAssertEqual(ChapterGuides.parseRange("16-16"), 16...16)
        XCTAssertNil(ChapterGuides.parseRange(nil))
        XCTAssertNil(ChapterGuides.parseRange(""))
        XCTAssertNil(ChapterGuides.parseRange("17-1"))
        XCTAssertNil(ChapterGuides.parseRange("abc"))
        XCTAssertNil(ChapterGuides.parseRange("1-2-3"))
        XCTAssertNil(ChapterGuides.parseRange("0-3"))

        // Clamped to the chapter's real verse numbers (e.g. John 3 has 36 verses).
        XCTAssertEqual(ChapterGuides.resolveRange(1...99, maxVerse: 36), 1...36)
        XCTAssertEqual(ChapterGuides.resolveRange(nil, maxVerse: 36), 1...36)
        XCTAssertEqual(ChapterGuides.resolveRange(30...99, maxVerse: 36), 30...36)
        XCTAssertNil(ChapterGuides.resolveRange(1...5, maxVerse: 0))
        XCTAssertNil(ChapterGuides.resolveRange(nil, maxVerse: 0))
    }

    func testPassageLabelsUseBookNameChapterAndRange() {
        XCTAssertEqual(ChapterGuides.passageLabel(books: books, book: 43, chapter: 3, range: nil), "John 3")
        XCTAssertEqual(ChapterGuides.passageLabel(books: books, book: 43, chapter: 3, range: 16...16), "John 3:16")
        XCTAssertEqual(ChapterGuides.passageLabel(books: books, book: 43, chapter: 3, range: 16...18), "John 3:16–18")
        XCTAssertEqual(ChapterGuides.passageLabel(books: books, book: 45, chapter: 5, range: 8...8), "Romans 5:8")
        XCTAssertEqual(ChapterGuides.passageLabel(books: books, book: 99, chapter: 1, range: 1...1), "99 1:1")
    }

    func testOutlinePrefixAndQuestionNumbersAreReadable() {
        XCTAssertEqual(ChapterGuides.outlinePrefix("I"), "I. ")
        XCTAssertEqual(ChapterGuides.outlinePrefix(nil), "")
        XCTAssertEqual(ChapterGuides.outlinePrefix("  "), "")
        XCTAssertEqual(ChapterGuides.questionNumber(index: 0), 1)
        XCTAssertEqual(ChapterGuides.questionNumber(index: 4), 5)
        XCTAssertEqual(ChapterGuides.paragraphs("one\n\ntwo\n\n"), ["one", "two"])
    }

    func testChapterSectionsGroupRowsInOrderAndKeepQuestionsSorted() {
        let rows = [
            chapterRow(section: ChapterGuides.question, position: 2, body: "Third?"),
            chapterRow(section: ChapterGuides.question, position: 0, body: "First?"),
            chapterRow(section: ChapterGuides.whatHappens, position: 0, body: "Intro."),
            chapterRow(section: ChapterGuides.outline, position: 1, body: "Second point"),
            chapterRow(section: ChapterGuides.outline, position: 0, body: "First point"),
        ]
        let sections = ChapterGuides.chapterSections(rows)
        XCTAssertEqual(sections[ChapterGuides.outline]?.map { $0.body }, ["First point", "Second point"])
        XCTAssertEqual(sections[ChapterGuides.question]?.map { $0.body }, ["First?", "Third?"])
        XCTAssertEqual(sections[ChapterGuides.whatHappens]?.first?.body, "Intro.")
        XCTAssertTrue(ChapterGuides.hasGuideContent(chapterRows: rows, bookRows: []))
        XCTAssertTrue(ChapterGuides.hasGuideContent(chapterRows: [], bookRows: [
            BookGuideRow(book: 43, section: ChapterGuides.christ, position: 0,
                         body: "Christ note", detail: nil, source: "hodgkin-christ-scriptures"),
        ]))
        XCTAssertFalse(ChapterGuides.hasGuideContent(chapterRows: [], bookRows: []))
    }

    func testAttributionsFollowTheFooterOrderAndIncludeOpenbibleOnlyWithConnections() {
        let sources: [String: GuideSource] = [
            "hodgkin-christ-scriptures": GuideSource(
                id: "hodgkin-christ-scriptures",
                title: "Christ in All the Scriptures",
                author: "A. M. Hodgkin",
                edition: "1909",
                licence: "Public domain",
                attribution: "A. M. Hodgkin, Christ in All the Scriptures, 3rd ed. (London: Alfred Holness, 1909), public domain.",
                url: "https://archive.org/details/christinallscrip00hodguoft"
            ),
        ]
        let lines = ChapterGuides.attributionsFor(
            sources: sources,
            usedSourceIDs: ["scofield", "kidder-questions", "matthew-henry", "hodgkin-christ-scriptures"],
            hasConnections: true
        )
        XCTAssertEqual(lines.count, 5)
        XCTAssertEqual(lines[0], ChapterGuides.defaultAttributions[ChapterGuides.sourceMatthewHenry])
        XCTAssertEqual(lines[1], ChapterGuides.defaultAttributions[ChapterGuides.sourceKidder])
        XCTAssertEqual(lines[2], ChapterGuides.defaultAttributions[ChapterGuides.sourceScofield])
        XCTAssertEqual(lines[3], sources["hodgkin-christ-scriptures"]?.attribution)
        XCTAssertEqual(lines[4], "Cross references from www.openbible.info (CC BY 4.0).")

        let chapterOnly = ChapterGuides.attributionsFor(
            sources: [:],
            usedSourceIDs: ["matthew-henry", "matthew-henry"],
            hasConnections: false
        )
        XCTAssertEqual(chapterOnly, [ChapterGuides.defaultAttributions[ChapterGuides.sourceMatthewHenry] ?? ""])

        XCTAssertTrue(
            ChapterGuides.attributionsFor(sources: [:], usedSourceIDs: ["mystery-work"], hasConnections: false)
                .isEmpty
        )
    }

    func testCustomAttributionFromTheLibraryWinsOverTheFallback() {
        let sources: [String: GuideSource] = [
            "matthew-henry": GuideSource(
                id: "matthew-henry",
                title: "Matthew Henry's Commentary",
                author: "Matthew Henry",
                edition: "1706–1710",
                licence: "Public domain",
                attribution: "Custom attribution line.",
                url: "https://example.org"
            ),
        ]
        XCTAssertEqual(
            ChapterGuides.attributionsFor(sources: sources, usedSourceIDs: ["matthew-henry"], hasConnections: false),
            ["Custom attribution line."]
        )
    }

    func testGuideControlsMeet44ptTargetsAndNavigationIsWired() {
        XCTAssertGreaterThanOrEqual(ChapterGuides.minTargetHeight, 44)
        XCTAssertEqual(ChapterGuides.maxConnections, 6)
        XCTAssertEqual(AppSection.chapterGuides.title, "Chapter guides")
        XCTAssertEqual(AppSection.chapterGuides.rawValue, "chapterGuides")
        XCTAssertTrue(AppSection.libraryTools.contains(.chapterGuides))
    }

    // MARK: - Database queries

    private func makeHandle(includeGuideTables: Bool = true) throws -> (BibleStore, Database, URL) {
        let directory = FileManager.default.temporaryDirectory
            .appendingPathComponent("emmaus-guides-\(UUID().uuidString)", isDirectory: true)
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
        try db.run("INSERT INTO books VALUES(45,'Romans','Romans','Rom','NT','Epistles',16,45)")
        try db.run("""
            CREATE TABLE verses(
              translation TEXT, book INT, chapter INT, verse INT, text TEXT, tokens TEXT,
              has_red INT DEFAULT 0,
              PRIMARY KEY(translation, book, chapter, verse)
            ) WITHOUT ROWID
            """)
        guard includeGuideTables else {
            return (BibleStore(db: db), db, directory)
        }
        try db.run("CREATE TABLE chapter_guides(book INT, chapter INT, section TEXT, position INT, body TEXT, detail TEXT, source TEXT)")
        try db.run("CREATE TABLE book_guides(book INT, section TEXT, position INT, body TEXT, detail TEXT, source TEXT)")
        try db.run("CREATE TABLE guide_sources(id TEXT PRIMARY KEY, title TEXT, author TEXT, edition TEXT, licence TEXT, attribution TEXT, url TEXT)")
        try db.run("CREATE TABLE cross_refs(from_book INT, from_chapter INT, from_verse INT, to_book INT, to_chapter INT, to_verse_start INT, to_verse_end INT, votes INT)")

        try db.run("INSERT INTO chapter_guides VALUES(?,?,?,?,?,?,?)",
                   [43, 3, "what_happens", 0, "In this chapter we have, I. The new birth. II. John's testimony.", nil, "matthew-henry"])
        try db.run("INSERT INTO chapter_guides VALUES(?,?,?,?,?,?,?)",
                   [43, 3, "outline", 0, "The new birth (Joh 3:1-21).", "I", "matthew-henry"])
        try db.run("INSERT INTO chapter_guides VALUES(?,?,?,?,?,?,?)",
                   [43, 3, "outline", 1, "John's testimony (Joh 3:22-36).", "II", "matthew-henry"])
        try db.run("INSERT INTO chapter_guides VALUES(?,?,?,?,?,?,?)",
                   [43, 3, "question", 0, "Who came to Jesus by night?", "1-2", "kidder-questions"])
        try db.run("INSERT INTO chapter_guides VALUES(?,?,?,?,?,?,?)",
                   [43, 3, "question", 1, "How can a man be born again?", "3-8", "kidder-questions"])

        try db.run("INSERT INTO book_guides VALUES(?,?,?,?,?,?)",
                   [43, "christ", 0, "John wrote to reveal the Son of God as our Divine Friend.", nil, "hodgkin-christ-scriptures"])
        try db.run("INSERT INTO book_guides VALUES(?,?,?,?,?,?)",
                   [43, "timeline", 0, "The date of John's Gospel falls between A.D. 85 and 90.", nil, "scofield"])

        try db.run("INSERT INTO guide_sources VALUES(?,?,?,?,?,?,?)",
                   ["matthew-henry", "Matthew Henry's Commentary", "Matthew Henry", "1706–1710", "Public domain",
                    "Matthew Henry, Exposition of the Old and New Testaments (1706–1710), public domain.", "https://example.org/mh"])
        try db.run("INSERT INTO guide_sources VALUES(?,?,?,?,?,?,?)",
                   ["kidder-questions", "Questions on the New Testament", "Daniel P. Kidder, ed.", "1850", "Public domain",
                    "Daniel P. Kidder (ed.), Questions on the New Testament (New York: Lane & Scott, 1850), public domain.", "https://example.org/k"])

        // John 3 cross-references: Romans 5:8 (strongest), a same-chapter
        // target that must be excluded, and two smaller targets.
        try db.run("INSERT INTO cross_refs VALUES(43,3,16,45,5,8,8,80)")
        try db.run("INSERT INTO cross_refs VALUES(43,3,15,45,5,8,8,60)")
        try db.run("INSERT INTO cross_refs VALUES(43,3,16,43,3,15,15,999)")
        try db.run("INSERT INTO cross_refs VALUES(43,3,17,45,8,32,32,40)")
        try db.run("INSERT INTO cross_refs VALUES(43,3,1,62,4,9,10,30)")
        return (BibleStore(db: db), db, directory)
    }

    func testDatabaseReadsChapterGuidesInOrder() throws {
        let (store, _, _) = try makeHandle()
        let rows = store.chapterGuides(book: 43, chapter: 3)
        XCTAssertEqual(rows.count, 5)
        let sections = ChapterGuides.chapterSections(rows)
        XCTAssertEqual(sections[ChapterGuides.whatHappens]?.count, 1)
        XCTAssertEqual(sections[ChapterGuides.outline]?.map { $0.detail ?? "" }, ["I", "II"])
        XCTAssertEqual(sections[ChapterGuides.question]?.map { $0.body },
                       ["Who came to Jesus by night?", "How can a man be born again?"])
        XCTAssertEqual(sections[ChapterGuides.question]?.map { $0.detail ?? "" }, ["1-2", "3-8"])
        XCTAssertEqual(sections[ChapterGuides.question]?.first?.source, "kidder-questions")
        XCTAssertTrue(store.chapterGuides(book: 43, chapter: 4).isEmpty)
    }

    func testDatabaseReadsBookGuidesAndAttributionSources() throws {
        let (store, _, _) = try makeHandle()
        let bookRows = store.bookGuides(book: 43)
        XCTAssertEqual(Set(bookRows.map { $0.section }), ["christ", "timeline"])
        let christ = bookRows.first { $0.section == "christ" }
        XCTAssertEqual(christ?.source, "hodgkin-christ-scriptures")
        XCTAssertEqual(christ?.position, 0)
        XCTAssertTrue(christ?.body.contains("Divine Friend") ?? false)
        let sources = store.guideSources()
        XCTAssertEqual(Set(sources.keys), ["matthew-henry", "kidder-questions"])
        XCTAssertEqual(
            sources["kidder-questions"]?.attribution,
            "Daniel P. Kidder (ed.), Questions on the New Testament (New York: Lane & Scott, 1850), public domain."
        )
        XCTAssertTrue(store.bookGuides(book: 44).isEmpty)
        XCTAssertFalse(store.guideSources().isEmpty)
    }

    func testConnectionsSumVotesExcludeSameChapterAndOrderByScore() throws {
        let (store, _, _) = try makeHandle()
        let connections = store.chapterConnections(book: 43, chapter: 3)
        // Same-chapter John 3:15 is excluded even though it has the most votes.
        XCTAssertEqual(connections.count, 3)
        XCTAssertEqual(connections[0].book, 45)
        XCTAssertEqual(connections[0].chapter, 5)
        XCTAssertEqual(connections[0].verseStart, 8)
        XCTAssertEqual(connections[0].score, 140)
        XCTAssertEqual(connections[1].score, 40)
        XCTAssertEqual(connections[2].score, 30)
        XCTAssertEqual(connections[2].book, 62)

        // Limit is clamped; an unknown chapter returns nothing.
        XCTAssertEqual(store.chapterConnections(book: 43, chapter: 3, limit: 1).count, 1)
        XCTAssertEqual(store.chapterConnections(book: 43, chapter: 3, limit: 0).count, 1)
        XCTAssertTrue(store.chapterConnections(book: 43, chapter: 4).isEmpty)
    }

    func testOlderLibraryWithoutGuideTablesReturnsEmptyListsInsteadOfCrashing() throws {
        let (store, db, _) = try makeHandle(includeGuideTables: false)
        XCTAssertTrue(store.chapterGuides(book: 43, chapter: 3).isEmpty)
        XCTAssertTrue(store.bookGuides(book: 43).isEmpty)
        XCTAssertTrue(store.guideSources().isEmpty)
        XCTAssertTrue(store.chapterConnections(book: 43, chapter: 3).isEmpty)
        XCTAssertNil(db.lastError)
    }
}
