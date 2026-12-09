import Foundation

enum AppPaths {
    static var supportDirectory: URL {
        let base = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask).first!
        return base.appendingPathComponent("Emmaus", isDirectory: true)
    }

    static var userDatabase: URL {
        supportDirectory.appendingPathComponent("user.db")
    }

    static var config: URL {
        supportDirectory.appendingPathComponent("config.json")
    }

    static var packsDirectory: URL {
        supportDirectory.appendingPathComponent("packs", isDirectory: true)
    }

    static func migrateIfNeeded() {
        let fm = FileManager.default
        let base = fm.urls(for: .applicationSupportDirectory, in: .userDomainMask).first!
        let new = supportDirectory
        let old = base.appendingPathComponent("Selah", isDirectory: true)
        guard fm.fileExists(atPath: old.path) else { return }
        try? fm.createDirectory(at: new, withIntermediateDirectories: true)
        for name in ["user.db", "user.db-wal", "user.db-shm", "config.json"] {
            let src = old.appendingPathComponent(name)
            let dst = new.appendingPathComponent(name)
            if fm.fileExists(atPath: src.path), !fm.fileExists(atPath: dst.path) {
                try? fm.copyItem(at: src, to: dst)
            }
        }
    }

    static func ensureSupportDirectory() {
        migrateIfNeeded()
        try? FileManager.default.createDirectory(at: supportDirectory, withIntermediateDirectories: true)
    }
}

/// One day in the reading-activity strip: whether a chapter was opened.
struct ActivityDay: Identifiable {
    let date: Date
    let read: Bool
    var id: Date { date }
}

final class UserStore: ObservableObject {
    let db: Database

    @Published private(set) var notes: [VerseKey: Note] = [:]
    @Published private(set) var highlights: [VerseKey: Int] = [:]
    @Published private(set) var bookmarks: Set<VerseKey> = []
    @Published private(set) var settings: [String: String] = [:]
    /// Set when a write fails, so the UI can say so instead of pretending it saved.
    @Published private(set) var lastError: String?
    @Published private(set) var completedDays: Set<String> = []
    @Published private(set) var activityDays: Set<String> = []
    @Published private(set) var recentReadings: [Location] = []
    @Published private(set) var sermons: [Sermon] = []
    @Published private(set) var noteTags: [VerseKey: [String]] = [:]

    init(path: URL? = nil) {
        if let path {
            try? FileManager.default.createDirectory(
                at: path.deletingLastPathComponent(),
                withIntermediateDirectories: true
            )
        } else {
            AppPaths.ensureSupportDirectory()
        }
        let (opened, problem) = Self.openRecoverably(at: path ?? AppPaths.userDatabase)
        db = opened
        lastError = problem
        createSchema()
        loadAll()
        reloadSermons()
    }

    /// Opens the personal database. A file that fails `quick_check` (or cannot be
    /// opened) is moved aside with its WAL and SHM files, and a fresh one is created,
    /// so the app still starts. If even that fails, notes live in memory for this
    /// session and the user is told.
    private static func openRecoverably(at url: URL) -> (Database, String?) {
        if let existing = try? Database(path: url.path, readonly: false),
           existing.scalarString("PRAGMA quick_check") == "ok" {
            return (existing, nil)
        }
        let stamp = Int(Date().timeIntervalSince1970)
        var kept = "a backup"
        for suffix in ["", "-wal", "-shm"] {
            let source = URL(fileURLWithPath: url.path + suffix)
            guard FileManager.default.fileExists(atPath: source.path) else { continue }
            let target = URL(fileURLWithPath: url.path + ".unreadable-\(stamp)" + suffix)
            do {
                try FileManager.default.moveItem(at: source, to: target)
                if suffix.isEmpty { kept = target.lastPathComponent }
            } catch {
                kept = "a file that could not be moved"
            }
        }
        if let fresh = try? Database(path: url.path, readonly: false) {
            return (fresh, "Your personal data could not be read. It was kept as \(kept), and a new notebook was started.")
        }
        guard let memory = try? Database(path: ":memory:", readonly: false) else {
            fatalError("SQLite could not open an in-memory database.")
        }
        return (memory, "Your notes and settings cannot be saved right now. Changes last until you quit Emmaus.")
    }

