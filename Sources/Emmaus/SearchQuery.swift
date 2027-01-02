import Foundation

/// Turns whatever a person types into a safe FTS4 MATCH expression.
///
/// Every term is quoted, so punctuation can never be read as FTS syntax.
/// `AND`, `OR` and `NOT` survive as operators, a trailing `*` asks for a prefix
/// match, and an empty result means "do not query".
enum SearchQuery {
    /// Anything past this is ignored. Keeps pathological input cheap.
    static let maxLength = 200

    enum Token: Equatable {
        case word(String, prefix: Bool)
        case phrase(String)
        case op(String)
    }

    static func ftsExpression(_ raw: String) -> String {
        var tokens = tokenize(raw)
        guard !tokens.isEmpty else { return "" }

        // A bare final word is treated as a prefix, so "lov" finds "love",
        // "loved" and "lovingly". An explicit `*` does the same anywhere.
        if let last = tokens.last, case .word(let text, false) = last, text.count >= 2 {
            tokens[tokens.count - 1] = .word(text, prefix: true)
        }

        var pieces: [String] = []
        for token in tokens {
            switch token {
            case .op(let op):
                guard !pieces.isEmpty, !isOperator(pieces[pieces.count - 1]) else { continue }
                pieces.append(op)
            case .word(let text, let prefix):
                guard let word = sanitize(text, allowSpaces: false),
                      word.unicodeScalars.contains(where: { CharacterSet.alphanumerics.contains($0) })
                else { continue }
                pieces.append("\"\(word)\"" + (prefix ? "*" : ""))
            case .phrase(let text):
                guard let phrase = sanitize(text, allowSpaces: true) else { continue }
                pieces.append("\"\(phrase)\"")
            }
        }
        while let last = pieces.last, isOperator(last) { pieces.removeLast() }
        return join(pieces)
    }

    // MARK: - Parsing

