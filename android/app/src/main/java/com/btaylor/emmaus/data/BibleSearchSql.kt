package com.btaylor.emmaus.data

/**
 * SQL and pure matching helpers behind [BibleDb]'s one-box search.
 *
 * Kept free of Android imports so the exact SQL and hit-merging rules can be
 * exercised by JVM unit tests against a temporary SQLite database (Android's
 * `rawQuery` only accepts string selection arguments, which is why book scope
 * casts its parameter to INTEGER inside SQL instead of relying on an integer
 * Java binding).
 */
object BibleSearchSql {
    const val FTS_FETCH_LIMIT = 350
    private const val MAX_LITERAL_TERMS = 8

    data class Query(val sql: String, val args: Array<String>)

    data class PlainVerse(
        val book: Int,
        val chapter: Int,
        val verse: Int,
        val text: String,
        val plain: String
    )

    fun hasVerseQuery(translation: String, book: Int, chapter: Int, verse: Int): Query = Query(
        "SELECT 1 FROM verses WHERE translation=? AND book=? AND chapter=? AND verse=? LIMIT 1",
        arrayOf(translation, book.toString(), chapter.toString(), verse.toString())
    )

    fun fullTextQuery(expression: String, translation: String, scope: SearchScope): Query {
        val args = mutableListOf(expression, translation)
        val sql = StringBuilder(
            "SELECT book,chapter,verse,text, " +
                "snippet(search,'⟦','⟧','…',-1,14) AS snip, " +
                "matchinfo(search,'pcx') AS mi " +
                "FROM search WHERE search MATCH ? AND translation=?"
        )
        appendScope(sql, args, scope, "book")
        sql.append(" LIMIT ").append(FTS_FETCH_LIMIT)
        return Query(sql.toString(), args.toTypedArray())
    }

    /**
     * Literal terms for the LIKE fallback. Unlike the FTS expression, this
     * keeps punctuation such as `%` and `_` as literal characters (they are
     * escaped for LIKE), so "50%" finds "50%" and not "500".
     */
    fun literalLikeTerms(raw: String): List<String> {
        val terms = SearchQuery.tokenize(raw).mapNotNull { token ->
            when (token) {
                is SearchQuery.Token.Word -> token.text.trim().takeIf { it.isNotEmpty() }
                is SearchQuery.Token.Phrase -> token.text.trim().takeIf { it.isNotEmpty() }
                is SearchQuery.Token.Op -> null
            }
        }.distinct()
        if (terms.isNotEmpty()) return terms
        return SearchQuery.sanitize(raw, allowSpaces = true)?.let { listOf(it) } ?: emptyList()
    }

    fun literalQuery(
        terms: List<String>,
        translation: String,
        scope: SearchScope,
        limit: Int
    ): Query? {
        if (terms.isEmpty() || limit <= 0) return null
        val sql = StringBuilder("SELECT book,chapter,verse,text FROM verses WHERE translation=?")
        val args = mutableListOf(translation)
        for (term in terms.take(MAX_LITERAL_TERMS)) {
            sql.append(" AND text LIKE ? ESCAPE '\\'")
            args += "%${escapeLike(term)}%"
        }
        appendScope(sql, args, scope, "book")
        sql.append(" ORDER BY book,chapter,verse LIMIT ?")
        args += limit.toString()
        return Query(sql.toString(), args.toTypedArray())
    }

    /**
     * Commentary entries whose body mentions every term in [query], with LIKE
     * wildcards escaped so "100%" and "gr_ce" are literal characters. When
     * [work] is given, only that commentary work is searched; null searches
     * every bundled work.
     */
    fun commentaryQuery(query: String, limit: Int, work: String? = null): Query? {
        val terms = literalLikeTerms(query)
        if (terms.isEmpty() || limit <= 0) return null
        val used = terms.take(MAX_LITERAL_TERMS)
        val clauses = mutableListOf<String>()
        val args = mutableListOf<String>()
        if (work != null) {
            clauses += "work = ?"
            args += work
        }
        used.forEach { term ->
            clauses += "body LIKE ? ESCAPE '\\'"
            args += "%${escapeLike(term)}%"
        }
        args += limit.toString()
        return Query(
            "SELECT work,book,chapter,verse_start,verse_end,body FROM commentaries " +
                "WHERE ${clauses.joinToString(" AND ")} ORDER BY book,chapter,verse_start LIMIT ?",
            args.toTypedArray()
        )
    }

