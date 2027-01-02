import Foundation

/// Maps the macOS `user.db` store to and from the shared Emmaus Sync document.
/// All timestamps in the sync document are milliseconds (or epoch seconds for
/// sermon/sermon-note `updated`, which every app already stores in seconds).
enum SyncMacBridge {
    private static func ms(_ value: Double) -> Int64 {
        // Existing mac rows store epoch seconds; canonical sync times are milliseconds.
        if value <= 0 { return 0 }
        if value < 100_000_000_000 { return Int64((value * 1000.0).rounded()) }
        return Int64(value.rounded())
    }

    private static func seconds(_ value: Any?) -> Double {
        let v = SyncJSON.double(value)
        if v <= 0 { return 0 }
        if v >= 100_000_000_000 { return v / 1000.0 }
        return v
    }

    private static func key(_ k: VerseKey) -> String { "\(k.book)-\(k.chapter)-\(k.verse)" }

    private static func parseKey(_ raw: String) -> VerseKey? {
        let p = raw.split(separator: "-")
        guard p.count == 3, let b = Int(p[0]), let c = Int(p[1]), let v = Int(p[2]) else { return nil }
        return VerseKey(book: b, chapter: c, verse: v)
    }

    private static func isSecret(_ key: String) -> Bool {
        let normalized = key.lowercased().filter { $0.isLetter || $0.isNumber }
        return ["apikey", "secret", "token", "password"].contains { normalized.contains($0) }
    }

    private static func encodeJSONObject<T: Encodable>(_ value: T) -> [String: Any] {
        guard let data = try? JSONEncoder().encode(value),
              let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else { return [:] }
        return obj
    }

    private static func jsonString(_ value: Any) -> String {
        guard JSONSerialization.isValidJSONObject(value),
              let data = try? JSONSerialization.data(withJSONObject: value, options: []),
              let text = String(data: data, encoding: .utf8) else { return "[]" }
        return text
    }

    // MARK: Export

