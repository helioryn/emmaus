package com.btaylor.emmaus.data

import org.json.JSONArray
import org.json.JSONObject
import java.math.BigDecimal
import java.security.MessageDigest

/**
 * The cross-device Emmaus Sync document: a deterministic, versioned snapshot of
 * all personal study data, independent of the platform file format.
 *
 * Android and desktop keep `user.json`; macOS keeps `user.db`. Both map to and
 * from this shape. Merging is three-way (base snapshot, local, remote) with
 * line-level diff3 for text and field-level merge for structured records.
 */
object SyncDoc {
    const val FORMAT = "emmaus-sync-doc"
    const val VERSION = 1

    val COLLECTIONS = listOf(
        "notes", "highlights", "bookmarks", "noteTags", "history",
        "activityDays", "planDays", "pathProgress", "translationsUsed", "events",
        "milestones", "settings", "memoryVerses", "memoryReviewDays",
        "readingLog", "threads", "activeThreadId", "sermons", "sermonNotes",
        "searchHistory", "extras"
    )

    private val USER_JSON_KEYS = setOf(
        "notes", "noteTimes", "highlights", "bookmarks", "noteTags",
        "history", "activityDays", "translationsUsed", "planDays",
        "threads", "activeThreadId", "milestones", "milestoneSeen",
        "pathProgress", "settings", "sermons", "sermonNotes", "events",
        "memoryVerses", "memoryReviewDays", "readingLog", "searchHistory"
    )

    private val SECRET_PARTS = listOf("apikey", "secret", "token", "password")

    // Canonical Sync document

    fun empty(): JSONObject {
        val collections = JSONObject()
        for (name in COLLECTIONS) collections.put(name, JSONObject())
        return JSONObject()
            .put("format", FORMAT)
            .put("version", VERSION)
            .put("collections", collections)
    }

    fun collections(doc: JSONObject): JSONObject = doc.optJSONObject("collections") ?: JSONObject()

    fun collection(doc: JSONObject, name: String): JSONObject = collections(doc).optJSONObject(name) ?: JSONObject()

    fun putCollection(doc: JSONObject, name: String, value: JSONObject) {
        val cols = collections(doc)
        cols.put(name, value)
        doc.put("collections", cols)
    }

    fun sha256Hex(text: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun hash(doc: JSONObject): String = sha256Hex(canonical(doc))

    fun canonical(value: Any?): String {
        val sb = StringBuilder()
        writeCanonical(sb, value)
        return sb.toString()
    }

    private fun writeCanonical(sb: StringBuilder, value: Any?) {
        when (value) {
            null, JSONObject.NULL -> sb.append("null")
            is JSONObject -> {
                val keys = value.keys().asSequence().toList().sorted()
                sb.append('{')
                var first = true
                for (k in keys) {
                    if (!first) sb.append(',')
                    first = false
                    writeString(sb, k)
                    sb.append(':')
                    writeCanonical(sb, value.opt(k))
                }
                sb.append('}')
            }
            is JSONArray -> {
                sb.append('[')
                for (i in 0 until value.length()) {
                    if (i > 0) sb.append(',')
                    writeCanonical(sb, value.opt(i))
                }
                sb.append(']')
            }
            is String -> writeString(sb, value)
            is Boolean -> sb.append(value)
            is Number -> sb.append(numberString(value))
            else -> writeString(sb, value.toString())
        }
    }

    private fun numberString(n: Number): String {
        return when (n) {
            is Int, is Long, is Short, is Byte -> n.toLong().toString()
            is BigDecimal -> n.stripTrailingZeros().toPlainString()
            else -> {
                val d = n.toDouble()
                if (d.isFinite() && d == Math.rint(d) && Math.abs(d) < 9.007199254740992E15) {
                    d.toLong().toString()
                } else if (d.isFinite()) {
                    BigDecimal.valueOf(d).stripTrailingZeros().toPlainString()
                } else {
                    "0"
                }
            }
        }
    }

    private fun writeString(sb: StringBuilder, s: String) {
        sb.append('"')
        for (ch in s) {
            when (ch) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                else -> {
                    if (ch.code < 0x20) sb.append("\\u%04x".format(ch.code))
                    else sb.append(ch)
                }
            }
        }
        sb.append('"')
    }

