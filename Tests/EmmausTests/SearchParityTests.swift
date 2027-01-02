import XCTest
@testable import Emmaus

/// A tiny temporary library mirroring the generated schema. CI's macOS job has
/// no bundled `Resources/bible.db`, so these tests must build their own SQLite
/// fixture instead of relying on `openLibraryDatabase()`.
private enum ParityFixture {
    struct Handle {
        let directory: URL
        let store: BibleStore
    }

    static func make() throws -> Handle {
        let directory = FileManager.default.temporaryDirectory
            .appendingPathComponent("emmaus-search-parity-\(UUID().uuidString)", isDirectory: true)
        try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        let db = try Database(path: directory.appendingPathComponent("fixture.db").path)
        try createSchema(db)
        try seed(db)
        return Handle(directory: directory, store: BibleStore(db: db))
    }

    static func cleanup(_ handle: Handle) {
        try? FileManager.default.removeItem(at: handle.directory)
    }

    private static func createSchema(_ db: Database) throws {
        try db.run("""
            CREATE TABLE translations(
              code TEXT PRIMARY KEY, name TEXT, short TEXT, language TEXT, lang_code TEXT,
              year TEXT, license TEXT, attribution TEXT, has_strongs INT DEFAULT 0,
              has_red INT DEFAULT 0, has_interlinear INT DEFAULT 0,
              source TEXT DEFAULT 'local', sort INT, direction TEXT DEFAULT 'ltr'
            )
            """)
        try db.run("""
            CREATE TABLE books(
              id INTEGER PRIMARY KEY, name TEXT, short TEXT, osis TEXT, testament TEXT,
              genre TEXT, chapters INT, sort INT
            )
            """)
        try db.run("""
            CREATE TABLE verses(
              translation TEXT, book INT, chapter INT, verse INT, text TEXT, tokens TEXT,
              has_red INT DEFAULT 0,
              PRIMARY KEY(translation, book, chapter, verse)
            ) WITHOUT ROWID
            """)
        try db.run("""
            CREATE VIRTUAL TABLE search USING fts4(
              translation, book, chapter, verse, text,
              tokenize=unicode61 "remove_diacritics=1"
            )
            """)
        try db.run("""
            CREATE TABLE commentaries(
              id INTEGER PRIMARY KEY, work TEXT, book INT, chapter INT,
              verse_start INT, verse_end INT, body TEXT
            )
            """)
        try db.run("""
            CREATE TABLE dictionary(
              id INTEGER PRIMARY KEY, source TEXT, headword TEXT, body TEXT
            )
            """)
        try db.run("""
            CREATE TABLE strongs(
              id TEXT PRIMARY KEY, lang TEXT, lemma TEXT, translit TEXT, pronounce TEXT,
              derivation TEXT, definition TEXT, kjv_usage TEXT, gloss TEXT, morph TEXT,
              parent TEXT, source TEXT, extended TEXT
            )
            """)
    }

    private static func translation(
        _ db: Database,
        code: String,
        name: String,
        short: String,
        langCode: String,
        sort: Int
    ) throws {
        try db.run(
            """
            INSERT INTO translations(
              code, name, short, language, lang_code, year, license, attribution,
              has_strongs, has_red, has_interlinear, source, sort, direction
            ) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?)
            """,
            [code, name, short, name, langCode, "", "Public domain",
             "\(short) credit", 0, 0, 0, "local", sort, "ltr"]
        )
    }

    private static func verse(
        _ db: Database,
        _ translation: String,
        _ book: Int,
        _ chapter: Int,
        _ verse: Int,
        _ text: String
    ) throws {
        try db.run(
            "INSERT INTO verses(translation,book,chapter,verse,text,tokens,has_red) VALUES(?,?,?,?,?,?,0)",
            [translation, book, chapter, verse, text, "[]"]
        )
    }

    private static func fts(
        _ db: Database,
        _ translation: String,
        _ book: Int,
        _ chapter: Int,
        _ verse: Int,
        _ text: String
    ) throws {
        try db.run(
            "INSERT INTO search(translation,book,chapter,verse,text) VALUES(?,?,?,?,?)",
            [translation, book, chapter, verse, text]
        )
    }