    static func tokenize(_ raw: String) -> [Token] {
        let chars = Array(raw.prefix(maxLength))
        var tokens: [Token] = []
        var i = 0
        while i < chars.count {
            let c = chars[i]
            if c.isWhitespace { i += 1; continue }
            if c == "\"" {
                var j = i + 1
                var body = ""
                var closed = false
                while j < chars.count {
                    if chars[j] == "\"" { closed = true; break }
                    body.append(chars[j])
                    j += 1
                }
                if closed {
                    if !body.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                        tokens.append(.phrase(body))
                    }
                    i = j + 1
                } else {
                    // Unbalanced quote: ignore it and keep reading words.
                    i += 1
                    continue
                }
                continue
            }
            var j = i
            var body = ""
            while j < chars.count, !chars[j].isWhitespace, chars[j] != "\"" {
                body.append(chars[j])
                j += 1
            }
            tokens.append(contentsOf: bareWords(body))
            i = j
        }
        return tokens
    }

    private static func bareWords(_ raw: String) -> [Token] {
        let trimmed = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return [] }
        let upper = trimmed.uppercased()
        if upper == "AND" || upper == "OR" || upper == "NOT" { return [.op(upper)] }
        var text = trimmed
        var prefix = false
        while text.hasSuffix("*") {
            text.removeLast()
            prefix = true
        }
        guard !text.isEmpty else { return [] }
        return [.word(text, prefix: prefix)]
    }

    // MARK: - Helpers

    private static func isOperator(_ piece: String) -> Bool {
        piece == "AND" || piece == "OR" || piece == "NOT"
    }

    /// Joins terms with an explicit AND so mixed AND/OR queries keep the
    /// meaning people expect.
    private static func join(_ pieces: [String]) -> String {
        var out = ""
        var lastWasOperator = false
        for piece in pieces {
            if isOperator(piece) {
                out += " \(piece)"
                lastWasOperator = true
            } else if out.isEmpty {
                out = piece
                lastWasOperator = false
            } else if lastWasOperator {
                out += " \(piece)"
                lastWasOperator = false
            } else {
                out += " AND \(piece)"
                lastWasOperator = false
            }
        }
        return out
    }

    /// Keeps letters, digits, apostrophes, hyphens and marks; drops everything
    /// that FTS could mistake for syntax.
    static func sanitize(_ raw: String, allowSpaces: Bool) -> String? {
        var out = ""
        for scalar in raw.unicodeScalars {
            if CharacterSet.alphanumerics.contains(scalar) || CharacterSet.nonBaseCharacters.contains(scalar) {
                out.unicodeScalars.append(scalar)
            } else if CharacterSet(charactersIn: "'’-").contains(scalar) {
                out.unicodeScalars.append(scalar)
            } else if allowSpaces, CharacterSet.whitespaces.contains(scalar) {
                out.append(" ")
            }
        }
        while out.contains("  ") { out = out.replacingOccurrences(of: "  ", with: " ") }
        let trimmed = out.trimmingCharacters(in: .whitespaces)
        return trimmed.isEmpty ? nil : trimmed
    }

    /// Splits a query into the words a literal (LIKE) search should require.
    static func literalTerms(_ raw: String) -> [String] {
        tokenize(raw).compactMap { token in
            switch token {
            case .word(let text, _): return sanitize(text, allowSpaces: false)
            case .phrase: return nil
            case .op: return nil
            }
        }
    }

    /// Splits a query into the words and phrases a literal (LIKE) search
    /// should require. Unlike `literalTerms`, punctuation such as `%` and `_`
    /// is kept as literal characters (callers escape it for LIKE), so "50%"
    /// finds "50%" and not "500".
    static func likeTerms(_ raw: String) -> [String] {
        var terms: [String] = []
        for token in tokenize(raw) {
            let text: String
            switch token {
            case .word(let word, _):
                text = word.trimmingCharacters(in: .whitespacesAndNewlines)
            case .phrase(let phrase):
                text = phrase.trimmingCharacters(in: .whitespacesAndNewlines)
            case .op:
                continue
            }
            if !text.isEmpty && !terms.contains(text) { terms.append(text) }
        }
        if !terms.isEmpty { return terms }
        if let fallback = sanitize(raw, allowSpaces: true) { return [fallback] }
        return []
    }

    /// Letters only, lowercased, with marks and punctuation removed.
    ///
    /// The original-language texts carry points and accents — Hebrew niqqud,
    /// polytonic Greek breathings, Arabic harakat — so a query typed without
    /// them has to be matched against a folded copy of the verse.
    static func plain(_ text: String) -> String {
        var out = String.UnicodeScalarView()
        out.reserveCapacity(text.unicodeScalars.count)
        for scalar in text.decomposedStringWithCanonicalMapping.lowercased().unicodeScalars {
            switch scalar.properties.generalCategory {
            case .nonspacingMark, .spacingMark, .enclosingMark, .format:
                continue
            case .spaceSeparator:
                out.append(" ")
            case .decimalNumber, .letterNumber, .otherNumber,
                 .uppercaseLetter, .lowercaseLetter, .titlecaseLetter, .modifierLetter, .otherLetter:
                out.append(scalar == "\u{03C2}" ? "\u{03C3}" : scalar)
            default:
                continue
            }
        }
        return String(out)
    }
}

/// Bounded typo tolerance for one-box search: a small per-translation
/// vocabulary and Damerau-Levenshtein suggestions for plain words with no
/// exact/prefix match. Mirrors `SearchCorrection` in SearchQuery.kt.
enum SearchCorrection {
    /// At most this many candidates per word; only the top one is used.
    static let maxCandidates = 3

    private static let strongsPattern = try! NSRegularExpression(pattern: "^[HGhg]\\s*0*\\d{1,5}[A-Za-z]?$")

    /// Counts folded words across verse texts in one pass per verse.
    static func buildVocabulary(_ texts: [String]) -> [String: Int] {
        var counts = [String: Int](minimumCapacity: 4096)
        for text in texts {
            let folded = SearchQuery.plain(text)
            for word in folded.split(separator: " ", omittingEmptySubsequences: true) {
                guard word.contains(where: { $0.isLetter }) else { continue }
                counts[String(word), default: 0] += 1
            }
        }
        return counts
    }

    private struct Scored {
        let word: String
        let distance: Int
        let count: Int
    }

