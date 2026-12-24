import Foundation

/// One entry captured during a service: free text, optionally tagged with a kind.
struct SermonNoteEntry: Identifiable, Hashable, Codable {
    var id: String = UUID().uuidString
    var kind: String = SermonNotes.kindNote
    var text: String = ""
    var created: Double = 0
}

/// A during-service sermon note. Distinct from the sermon preparation desk:
/// live capture (free text, verse chips, main points, to-dos, questions,
/// prayers, optional local photos). Stored in `user.db` under `sermon_notes`;
/// the same JSON shape as Android/desktop's `sermonNotes` entries.
struct SermonNote: Identifiable, Hashable, Codable {
    var id: String = UUID().uuidString
    var title: String = ""
    var series: String = ""
    var preacher: String = ""
    var church: String = ""
    var dateISO: String = ""
    var entries: [SermonNoteEntry] = []
    var photos: [String] = []
    var updated: Double = 0
}

/// A Bible reference shown as a chip inside a sermon note entry.
struct SermonVerseRef: Hashable {
    var book: Int
    var chapter: Int
    var verse: Int? = nil
    var endVerse: Int? = nil
}

/// One parsed piece of an entry: plain text or a verse chip (UTF-16 offsets).
struct SermonVerseChip: Equatable {
    var reference: SermonVerseRef
    var label: String
    var start: Int
    var end: Int
}

enum SermonSegment: Equatable {
    case text(String)
    case chip(SermonVerseChip)
}

/// Notes captured on one service date, newest date first.
struct SermonNoteDateGroup: Identifiable, Equatable {
    var date: String
    var notes: [SermonNote]
    var id: String { date }
}

/// Why typed text that looks like a reference did not become a chip.
enum SermonReferenceIssue: Equatable {
    case badChapter, missingVerse, badRange
}

/// Pure sermon-notes model and helpers, matching the Android/desktop
/// `SermonNotes.kt` semantics. Reference parsing reuses `ReferenceParser`.
enum SermonNotes {
    static let kindNote = "note"
    static let kindPoint = "point"
    static let kindTodo = "todo"
    static let kindQuestion = "question"
    static let kindPrayer = "prayer"

    static let kinds = [kindNote, kindPoint, kindTodo, kindQuestion, kindPrayer]

    /// Longest verse range a single chip may cover.
    static let maxRangeVerses = 50

    static func normalizeKind(_ raw: String?) -> String {
        let clean = (raw ?? "").trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        return kinds.contains(clean) ? clean : kindNote
    }

    // Typed prefix shortcuts: "* " main point, "[ ] " to-do, "? " question, "! " prayer.
    private static let prefixes: [(kind: String, prefix: String)] = [
        (kindPoint, "* "),
        (kindTodo, "[ ] "),
        (kindTodo, "[] "),
        (kindTodo, "- [ ] "),
        (kindQuestion, "? "),
        (kindPrayer, "! ")
    ]

    /// Splits a typed prefix shortcut from `raw`; nil kind means no prefix.
    static func parsePrefix(_ raw: String) -> (kind: String?, text: String) {
        let trimmedStart = raw.drop(while: { $0.isWhitespace })
        for entry in prefixes {
            let p = entry.prefix
            if trimmedStart.lowercased().hasPrefix(p) {
                return (entry.kind, String(trimmedStart.dropFirst(p.count)))
            }
        }
        return (nil, raw)
    }

    /// Appends an entry, applying a prefix shortcut when present. Blank text is ignored.
    static func addEntry(_ note: SermonNote, kind: String, raw: String, now: Double = Date().timeIntervalSince1970) -> SermonNote {
        let (prefixKind, body) = parsePrefix(raw)
        let text = body.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !text.isEmpty else { return note }
        let entry = SermonNoteEntry(
            id: UUID().uuidString,
            kind: prefixKind ?? normalizeKind(kind),
            text: text,
            created: max(0, now)
        )
        var next = note
        next.entries.append(entry)
        return next
    }

