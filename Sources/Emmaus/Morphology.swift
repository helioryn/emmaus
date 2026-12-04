import Foundation

/// Turns STEPBible-style morphology codes into something a reader can understand.
/// Greek expansions come from the library's `morph` table; Hebrew is decoded here
/// because the table only carries two-letter codes for it.
enum Morphology {
    /// "V-IAI-3S" or "T-GSM;N-GSM" → "verb, imperfect, active, indicative, 3rd person, singular".
    static func plainEnglish(_ code: String, bible: BibleStore) -> String? {
        let parts = code.split(whereSeparator: { $0 == ";" || $0 == "/" }).map(String.init)
        let phrases = parts.compactMap { part -> String? in
            if let expansion = bible.morphExpansion(part) {
                return fromExpansion(expansion)
            }
            return hebrew(part)
        }
        guard !phrases.isEmpty else { return nil }
        return phrases.joined(separator: " · ")
    }

    /// "Function=Verb; Tense=Imperfect; Voice=Active" → "verb, imperfect, active".
    static func fromExpansion(_ expansion: String) -> String {
        let values = expansion.split(separator: ";").compactMap { pair -> String? in
            let pieces = pair.split(separator: "=", maxSplits: 1).map {
                $0.trimmingCharacters(in: .whitespaces)
            }
            guard pieces.count == 2 else { return nil }
            var value = pieces[1].lowercased()
            if pieces[0] == "Person" { value += " person" }
            return value
        }
        return values.joined(separator: ", ")
    }

    /// STEPBible Hebrew: H + morphemes separated by "/".
    static func hebrew(_ raw: String) -> String? {
        let code = raw.hasPrefix("H") ? String(raw.dropFirst()) : raw
        guard !code.isEmpty else { return nil }
        var words: [String] = []
        for part in code.split(separator: "/") {
            if let word = hebrewMorpheme(String(part)) { words.append(word) }
        }
        return words.isEmpty ? nil : words.joined(separator: ", ")
    }

    private static func hebrewMorpheme(_ part: String) -> String? {
        guard let first = part.first else { return nil }
        switch first {
        case "C": return "conjunction"
        case "R": return "preposition"
        case "T":
            if part.hasPrefix("Td") { return "article" }
            if part.hasPrefix("To") { return "object marker" }
            return "particle"
        case "D": return "adverb"
        case "N", "A", "P":
            return hebrewNominal(part, kind: first)
        case "V":
            return hebrewVerb(part)
        default:
            return nil
        }
    }

    private static func hebrewNominal(_ part: String, kind: Character) -> String? {
        // N + type + gender + number + state, e.g. Ncmsa
        let chars = Array(part)
        guard chars.count >= 5 else { return kind == "N" ? "noun" : "adjective" }
        let types = ["c": "common", "p": "proper", "g": "gentilic", "t": "title"]
        let genders = ["m": "masculine", "f": "feminine", "c": "common", "b": "both"]
        let numbers = ["s": "singular", "p": "plural", "d": "dual"]
        let states = ["a": "absolute", "c": "construct", "d": "determined"]
        let name = kind == "N" ? "noun" : (kind == "A" ? "adjective" : "pronoun")
        var words = [name]
        if let t = types[String(chars[1])] { words.append(t) }
        if let g = genders[String(chars[2])] { words.append(g) }
        if let n = numbers[String(chars[3])] { words.append(n) }
        if let s = states[String(chars[4])] { words.append(s) }
        return words.joined(separator: " ")
    }

    private static func hebrewVerb(_ part: String) -> String? {
        // V + stem + conjugation + person + gender + number, e.g. Vqp3ms
        let chars = Array(part)
        guard chars.count >= 5 else { return "verb" }
        let stems = ["q": "qal", "N": "niphal", "p": "piel", "P": "pual",
                     "h": "hiphil", "H": "hophal", "t": "hithpael", "o": "polel"]
        let forms = ["p": "perfect", "i": "imperfect", "w": "wayyiqtol", "v": "imperative",
                     "n": "infinitive construct", "a": "infinitive absolute", "r": "participle",
                     "s": "participle", "j": "jussive", "c": "cohortative"]
        let genders = ["m": "masculine", "f": "feminine", "c": "common"]
        let numbers = ["s": "singular", "p": "plural", "d": "dual"]
        var words = ["verb"]
        if let stem = stems[String(chars[1])] { words.append(stem) }
        if let form = forms[String(chars[2])] { words.append(form) }
        if chars.count >= 6, let person = Int(String(chars[3])), (1...3).contains(person) {
            words.append("\(person)\(ordinal(person)) person")
            if let g = genders[String(chars[4])] { words.append(g) }
            if let n = numbers[String(chars[5])] { words.append(n) }
        } else {
            if chars.count >= 5, let g = genders[String(chars[3])] { words.append(g) }
            if chars.count >= 5, let n = numbers[String(chars[4])] { words.append(n) }
        }
        return words.joined(separator: " ")
    }

    private static func ordinal(_ value: Int) -> String {
        switch value {
        case 1: return "st"
        case 2: return "nd"
        case 3: return "rd"
        default: return "th"
        }
    }

    // MARK: - Morphology search (Greek, from the occurrences table)

    struct GreekFilter {
        var tense: String = ""
        var voice: String = ""
        var mood: String = ""
        var book: Int?

        var isEmpty: Bool { tense.isEmpty && voice.isEmpty && mood.isEmpty }

        /// The occurrence codes are V-{tense}{voice}{mood}-...; a blank field is a wildcard.
        func sqlPattern() -> String {
            var pattern = "V-"
            if !tense.isEmpty { pattern += tense } else { pattern += "_" }
            if !voice.isEmpty { pattern += voice } else { pattern += "_" }
            if !mood.isEmpty { pattern += mood } else { pattern += "_" }
            return pattern + "%"
        }
    }

    static let tenses = [("", "Any tense"), ("P", "Present"), ("I", "Imperfect"),
                         ("F", "Future"), ("A", "Aorist"), ("X", "Perfect"), ("Y", "Pluperfect")]
    static let voices = [("", "Any voice"), ("A", "Active"), ("M", "Middle"),
                         ("P", "Passive"), ("E", "Middle/passive"), ("D", "Middle/passive")]
    static let moods = [("", "Any mood"), ("I", "Indicative"), ("D", "Imperative"),
                        ("S", "Subjunctive"), ("O", "Optative"), ("N", "Infinitive"), ("P", "Participle")]
}