    fun jsonEquals(a: Any?, b: Any?): Boolean {
        if (a == null || a == JSONObject.NULL) return b == null || b == JSONObject.NULL
        if (b == null || b == JSONObject.NULL) return false
        if (a is Number && b is Number) return canonical(a) == canonical(b)
        if (a is JSONObject && b is JSONObject) return canonical(a) == canonical(b)
        if (a is JSONArray && b is JSONArray) return canonical(a) == canonical(b)
        return a == b
    }

    fun deepCopy(value: Any?): Any? {
        return when (value) {
            null, JSONObject.NULL -> null
            is JSONObject -> {
                val out = JSONObject()
                for (k in value.keys()) out.put(k, deepCopy(value.opt(k)) ?: JSONObject.NULL)
                out
            }
            is JSONArray -> {
                val out = JSONArray()
                for (i in 0 until value.length()) out.put(deepCopy(value.opt(i)) ?: JSONObject.NULL)
                out
            }
            is String, is Boolean, is Number -> value
            else -> value.toString()
        }
    }

    private fun copyObject(src: JSONObject?): JSONObject {
        val out = JSONObject()
        if (src != null) {
            for (k in src.keys()) out.put(k, deepCopy(src.opt(k)) ?: JSONObject.NULL)
        }
        return out
    }

    private fun optStringOrNull(obj: JSONObject, key: String): String? {
        if (!obj.has(key) || obj.isNull(key)) return null
        return obj.optString(key)
    }

    private fun normalizedKey(book: Int, chapter: Int, verse: Int): String = "$book-$chapter-$verse"

    private fun readingLogKey(date: String, book: Int, chapter: Int): String = "$date-$book-$chapter"

    private fun JSONObject.allKeys(): List<String> = keys().asSequence().toList()

    private fun isSecretKey(key: String): Boolean {
        val normalized = key.lowercase().filter { it.isLetterOrDigit() }
        return SECRET_PARTS.any { normalized.contains(it) }
    }

    // user.json <-> Sync document