    private func createSchema() {
        db.exec("""
        CREATE TABLE IF NOT EXISTS notes(
            id INTEGER PRIMARY KEY AUTOINCREMENT, book INT, chapter INT, verse INT,
            body TEXT, created REAL, updated REAL, UNIQUE(book, chapter, verse));
        CREATE TABLE IF NOT EXISTS highlights(
            book INT, chapter INT, verse INT, color INT, created REAL,
            PRIMARY KEY(book, chapter, verse));
        CREATE TABLE IF NOT EXISTS bookmarks(
            book INT, chapter INT, verse INT, created REAL,
            PRIMARY KEY(book, chapter, verse));
        CREATE TABLE IF NOT EXISTS history(
            book INT, chapter INT, last_read REAL, reads INT,
            PRIMARY KEY(book, chapter));
        CREATE TABLE IF NOT EXISTS settings(key TEXT PRIMARY KEY, value TEXT);
        CREATE TABLE IF NOT EXISTS plan_progress(plan TEXT, day INT, completed REAL, PRIMARY KEY(plan, day));
        CREATE TABLE IF NOT EXISTS activity_days(day TEXT PRIMARY KEY, last REAL);
        CREATE TABLE IF NOT EXISTS search_history(query TEXT PRIMARY KEY, last_used REAL);
        CREATE TABLE IF NOT EXISTS note_tags(
            book INT, chapter INT, verse INT, tag TEXT,
            PRIMARY KEY(book, chapter, verse, tag));
        CREATE TABLE IF NOT EXISTS sermons(
            id TEXT PRIMARY KEY, title TEXT, series TEXT, date_iso TEXT, template TEXT,
            reference TEXT, big_idea TEXT, introduction TEXT, points TEXT, illustration TEXT,
            application TEXT, conclusion TEXT, prayer TEXT, notes TEXT, status TEXT, updated REAL,
            context TEXT, observation TEXT, interpretation TEXT, fallen_condition TEXT,
            christ_connection TEXT, audience TEXT, response TEXT);
        """)
        ensureSermonColumns()
    }

    /// The sermons table predates the study fields, so add any missing columns.
    private func ensureSermonColumns() {
        let existing = Set(db.rows("PRAGMA table_info(sermons)").compactMap { $0["name"] as? String })
        guard !existing.isEmpty else { return }
        let additions: [(String, String)] = [
            ("context", "TEXT"), ("observation", "TEXT"), ("interpretation", "TEXT"),
            ("fallen_condition", "TEXT"), ("christ_connection", "TEXT"),
            ("audience", "TEXT"), ("response", "TEXT"),
        ]
        for (name, type) in additions where !existing.contains(name) {
            db.exec("ALTER TABLE sermons ADD COLUMN \(name) \(type) DEFAULT ''")
        }
    }

    private func loadAll() {
        notes = [:]
        for r in db.rows("SELECT * FROM notes") {
            let k = VerseKey(book: r["book"] as? Int ?? 0, chapter: r["chapter"] as? Int ?? 0, verse: r["verse"] as? Int ?? 0)
            notes[k] = Note(
                id: r["id"] as? Int ?? 0,
                book: k.book, chapter: k.chapter, verse: k.verse,
                body: r["body"] as? String ?? "",
                updated: Date(timeIntervalSince1970: r["updated"] as? Double ?? 0)
            )
        }
        highlights = [:]
        for r in db.rows("SELECT * FROM highlights") {
            let k = VerseKey(book: r["book"] as? Int ?? 0, chapter: r["chapter"] as? Int ?? 0, verse: r["verse"] as? Int ?? 0)
            highlights[k] = r["color"] as? Int ?? 0
        }
        noteTags = [:]
        for row in db.rows("SELECT * FROM note_tags ORDER BY tag") {
            let key = VerseKey(book: row["book"] as? Int ?? 0,
                               chapter: row["chapter"] as? Int ?? 0,
                               verse: row["verse"] as? Int ?? 0)
            noteTags[key, default: []].append(row["tag"] as? String ?? "")
        }
        bookmarks = Set(db.rows("SELECT * FROM bookmarks").map {
            VerseKey(book: $0["book"] as? Int ?? 0, chapter: $0["chapter"] as? Int ?? 0, verse: $0["verse"] as? Int ?? 0)
        })
        settings = [:]
        for r in db.rows("SELECT * FROM settings") {
            if let k = r["key"] as? String, let v = r["value"] as? String { settings[k] = v }
        }
        completedDays = Set(db.rows("SELECT plan, day FROM plan_progress").compactMap {
            guard let p = $0["plan"] as? String, let d = $0["day"] as? Int else { return nil }
            return "\(p)#\(d)"
        })
        activityDays = Set(db.rows("SELECT day FROM activity_days").compactMap { $0["day"] as? String })
        recentReadings = db.rows("SELECT book, chapter FROM history ORDER BY last_read DESC LIMIT 12").compactMap {
            guard let b = $0["book"] as? Int, let c = $0["chapter"] as? Int else { return nil }
            return Location(book: b, chapter: c, verse: nil)
        }
    }

