import Foundation

final class BibleStore {
    let db: Database
    /// Optional translation packs, attached by code. Core translations live in `db`.
    let packs: PackStore?
    private(set) var translations: [Translation] = []
    private(set) var books: [Book] = []
    private(set) var bookById: [Int: Book] = [:]
    private let coreTranslations: Set<String>

    init(db: Database, packs: PackStore? = nil) {
        self.db = db
        self.packs = packs
        self.coreTranslations = Set(
            db.rows("SELECT DISTINCT translation FROM verses").compactMap { $0["translation"] as? String }
        )
        loadMetadata()
    }

    /// The database that holds a translation's verses: its pack when installed, else the core.
    private func store(for translation: String) -> Database {
        packs?.database(for: translation) ?? db
    }

    func isInstalled(_ code: String) -> Bool {
        if packs?.isInstalled(code) == true { return true }
        return coreTranslations.contains(code)
    }

    /// True for a bundled-style translation whose pack is not installed.
    func needsPack(_ code: String) -> Bool {
        guard let t = translation(code) else { return false }
        return !isInstalled(code)
    }

    /// Re-scan the packs directory after an import or removal.
    func reloadPacks() {
        packs?.reload()
        indexLock.lock()
        indexedTranslations.removeAll()
        indexLock.unlock()
        plainLock.lock()
        plainCorpora.removeAll()
        plainLock.unlock()
    }

    private func loadMetadata() {
        translations = db.rows("SELECT * FROM translations WHERE source!='api' ORDER BY sort").compactMap { r in
            guard let code = r["code"] as? String else { return nil }
            return Translation(
                code: code,
                name: r["name"] as? String ?? code,
                short: r["short"] as? String ?? code,
                language: r["language"] as? String ?? "",
                langCode: r["lang_code"] as? String ?? "en",
                year: r["year"] as? String ?? "",
                license: r["license"] as? String ?? "",
                attribution: r["attribution"] as? String ?? "",
                hasStrongs: (r["has_strongs"] as? Int ?? 0) == 1,
                hasRed: (r["has_red"] as? Int ?? 0) == 1,
                hasInterlinear: (r["has_interlinear"] as? Int ?? 0) == 1,
                sort: r["sort"] as? Int ?? 0,
                direction: r["direction"] as? String ?? "ltr"
            )
        }
        books = db.rows("SELECT * FROM books ORDER BY sort").compactMap { r in
            guard let id = r["id"] as? Int else { return nil }
            return Book(
                id: id,
                name: r["name"] as? String ?? "",
                short: r["short"] as? String ?? "",
                osis: r["osis"] as? String ?? "",
                testament: r["testament"] as? String ?? "OT",
                genre: r["genre"] as? String ?? "",
                chapters: r["chapters"] as? Int ?? 0,
                sort: r["sort"] as? Int ?? id,
                aliases: DemoBooks.book(id)?.aliases ?? []
            )
        }
        bookById = Dictionary(uniqueKeysWithValues: books.map { ($0.id, $0) })
    }

    func translation(_ code: String) -> Translation? {
        translations.first { $0.code == code }
    }

    func book(_ id: Int) -> Book? { bookById[id] }

    func book(named name: String) -> Book? {
        books.first { $0.name.lowercased() == name.lowercased() || $0.osis.lowercased() == name.lowercased() }
    }

    // MARK: - Reading

    func chapter(translation: String, book: Int, chapter: Int) -> ChapterData? {
        let rows = store(for: translation).rows(
            "SELECT verse, text, tokens, has_red FROM verses WHERE translation=? AND book=? AND chapter=? ORDER BY verse",
            [translation, book, chapter]
        )
        guard !rows.isEmpty else { return nil }
        let verses: [Verse] = rows.compactMap { r in
            guard let v = r["verse"] as? Int else { return nil }
            var tokens: [Token]? = nil
            if let raw = r["tokens"] as? String, let data = raw.data(using: .utf8) {
                tokens = try? JSONDecoder().decode([Token].self, from: data)
            }
            return Verse(
                number: v,
                text: r["text"] as? String ?? "",
                tokens: tokens,
                hasRed: (r["has_red"] as? Int ?? 0) == 1
            )
        }
        return ChapterData(translation: translation, book: book, chapter: chapter, verses: verses)
    }

    func verse(translation: String, book: Int, chapter: Int, verse: Int) -> Verse? {
        let rows = store(for: translation).rows(
            "SELECT verse, text, tokens, has_red FROM verses WHERE translation=? AND book=? AND chapter=? AND verse=?",
            [translation, book, chapter, verse]
        )
        guard let r = rows.first else { return nil }
        var tokens: [Token]? = nil
        if let raw = r["tokens"] as? String, let data = raw.data(using: .utf8) {
            tokens = try? JSONDecoder().decode([Token].self, from: data)
        }
        return Verse(
            number: r["verse"] as? Int ?? verse,
            text: r["text"] as? String ?? "",
            tokens: tokens,
            hasRed: (r["has_red"] as? Int ?? 0) == 1
        )
    }

    func chapterCount(translation: String, book: Int) -> Int {
        store(for: translation).scalarInt(
            "SELECT COUNT(*) FROM verses WHERE translation=? AND book=?",
            [translation, book]
        )
    }

