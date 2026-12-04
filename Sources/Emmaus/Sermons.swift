import Foundation

/// The structures pastors actually preach from. Prompts are shown as
/// placeholders; nothing is written into the sermon on their behalf.
enum SermonTemplate: String, CaseIterable, Identifiable {
    case expository
    case topical
    case narrative
    case textual
    case easter
    case advent
    case funeral

    var id: String { rawValue }

    var title: String {
        switch self {
        case .expository: return "Expository"
        case .topical: return "Topical"
        case .narrative: return "Narrative"
        case .textual: return "Textual"
        case .advent: return "Advent"
        case .easter: return "Easter"
        case .funeral: return "Funeral"
        }
    }

    var summary: String {
        switch self {
        case .expository: return "Work through one passage: context, point, application."
        case .topical: return "Gather what Scripture says on a subject, then apply it."
        case .narrative: return "Tell the scene, the turn, and the invitation."
        case .textual: return "Open one verse or phrase, word by word."
        case .advent: return "Waiting, coming, and the promise kept."
        case .easter: return "The resurrection account, its meaning, and the response."
        case .funeral: return "Promise, grief, hope, and commendation."
        }
    }

    var bigIdeaPrompt: String {
        switch self {
        case .expository: return "In one sentence: what does this passage say, and why does it matter?"
        case .topical: return "In one sentence: what is the whole counsel of Scripture on this subject?"
        case .narrative: return "In one sentence: what does this story reveal about God and about us?"
        case .textual: return "In one sentence: what does this verse say, and why does it matter?"
        case .advent: return "In one sentence: what does waiting on God teach us about him?"
        case .easter: return "In one sentence: what does the empty tomb change?"
        case .funeral: return "In one sentence: what is the hope we hold in the face of death?"
        }
    }

    /// Chapell: the human condition the text addresses.
    var fallenPrompt: String {
        switch self {
        case .expository: return "What human need, failure or fear does this text speak to?"
        case .topical: return "Why does this subject press on us now?"
        case .narrative: return "What ache does this story meet?"
        case .textual: return "What need does this verse expose?"
        case .easter: return "What death, doubt or fear are we facing?"
        case .advent: return "What are we waiting for, and why does it hurt?"
        case .funeral: return "Name the loss this family carries."
        }
    }

    /// Where the passage leads in the whole counsel of God.
    var christPrompt: String {
        switch self {
        case .expository: return "How does this text point to Christ, and to grace rather than effort?"
        case .topical: return "How does the gospel answer this subject?"
        case .narrative: return "Where is Christ in this story?"
        case .textual: return "How does this verse lead us to Christ?"
        case .easter: return "What does the risen Christ secure for us?"
        case .advent: return "How is the promise kept in Christ?"
        case .funeral: return "Where is the resurrection in this hope?"
        }
    }

    var points: [(heading: String, prompt: String)] {
        switch self {
        case .expository:
            return [
                ("The text in context", "What comes before and after? What kind of writing is this?"),
                ("The point the text makes", "What is the author saying? Work through the words and the flow."),
                ("What the text asks of us", "Where does this meet how we live, and what does it call for?"),
            ]
        case .topical:
            return [
                ("What Scripture says", "Which passages speak to this? Note the breadth and any tensions."),
                ("Why it matters", "What is at stake for the hearer this week?"),
                ("How we respond", "What is one concrete step?"),
            ]
        case .narrative:
            return [
                ("The scene", "Set the place, the people, the tension."),
                ("The turn", "Where does the story pivot? What does God do?"),
                ("The invitation", "What are we being drawn into?"),
            ]
        case .textual:
            return [
                ("The words", "Slow down on the words: what is said, and in what order?"),
                ("The weight", "What does this verse assume or promise?"),
                ("The word to us", "What does it ask of the hearer?"),
            ]
        case .advent:
            return [
                ("The waiting", "What did Israel wait for, and what do we wait for?"),
                ("The coming", "What did God do, and where does the text turn?"),
                ("The promise kept", "What is ours to trust and to do now?"),
            ]
        case .easter:
            return [
                ("The empty tomb", "What did the witnesses see, and what did they not yet understand?"),
                ("Why it matters", "What rests on the resurrection?"),
                ("Our response", "What does belief look like this week?"),
            ]
        case .funeral:
            return [
                ("The promise", "Which promises of God carry this family now?"),
                ("The grief", "Name the loss honestly; do not rush past it."),
                ("The hope", "Where does resurrection anchor us?"),
                ("Commendation", "Entrust them to God, with their name."),
            ]
        }
    }

    /// A fresh sermon scaffold: blank fields, with the template's shape ready.
    func scaffold(reference: String = "", date: Date = Date()) -> Sermon {
        var sermon = Sermon()
        sermon.template = rawValue
        sermon.reference = reference
        sermon.dateISO = ISO8601DateFormatter.string(
            from: date, timeZone: .current, formatOptions: [.withFullDate]
        )
        sermon.points = points.map { _ in SermonPoint() }
        return sermon
    }
}