    // MARK: - Settings

    func string(_ key: String, _ fallback: String = "") -> String { settings[key] ?? fallback }
    func int(_ key: String, _ fallback: Int = 0) -> Int { Int(settings[key] ?? "") ?? fallback }
    func double(_ key: String, _ fallback: Double = 0) -> Double { Double(settings[key] ?? "") ?? fallback }
    func bool(_ key: String, _ fallback: Bool = false) -> Bool { settings[key].map { $0 == "1" } ?? fallback }

    func clearError() { lastError = nil }

    @discardableResult
    private func persist(_ sql: String, _ params: [Any?] = []) -> Bool {
        do {
            try db.run(sql, params)
            return true
        } catch {
            lastError = "Could not save your data: \(error.localizedDescription)"
            return false
        }
    }

    func setSetting(_ key: String, _ value: String) {
        guard persist("INSERT OR REPLACE INTO settings(key,value) VALUES(?,?)", [key, value]) else { return }
        settings[key] = value
    }

    func setSetting(_ key: String, _ value: Int) { setSetting(key, String(value)) }
    func setSetting(_ key: String, _ value: Double) { setSetting(key, String(value)) }
    func setSetting(_ key: String, _ value: Bool) { setSetting(key, value ? "1" : "0") }

    // MARK: - History & activity

    // MARK: - Tags and links

    func tags(for key: VerseKey) -> [String] {
        noteTags[key] ?? []
    }

    var allTags: [String] {
        Set(noteTags.values.flatMap { $0 }).sorted()
    }

    func addTag(_ tag: String, book: Int, chapter: Int, verse: Int) {
        let cleaned = tag.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        guard !cleaned.isEmpty else { return }
        _ = persist("INSERT OR IGNORE INTO note_tags(book,chapter,verse,tag) VALUES(?,?,?,?)",
                    [book, chapter, verse, cleaned])
        let key = VerseKey(book: book, chapter: chapter, verse: verse)
        if !(noteTags[key] ?? []).contains(cleaned) { noteTags[key, default: []].append(cleaned) }
    }

    func removeTag(_ tag: String, book: Int, chapter: Int, verse: Int) {
        _ = persist("DELETE FROM note_tags WHERE book=? AND chapter=? AND verse=? AND tag=?",
                    [book, chapter, verse, tag])
        let key = VerseKey(book: book, chapter: chapter, verse: verse)
        noteTags[key]?.removeAll { $0 == tag }
        if noteTags[key]?.isEmpty == true { noteTags[key] = nil }
    }

    /// Notes elsewhere that mention this passage by reference, e.g. "John 3:16".
    func notesMentioning(_ label: String, excluding key: VerseKey, limit: Int = 5) -> [Note] {
        guard label.count > 3 else { return [] }
        return notes.values
            .filter { VerseKey(book: $0.book, chapter: $0.chapter, verse: $0.verse) != key }
            .filter { $0.body.localizedCaseInsensitiveContains(label) }
            .sorted { $0.updated > $1.updated }
            .prefix(limit)
            .map { $0 }
    }

    // MARK: - Sermons