    private static func seed(_ db: Database) throws {
        try translation(db, code: "KJV", name: "King James Version", short: "KJV", langCode: "en", sort: 1)
        try translation(db, code: "BSB", name: "Berean Standard Bible", short: "BSB", langCode: "en", sort: 2)
        try translation(db, code: "LUT", name: "Luther 1912", short: "LUT", langCode: "de", sort: 3)
        try translation(db, code: "GRK", name: "Greek New Testament", short: "GRK", langCode: "grc", sort: 4)
        try translation(db, code: "HEB", name: "Hebrew Bible", short: "HEB", langCode: "he", sort: 5)
        try translation(db, code: "TR", name: "Textus Receptus", short: "TR", langCode: "grc", sort: 6)

        for book in DemoBooks.all {
            try db.run(
                "INSERT INTO books(id,name,short,osis,testament,genre,chapters,sort) VALUES(?,?,?,?,?,?,?,?)",
                [book.id, book.name, book.short, book.osis, book.testament, book.genre, book.chapters, book.sort]
            )
        }

        let genesis = "In the beginning God created the heavens and the earth."
        let psalmLove = "I love the LORD, because he has heard my voice."
        let psalmBeloved = "A beloved friend is precious."
        let shepherd = "The LORD is my shepherd; I shall not want."
        let john316 = "For God so loved the world, that he gave his only begotten Son."
        let john317 = "For God sent not his Son into the world to condemn the world."
        let bsb316 = "For God so loved the world, that he gave his one and only Son."
        let james13 = "knowing that the testing of your faith produces endurance"
        let james214 = "What good is it, my brothers, if someone says he has faith but does not have works?"
        let james221 = "Was not Abraham our father justified by works when he offered up his son Isaac?"
        let jude3 = "Beloved, while I was eager to write to you about our common salvation, " +
            "I found it necessary to write appealing to you to contend for the faith."
        let greek = "οὕτως γὰρ ἠγάπησεν ὁ θεὸς τὸν κόσμον"
        let greekDecoy = "ὀνόματι Τιμόθεος, υἱὸς γυναικὸς Ἰουδαίας"
        let hebrewTarget = "בְּרֵאשִׁית בָּרָא אֱלֹהִים אֵת הַשָּׁמַיִם"
        let hebrewDecoy = "אלהים רועי בנאות דשא"
        let luther = "Denn also hat Gott die Welt geliebt."

        try verse(db, "KJV", 1, 1, 1, genesis)
        try verse(db, "KJV", 19, 1, 1, psalmLove)
        try verse(db, "KJV", 19, 1, 2, psalmBeloved)
        try verse(db, "KJV", 19, 23, 1, shepherd)
        try verse(db, "KJV", 43, 3, 16, john316)
        try verse(db, "KJV", 43, 3, 17, john317)
        try verse(db, "KJV", 59, 1, 3, james13)
        try verse(db, "KJV", 59, 2, 14, james214)
        try verse(db, "KJV", 59, 2, 21, james221)
        try verse(db, "KJV", 65, 1, 3, jude3)
        try verse(db, "BSB", 43, 3, 16, bsb316)
        try verse(db, "BSB", 65, 1, 3, jude3)
        try verse(db, "GRK", 43, 3, 16, greek)
        try verse(db, "GRK", 44, 16, 1, greekDecoy)
        try verse(db, "TR", 43, 3, 16, greek)
        try verse(db, "TR", 44, 16, 1, greekDecoy)
        try verse(db, "TR", 44, 16, 2, "θεος αγαπη")
        try verse(db, "HEB", 1, 1, 1, hebrewTarget)
        try verse(db, "HEB", 19, 23, 2, hebrewDecoy)
        try verse(db, "LUT", 43, 3, 16, luther)
        try verse(db, "LUT", 43, 3, 17, "discount 50% today")
        try verse(db, "LUT", 43, 3, 18, "discount 500 only")
        try verse(db, "LUT", 43, 3, 19, "code a_b now")
        try verse(db, "LUT", 43, 3, 20, "code axb now")

        try fts(db, "KJV", 1, 1, 1, genesis)
        try fts(db, "KJV", 19, 1, 1, psalmLove)
        try fts(db, "KJV", 19, 1, 2, psalmBeloved)
        try fts(db, "KJV", 19, 23, 1, shepherd)
        try fts(db, "KJV", 43, 3, 16, john316)
        try fts(db, "KJV", 43, 3, 17, john317)
        try fts(db, "KJV", 59, 1, 3, james13)
        try fts(db, "KJV", 59, 2, 14, james214)
        try fts(db, "KJV", 59, 2, 21, james221)
        try fts(db, "KJV", 65, 1, 3, jude3)
        try fts(db, "BSB", 43, 3, 16, bsb316)
        try fts(db, "TR", 44, 16, 2, "θεος αγαπη")

        let commentaries: [[Any?]] = [
            ["MH", 43, 3, 16, 16, "Commentary body about love and grace"],
            ["MH", 1, 1, 1, 1, "Commentary body about creation"],
            ["MH", 1, 1, 2, 2, "Commentary mentions 100% grace_100% literally"],
        ]
        for row in commentaries {
            try db.run(
                "INSERT INTO commentaries(work,book,chapter,verse_start,verse_end,body) VALUES(?,?,?,?,?,?)",
                row
            )
        }

        let dictionary: [[Any?]] = [
            [1, "Easton", "Love", "Love body about charity"],
            [2, "Smith", "Love", "Smith love entry"],
            [3, "Easton", "Grace", "Grace body"],
            [4, "Easton", "Mercy", "Mercy body about love and grace"],
            [5, "Easton", "Numbers", "100% literal mark and 1000 reasons"],
            [6, "Easton", "Count", "1000 reasons only"],
        ]
        for row in dictionary {
            try db.run(
                "INSERT INTO dictionary(id,source,headword,body) VALUES(?,?,?,?)",
                row
            )
        }

        try db.run(
            "INSERT INTO strongs VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?)",
            ["G25", "greek", "αγαπαω", "agapao", "ag-ap-ah-o", "", "to love", "loved", "love", "", "", "", ""]
        )
        try db.run(
            "INSERT INTO strongs VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?)",
            ["G26", "greek", "αγαπη", "agape", "ag-ah-pay", "", "love", "love", "love", "", "", "", ""]
        )
        try db.run(
            "INSERT INTO strongs VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?)",
            ["H430", "hebrew", "אלהים", "elohim", "el-o-heem", "", "God", "God", "God", "", "", "", ""]
        )
    }
}