    static func removeEntry(_ note: SermonNote, entryId: String) -> SermonNote {
        var next = note
        next.entries.removeAll { $0.id == entryId }
        return next
    }

    static func updateEntry(_ note: SermonNote, entryId: String, text: String) -> SermonNote {
        var next = note
        for index in next.entries.indices where next.entries[index].id == entryId {
            next.entries[index].text = text
        }
        return next
    }

    static func setEntryKind(_ note: SermonNote, entryId: String, kind: String) -> SermonNote {
        let clean = normalizeKind(kind)
        var next = note
        for index in next.entries.indices where next.entries[index].id == entryId {
            next.entries[index].kind = clean
        }
        return next
    }

    static func addPhoto(_ note: SermonNote, path: String) -> SermonNote {
        let clean = path.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !clean.isEmpty, !note.photos.contains(clean) else { return note }
        var next = note
        next.photos.append(clean)
        return next
    }

    static func removePhoto(_ note: SermonNote, path: String) -> SermonNote {
        var next = note
        next.photos.removeAll { $0 == path }
        return next
    }

    /// True when `draft` differs from `stored` and should be written (ignores `updated`).
    static func needsSave(_ draft: SermonNote, stored: SermonNote?) -> Bool {
        guard let stored else { return true }
        var a = draft
        var b = stored
        a.updated = 0
        b.updated = 0
        return a != b
    }

    // MARK: - Reference scanning and chips

