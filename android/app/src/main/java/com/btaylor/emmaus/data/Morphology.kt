package com.btaylor.emmaus.data

/**
 * Turns the raw morphology codes stored with the interlinear text into plain English.
 *
 * Greek codes are resolved through the bundled `morph` table, whose expansion strings
 * look like "Function=Verb; Tense=Aorist; Voice=Passive; ...". Hebrew codes use the
 * STEPBible scheme ("HVqp3ms", "HNcfsa", "HC/Td/Ncfsa") and are parsed here directly.
 *
 * Pure Kotlin on purpose: no Android types, so the parser runs in JVM unit tests.
 */
object Morphology {

    /**
     * Converts a Greek expansion ("Function=Verb; Tense=Aorist; Voice=Passive") into
     * "verb, aorist, passive". Parenthetical glosses are dropped, duplicates removed.
     */
    fun greek(expansion: String): String {
        val cleaned = stripParentheticals(expansion)
        val phrases = cleaned.split(';')
            .mapNotNull { token -> phrase(token) }
        return phrases.distinct().joinToString(", ")
    }

    /**
     * Resolves a Greek code, or a compound code such as "T-GSM;N-GSM", through
     * [lookup] and returns the combined parsing. Unknown parts are skipped.
     */
    fun greek(code: String, lookup: (String) -> String?): String {
        val phrases = mutableListOf<String>()
        for (part in code.split(';', '/').map { it.trim() }.filter { it.isNotEmpty() }) {
            val expansion = lookupExpansion(part, lookup) ?: plainGreek(part) ?: continue
            val parsed = expansionFor(part, expansion)
            parsed.split(',').map { it.trim() }.filter { it.isNotEmpty() }.forEach { phrase ->
                if (phrase !in phrases) phrases += phrase
            }
        }
        return phrases.joinToString(", ")
    }

    /** Convenience when the caller already has the expansion for a single code. */
    fun greek(code: String, expansion: String?): String =
        if (expansion.isNullOrBlank()) plainGreek(code) ?: "" else greek(expansion)

    /**
     * Parses a Hebrew STEPBible code. Compound codes separated by "/" are handled in
     * order, so "HR/Ncfsa" becomes "preposition, noun, common, feminine, singular, absolute".
     */
    fun hebrew(code: String): String {
        val phrases = mutableListOf<String>()
        for (raw in code.split('/', ';')) {
            val part = raw.trim()
            if (part.isEmpty()) continue
            for (phrase in hebrewPart(part)) {
                if (phrase.isNotBlank() && phrase !in phrases) phrases += phrase
            }
        }
        return phrases.joinToString(", ")
    }

    /**
     * Picks the right parser for a language code ("he", "grc", ...), leaving room for
     * [lookup] to supply a Greek expansion. Returns null when nothing can be said.
     */
    fun describe(lang: String?, code: String, lookup: (String) -> String? = { null }): String? {
        val raw = code.trim()
        if (raw.isEmpty()) return null
        val parsed = if (lang == "he" || (lang == null && raw.firstOrNull() in listOf('H', 'A'))) {
            hebrew(raw).ifBlank { lookupExpansion(raw, lookup)?.let { greek(it) }.orEmpty() }
        } else {
            greek(raw, lookup).ifBlank { lookupExpansion(raw, lookup)?.let { greek(it) }.orEmpty() }
        }
        return parsed.ifBlank { null }
    }

    // ---- Greek ------------------------------------------------------------

    private fun expansionFor(code: String, expansion: String): String {
        // plainGreek values are already phrases, not "Key=Value" expansions.
        return if (expansion.contains('=')) greek(expansion) else expansion
    }

    private fun lookupExpansion(code: String, lookup: (String) -> String?): String? {
        lookup(code)?.let { return it }
        val upper = code.uppercase()
        if (upper != code) lookup(upper)?.let { return it }
        // Morph tables often omit the trailing refinements ("N-GSM-P", "N-GSM-T").
        var base = code
        while (base.contains('-')) {
            base = base.substringBeforeLast('-')
            lookup(base)?.let { return it }
        }
        return null
    }

    private fun plainGreek(code: String): String? = when (code.uppercase()) {
        "CONJ", "C" -> "conjunction"
        "PREP", "P" -> "preposition"
        "ADV" -> "adverb"
        "PRT" -> "particle"
        "INJ", "INTJ" -> "interjection"
        "NEG" -> "negative particle"
        else -> null
    }