@MainActor
final class SearchParityTests: XCTestCase {

    private func makeFixture() throws -> ParityFixture.Handle {
        let handle = try ParityFixture.make()
        addTeardownBlock { ParityFixture.cleanup(handle) }
        return handle
    }

    private func makeApp(_ fixture: ParityFixture.Handle) -> AppState {
        let user = UserStore(path: fixture.directory.appendingPathComponent("user.db"))
        return AppState(bible: fixture.store, user: user)
    }

    // MARK: - Diacritic search union

    func testDiacriticSearchUnionsLiteralDecoysWithAccentedTargets() throws {
        let store = try makeFixture().store

        // "Τιμόθεος" contains the unaccented substring "θεος", so the literal
        // LIKE scan finds it; the accented John 3:16 "θεὸς" only matches through
        // accent folding. Both must survive the union.
        let greekHits = store.search("θεος", translation: "GRK")
        XCTAssertEqual(
            Set(greekHits.map { "\($0.book):\($0.chapter):\($0.verse)" }),
            Set(["43:3:16", "44:16:1"])
        )
        let greekTarget = try XCTUnwrap(greekHits.first { $0.book == 43 })
        XCTAssertTrue(greekTarget.text.contains("θεὸς"))
        let greekDecoy = try XCTUnwrap(greekHits.first { $0.book == 44 })
        XCTAssertTrue(greekDecoy.text.contains("Τιμόθεος"))
        XCTAssertTrue(greekDecoy.snippet.contains("⟦"))

        // Same class of bug for Hebrew: an unpointed literal decoy must not hide
        // the pointed target.
        let hebrewHits = store.search("אלהים", translation: "HEB")
        XCTAssertEqual(
            Set(hebrewHits.map { "\($0.book):\($0.chapter):\($0.verse)" }),
            Set(["1:1:1", "19:23:2"])
        )
        let hebrewTarget = try XCTUnwrap(hebrewHits.first { $0.book == 1 })
        XCTAssertTrue(hebrewTarget.text.contains("אֱלֹהִים"))
        let hebrewDecoy = try XCTUnwrap(hebrewHits.first { $0.book == 19 })
        XCTAssertTrue(hebrewDecoy.text.contains("אלהים"))
        XCTAssertTrue(hebrewDecoy.snippet.contains("⟦"))
    }