    static func export(_ user: UserStore) -> [String: Any] {
        var doc = SyncDoc.empty()

        var notes: [String: Any] = [:]
        for (k, n) in user.notes {
            let t = ms(n.updated.timeIntervalSince1970)
            notes[key(k)] = ["body": n.body, "created": t, "updated": t]
        }
        SyncDoc.putCollection(&doc, "notes", notes)

        var highlights: [String: Any] = [:]
        for (k, color) in user.highlights { highlights[key(k)] = ["color": color] }
        SyncDoc.putCollection(&doc, "highlights", highlights)

        var bookmarks: [String: Any] = [:]
        for k in user.bookmarks { bookmarks[key(k)] = [String: Any]() }
        SyncDoc.putCollection(&doc, "bookmarks", bookmarks)

        var noteTags: [String: Any] = [:]
        for (k, tags) in user.noteTags where !tags.isEmpty {
            noteTags[key(k)] = ["tags": Array(Set(tags)).sorted()]
        }
        SyncDoc.putCollection(&doc, "noteTags", noteTags)

        var history: [String: Any] = [:]
        for row in user.db.rows("SELECT book, chapter, last_read FROM history") {
            guard let b = row["book"] as? Int, let c = row["chapter"] as? Int else { continue }
            history["\(b)-\(c)"] = ["lastRead": ms(SyncJSON.double(row["last_read"]))]
        }
        SyncDoc.putCollection(&doc, "history", history)

        var activity: [String: Any] = [:]
        for row in user.db.rows("SELECT day, last FROM activity_days") {
            if let day = row["day"] as? String {
                activity[day] = ["last": ms(SyncJSON.double(row["last"]))]
            }
        }
        SyncDoc.putCollection(&doc, "activityDays", activity)

        var planDays: [String: Any] = [:]
        for row in user.db.rows("SELECT plan, day, completed FROM plan_progress") {
            guard let plan = row["plan"] as? String, let day = row["day"] as? Int else { continue }
            planDays["\(plan):\(day)"] = ["completed": ms(SyncJSON.double(row["completed"]))]
        }
        SyncDoc.putCollection(&doc, "planDays", planDays)

        var pathProgress: [String: Any] = [:]
        for raw in user.pathProgress {
            if raw.contains(":") { pathProgress[raw] = [String: Any]() }
        }
        SyncDoc.putCollection(&doc, "pathProgress", pathProgress)

        var used: [String: Any] = [:]
        for code in user.usedTranslations { used[code] = [String: Any]() }
        SyncDoc.putCollection(&doc, "translationsUsed", used)

        var events: [String: Any] = [:]
        for (name, count) in user.eventCounts { events[name] = ["count": count] }
        SyncDoc.putCollection(&doc, "events", events)

        var milestones: [String: Any] = [:]
        for row in user.db.rows("SELECT id, earned_at, seen FROM milestones") {
            guard let id = row["id"] as? String else { continue }
            milestones[id] = [
                "earnedAt": ms(SyncJSON.double(row["earned_at"])),
                "seen": SyncJSON.int(row["seen"]) == 1
            ]
        }
        SyncDoc.putCollection(&doc, "milestones", milestones)

        var settings: [String: Any] = [:]
        for (k, v) in user.settings where k != "activeThreadId" && !isSecret(k) {
            settings[k] = ["value": v]
        }
        SyncDoc.putCollection(&doc, "settings", settings)

        var activeThread: [String: Any] = [:]
        if let id = user.activeThreadID, !id.isEmpty {
            activeThread["value"] = ["value": id]
        }
        SyncDoc.putCollection(&doc, "activeThreadId", activeThread)

        var memory: [String: Any] = [:]
        for (_, verse) in user.memoryVerses {
            var rec: [String: Any] = [
                "book": verse.book, "chapter": verse.chapter, "verse": verse.verse,
                "translation": verse.translation, "added": Int64(verse.added.rounded()),
                "due": verse.due, "intervalDays": verse.intervalDays,
                "reps": verse.reps, "lapses": verse.lapses
            ]
            if let end = verse.endVerse { rec["endVerse"] = end }
            if let last = verse.lastReviewed { rec["lastReviewed"] = last }
            memory[verse.key] = rec
        }
        SyncDoc.putCollection(&doc, "memoryVerses", memory)

        var reviewDays: [String: Any] = [:]
        for (day, reviewed) in user.memoryReviewDays {
            reviewDays[day] = ["reviewed": ms(reviewed)]
        }
        SyncDoc.putCollection(&doc, "memoryReviewDays", reviewDays)

        var log: [String: Any] = [:]
        for entry in user.readingLog {
            log["\(entry.date)-\(entry.book)-\(entry.chapter)"] = [
                "date": entry.date, "book": entry.book, "chapter": entry.chapter,
                "source": entry.source, "added": ms(entry.added)
            ]
        }
        SyncDoc.putCollection(&doc, "readingLog", log)

        var threads: [String: Any] = [:]
        for thread in user.threads {
            var stops: [Any] = []
            for stop in thread.stops {
                var s: [String: Any] = ["book": stop.book, "chapter": stop.chapter]
                if let v = stop.verse { s["verse"] = v }
                stops.append(s)
            }
            threads[thread.id] = [
                "id": thread.id, "title": thread.title, "stops": stops,
                "updatedAt": ms(thread.updatedAt)
            ]
        }
        SyncDoc.putCollection(&doc, "threads", threads)

        var sermons: [String: Any] = [:]
        for sermon in user.sermons {
            sermons[sermon.id] = encodeJSONObject(sermon)
        }
        SyncDoc.putCollection(&doc, "sermons", sermons)

        var sermonNotes: [String: Any] = [:]
        for note in user.sermonNotes {
            sermonNotes[note.id] = encodeJSONObject(note)
        }
        SyncDoc.putCollection(&doc, "sermonNotes", sermonNotes)

        var searchHistory: [String: Any] = [:]
        for row in user.db.rows("SELECT query FROM search_history") {
            if let q = row["query"] as? String, !q.isEmpty { searchHistory[q] = [String: Any]() }
        }
        SyncDoc.putCollection(&doc, "searchHistory", searchHistory)

        SyncDoc.putCollection(&doc, "extras", [:])
        return doc
    }

    // MARK: Apply

    private static func sql(_ user: UserStore, _ text: String, _ params: [Any?] = []) -> Bool {
        do {
            try user.db.run(text, params)
            return true
        } catch {
            return false
        }
    }