    private fun stripParentheticals(text: String): String {
        val out = StringBuilder()
        var depth = 0
        for (char in text) {
            when (char) {
                '(' -> depth++
                ')' -> if (depth > 0) depth--
                else -> if (depth == 0) out.append(char)
            }
        }
        return out.toString()
    }

    private fun phrase(token: String): String? {
        val trimmed = token.trim()
        if (trimmed.isEmpty()) return null
        var value = if (trimmed.contains('=')) trimmed.substringAfter('=').trim() else trimmed
        value = value.substringBefore('(').trim().trim(';', ',').trim()
        if (value.isEmpty()) return null
        return when (value.lowercase()) {
            "1st", "first" -> "1st person"
            "2nd", "second" -> "2nd person"
            "3rd", "third" -> "3rd person"
            else -> value.lowercase().replace(Regex("\\s+"), " ")
        }
    }

    // ---- Hebrew -----------------------------------------------------------

    private fun hebrewPart(raw: String): List<String> {
        // H marks Hebrew, A marks Aramaic. They precede every part of a compound code.
        var code = raw
        if (code.length > 1 && (code[0] == 'H' || code[0] == 'A')) code = code.substring(1)
        if (code.isEmpty()) return emptyList()

        return when {
            code.startsWith("C") || code.startsWith("c") -> listOf("conjunction")
            code.startsWith("D") -> listOf("adverb")
            code.startsWith("R") -> buildList {
                add("preposition")
                if (code.length > 1 && code[1] == 'd') add("definite")
            }
            code.startsWith("Td") || code.startsWith("Ta") -> listOf("article")
            code.startsWith("To") -> listOf("object marker")
            code.startsWith("T") -> listOf(particle(code))
            code.startsWith("S") -> suffix(code)
            code.startsWith("N") -> nominal(code, "noun")
            code.startsWith("A") -> nominal(code, "adjective")
            code.startsWith("V") -> verb(code)
            code.startsWith("P") -> pronoun(code)
            else -> emptyList()
        }
    }

    private fun particle(code: String): String = when (code.getOrNull(1)) {
        'd', 'a' -> "article"
        'o' -> "object marker"
        'c' -> "conditional particle"
        'i' -> "interrogative particle"
        'r' -> "relative particle"
        'n' -> "negative particle"
        'j' -> "interjection"
        'm' -> "demonstrative particle"
        else -> "particle"
    }

    private fun suffix(code: String): List<String> = when {
        code.startsWith("Sp") -> {
            val out = mutableListOf("pronominal suffix")
            out += personGenderNumber(code.substring(2))
            out
        }
        code.startsWith("Sd") -> listOf("directional suffix")
        code.startsWith("Sh") -> listOf("paragogic he")
        code.startsWith("Sn") -> listOf("paragogic nun")
        else -> listOf("suffix")
    }

    private fun nominal(code: String, kind: String): List<String> {
        var rest = code.substring(1)
        val out = mutableListOf(kind)
        if (rest.isEmpty()) return out
        when (rest[0]) {
            'c' -> out += "common"
            'p' -> out += "proper"
            'g' -> out += "gentilic"
            'a' -> out += "adjective" // rare: AN...
            else -> return out
        }
        rest = rest.drop(1)
        if (rest.isNotEmpty()) {
            gender(rest[0])?.let { out += it }
            rest = rest.drop(1)
        }
        if (rest.isNotEmpty()) {
            number(rest[0])?.let { out += it }
            rest = rest.drop(1)
        }
        if (rest.isNotEmpty()) {
            state(rest[0])?.let { out += it }
        }
        return out
    }

    private fun pronoun(code: String): List<String> {
        var rest = code.substring(1)
        val out = mutableListOf("pronoun")
        if (rest.isNotEmpty()) {
            when (rest[0]) {
                'p' -> out += "personal"
                'd' -> out += "demonstrative"
                'r' -> out += "relative"
                'i' -> out += "interrogative"
                's' -> out += "possessive"
            }
            rest = rest.drop(1)
        }
        out += personGenderNumber(rest)
        return out
    }

