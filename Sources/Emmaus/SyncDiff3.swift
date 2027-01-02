import Foundation

/// Line-level three-way merge, matching Android/desktop `SyncDiff3.kt`.
/// Non-overlapping edits merge cleanly; overlapping edits return standard
/// conflict markers so the UI can ask the reader to resolve them.
enum SyncDiff3 {
    struct Result {
        let text: String
        let conflicts: Int
    }

    private struct Hunk {
        let baseStart: Int
        let baseEnd: Int
        let lines: [String]
    }

    private struct Region {
        let start: Int
        let end: Int
        let base: [String]
        let local: [String]
        let remote: [String]
    }

    static func merge(base: String, local: String, remote: String) -> Result {
        if local == remote { return Result(text: local, conflicts: 0) }
        if local == base { return Result(text: remote, conflicts: 0) }
        if remote == base { return Result(text: local, conflicts: 0) }
        let baseLines = splitLines(base)
        let localLines = splitLines(local)
        let remoteLines = splitLines(remote)
        guard let localHunks = hunks(base: baseLines, side: localLines) else {
            return Result(text: conflictBlock(local, remote), conflicts: 1)
        }
        guard let remoteHunks = hunks(base: baseLines, side: remoteLines) else {
            return Result(text: conflictBlock(local, remote), conflicts: 1)
        }
        let regions = buildRegions(base: baseLines, local: localHunks, remote: remoteHunks)
        var out: [String] = []
        var conflicts = 0
        var pos = 0
        for region in regions {
            while pos < region.start {
                out.append(baseLines[pos])
                pos += 1
            }
            if region.local == region.remote {
                out.append(contentsOf: region.local)
            } else if region.local == region.base {
                out.append(contentsOf: region.remote)
            } else if region.remote == region.base {
                out.append(contentsOf: region.local)
            } else {
                conflicts += 1
                out.append("<<<<<<< yours")
                out.append(contentsOf: region.local)
                out.append("=======")
                out.append(contentsOf: region.remote)
                out.append(">>>>>>> theirs")
            }
            pos = region.end
        }
        while pos < baseLines.count {
            out.append(baseLines[pos])
            pos += 1
        }
        return Result(text: out.joined(separator: "\n"), conflicts: conflicts)
    }

    private static func conflictBlock(_ local: String, _ remote: String) -> String {
        "<<<<<<< yours\n\(local)\n=======\n\(remote)\n>>>>>>> theirs"
    }

    private static func splitLines(_ text: String) -> [String] {
        if text.isEmpty { return [""] }
        return text.components(separatedBy: "\n")
    }

    private static func hunks(base: [String], side: [String]) -> [Hunk]? {
        let n = base.count
        let m = side.count
        if Int64(n) * Int64(m) > 4_000_000 { return nil }
        var lcs = [[Int]](repeating: [Int](repeating: 0, count: m + 1), count: n + 1)
        if n > 0 && m > 0 {
            for i in stride(from: n - 1, through: 0, by: -1) {
                for j in stride(from: m - 1, through: 0, by: -1) {
                    lcs[i][j] = base[i] == side[j] ? lcs[i + 1][j + 1] + 1 : max(lcs[i + 1][j], lcs[i][j + 1])
                }
            }
        }
        var result: [Hunk] = []
        var i = 0
        var j = 0
        var hStart = -1
        var hEnd = -1
        var inserted: [String] = []
        func flush() {
            if hStart >= 0 {
                result.append(Hunk(baseStart: hStart, baseEnd: hEnd, lines: inserted))
                hStart = -1
                hEnd = -1
                inserted = []
            }
        }
        func begin(_ at: Int) {
            if hStart < 0 {
                hStart = at
                hEnd = at
            }
        }
        while i < n || j < m {
            if i < n && j < m && base[i] == side[j] {
                flush()
                i += 1
                j += 1
            } else if j < m && (i >= n || lcs[i][j + 1] >= lcs[i + 1][j]) {
                begin(i)
                inserted.append(side[j])
                j += 1
            } else {
                begin(i)
                i += 1
                hEnd = i
            }
        }
        flush()
        return result
    }

    private static func buildRegions(base: [String], local: [Hunk], remote: [Hunk]) -> [Region] {
        var all: [(Hunk, Bool)] = []
        for h in local { all.append((h, true)) }
        for h in remote { all.append((h, false)) }
        all.sort { a, b in
            if a.0.baseStart != b.0.baseStart { return a.0.baseStart < b.0.baseStart }
            if a.0.baseEnd != b.0.baseEnd { return a.0.baseEnd < b.0.baseEnd }
            if a.1 != b.1 { return a.1 && !b.1 }
            return false
        }
        var regions: [Region] = []
        var idx = 0
        while idx < all.count {
            let first = all[idx].0
            let start = first.baseStart
            var end = first.baseEnd
            var picked: [(Hunk, Bool)] = [all[idx]]
            idx += 1
            while idx < all.count {
                let h = all[idx].0
                let touches = h.baseStart < end || (h.baseStart == end && (h.baseStart == h.baseEnd || start == end))
                if !touches { break }
                picked.append(all[idx])
                if h.baseEnd > end { end = h.baseEnd }
                idx += 1
            }
            let baseSeg = start == end ? [] : Array(base[start..<end])
            let localSeg = applySide(base: base, start: start, end: end, hunks: picked.filter { $0.1 }.map { $0.0 })
            let remoteSeg = applySide(base: base, start: start, end: end, hunks: picked.filter { !$0.1 }.map { $0.0 })
            regions.append(Region(start: start, end: end, base: baseSeg, local: localSeg, remote: remoteSeg))
        }
        return regions
    }

    private static func applySide(base: [String], start: Int, end: Int, hunks: [Hunk]) -> [String] {
        if hunks.isEmpty {
            return start == end ? [] : Array(base[start..<end])
        }
        var out: [String] = []
        var pos = start
        for h in hunks {
            let hs = min(max(h.baseStart, start), end)
            let he = min(max(h.baseEnd, start), end)
            while pos < hs {
                out.append(base[pos])
                pos += 1
            }
            out.append(contentsOf: h.lines)
            pos = max(pos, he)
        }
        while pos < end {
            out.append(base[pos])
            pos += 1
        }
        return out
    }
}