    func reloadSermons() {
        sermons = db.rows("SELECT * FROM sermons ORDER BY updated DESC").compactMap { row in
            guard let id = row["id"] as? String else { return nil }
            let points: [SermonPoint]
            if let json = row["points"] as? String, let data = json.data(using: .utf8) {
                points = (try? JSONDecoder().decode([SermonPoint].self, from: data)) ?? []
            } else {
                points = []
            }
            var sermon = Sermon(id: id)
            sermon.title = row["title"] as? String ?? ""
            sermon.series = row["series"] as? String ?? ""
            sermon.dateISO = row["date_iso"] as? String ?? ""
            sermon.template = row["template"] as? String ?? SermonTemplate.expository.rawValue
            sermon.reference = row["reference"] as? String ?? ""
            sermon.bigIdea = row["big_idea"] as? String ?? ""
            sermon.introduction = row["introduction"] as? String ?? ""
            sermon.points = points
            sermon.illustration = row["illustration"] as? String ?? ""
            sermon.application = row["application"] as? String ?? ""
            sermon.conclusion = row["conclusion"] as? String ?? ""
            sermon.prayer = row["prayer"] as? String ?? ""
            sermon.notes = row["notes"] as? String ?? ""
            sermon.status = row["status"] as? String ?? "draft"
            sermon.context = row["context"] as? String ?? ""
            sermon.observation = row["observation"] as? String ?? ""
            sermon.interpretation = row["interpretation"] as? String ?? ""
            sermon.fallenCondition = row["fallen_condition"] as? String ?? ""
            sermon.christConnection = row["christ_connection"] as? String ?? ""
            sermon.audience = row["audience"] as? String ?? ""
            sermon.response = row["response"] as? String ?? ""
            return sermon
        }
    }

    @discardableResult
    func saveSermon(_ sermon: Sermon) -> Bool {
        let points = (try? JSONEncoder().encode(sermon.points)).flatMap { String(data: $0, encoding: .utf8) } ?? "[]"
        let sql = "INSERT OR REPLACE INTO sermons(id,title,series,date_iso,template,reference,big_idea,introduction,points,illustration,application,conclusion,prayer,notes,status,updated,context,observation,interpretation,fallen_condition,christ_connection,audience,response) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)"
        let ok = persist(sql, [sermon.id, sermon.title, sermon.series, sermon.dateISO, sermon.template,
                  sermon.reference, sermon.bigIdea, sermon.introduction, points, sermon.illustration,
                  sermon.application, sermon.conclusion, sermon.prayer, sermon.notes, sermon.status,
                  Date().timeIntervalSince1970, sermon.context, sermon.observation, sermon.interpretation,
                  sermon.fallenCondition, sermon.christConnection, sermon.audience, sermon.response])
        if ok { reloadSermons() }
        return ok
    }

    /// Clears a plan's progress when the reader changes its shape.
    func clearPlanProgress(_ plan: String) {
        _ = persist("DELETE FROM plan_progress WHERE plan=?", [plan])
        completedDays = completedDays.filter { !$0.hasPrefix("\(plan)#") }
    }

    func deleteSermon(_ id: String) {
        if persist("DELETE FROM sermons WHERE id=?", [id]) { reloadSermons() }
    }

    func recordHistory(book: Int, chapter: Int) {
        let now = Date().timeIntervalSince1970
        persist("""
            INSERT INTO history(book,chapter,last_read,reads) VALUES(?,?,?,1)
            ON CONFLICT(book,chapter) DO UPDATE SET last_read=excluded.last_read, reads=reads+1
            """, [book, chapter, now])
        let day = Self.dayKey(Date())
        persist("INSERT OR REPLACE INTO activity_days(day,last) VALUES(?,?)", [day, now])
        activityDays.insert(day)
        recentReadings.removeAll { $0.book == book && $0.chapter == chapter }
        recentReadings.insert(Location(book: book, chapter: chapter, verse: nil), at: 0)
        if recentReadings.count > 12 { recentReadings = Array(recentReadings.prefix(12)) }
    }

    static func dayKey(_ date: Date) -> String {
        let f = DateFormatter()
        f.dateFormat = "yyyy-MM-dd"
        return f.string(from: date)
    }

    var streak: Int {
        let cal = Calendar.current
        var day = cal.startOfDay(for: Date())
        var count = 0
        // A streak is alive if today or yesterday was read.
        if !activityDays.contains(Self.dayKey(day)) {
            guard let y = cal.date(byAdding: .day, value: -1, to: day), activityDays.contains(Self.dayKey(y)) else { return 0 }
            day = y
        }
        while activityDays.contains(Self.dayKey(day)) {
            count += 1
            guard let prev = cal.date(byAdding: .day, value: -1, to: day) else { break }
            day = prev
        }
        return count
    }

