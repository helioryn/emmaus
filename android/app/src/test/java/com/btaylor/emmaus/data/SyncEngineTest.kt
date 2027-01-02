package com.btaylor.emmaus.data

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncEngineTest {
    // Diff3

    @Test fun diff3CleanNonOverlappingEdits() {
        val base = "Line one\nLine two\nLine three\nLine four\n"
        val local = "Line one\nLine two (mine)\nLine three\nLine four\n"
        val remote = "Line one\nLine two\nLine three (theirs)\nLine four\n"
        val r = SyncDiff3.merge(base, local, remote)
        assertEquals(0, r.conflicts)
        assertEquals("Line one\nLine two (mine)\nLine three (theirs)\nLine four\n", r.text)
    }

    @Test fun diff3IdenticalChangeCollapses() {
        val base = "a\nb\nc\n"
        val local = "a\nB\nc\n"
        val remote = "a\nB\nc\n"
        val r = SyncDiff3.merge(base, local, remote)
        assertEquals(0, r.conflicts)
        assertEquals(local, r.text)
    }

    @Test fun diff3OneSideUnchangedTakesOther() {
        val base = "a\nb\n"
        assertEquals("a\nb\nc\n", SyncDiff3.merge(base, base, "a\nb\nc\n").text)
        assertEquals("x\na\nb\n", SyncDiff3.merge(base, "x\na\nb\n", base).text)
    }

    @Test fun diff3BothInsertAtDifferentPlaces() {
        val base = "one\ntwo\nthree\n"
        val local = "zero\none\ntwo\nthree\n"
        val remote = "one\ntwo\nthree\nfour\n"
        val r = SyncDiff3.merge(base, local, remote)
        assertEquals(0, r.conflicts)
        assertEquals("zero\none\ntwo\nthree\nfour\n", r.text)
    }

    @Test fun diff3SameLineConflictCarriesMarkers() {
        val base = "Title\nBody line\n"
        val local = "Title\nBody local\n"
        val remote = "Title\nBody remote\n"
        val r = SyncDiff3.merge(base, local, remote)
        assertEquals(1, r.conflicts)
        assertTrue(r.text.contains("<<<<<<< yours"))
        assertTrue(r.text.contains("Body local"))
        assertTrue(r.text.contains("======="))
        assertTrue(r.text.contains("Body remote"))
        assertTrue(r.text.contains(">>>>>>> theirs"))
    }

    // Sync document mapping

    private fun sampleUserJson(): JSONObject {
        val root = JSONObject()
        root.put("notes", JSONObject().put("43-1-1", "In the beginning").put("19-23-1", "The Lord is my shepherd"))
        root.put("noteTimes", JSONObject().put("43-1-1", 1000L).put("19-23-1", 2000L))
        root.put("highlights", JSONObject().put("43-1-1", 2).put("19-23-1", 0))
        root.put("bookmarks", JSONObject().put("43-1-1", true))
        root.put("noteTags", JSONObject().put("43-1-1", JSONArray().put("creation").put("logos")))
        root.put("history", JSONObject().put("43-1", 1234L))
        root.put("activityDays", JSONObject().put("2027-01-01", 5000L))
        root.put("planDays", JSONObject().put("theme-anxiety:1", 6000L))
        root.put("pathProgress", JSONObject().put("emmaus-road:0", true))
        root.put("translationsUsed", JSONObject().put("BSB", true))
        root.put("events", JSONObject().put("wordStudy", 3))
        root.put("milestones", JSONObject().put("first-note", 7000L))
        root.put("milestoneSeen", JSONObject().put("first-note", true))
        root.put("settings", JSONObject().put("theme", "parchment").put("apiKey", "do-not-sync"))
        root.put("memoryVerses", JSONObject().put("43-1-1", JSONObject()
            .put("book", 43).put("chapter", 1).put("verse", 1).put("translation", "BSB")
            .put("added", 8000L).put("due", "2027-01-01").put("intervalDays", 0)
            .put("reps", 0).put("lapses", 0)))
        root.put("memoryReviewDays", JSONObject().put("2027-01-01", 9000L))
        root.put("readingLog", JSONArray().put(JSONObject()
            .put("date", "2027-01-01").put("book", 43).put("chapter", 1)
            .put("source", "reader").put("added", 9100L)))
        root.put("threads", JSONArray().put(JSONObject()
            .put("id", "t1").put("title", "Thread one").put("updatedAt", 9200L)
            .put("stops", JSONArray().put(JSONObject().put("book", 43).put("chapter", 1).put("verse", 1)))))
        root.put("activeThreadId", "t1")
        root.put("sermons", JSONArray().put(SermonBuilder.toJson(Sermon(
            id = "s1", title = "Test sermon", bigIdea = "God speaks", updated = 1234.5))))
        root.put("sermonNotes", JSONArray().put(SermonNotes.toJson(SermonNote(
            id = "n1", title = "Sunday", entries = listOf(SermonNoteEntry(id = "e1", text = "Grace", created = 50L)),
            updated = 4321.0))))
        root.put("searchHistory", JSONArray().put("logos"))
        root.put("futureKey", JSONObject().put("kept", true))
        return root
    }

    @Test fun userJsonRoundTripsThroughSyncDoc() {
        val original = sampleUserJson()
        val doc = SyncDoc.fromUserJson(original)
        assertEquals(SyncDoc.FORMAT, doc.getString("format"))
        assertFalse(SyncDoc.collection(doc, "settings").has("apiKey"))
        assertEquals("parchment", SyncDoc.collection(doc, "settings").getJSONObject("theme").getString("value"))
        val back = SyncDoc.toUserJson(doc)
        assertEquals("In the beginning", back.getJSONObject("notes").getString("43-1-1"))
        assertEquals(1000L, back.getJSONObject("noteTimes").getLong("43-1-1"))
        assertEquals(2, back.getJSONObject("highlights").getInt("43-1-1"))
        assertTrue(back.getJSONObject("bookmarks").getBoolean("43-1-1"))
        assertEquals(listOf("creation", "logos"), back.getJSONObject("noteTags").getJSONArray("43-1-1").let {
            (0 until it.length()).map { i -> it.getString(i) }
        })
        assertEquals(1234L, back.getJSONObject("history").getLong("43-1"))
        assertEquals(5000L, back.getJSONObject("activityDays").getLong("2027-01-01"))
        assertEquals(6000L, back.getJSONObject("planDays").getLong("theme-anxiety:1"))
        assertTrue(back.getJSONObject("pathProgress").getBoolean("emmaus-road:0"))
        assertTrue(back.getJSONObject("translationsUsed").getBoolean("BSB"))
        assertEquals(3, back.getJSONObject("events").getInt("wordStudy"))
        assertEquals(7000L, back.getJSONObject("milestones").getLong("first-note"))
        assertTrue(back.getJSONObject("milestoneSeen").getBoolean("first-note"))
        assertEquals(8000L, back.getJSONObject("memoryVerses").getJSONObject("43-1-1").getLong("added"))
        assertEquals(9000L, back.getJSONObject("memoryReviewDays").getLong("2027-01-01"))
        assertEquals(1, back.getJSONArray("readingLog").length())
        assertEquals(1, back.getJSONArray("threads").length())
        assertEquals("t1", back.getString("activeThreadId"))
        assertEquals("Test sermon", back.getJSONArray("sermons").getJSONObject(0).getString("title"))
        assertEquals("Sunday", back.getJSONArray("sermonNotes").getJSONObject(0).getString("title"))
        assertEquals("Grace", back.getJSONArray("sermonNotes").getJSONObject(0).getJSONArray("entries").getJSONObject(0).getString("text"))
        assertEquals("logos", back.getJSONArray("searchHistory").getString(0))
        assertTrue(back.getJSONObject("futureKey").getBoolean("kept"))
        // A second round trip is stable.
        assertEquals(SyncDoc.canonical(doc), SyncDoc.canonical(SyncDoc.fromUserJson(back)))
    }

    @Test fun snapshotHashIsStableAndContentSensitive() {
        val a = SyncDoc.fromUserJson(sampleUserJson())
        val b = SyncDoc.fromUserJson(sampleUserJson())
        assertEquals(SyncDoc.hash(a), SyncDoc.hash(b))
        val root = sampleUserJson()
        root.getJSONObject("notes").put("43-1-1", "Changed")
        val c = SyncDoc.fromUserJson(root)
        assertTrue(SyncDoc.hash(a) != SyncDoc.hash(c))
    }

    // Merge

    private fun docWithNote(key: String, body: String, updated: Long): JSONObject {
        val doc = SyncDoc.empty()
        SyncDoc.collection(doc, "notes").put(key, JSONObject().put("body", body).put("created", updated).put("updated", updated))
        return doc
    }

    @Test fun mergeTakesNonOverlappingRecordChangesFromBothSides() {
        val base = docWithNote("43-1-1", "A", 1)
        SyncDoc.collection(base, "notes").put("19-23-1", JSONObject().put("body", "B").put("created", 1).put("updated", 1))
        val local = SyncDoc.deepCopy(base) as JSONObject
        SyncDoc.collection(local, "notes").getJSONObject("43-1-1").put("body", "A edited").put("updated", 2L)
        val remote = SyncDoc.deepCopy(base) as JSONObject
        SyncDoc.collection(remote, "notes").getJSONObject("19-23-1").put("body", "B edited").put("updated", 2L)
        val out = SyncDoc.merge(base, local, remote)
        assertEquals(0, out.conflicts.size)
        assertEquals("A edited", SyncDoc.collection(out.doc, "notes").getJSONObject("43-1-1").getString("body"))
        assertEquals("B edited", SyncDoc.collection(out.doc, "notes").getJSONObject("19-23-1").getString("body"))
        assertEquals(1, out.summary.changed)
        assertEquals(0, out.summary.added)
        assertEquals(0, out.summary.removed)
    }

    @Test fun mergeDiffsTextLinesAndResolvesRealConflicts() {
        val base = docWithNote("43-1-1", "Title\nLine 2\nLine 3\n", 1)
        val local = SyncDoc.deepCopy(base) as JSONObject
        SyncDoc.collection(local, "notes").getJSONObject("43-1-1").put("body", "My title\nLine 2\nLine 3\n").put("updated", 5L)
        val remote = SyncDoc.deepCopy(base) as JSONObject
        SyncDoc.collection(remote, "notes").getJSONObject("43-1-1").put("body", "Title\nLine 2\nTheir line 3\n").put("updated", 6L)
        val clean = SyncDoc.merge(base, local, remote)
        assertEquals(0, clean.conflicts.size)
        assertEquals("My title\nLine 2\nTheir line 3\n", SyncDoc.collection(clean.doc, "notes").getJSONObject("43-1-1").getString("body"))
        assertEquals(6L, SyncDoc.collection(clean.doc, "notes").getJSONObject("43-1-1").getLong("updated"))

        // Both change the same line.
        SyncDoc.collection(remote, "notes").getJSONObject("43-1-1").put("body", "Their title\nLine 2\nLine 3\n")
        val conflicted = SyncDoc.merge(base, local, remote)
        assertEquals(1, conflicted.conflicts.size)
        val conflict = conflicted.conflicts[0]
        assertEquals("notes", conflict.collection)
        assertEquals("43-1-1", conflict.key)
        assertEquals(listOf("body"), conflict.path)
        assertEquals("text", conflict.kind)
        assertTrue(conflict.preview!!.contains("<<<<<<< yours"))
        val resolvedRemote = SyncDoc.applyResolutions(conflicted.doc, conflicted.conflicts, mapOf(conflict.id to ("remote" to null)))
        assertEquals("Their title\nLine 2\nLine 3\n", SyncDoc.collection(resolvedRemote, "notes").getJSONObject("43-1-1").getString("body"))
        val resolvedCustom = SyncDoc.applyResolutions(conflicted.doc, conflicted.conflicts, mapOf(conflict.id to ("custom" to "My title\nMy line 2\nLine 3\n")))
        assertEquals("My title\nMy line 2\nLine 3\n", SyncDoc.collection(resolvedCustom, "notes").getJSONObject("43-1-1").getString("body"))
    }

    @Test fun mergePropagatesDeletionsAndFlagsDeleteVsEdit() {
        val base = docWithNote("43-1-1", "A", 1)
        SyncDoc.collection(base, "highlights").put("43-1-1", JSONObject().put("color", 1))
        val local = SyncDoc.deepCopy(base) as JSONObject
        SyncDoc.collection(local, "notes").remove("43-1-1")
        SyncDoc.collection(local, "highlights").remove("43-1-1")
        val remote = SyncDoc.deepCopy(base) as JSONObject
        val deleted = SyncDoc.merge(base, local, remote)
        assertEquals(0, deleted.conflicts.size)
        assertFalse(SyncDoc.collection(deleted.doc, "notes").has("43-1-1"))
        assertFalse(SyncDoc.collection(deleted.doc, "highlights").has("43-1-1"))
        assertEquals(0, deleted.summary.removed)
        assertEquals(0, deleted.summary.changed)

        // Remote edits while local deleted: conflict, resolved by choosing a side.
        SyncDoc.collection(remote, "notes").getJSONObject("43-1-1").put("body", "Edited remotely").put("updated", 9L)
        val conflictOut = SyncDoc.merge(base, local, remote)
        assertEquals(1, conflictOut.conflicts.size)
        val c = conflictOut.conflicts[0]
        assertEquals("delete", c.kind)
        assertTrue(c.path.isEmpty())
        val keepRemote = SyncDoc.applyResolutions(conflictOut.doc, conflictOut.conflicts, mapOf(c.id to ("remote" to null)))
        assertEquals("Edited remotely", SyncDoc.collection(keepRemote, "notes").getJSONObject("43-1-1").getString("body"))
        val keepDelete = SyncDoc.applyResolutions(conflictOut.doc, conflictOut.conflicts, mapOf(c.id to ("local" to null)))
        assertFalse(SyncDoc.collection(keepDelete, "notes").has("43-1-1"))
    }

    @Test fun mergeUnionsTagsAndLogsAndAddsBothSides() {
        val base = SyncDoc.empty()
        SyncDoc.collection(base, "noteTags").put("43-1-1", JSONObject().put("tags", JSONArray().put("creation")))
        SyncDoc.collection(base, "readingLog").put("2027-01-01-43-1", JSONObject().put("date", "2027-01-01").put("book", 43).put("chapter", 1).put("source", "reader").put("added", 1L))
        val local = SyncDoc.deepCopy(base) as JSONObject
        SyncDoc.collection(local, "noteTags").getJSONObject("43-1-1").put("tags", JSONArray().put("creation").put("logos"))
        SyncDoc.collection(local, "readingLog").put("2027-01-02-43-2", JSONObject().put("date", "2027-01-02").put("book", 43).put("chapter", 2).put("source", "reader").put("added", 2L))
        val remote = SyncDoc.deepCopy(base) as JSONObject
        SyncDoc.collection(remote, "noteTags").getJSONObject("43-1-1").put("tags", JSONArray().put("creation").put("prayer"))
        SyncDoc.collection(remote, "readingLog").put("2027-01-03-43-3", JSONObject().put("date", "2027-01-03").put("book", 43).put("chapter", 3).put("source", "manual").put("added", 3L))
        val out = SyncDoc.merge(base, local, remote)
        assertEquals(0, out.conflicts.size)
        val tags = SyncDoc.collection(out.doc, "noteTags").getJSONObject("43-1-1").getJSONArray("tags")
        assertEquals(listOf("creation", "logos", "prayer"), (0 until tags.length()).map { tags.getString(it) })
        assertEquals(3, SyncDoc.collection(out.doc, "readingLog").length())

        // Remote removal of a tag propagates when local did not change it.
        val remote2 = SyncDoc.deepCopy(base) as JSONObject
        SyncDoc.collection(remote2, "noteTags").remove("43-1-1")
        val out2 = SyncDoc.merge(base, SyncDoc.deepCopy(base) as JSONObject, remote2)
        assertFalse(SyncDoc.collection(out2.doc, "noteTags").has("43-1-1"))
    }

    @Test fun mergeHandlesAddAddAndFieldDefaults() {
        val base = SyncDoc.empty()
        val local = SyncDoc.empty()
        val remote = SyncDoc.empty()
        SyncDoc.collection(local, "settings").put("theme", JSONObject().put("value", "sepia"))
        SyncDoc.collection(remote, "settings").put("theme", JSONObject().put("value", "night"))
        val out = SyncDoc.merge(base, local, remote)
        assertEquals(1, out.conflicts.size)
        assertEquals("settings", out.conflicts[0].collection)
        assertEquals(listOf("value"), out.conflicts[0].path)
        val chosen = SyncDoc.applyResolutions(out.doc, out.conflicts, mapOf(out.conflicts[0].id to ("remote" to null)))
        assertEquals("night", SyncDoc.collection(chosen, "settings").getJSONObject("theme").getString("value"))

        // Events counts add deltas; settings on separate devices merge cleanly.
        val b = SyncDoc.empty()
        SyncDoc.collection(b, "events").put("wordStudy", JSONObject().put("count", 2))
        val l = SyncDoc.deepCopy(b) as JSONObject
        SyncDoc.collection(l, "events").getJSONObject("wordStudy").put("count", 3)
        val r = SyncDoc.deepCopy(b) as JSONObject
        SyncDoc.collection(r, "events").getJSONObject("wordStudy").put("count", 5)
        val ev = SyncDoc.merge(b, l, r)
        assertEquals(0, ev.conflicts.size)
        assertEquals(6, SyncDoc.collection(ev.doc, "events").getJSONObject("wordStudy").getInt("count"))
    }

    @Test fun mergeSermonsAndSermonNotesPreservesFields() {
        val base = SyncDoc.empty()
        val local = SyncDoc.deepCopy(base) as JSONObject
        val remote = SyncDoc.deepCopy(base) as JSONObject
        val sermon = JSONObject().put("id", "s1").put("title", "First").put("bigIdea", "Original").put("updated", 100.0)
            .put("points", JSONArray().put(JSONObject().put("id", "p1").put("heading", "Point").put("notes", "")))
        SyncDoc.collection(base, "sermons").put("s1", SyncDoc.deepCopy(sermon) as JSONObject)
        SyncDoc.collection(local, "sermons").put("s1", SyncDoc.deepCopy(sermon) as JSONObject)
        SyncDoc.collection(remote, "sermons").put("s1", SyncDoc.deepCopy(sermon) as JSONObject)
        SyncDoc.collection(local, "sermons").getJSONObject("s1").put("title", "My title").put("updated", 200.0)
        SyncDoc.collection(remote, "sermons").getJSONObject("s1").put("bigIdea", "Their idea").put("updated", 300.0)
        val out = SyncDoc.merge(base, local, remote)
        assertEquals(0, out.conflicts.size)
        val merged = SyncDoc.collection(out.doc, "sermons").getJSONObject("s1")
        assertEquals("My title", merged.getString("title"))
        assertEquals("Their idea", merged.getString("bigIdea"))
        assertEquals(300.0, merged.getDouble("updated"), 0.001)
        val back = SyncDoc.toUserJson(out.doc)
        assertEquals("My title", back.getJSONArray("sermons").getJSONObject(0).getString("title"))
    }
}