    static func apply(_ user: UserStore, doc: [String: Any]) -> Bool {
        guard doc["format"] as? String == SyncDoc.format else { return false }
        var ok = true
        do {
            try user.db.transaction {
                for table in [
                    "notes", "highlights", "bookmarks", "history", "settings", "plan_progress",
                    "activity_days", "search_history", "note_tags", "sermons", "sermon_notes",
                    "threads", "thread_stops", "milestones", "path_progress", "used_translations",
                    "events", "memory_verses", "memory_review_days", "reading_log"
                ] {
                    user.db.exec("DELETE FROM \(table)")
                }

                let notes = SyncDoc.collection(doc, "notes")
                for (rawKey, value) in notes {
                    guard let k = parseKey(rawKey), let rec = value as? [String: Any] else { continue }
                    let updated = seconds(rec["updated"])
                    let created = seconds(rec["created"]) > 0 ? seconds(rec["created"]) : updated
                    ok = sql(user, "INSERT OR REPLACE INTO notes(book,chapter,verse,body,created,updated) VALUES(?,?,?,?,?,?)",
                             [k.book, k.chapter, k.verse, rec["body"] as? String ?? "", created, updated]) && ok
                }

                for (rawKey, value) in SyncDoc.collection(doc, "highlights") {
                    guard let k = parseKey(rawKey), let rec = value as? [String: Any] else { continue }
                    ok = sql(user, "INSERT OR REPLACE INTO highlights(book,chapter,verse,color,created) VALUES(?,?,?,?,?)",
                             [k.book, k.chapter, k.verse, SyncJSON.int(rec["color"]), seconds(rec["updated"])]) && ok
                }

                for (rawKey, _) in SyncDoc.collection(doc, "bookmarks") {
                    guard let k = parseKey(rawKey) else { continue }
                    ok = sql(user, "INSERT OR REPLACE INTO bookmarks(book,chapter,verse,created) VALUES(?,?,?,?)",
                             [k.book, k.chapter, k.verse, 0.0]) && ok
                }

                for (rawKey, value) in SyncDoc.collection(doc, "noteTags") {
                    guard let k = parseKey(rawKey), let rec = value as? [String: Any] else { continue }
                    let tags = (rec["tags"] as? [Any] ?? []).compactMap { $0 as? String }
                    for tag in Set(tags).sorted() where !tag.isEmpty {
                        ok = sql(user, "INSERT OR IGNORE INTO note_tags(book,chapter,verse,tag) VALUES(?,?,?,?)",
                                 [k.book, k.chapter, k.verse, tag]) && ok
                    }
                }

                for (rawKey, value) in SyncDoc.collection(doc, "history") {
                    let p = rawKey.split(separator: "-")
                    guard p.count == 2, let b = Int(p[0]), let c = Int(p[1]), let rec = value as? [String: Any] else { continue }
                    ok = sql(user, "INSERT OR REPLACE INTO history(book,chapter,last_read,reads) VALUES(?,?,?,?)",
                             [b, c, seconds(rec["lastRead"]), max(SyncJSON.int(rec["reads"], default: 1), 1)]) && ok
                }

                for (day, value) in SyncDoc.collection(doc, "activityDays") {
                    guard let rec = value as? [String: Any] else { continue }
                    ok = sql(user, "INSERT OR REPLACE INTO activity_days(day,last) VALUES(?,?)",
                             [day, seconds(rec["last"])]) && ok
                }

                for (rawKey, value) in SyncDoc.collection(doc, "planDays") {
                    guard let rec = value as? [String: Any] else { continue }
                    let colon = rawKey.lastIndex(of: ":")
                    guard let colon else { continue }
                    let plan = String(rawKey[..<colon])
                    guard let day = Int(rawKey[rawKey.index(after: colon)...]) else { continue }
                    ok = sql(user, "INSERT OR REPLACE INTO plan_progress(plan,day,completed) VALUES(?,?,?)",
                             [plan, day, seconds(rec["completed"])]) && ok
                }

                for (rawKey, _) in SyncDoc.collection(doc, "pathProgress") {
                    let colon = rawKey.lastIndex(of: ":")
                    guard let colon else { continue }
                    let path = String(rawKey[..<colon])
                    guard let stop = Int(rawKey[rawKey.index(after: colon)...]) else { continue }
                    ok = sql(user, "INSERT OR REPLACE INTO path_progress(path,stop,completed) VALUES(?,?,?)",
                             [path, stop, Date().timeIntervalSince1970]) && ok
                }

                for (code, _) in SyncDoc.collection(doc, "translationsUsed") {
                    ok = sql(user, "INSERT OR REPLACE INTO used_translations(code,used) VALUES(?,?)",
                             [code, Date().timeIntervalSince1970]) && ok
                }

                for (name, value) in SyncDoc.collection(doc, "events") {
                    let count = (value as? [String: Any]).map { SyncJSON.int($0["count"]) } ?? 0
                    ok = sql(user, "INSERT OR REPLACE INTO events(name,count) VALUES(?,?)", [name, count]) && ok
                }

                for (id, value) in SyncDoc.collection(doc, "milestones") {
                    guard let rec = value as? [String: Any] else { continue }
                    ok = sql(user, "INSERT OR REPLACE INTO milestones(id,earned_at,seen) VALUES(?,?,?)",
                             [id, seconds(rec["earnedAt"]), SyncJSON.bool(rec["seen"]) ? 1 : 0]) && ok
                }

                var activeThreadId: String?
                for (key, value) in SyncDoc.collection(doc, "settings") {
                    guard let rec = value as? [String: Any] else { continue }
                    ok = sql(user, "INSERT OR REPLACE INTO settings(key,value) VALUES(?,?)",
                             [key, rec["value"] as? String ?? ""]) && ok
                }
                if let rec = SyncDoc.collection(doc, "activeThreadId")["value"] as? [String: Any],
                   let id = rec["value"] as? String, !id.isEmpty {
                    activeThreadId = id
                    ok = sql(user, "INSERT OR REPLACE INTO settings(key,value) VALUES(?,?)", ["activeThreadId", id]) && ok
                }

                for (rawKey, value) in SyncDoc.collection(doc, "memoryVerses") {
                    guard let rec = value as? [String: Any] else { continue }
                    let book = SyncJSON.int(rec["book"])
                    let chapter = SyncJSON.int(rec["chapter"])
                    let verse = SyncJSON.int(rec["verse"])
                    let end: Any = SyncJSON.int(rec["endVerse"], default: 0) > 0 ? SyncJSON.int(rec["endVerse"]) : NSNull()
                    let last: Any = rec["lastReviewed"] as? String ?? NSNull()
                    ok = sql(user, """
                        INSERT OR REPLACE INTO memory_verses(key,book,chapter,verse,end_verse,translation,added,due,interval_days,reps,lapses,last_reviewed)
                        VALUES(?,?,?,?,?,?,?,?,?,?,?,?)
                        """, [
                        rawKey, book, chapter, verse, end, rec["translation"] as? String ?? "BSB",
                        SyncJSON.double(rec["added"]), rec["due"] as? String ?? DayKey.today(),
                        SyncJSON.int(rec["intervalDays"]), SyncJSON.int(rec["reps"]),
                        SyncJSON.int(rec["lapses"]), last
                    ]) && ok
                }

                for (day, value) in SyncDoc.collection(doc, "memoryReviewDays") {
                    guard let rec = value as? [String: Any] else { continue }
                    ok = sql(user, "INSERT OR REPLACE INTO memory_review_days(day,reviewed) VALUES(?,?)",
                             [day, seconds(rec["reviewed"])]) && ok
                }

                for (_, value) in SyncDoc.collection(doc, "readingLog") {
                    guard let rec = value as? [String: Any] else { continue }
                    ok = sql(user, "INSERT OR REPLACE INTO reading_log(date,book,chapter,source,added) VALUES(?,?,?,?,?)", [
                        rec["date"] as? String ?? "", SyncJSON.int(rec["book"]), SyncJSON.int(rec["chapter"]),
                        rec["source"] as? String ?? "manual", seconds(rec["added"])
                    ]) && ok
                }

                for (id, value) in SyncDoc.collection(doc, "threads") {
                    guard let rec = value as? [String: Any] else { continue }
                    let title = rec["title"] as? String ?? "Thread"
                    ok = sql(user, "INSERT OR REPLACE INTO threads(id,title,updated) VALUES(?,?,?)",
                             [id, title, seconds(rec["updatedAt"])]) && ok
                    if let stops = rec["stops"] as? [Any] {
                        for (index, stopValue) in stops.enumerated() {
                            guard let s = stopValue as? [String: Any] else { continue }
                            let v = SyncJSON.int(s["verse"], default: 0)
                            ok = sql(user, "INSERT OR REPLACE INTO thread_stops(thread_id,position,book,chapter,verse) VALUES(?,?,?,?,?)",
                                     [id, index, SyncJSON.int(s["book"]), SyncJSON.int(s["chapter"]), v > 0 ? v : NSNull()]) && ok
                        }
                    }
                }

                for (_, value) in SyncDoc.collection(doc, "sermons") {
                    guard let rec = value as? [String: Any], let id = rec["id"] as? String else { continue }
                    let points = rec["points"] as? [Any] ?? []
                    let pointsText = jsonString(points)
                    ok = sql(user, """
                        INSERT OR REPLACE INTO sermons(id,title,series,date_iso,template,reference,big_idea,introduction,points,illustration,application,conclusion,prayer,notes,status,updated,context,observation,interpretation,fallen_condition,christ_connection,audience,response)
                        VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                        """, [
                        id, rec["title"] as? String ?? "", rec["series"] as? String ?? "",
                        rec["dateISO"] as? String ?? "", rec["template"] as? String ?? "expository",
                        rec["reference"] as? String ?? "", rec["bigIdea"] as? String ?? "",
                        rec["introduction"] as? String ?? "", pointsText,
                        rec["illustration"] as? String ?? "", rec["application"] as? String ?? "",
                        rec["conclusion"] as? String ?? "", rec["prayer"] as? String ?? "",
                        rec["notes"] as? String ?? "", rec["status"] as? String ?? "draft",
                        SyncJSON.double(rec["updated"]), rec["context"] as? String ?? "",
                        rec["observation"] as? String ?? "", rec["interpretation"] as? String ?? "",
                        rec["fallenCondition"] as? String ?? "", rec["christConnection"] as? String ?? "",
                        rec["audience"] as? String ?? "", rec["response"] as? String ?? ""
                    ]) && ok
                }

                for (_, value) in SyncDoc.collection(doc, "sermonNotes") {
                    guard let rec = value as? [String: Any], let id = rec["id"] as? String else { continue }
                    let entries = rec["entries"] as? [Any] ?? []
                    let photos = rec["photos"] as? [Any] ?? []
                    ok = sql(user, "INSERT OR REPLACE INTO sermon_notes(id,title,series,preacher,church,date_iso,entries,photos,updated) VALUES(?,?,?,?,?,?,?,?,?)", [
                        id, rec["title"] as? String ?? "", rec["series"] as? String ?? "",
                        rec["preacher"] as? String ?? "", rec["church"] as? String ?? "",
                        rec["dateISO"] as? String ?? "", jsonString(entries), jsonString(photos),
                        SyncJSON.double(rec["updated"])
                    ]) && ok
                }

                for (query, value) in SyncDoc.collection(doc, "searchHistory") {
                    guard let rec = value as? [String: Any] else { continue }
                    ok = sql(user, "INSERT OR REPLACE INTO search_history(query,last_used) VALUES(?,?)",
                             [query, seconds(rec["lastUsed"])]) && ok
                }
            }
        } catch {
            return false
        }
        if !ok { return false }
        user.loadAll()
        user.reloadSermons()
        user.reloadSermonNotes()
        user.loadThreads()
        user.onChange?()
        return true
    }
}

/// SyncBackend backed by the macOS UserStore. Reads and writes hop to the main
/// thread because UserStore publishes SwiftUI state.
final class MacSyncBackend: SyncBackendProtocol {
    private let user: UserStore
    init(user: UserStore) { self.user = user }

    private func onMain<T>(_ fallback: T, _ block: @escaping () -> T) -> T {
        if Thread.isMainThread { return block() }
        var result = fallback
        let sem = DispatchSemaphore(value: 0)
        DispatchQueue.main.async {
            result = block()
            sem.signal()
        }
        sem.wait()
        return result
    }

    func currentDoc() -> [String: Any] {
        onMain(SyncDoc.empty()) { SyncMacBridge.export(self.user) }
    }

    func applyDoc(_ doc: [String: Any]) -> Bool {
        onMain(false) { SyncMacBridge.apply(self.user, doc: doc) }
    }

    func defaultDeviceName() -> String { Host.current().localizedName ?? "Mac" }
}