    var chaptersRead: Int {
        db.scalarInt("SELECT COUNT(*) FROM history")
    }

    /// Days a chapter was opened in the current calendar year.
    var readingDaysThisYear: Int {
        let prefix = "\(Calendar.current.component(.year, from: Date()))-"
        return activityDays.filter { $0.hasPrefix(prefix) }.count
    }

    /// Every day a chapter has been opened, across all years.
    var readingDaysTotal: Int { activityDays.count }

    /// How many times Emmaus has been opened on this Mac.
    var appOpens: Int { int("appOpens", 0) }

    func recordAppOpen() {
        setSetting("appOpens", appOpens + 1)
    }

    func didRead(on date: Date) -> Bool {
        activityDays.contains(Self.dayKey(date))
    }

    /// The last `count` days, oldest first, for the activity strip on Home.
    func recentActivity(_ count: Int = 14) -> [ActivityDay] {
        let cal = Calendar.current
        let today = cal.startOfDay(for: Date())
        return (0..<max(0, count)).reversed().compactMap { offset in
            guard let date = cal.date(byAdding: .day, value: -offset, to: today) else { return nil }
            return ActivityDay(date: date, read: activityDays.contains(Self.dayKey(date)))
        }
    }

    func lastChapter(book: Int) -> Int? {
        db.rows("SELECT chapter FROM history WHERE book=? ORDER BY last_read DESC LIMIT 1", [book]).first?["chapter"] as? Int
    }

    func readChapters(book: Int) -> Set<Int> {
        Set(db.rows("SELECT chapter FROM history WHERE book=?", [book]).compactMap { $0["chapter"] as? Int })
    }

    func chapterHasMarks(book: Int, chapter: Int) -> Bool {
        if notes.keys.contains(where: { $0.book == book && $0.chapter == chapter }) { return true }
        if highlights.keys.contains(where: { $0.book == book && $0.chapter == chapter }) { return true }
        if bookmarks.contains(where: { $0.book == book && $0.chapter == chapter }) { return true }
        return false
    }

    func notes(in book: Int) -> [Note] {
        notes.values.filter { $0.book == book }.sorted { $0.updated > $1.updated }
    }

    var lastReading: Location? {
        db.rows("SELECT book, chapter FROM history ORDER BY last_read DESC LIMIT 1").first.flatMap {
            guard let b = $0["book"] as? Int, let c = $0["chapter"] as? Int else { return nil }
            return Location(book: b, chapter: c, verse: nil)
        }
    }

    // MARK: - Notes

    func note(book: Int, chapter: Int, verse: Int) -> Note? {
        notes[VerseKey(book: book, chapter: chapter, verse: verse)]
    }

    func saveNote(book: Int, chapter: Int, verse: Int, body: String) {
        let trimmed = body.trimmingCharacters(in: .whitespacesAndNewlines)
        let key = VerseKey(book: book, chapter: chapter, verse: verse)
        let now = Date().timeIntervalSince1970
        if trimmed.isEmpty {
            guard persist("DELETE FROM notes WHERE book=? AND chapter=? AND verse=?", [book, chapter, verse]) else { return }
            notes.removeValue(forKey: key)
            return
        }
        guard persist("""
            INSERT INTO notes(book,chapter,verse,body,created,updated) VALUES(?,?,?,?,?,?)
            ON CONFLICT(book,chapter,verse) DO UPDATE SET body=excluded.body, updated=excluded.updated
            """, [book, chapter, verse, trimmed, now, now]) else { return }
        if let existing = notes[key] {
            notes[key] = Note(id: existing.id, book: book, chapter: chapter, verse: verse, body: trimmed, updated: Date())
        } else if let id = db.rows("SELECT id FROM notes WHERE book=? AND chapter=? AND verse=?", [book, chapter, verse]).first?["id"] as? Int {
            notes[key] = Note(id: id, book: book, chapter: chapter, verse: verse, body: trimmed, updated: Date())
        }
    }

    func deleteNote(_ note: Note) {
        notes.removeValue(forKey: VerseKey(book: note.book, chapter: note.chapter, verse: note.verse))
        persist("DELETE FROM notes WHERE id=?", [note.id])
    }

    var allNotes: [Note] {
        notes.values.sorted { $0.updated > $1.updated }
    }

    // MARK: - Highlights & bookmarks