    func testIndexedDiacriticSearchUnionsFtsLiteralAndFoldedMatches() throws {
        let store = try makeFixture().store

        let hits = store.search("θεος", translation: "TR")
        XCTAssertEqual(
            Set(hits.map { "\($0.book):\($0.chapter):\($0.verse)" }),
            Set(["43:3:16", "44:16:1", "44:16:2"])
        )
        XCTAssertEqual(hits.count, 3, "union must dedupe verses found by more than one path")
        // FTS hit keeps its relevance rank ahead of score-1 literal/folded extras.
        XCTAssertEqual(hits.first?.book, 44)
        XCTAssertEqual(hits.first?.chapter, 16)
        XCTAssertEqual(hits.first?.verse, 2)
        // The literal decoy gets its highlight even when folding also finds it.
        let decoy = try XCTUnwrap(hits.first { $0.book == 44 && $0.chapter == 16 && $0.verse == 1 })
        XCTAssertTrue(decoy.snippet.contains("⟦"))

        let limited = store.search("θεος", translation: "TR", limit: 2)
        XCTAssertEqual(limited.count, 2)
    }

    // MARK: - Typo-tolerant fallback

    func testTypoSearchFallsBackToCorrectedQueryAndHighlights() throws {
        let store = try makeFixture().store

        let outcome = store.searchReportingErrors("begining", translation: "KJV")
        XCTAssertNil(outcome.error)
        XCTAssertEqual(outcome.correctedQuery, "beginning")
        XCTAssertEqual(
            outcome.hits.map { "\($0.book):\($0.chapter):\($0.verse)" },
            ["1:1:1"]
        )
        let hit = try XCTUnwrap(outcome.hits.first)
        XCTAssertEqual(hit.translation, "KJV")
        XCTAssertTrue(hit.snippet.contains("⟦beginning⟧"))

        // A valid word is not rewritten and reports no correction.
        let exact = store.searchReportingErrors("beginning", translation: "KJV")
        XCTAssertNil(exact.correctedQuery)
        XCTAssertEqual(exact.hits.map { "\($0.book):\($0.chapter):\($0.verse)" }, ["1:1:1"])
    }

    func testMultiWordTypoAndUnindexedLiteralTypoAreCorrected() throws {
        let store = try makeFixture().store

        let multi = store.searchReportingErrors("beginning creatd", translation: "KJV")
        XCTAssertEqual(multi.correctedQuery, "beginning created")
        XCTAssertEqual(
            multi.hits.map { "\($0.book):\($0.chapter):\($0.verse)" },
            ["1:1:1"]
        )
        XCTAssertTrue(multi.hits.first?.snippet.contains("⟦") ?? false)

        // LUT has no FTS rows, so this exercises the literal fallback.
        let literal = store.searchReportingErrors("discountt", translation: "LUT")
        XCTAssertEqual(literal.correctedQuery, "discount")
        XCTAssertEqual(literal.hits.map(\.verse), [17, 18])
        XCTAssertTrue(literal.hits.allSatisfy { $0.snippet.contains("⟦discount⟧") })
    }

    func testPhrasesStrongsAndReferencesStayUncorrected() throws {
        let store = try makeFixture().store

        XCTAssertNil(store.searchReportingErrors("\"in the begining\"", translation: "KJV").correctedQuery)
        XCTAssertNil(store.searchReportingErrors("G26", translation: "KJV").correctedQuery)
        XCTAssertNil(store.searchReportingErrors("John 3:16", translation: "KJV").correctedQuery)
    }

    func testAppStatePublishesCorrectedQueryForTypoSearches() async throws {
        let fixture = try makeFixture()
        let app = makeApp(fixture)
        app.searchTranslation = "KJV"

        app.searchQuery = "begining"
        app.runSearch()
        await waitForSearch(app)
        XCTAssertTrue(app.hasSearched)
        XCTAssertEqual(app.searchCorrectedQuery, "beginning")
        XCTAssertEqual(
            app.searchResults.map { "\($0.book):\($0.chapter):\($0.verse)" },
            ["1:1:1"]
        )

        app.searchQuery = "beginning"
        app.runSearch()
        await waitForSearch(app)
        XCTAssertNil(app.searchCorrectedQuery)
        XCTAssertEqual(
            app.searchResults.map { "\($0.book):\($0.chapter):\($0.verse)" },
            ["1:1:1"]
        )
    }