    private static let anchorRegex = try? NSRegularExpression(
        pattern: #"(\d{1,3})(?:\s*[:.]\s*(\d{1,3})(?:\s*[-–—]\s*(\d{1,3}))?)?"#
    )
    private static let tokenRegex = try? NSRegularExpression(pattern: #"[A-Za-z0-9.]+"#)

    // Short lowercase aliases that double as ordinary English words ("I am 6").
    private static let ambiguousLowercase: Set<String> = [
        "am", "is", "de", "la", "na", "ob", "ho", "jo", "da", "ro", "ga", "ep", "le", "ex"
    ]

    /// Display label for a chip: "John 3:16", "John 3:16–18" or "Psalms 23".
    static func refLabel(_ reference: SermonVerseRef) -> String {
        let name = DemoBooks.book(reference.book)?.name ?? "Book \(reference.book)"
        guard let verse = reference.verse else { return "\(name) \(reference.chapter)" }
        if let end = reference.endVerse, end != verse {
            return "\(name) \(reference.chapter):\(verse)–\(end)"
        }
        return "\(name) \(reference.chapter):\(verse)"
    }

    static func splitSegments(_ text: String, hasVerse: ((Int, Int, Int) -> Bool)? = nil) -> [SermonSegment] {
        if text.isEmpty { return [] }
        guard let regex = anchorRegex else { return [.text(text)] }
        let ns = text as NSString
        let full = NSRange(location: 0, length: ns.length)
        var segments: [SermonSegment] = []
        var cursor = 0
        for match in regex.matches(in: text, range: full) {
            let anchorStart = match.range.location
            let anchorEnd = match.range.location + match.range.length
            if anchorStart < cursor { continue }
            if !boundaryBefore(text, anchorStart) { continue }
            if !boundaryAfter(text, anchorEnd) { continue }
            let chapterRaw = groupValue(match, 1, ns)
            let verseRaw = groupValue(match, 2, ns)
            let endRaw = groupValue(match, 3, ns)
            guard let chip = resolveChip(
                text: text, anchorStart: anchorStart, anchorEnd: anchorEnd,
                chapterRaw: chapterRaw, verseRaw: verseRaw, endRaw: endRaw,
                hasVerse: hasVerse
            ) else { continue }
            if chip.start > cursor {
                segments.append(.text(ns.substring(with: NSRange(location: cursor, length: chip.start - cursor))))
            }
            segments.append(.chip(chip))
            cursor = chip.end
        }
        if cursor < ns.length {
            segments.append(.text(ns.substring(with: NSRange(location: cursor, length: ns.length - cursor))))
        }
        return segments
    }

    /// Every verse chip in `text`, in order.
    static func chips(_ text: String, hasVerse: ((Int, Int, Int) -> Bool)? = nil) -> [SermonVerseChip] {
        splitSegments(text, hasVerse: hasVerse).compactMap { segment in
            if case .chip(let chip) = segment { return chip }
            return nil
        }
    }

    /// Rewrites recognized references into their canonical label ("john 3:16-18" -> "John 3:16–18").
    static func normalizeReferences(_ text: String, hasVerse: ((Int, Int, Int) -> Bool)? = nil) -> String {
        splitSegments(text, hasVerse: hasVerse).map { segment in
            switch segment {
            case .text(let value): return value
            case .chip(let chip): return chip.label
            }
        }.joined()
    }

    private static func groupValue(_ match: NSTextCheckingResult, _ index: Int, _ ns: NSString) -> String {
        guard index < match.numberOfRanges else { return "" }
        let range = match.range(at: index)
        guard range.location != NSNotFound, range.length > 0 else { return "" }
        return ns.substring(with: range)
    }

    private static func boundaryBefore(_ text: String, _ start: Int) -> Bool {
        if start <= 0 { return true }
        let ns = text as NSString
        let prev = ns.substring(with: NSRange(location: start - 1, length: 1))
        return prev.rangeOfCharacter(from: .alphanumerics) == nil
    }

    private static func boundaryAfter(_ text: String, _ end: Int) -> Bool {
        let ns = text as NSString
        if end >= ns.length { return true }
        let next = ns.substring(with: NSRange(location: end, length: 1))
        if next.rangeOfCharacter(from: .alphanumerics) != nil { return false }
        if next == ":" || next == "." { return false }
        let rest = ns.substring(with: NSRange(location: end, length: ns.length - end))
        if rest.range(of: #"^\s*[-–—]\s*\d"#, options: .regularExpression) != nil { return false }
        if rest.range(of: #"^\s*[:.]\s*\d"#, options: .regularExpression) != nil { return false }
        return true
    }

    private static func resolveChip(
        text: String,
        anchorStart: Int,
        anchorEnd: Int,
        chapterRaw: String,
        verseRaw: String,
        endRaw: String,
        hasVerse: ((Int, Int, Int) -> Bool)?
    ) -> SermonVerseChip? {
        let ns = text as NSString
        let prefix = ns.substring(with: NSRange(location: 0, length: anchorStart))
        guard let tokenRegex = SermonNotes.tokenRegex else { return nil }
        let matches = tokenRegex.matches(in: prefix, range: NSRange(location: 0, length: (prefix as NSString).length))
        let tokens = Array(matches.suffix(5))
        guard !tokens.isEmpty else { return nil }
        guard let chapter = Int(chapterRaw), chapter >= 1 else { return nil }
        let verse: Int?
        if verseRaw.isEmpty {
            verse = nil
        } else if let value = Int(verseRaw), value >= 1 {
            verse = value
        } else {
            return nil
        }
        let endVerseRaw: Int?
        if endRaw.isEmpty {
            endVerseRaw = nil
        } else if let value = Int(endRaw), value >= 1 {
            endVerseRaw = value
        } else {
            return nil
        }

        for k in stride(from: tokens.count, through: 1, by: -1) {
            let token = tokens[tokens.count - k]
            let candidateStart = token.range.location
            let rawBookToken = ns.substring(
                with: NSRange(location: candidateStart, length: anchorStart - candidateStart)
            ).trimmingCharacters(in: .whitespacesAndNewlines)
            if verse == nil && rawBookToken == rawBookToken.lowercased() &&
                ambiguousLowercase.contains(rawBookToken.lowercased().replacingOccurrences(of: ".", with: "")) {
                continue
            }
            let parseInput = rawBookToken + " " + chapterRaw + (verseRaw.isEmpty ? "" : ":" + verseRaw)
            guard let parsed = ReferenceParser.parse(parseInput) else { continue }
            var resolvedChapter = chapter
            var resolvedVerse: Int? = verse
            if verse == nil, let parsedVerse = parsed.verse, parsed.chapter == 1, parsedVerse == chapter {
                // Single-chapter book cited as "Jude 3" / "2 John 5".
                resolvedChapter = 1
                resolvedVerse = chapter
            }
            let bookChapters = DemoBooks.book(parsed.book)?.chapters ?? 0
            if bookChapters > 0 && resolvedChapter > bookChapters { continue }
            let endVerse: Int? = (resolvedVerse != nil && endVerseRaw != nil) ? endVerseRaw : nil
            if let start = resolvedVerse, let end = endVerse {
                if end < start { continue }
                if end - start + 1 > maxRangeVerses { continue }
            }
            if let hasVerse, let start = resolvedVerse {
                let last = endVerse ?? start
                var allExist = true
                for number in start...last where !hasVerse(parsed.book, resolvedChapter, number) {
                    allExist = false
                    break
                }
                if !allExist { continue }
            }
            let reference = SermonVerseRef(
                book: parsed.book, chapter: resolvedChapter, verse: resolvedVerse, endVerse: endVerse
            )
            return SermonVerseChip(
                reference: reference,
                label: refLabel(reference),
                start: candidateStart,
                end: anchorEnd
            )
        }
        return nil
    }

    /// Inline feedback for the composer: non-nil when `input` ends with text
    /// that looks like a Bible reference but is not a valid chip.
    static func referenceHint(_ input: String, hasVerse: ((Int, Int, Int) -> Bool)? = nil) -> SermonReferenceIssue? {
        let text = input.replacingOccurrences(of: #"\s+$"#, with: "", options: .regularExpression)
        if text.isEmpty { return nil }
        guard let regex = anchorRegex else { return nil }
        let ns = text as NSString
        let full = NSRange(location: 0, length: ns.length)
        guard let match = regex.matches(in: text, range: full).last else { return nil }
        let anchorStart = match.range.location
        let anchorEnd = match.range.location + match.range.length
        let trailing = ns.substring(with: NSRange(location: anchorEnd, length: ns.length - anchorEnd))
        if trailing.rangeOfCharacter(from: .alphanumerics) != nil { return nil }
        if !boundaryBefore(text, anchorStart) { return nil }
        if anchorEnd < ns.length && ns.substring(with: NSRange(location: anchorEnd, length: 1)) == ":" {
            return nil
        }
        let chapterRaw = groupValue(match, 1, ns)
        let verseRaw = groupValue(match, 2, ns)
        let endRaw = groupValue(match, 3, ns)
        guard let chapter = Int(chapterRaw) else { return nil }
        let verse = Int(verseRaw)
        let endVerse = Int(endRaw)
        let last: Int? = (verse != nil && endVerse != nil) ? endVerse : verse
        if let last, last < (verse ?? 1) { return .badRange }
        if let verse, let last, last - verse + 1 > maxRangeVerses { return .badRange }

        let prefix = ns.substring(with: NSRange(location: 0, length: anchorStart))
        guard let tokenRegex = SermonNotes.tokenRegex else { return nil }
        let matches = tokenRegex.matches(in: prefix, range: NSRange(location: 0, length: (prefix as NSString).length))
        let tokens = Array(matches.suffix(5))
        guard !tokens.isEmpty else { return nil }
        var resolvedBook: Int?
        for k in stride(from: tokens.count, through: 1, by: -1) {
            let token = tokens[tokens.count - k]
            let original = ns.substring(
                with: NSRange(location: token.range.location, length: anchorStart - token.range.location)
            ).trimmingCharacters(in: .whitespacesAndNewlines)
            let raw = original.lowercased().replacingOccurrences(of: ".", with: "")
                .replacingOccurrences(of: #"\s+"#, with: " ", options: .regularExpression)
            if raw.isEmpty { continue }
            if verse == nil && original == original.lowercased() && ambiguousLowercase.contains(raw) { continue }
            if let id = ReferenceParser.bookId(forRawBook: raw) {
                resolvedBook = id
                break
            }
        }
        guard let resolvedBook else { return nil }
        let maxChapter = DemoBooks.book(resolvedBook)?.chapters ?? 0
        var chapterValue = chapter
        var verseValue = verse
        if verse == nil && maxChapter == 1 && chapter > 1 {
            chapterValue = 1
            verseValue = chapter
        }
        if maxChapter > 0 && chapterValue > maxChapter { return .badChapter }
        if chapterValue < 1 { return .badChapter }
        if let start = verseValue, let end = endVerse, end < start { return .badRange }
        if let start = verseValue, let hasVerse {
            let stop = endVerse ?? start
            for number in start...stop where !hasVerse(resolvedBook, chapterValue, number) {
                return .missingVerse
            }
        }
        return nil
    }

    /// Replaces the chip at `[start, end)` (UTF-16 offsets) with a range ending
    /// at `newEndVerse` (same chapter; nil or the start verse collapses to one
    /// verse). Returns nil when the new range is invalid.
    static func setChipRange(
        _ text: String,
        start: Int,
        end: Int,
        reference: SermonVerseRef,
        newEndVerse: Int?,
        hasVerse: ((Int, Int, Int) -> Bool)? = nil
    ) -> String? {
        let ns = text as NSString
        guard start >= 0, end <= ns.length, start < end else { return nil }
        guard let verse = reference.verse else { return nil }
        if start > 0 && !boundaryBefore(text, start) { return nil }
        let chapter = reference.chapter
        let bookChapters = DemoBooks.book(reference.book)?.chapters ?? 0
        if bookChapters > 0 && chapter > bookChapters { return nil }
        let target: Int? = (newEndVerse != nil && newEndVerse != verse) ? newEndVerse : nil
        if let target {
            if target < verse { return nil }
            if target - verse + 1 > maxRangeVerses { return nil }
        }
        if let hasVerse {
            let stop = target ?? verse
            for number in verse...stop where !hasVerse(reference.book, chapter, number) {
                return nil
            }
        }
        let updated = SermonVerseRef(book: reference.book, chapter: chapter, verse: verse, endVerse: target)
        return ns.replacingCharacters(
            in: NSRange(location: start, length: end - start),
            with: refLabel(updated)
        )
    }

    /// Distinct chips referenced anywhere in `note`, in first-seen order.
    static func referencedVerses(
        _ note: SermonNote,
        hasVerse: ((Int, Int, Int) -> Bool)? = nil
    ) -> [(reference: SermonVerseRef, label: String)] {
        var seen = Set<SermonVerseRef>()
        var out: [(reference: SermonVerseRef, label: String)] = []
        for entry in note.entries {
            for chip in chips(entry.text, hasVerse: hasVerse) where !seen.contains(chip.reference) {
                seen.insert(chip.reference)
                out.append((chip.reference, chip.label))
            }
        }
        return out
    }

    /// Which sermon notes mention each verse, keyed "book-chapter-verse".
    static func backlinks(_ notes: [SermonNote]) -> [String: [String]] {
        var out: [String: [String]] = [:]
        for note in notes {
            let title = note.title.trimmingCharacters(in: .whitespacesAndNewlines)
            let name = title.isEmpty ? "Sermon note" : title
            for (reference, _) in referencedVerses(note) {
                guard let start = reference.verse else { continue }
                let end = reference.endVerse ?? start
                guard end >= start, end - start + 1 <= maxRangeVerses else { continue }
                for verse in start...end {
                    let key = "\(reference.book)-\(reference.chapter)-\(verse)"
                    var list = out[key] ?? []
                    if !list.contains(name) { list.append(name) }
                    out[key] = list
                }
            }
        }
        return out
    }

    /// Notes grouped by service date (newest date first), each newest edit first.
    static func groupByDate(_ notes: [SermonNote]) -> [SermonNoteDateGroup] {
        let sorted = notes.sorted { a, b in
            if a.dateISO != b.dateISO { return a.dateISO > b.dateISO }
            return a.updated > b.updated
        }
        var groups: [SermonNoteDateGroup] = []
        for note in sorted {
            if let index = groups.firstIndex(where: { $0.date == note.dateISO }) {
                groups[index].notes.append(note)
            } else {
                groups.append(SermonNoteDateGroup(date: note.dateISO, notes: [note]))
            }
        }
        return groups
    }

    /// Distinct non-blank values for one tag field ("series", "preacher" or "church").
    static func tagValues(_ notes: [SermonNote], field: String) -> [String] {
        var seen = Set<String>()
        for note in notes {
            let value = tagValue(note, field: field)
            if !value.isEmpty { seen.insert(value) }
        }
        return seen.sorted { $0.localizedCaseInsensitiveCompare($1) == .orderedAscending }
    }

    /// True when `note` carries `value` in the given tag `field`.
    static func hasTag(_ note: SermonNote, field: String, value: String) -> Bool {
        tagValue(note, field: field).caseInsensitiveCompare(value.trimmingCharacters(in: .whitespacesAndNewlines)) == .orderedSame
    }

    private static func tagValue(_ note: SermonNote, field: String) -> String {
        let raw: String
        switch field {
        case "series": raw = note.series
        case "preacher": raw = note.preacher
        case "church": raw = note.church
        default: raw = ""
        }
        return raw.trimmingCharacters(in: .whitespacesAndNewlines)
    }

    // MARK: - JSON (shared shape with Android/desktop `sermonNotes`)

    static func toDictionary(_ note: SermonNote) -> [String: Any] {
        [
            "id": note.id,
            "title": note.title,
            "series": note.series,
            "preacher": note.preacher,
            "church": note.church,
            "dateISO": note.dateISO,
            "entries": note.entries.map { entry -> [String: Any] in
                ["id": entry.id, "kind": entry.kind, "text": entry.text, "created": entry.created]
            },
            "photos": note.photos,
            "updated": note.updated
        ]
    }

    static func fromDictionary(_ dict: [String: Any]) -> SermonNote? {
        guard let id = dict["id"] as? String, !id.isEmpty else { return nil }
        var entries: [SermonNoteEntry] = []
        if let rawEntries = dict["entries"] as? [[String: Any]] {
            for raw in rawEntries {
                let text = raw["text"] as? String ?? ""
                if text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty { continue }
                let rawId = (raw["id"] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
                entries.append(SermonNoteEntry(
                    id: rawId.isEmpty ? UUID().uuidString : rawId,
                    kind: normalizeKind(raw["kind"] as? String),
                    text: text,
                    created: doubleValue(raw["created"])
                ))
            }
        }
        var photos: [String] = []
        if let rawPhotos = dict["photos"] as? [String] {
            for item in rawPhotos {
                let path = item.trimmingCharacters(in: .whitespacesAndNewlines)
                if !path.isEmpty && !photos.contains(path) { photos.append(path) }
            }
        } else if let rawPhotos = dict["photos"] as? [Any] {
            for item in rawPhotos {
                let path = (item as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
                if !path.isEmpty && !photos.contains(path) { photos.append(path) }
            }
        }
        var note = SermonNote(id: id)
        note.title = dict["title"] as? String ?? ""
        note.series = dict["series"] as? String ?? ""
        note.preacher = dict["preacher"] as? String ?? ""
        note.church = dict["church"] as? String ?? ""
        note.dateISO = dict["dateISO"] as? String ?? ""
        note.entries = entries
        note.photos = photos
        let updated = doubleValue(dict["updated"])
        note.updated = updated.isFinite && updated >= 0 ? updated : 0
        return note
    }

    private static func doubleValue(_ any: Any?) -> Double {
        if let number = any as? NSNumber { return number.doubleValue }
        if let value = any as? Double { return value }
        if let value = any as? Int { return Double(value) }
        return 0
    }

    static func encodeEntries(_ entries: [SermonNoteEntry]) -> String {
        let raw = entries.map { entry -> [String: Any] in
            ["id": entry.id, "kind": entry.kind, "text": entry.text, "created": entry.created]
        }
        guard let data = try? JSONSerialization.data(withJSONObject: raw, options: []),
              let text = String(data: data, encoding: .utf8) else { return "[]" }
        return text
    }

    static func decodeEntries(_ raw: String?) -> [SermonNoteEntry] {
        guard let raw, let data = raw.data(using: .utf8),
              let object = try? JSONSerialization.jsonObject(with: data),
              let array = object as? [[String: Any]] else { return [] }
        return array.compactMap { item in
            let text = item["text"] as? String ?? ""
            if text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty { return nil }
            let rawId = (item["id"] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
            return SermonNoteEntry(
                id: rawId.isEmpty ? UUID().uuidString : rawId,
                kind: normalizeKind(item["kind"] as? String),
                text: text,
                created: doubleValue(item["created"])
            )
        }
    }

    static func encodePhotos(_ photos: [String]) -> String {
        guard let data = try? JSONSerialization.data(withJSONObject: photos, options: []),
              let text = String(data: data, encoding: .utf8) else { return "[]" }
        return text
    }

    static func decodePhotos(_ raw: String?) -> [String] {
        guard let raw, let data = raw.data(using: .utf8),
              let object = try? JSONSerialization.jsonObject(with: data),
              let array = object as? [Any] else { return [] }
        var out: [String] = []
        for item in array {
            let path = (item as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
            if !path.isEmpty && !out.contains(path) { out.append(path) }
        }
        return out
    }

    /// Pretty-printed JSON for a single note (export/share).
    static func exportJson(_ note: SermonNote) -> String {
        guard let data = try? JSONSerialization.data(
            withJSONObject: toDictionary(note),
            options: [.prettyPrinted, .sortedKeys]
        ), let text = String(data: data, encoding: .utf8) else { return "{}" }
        return text
    }

    // MARK: - Markdown export

    private static func escapeHeadline(_ raw: String) -> String {
        let single = singleLine(raw)
        var out = ""
        for ch in single {
            if "\\`*_{}[]<>#".contains(ch) { out.append("\\") }
            out.append(ch)
        }
        return out
    }

    private static func singleLine(_ raw: String) -> String {
        raw.replacingOccurrences(of: #"[\r\n\t]+"#, with: " ", options: .regularExpression)
            .trimmingCharacters(in: .whitespacesAndNewlines)
    }

    /// Deterministic Markdown export, matching the Android/desktop format.
    static func markdown(_ note: SermonNote) -> String {
        var out = ""
        let title = escapeHeadline(note.title)
        out += "# \(title.isEmpty ? "Untitled sermon note" : title)\n\n"
        let series = escapeHeadline(note.series)
        if !series.isEmpty { out += "*\(series)*\n\n" }
        let preacher = escapeHeadline(note.preacher)
        let church = escapeHeadline(note.church)
        if !preacher.isEmpty || !church.isEmpty {
            out += "**\(preacher.isEmpty ? "—" : preacher)"
            if !church.isEmpty { out += " · \(church)" }
            out += "**\n\n"
        }
        let date = escapeHeadline(note.dateISO)
        if !date.isEmpty { out += "**Date:** \(date)\n\n" }

        func entriesOf(_ kind: String) -> [SermonNoteEntry] {
            note.entries.filter {
                normalizeKind($0.kind) == kind &&
                !$0.text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
            }
        }

        let points = entriesOf(kindPoint)
        if !points.isEmpty {
            out += "## Main points\n\n"
            for (index, entry) in points.enumerated() {
                out += "\(index + 1). \(singleLine(entry.text))\n"
            }
            out += "\n"
        }
        let notes = entriesOf(kindNote)
        if !notes.isEmpty {
            out += "## Notes\n\n"
            for entry in notes {
                out += normalizeReferences(entry.text).trimmingCharacters(in: .whitespacesAndNewlines) + "\n\n"
            }
        }
        let todos = entriesOf(kindTodo)
        if !todos.isEmpty {
            out += "## To-dos\n\n"
            for entry in todos { out += "- [ ] \(singleLine(entry.text))\n" }
            out += "\n"
        }
        let questions = entriesOf(kindQuestion)
        if !questions.isEmpty {
            out += "## Questions\n\n"
            for entry in questions { out += "- \(singleLine(entry.text))\n" }
            out += "\n"
        }
        let prayers = entriesOf(kindPrayer)
        if !prayers.isEmpty {
            out += "## Prayers\n\n"
            for entry in prayers { out += "- \(singleLine(entry.text))\n" }
            out += "\n"
        }
        let photos = note.photos.filter { !$0.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty }
        if !photos.isEmpty {
            out += "## Photos\n\n"
            for path in photos { out += "- \(singleLine(path))\n" }
            out += "\n"
        }
        return out.trimmingCharacters(in: .whitespacesAndNewlines) + "\n"
    }
}

/// Local photo copies for sermon notes, stored under Application Support in
/// `sermon-photos/`. Removing a photo only deletes copies owned by Emmaus.
enum SermonPhotoStore {
    private static let imageExtensions: Set<String> = ["jpg", "jpeg", "png", "webp", "gif", "bmp"]

    static var directory: URL {
        AppPaths.supportDirectory.appendingPathComponent("sermon-photos", isDirectory: true)
    }

    /// Copies a picked image into the photo folder and returns its stored path.
    static func importPhoto(from source: URL, into dir: URL = SermonPhotoStore.directory, now: Double = Date().timeIntervalSince1970) -> String? {
        let ext = source.pathExtension.lowercased()
        guard imageExtensions.contains(ext) else { return nil }
        let fm = FileManager.default
        guard fm.fileExists(atPath: source.path) else { return nil }
        do {
            if !fm.fileExists(atPath: dir.path) {
                try fm.createDirectory(at: dir, withIntermediateDirectories: true)
                if dir.standardizedFileURL.path.hasPrefix(AppPaths.supportDirectory.standardizedFileURL.path) {
                    AppPaths.restrictDirectory(dir)
                }
            }
            let stamp = Int(now)
            let target = dir.appendingPathComponent("photo-\(stamp)-\(UUID().uuidString.prefix(8)).\(ext)")
            try fm.copyItem(at: source, to: target)
            AppPaths.restrictFile(target)
            return target.path
        } catch {
            return nil
        }
    }

    /// Removes a photo copy owned by Emmaus (inside `dir`); other paths are left untouched.
    static func removeOwned(_ path: String, in dir: URL = SermonPhotoStore.directory) -> Bool {
        let fm = FileManager.default
        let file = URL(fileURLWithPath: path).standardizedFileURL.resolvingSymlinksInPath()
        let folder = dir.standardizedFileURL.resolvingSymlinksInPath()
        guard file.deletingLastPathComponent().path == folder.path else { return false }
        do {
            try fm.removeItem(at: file)
            return true
        } catch {
            return false
        }
    }
}
