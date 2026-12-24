import Foundation
import CoreGraphics

/// One row of the `chapter_guides` table (a chapter-level section piece).
struct GuideRow: Equatable {
    var book: Int
    var chapter: Int
    var section: String
    var position: Int
    var body: String
    var detail: String?
    var source: String
}

/// One row of the `book_guides` table (the book-level Christ note or timeline).
struct BookGuideRow: Equatable {
    var book: Int
    var section: String
    var position: Int
    var body: String
    var detail: String?
    var source: String
}

/// One row of the `guide_sources` attribution table.
struct GuideSource: Equatable {
    var id: String
    var title: String
    var author: String
    var edition: String
    var licence: String
    var attribution: String
    var url: String
}

/// A live cross-reference target for the chapter's Connections section.
struct GuideConnection: Equatable {
    var book: Int
    var chapter: Int
    var verseStart: Int
    var verseEnd: Int
    var score: Int
}

/**
 Pure model helpers for the Chapter guides screen, matching the desktop
 `DesktopChapterGuides` semantics. The data comes verbatim from public-domain
 works (see `docs/chapter-guides-sources.md`); this file only formats
 references, parses the stored verse ranges and orders attributions so the
 behaviour can be unit-tested without SwiftUI.
 */
enum ChapterGuides {
    static let whatHappens = "what_happens"
    static let outline = "outline"
    static let question = "question"
    static let christ = "christ"
    static let timeline = "timeline"

    static let sourceMatthewHenry = "matthew-henry"
    static let sourceKidder = "kidder-questions"
    static let sourceHodgkin = "hodgkin-christ-scriptures"
    static let sourceScofield = "scofield"
    static let sourceCrossRefs = "openbible-crossrefs"

    /// Minimum target height (pt) for question buttons, pickers and connection rows.
    static let minTargetHeight: CGFloat = 44

    /// Maximum cross-reference connection rows shown for a chapter.
    static let maxConnections = 6

    /**
     Attribution strings mirror `guide_sources` and `DATA-LICENSES.md`, so an
     older library without the new tables still shows the correct credits on
     any rows it does have (and the openbible CC BY 4.0 line for Connections).
     Legal notices stay verbatim in English.
     */
    static let defaultAttributions: [String: String] = [
        sourceMatthewHenry:
            "Matthew Henry, Exposition of the Old and New Testaments (1706–1710), public domain.",
        sourceKidder:
            "Daniel P. Kidder (ed.), Questions on the New Testament (New York: Lane & Scott, 1850), public domain.",
        sourceHodgkin:
            "A. M. Hodgkin, Christ in All the Scriptures, 3rd ed. (London: Alfred Holness, 1909), public domain.",
        sourceScofield:
            "C. I. Scofield, Scofield Reference Notes (1917 edition), public domain.",
        sourceCrossRefs:
            "Cross references from www.openbible.info (CC BY 4.0).",
    ]

    /// Footer order: the chapter texts first, then the book texts, then links.
    static let attributionOrder: [String] = [
        sourceMatthewHenry,
        sourceKidder,
        sourceScofield,
        sourceHodgkin,
        sourceCrossRefs,
    ]

    static let sectionOrder: [String] = [whatHappens, outline, question]

    /**
     Attribution lines for the sections actually shown: every source referenced
     by a row, plus openbible.info when Connections are listed. Unknown ids are
     skipped rather than printed raw.
     */
    static func attributionsFor(
        sources: [String: GuideSource],
        usedSourceIDs: [String],
        hasConnections: Bool
    ) -> [String] {
        var ids = Set(usedSourceIDs)
        if hasConnections { ids.insert(sourceCrossRefs) }
        return attributionOrder.compactMap { id in
            guard ids.contains(id) else { return nil }
            let custom = sources[id]?.attribution.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
            if !custom.isEmpty { return sources[id]?.attribution }
            let fallback = defaultAttributions[id] ?? ""
            return fallback.isEmpty ? nil : fallback
        }
    }

    /// Parse the stored verse range (`"1-17"`) into an inclusive range.
    static func parseRange(_ detail: String?) -> ClosedRange<Int>? {
        let text = detail?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        if text.isEmpty { return nil }
        let parts = text.components(separatedBy: "-")
        guard parts.count == 2 else { return nil }
        guard let low = Int(parts[0].trimmingCharacters(in: .whitespacesAndNewlines)),
              let high = Int(parts[1].trimmingCharacters(in: .whitespacesAndNewlines)),
              low >= 1, high >= low else { return nil }
        return low...high
    }

    /**
     Clamp a question's source range to the chapter's real verse numbers. A
     nil range means "the whole chapter" (a question with no printed range).
     */
    static func resolveRange(_ range: ClosedRange<Int>?, maxVerse: Int) -> ClosedRange<Int>? {
        if maxVerse < 1 { return nil }
        guard let range else { return 1...maxVerse }
        let low = min(max(range.lowerBound, 1), maxVerse)
        let high = min(max(range.upperBound, low), maxVerse)
        return low...high
    }

    static func passageLabel(books: [Book], book: Int, chapter: Int, range: ClosedRange<Int>?) -> String {
        let name = books.first { $0.id == book }?.name ?? String(book)
        guard let range else { return "\(name) \(chapter)" }
        if range.lowerBound == range.upperBound {
            return "\(name) \(chapter):\(range.lowerBound)"
        }
        return "\(name) \(chapter):\(range.lowerBound)–\(range.upperBound)"
    }

    static func questionNumber(index: Int) -> Int { index + 1 }

    static func paragraphs(_ text: String) -> [String] {
        text.components(separatedBy: "\n\n")
            .map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }
            .filter { !$0.isEmpty }
    }

    static func outlinePrefix(_ detail: String?) -> String {
        let clean = detail?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        return clean.isEmpty ? "" : "\(clean). "
    }

    /// Deterministic split of chapter rows into the three chapter-level sections.
    static func chapterSections(_ rows: [GuideRow]) -> [String: [GuideRow]] {
        var out: [String: [GuideRow]] = [:]
        for section in sectionOrder { out[section] = [] }
        for row in rows { out[row.section, default: []].append(row) }
        return out.mapValues { $0.sorted { $0.position < $1.position } }
    }

    static func hasGuideContent(chapterRows: [GuideRow], bookRows: [BookGuideRow]) -> Bool {
        !chapterRows.isEmpty || !bookRows.isEmpty
    }
}
