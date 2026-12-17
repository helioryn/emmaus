package com.btaylor.emmaus.data

import org.json.JSONArray
import org.json.JSONObject

/** A saved chain of passages the reader is following. */
data class SavedThread(
    val id: String,
    val title: String,
    val stops: List<TrailLocation>,
    val updatedAt: Long = 0L
)

/** JSON helpers shared by the app and the desktop preview. */
object Threads {
    fun toJson(thread: SavedThread): JSONObject {
        val stops = JSONArray()
        for (stop in thread.stops) {
            val item = JSONObject()
            item.put("book", stop.book)
            item.put("chapter", stop.chapter)
            stop.verse?.let { item.put("verse", it) }
            stops.put(item)
        }
        return JSONObject()
            .put("id", thread.id)
            .put("title", thread.title)
            .put("stops", stops)
            .put("updatedAt", thread.updatedAt)
    }

    fun fromJson(json: JSONObject): SavedThread? {
        val id = json.optString("id").takeIf { it.isNotBlank() } ?: return null
        val stops = mutableListOf<TrailLocation>()
        val array = json.optJSONArray("stops")
        if (array != null) {
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val book = item.optInt("book", -1)
                val chapter = item.optInt("chapter", -1)
                if (book <= 0 || chapter <= 0) continue
                val verse = if (item.has("verse")) item.optInt("verse", 0).takeIf { it > 0 } else null
                stops += TrailLocation(book, chapter, verse)
            }
        }
        return SavedThread(
            id = id,
            title = json.optString("title").ifBlank { "Thread" },
            stops = stops,
            updatedAt = json.optLong("updatedAt", 0L)
        )
    }

    fun toJsonArray(threads: Collection<SavedThread>): JSONArray {
        val array = JSONArray()
        for (thread in threads) array.put(toJson(thread))
        return array
    }

    fun fromJsonArray(array: JSONArray?): List<SavedThread> {
        if (array == null) return emptyList()
        val out = mutableListOf<SavedThread>()
        for (i in 0 until array.length()) {
            array.optJSONObject(i)?.let { fromJson(it) }?.let { out += it }
        }
        return out
    }
}