    /// Returns up to `maxCandidates` vocabulary words within the bounded edit
    /// distance of `term`, ranked by distance, corpus frequency and
    /// alphabetically (deterministic tie-break).
    static func suggest(_ term: String, vocabulary: [String: Int]) -> [String] {
        let folded = Array(SearchQuery.plain(term))
        guard folded.count >= 3 else { return [] }
        let maxDistance = folded.count >= 7 ? 2 : 1
        var scored: [Scored] = []
        scored.reserveCapacity(16)
        let foldedString = String(folded)
        for (word, count) in vocabulary {
            if word == foldedString { continue }
            let chars = Array(word)
            if abs(chars.count - folded.count) > maxDistance { continue }
            guard let distance = damerauLevenshtein(folded, chars, maxDistance: maxDistance) else { continue }
            scored.append(Scored(word: word, distance: distance, count: count))
        }
        scored.sort {
            if $0.distance != $1.distance { return $0.distance < $1.distance }
            if $0.count != $1.count { return $0.count > $1.count }
            return $0.word < $1.word
        }
        return Array(scored.prefix(maxCandidates).map(\.word))
    }

    /// Rewrites plain-word typos to their best vocabulary candidate, leaving
    /// valid words, prefixes, quoted phrases, operators, references and
    /// Strong's codes untouched. Returns nil when nothing changed.
    static func correctedQuery(_ raw: String, vocabulary: [String: Int]) -> String? {
        if vocabulary.isEmpty { return nil }
        // References and Strong's codes carry digits; never "correct" them.
        if raw.contains(where: { $0.isNumber }) { return nil }
        let tokens = SearchQuery.tokenize(raw)
        if tokens.isEmpty { return nil }
        var changed = false
        var pieces: [String] = []
        pieces.reserveCapacity(tokens.count)
        for (index, token) in tokens.enumerated() {
            switch token {
            case .op(let name):
                pieces.append(name)
            case .phrase(let text):
                pieces.append("\"\(text)\"")
            case .word(let text, let prefix):
                guard let clean = SearchQuery.sanitize(text, allowSpaces: false) else { continue }
                let suffix = prefix ? "*" : ""
                let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
                let full = NSRange(trimmed.startIndex..<trimmed.endIndex, in: trimmed)
                if strongsPattern.firstMatch(in: trimmed, range: full) != nil {
                    pieces.append(clean + suffix)
                    continue
                }
                let folded = SearchQuery.plain(clean)
                let implicitPrefix = prefix || (index == tokens.count - 1 && text.count >= 2)
                let valid = implicitPrefix
                    ? hasPrefix(folded, vocabulary: vocabulary)
                    : vocabulary[folded] != nil
                if valid || folded.count < 3 {
                    pieces.append(clean + suffix)
                    continue
                }
                guard let replacement = suggest(folded, vocabulary: vocabulary).first else {
                    pieces.append(clean + suffix)
                    continue
                }
                pieces.append(matchCase(clean, replacement) + suffix)
                changed = true
            }
        }
        if !changed { return nil }
        return pieces.joined(separator: " ")
    }

    private static func hasPrefix(_ prefix: String, vocabulary: [String: Int]) -> Bool {
        if prefix.isEmpty { return false }
        if vocabulary[prefix] != nil { return true }
        return vocabulary.keys.contains { $0.hasPrefix(prefix) }
    }

    private static func matchCase(_ original: String, _ replacement: String) -> String {
        guard let first = original.first, let firstReplacement = replacement.first else {
            return replacement
        }
        if first.isUppercase && !firstReplacement.isUppercase {
            return firstReplacement.uppercased() + String(replacement.dropFirst())
        }
        return replacement
    }

    /// Optimal string alignment distance, or nil when it exceeds `maxDistance`.
    static func damerauLevenshtein(_ a: [Character], _ b: [Character], maxDistance: Int) -> Int? {
        let n = a.count
        let m = b.count
        if abs(n - m) > maxDistance { return nil }
        if n == 0 { return m <= maxDistance ? m : nil }
        if m == 0 { return n <= maxDistance ? n : nil }
        var prev2 = [Int](repeating: 0, count: m + 1)
        var prev = Array(0...m)
        var curr = [Int](repeating: 0, count: m + 1)
        for i in 1...n {
            curr[0] = i
            var rowMin = curr[0]
            for j in 1...m {
                let cost = a[i - 1] == b[j - 1] ? 0 : 1
                var value = min(min(prev[j] + 1, curr[j - 1] + 1), prev[j - 1] + cost)
                if i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1] {
                    value = min(value, prev2[j - 2] + 1)
                }
                curr[j] = value
                if value < rowMin { rowMin = value }
            }
            if rowMin > maxDistance { return nil }
            let tmp = prev2
            prev2 = prev
            prev = curr
            curr = tmp
        }
        return prev[m] <= maxDistance ? prev[m] : nil
    }
}
