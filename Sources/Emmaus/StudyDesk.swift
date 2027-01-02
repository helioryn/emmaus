import Foundation
import CoreGraphics

/// Where the Study desk should open; `work` is optional.
struct StudyRequest: Hashable {
    var book: Int
    var chapter: Int
    var verse: Int
    var work: String? = nil
}

/// A verse covered by a commentary work (one `CommentaryEntry` range).
struct CommentaryRangeRef: Hashable {
    var book: Int
    var chapter: Int
    var verseStart: Int
    var verseEnd: Int

    func label(books: [Book]) -> String {
        StudyDesk.referenceLabel(books: books, book: book, chapter: chapter, verse: verseStart) +
            (verseEnd > verseStart ? "–\(verseEnd)" : "")
    }
}

/// The previous and next commentary entries for a work at a position.
struct CommentaryNeighbors: Equatable {
    var previous: CommentaryRangeRef?
    var next: CommentaryRangeRef?
}

/// A work + passage the reader opened recently in the Study desk.
struct RecentCommentary: Equatable, Codable {
    var work: String
    var book: Int
    var chapter: Int
    var verse: Int

    var key: String { "\(work):\(book):\(chapter):\(verse)" }
}

/// Era grouping for the commentary library, shared with the desktop/Android
/// `CommentaryCatalog`.
enum CommentaryEra: String, CaseIterable, Identifiable {
    case earlyChurch
    case reformation
    case puritans
    case eighteenthNineteenth
    case modern
    case other

    var id: String { rawValue }

    var label: String {
        switch self {
        case .earlyChurch: return "Early Church"
        case .reformation: return "Reformation"
        case .puritans: return "Puritans"
        case .eighteenthNineteenth: return "18th–19th century"
        case .modern: return "Modern"
        case .other: return "Other"
        }
    }
}

struct CommentaryWork: Identifiable, Equatable {
    var id: String
    var title: String
    var shortName: String
    var author: String
    var dates: String
    var era: CommentaryEra
    var about: String
    var license: String
    var sourceUrl: String
    var attribution: String
}

struct CommentaryGroup: Identifiable {
    var era: CommentaryEra
    var works: [CommentaryWork]

    var id: String { era.rawValue }
}

/**
 Metadata for the bundled commentary library, mirroring the Android/desktop
 `CommentaryCatalog` (same work ids, order, era grouping, names and licence
 text). Licence evidence lives in `DATA-LICENSES.md` and
 `docs/commentary-expansion.md`.
 */
enum CommentaryCatalog {
    static let tyndaleAttribution =
        "Tyndale Open Study Notes, Copyright © 2022 by Tyndale House Publishers, " +
        "licensed under CC BY-SA 4.0 (https://creativecommons.org/licenses/by-sa/4.0/). " +
        "Source: https://tyndaleopenresources.com/. Format converted to JSON by the " +
        "Free Use Bible API without wording changes."