    func displayVerseText(translation: String, book: Int, chapter: Int, verse: Int) -> String? {
        guard let v = self.verse(translation: translation, book: book, chapter: chapter, verse: verse) else { return nil }
        if let tokens = v.tokens {
            let body = tokens.filter { $0.h != 1 }.map { $0.t }.joined()
            let t = body.replacingOccurrences(of: #"\s+"#, with: " ", options: .regularExpression)
                .trimmingCharacters(in: .whitespacesAndNewlines)
            if !t.isEmpty { return t }
        }
        return v.text
    }

    func verseText(translation: String, book: Int, chapter: Int, verse: Int) -> String? {
        store(for: translation).scalarString(
            "SELECT text FROM verses WHERE translation=? AND book=? AND chapter=? AND verse=?",
            [translation, book, chapter, verse]
        )
    }

    /// True when the translation has this verse.
    func hasVerse(translation: String, book: Int, chapter: Int, verse: Int) -> Bool {
        !store(for: translation).rows(
            "SELECT 1 FROM verses WHERE translation=? AND book=? AND chapter=? AND verse=? LIMIT 1",
            [translation, book, chapter, verse]
        ).isEmpty
    }

    // MARK: - Strong's

    private func strongsFromRow(_ r: [String: Any]) -> StrongsEntry {
        StrongsEntry(
            id: r["id"] as? String ?? "",
            lang: r["lang"] as? String ?? "",
            lemma: r["lemma"] as? String ?? "",
            translit: r["translit"] as? String ?? "",
            pronounce: r["pronounce"] as? String ?? "",
            derivation: r["derivation"] as? String ?? "",
            definition: r["definition"] as? String ?? "",
            kjvUsage: r["kjv_usage"] as? String ?? "",
            gloss: r["gloss"] as? String ?? "",
            morph: r["morph"] as? String ?? "",
            parent: r["parent"] as? String ?? "",
            source: r["source"] as? String ?? "",
            extended: r["extended"] as? String ?? ""
        )
    }

    func strongs(id raw: String) -> StrongsEntry? {
        var id = raw.uppercased().trimmingCharacters(in: .whitespaces)
        if let m = id.range(of: #"[HG]0+\d+[A-Z]?"#, options: .regularExpression) {
            let s = String(id[m])
            let prefix = s.prefix(1)
            let digits = s.dropFirst().prefix { $0.isNumber }
            let suffix = s.dropFirst().drop { $0.isNumber }
            id = "\(prefix)\(Int(digits) ?? 0)\(suffix)"
        }
        if let r = db.rows("SELECT * FROM strongs WHERE id=?", [id]).first {
            return strongsFromRow(r)
        }
        let base = id.replacingOccurrences(of: #"[A-Z]$"#, with: "", options: .regularExpression)
        if let r = db.rows("SELECT * FROM strongs WHERE id=?", [base]).first {
            return strongsFromRow(r)
        }
        if let r = db.rows("SELECT * FROM strongs WHERE id LIKE ? ESCAPE '\\' ORDER BY LENGTH(id) LIMIT 1", ["\(Self.escapeLike(base))%"]).first {
            return strongsFromRow(r)
        }
        return nil
    }

    func strongsFamily(id raw: String) -> [StrongsEntry] {
        let base = raw.uppercased().replacingOccurrences(of: #"(?<=[HG]\d{1,5})[A-Z]$"#, with: "", options: .regularExpression)
        let rows = db.rows("SELECT * FROM strongs WHERE id=? OR parent=? ORDER BY id", [base, base])
        return rows.map(strongsFromRow)
    }

    func searchStrongs(_ query: String, limit: Int = 60) -> [StrongsEntry] {
        let terms = StrongsSearch.terms(for: query)
        guard !terms.isEmpty else { return [] }
        let columns = ["id", "lemma", "translit", "gloss", "kjv_usage", "definition"]
        var predicates: [String] = []
        var args: [Any?] = []
        for term in terms {
            for column in columns {
                predicates.append("\(column) LIKE ? ESCAPE '\\'")
                args.append("%\(Self.escapeLike(term))%")
            }
        }
        args.append(600)
        let whereClause = predicates.joined(separator: " OR ")
        let rows = db.rows("SELECT * FROM strongs WHERE \(whereClause) LIMIT ?", args)
        return StrongsSearch.ranked(rows.map(strongsFromRow), query: query, limit: limit)
    }

    /// Like `searchStrongs`, but a database failure is returned instead of looking like "no match".
    func searchStrongsReportingErrors(_ query: String, limit: Int = 60) -> (entries: [StrongsEntry], error: String?) {
        db.clearError()
        let entries = searchStrongs(query, limit: limit)
        return (entries, entries.isEmpty ? db.lastError : nil)
    }

    func occurrences(strongs: String, limit: Int = 500) -> [Occurrence] {
        let rows = db.rows(
            "SELECT strongs,book,chapter,verse,form,morph FROM occurrences WHERE strongs=? ORDER BY book,chapter,verse LIMIT ?",
            [strongs, limit]
        )
        return rows.map {
            Occurrence(
                strongs: $0["strongs"] as? String ?? strongs,
                book: $0["book"] as? Int ?? 0,
                chapter: $0["chapter"] as? Int ?? 0,
                verse: $0["verse"] as? Int ?? 0,
                form: $0["form"] as? String ?? "",
                morph: $0["morph"] as? String ?? ""
            )
        }
    }

    /// The root entry and the words built from it.
    func wordFamily(of entry: StrongsEntry) -> (parent: StrongsEntry?, children: [StrongsEntry]) {
        let parent = entry.parent.isEmpty ? nil : strongs(id: entry.parent)
        let children = db.rows("SELECT * FROM strongs WHERE parent=? ORDER BY id LIMIT 24", [entry.id])
            .map(strongsFromRow)
        return (parent, children)
    }

    /// Greek occurrences matching a morphology code pattern, e.g. V-AAI%.
    func morphologicalOccurrences(pattern: String, book: Int?, limit: Int = 200) -> [Occurrence] {
        let rows: [[String: Any]]
        if let book {
            rows = db.rows("""
                SELECT strongs,book,chapter,verse,form,morph FROM occurrences
                WHERE morph LIKE ? AND book=? ORDER BY book,chapter,verse LIMIT ?
                """, [pattern, book, limit * 3])
        } else {
            rows = db.rows("""
                SELECT strongs,book,chapter,verse,form,morph FROM occurrences
                WHERE morph LIKE ? ORDER BY book,chapter,verse LIMIT ?
                """, [pattern, limit * 3])
        }
        var seen = Set<String>()
        var out: [Occurrence] = []
        for row in rows {
            let occurrence = Occurrence(
                strongs: row["strongs"] as? String ?? "",
                book: row["book"] as? Int ?? 0,
                chapter: row["chapter"] as? Int ?? 0,
                verse: row["verse"] as? Int ?? 0,
                form: row["form"] as? String ?? "",
                morph: row["morph"] as? String ?? ""
            )
            let key = "\(occurrence.book)-\(occurrence.chapter)-\(occurrence.verse)-\(occurrence.morph)"
            if seen.insert(key).inserted {
                out.append(occurrence)
                if out.count >= limit { break }
            }
        }
        return out
    }

    /// English glosses for every word of a chapter, grouped by verse.
    func chapterGlosses(book: Int, chapter: Int) -> [Int: [String]] {
        let rows = db.rows("""
            SELECT verse, gloss FROM interlinear
            WHERE book=? AND chapter=? ORDER BY verse, seq
            """, [book, chapter])
        var out: [Int: [String]] = [:]
        for row in rows {
            guard let gloss = row["gloss"] as? String, !gloss.isEmpty else { continue }
            let verse = row["verse"] as? Int ?? 0
            out[verse, default: []].append(gloss)
        }
        return out
    }

    func occurrenceCount(strongs: String) -> Int {
        db.scalarInt("SELECT COUNT(*) FROM occurrences WHERE strongs=?", [strongs])
    }

    func morphExpansion(_ code: String) -> String? {
        guard !code.isEmpty else { return nil }
        if let s = db.scalarString("SELECT expansion FROM morph WHERE codes=?", [code]) { return s }
        let stripped = code.replacingOccurrences(of: "TH", with: "H")
        if let s = db.scalarString("SELECT expansion FROM morph WHERE codes=?", [stripped]) { return s }
        return nil
    }

    // MARK: - Interlinear

    func interlinear(book: Int, chapter: Int, verse: Int) -> [InterlinearWord] {
        let rows = db.rows(
            "SELECT book,chapter,verse,seq,lang,text,translit,gloss,strongs,morph FROM interlinear WHERE book=? AND chapter=? AND verse=? ORDER BY seq",
            [book, chapter, verse]
        )
        return rows.map {
            InterlinearWord(
                book: $0["book"] as? Int ?? book,
                chapter: $0["chapter"] as? Int ?? chapter,
                verse: $0["verse"] as? Int ?? verse,
                seq: $0["seq"] as? Int ?? 0,
                lang: $0["lang"] as? String ?? "",
                text: $0["text"] as? String ?? "",
                translit: $0["translit"] as? String ?? "",
                gloss: $0["gloss"] as? String ?? "",
                strongs: $0["strongs"] as? String ?? "",
                morph: $0["morph"] as? String ?? ""
            )
        }
    }

    func hasInterlinear(book: Int, chapter: Int, verse: Int) -> Bool {
        db.scalarInt("SELECT COUNT(*) FROM interlinear WHERE book=? AND chapter=? AND verse=?", [book, chapter, verse]) > 0
    }

    // MARK: - Cross references

    func crossReferences(book: Int, chapter: Int, verse: Int, limit: Int = 40) -> [CrossRef] {
        let rows = db.rows(
            """
            SELECT cr.*, COALESCE(v.text, '') AS preview
            FROM cross_refs cr
            LEFT JOIN verses v ON v.translation='KJV' AND v.book=cr.to_book
                 AND v.chapter=cr.to_chapter AND v.verse=cr.to_verse_start
            WHERE cr.from_book=? AND cr.from_chapter=? AND cr.from_verse=?
            ORDER BY cr.votes DESC LIMIT ?
            """,
            [book, chapter, verse, limit]
        )
        return rows.map {
            CrossRef(
                fromBook: $0["from_book"] as? Int ?? book,
                fromChapter: $0["from_chapter"] as? Int ?? chapter,
                fromVerse: $0["from_verse"] as? Int ?? verse,
                toBook: $0["to_book"] as? Int ?? 0,
                toChapter: $0["to_chapter"] as? Int ?? 0,
                toVerseStart: $0["to_verse_start"] as? Int ?? 0,
                toVerseEnd: $0["to_verse_end"] as? Int ?? 0,
                votes: $0["votes"] as? Int ?? 0,
                preview: $0["preview"] as? String ?? ""
            )
        }
    }

    // MARK: - Commentary

    static let commentaryNames: [String: String] = [
        "matthew-henry": "Matthew Henry",
        "jamieson-fausset-brown": "Jamieson–Fausset–Brown",
        "tyndale": "Tyndale Open Study Notes",
        "geneva": "Geneva Bible Notes",
        "scofield": "Scofield Reference Notes",
        "john-gill": "John Gill",
        "adam-clarke": "Adam Clarke",
        "keil-delitzsch": "Keil & Delitzsch",
        "barnes": "Barnes' Notes",
        "lightfoot": "John Lightfoot",
    ]

    func commentary(book: Int, chapter: Int, verse: Int) -> [CommentaryEntry] {
        let rows = db.rows(
            """
            SELECT work,book,chapter,verse_start,verse_end,body FROM commentaries
            WHERE book=? AND chapter=? AND verse_start<=? AND verse_end>=?
            ORDER BY work, verse_start
            """,
            [book, chapter, verse, verse]
        )
        return rows.map {
            let work = $0["work"] as? String ?? ""
            return CommentaryEntry(
                id: "\(work)-\(book)-\(chapter)-\($0["verse_start"] as? Int ?? 0)-\($0["verse_end"] as? Int ?? 0)",
                work: work,
                book: book,
                chapter: chapter,
                verseStart: $0["verse_start"] as? Int ?? 0,
                verseEnd: $0["verse_end"] as? Int ?? 0,
                body: $0["body"] as? String ?? ""
            )
        }
    }

    /// Commentary entries whose body mentions every term in `query`, for the
    /// single search box and the Study desk. Uses the same tokenizing AND
    /// semantics as the verse literal fallback, with LIKE wildcards escaped.
    /// Pass `work` to search inside one commentary work only.
    func searchCommentary(_ query: String, limit: Int = 12, work: String? = nil) -> [CommentaryEntry] {
        let terms = Array(SearchQuery.likeTerms(query).prefix(8))
        guard !terms.isEmpty, limit > 0 else { return [] }
        let predicates = terms.map { _ in "body LIKE ? ESCAPE '\\'" }.joined(separator: " AND ")
        var filters: [String] = []
        var params: [Any?] = []
        if let work, !work.isEmpty {
            filters.append("work = ?")
            params.append(work)
        }
        filters.append(predicates)
        for term in terms { params.append("%\(Self.escapeLike(term))%") }
        params.append(limit)
        return db.rows("""
            SELECT work,book,chapter,verse_start,verse_end,body FROM commentaries
            WHERE \(filters.joined(separator: " AND ")) ORDER BY book,chapter,verse_start LIMIT ?
            """, params).map { row in
            CommentaryEntry(
                id: "\(row["work"] as? String ?? "")-\(row["book"] as? Int ?? 0)-\(row["chapter"] as? Int ?? 0)-\(row["verse_start"] as? Int ?? 0)",
                work: row["work"] as? String ?? "",
                book: row["book"] as? Int ?? 0,
                chapter: row["chapter"] as? Int ?? 0,
                verseStart: row["verse_start"] as? Int ?? 0,
                verseEnd: row["verse_end"] as? Int ?? 0,
                body: row["body"] as? String ?? ""
            )
        }
    }

    func commentaryWorks() -> [String] {
        let rows = db.rows("SELECT DISTINCT work FROM commentaries ORDER BY work")
        return rows.compactMap { $0["work"] as? String }
    }

    /// Entry count per commentary work, for the Study desk library rows.
    func commentaryWorkCounts() -> [String: Int] {
        var out: [String: Int] = [:]
        for row in db.rows("SELECT work, COUNT(*) AS n FROM commentaries GROUP BY work") {
            guard let work = row["work"] as? String, !work.isEmpty else { continue }
            out[work] = row["n"] as? Int ?? 0
        }
        return out
    }

    /// One work's entries covering `verse`.
    func commentaryForWork(_ work: String, book: Int, chapter: Int, verse: Int) -> [CommentaryEntry] {
        let rows = db.rows("""
            SELECT work,verse_start,verse_end,body FROM commentaries
            WHERE work=? AND book=? AND chapter=? AND verse_start<=? AND verse_end>=?
            ORDER BY verse_start
            """, [work, book, chapter, verse, verse])
        return rows.map { row in
            CommentaryEntry(
                id: "\(work)-\(book)-\(chapter)-\(row["verse_start"] as? Int ?? 0)-\(row["verse_end"] as? Int ?? 0)",
                work: row["work"] as? String ?? work,
                book: book,
                chapter: chapter,
                verseStart: row["verse_start"] as? Int ?? 0,
                verseEnd: row["verse_end"] as? Int ?? 0,
                body: row["body"] as? String ?? ""
            )
        }
    }

    /// All entries of one work in a chapter, for the chapter overview.
    func commentaryChapterForWork(_ work: String, book: Int, chapter: Int) -> [CommentaryEntry] {
        let rows = db.rows("""
            SELECT work,verse_start,verse_end,body FROM commentaries
            WHERE work=? AND book=? AND chapter=? ORDER BY verse_start
            """, [work, book, chapter])
        return rows.map { row in
            CommentaryEntry(
                id: "\(work)-\(book)-\(chapter)-\(row["verse_start"] as? Int ?? 0)-\(row["verse_end"] as? Int ?? 0)",
                work: row["work"] as? String ?? work,
                book: book,
                chapter: chapter,
                verseStart: row["verse_start"] as? Int ?? 0,
                verseEnd: row["verse_end"] as? Int ?? 0,
                body: row["body"] as? String ?? ""
            )
        }
    }

    /**
     Previous and next commentary entries of `work` around `verse`. When an
     entry's range covers `verse`, navigation moves to the entry before/after
     that one; otherwise to the nearest entry before/after the verse. This is
     the "previous/next verse with commentary" step across gaps, chapters and
     books.
     */
    func commentaryNeighbors(_ work: String, book: Int, chapter: Int, verse: Int) -> CommentaryNeighbors {
        let anchorRows = db.rows("""
            SELECT verse_start FROM commentaries
            WHERE work=? AND book=? AND chapter=? AND verse_start<=? AND verse_end>=?
            ORDER BY verse_start LIMIT 1
            """, [work, book, chapter, verse, verse])
        let anchor = anchorRows.first?["verse_start"] as? Int ?? verse

        func pick(descending: Bool) -> CommentaryRangeRef? {
            let comparator = descending ? "<" : ">"
            let order = descending ? "DESC" : "ASC"
            let sql = """
                SELECT book,chapter,verse_start,verse_end FROM commentaries
                WHERE work=? AND (book \(comparator) ? OR (book = ? AND (chapter \(comparator) ? OR (chapter = ? AND verse_start \(comparator) ?))))
                ORDER BY book \(order), chapter \(order), verse_start \(order) LIMIT 1
                """
            guard let row = db.rows(sql, [work, book, book, chapter, chapter, anchor]).first,
                  let b = row["book"] as? Int,
                  let c = row["chapter"] as? Int,
                  let start = row["verse_start"] as? Int,
                  let end = row["verse_end"] as? Int else { return nil }
            return CommentaryRangeRef(book: b, chapter: c, verseStart: start, verseEnd: end)
        }

        return CommentaryNeighbors(previous: pick(descending: true), next: pick(descending: false))
    }

    // MARK: - Chapter guides

    /// True when the library has a table; older libraries without the
    /// chapter-guide tables return empty results instead of an error.
    private func libraryTableExists(_ name: String) -> Bool {
        db.scalarInt("SELECT COUNT(*) FROM sqlite_master WHERE type='table' AND name=?", [name]) > 0
    }

    /**
     Chapter-level guide rows (What happens, Outline, Questions) for one
     chapter. Missing tables on an older library return an empty list so the
     screen can show its honest empty state.
     */
    func chapterGuides(book: Int, chapter: Int) -> [GuideRow] {
        guard libraryTableExists("chapter_guides") else { return [] }
        let rows = db.rows("""
            SELECT book,chapter,section,position,body,detail,source FROM chapter_guides
            WHERE book=? AND chapter=? ORDER BY section,position
            """, [book, chapter])
        return rows.map { row in
            GuideRow(
                book: row["book"] as? Int ?? book,
                chapter: row["chapter"] as? Int ?? chapter,
                section: row["section"] as? String ?? "",
                position: row["position"] as? Int ?? 0,
                body: row["body"] as? String ?? "",
                detail: row["detail"] as? String,
                source: row["source"] as? String ?? ""
            )
        }
    }

    /// Book-level guide rows (Christ in this book, Timeline).
    func bookGuides(book: Int) -> [BookGuideRow] {
        guard libraryTableExists("book_guides") else { return [] }
        let rows = db.rows("""
            SELECT book,section,position,body,detail,source FROM book_guides
            WHERE book=? ORDER BY section,position
            """, [book])
        return rows.map { row in
            BookGuideRow(
                book: row["book"] as? Int ?? book,
                section: row["section"] as? String ?? "",
                position: row["position"] as? Int ?? 0,
                body: row["body"] as? String ?? "",
                detail: row["detail"] as? String,
                source: row["source"] as? String ?? ""
            )
        }
    }

    /// Attribution rows for the chapter-guide sources.
    func guideSources() -> [String: GuideSource] {
        guard libraryTableExists("guide_sources") else { return [:] }
        var out: [String: GuideSource] = [:]
        let rows = db.rows("SELECT id,title,author,edition,licence,attribution,url FROM guide_sources ORDER BY id")
        for row in rows {
            guard let id = row["id"] as? String, !id.isEmpty else { continue }
            out[id] = GuideSource(
                id: id,
                title: row["title"] as? String ?? "",
                author: row["author"] as? String ?? "",
                edition: row["edition"] as? String ?? "",
                licence: row["licence"] as? String ?? "",
                attribution: row["attribution"] as? String ?? "",
                url: row["url"] as? String ?? ""
            )
        }
        return out
    }

    /**
     Top cross-reference targets for a chapter (Connections), excluding targets
     inside the chapter itself. Ordered by summed votes, then reference.
     */
    func chapterConnections(book: Int, chapter: Int, limit: Int = ChapterGuides.maxConnections) -> [GuideConnection] {
        guard libraryTableExists("cross_refs") else { return [] }
        let capped = min(max(limit, 1), 20)
        let rows = db.rows("""
            SELECT to_book,to_chapter,to_verse_start,to_verse_end,SUM(votes) AS score
            FROM cross_refs WHERE from_book=? AND from_chapter=?
            AND NOT (to_book=? AND to_chapter=?)
            GROUP BY to_book,to_chapter,to_verse_start,to_verse_end
            ORDER BY score DESC, to_book, to_chapter, to_verse_start LIMIT ?
            """, [book, chapter, book, chapter, capped])
        return rows.map { row in
            GuideConnection(
                book: row["to_book"] as? Int ?? 0,
                chapter: row["to_chapter"] as? Int ?? 0,
                verseStart: row["to_verse_start"] as? Int ?? 0,
                verseEnd: row["to_verse_end"] as? Int ?? 0,
                score: row["score"] as? Int ?? 0
            )
        }
    }

    // MARK: - Dictionary

    /// Dictionary entries matching every term in `query` (terms may match the
    /// headword or body), with LIKE wildcards escaped. A blank query still
    /// lists entries alphabetically for the Dictionary screen.
    func dictionarySearch(_ query: String, source: String? = nil, limit: Int = 80) -> [DictionaryEntry] {
        let terms: [String]
        if query.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            terms = [""]
        } else {
            let parsed = SearchQuery.likeTerms(query)
            guard !parsed.isEmpty else { return [] }
            terms = parsed
        }
        guard limit > 0 else { return [] }
        let used = Array(terms.prefix(8))
        let predicates = used.map { _ in
            "(headword LIKE ? ESCAPE '\\' OR body LIKE ? ESCAPE '\\')"
        }.joined(separator: " AND ")
        var sql = "SELECT * FROM dictionary WHERE \(predicates)"
        var params: [Any?] = []
        for term in used {
            let pattern = "%\(Self.escapeLike(term))%"
            params.append(pattern)
            params.append(pattern)
        }
        if let source, !source.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            sql += " AND source=?"
            params.append(source)
        }
        sql += " ORDER BY CASE WHEN headword LIKE ? ESCAPE '\\' THEN 0 ELSE 1 END, LENGTH(headword), headword LIMIT ?"
        params.append("\(Self.escapeLike(used[0]))%")
        params.append(limit)
        return db.rows(sql, params).map {
            DictionaryEntry(
                id: $0["id"] as? Int ?? 0,
                source: $0["source"] as? String ?? "",
                headword: $0["headword"] as? String ?? "",
                body: $0["body"] as? String ?? ""
            )
        }
    }

    func dictionary(source: String? = nil, letter: String? = nil, limit: Int = 400) -> [DictionaryEntry] {
        var sql = "SELECT * FROM dictionary WHERE 1=1"
        var params: [Any?] = []
        if let source, !source.isEmpty { sql += " AND source=?"; params.append(source) }
        if let letter, !letter.isEmpty { sql += " AND headword LIKE ?"; params.append(letter + "%") }
        sql += " ORDER BY headword LIMIT ?"
        params.append(limit)
        return db.rows(sql, params).map {
            DictionaryEntry(
                id: $0["id"] as? Int ?? 0,
                source: $0["source"] as? String ?? "",
                headword: $0["headword"] as? String ?? "",
                body: $0["body"] as? String ?? ""
            )
        }
    }

    func dictionarySources() -> [String] {
        db.rows("SELECT DISTINCT source FROM dictionary ORDER BY source").compactMap { $0["source"] as? String }
    }

    // MARK: - Topics

    func topicSections() -> [String] {
        db.rows("SELECT DISTINCT section FROM topics ORDER BY section").compactMap { $0["section"] as? String }
    }

    func topics(section: String, limit: Int = 600) -> [Topic] {
        db.rows("SELECT * FROM topics WHERE section=? ORDER BY subject LIMIT ?", [section, limit]).map {
            Topic(
                id: $0["id"] as? Int ?? 0,
                section: $0["section"] as? String ?? "",
                subject: $0["subject"] as? String ?? "",
                entry: $0["entry"] as? String ?? ""
            )
        }
    }

    func topicSearch(_ query: String, limit: Int = 100) -> [Topic] {
        let q = "%\(query)%"
        return db.rows(
            "SELECT * FROM topics WHERE subject LIKE ? OR entry LIKE ? ORDER BY subject LIMIT ?",
            [q, q, limit]
        ).map {
            Topic(
                id: $0["id"] as? Int ?? 0,
                section: $0["section"] as? String ?? "",
                subject: $0["subject"] as? String ?? "",
                entry: $0["entry"] as? String ?? ""
            )
        }
    }

    // MARK: - Search

    /// Which translations live in the FTS index, discovered once each.
    private var indexedTranslations: [String: Bool] = [:]
    /// Guards `indexedTranslations`; searches can arrive from a background task.
    private let indexLock = NSLock()

    /// Folded word counts per translation, built once and reused for typo correction.
    private var vocabularies: [String: [String: Int]] = [:]
    private let vocabularyLock = NSLock()

    struct SearchOutcome {
        let hits: [SearchHit]
        let error: String?
        let correctedQuery: String?
    }

    /// Like `search`, but a database failure is returned instead of looking like "no results".
    /// A typo-corrected fallback also reports the query it actually searched.
    func searchReportingErrors(
        _ raw: String,
        translation: String,
        scope: SearchScope = .all,
        limit: Int = 200
    ) -> SearchOutcome {
        let store = store(for: translation)
        store.clearError()
        let outcome = performSearch(raw, translation: translation, scope: scope, limit: limit, store: store)
        let failure = outcome.hits.isEmpty ? store.lastError : nil
        return SearchOutcome(hits: outcome.hits, error: failure, correctedQuery: outcome.correctedQuery)
    }

    func search(_ raw: String, translation: String, scope: SearchScope = .all, limit: Int = 200) -> [SearchHit] {
        let store = store(for: translation)
        return performSearch(raw, translation: translation, scope: scope, limit: limit, store: store).hits
    }

    /// Exact/prefix search first; when it finds nothing, retries plain words
    /// with the closest vocabulary spelling and reports the corrected query.
    private func performSearch(
        _ raw: String,
        translation: String,
        scope: SearchScope,
        limit: Int,
        store: Database
    ) -> (hits: [SearchHit], correctedQuery: String?) {
        let query = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !query.isEmpty, limit > 0 else { return ([], nil) }
        let exact = searchExact(query, translation: translation, scope: scope, limit: limit, store: store)
        if !exact.isEmpty { return (exact, nil) }
        guard let corrected = correctedQuery(query, translation: translation, in: store) else {
            return ([], nil)
        }
        let hits = searchExact(corrected, translation: translation, scope: scope, limit: limit, store: store)
        return (hits, corrected)
    }

    private func correctedQuery(_ query: String, translation: String, in store: Database) -> String? {
        SearchCorrection.correctedQuery(query, vocabulary: vocabulary(translation, in: store))
    }

    private func vocabulary(_ code: String, in store: Database) -> [String: Int] {
        vocabularyLock.lock()
        if let cached = vocabularies[code] {
            vocabularyLock.unlock()
            return cached
        }
        vocabularyLock.unlock()
        let texts = store.rows("SELECT text FROM verses WHERE translation = ?", [code])
            .compactMap { $0["text"] as? String }
        let built = SearchCorrection.buildVocabulary(texts)
        vocabularyLock.lock()
        vocabularies[code] = built
        vocabularyLock.unlock()
        return built
    }

    private func searchExact(
        _ query: String,
        translation: String,
        scope: SearchScope,
        limit: Int,
        store: Database
    ) -> [SearchHit] {
        let indexed = isIndexed(translation, in: store)
        if usesDiacritics(translation) {
            // Accent-insensitive matching is a superset of a literal scan:
            // union FTS, literal and folded hits so an indexed diacritic
            // translation cannot hide a pointed target behind an FTS hit,
            // and an unaccented query still finds both pointed targets and
            // any literal substring matches.
            let fts = indexed
                ? fullTextSearch(query, translation: translation, scope: scope, limit: limit, in: store)
                : []
            let literal = literalSearch(query, translation: translation, scope: scope, limit: limit, in: store)
            let normalized = normalizedSearch(query, translation: translation, scope: scope, limit: limit, in: store)
            return Self.mergeSearchHits([fts, literal, normalized], limit: limit)
        }
        if indexed {
            let hits = fullTextSearch(query, translation: translation, scope: scope, limit: limit, in: store)
            if !hits.isEmpty { return hits }
        }

        // Translations imported from eBible.org are not tokenised into the FTS
        // index. Scan their verses directly instead of returning nothing.
        return literalSearch(query, translation: translation, scope: scope, limit: limit, in: store)
    }

    private func isIndexed(_ translation: String, in store: Database) -> Bool {
        indexLock.lock()
        if let cached = indexedTranslations[translation] {
            indexLock.unlock()
            return cached
        }
        indexLock.unlock()

        let found = !store.rows("SELECT 1 FROM search WHERE translation = ? LIMIT 1", [translation]).isEmpty

        indexLock.lock()
        indexedTranslations[translation] = found
        indexLock.unlock()
        return found
    }

    private func fullTextSearch(
        _ raw: String,
        translation: String,
        scope: SearchScope,
        limit: Int,
        in store: Database
    ) -> [SearchHit] {
        let expr = SearchQuery.ftsExpression(raw)
        guard !expr.isEmpty, limit > 0 else { return [] }
        var sql = """
            SELECT translation, book, chapter, verse, text,
                   snippet(search, '⟦', '⟧', '…', -1, 14) AS snip,
                   matchinfo(search, 'pcx') AS mi
            FROM search WHERE search MATCH ? AND translation=?
            """
        var params: [Any?] = [expr, translation]
        switch scope {
        case .all: break
        case .oldTestament: sql += " AND book<=39"
        case .newTestament: sql += " AND book>=40"
        case .book(let b): sql += " AND book=?"; params.append(b)
        }
        sql += " LIMIT 400"
        let rows = store.rows(sql, params)
        var hits: [SearchHit] = []
        hits.reserveCapacity(rows.count)
        for r in rows {
            let text = r["text"] as? String ?? ""
            let score = Self.score(matchInfo: r["mi"] as? Data, textLength: text.count)
            hits.append(SearchHit(
                translation: r["translation"] as? String ?? translation,
                book: r["book"] as? Int ?? 1,
                chapter: r["chapter"] as? Int ?? 1,
                verse: r["verse"] as? Int ?? 1,
                text: text,
                snippet: r["snip"] as? String ?? text,
                score: score
            ))
        }
        let sorted = hits.sorted {
            if abs($0.score - $1.score) > 0.0001 { return $0.score > $1.score }
            if $0.book != $1.book { return $0.book < $1.book }
            if $0.chapter != $1.chapter { return $0.chapter < $1.chapter }
            return $0.verse < $1.verse
        }
        return Array(sorted.prefix(limit))
    }

    /// Plain substring search for translations the FTS index does not cover.
    /// The verses table is keyed by translation, so this stays a narrow scan.
    private func literalSearch(
        _ raw: String,
        translation: String,
        scope: SearchScope,
        limit: Int,
        in store: Database
    ) -> [SearchHit] {
        let terms = SearchQuery.likeTerms(raw)
        guard !terms.isEmpty, limit > 0 else { return [] }

        var sql = "SELECT translation, book, chapter, verse, text FROM verses WHERE translation = ?"
        var params: [Any?] = [translation]
        for term in terms.prefix(8) {
            sql += " AND text LIKE ? ESCAPE '\\'"
            params.append("%\(Self.escapeLike(term))%")
        }
        switch scope {
        case .all: break
        case .oldTestament: sql += " AND book <= 39"
        case .newTestament: sql += " AND book >= 40"
        case .book(let b): sql += " AND book = ?"; params.append(b)
        }
        sql += " ORDER BY book, chapter, verse LIMIT ?"
        params.append(limit)

        let rows = store.rows(sql, params)
        return rows.map { r in
            let text = r["text"] as? String ?? ""
            return SearchHit(
                translation: r["translation"] as? String ?? translation,
                book: r["book"] as? Int ?? 1,
                chapter: r["chapter"] as? Int ?? 1,
                verse: r["verse"] as? Int ?? 1,
                text: text,
                snippet: Self.highlight(text, terms: terms),
                score: 1
            )
        }
    }

    /// Languages whose bundled text is written with points or accents.
    private static let diacriticLanguages: Set<String> = ["he", "grc", "el", "ar"]

    private func usesDiacritics(_ code: String) -> Bool {
        guard let lang = translation(code)?.langCode else { return false }
        return Self.diacriticLanguages.contains(lang)
    }

    private struct PlainVerse {
        var book: Int
        var chapter: Int
        var verse: Int
        var text: String
        var plain: String
    }

    private var plainCorpora: [String: [PlainVerse]] = [:]
    private let plainLock = NSLock()

    /// Folded verses for one translation, built once. A few megabytes at most,
    /// and only for the languages that need it.
    private func plainCorpus(_ code: String, in store: Database) -> [PlainVerse] {
        plainLock.lock()
        defer { plainLock.unlock() }
        if let cached = plainCorpora[code] { return cached }
        let corpus = store.rows(
            "SELECT book, chapter, verse, text FROM verses WHERE translation = ? ORDER BY book, chapter, verse",
            [code]
        ).compactMap { r -> PlainVerse? in
            guard let text = r["text"] as? String else { return nil }
            return PlainVerse(
                book: r["book"] as? Int ?? 0,
                chapter: r["chapter"] as? Int ?? 0,
                verse: r["verse"] as? Int ?? 0,
                text: text,
                plain: SearchQuery.plain(text)
            )
        }
        plainCorpora[code] = corpus
        return corpus
    }

    /// Matches an unpointed query against pointed text, for Hebrew, Greek and Arabic.
    private func normalizedSearch(
        _ raw: String,
        translation: String,
        scope: SearchScope,
        limit: Int,
        in store: Database
    ) -> [SearchHit] {
        guard limit > 0 else { return [] }
        var needles = SearchQuery.likeTerms(raw).map(SearchQuery.plain).filter { !$0.isEmpty }
        if needles.isEmpty {
            let phrase = SearchQuery.plain(raw)
            if !phrase.isEmpty { needles = [phrase] }
        }
        guard !needles.isEmpty else { return [] }

        var hits: [SearchHit] = []
        for verse in plainCorpus(translation, in: store) {
            switch scope {
            case .all: break
            case .oldTestament: if verse.book > 39 { continue }
            case .newTestament: if verse.book < 40 { continue }
            case .book(let b): if verse.book != b { continue }
            }
            guard needles.allSatisfy({ verse.plain.contains($0) }) else { continue }
            hits.append(SearchHit(
                translation: translation,
                book: verse.book,
                chapter: verse.chapter,
                verse: verse.verse,
                text: verse.text,
                snippet: verse.text,
                score: 1
            ))
            if hits.count >= limit { break }
        }
        return hits
    }

    /// Unions hit lists in priority order (FTS relevance hits first, then
    /// literal, then folded matches), deduplicating by verse. The first hit for
    /// a verse keeps its score and position, but a snippet with ⟦ ⟧ markers is
    /// preferred when another list has one. The union is re-sorted by score and
    /// then canonically so merging never disturbs FTS ranking.
    private static func mergeSearchHits(_ groups: [[SearchHit]], limit: Int) -> [SearchHit] {
        guard limit > 0 else { return [] }
        var merged: [String: SearchHit] = [:]
        var order: [String] = []
        for hits in groups {
            for hit in hits {
                let key = "\(hit.book)-\(hit.chapter)-\(hit.verse)"
                if var existing = merged[key] {
                    if !existing.snippet.contains("⟦") && hit.snippet.contains("⟦") {
                        existing.snippet = hit.snippet
                        merged[key] = existing
                    }
                } else {
                    merged[key] = hit
                    order.append(key)
                }
            }
        }
        let values = order.compactMap { merged[$0] }
        let sorted = values.sorted {
            if abs($0.score - $1.score) > 0.0001 { return $0.score > $1.score }
            if $0.book != $1.book { return $0.book < $1.book }
            if $0.chapter != $1.chapter { return $0.chapter < $1.chapter }
            return $0.verse < $1.verse
        }
        return Array(sorted.prefix(limit))
    }

    private static func escapeLike(_ term: String) -> String {
        term.replacingOccurrences(of: "\\", with: "\\\\")
            .replacingOccurrences(of: "%", with: "\\%")
            .replacingOccurrences(of: "_", with: "\\_")
    }

    private static func highlight(_ text: String, terms: [String]) -> String {
        var marked = text
        for term in terms where !term.isEmpty {
            marked = markOccurrences(of: term, in: marked)
        }
        return marked
    }

    private static func markOccurrences(of term: String, in text: String) -> String {
        guard let regex = try? NSRegularExpression(
            pattern: NSRegularExpression.escapedPattern(for: term),
            options: [.caseInsensitive]
        ) else { return text }
        let ns = text as NSString
        let matches = regex.matches(in: text, range: NSRange(location: 0, length: ns.length))
        guard !matches.isEmpty else { return text }
        var out = ""
        var cursor = 0
        for match in matches where match.range.location >= cursor {
            out += ns.substring(with: NSRange(location: cursor, length: match.range.location - cursor))
            out += "⟦" + ns.substring(with: match.range) + "⟧"
            cursor = match.range.location + match.range.length
        }
        out += ns.substring(from: cursor)
        return out
    }

    private static func score(matchInfo: Data?, textLength: Int) -> Double {
        guard let data = matchInfo, data.count >= 8 else { return 0 }
        let ints: [UInt32] = data.withUnsafeBytes { raw in
            let buf = raw.bindMemory(to: UInt32.self)
            return Array(buf)
        }
        guard ints.count >= 2 else { return 0 }
        let phrases = Int(ints[0])
        let cols = Int(ints[1])
        var idx = 2
        var score = 0.0
        for _ in 0..<phrases {
            for _ in 0..<cols {
                guard idx + 2 < ints.count else { return score }
                let hits = Double(ints[idx])
                if hits > 0 {
                    score += hits * 8.0 + hits / Double(max(textLength, 1)) * 100.0
                }
                idx += 3
            }
        }
        return score
    }
}

enum SearchScope: Hashable {
    case all
    case oldTestament
    case newTestament
    case book(Int)

    var label: String {
        switch self {
        case .all: return "All"
        case .oldTestament: return "Old Testament"
        case .newTestament: return "New Testament"
        case .book(let b): return DemoBooks.book(b)?.name ?? "Book"
        }
    }
}

// The store is read-only after init apart from pack reloads, and those paths are
// locked (indexLock, plainLock, PackStore dictionary). Searches run off-main.
extension BibleStore: @unchecked Sendable {}