    fun fromUserJson(root: JSONObject): JSONObject {
        val doc = empty()
        val cols = collections(doc)

        val noteTimes = root.optJSONObject("noteTimes") ?: JSONObject()
        val notes = JSONObject()
        root.optJSONObject("notes")?.let { src ->
            for (k in src.keys()) {
                val updated = noteTimes.optLong(k, 0L)
                notes.put(k, JSONObject()
                    .put("body", src.optString(k))
                    .put("created", updated)
                    .put("updated", updated))
            }
        }
        cols.put("notes", notes)

        val highlights = JSONObject()
        root.optJSONObject("highlights")?.let { src ->
            for (k in src.keys()) highlights.put(k, JSONObject().put("color", src.optInt(k)))
        }
        cols.put("highlights", highlights)

        val bookmarks = JSONObject()
        root.optJSONObject("bookmarks")?.let { src ->
            for (k in src.keys()) if (src.optBoolean(k, false)) bookmarks.put(k, JSONObject())
        }
        cols.put("bookmarks", bookmarks)

        val noteTags = JSONObject()
        root.optJSONObject("noteTags")?.let { src ->
            for (k in src.keys()) {
                val tags = sortedTags(src.opt(k))
                if (tags.isNotEmpty()) noteTags.put(k, JSONObject().put("tags", JSONArray(tags)))
            }
        }
        cols.put("noteTags", noteTags)

        val history = JSONObject()
        root.optJSONObject("history")?.let { src ->
            for (k in src.keys()) history.put(k, JSONObject().put("lastRead", src.optLong(k)))
        }
        cols.put("history", history)

        val activity = JSONObject()
        root.optJSONObject("activityDays")?.let { src ->
            for (k in src.keys()) activity.put(k, JSONObject().put("last", src.optLong(k)))
        }
        cols.put("activityDays", activity)

        val planDays = JSONObject()
        root.optJSONObject("planDays")?.let { src ->
            for (k in src.keys()) planDays.put(k, JSONObject().put("completed", src.optLong(k)))
        }
        cols.put("planDays", planDays)

        cols.put("pathProgress", presenceMap(root.optJSONObject("pathProgress")))
        cols.put("translationsUsed", presenceMap(root.optJSONObject("translationsUsed")))

        val events = JSONObject()
        root.optJSONObject("events")?.let { src ->
            for (k in src.keys()) events.put(k, JSONObject().put("count", src.optInt(k)))
        }
        cols.put("events", events)

        val milestones = JSONObject()
        val seen = root.optJSONObject("milestoneSeen") ?: JSONObject()
        root.optJSONObject("milestones")?.let { src ->
            for (k in src.keys()) {
                milestones.put(k, JSONObject()
                    .put("earnedAt", src.optLong(k))
                    .put("seen", seen.optBoolean(k, false)))
            }
        }
        // A seen flag for an id whose earned timestamp is missing still matters.
        seen.keys().forEach { k ->
            if (!milestones.has(k) && seen.optBoolean(k, false)) {
                milestones.put(k, JSONObject().put("earnedAt", 0L).put("seen", true))
            }
        }
        cols.put("milestones", milestones)

        val settings = JSONObject()
        root.optJSONObject("settings")?.let { src ->
            for (k in src.keys()) {
                if (!isSecretKey(k)) settings.put(k, JSONObject().put("value", src.optString(k)))
            }
        }
        cols.put("settings", settings)

        val memory = JSONObject()
        root.optJSONObject("memoryVerses")?.let { src ->
            for (k in src.keys()) {
                val o = src.optJSONObject(k) ?: continue
                memory.put(k, deepCopy(o) as JSONObject)
            }
        }
        cols.put("memoryVerses", memory)

        val reviewDays = JSONObject()
        root.optJSONObject("memoryReviewDays")?.let { src ->
            for (k in src.keys()) reviewDays.put(k, JSONObject().put("reviewed", src.optLong(k)))
        }
        cols.put("memoryReviewDays", reviewDays)

        val readingLog = JSONObject()
        root.optJSONArray("readingLog")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val date = o.optString("date")
                val book = o.optInt("book", -1)
                val chapter = o.optInt("chapter", -1)
                if (date.isBlank() || book < 1 || chapter < 1) continue
                readingLog.put(readingLogKey(date, book, chapter), deepCopy(o) as JSONObject)
            }
        }
        cols.put("readingLog", readingLog)

        val threads = JSONObject()
        root.optJSONArray("threads")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("id").takeIf { it.isNotBlank() } ?: continue
                threads.put(id, deepCopy(o) as JSONObject)
            }
        }
        cols.put("threads", threads)

        val activeThread = JSONObject()
        val activeId = optStringOrNull(root, "activeThreadId")
        if (!activeId.isNullOrBlank()) {
            activeThread.put("value", JSONObject().put("value", activeId))
        }
        cols.put("activeThreadId", activeThread)

        val sermons = JSONObject()
        root.optJSONArray("sermons")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("id").takeIf { it.isNotBlank() } ?: continue
                sermons.put(id, deepCopy(o) as JSONObject)
            }
        }
        cols.put("sermons", sermons)

        val sermonNotes = JSONObject()
        root.optJSONArray("sermonNotes")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("id").takeIf { it.isNotBlank() } ?: continue
                sermonNotes.put(id, deepCopy(o) as JSONObject)
            }
        }
        cols.put("sermonNotes", sermonNotes)

        val searchHistory = JSONObject()
        root.optJSONArray("searchHistory")?.let { arr ->
            for (i in 0 until arr.length()) {
                val q = arr.optString(i)
                if (q.isNotBlank()) searchHistory.put(q, JSONObject())
            }
        }
        cols.put("searchHistory", searchHistory)

        val extras = JSONObject()
        for (k in root.keys()) {
            if (k !in USER_JSON_KEYS) {
                extras.put(k, JSONObject().put("value", deepCopy(root.opt(k)) ?: JSONObject.NULL))
            }
        }
        cols.put("extras", extras)

        return doc
    }

    private fun sortedTags(raw: Any?): List<String> {
        val out = LinkedHashSet<String>()
        when (raw) {
            is JSONArray -> for (i in 0 until raw.length()) {
                val t = raw.optString(i).trim()
                if (t.isNotEmpty()) out.add(t)
            }
            is Collection<*> -> for (item in raw) {
                val t = item?.toString()?.trim().orEmpty()
                if (t.isNotEmpty()) out.add(t)
            }
        }
        return out.sorted()
    }

    private fun presenceMap(src: JSONObject?): JSONObject {
        val out = JSONObject()
        if (src != null) {
            for (k in src.keys()) {
                val value = src.opt(k)
                if (value is Boolean) {
                    if (value) out.put(k, JSONObject())
                } else if (value != null && value != JSONObject.NULL) {
                    out.put(k, JSONObject())
                }
            }
        }
        return out
    }

    fun toUserJson(doc: JSONObject): JSONObject {
        val root = JSONObject()
        val cols = collections(doc)

        val notes = JSONObject()
        val noteTimes = JSONObject()
        cols.optJSONObject("notes")?.let { src ->
            for (k in src.keys()) {
                val o = src.optJSONObject(k) ?: continue
                notes.put(k, o.optString("body"))
                noteTimes.put(k, o.optLong("updated", o.optLong("created", 0L)))
            }
        }
        root.put("notes", notes)
        root.put("noteTimes", noteTimes)

        val highlights = JSONObject()
        cols.optJSONObject("highlights")?.let { src ->
            for (k in src.keys()) {
                val o = src.optJSONObject(k) ?: continue
                highlights.put(k, o.optInt("color"))
            }
        }
        root.put("highlights", highlights)

        val bookmarks = JSONObject()
        cols.optJSONObject("bookmarks")?.let { src ->
            for (k in src.keys()) bookmarks.put(k, true)
        }
        root.put("bookmarks", bookmarks)

        val noteTags = JSONObject()
        cols.optJSONObject("noteTags")?.let { src ->
            for (k in src.keys()) {
                val o = src.optJSONObject(k) ?: continue
                val tags = sortedTags(o.opt("tags"))
                if (tags.isNotEmpty()) noteTags.put(k, JSONArray(tags))
            }
        }
        root.put("noteTags", noteTags)

        val history = JSONObject()
        cols.optJSONObject("history")?.let { src ->
            for (k in src.keys()) history.put(k, src.optJSONObject(k)?.optLong("lastRead") ?: 0L)
        }
        root.put("history", history)

        val activity = JSONObject()
        cols.optJSONObject("activityDays")?.let { src ->
            for (k in src.keys()) activity.put(k, src.optJSONObject(k)?.optLong("last") ?: 0L)
        }
        root.put("activityDays", activity)

        val planDays = JSONObject()
        cols.optJSONObject("planDays")?.let { src ->
            for (k in src.keys()) planDays.put(k, src.optJSONObject(k)?.optLong("completed") ?: 0L)
        }
        root.put("planDays", planDays)

        root.put("pathProgress", boolMap(cols.optJSONObject("pathProgress")))
        root.put("translationsUsed", boolMap(cols.optJSONObject("translationsUsed")))

        val events = JSONObject()
        cols.optJSONObject("events")?.let { src ->
            for (k in src.keys()) events.put(k, src.optJSONObject(k)?.optInt("count") ?: 0)
        }
        root.put("events", events)

        val milestones = JSONObject()
        val milestoneSeen = JSONObject()
        cols.optJSONObject("milestones")?.let { src ->
            for (k in src.keys()) {
                val o = src.optJSONObject(k) ?: continue
                milestones.put(k, o.optLong("earnedAt"))
                if (o.optBoolean("seen", false)) milestoneSeen.put(k, true)
            }
        }
        root.put("milestones", milestones)
        root.put("milestoneSeen", milestoneSeen)

        val settings = JSONObject()
        cols.optJSONObject("settings")?.let { src ->
            for (k in src.keys()) {
                val o = src.optJSONObject(k) ?: continue
                settings.put(k, o.optString("value"))
            }
        }
        root.put("settings", settings)

        val memory = JSONObject()
        cols.optJSONObject("memoryVerses")?.let { src ->
            for (k in src.keys()) {
                val o = src.optJSONObject(k) ?: continue
                memory.put(k, deepCopy(o) ?: JSONObject.NULL)
            }
        }
        root.put("memoryVerses", memory)

        val reviewDays = JSONObject()
        cols.optJSONObject("memoryReviewDays")?.let { src ->
            for (k in src.keys()) reviewDays.put(k, src.optJSONObject(k)?.optLong("reviewed") ?: 0L)
        }
        root.put("memoryReviewDays", reviewDays)

        val readingLog = JSONArray()
        val logRecords = cols.optJSONObject("readingLog")
        if (logRecords != null) {
            val keys = logRecords.keys().asSequence().toList().sorted()
            for (k in keys) {
                logRecords.optJSONObject(k)?.let { readingLog.put(deepCopy(it)) }
            }
        }
        root.put("readingLog", readingLog)

        val threads = JSONArray()
        cols.optJSONObject("threads")?.let { src ->
            for (k in src.keys().asSequence().toList().sorted()) {
                src.optJSONObject(k)?.let { threads.put(deepCopy(it)) }
            }
        }
        root.put("threads", threads)

        val activeThread = cols.optJSONObject("activeThreadId")?.optJSONObject("value")?.optString("value")
        if (!activeThread.isNullOrBlank()) root.put("activeThreadId", activeThread)

        val sermons = JSONArray()
        cols.optJSONObject("sermons")?.let { src ->
            for (k in src.keys().asSequence().toList().sorted()) {
                src.optJSONObject(k)?.let { sermons.put(deepCopy(it)) }
            }
        }
        root.put("sermons", sermons)

        val sermonNotes = JSONArray()
        cols.optJSONObject("sermonNotes")?.let { src ->
            for (k in src.keys().asSequence().toList().sorted()) {
                src.optJSONObject(k)?.let { sermonNotes.put(deepCopy(it)) }
            }
        }
        root.put("sermonNotes", sermonNotes)

        val searchHistory = JSONArray()
        cols.optJSONObject("searchHistory")?.let { src ->
            for (k in src.keys()) if (k.isNotBlank()) searchHistory.put(k)
        }
        root.put("searchHistory", searchHistory)

        cols.optJSONObject("extras")?.let { src ->
            for (k in src.keys()) {
                val o = src.optJSONObject(k) ?: continue
                root.put(k, deepCopy(o.opt("value")) ?: JSONObject.NULL)
            }
        }
        return root
    }

    private fun boolMap(src: JSONObject?): JSONObject {
        val out = JSONObject()
        if (src != null) {
            for (k in src.keys()) out.put(k, true)
        }
        return out
    }

    // Three-way merge

    data class Conflict(
        val id: String,
        val collection: String,
        val key: String,
        val path: List<String>,
        val kind: String,
        val base: Any?,
        val local: Any?,
        val remote: Any?,
        val preview: String?
    )

    data class CollectionSummary(val added: Int, val changed: Int, val removed: Int)
    data class Summary(val added: Int, val changed: Int, val removed: Int, val conflicts: Int, val collections: Map<String, CollectionSummary>)

    data class Outcome(val doc: JSONObject, val conflicts: List<Conflict>, val summary: Summary)

    private val METADATA_NUMBERS = setOf(
        "updated", "created", "added", "lastRead", "earnedAt", "completed",
        "reviewed", "lastUsed", "last", "used"
    )
    private val ADDITIVE_NUMBERS = setOf("reads", "count")

    private class MergeCtx {
        val conflicts = ArrayList<Conflict>()
        fun add(collection: String, key: String, path: List<String>, kind: String, base: Any?, local: Any?, remote: Any?, preview: String?): Conflict {
            val c = Conflict("c${conflicts.size}", collection, key, path, kind, deepCopy(base), deepCopy(local), deepCopy(remote), preview)
            conflicts.add(c)
            return c
        }
    }

    fun merge(baseDoc: JSONObject?, localDoc: JSONObject, remoteDoc: JSONObject): Outcome {
        val ctx = MergeCtx()
        val merged = empty()
        val mergedCols = collections(merged)
        val baseCols = baseDoc?.let { collections(it) } ?: JSONObject()
        val localCols = collections(localDoc)
        val remoteCols = collections(remoteDoc)
        val collectionNames = LinkedHashSet<String>()
        collectionNames.addAll(COLLECTIONS)
        collectionNames.addAll(baseCols.allKeys())
        collectionNames.addAll(localCols.allKeys())
        collectionNames.addAll(remoteCols.allKeys())

        for (col in collectionNames.sorted()) {
            val outCol = JSONObject()
            val bCol = baseCols.optJSONObject(col)
            val lCol = localCols.optJSONObject(col)
            val rCol = remoteCols.optJSONObject(col)
            val keys = LinkedHashSet<String>()
            bCol?.let { keys.addAll(it.allKeys()) }
            lCol?.let { keys.addAll(it.allKeys()) }
            rCol?.let { keys.addAll(it.allKeys()) }
            for (key in keys.sorted()) {
                val b = bCol?.opt(key)
                val l = lCol?.opt(key)
                val r = rCol?.opt(key)
                val resolved = mergeRecord(col, key, b, l, r, ctx)
                if (resolved != null) outCol.put(key, resolved)
            }
            mergedCols.put(col, outCol)
        }
        val summary = summarize(localDoc, merged, ctx.conflicts.size)
        return Outcome(merged, ctx.conflicts.toList(), summary)
    }

    private fun mergeRecord(col: String, key: String, base: Any?, local: Any?, remote: Any?, ctx: MergeCtx): Any? {
        if (jsonEquals(local, remote)) return deepCopy(local)
        if (jsonEquals(local, base)) return deepCopy(remote)
        if (jsonEquals(remote, base)) return deepCopy(local)
        val b = normalize(base)
        val l = normalize(local)
        val r = normalize(remote)
        if (l == null && r != null) {
            // Local deleted, remote changed.
            ctx.add(col, key, emptyList(), "delete", b, l, r, null)
            return deepCopy(r)
        }
        if (r == null && l != null) {
            // Remote deleted, local changed.
            ctx.add(col, key, emptyList(), "delete", b, l, r, null)
            return deepCopy(l)
        }
        return mergeValue(col, key, b, l, r, emptyList(), ctx)
    }

    private fun normalize(value: Any?): Any? = if (value == null || value == JSONObject.NULL) null else value

    private fun mergeValue(col: String, key: String, base: Any?, local: Any?, remote: Any?, path: List<String>, ctx: MergeCtx): Any? {
        if (jsonEquals(local, remote)) return deepCopy(local)
        if (jsonEquals(local, base)) return deepCopy(remote)
        if (jsonEquals(remote, base)) return deepCopy(local)

        val field = path.lastOrNull()
        if (field != null && field in METADATA_NUMBERS && local is Number && remote is Number) {
            val l = local.toDouble()
            val r = remote.toDouble()
            val max = maxOf(l, r)
            return if (local is Int || local is Long) max.toLong() else max
        }
        if (field != null && field in ADDITIVE_NUMBERS && local is Number && remote is Number) {
            val b = (base as? Number)?.toLong() ?: 0L
            return local.toLong() + remote.toLong() - b
        }
        if (field == "tags" && isStringArrayOrNull(local) && isStringArrayOrNull(remote) && isStringArrayOrNull(base)) {
            return JSONArray(mergeTagSets(asStrings(base), asStrings(local), asStrings(remote)))
        }

        if (local == null || remote == null) {
            ctx.add(col, key, path, "delete", base, local, remote, null)
            return deepCopy(local ?: remote)
        }
        if (local is JSONObject && (base is JSONObject || base == null) && remote is JSONObject) {
            val out = JSONObject()
            val bObj = base as? JSONObject ?: JSONObject()
            val keys = LinkedHashSet<String>()
            keys.addAll(bObj.allKeys())
            keys.addAll(local.allKeys())
            keys.addAll(remote.allKeys())
            for (k in keys.sorted()) {
                val merged = mergeValue(col, key, normalize(bObj.opt(k)), normalize(local.opt(k)), normalize(remote.opt(k)), path + k, ctx)
                if (merged != null) out.put(k, merged)
            }
            return out
        }
        if (local is String && remote is String && (base is String || base == null)) {
            val baseText = base as? String ?: ""
            val result = SyncDiff3.merge(baseText, local, remote)
            if (result.conflicts == 0) return result.text
            ctx.add(col, key, path, "text", baseText, local, remote, result.text)
            return local
        }
        ctx.add(col, key, path, "value", base, local, remote, null)
        return deepCopy(local)
    }

    private fun isStringArrayOrNull(value: Any?): Boolean {
        if (value == null) return true
        if (value !is JSONArray) return false
        for (i in 0 until value.length()) if (value.opt(i) !is String) return false
        return true
    }

    private fun asStrings(value: Any?): Set<String> {
        val out = LinkedHashSet<String>()
        if (value is JSONArray) {
            for (i in 0 until value.length()) (value.opt(i) as? String)?.let { out.add(it) }
        }
        return out
    }

    /** Three-way merge of tag sets: additions union, removals propagate unless the other side re-added. */
    private fun mergeTagSets(base: Set<String>, local: Set<String>, remote: Set<String>): List<String> {
        val all = (base + local + remote).sorted()
        val out = ArrayList<String>()
        for (item in all) {
            val inB = item in base
            val inL = item in local
            val inR = item in remote
            val keep = when {
                inL == inR -> inL
                inL == inB -> inR
                inR == inB -> inL
                else -> inL || inR
            }
            if (keep) out.add(item)
        }
        return out
    }

    private fun summarize(localDoc: JSONObject, merged: JSONObject, conflictCount: Int): Summary {
        val lCols = collections(localDoc)
        val mCols = collections(merged)
        var added = 0
        var changed = 0
        var removed = 0
        val per = LinkedHashMap<String, CollectionSummary>()
        val names = LinkedHashSet<String>()
        names.addAll(lCols.allKeys())
        names.addAll(mCols.allKeys())
        for (name in names.sorted()) {
            val l = lCols.optJSONObject(name) ?: JSONObject()
            val m = mCols.optJSONObject(name) ?: JSONObject()
            var a = 0
            var c = 0
            var r = 0
            val keys = LinkedHashSet<String>()
            keys.addAll(l.allKeys())
            keys.addAll(m.allKeys())
            for (k in keys) {
                val lv = l.opt(k)
                val mv = m.opt(k)
                val inL = l.has(k)
                val inM = m.has(k)
                if (!inL && inM) a++
                else if (inL && !inM) r++
                else if (inL && inM && !jsonEquals(lv, mv)) c++
            }
            per[name] = CollectionSummary(a, c, r)
            added += a
            changed += c
            removed += r
        }
        return Summary(added, changed, removed, conflictCount, per)
    }

    /** Applies a user's resolution for one conflict to the merged document. */
    fun applyResolution(doc: JSONObject, conflict: Conflict, choice: String, customText: String? = null) {
        val value: Any? = when (choice) {
            "local" -> deepCopy(conflict.local)
            "remote" -> deepCopy(conflict.remote)
            "custom" -> customText
            "preview" -> conflict.preview
            else -> deepCopy(conflict.local)
        }
        val cols = collections(doc)
        val col = cols.optJSONObject(conflict.collection) ?: JSONObject().also { cols.put(conflict.collection, it) }
        if (conflict.path.isEmpty()) {
            if (value == null || value == JSONObject.NULL) col.remove(conflict.key)
            else col.put(conflict.key, value)
            return
        }
        val record = col.optJSONObject(conflict.key) ?: JSONObject().also { col.put(conflict.key, it) }
        setAtPath(record, conflict.path, value)
    }

    private fun setAtPath(obj: JSONObject, path: List<String>, value: Any?) {
        var cur = obj
        for (i in 0 until path.size - 1) {
            val key = path[i]
            val next = cur.optJSONObject(key) ?: JSONObject().also { cur.put(key, it) }
            cur = next
        }
        val leaf = path.last()
        if (value == null || value == JSONObject.NULL) cur.remove(leaf)
        else cur.put(leaf, value)
    }

    /** Builds the merged document after resolving conflicts in order. */
    fun applyResolutions(
        doc: JSONObject,
        conflicts: List<Conflict>,
        resolutions: Map<String, Pair<String, String?>>
    ): JSONObject {
        val out = deepCopy(doc) as JSONObject
        for (c in conflicts) {
            val (choice, custom) = resolutions[c.id] ?: ("local" to null)
            applyResolution(out, c, choice, custom)
        }
        return out
    }
}
