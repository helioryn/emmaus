import Foundation

/// Ranking for the lexicon search. A plain `LIKE '%Christ%' ORDER BY id` put
/// Gaius first because "Christ" appeared in its definition; the gloss and KJV
/// usage were never consulted, and inflected words ("sanctified") missed.
enum StrongsSearch {
    /// The query plus common inflections, so "sanctified" finds "sanctify".
    static func terms(for query: String) -> [String] {
        let base = query.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        guard !base.isEmpty else { return [] }
        var out = [base]
        func add(_ value: String) {
            if value.count > 2, !out.contains(value) { out.append(value) }
        }
        if base.hasSuffix("ied"), base.count > 4 {
            add(String(base.dropLast(3)) + "y")
        } else if base.hasSuffix("ed"), base.count > 4 {
            add(String(base.dropLast(2)))
            add(String(base.dropLast(1)))
        } else if base.hasSuffix("ing"), base.count > 5 {
            add(String(base.dropLast(3)))
            add(String(base.dropLast(3)) + "e")
        } else if base.hasSuffix("es"), base.count > 3 {
            add(String(base.dropLast(2)))
        } else if base.hasSuffix("s"), base.count > 3 {
            add(String(base.dropLast(1)))
        }
        return out
    }

    /// Lower is better; nil means no match.
    static func score(_ entry: StrongsEntry, terms: [String]) -> Int? {
        var best: Int?
        func consider(_ value: Int) {
            if best == nil || value < best! { best = value }
        }
        let id = entry.id.lowercased()
        let lemma = entry.lemma.lowercased()
        let translit = entry.translit.lowercased()
        let glossTokens = tokens(entry.gloss)
        let usageTokens = tokens(entry.kjvUsage)
        let gloss = entry.gloss.lowercased()
        let usage = entry.kjvUsage.lowercased()
        let definition = entry.definition.lowercased()

        for term in terms {
            if id == term { consider(0) }
            if lemma == term || translit == term { consider(1) }
            if glossTokens.contains(term) { consider(2) }
            if usageTokens.contains(term) { consider(3) }
            if gloss.contains(term) { consider(4) }
            if usage.contains(term) { consider(5) }
            if lemma.contains(term) || translit.contains(term) { consider(6) }
            if definition.contains(term) { consider(8) }
        }
        return best
    }

    static func ranked(_ entries: [StrongsEntry], query: String, limit: Int) -> [StrongsEntry] {
        let terms = terms(for: query)
        guard !terms.isEmpty else { return [] }
        return entries
            .compactMap { entry -> (StrongsEntry, Int)? in
                guard let s = score(entry, terms: terms) else { return nil }
                return (entry, s)
            }
            .sorted { a, b in
                if a.1 != b.1 { return a.1 < b.1 }
                // Among equal matches, the common word is the lower number
                // (G37 before G20010), not the string-sorted one.
                let na = number(of: a.0.id), nb = number(of: b.0.id)
                if na != nb { return na < nb }
                return a.0.id < b.0.id
            }
            .prefix(limit)
            .map(\.0)
    }

    /// Strong's number without the language prefix or trailing variant letter.
    static func number(of id: String) -> Int {
        let digits = id.drop { !$0.isNumber }.prefix { $0.isNumber }
        return Int(digits) ?? Int.max
    }

    static func tokens(_ text: String) -> Set<String> {
        Set(text.lowercased().split(whereSeparator: { !$0.isLetter }).map(String.init))
    }
}