    private fun verb(code: String): List<String> {
        if (code.length < 3) return emptyList()
        var rest = code.substring(1)
        val stem = when (rest[0]) {
            'q', 'Q' -> "qal"
            'N' -> "niphal"
            'p' -> "piel"
            'P' -> "pual"
            'h' -> "hiphil"
            'H' -> "hophal"
            't', 'M' -> "hithpael"
            'e' -> "shaphel"
            'a' -> "aphel"
            else -> return emptyList()
        }
        rest = rest.drop(1)
        if (rest.isEmpty()) return listOf("verb", stem)

        val formChar = rest[0]
        rest = rest.drop(1)
        val out = mutableListOf("verb", stem)

        when (formChar) {
            'p' -> out += "perfect"
            'i' -> out += "imperfect"
            'w' -> out += "consecutive imperfect"
            'v' -> out += "imperative"
            'q' -> out += "consecutive perfect"
            'c' -> out += "infinitive construct"
            'a' -> out += "infinitive absolute"
            'r' -> out += "participle"
            's' -> out += "participle passive"
            'n' -> out += "infinitive"
            else -> return out
        }

        when (formChar) {
            // Infinitives carry only a state after the form letter.
            'c', 'a', 'n' -> if (rest.isNotEmpty()) state(rest[0])?.let { out += it }
            // Participles carry gender + number (+ state), no person.
            'r', 's' -> {
                if (rest.isNotEmpty()) gender(rest[0])?.let { out += it }
                if (rest.length > 1) number(rest[1])?.let { out += it }
                if (rest.length > 2) state(rest[2])?.let { out += it }
            }
            // Finite forms carry person + gender + number.
            else -> out += personGenderNumber(rest)
        }
        return out
    }

    private fun personGenderNumber(rest: String): List<String> {
        var text = rest
        val out = mutableListOf<String>()
        if (text.isEmpty()) return out
        if (text[0].isDigit()) {
            when (text[0]) {
                '1' -> out += "1st person"
                '2' -> out += "2nd person"
                '3' -> out += "3rd person"
            }
            text = text.drop(1)
        }
        if (text.isNotEmpty()) {
            gender(text[0])?.let { out += it }
            text = text.drop(1)
        }
        if (text.isNotEmpty()) {
            number(text[0])?.let { out += it }
        }
        return out
    }

    private fun gender(char: Char): String? = when (char) {
        'm' -> "masculine"
        'f' -> "feminine"
        'c', 'b' -> "common"
        else -> null
    }

    private fun number(char: Char): String? = when (char) {
        's' -> "singular"
        'p' -> "plural"
        'd' -> "dual"
        else -> null
    }

    private fun state(char: Char): String? = when (char) {
        'a' -> "absolute"
        'c' -> "construct"
        'd' -> "determined"
        else -> null
    }

    // ---- Morphology search (Greek, from the occurrences table) -------------

    /** How many occurrences one parsing search shows at most. */
    const val SEARCH_LIMIT = 200

    /**
     * A Greek tense/voice/mood filter. Occurrence codes look like
     * "V-PAI-3S" (tense, voice, mood), so a blank field is a wildcard.
     */
    data class GreekFilter(
        val tense: String = "",
        val voice: String = "",
        val mood: String = "",
        val book: Int? = null
    ) {
        val isEmpty: Boolean get() = tense.isEmpty() && voice.isEmpty() && mood.isEmpty()

        fun sqlPattern(): String {
            val t = tense.ifEmpty { "_" }
            val v = voice.ifEmpty { "_" }
            val m = mood.ifEmpty { "_" }
            return "V-$t$v$m%"
        }
    }

    val tenses = listOf(
        "" to "Any tense",
        "P" to "Present",
        "I" to "Imperfect",
        "F" to "Future",
        "A" to "Aorist",
        "X" to "Perfect",
        "Y" to "Pluperfect"
    )

    val voices = listOf(
        "" to "Any voice",
        "A" to "Active",
        "M" to "Middle",
        "P" to "Passive",
        "E" to "Middle/passive",
        "D" to "Middle/passive"
    )

    val moods = listOf(
        "" to "Any mood",
        "I" to "Indicative",
        "D" to "Imperative",
        "S" to "Subjunctive",
        "O" to "Optative",
        "N" to "Infinitive",
        "P" to "Participle"
    )
}
