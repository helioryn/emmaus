import Foundation

struct CatchUpRow: Identifiable {
    let book: Int
    let chapter: Int
    let daysSinceRead: Int
    let chaptersRead: Int
    let chaptersTotal: Int
    var id: String { "\(book)-\(chapter)" }
}

enum AppPaths {
    static var supportDirectory: URL {
        let base = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask).first!
        return base.appendingPathComponent("Emmaus", isDirectory: true)
    }

    static var userDatabase: URL {
        if let override = ProcessInfo.processInfo.environment["EMMAUS_USER_DB"], !override.isEmpty {
            return URL(fileURLWithPath: override)
        }
        return supportDirectory.appendingPathComponent("user.db")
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
        restrictDirectory(new)
        for name in ["user.db", "user.db-wal", "user.db-shm", "config.json"] {
            let src = old.appendingPathComponent(name)
            let dst = new.appendingPathComponent(name)
            if fm.fileExists(atPath: src.path), !fm.fileExists(atPath: dst.path) {
                try? fm.copyItem(at: src, to: dst)
                restrictFile(dst)
            }
        }
    }

    static func ensureSupportDirectory() {
        migrateIfNeeded()
        try? FileManager.default.createDirectory(at: supportDirectory, withIntermediateDirectories: true)
        restrictDirectory(supportDirectory)
    }

    /// Owner-only directory (0700) for personal data; POSIX platforms.
    static func restrictDirectory(_ url: URL) {
        try? FileManager.default.setAttributes(
            [.posixPermissions: 0o700],
            ofItemAtPath: url.path
        )
    }

    /// Owner-only file (0600) for personal data; POSIX platforms.
    static func restrictFile(_ url: URL) {
        try? FileManager.default.setAttributes(
            [.posixPermissions: 0o600],
            ofItemAtPath: url.path
        )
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
    /// During-service sermon notes, newest edit first.
    @Published private(set) var sermonNotes: [SermonNote] = []
    @Published private(set) var noteTags: [VerseKey: [String]] = [:]
    @Published private(set) var threads: [SavedThread] = []
    @Published private(set) var earnedMilestones: Set<String> = []
    @Published private(set) var seenMilestones: Set<String> = []
    @Published private(set) var pathProgress: Set<String> = []
    @Published private(set) var usedTranslations: Set<String> = []
    @Published private(set) var eventCounts: [String: Int] = [:]
    /// Verses saved for memory practice, keyed by verse key ("book-chapter-verse").
    @Published private(set) var memoryVerses: [String: MemoryVerse] = [:]
    /// Days on which at least one memory review was completed ("yyyy-MM-dd" -> epoch seconds).
    @Published private(set) var memoryReviewDays: [String: Double] = [:]
    /// Chapter-level reading log: in-app reading and hand-added reading elsewhere.
    @Published private(set) var readingLog: [ReadingLogEntry] = []

    /// Called after personal progress changes, so milestones can be re-checked.
    var onChange: (() -> Void)?

    private func changed() { onChange?() }

    init(path: URL? = nil) {
        if let path {
            let directory = path.deletingLastPathComponent()
            try? FileManager.default.createDirectory(
                at: directory,
                withIntermediateDirectories: true
            )
            AppPaths.restrictDirectory(directory)
        } else {
            AppPaths.ensureSupportDirectory()
        }
        let (opened, problem) = Self.openRecoverably(at: path ?? AppPaths.userDatabase)
        db = opened
        lastError = problem
        createSchema()
        db.restrictPermissions()
        loadAll()
        reloadSermons()
        reloadSermonNotes()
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
                AppPaths.restrictFile(target)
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
        CREATE TABLE IF NOT EXISTS sermon_notes(
            id TEXT PRIMARY KEY, title TEXT, series TEXT, preacher TEXT, church TEXT,
            date_iso TEXT, entries TEXT, photos TEXT, updated REAL);
        CREATE TABLE IF NOT EXISTS threads(
            id TEXT PRIMARY KEY, title TEXT, updated REAL);
        CREATE TABLE IF NOT EXISTS thread_stops(
            thread_id TEXT, position INT, book INT, chapter INT, verse INT,
            PRIMARY KEY(thread_id, position));
        CREATE TABLE IF NOT EXISTS milestones(
            id TEXT PRIMARY KEY, earned_at REAL, seen INT DEFAULT 0);
        CREATE TABLE IF NOT EXISTS path_progress(
            path TEXT, stop INT, completed REAL, PRIMARY KEY(path, stop));
        CREATE TABLE IF NOT EXISTS used_translations(
            code TEXT PRIMARY KEY, used REAL);
        CREATE TABLE IF NOT EXISTS events(
            name TEXT PRIMARY KEY, count INT);
        CREATE TABLE IF NOT EXISTS memory_verses(
            key TEXT PRIMARY KEY, book INT, chapter INT, verse INT, end_verse INT,
            translation TEXT, added REAL, due TEXT, interval_days INT, reps INT,
            lapses INT, last_reviewed TEXT);
        CREATE TABLE IF NOT EXISTS memory_review_days(
            day TEXT PRIMARY KEY, reviewed REAL);
        CREATE TABLE IF NOT EXISTS reading_log(
            date TEXT, book INT, chapter INT, source TEXT, added REAL,
            PRIMARY KEY(date, book, chapter));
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
        loadThreads()
        earnedMilestones = Set(db.rows("SELECT id FROM milestones").compactMap { $0["id"] as? String })
        seenMilestones = Set(db.rows("SELECT id FROM milestones WHERE seen=1").compactMap { $0["id"] as? String })
        pathProgress = Set(db.rows("SELECT path, stop FROM path_progress").compactMap { row in
            guard let p = row["path"] as? String, let s = row["stop"] as? Int else { return nil }
            return "\(p):\(s)"
        })
        usedTranslations = Set(db.rows("SELECT code FROM used_translations").compactMap { $0["code"] as? String })
        eventCounts = [:]
        for row in db.rows("SELECT name, count FROM events") {
            if let name = row["name"] as? String { eventCounts[name] = row["count"] as? Int ?? 0 }
        }
        memoryVerses = [:]
        for row in db.rows("SELECT * FROM memory_verses") {
            guard let key = row["key"] as? String,
                  let book = row["book"] as? Int,
                  let chapter = row["chapter"] as? Int,
                  let verse = row["verse"] as? Int,
                  let translation = row["translation"] as? String,
                  let due = row["due"] as? String,
                  (1...66).contains(book), chapter >= 1, verse >= 1,
                  !translation.trimmingCharacters(in: .whitespaces).isEmpty else { continue }
            let endVerse: Int? = (row["end_verse"] as? Int).flatMap { $0 != verse ? $0 : nil }
            var parsed = MemoryVerse(
                book: book, chapter: chapter, verse: verse, endVerse: endVerse,
                translation: translation,
                added: row["added"] as? Double ?? 0,
                due: due,
                intervalDays: min(max(row["interval_days"] as? Int ?? 0, 0), MemorySchedule.maxIntervalDays),
                reps: max(row["reps"] as? Int ?? 0, 0),
                lapses: max(row["lapses"] as? Int ?? 0, 0),
                lastReviewed: row["last_reviewed"] as? String
            )
            if endVerse != nil && (endVerse! < verse || endVerse! > 200) { continue }
            parsed.added = max(parsed.added, 0)
            memoryVerses[key] = parsed
        }
        memoryReviewDays = [:]
        for row in db.rows("SELECT day, reviewed FROM memory_review_days") {
            guard let day = row["day"] as? String, DayKey.valid(day) != nil else { continue }
            let reviewed = row["reviewed"] as? Double ?? 0
            if reviewed > 0 { memoryReviewDays[day] = reviewed }
        }
        readingLog = db.rows("SELECT date, book, chapter, source, added FROM reading_log").compactMap { row in
            guard let date = row["date"] as? String, DayKey.valid(date) != nil,
                  let book = row["book"] as? Int, let chapter = row["chapter"] as? Int,
                  (1...66).contains(book), chapter >= 1 else { return nil }
            let rawSource = (row["source"] as? String ?? "").trimmingCharacters(in: .whitespaces).lowercased()
            let source: String
            if rawSource == ReadingLogEntry.sourceReader {
                source = ReadingLogEntry.sourceReader
            } else if rawSource == ReadingLogEntry.sourceHistory {
                source = ReadingLogEntry.sourceHistory
            } else {
                source = ReadingLogEntry.sourceManual
            }
            return ReadingLogEntry(
                date: date, book: book, chapter: chapter, source: source,
                added: max(row["added"] as? Double ?? 0, 0)
            )
        }.sorted { a, b in
            if a.date != b.date { return a.date > b.date }
            if a.book != b.book { return a.book < b.book }
            return a.chapter < b.chapter
        }
    }

    private func loadThreads() {
        var loaded: [SavedThread] = []
        for row in db.rows("SELECT id, title, updated FROM threads ORDER BY updated DESC") {
            guard let id = row["id"] as? String else { continue }
            var stops: [Location] = []
            for stop in db.rows("SELECT book, chapter, verse FROM thread_stops WHERE thread_id=? ORDER BY position", [id]) {
                guard let b = stop["book"] as? Int, let c = stop["chapter"] as? Int else { continue }
                let v = stop["verse"] as? Int
                stops.append(Location(book: b, chapter: c, verse: (v ?? 0) > 0 ? v : nil))
            }
            loaded.append(SavedThread(
                id: id,
                title: row["title"] as? String ?? "Thread",
                stops: stops,
                updatedAt: row["updated"] as? Double ?? 0
            ))
        }
        threads = loaded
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
        if ok { reloadSermons(); changed() }
        return ok
    }

    /// Clears a plan's progress when the reader changes its shape.
    func clearPlanProgress(_ plan: String) {
        _ = persist("DELETE FROM plan_progress WHERE plan=?", [plan])
        completedDays = completedDays.filter { !$0.hasPrefix("\(plan)#") }
    }

    func deleteSermon(_ id: String) {
        if persist("DELETE FROM sermons WHERE id=?", [id]) { reloadSermons(); changed() }
    }

    // MARK: - Sermon notes (during-service notes)

    func reloadSermonNotes() {
        sermonNotes = db.rows("SELECT * FROM sermon_notes ORDER BY updated DESC").compactMap { row in
            guard let id = row["id"] as? String, !id.isEmpty else { return nil }
            var note = SermonNote(id: id)
            note.title = row["title"] as? String ?? ""
            note.series = row["series"] as? String ?? ""
            note.preacher = row["preacher"] as? String ?? ""
            note.church = row["church"] as? String ?? ""
            note.dateISO = row["date_iso"] as? String ?? ""
            note.entries = SermonNotes.decodeEntries(row["entries"] as? String)
            note.photos = SermonNotes.decodePhotos(row["photos"] as? String)
            note.updated = row["updated"] as? Double ?? 0
            return note
        }
    }

    /// Saves a sermon note, stamping its edit time (epoch seconds). Returns success.
    @discardableResult
    func saveSermonNote(_ note: SermonNote) -> Bool {
        let sql = "INSERT OR REPLACE INTO sermon_notes(id,title,series,preacher,church,date_iso,entries,photos,updated) VALUES(?,?,?,?,?,?,?,?,?)"
        let ok = persist(sql, [
            note.id, note.title, note.series, note.preacher, note.church, note.dateISO,
            SermonNotes.encodeEntries(note.entries), SermonNotes.encodePhotos(note.photos),
            Date().timeIntervalSince1970
        ])
        if ok { reloadSermonNotes(); changed() }
        return ok
    }

    func deleteSermonNote(_ id: String) {
        if persist("DELETE FROM sermon_notes WHERE id=?", [id]) { reloadSermonNotes(); changed() }
    }

    func sermonNote(id: String) -> SermonNote? {
        sermonNotes.first { $0.id == id }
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
        // Chapter-level log going forward: the older `history` table only keeps
        // the last-opened time per chapter, so day-by-day entries start here.
        if (1...66).contains(book) && chapter >= 1 &&
            !readingLog.contains(where: { $0.date == day && $0.book == book && $0.chapter == chapter }) {
            if persist(
                "INSERT OR IGNORE INTO reading_log(date,book,chapter,source,added) VALUES(?,?,?,?,?)",
                [day, book, chapter, ReadingLogEntry.sourceReader, now]
            ) {
                readingLog.append(ReadingLogEntry(
                    date: day, book: book, chapter: chapter,
                    source: ReadingLogEntry.sourceReader, added: now
                ))
            }
        }
        recentReadings.removeAll { $0.book == book && $0.chapter == chapter }
        recentReadings.insert(Location(book: book, chapter: chapter, verse: nil), at: 0)
        if recentReadings.count > 12 { recentReadings = Array(recentReadings.prefix(12)) }
        changed()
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

    // MARK: - Reading log (chapter-level, day by day)

    private func historyMap() -> [String: Double] {
        var out: [String: Double] = [:]
        for row in db.rows("SELECT book, chapter, last_read FROM history") {
            guard let book = row["book"] as? Int, let chapter = row["chapter"] as? Int,
                  let ts = row["last_read"] as? Double, ts > 0 else { continue }
            out["\(book)-\(chapter)"] = ts
        }
        return out
    }

    /// Records a chapter read outside the app (paper, another app) on [date].
    /// The date also counts as a reading day. Returns false when the chapter is
    /// already logged for that day or is invalid.
    @discardableResult
    func addManualReading(date: String, book: Int, chapter: Int) -> Bool {
        guard let day = DayKey.valid(date), (1...66).contains(book), chapter >= 1 else { return false }
        if readingLog.contains(where: { $0.date == day && $0.book == book && $0.chapter == chapter }) {
            return false
        }
        let now = Date().timeIntervalSince1970
        guard persist(
            "INSERT OR IGNORE INTO reading_log(date,book,chapter,source,added) VALUES(?,?,?,?,?)",
            [day, book, chapter, ReadingLogEntry.sourceManual, now]
        ) else { return false }
        readingLog.append(ReadingLogEntry(
            date: day, book: book, chapter: chapter,
            source: ReadingLogEntry.sourceManual, added: now
        ))
        if !activityDays.contains(day) {
            if persist("INSERT OR REPLACE INTO activity_days(day,last) VALUES(?,?)", [day, now]) {
                activityDays.insert(day)
            }
        }
        changed()
        return true
    }

    /// Removes a hand-added reading entry; in-app and history entries are
    /// untouched. A day marker created by a hand-added entry is handed to the
    /// earliest remaining manual entry so removal order cannot strand it, and is
    /// removed once no manual, in-app or history entry remains on that date.
    @discardableResult
    func removeManualReading(date: String, book: Int, chapter: Int) -> Bool {
        guard let day = DayKey.valid(date) else { return false }
        let matching = readingLog.filter {
            $0.date == day && $0.book == book && $0.chapter == chapter &&
                $0.source == ReadingLogEntry.sourceManual
        }
        guard !matching.isEmpty else { return false }
        let marker = db.rows("SELECT last FROM activity_days WHERE day=?", [day]).first?["last"] as? Double
        let owned = marker.map { m in matching.contains { abs($0.added - m) < 0.0005 } } ?? false
        guard persist(
            "DELETE FROM reading_log WHERE date=? AND book=? AND chapter=? AND source=?",
            [day, book, chapter, ReadingLogEntry.sourceManual]
        ) else { return false }
        readingLog.removeAll {
            $0.date == day && $0.book == book && $0.chapter == chapter &&
                $0.source == ReadingLogEntry.sourceManual
        }
        if owned {
            let remainingManual = readingLog.filter {
                $0.date == day && $0.source == ReadingLogEntry.sourceManual
            }
            if let earliest = remainingManual.map({ $0.added }).min() {
                _ = persist("UPDATE activity_days SET last=? WHERE day=?", [earliest, day])
            } else {
                let remainingOnDate = ReadingLog.merge(log: readingLog, history: historyMap())
                    .contains { $0.date == day }
                if !remainingOnDate {
                    _ = persist("DELETE FROM activity_days WHERE day=?", [day])
                    activityDays.remove(day)
                }
            }
        }
        changed()
        return true
    }

    /// Day-by-day entries: stored log merged with the older timestamped history.
    func readingLogEntries() -> [ReadingLogEntry] {
        ReadingLog.merge(log: readingLog, history: historyMap())
    }

    func readingProgress(books: [Book]) -> BibleProgress {
        ReadingLog.buildProgress(
            books: books,
            history: ReadingLog.historyPairs(historyMap()),
            entries: readingLog
        )
    }

    func readingStats(books: [Book], today: String = DayKey.today()) -> ReadingStats {
        ReadingLog.stats(
            books: books,
            history: historyMap(),
            entries: readingLog,
            activityDays: activityDays,
            today: today
        )
    }

    // MARK: - Memory practice

    func memoryVerseKey(book: Int, chapter: Int, verse: Int, endVerse: Int? = nil) -> String {
        MemoryPractice.verseKey(book: book, chapter: chapter, verse: verse, endVerse: endVerse)
    }

    func memoryVerse(book: Int, chapter: Int, verse: Int, endVerse: Int? = nil) -> MemoryVerse? {
        memoryVerses[memoryVerseKey(book: book, chapter: chapter, verse: verse, endVerse: endVerse)]
    }

    func isMemoryVerse(book: Int, chapter: Int, verse: Int, endVerse: Int? = nil) -> Bool {
        memoryVerses[memoryVerseKey(book: book, chapter: chapter, verse: verse, endVerse: endVerse)] != nil
    }

    /// Saves a verse (or short range) for memory practice, due today. Returns
    /// false when the reference is invalid or already saved.
    @discardableResult
    func addMemoryVerse(
        book: Int,
        chapter: Int,
        verse: Int,
        endVerse: Int? = nil,
        translation: String,
        today: String = DayKey.today()
    ) -> Bool {
        guard (1...66).contains(book), chapter >= 1, verse >= 1 else { return false }
        if let end = endVerse, end < verse || end - verse + 1 > MemoryPractice.maxRangeVerses { return false }
        let code = translation.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !code.isEmpty else { return false }
        let key = memoryVerseKey(book: book, chapter: chapter, verse: verse, endVerse: endVerse)
        guard memoryVerses[key] == nil else { return false }
        let day = DayKey.valid(today) ?? DayKey.today()
        let verseValue = MemorySchedule.newVerse(
            book: book, chapter: chapter, verse: verse, endVerse: endVerse,
            translation: code, today: day,
            now: Date().timeIntervalSince1970 * 1000
        )
        guard persistMemoryVerse(verseValue) else { return false }
        memoryVerses[key] = verseValue
        return true
    }

    private func persistMemoryVerse(_ verse: MemoryVerse) -> Bool {
        let endValue: Any = verse.endVerse ?? NSNull()
        let lastValue: Any = verse.lastReviewed ?? NSNull()
        return persist(
            "INSERT OR REPLACE INTO memory_verses(key,book,chapter,verse,end_verse,translation,added,due,interval_days,reps,lapses,last_reviewed) VALUES(?,?,?,?,?,?,?,?,?,?,?,?)",
            [verse.key, verse.book, verse.chapter, verse.verse, endValue,
             verse.translation, verse.added, verse.due, verse.intervalDays,
             verse.reps, verse.lapses, lastValue]
        )
    }

    @discardableResult
    func removeMemoryVerse(book: Int, chapter: Int, verse: Int, endVerse: Int? = nil) -> Bool {
        let key = memoryVerseKey(book: book, chapter: chapter, verse: verse, endVerse: endVerse)
        guard memoryVerses[key] != nil else { return false }
        guard persist("DELETE FROM memory_verses WHERE key=?", [key]) else { return false }
        memoryVerses.removeValue(forKey: key)
        return true
    }

    /// Adds a single verse when missing, removes it when present. Returns the new saved state.
    @discardableResult
    func toggleMemoryVerse(book: Int, chapter: Int, verse: Int, translation: String) -> Bool {
        if isMemoryVerse(book: book, chapter: chapter, verse: verse) {
            removeMemoryVerse(book: book, chapter: chapter, verse: verse)
            return false
        }
        return addMemoryVerse(book: book, chapter: chapter, verse: verse, translation: translation)
    }

    /// Applies a review rating, records the review day and saves. Returns the updated verse.
    @discardableResult
    func reviewMemoryVerse(key: String, grade: MemoryGrade, today: String = DayKey.today()) -> MemoryVerse? {
        guard let current = memoryVerses[key] else { return nil }
        let day = DayKey.valid(today) ?? DayKey.today()
        let next = MemorySchedule.next(current, grade: grade, today: day)
        guard persistMemoryVerse(next) else { return next }
        let now = Date().timeIntervalSince1970
        _ = persist("INSERT OR REPLACE INTO memory_review_days(day,reviewed) VALUES(?,?)", [day, now])
        memoryVerses[key] = next
        memoryReviewDays[day] = now
        return next
    }

    func memoryDue(today: String = DayKey.today()) -> [MemoryVerse] {
        MemorySchedule.dueQueue(Array(memoryVerses.values), today: today)
    }

    func memoryReviewedToday(today: String = DayKey.today()) -> Int {
        MemorySchedule.reviewedTodayCount(Array(memoryVerses.values), today: today)
    }

    func memoryReviewStreak(today: String = DayKey.today()) -> Int {
        MemorySchedule.reviewStreak(Set(memoryReviewDays.keys), today: today)
    }

    func memorySavedOrdered() -> [MemoryVerse] {
        memoryVerses.values.sorted { a, b in
            if a.book != b.book { return a.book < b.book }
            if a.chapter != b.chapter { return a.chapter < b.chapter }
            if a.verse != b.verse { return a.verse < b.verse }
            return (a.endVerse ?? 0) < (b.endVerse ?? 0)
        }
    }

    func lastChapter(book: Int) -> Int? {
        db.rows("SELECT chapter FROM history WHERE book=? ORDER BY last_read DESC LIMIT 1", [book]).first?["chapter"] as? Int
    }

    func readChapters(book: Int) -> Set<Int> {
        Set(db.rows("SELECT chapter FROM history WHERE book=?", [book]).compactMap { $0["chapter"] as? Int })
    }

    /// At most five next chapters from genuinely stalled books, most recently
    /// stalled first. Recently active and completed books are left off the list.
    func catchUpRows(books: [Book], today: Date = Date()) -> [CatchUpRow] {
        let calendar = Calendar.current
        let todayStart = calendar.startOfDay(for: today)
        var byBook: [Int: [Int: Date]] = [:]
        for row in db.rows("SELECT book, chapter, last_read FROM history") {
            guard let book = row["book"] as? Int, let chapter = row["chapter"] as? Int,
                  let timestamp = row["last_read"] as? Double, timestamp > 0 else { continue }
            let date = Date(timeIntervalSince1970: timestamp)
            let previous = byBook[book]?[chapter]
            if previous == nil || date > previous! { byBook[book, default: [:]][chapter] = date }
        }
        return byBook.compactMap { bookId, dates -> CatchUpRow? in
            guard let total = books.first(where: { $0.id == bookId })?.chapters, total > 0 else { return nil }
            let read = Set(dates.keys.filter { (1...total).contains($0) })
            guard !read.isEmpty, read.count < total,
                  let latest = dates.values.max(),
                  let days = calendar.dateComponents([.day], from: calendar.startOfDay(for: latest), to: todayStart).day,
                  days >= 14,
                  let next = (1...total).first(where: { !read.contains($0) }) else { return nil }
            return CatchUpRow(book: bookId, chapter: next, daysSinceRead: days,
                              chaptersRead: read.count, chaptersTotal: total)
        }
        .sorted { lhs, rhs in
            lhs.daysSinceRead == rhs.daysSinceRead ? lhs.book < rhs.book : lhs.daysSinceRead < rhs.daysSinceRead
        }
        .prefix(5)
        .map { $0 }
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

    /**
     * Persisted scroll position for a chapter, as (firstVisibleItemIndex, offset)
     * in the reader. Stored under the setting key `readingPos_{book}_{chapter}`
     * so it survives app restart. Nil when no position has been saved (start at
     * the top).
     */
    func readingPosition(book: Int, chapter: Int) -> (Int, Int)? {
        guard let raw = settings["readingPos_\(book)_\(chapter)"] else { return nil }
        let parts = raw.split(separator: ",", omittingEmptySubsequences: false)
        guard let index = Int(parts.first ?? "") else { return nil }
        let offset = parts.count > 1 ? (Int(parts[1]) ?? 0) : 0
        return (index, offset)
    }

    func setReadingPosition(book: Int, chapter: Int, index: Int, offset: Int) {
        setSetting("readingPos_\(book)_\(chapter)", "\(index),\(offset)")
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
            changed()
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
        changed()
    }

    func deleteNote(_ note: Note) {
        notes.removeValue(forKey: VerseKey(book: note.book, chapter: note.chapter, verse: note.verse))
        persist("DELETE FROM notes WHERE id=?", [note.id])
        changed()
    }

    func restoreNote(_ note: Note) {
        guard self.note(book: note.book, chapter: note.chapter, verse: note.verse) == nil else { return }
        saveNote(book: note.book, chapter: note.chapter, verse: note.verse, body: note.body)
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
        changed()
    }

    func setHighlightRange(book: Int, chapter: Int, first: Int, last: Int, color: Int?) {
        guard first >= 1, last >= first else { return }
        do {
            try db.transaction {
                for verse in first...last {
                    if let color {
                        try db.run("INSERT OR REPLACE INTO highlights(book,chapter,verse,color,created) VALUES(?,?,?,?,?)",
                                   [book, chapter, verse, color, Date().timeIntervalSince1970])
                    } else {
                        try db.run("DELETE FROM highlights WHERE book=? AND chapter=? AND verse=?",
                                   [book, chapter, verse])
                    }
                }
            }
            for verse in first...last {
                let key = VerseKey(book: book, chapter: chapter, verse: verse)
                if let color { highlights[key] = color } else { highlights.removeValue(forKey: key) }
            }
            changed()
        } catch {
            lastError = "Could not save your data: \(error.localizedDescription)"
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
        changed()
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
        changed()
    }

    func markActivityToday() {
        let now = Date().timeIntervalSince1970
        let day = Self.dayKey(Date())
        persist("INSERT OR REPLACE INTO activity_days(day,last) VALUES(?,?)", [day, now])
        activityDays.insert(day)
    }

    // MARK: - Threads, guided paths and milestones

    var activeThreadID: String? { settings["activeThreadId"].flatMap { $0.isEmpty ? nil : $0 } }
    var activeThread: SavedThread? { threads.first { $0.id == activeThreadID } }

    private func saveThreadStops(_ thread: SavedThread) {
        _ = persist("DELETE FROM thread_stops WHERE thread_id=?", [thread.id])
        for (index, stop) in thread.stops.enumerated() {
            _ = persist("INSERT INTO thread_stops(thread_id,position,book,chapter,verse) VALUES(?,?,?,?,?)",
                        [thread.id, index, stop.book, stop.chapter, stop.verse ?? 0])
        }
    }

    @discardableResult
    func followLocation(_ location: Location) -> SavedThread {
        let now = Date().timeIntervalSince1970
        if let current = activeThread {
            var stops = current.stops
            if stops.last != location { stops.append(location) }
            var updated = current
            updated.stops = stops
            updated.updatedAt = now
            _ = persist("UPDATE threads SET updated=? WHERE id=?", [now, updated.id])
            saveThreadStops(updated)
            if let index = threads.firstIndex(where: { $0.id == updated.id }) { threads[index] = updated }
            changed()
            return updated
        }
        let id = "t\(Int(now * 1000))"
        let title = "Thread \(threads.count + 1)"
        let created = SavedThread(id: id, title: title, stops: [location], updatedAt: now)
        _ = persist("INSERT OR REPLACE INTO threads(id,title,updated) VALUES(?,?,?)", [id, title, now])
        saveThreadStops(created)
        threads.insert(created, at: 0)
        setSetting("activeThreadId", id)
        changed()
        return created
    }

    func activateThread(_ id: String) {
        guard threads.contains(where: { $0.id == id }) else { return }
        setSetting("activeThreadId", id)
    }

    /// Stops adding to the active thread without deleting it.
    func endActiveThread() {
        setSetting("activeThreadId", "")
    }

    func clearActiveThread() {
        guard let current = activeThread else { return }
        deleteThread(current.id)
    }

    func deleteThread(_ id: String) {
        _ = persist("DELETE FROM threads WHERE id=?", [id])
        _ = persist("DELETE FROM thread_stops WHERE thread_id=?", [id])
        threads.removeAll { $0.id == id }
        if activeThreadID == id { setSetting("activeThreadId", "") }
        changed()
    }

    func renameThread(_ id: String, title: String) {
        let clean = title.trimmingCharacters(in: .whitespacesAndNewlines)
        let name = clean.isEmpty ? "Thread" : clean
        guard let index = threads.firstIndex(where: { $0.id == id }) else { return }
        _ = persist("UPDATE threads SET title=?, updated=? WHERE id=?",
                    [name, Date().timeIntervalSince1970, id])
        threads[index].title = name
        threads[index].updatedAt = Date().timeIntervalSince1970
    }

    func recordTranslationUse(_ code: String) {
        guard !code.isEmpty, !usedTranslations.contains(code) else { return }
        _ = persist("INSERT OR REPLACE INTO used_translations(code,used) VALUES(?,?)",
                    [code, Date().timeIntervalSince1970])
        usedTranslations.insert(code)
        changed()
    }

    func bumpEvent(_ name: String) {
        let next = (eventCounts[name] ?? 0) + 1
        _ = persist("INSERT OR REPLACE INTO events(name,count) VALUES(?,?)", [name, next])
        eventCounts[name] = next
        changed()
    }

    func eventCount(_ name: String) -> Int { eventCounts[name] ?? 0 }

    private func pathKey(_ path: String, _ stop: Int) -> String { "\(path):\(stop)" }

    func isPathStopDone(_ path: String, _ stop: Int) -> Bool {
        pathProgress.contains(pathKey(path, stop))
    }

    func setPathStop(_ path: String, _ stop: Int, done: Bool) {
        let key = pathKey(path, stop)
        let current = pathProgress.contains(key)
        guard current != done else { return }
        if done {
            _ = persist("INSERT OR REPLACE INTO path_progress(path,stop,completed) VALUES(?,?,?)",
                        [path, stop, Date().timeIntervalSince1970])
            pathProgress.insert(key)
        } else {
            _ = persist("DELETE FROM path_progress WHERE path=? AND stop=?", [path, stop])
            pathProgress.remove(key)
        }
        changed()
    }

    func togglePathStop(_ path: String, _ stop: Int) {
        setPathStop(path, stop, done: !isPathStopDone(path, stop))
    }

    func completedPathStops(_ path: GuidedPath) -> Int {
        path.stops.indices.filter { isPathStopDone(path.id, $0) }.count
    }

    func isPathComplete(_ path: GuidedPath) -> Bool {
        !path.stops.isEmpty && path.stops.indices.allSatisfy { isPathStopDone(path.id, $0) }
    }

    func completedPathCount() -> Int {
        GuidedPaths.all.filter { isPathComplete($0) }.count
    }

    /// Records newly eligible marks. The first run backfills existing progress
    /// quietly (seen = true). Returns marks that should be celebrated live.
    func syncMilestones(_ snapshot: MilestoneSnapshot) -> [Milestone] {
        let eligible = Milestones.eligible(snapshot)
        let now = Date().timeIntervalSince1970
        if string("milestonesBackfilled") != "1" {
            for milestone in eligible where !earnedMilestones.contains(milestone.id) {
                _ = persist("INSERT OR REPLACE INTO milestones(id,earned_at,seen) VALUES(?,?,1)",
                            [milestone.id, now])
                earnedMilestones.insert(milestone.id)
                seenMilestones.insert(milestone.id)
            }
            setSetting("milestonesBackfilled", "1")
            setSetting("milestonesBackfillCount", eligible.count)
            return []
        }
        var newly: [Milestone] = []
        for milestone in eligible where !earnedMilestones.contains(milestone.id) {
            _ = persist("INSERT OR REPLACE INTO milestones(id,earned_at,seen) VALUES(?,?,0)",
                        [milestone.id, now])
            earnedMilestones.insert(milestone.id)
            newly.append(milestone)
        }
        return newly
    }

    func markMilestoneSeen(_ id: String) {
        guard !seenMilestones.contains(id) else { return }
        _ = persist("UPDATE milestones SET seen=1 WHERE id=?", [id])
        seenMilestones.insert(id)
    }

    func unseenMilestones() -> [Milestone] {
        Milestones.all.filter { earnedMilestones.contains($0.id) && !seenMilestones.contains($0.id) }
    }

    var backfillCount: Int { int("milestonesBackfillCount", 0) }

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
