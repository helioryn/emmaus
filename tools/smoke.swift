// Framework-free checks for the search path.
//
// XCTest is not shipped with the Command Line Tools, so `swift test` only runs
// on a machine with full Xcode. This harness compiles the pure sources directly
// and fails loudly, which keeps the search fixes verifiable everywhere:
//
//   bash tools/smoke.sh
//
// The same expectations live in Tests/EmmausTests for the macOS test run.

import Foundation

@main
struct Smoke {
    static var failures = 0

    static func check(_ name: String, _ condition: @autoclosure () -> Bool) {
        if condition() {
            print("  ok   \(name)")
        } else {
            failures += 1
            print("  FAIL \(name)")
        }
    }

    static func equal<T: Equatable>(_ name: String, _ actual: T, _ expected: T) {
        check("\(name) — got \(actual)", actual == expected)
    }

    static func main() throws {
        print("SearchQuery")
        equal("bare word", SearchQuery.ftsExpression("love"), "\"love\"*")
        equal("explicit prefix", SearchQuery.ftsExpression("lov*"), "\"lov\"*")
        equal("AND kept", SearchQuery.ftsExpression("faith AND works"), "\"faith\" AND \"works\"*")
        equal("OR kept", SearchQuery.ftsExpression("love OR grace"), "\"love\" OR \"grace\"*")
        equal("phrase preserved", SearchQuery.ftsExpression("\"in the beginning\""), "\"in the beginning\"")
        equal("lone operator dropped", SearchQuery.ftsExpression("AND"), "")
        equal("leading operator dropped", SearchQuery.ftsExpression("OR love"), "\"love\"*")
        equal("trailing operator dropped", SearchQuery.ftsExpression("faith AND"), "\"faith\"")
        equal("NOT kept", SearchQuery.ftsExpression("faith NOT works"), "\"faith\" NOT \"works\"*")
        equal("one letter", SearchQuery.ftsExpression("a"), "\"a\"")
        equal("FTS operator quoted", SearchQuery.ftsExpression("NEAR("), "\"NEAR\"*")
        equal("empty", SearchQuery.ftsExpression("   "), "")

        let injected = SearchQuery.ftsExpression("love\"; DROP TABLE verses; --")
        check("injection quoted", injected.contains("\"DROP\"") && !injected.contains(";"))
        check("unbalanced quote survives", !SearchQuery.ftsExpression("\"in the beginning").isEmpty)
        check("query capped", SearchQuery.ftsExpression(String(repeating: "love ", count: 200))
            .components(separatedBy: " AND ").count <= 45)
        equal("literal terms", SearchQuery.literalTerms("love grace"), ["love", "grace"])
        equal("literal phrase only", SearchQuery.literalTerms("\"in the beginning\""), [])

        print("Database")
        let root = FileManager.default.currentDirectoryPath + "/Resources/"
        let full = root + "bible-full.db"
        let path = FileManager.default.fileExists(atPath: full) ? full : root + "bible.db"
        guard FileManager.default.fileExists(atPath: path) else {
            print("  skip no bible.db")
            finish()
        }
        let db = try Database(path: path, readonly: true)
        let store = BibleStore(db: db)

        let kjv = store.search("love", translation: "KJV")
        check("KJV finds love", !kjv.isEmpty)
        check("KJV marks snippets", kjv.contains { $0.snippet.contains("⟦") })
        let reported = store.searchReportingErrors("love", translation: "KJV")
        check("search reports no error on a healthy library", reported.error == nil && !reported.hits.isEmpty)
        let nothing = store.searchReportingErrors("zzqqxxnotaword", translation: "KJV")
        check("no match is not an error", nothing.hits.isEmpty && nothing.error == nil)

        let luther = store.search("Liebe", translation: "LUT")
        check("Luther fallback finds Liebe", !luther.isEmpty)
        check("Luther hits tagged", luther.allSatisfy { $0.translation == "LUT" })
        check("Luther snippets marked", luther.contains { $0.snippet.contains("⟦") })

        let chinese = store.search("神", translation: "CUVS")
        check("CUVS fallback finds 神", !chinese.isEmpty)

        check("plain folds Hebrew points", SearchQuery.plain("בְּרֵאשִׁ֖ית") == "בראשית")
        check("plain folds Greek accents", SearchQuery.plain("ἀγάπη") == "αγαπη")
        check("plain folds final sigma", SearchQuery.plain("θεὸς") == "θεοσ")

        let hebrew = store.search("אלהים", translation: "HEB")
        check("HEB unpointed finds אלהים", !hebrew.isEmpty)
        let greek = store.search("θεος", translation: "GRK")
        check("GRK unaccented finds θεος", !greek.isEmpty)
        let greekBook = store.search("λογος", translation: "GRK", scope: .book(43))
        check("GRK scope holds", !greekBook.isEmpty && greekBook.allSatisfy { $0.book == 43 })

        let psalms = store.search("shepherd", translation: "KJV", scope: .book(19))
        check("scope limits to Psalms", !psalms.isEmpty && psalms.allSatisfy { $0.book == 19 })

        check("nonsense is empty", store.search("zzzzqqqxx", translation: "LUT").isEmpty)
        for query in ["AND", "OR", "NOT", "faith AND", "\"", "a*"] {
            _ = store.search(query, translation: "KJV")
        }
        check("hostile queries do not crash", true)

        print("Packs")
        let packsRoot = FileManager.default.currentDirectoryPath + "/dist/packs"
        if FileManager.default.fileExists(atPath: packsRoot + "/core.db") {
            let coreOnly = BibleStore(db: try Database(path: packsRoot + "/core.db", readonly: true))
            check("core chapter loads", coreOnly.chapter(translation: "KJV", book: 43, chapter: 1) != nil)
            check("core search works", !coreOnly.search("love", translation: "KJV").isEmpty)
            check("missing pack is reported", coreOnly.needsPack("LUT"))
            check("missing pack chapter is nil", coreOnly.chapter(translation: "LUT", book: 43, chapter: 1) == nil)

            let withPacks = BibleStore(
                db: try Database(path: packsRoot + "/core.db", readonly: true),
                packs: PackStore(directory: URL(fileURLWithPath: packsRoot))
            )
            check("pack listed as installed", withPacks.isInstalled("LUT"))
            check("pack chapter loads", withPacks.chapter(translation: "LUT", book: 43, chapter: 1) != nil)
            check("pack search finds Liebe", !withPacks.search("Liebe", translation: "LUT").isEmpty)
            check("core search still works with packs", !withPacks.search("love", translation: "KJV").isEmpty)
            check("original language stays in core", withPacks.chapter(translation: "HEB", book: 1, chapter: 1) != nil)

            // A pack downloaded with any filename must import.
            let importDir = FileManager.default.temporaryDirectory
                .appendingPathComponent("emmaus-import-\(UUID().uuidString)")
            try FileManager.default.createDirectory(at: importDir, withIntermediateDirectories: true)
            let source = URL(fileURLWithPath: packsRoot + "/ARB.db")
            let downloaded = importDir.appendingPathComponent("ARB(1).db")
            try FileManager.default.copyItem(at: source, to: downloaded)
            let importStore = PackStore(directory: importDir.appendingPathComponent("packs"))
            let imported = try importStore.install(from: downloaded)
            check("import accepts a renamed file", imported == "ARB" && importStore.isInstalled("ARB"))
            check(
                "import names the pack by code",
                FileManager.default.fileExists(
                    atPath: importDir.appendingPathComponent("packs/ARB.db").path
                )
            )
            try? FileManager.default.removeItem(at: importDir)

            // One installed pack, everything else missing.
            let oneDir = FileManager.default.temporaryDirectory
                .appendingPathComponent("emmaus-one-pack-\(UUID().uuidString)")
            try FileManager.default.createDirectory(at: oneDir, withIntermediateDirectories: true)
            try FileManager.default.copyItem(
                at: URL(fileURLWithPath: packsRoot + "/LUT.db"),
                to: oneDir.appendingPathComponent("LUT.db")
            )
            let onePack = BibleStore(
                db: try Database(path: packsRoot + "/core.db", readonly: true),
                packs: PackStore(directory: oneDir)
            )
            check("only the copied pack is installed", onePack.packs?.codes() == ["LUT"])
            check("Thai is still missing", onePack.needsPack("THA"))
            try? FileManager.default.removeItem(at: oneDir)
        } else {
            print("  skip dist/packs is not built")
        }

        print("Library")
        check("no empty verses", db.scalarInt("SELECT COUNT(*) FROM verses WHERE text IS NULL OR TRIM(text) = ''") == 0)
        check("66 books", db.scalarInt("SELECT COUNT(*) FROM books") == 66)
        check("chapter counts match the text", db.scalarInt("""
            SELECT COUNT(*) FROM books b
            WHERE b.chapters != (SELECT MAX(chapter) FROM verses v WHERE v.translation = 'KJV' AND v.book = b.id)
            """) == 0)
        check("cross-references resolve", db.scalarInt("""
            SELECT COUNT(*) FROM cross_refs c
            LEFT JOIN verses v ON v.translation = 'KJV' AND v.book = c.to_book
              AND v.chapter = c.to_chapter AND v.verse = c.to_verse_start
            WHERE v.verse IS NULL
            """) == 0)
        check("Strong's occurrences resolve", db.scalarInt("""
            SELECT COUNT(*) FROM occurrences o
            LEFT JOIN strongs s ON s.id = o.strongs WHERE s.id IS NULL
            """) == 0)

        print("Personal data")
        let scratch = FileManager.default.temporaryDirectory
            .appendingPathComponent("emmaus-user-\(UUID().uuidString)", isDirectory: true)
        try FileManager.default.createDirectory(at: scratch, withIntermediateDirectories: true)
        defer { try? FileManager.default.removeItem(at: scratch) }

        let healthyPath = scratch.appendingPathComponent("healthy.db")
        let healthy = UserStore(path: healthyPath)
        healthy.saveNote(book: 43, chapter: 1, verse: 1, body: "In the beginning")
        check("healthy store reports no error", healthy.lastError == nil)
        let reopened = UserStore(path: healthyPath)
        equal("note survives a restart", reopened.note(book: 43, chapter: 1, verse: 1)?.body, "In the beginning")

        let corruptPath = scratch.appendingPathComponent("user.db")
        try Data("this is not a sqlite database".utf8).write(to: corruptPath)
        let recovered = UserStore(path: corruptPath)
        check("corrupt file is reported", recovered.lastError?.contains("could not be read") == true)
        let kept = (try? FileManager.default.contentsOfDirectory(atPath: scratch.path)) ?? []
        check("corrupt file is kept as a copy", kept.contains { $0.hasPrefix("user.db.unreadable-") })
        recovered.saveNote(book: 43, chapter: 1, verse: 2, body: "Saved after recovery")
        equal("store works after recovery", recovered.note(book: 43, chapter: 1, verse: 2)?.body, "Saved after recovery")
        let afterRecovery = UserStore(path: corruptPath)
        equal("new notebook persists", afterRecovery.note(book: 43, chapter: 1, verse: 2)?.body, "Saved after recovery")
        check("new notebook opens without an error", afterRecovery.lastError == nil)

        finish()
    }

    static func finish() -> Never {
        if failures == 0 {
            print("\nAll checks passed.")
            exit(0)
        }
        print("\n\(failures) check(s) failed.")
        exit(1)
    }
}
