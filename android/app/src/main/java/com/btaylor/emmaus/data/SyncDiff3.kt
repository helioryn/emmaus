package com.btaylor.emmaus.data

/**
 * Line-level three-way merge used by Emmaus Sync.
 *
 * Non-overlapping edits from both sides merge cleanly. Where both sides changed
 * the same lines differently, the output carries standard conflict markers
 * (`<<<<<<< yours` / `=======` / `>>>>>>> theirs`) and [Result.conflicts] is
 * non-zero so the UI can ask the reader to resolve them.
 */
object SyncDiff3 {
    data class Result(val text: String, val conflicts: Int)

    private data class Hunk(val baseStart: Int, val baseEnd: Int, val lines: List<String>)

    private data class Region(val start: Int, val end: Int, val base: List<String>, val local: List<String>, val remote: List<String>)

    /** Quick equality check used before running a merge. */
    fun merge(base: String, local: String, remote: String): Result {
        if (local == remote) return Result(local, 0)
        if (local == base) return Result(remote, 0)
        if (remote == base) return Result(local, 0)
        val baseLines = splitLines(base)
        val localLines = splitLines(local)
        val remoteLines = splitLines(remote)
        val localHunks = hunks(baseLines, localLines)
        val remoteHunks = hunks(baseLines, remoteLines)
        if (localHunks == null || remoteHunks == null) {
            // Very large text: do not spend quadratic memory; treat as one field conflict.
            return Result(conflictBlock(local, remote), 1)
        }
        val regions = buildRegions(baseLines, localHunks, remoteHunks)
        val out = ArrayList<String>(baseLines.size + 8)
        var conflicts = 0
        var pos = 0
        for (region in regions) {
            while (pos < region.start) {
                out.add(baseLines[pos])
                pos++
            }
            if (region.local == region.remote) {
                out.addAll(region.local)
            } else if (region.local == region.base) {
                out.addAll(region.remote)
            } else if (region.remote == region.base) {
                out.addAll(region.local)
            } else {
                conflicts++
                out.add("<<<<<<< yours")
                out.addAll(region.local)
                out.add("=======")
                out.addAll(region.remote)
                out.add(">>>>>>> theirs")
            }
            pos = region.end
        }
        while (pos < baseLines.size) {
            out.add(baseLines[pos])
            pos++
        }
        return Result(joinLines(out), conflicts)
    }

    private fun conflictBlock(local: String, remote: String): String =
        "<<<<<<< yours\n$local\n=======\n$remote\n>>>>>>> theirs"

    private fun splitLines(text: String): List<String> {
        if (text.isEmpty()) return listOf("")
        return text.split("\n")
    }

    private fun joinLines(lines: List<String>): String = lines.joinToString("\n")

    /** Null when the table would be too large; callers fall back to a field conflict. */
    private fun hunks(base: List<String>, side: List<String>): List<Hunk>? {
        val n = base.size
        val m = side.size
        if (n.toLong() * m.toLong() > 4_000_000L) return null
        val lcs = Array(n + 1) { IntArray(m + 1) }
        for (i in n - 1 downTo 0) {
            for (j in m - 1 downTo 0) {
                lcs[i][j] = if (base[i] == side[j]) lcs[i + 1][j + 1] + 1
                else maxOf(lcs[i + 1][j], lcs[i][j + 1])
            }
        }
        val hunks = ArrayList<Hunk>()
        var i = 0
        var j = 0
        var hStart = -1
        var hEnd = -1
        val inserted = ArrayList<String>()
        fun flush() {
            if (hStart >= 0) {
                hunks.add(Hunk(hStart, hEnd, inserted.toList()))
                hStart = -1
                hEnd = -1
                inserted.clear()
            }
        }
        fun begin(at: Int) {
            if (hStart < 0) {
                hStart = at
                hEnd = at
            }
        }
        while (i < n || j < m) {
            if (i < n && j < m && base[i] == side[j]) {
                flush()
                i++
                j++
            } else if (j < m && (i >= n || lcs[i][j + 1] >= lcs[i + 1][j])) {
                begin(i)
                inserted.add(side[j])
                j++
            } else {
                begin(i)
                i++
                hEnd = i
            }
        }
        flush()
        return hunks
    }

    private fun buildRegions(base: List<String>, local: List<Hunk>, remote: List<Hunk>): List<Region> {
        val all = ArrayList<Pair<Hunk, Boolean>>()
        for (h in local) all.add(h to true)
        for (h in remote) all.add(h to false)
        all.sortWith(compareBy<Pair<Hunk, Boolean>> { it.first.baseStart }
            .thenBy { it.first.baseEnd }
            .thenBy { if (it.second) 0 else 1 })
        val regions = ArrayList<Region>()
        var idx = 0
        while (idx < all.size) {
            val first = all[idx].first
            var start = first.baseStart
            var end = first.baseEnd
            val picked = ArrayList<Pair<Hunk, Boolean>>()
            picked.add(all[idx])
            idx++
            while (idx < all.size) {
                val h = all[idx].first
                val touches = h.baseStart < end ||
                    (h.baseStart == end && (h.baseStart == h.baseEnd || start == end))
                if (!touches) break
                picked.add(all[idx])
                if (h.baseEnd > end) end = h.baseEnd
                idx++
            }
            val baseSeg = if (start == end) emptyList() else base.subList(start, end).toList()
            val localSeg = applySide(base, start, end, picked.filter { it.second }.map { it.first })
            val remoteSeg = applySide(base, start, end, picked.filter { !it.second }.map { it.first })
            regions.add(Region(start, end, baseSeg, localSeg, remoteSeg))
        }
        return regions
    }

    private fun applySide(base: List<String>, start: Int, end: Int, hunks: List<Hunk>): List<String> {
        if (hunks.isEmpty()) {
            return if (start == end) emptyList() else base.subList(start, end).toList()
        }
        val out = ArrayList<String>()
        var pos = start
        for (h in hunks) {
            val hs = h.baseStart.coerceIn(start, end)
            val he = h.baseEnd.coerceIn(start, end)
            while (pos < hs) {
                out.add(base[pos])
                pos++
            }
            out.addAll(h.lines)
            pos = maxOf(pos, he)
        }
        while (pos < end) {
            out.add(base[pos])
            pos++
        }
        return out
    }
}