    static let works: [CommentaryWork] = [
        CommentaryWork(
            id: "geneva",
            title: "Geneva Bible Notes",
            shortName: "Geneva Bible Notes",
            author: "Geneva translators",
            dates: "1560 / 1599",
            era: .reformation,
            about: "Reformation marginal notes from the 1560 and 1599 Geneva Bible.",
            license: "Public domain",
            sourceUrl: "https://www.crosswire.org/sword/modules/ModInfo.jsp?modName=Geneva",
            attribution: "Geneva Bible translation notes (1560, 1599), public domain."
        ),
        CommentaryWork(
            id: "lightfoot",
            title: "John Lightfoot's Commentary",
            shortName: "John Lightfoot",
            author: "John Lightfoot",
            dates: "1602–1675",
            era: .puritans,
            about: "Notes on Matthew to John from the Talmud and Hebraica.",
            license: "Public domain",
            sourceUrl: "https://www.crosswire.org/sword/modules/ModInfo.jsp?modName=Lightfoot",
            attribution: "John Lightfoot, A Commentary on the New Testament from the Talmud " +
                "and Hebraica (English translation 1859), public domain."
        ),
        CommentaryWork(
            id: "matthew-henry",
            title: "Matthew Henry's Commentary",
            shortName: "Matthew Henry",
            author: "Matthew Henry",
            dates: "1662–1714",
            era: .puritans,
            about: "Devotional exposition and practical observations on the whole Bible.",
            license: "Public domain",
            sourceUrl: "https://creativecommons.org/publicdomain/mark/1.0/",
            attribution: "Matthew Henry, Exposition of the Old and New Testaments " +
                "(1706–1710), public domain."
        ),
        CommentaryWork(
            id: "john-gill",
            title: "John Gill's Exposition of the Bible",
            shortName: "John Gill",
            author: "John Gill",
            dates: "1697–1771",
            era: .puritans,
            about: "Verse-by-verse exposition of the whole Bible by an English Baptist scholar.",
            license: "Public domain",
            sourceUrl: "https://creativecommons.org/publicdomain/mark/1.0/",
            attribution: "John Gill, An Exposition of the Old and New Testaments " +
                "(1746–1763), public domain."
        ),
        CommentaryWork(
            id: "adam-clarke",
            title: "Adam Clarke's Commentary",
            shortName: "Adam Clarke",
            author: "Adam Clarke",
            dates: "c. 1762–1832",
            era: .eighteenthNineteenth,
            about: "Commentary and critical notes on the whole Bible by a Methodist scholar.",
            license: "Public domain",
            sourceUrl: "https://www.crosswire.org/sword/modules/ModInfo.jsp?modName=Clarke",
            attribution: "Adam Clarke, Commentary and Critical Notes on the Bible " +
                "(1810–1826), public domain."
        ),
        CommentaryWork(
            id: "jamieson-fausset-brown",
            title: "Jamieson–Fausset–Brown",
            shortName: "Jamieson–Fausset–Brown",
            author: "Jamieson, Fausset & Brown",
            dates: "1871",
            era: .eighteenthNineteenth,
            about: "Concise chapter and verse notes from three 19th-century commentators.",
            license: "Public domain",
            sourceUrl: "https://creativecommons.org/publicdomain/mark/1.0/",
            attribution: "Robert Jamieson, A. R. Fausset and David Brown, A Commentary on " +
                "the Old and New Testaments (1871), public domain."
        ),
        CommentaryWork(
            id: "keil-delitzsch",
            title: "Keil & Delitzsch Commentary on the Old Testament",
            shortName: "Keil & Delitzsch",
            author: "C. F. Keil & F. Delitzsch",
            dates: "c. 1861–1891",
            era: .eighteenthNineteenth,
            about: "Scholarly verse commentary on the Old Testament by Keil and Delitzsch.",
            license: "Public domain",
            sourceUrl: "https://creativecommons.org/publicdomain/mark/1.0/",
            attribution: "C. F. Keil and F. Delitzsch, Commentary on the Old Testament " +
                "(English translation, 19th century), public domain."
        ),
        CommentaryWork(
            id: "barnes",
            title: "Barnes' Notes on the New Testament",
            shortName: "Barnes' Notes",
            author: "Albert Barnes",
            dates: "1798–1870",
            era: .eighteenthNineteenth,
            about: "Explanatory and practical notes on the New Testament by Albert Barnes.",
            license: "Public domain",
            sourceUrl: "https://www.crosswire.org/sword/modules/ModInfo.jsp?modName=Barnes",
            attribution: "Albert Barnes, Notes, Explanatory and Practical, on the New " +
                "Testament (19th century), public domain."
        ),
        CommentaryWork(
            id: "scofield",
            title: "Scofield Reference Notes",
            shortName: "Scofield Reference Notes",
            author: "C. I. Scofield",
            dates: "1909 / 1917",
            era: .modern,
            about: "Reference notes from the 1917 edition of the Scofield Reference Bible.",
            license: "Public domain",
            sourceUrl: "https://www.crosswire.org/sword/modules/ModInfo.jsp?modName=Scofield",
            attribution: "C. I. Scofield, Scofield Reference Notes (1917 edition), public domain."
        ),
        CommentaryWork(
            id: "tyndale",
            title: "Tyndale Open Study Notes",
            shortName: "Tyndale Open Study Notes",
            author: "Tyndale House Publishers",
            dates: "2022",
            era: .modern,
            about: "Open-licensed study notes for every book of the Bible.",
            license: "CC BY-SA 4.0",
            sourceUrl: "https://tyndaleopenresources.com/",
            attribution: tyndaleAttribution
        ),
    ]

    private static let byID: [String: CommentaryWork] = Dictionary(
        uniqueKeysWithValues: works.map { ($0.id, $0) }
    )

    static func work(_ id: String) -> CommentaryWork? { byID[id] }

    static func shortName(_ id: String) -> String {
        byID[id]?.shortName ?? prettifyUnknown(id)
    }