enum SermonBuilder {
    /// "John 15:1-11", "Psalm 23", "1 Cor 13:4-7".
    static func parseRange(_ input: String) -> (book: Int, chapter: Int, start: Int?, end: Int?)? {
        let trimmed = input.trimmingCharacters(in: .whitespacesAndNewlines)
        guard let parsed = ReferenceParser.parse(trimmed) else { return nil }
        var end: Int?
        if let start = parsed.verse {
            end = start
            let rangePattern = #"\b(\d+)\s*[-–—]\s*(\d+)\s*$"#
            if let re = try? NSRegularExpression(pattern: rangePattern),
               let m = re.firstMatch(in: trimmed, range: NSRange(trimmed.startIndex..., in: trimmed)),
               let b = Range(m.range(at: 2), in: trimmed),
               let value = Int(trimmed[b]) {
                end = max(start, value)
            }
        }
        return (parsed.book, parsed.chapter, parsed.verse, end)
    }

    /// The passage's own words, from the translation being read.
    static func passage(
        _ reference: String,
        translation: String,
        bible: BibleStore
    ) -> (Verses: [(Int, String)], CrossRefs: [CrossRef], Commentary: [CommentaryEntry])? {
        guard let range = parseRange(reference) else { return nil }
        guard let chapter = bible.chapter(translation: translation, book: range.book, chapter: range.chapter) else {
            return nil
        }
        let verses = chapter.verses
            .filter { verse in
                guard let start = range.start else { return true }
                let end = range.end ?? start
                return verse.number >= start && verse.number <= end
            }
            .map { ($0.number, $0.text) }
        let first = range.start ?? 1
        return (
            verses,
            bible.crossReferences(book: range.book, chapter: range.chapter, verse: first, limit: 10),
            bible.commentary(book: range.book, chapter: range.chapter, verse: first)
        )
    }

    static func referenceLabel(book: Int, chapter: Int, start: Int?, end: Int?, bible: BibleStore) -> String {
        let name = bible.book(book)?.name ?? "Book \(book)"
        guard let start else { return "\(name) \(chapter)" }
        if let end, end != start { return "\(name) \(chapter):\(start)-\(end)" }
        return "\(name) \(chapter):\(start)"
    }

    static func wordStats(_ sermon: Sermon) -> (words: Int, minutes: Int) {
        let text = ([sermon.title, sermon.bigIdea, sermon.introduction, sermon.illustration,
                     sermon.application, sermon.conclusion, sermon.prayer, sermon.notes]
                    + sermon.points.flatMap { [$0.heading, $0.notes] })
            .joined(separator: " ")
        let words = text.split(whereSeparator: { $0.isWhitespace || $0.isNewline }).count
        return (words, max(1, Int((Double(words) / 130.0).rounded())))
    }

    /// A clean handout the pastor can print or edit elsewhere.
    static func markdown(_ sermon: Sermon, translationName: String) -> String {
        var out = "# \(sermon.title.isEmpty ? "Untitled sermon" : sermon.title)\n\n"
        if !sermon.series.isEmpty { out += "*\(sermon.series)*\n\n" }
        if !sermon.reference.isEmpty {
            out += "**Text:** \(sermon.reference) · \(translationName)\n\n"
        }
        if !sermon.dateISO.isEmpty { out += "**Date:** \(sermon.dateISO)\n\n" }
        func section(_ heading: String, _ body: String) {
            let trimmed = body.trimmingCharacters(in: .whitespacesAndNewlines)
            guard !trimmed.isEmpty else { return }
            out += "## \(heading)\n\n\(trimmed)\n\n"
        }
        section("Big idea", sermon.bigIdea)
        section("Fallen condition", sermon.fallenCondition)
        section("Christ connection", sermon.christConnection)
        let filled = sermon.points.filter {
            !$0.heading.trimmingCharacters(in: .whitespaces).isEmpty ||
            !$0.notes.trimmingCharacters(in: .whitespaces).isEmpty ||
            !$0.reference.trimmingCharacters(in: .whitespaces).isEmpty
        }
        if !filled.isEmpty {
            out += "## Outline\n\n"
            for (index, point) in filled.enumerated() {
                let heading = point.heading.isEmpty ? "Point \(index + 1)" : point.heading
                out += "### \(index + 1). \(heading)\n\n"
                if !point.reference.isEmpty { out += "*\(point.reference)*\n\n" }
                if !point.notes.isEmpty { out += "\(point.notes)\n\n" }
                if !point.transition.isEmpty { out += "*\(point.transition)*\n\n" }
            }
        }
        section("Introduction", sermon.introduction)
        section("Illustration", sermon.illustration)
        section("Application", sermon.application)
        section("Response", sermon.response)
        section("Conclusion", sermon.conclusion)
        section("Prayer", sermon.prayer)
        section("For this hearer", sermon.audience)
        section("Study: context", sermon.context)
        section("Study: observations", sermon.observation)
        section("Study: interpretation", sermon.interpretation)
        section("Study notes", sermon.notes)
        return out
    }
}