    func highlight(book: Int, chapter: Int, verse: Int) -> Int? {
        highlights[VerseKey(book: book, chapter: chapter, verse: verse)]
    }

    func setHighlight(book: Int, chapter: Int, verse: Int, color: Int?) {
        let key = VerseKey(book: book, chapter: chapter, verse: verse)
        if let color {
            highlights[key] = color
            persist("INSERT OR REPLACE INTO highlights(book,chapter,verse,color,created) VALUES(?,?,?,?,?)",
                        [book, chapter, verse, color, Date().timeIntervalSince1970])
        } else {
            highlights.removeValue(forKey: key)
            persist("DELETE FROM highlights WHERE book=? AND chapter=? AND verse=?", [book, chapter, verse])
        }
    }

    func isBookmarked(book: Int, chapter: Int, verse: Int) -> Bool {
        bookmarks.contains(VerseKey(book: book, chapter: chapter, verse: verse))
    }

    func toggleBookmark(book: Int, chapter: Int, verse: Int) {
        let key = VerseKey(book: book, chapter: chapter, verse: verse)
        if bookmarks.contains(key) {
            bookmarks.remove(key)
            persist("DELETE FROM bookmarks WHERE book=? AND chapter=? AND verse=?", [book, chapter, verse])
        } else {
            bookmarks.insert(key)
            persist("INSERT OR REPLACE INTO bookmarks(book,chapter,verse,created) VALUES(?,?,?,?)",
                        [book, chapter, verse, Date().timeIntervalSince1970])
        }
    }

    var allBookmarks: [VerseKey] {
        bookmarks.sorted { a, b in
            if a.book != b.book { return a.book < b.book }
            if a.chapter != b.chapter { return a.chapter < b.chapter }
            return a.verse < b.verse
        }
    }

    // MARK: - Plans

    func isPlanDayComplete(_ plan: String, _ day: Int) -> Bool {
        completedDays.contains("\(plan)#\(day)")
    }

    func setPlanDayComplete(_ plan: String, _ day: Int, complete: Bool) {
        let key = "\(plan)#\(day)"
        if complete {
            guard persist("INSERT OR REPLACE INTO plan_progress(plan,day,completed) VALUES(?,?,?)",
                          [plan, day, Date().timeIntervalSince1970]) else { return }
            completedDays.insert(key)
            markActivityToday()
        } else {
            guard persist("DELETE FROM plan_progress WHERE plan=? AND day=?", [plan, day]) else { return }
            completedDays.remove(key)
        }
    }

    func markActivityToday() {
        let now = Date().timeIntervalSince1970
        let day = Self.dayKey(Date())
        persist("INSERT OR REPLACE INTO activity_days(day,last) VALUES(?,?)", [day, now])
        activityDays.insert(day)
    }

    // MARK: - Cloud cache

    // MARK: - Search history

    func addSearchHistory(_ query: String) {
        let q = query.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !q.isEmpty else { return }
        persist("INSERT OR REPLACE INTO search_history(query,last_used) VALUES(?,?)",
                    [q, Date().timeIntervalSince1970])
    }

    func recentSearches(limit: Int = 8) -> [String] {
        db.rows("SELECT query FROM search_history ORDER BY last_used DESC LIMIT ?", [limit]).compactMap { $0["query"] as? String }
    }

    // MARK: - Export

    func exportMarkdown(bookName: (Int) -> String) -> String {
        var out = "# Emmaus Study Notes\n\n"
        out += "_Exported \(DateFormatter.localizedString(from: Date(), dateStyle: .long, timeStyle: .short))_\n\n"
        let grouped = Dictionary(grouping: allNotes) { $0.book }
        for bookId in grouped.keys.sorted() {
            guard let entries = grouped[bookId] else { continue }
            out += "## \(bookName(bookId))\n\n"
            for n in entries.sorted(by: { ($0.chapter, $0.verse) < ($1.chapter, $1.verse) }) {
                out += "### \(bookName(bookId)) \(n.chapter):\(n.verse)\n\n\(n.body)\n\n"
            }
        }
        if !bookmarks.isEmpty {
            out += "## Bookmarks\n\n"
            for k in allBookmarks {
                out += "- \(bookName(k.book)) \(k.chapter):\(k.verse)\n"
            }
        }
        return out
    }
}