    static func displayWork(_ id: String) -> CommentaryWork {
        if let known = byID[id] { return known }
        let name = prettifyUnknown(id)
        return CommentaryWork(
            id: id,
            title: name,
            shortName: name,
            author: "Unknown author",
            dates: "",
            era: .other,
            about: "A commentary work in this library.",
            license: "See DATA-LICENSES.md",
            sourceUrl: "",
            attribution: ""
        )
    }

    /// Groups the given work ids by era, in catalogue order, skipping empty eras.
    static func groupedByEra(_ workIDs: [String]) -> [CommentaryGroup] {
        let present = Set(workIDs)
        let known = works.filter { present.contains($0.id) }
        var groups: [CommentaryGroup] = []
        for era in CommentaryEra.allCases {
            let groupWorks: [CommentaryWork]
            if era == .other {
                groupWorks = present.filter { byID[$0] == nil }.sorted().map { displayWork($0) }
            } else {
                groupWorks = known.filter { $0.era == era }
            }
            if !groupWorks.isEmpty {
                groups.append(CommentaryGroup(era: era, works: groupWorks))
            }
        }
        return groups
    }

    /// Stable preference order used when a verse has notes in several works.
    static func preferenceOrder() -> [String] {
        ["tyndale", "matthew-henry", "jamieson-fausset-brown", "geneva", "scofield",
         "john-gill", "adam-clarke", "keil-delitzsch", "barnes", "lightfoot"]
    }

    private static func prettifyUnknown(_ id: String) -> String {
        let words = id.split(whereSeparator: { $0 == "-" || $0 == "_" })
            .filter { !$0.isEmpty }
            .map { word -> String in
                guard let first = word.first else { return String(word) }
                return first.isLowercase ? first.uppercased() + String(word.dropFirst()) : String(word)
            }
            .joined(separator: " ")
        return words.isEmpty ? id : words
    }
}

/**
 Pure Study-desk helpers: catalogue grouping, reference/range labels, initial
 work selection, recent-work persistence and snippets. Mirrors the desktop
 `DesktopCommentary` behaviour and keeps the rules unit-testable without a UI.
 */
enum StudyDesk {
    static let maxRecent = 8
    static let recentSetting = "commentaryRecent"

    /// Minimum target height (pt) for Study desk controls and rows.
    static let minTargetHeight: CGFloat = 44

    static func workName(_ id: String) -> String { CommentaryCatalog.shortName(id) }

    static func work(_ id: String) -> CommentaryWork { CommentaryCatalog.displayWork(id) }

    static func groupedWorks(_ availableIDs: [String]) -> [CommentaryGroup] {
        CommentaryCatalog.groupedByEra(availableIDs)
    }

    /// Sorts work ids by the catalogue's era/author order, unknown ids last.
    static func sortWorks(_ workIDs: [String]) -> [String] {
        var order: [String: Int] = [:]
        for (index, work) in CommentaryCatalog.works.enumerated() { order[work.id] = index }
        return workIDs.uniqued().sorted { a, b in
            let left = order[a] ?? Int.max
            let right = order[b] ?? Int.max
            if left != right { return left < right }
            return a < b
        }
    }

    /**
     Picks the work to show when opening the Study desk: a requested work when
     it is installed, otherwise the first work covering the verse, otherwise
     the first available work in catalogue order.
     */
    static func pickInitialWork(available: [String], covering: [String], requested: String?) -> String? {
        let availableSet = Set(available)
        if let requested, availableSet.contains(requested) { return requested }
        let cover = sortByPreference(covering.filter { availableSet.contains($0) })
        if let first = cover.first { return first }
        return sortByPreference(available).first
    }

    /// Sorts work ids by the reading preference used by every platform.
    static func sortByPreference(_ workIDs: [String]) -> [String] {
        var order: [String: Int] = [:]
        for (index, id) in CommentaryCatalog.preferenceOrder().enumerated() { order[id] = index }
        return workIDs.uniqued().sorted { a, b in
            let left = order[a] ?? Int.max
            let right = order[b] ?? Int.max
            if left != right { return left < right }
            return a < b
        }
    }

    /// Range inside one chapter, e.g. `3:16` or `3:16–18`.
    static func rangeLabel(chapter: Int, verseStart: Int, verseEnd: Int) -> String {
        verseEnd > verseStart ? "\(chapter):\(verseStart)–\(verseEnd)" : "\(chapter):\(verseStart)"
    }

    static func rangeLabel(_ entry: CommentaryEntry) -> String {
        rangeLabel(chapter: entry.chapter, verseStart: entry.verseStart, verseEnd: entry.verseEnd)
    }