    /**
     * Dictionary entries matching every term in [query] (terms may match the
     * headword or body), with LIKE wildcards escaped. A blank query still
     * lists entries alphabetically for the Dictionary screen.
     */
    fun dictionaryQuery(query: String, source: String?, limit: Int): Query? {
        val terms = if (query.isBlank()) listOf("") else literalLikeTerms(query)
        if (terms.isEmpty() || limit <= 0) return null
        val used = terms.take(MAX_LITERAL_TERMS)
        val predicates = used.joinToString(" AND ") {
            "(headword LIKE ? ESCAPE '\\' OR body LIKE ? ESCAPE '\\')"
        }
        val args = mutableListOf<String>()
        for (term in used) {
            val pattern = "%${escapeLike(term)}%"
            args += pattern
            args += pattern
        }
        val sql = StringBuilder("SELECT id,source,headword,body FROM dictionary WHERE $predicates")
        if (!source.isNullOrBlank()) {
            sql.append(" AND source=?")
            args += source
        }
        sql.append(
            " ORDER BY CASE WHEN headword LIKE ? ESCAPE '\\' THEN 0 ELSE 1 END, " +
                "LENGTH(headword), headword LIMIT ?"
        )
        args += "${escapeLike(used.first())}%"
        args += limit.toString()
        return Query(sql.toString(), args.toTypedArray())
    }

    private fun appendScope(
        sql: StringBuilder,
        args: MutableList<String>,
        scope: SearchScope,
        column: String
    ) {
        when (scope.kind) {
            SearchScopeKind.ALL -> Unit
            SearchScopeKind.OLD -> sql.append(" AND $column<=39")
            SearchScopeKind.NEW -> sql.append(" AND $column>=40")
            SearchScopeKind.BOOK -> {
                // Android binds selectionArgs as strings, and the FTS book
                // column stores integers. Casting the parameter keeps the
                // comparison numeric so FTS ranking and OR semantics survive.
                sql.append(" AND $column=CAST(? AS INTEGER)")
                args += (scope.book ?: 0).toString()
            }
        }
    }

    fun escapeLike(term: String): String = term
        .replace("\\", "\\\\")
        .replace("%", "\\%")
        .replace("_", "\\_")

    fun highlight(text: String, terms: List<String>): String {
        var out = text
        for (term in terms) {
            if (term.isEmpty()) continue
            out = Regex(Regex.escape(term), RegexOption.IGNORE_CASE).replace(out) { "⟦${it.value}⟧" }
        }
        return out
    }

    fun foldedNeedles(raw: String): List<String> {
        var needles = literalLikeTerms(raw)
            .map { SearchQuery.plain(it) }
            .filter { it.isNotEmpty() }
        if (needles.isEmpty()) {
            val phrase = SearchQuery.plain(raw)
            if (phrase.isNotEmpty()) needles = listOf(phrase)
        }
        return needles
    }

    /** Matches an unpointed query against pointed Hebrew, Greek or Arabic. */
    fun foldedHits(
        raw: String,
        verses: List<PlainVerse>,
        scope: SearchScope,
        limit: Int,
        translation: String = ""
    ): List<SearchHit> {
        val needles = foldedNeedles(raw)
        if (needles.isEmpty() || limit <= 0) return emptyList()
        val out = mutableListOf<SearchHit>()
        for (verse in verses) {
            if (!scope.matches(verse.book)) continue
            if (needles.all { verse.plain.contains(it) }) {
                out += SearchHit(
                    book = verse.book,
                    chapter = verse.chapter,
                    verse = verse.verse,
                    text = verse.text,
                    snippet = verse.text,
                    score = 1.0,
                    translation = translation
                )
                if (out.size >= limit) break
            }
        }
        return out
    }

    /**
     * Unions hit lists in priority order (FTS relevance hits first, then
     * literal, then folded matches), deduplicating by verse. The first hit for
     * a verse keeps its score and position, but a snippet with ⟦ ⟧ markers is
     * preferred when another list has one. The union is re-sorted by score and
     * then canonically so merging never disturbs FTS ranking.
     */
    fun mergeSearchHits(groups: List<List<SearchHit>>, limit: Int): List<SearchHit> {
        if (limit <= 0) return emptyList()
        val merged = LinkedHashMap<String, SearchHit>()
        for (hits in groups) {
            for (hit in hits) {
                val key = "${hit.book}-${hit.chapter}-${hit.verse}"
                val existing = merged[key]
                merged[key] = when {
                    existing == null -> hit
                    existing.snippet.contains('⟦') -> existing
                    hit.snippet.contains('⟦') -> existing.copy(snippet = hit.snippet)
                    else -> existing
                }
            }
        }
        return merged.values
            .sortedWith(
                compareByDescending<SearchHit> { it.score }
                    .thenBy { it.book }
                    .thenBy { it.chapter }
                    .thenBy { it.verse }
            )
            .take(limit)
    }
}