    // MARK: - Book scope, FTS ranking and OR semantics

    func testBookScopeKeepsFtsRankingAndOrSemantics() throws {
        let store = try makeFixture().store

        // FTS "love"* finds "love" but not the "beloved" token; a literal
        // fallback would have returned both.
        let psalms = store.search("love", translation: "KJV", scope: .book(19))
        XCTAssertEqual(psalms.map { "\($0.chapter):\($0.verse)" }, ["1:1"])
        XCTAssertTrue(psalms.allSatisfy { $0.snippet.contains("⟦") })

        // FTS OR matches either term; literal fallback flattens OR to AND.
        let jamesScope = SearchScope.book(59)
        let orHits = store.search("faith OR works", translation: "KJV", scope: jamesScope)
        XCTAssertEqual(
            Set(orHits.map { "\($0.chapter):\($0.verse)" }),
            Set(["1:3", "2:14", "2:21"])
        )
        let andHits = store.search("faith AND works", translation: "KJV", scope: jamesScope)
        XCTAssertEqual(andHits.map { "\($0.chapter):\($0.verse)" }, ["2:14"])
        XCTAssertTrue(store.search("faith OR works", translation: "KJV", scope: .book(43)).isEmpty)

        // Book scopes still work in the literal fallback path.
        let luther = store.search("discount", translation: "LUT", scope: .book(43))
        XCTAssertEqual(luther.map(\.verse), [17, 18])
        XCTAssertTrue(store.search("discount", translation: "LUT", scope: .book(19)).isEmpty)
    }

    // MARK: - Commentary, dictionary and Strong's LIKE escaping

    func testCommentarySearchTokenizesAndEscapesLikeWildcards() throws {
        let store = try makeFixture().store

        let both = store.searchCommentary("love grace")
        XCTAssertTrue(both.contains { $0.work == "MH" && $0.book == 43 && $0.verseStart == 16 })
        XCTAssertTrue(store.searchCommentary("love missing").isEmpty)

        let percent = store.searchCommentary("100%")
        XCTAssertTrue(percent.contains { $0.book == 1 && $0.verseStart == 2 })
        XCTAssertTrue(store.searchCommentary("gr_ce").isEmpty)
        XCTAssertEqual(store.searchCommentary("grace_100%").count, 1)
        XCTAssertTrue(store.searchCommentary("   ").isEmpty)
    }

    func testDictionarySearchTokenizesAndEscapesLikeWildcards() throws {
        let store = try makeFixture().store

        XCTAssertEqual(store.dictionarySearch("love charity").map(\.headword), ["Love"])
        XCTAssertTrue(store.dictionarySearch("love missing").isEmpty)
        XCTAssertEqual(store.dictionarySearch("love grace").map(\.headword), ["Mercy"])
        XCTAssertTrue(store.dictionarySearch("gr_ce").isEmpty)
        XCTAssertEqual(store.dictionarySearch("100%").map(\.headword), ["Numbers"])
        XCTAssertFalse(store.dictionarySearch("").isEmpty)
        XCTAssertFalse(store.dictionarySearch("", source: "Easton").isEmpty)
        XCTAssertEqual(store.dictionarySearch("", source: "Smith").map(\.headword), ["Love"])
    }

    func testLiteralFallbackEscapesWildcards() throws {
        let store = try makeFixture().store

        XCTAssertEqual(store.search("50%", translation: "LUT").map(\.verse), [17])
        XCTAssertEqual(store.search("a_b", translation: "LUT").map(\.verse), [19])
        XCTAssertEqual(store.search("discount", translation: "LUT").map(\.verse), [17, 18])
        XCTAssertEqual(store.search("discount today", translation: "LUT").map(\.verse), [17])
        XCTAssertTrue(store.search("discount missing", translation: "LUT").isEmpty)
    }

    func testStrongsLookupEscapesLikeWildcards() throws {
        let store = try makeFixture().store

        XCTAssertEqual(store.strongs(id: "G0025")?.id, "G25")
        XCTAssertNil(store.strongs(id: "G25%"))
        XCTAssertNil(store.strongs(id: "G2_"))
        XCTAssertEqual(store.searchStrongs("love").first?.id, "G25")
    }