    static func rangeLabel(_ ref: CommentaryRangeRef) -> String {
        rangeLabel(chapter: ref.chapter, verseStart: ref.verseStart, verseEnd: ref.verseEnd)
    }

    /// Entries of one work that cover `verse`, in verse order.
    static func entriesCovering(_ entries: [CommentaryEntry], verse: Int) -> [CommentaryEntry] {
        entries.filter { verse >= $0.verseStart && verse <= $0.verseEnd }
            .sorted { $0.verseStart < $1.verseStart }
    }

    /// True when any entry of the work covers `verse`.
    static func coversVerse(_ entries: [CommentaryEntry], verse: Int) -> Bool {
        entries.contains { verse >= $0.verseStart && verse <= $0.verseEnd }
    }

    /// One-line search/overview snippet with collapsed whitespace.
    static func plainSnippet(_ body: String, limit: Int = 220) -> String {
        let clean = body.replacingOccurrences(of: #"\s+"#, with: " ", options: .regularExpression)
            .trimmingCharacters(in: .whitespacesAndNewlines)
        if limit <= 0 { return "" }
        if clean.count <= limit { return clean }
        let cut = String(clean.prefix(limit)).trimmingCharacters(in: .whitespacesAndNewlines)
        return "\(cut)…"
    }

    /// Reference label for a work at a position, e.g. `John 3:16`.
    static func referenceLabel(books: [Book], book: Int, chapter: Int, verse: Int) -> String {
        let name = books.first { $0.id == book }?.name ?? String(book)
        return "\(name) \(chapter):\(verse)"
    }

    static func chapterLabel(books: [Book], book: Int, chapter: Int) -> String {
        let name = books.first { $0.id == book }?.name ?? String(book)
        return "\(name) \(chapter)"
    }

    // MARK: Recently read works

    static func recentKey(work: String, book: Int, chapter: Int, verse: Int) -> String {
        "\(work):\(book):\(chapter):\(verse)"
    }

    static func parseRecent(_ raw: String?) -> [RecentCommentary] {
        let text = raw?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        if text.isEmpty { return [] }
        guard let data = text.data(using: .utf8),
              let parsed = try? JSONSerialization.jsonObject(with: data),
              let array = parsed as? [[String: Any]] else { return [] }
        var out: [RecentCommentary] = []
        var seen = Set<String>()
        for object in array {
            let work = (object["work"] as? String ?? "")
                .trimmingCharacters(in: .whitespacesAndNewlines)
            let book = intValue(object["book"])
            let chapter = intValue(object["chapter"])
            let verse = intValue(object["verse"])
            if work.isEmpty || book <= 0 || chapter <= 0 || verse <= 0 { continue }
            let item = RecentCommentary(work: work, book: book, chapter: chapter, verse: verse)
            if seen.insert(item.key).inserted {
                out.append(item)
                if out.count >= maxRecent { break }
            }
        }
        return out
    }

    static func encodeRecent(_ items: [RecentCommentary]) -> String {
        let payload: [[String: Any]] = items.prefix(maxRecent).map { item in
            [
                "work": item.work,
                "book": item.book,
                "chapter": item.chapter,
                "verse": item.verse,
            ]
        }
        if payload.isEmpty { return "[]" }
        guard let data = try? JSONSerialization.data(withJSONObject: payload, options: [.sortedKeys]),
              let text = String(data: data, encoding: .utf8) else { return "[]" }
        return text
    }

    /// Moves the new position to the front, de-duplicating by work + passage.
    static func addRecent(
        _ items: [RecentCommentary],
        work: String,
        book: Int,
        chapter: Int,
        verse: Int
    ) -> [RecentCommentary] {
        if work.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
            || book <= 0 || chapter <= 0 || verse <= 0 {
            return items
        }
        let fresh = RecentCommentary(work: work, book: book, chapter: chapter, verse: verse)
        let merged = [fresh] + items.filter { $0.key != fresh.key }
        return Array(merged.prefix(maxRecent))
    }

    static func recentLabel(books: [Book], item: RecentCommentary) -> String {
        "\(workName(item.work)) · \(referenceLabel(books: books, book: item.book, chapter: item.chapter, verse: item.verse))"
    }

    private static func intValue(_ value: Any?) -> Int {
        if let number = value as? Int { return number }
        if let number = value as? NSNumber { return number.intValue }
        if let text = value as? String {
            return Int(text.trimmingCharacters(in: .whitespacesAndNewlines)) ?? -1
        }
        return -1
    }
}