    // MARK: - Single-chapter references and out-of-range verse validation

    func testOpenReferenceSingleChapterBookSelectsTheVerse() throws {
        let fixture = try makeFixture()
        let app = makeApp(fixture)

        app.open(reference: "Jude 3")
        XCTAssertEqual(app.bookId, 65)
        XCTAssertEqual(app.chapter, 1)
        XCTAssertEqual(app.selectedVerse, 3)
        XCTAssertEqual(app.history.last?.book, 65)
        XCTAssertEqual(app.history.last?.chapter, 1)
        XCTAssertEqual(app.history.last?.verse, 3)
    }

    func testOutOfRangeVerseIsDroppedBeforeSelectionAndHistory() throws {
        let fixture = try makeFixture()
        let app = makeApp(fixture)

        app.open(reference: "John 3:99")
        XCTAssertEqual(app.bookId, 43)
        XCTAssertEqual(app.chapter, 3)
        XCTAssertNil(app.selectedVerse)
        XCTAssertEqual(app.history.last?.book, 43)
        XCTAssertEqual(app.history.last?.chapter, 3)
        XCTAssertNil(app.history.last?.verse)

        app.open(reference: "Jude 99")
        XCTAssertEqual(app.bookId, 65)
        XCTAssertEqual(app.chapter, 1)
        XCTAssertNil(app.selectedVerse)
        XCTAssertEqual(app.history.last?.book, 65)
        XCTAssertEqual(app.history.last?.chapter, 1)
        XCTAssertNil(app.history.last?.verse)

        app.open(reference: "John 3:16")
        XCTAssertEqual(app.bookId, 43)
        XCTAssertEqual(app.chapter, 3)
        XCTAssertEqual(app.selectedVerse, 16)
        XCTAssertEqual(app.history.last?.verse, 16)
    }

    func testSearchReferenceParsingUsesSingleChapterMappingAndDropsMissingVerse() throws {
        let fixture = try makeFixture()
        let app = makeApp(fixture)

        app.searchQuery = "Jude 3"
        app.runSearch()
        XCTAssertEqual(app.bookId, 65)
        XCTAssertEqual(app.chapter, 1)
        XCTAssertEqual(app.selectedVerse, 3)

        app.searchQuery = "John 3:99"
        app.runSearch()
        XCTAssertEqual(app.bookId, 43)
        XCTAssertEqual(app.chapter, 3)
        XCTAssertNil(app.selectedVerse)
        XCTAssertNil(app.history.last?.verse)
    }

    // MARK: - Repeated searches

    /// Waits for the off-main search to deliver its results back to the app.
    private func waitForSearch(
        _ app: AppState,
        file: StaticString = #filePath,
        line: UInt = #line
    ) async {
        let deadline = Date().addingTimeInterval(5)
        while app.isSearching && Date() < deadline {
            try? await Task.sleep(nanoseconds: 10_000_000)
        }
        XCTAssertFalse(app.isSearching, "search did not finish before the timeout", file: file, line: line)
    }

    func testSecondWordSearchAfterReturningToSearchReplacesResults() async throws {
        let fixture = try makeFixture()
        let app = makeApp(fixture)
        app.searchTranslation = "KJV"

        app.searchQuery = "God"
        app.runSearch()
        await waitForSearch(app)
        XCTAssertTrue(app.hasSearched)
        XCTAssertEqual(
            Set(app.searchResults.map { "\($0.book):\($0.chapter):\($0.verse)" }),
            Set(["1:1:1", "43:3:16", "43:3:17"])
        )

        // Open a result, then come back to Search for another term.
        app.open(book: 43, chapter: 3, verse: 16)
        XCTAssertEqual(app.section, .read)
        app.section = .search

        app.searchQuery = "shepherd"
        app.runSearch()
        await waitForSearch(app)
        XCTAssertTrue(app.hasSearched)
        XCTAssertEqual(app.searchResults.map { "\($0.book):\($0.chapter):\($0.verse)" }, ["19:23:1"])
        XCTAssertFalse(app.searchResults.contains { $0.book == 43 || $0.book == 1 })
    }

    func testSameQueryAfterScopeChangeUsesTheNewScope() async throws {
        let fixture = try makeFixture()
        let app = makeApp(fixture)
        app.searchTranslation = "KJV"

        app.searchQuery = "faith"
        app.runSearch()
        await waitForSearch(app)
        XCTAssertEqual(
            Set(app.searchResults.map { "\($0.book):\($0.chapter):\($0.verse)" }),
            Set(["59:1:3", "59:2:14", "65:1:3"])
        )

        app.searchScope = .book(65)
        app.runSearch()
        await waitForSearch(app)
        XCTAssertEqual(app.searchResults.map { "\($0.book):\($0.chapter):\($0.verse)" }, ["65:1:3"])
    }

    func testReferenceSearchResetsSearchStateAndNextSearchWorks() async throws {
        let fixture = try makeFixture()
        let app = makeApp(fixture)
        app.searchTranslation = "KJV"

        app.searchQuery = "love"
        app.runSearch()
        await waitForSearch(app)
        XCTAssertFalse(app.searchResults.isEmpty)
        XCTAssertFalse(app.commentaryHits.isEmpty)
        XCTAssertFalse(app.dictionaryHits.isEmpty)

        app.searchQuery = "John 3:16"
        app.runSearch()
        XCTAssertEqual(app.section, .read)
        XCTAssertEqual(app.bookId, 43)
        XCTAssertEqual(app.chapter, 3)
        XCTAssertEqual(app.selectedVerse, 16)
        XCTAssertFalse(app.isSearching)
        XCTAssertFalse(app.hasSearched)
        XCTAssertTrue(app.searchQuery.isEmpty)
        XCTAssertTrue(app.searchResults.isEmpty)
        XCTAssertTrue(app.noteHits.isEmpty)
        XCTAssertTrue(app.commentaryHits.isEmpty)
        XCTAssertTrue(app.dictionaryHits.isEmpty)

        // Returning to Search and looking up a word must start clean and work.
        app.section = .search
        app.searchQuery = "shepherd"
        app.runSearch()
        await waitForSearch(app)
        XCTAssertEqual(app.section, .search)
        XCTAssertTrue(app.hasSearched)
        XCTAssertEqual(app.searchResults.map { "\($0.book):\($0.chapter):\($0.verse)" }, ["19:23:1"])
    }

    func testStrongsSearchFromTheSearchBarResetsSearchState() async throws {
        let fixture = try makeFixture()
        let app = makeApp(fixture)
        app.searchTranslation = "KJV"

        app.searchQuery = "love"
        app.runSearch()
        await waitForSearch(app)

        app.searchQuery = "G26"
        app.runSearch()
        XCTAssertEqual(app.section, .wordStudy)
        XCTAssertEqual(app.wordStudyQuery, "G26")
        XCTAssertEqual(app.wordStudyResults.first?.id, "G26")
        XCTAssertTrue(app.searchQuery.isEmpty)
        XCTAssertFalse(app.hasSearched)
        XCTAssertFalse(app.isSearching)
        XCTAssertTrue(app.searchResults.isEmpty)
    }

    func testClearSearchResetsEverythingAndNewSearchWorks() async throws {
        let fixture = try makeFixture()
        let app = makeApp(fixture)
        app.searchTranslation = "KJV"

        app.searchQuery = "love"
        app.runSearch()
        await waitForSearch(app)
        XCTAssertFalse(app.searchResults.isEmpty)
        XCTAssertFalse(app.commentaryHits.isEmpty)
        XCTAssertFalse(app.dictionaryHits.isEmpty)

        app.clearSearch()
        XCTAssertTrue(app.searchQuery.isEmpty)
        XCTAssertFalse(app.hasSearched)
        XCTAssertFalse(app.isSearching)
        XCTAssertNil(app.searchError)
        XCTAssertTrue(app.searchResults.isEmpty)
        XCTAssertTrue(app.noteHits.isEmpty)
        XCTAssertTrue(app.commentaryHits.isEmpty)
        XCTAssertTrue(app.dictionaryHits.isEmpty)

        app.searchQuery = "shepherd"
        app.runSearch()
        await waitForSearch(app)
        XCTAssertTrue(app.hasSearched)
        XCTAssertEqual(app.searchResults.map { "\($0.book):\($0.chapter):\($0.verse)" }, ["19:23:1"])
    }
}
