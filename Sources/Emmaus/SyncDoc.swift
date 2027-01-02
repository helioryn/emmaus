import Foundation
import CoreFoundation

/// Cross-device Emmaus Sync document — Swift implementation matching the
/// Kotlin engine on Android/desktop: canonical JSON, snapshot hashes,
/// three-way diff merge and conflict resolution.
enum SyncDoc {
    static let format = "emmaus-sync-doc"
    static let version = 1

    static let collectionNames = [
        "notes", "highlights", "bookmarks", "noteTags", "history",
        "activityDays", "planDays", "pathProgress", "translationsUsed", "events",
        "milestones", "settings", "memoryVerses", "memoryReviewDays",
        "readingLog", "threads", "activeThreadId", "sermons", "sermonNotes",
        "searchHistory", "extras"
    ]

    private static let metadataNumbers: Set<String> = [
        "updated", "created", "added", "lastRead", "earnedAt", "completed",
        "reviewed", "lastUsed", "last", "used"
    ]
    private static let additiveNumbers: Set<String> = ["reads", "count"]

    struct Conflict {
        let id: String
        let collection: String
        let key: String
        let path: [String]
        let kind: String
        let base: Any?
        let local: Any?
        let remote: Any?
        let preview: String?
    }

    struct CollectionSummary {
        let added: Int
        let changed: Int
        let removed: Int
    }

    struct Summary {
        let added: Int
        let changed: Int
        let removed: Int
        let conflicts: Int
        let collections: [String: CollectionSummary]
    }

    struct Outcome {
        let doc: [String: Any]
        let conflicts: [Conflict]
        let summary: Summary
    }

    static func empty() -> [String: Any] {
        var cols: [String: Any] = [:]
        for name in collectionNames { cols[name] = [String: Any]() }
        return ["format": format, "version": version, "collections": cols]
    }

    static func collections(_ doc: [String: Any]) -> [String: Any] {
        doc["collections"] as? [String: Any] ?? [:]
    }

    static func collection(_ doc: [String: Any], _ name: String) -> [String: Any] {
        collections(doc)[name] as? [String: Any] ?? [:]
    }

    static func putCollection(_ doc: inout [String: Any], _ name: String, _ value: [String: Any]) {
        var cols = collections(doc)
        cols[name] = value
        doc["collections"] = cols
    }

    static func putRecord(_ doc: inout [String: Any], collection name: String, key: String, value: [String: Any]) {
        var col = collection(doc, name)
        col[key] = value
        putCollection(&doc, name, col)
    }

    static func hash(_ doc: [String: Any]) -> String {
        SyncCrypto.hex(SyncCrypto.sha256(Data(SyncJSON.canonical(doc).utf8)))
    }

    private final class MergeContext {
        var conflicts: [Conflict] = []
        func add(collection: String, key: String, path: [String], kind: String, base: Any?, local: Any?, remote: Any?, preview: String?) {
            conflicts.append(Conflict(
                id: "c\(conflicts.count)", collection: collection, key: key, path: path, kind: kind,
                base: SyncJSON.deepCopy(base), local: SyncJSON.deepCopy(local), remote: SyncJSON.deepCopy(remote), preview: preview
            ))
        }
    }

    static func merge(base baseDoc: [String: Any]?, local localDoc: [String: Any], remote remoteDoc: [String: Any]) -> Outcome {
        let ctx = MergeContext()
        let baseCols = baseDoc.map { collections($0) } ?? [:]
        let localCols = collections(localDoc)
        let remoteCols = collections(remoteDoc)
        var names = Set(collectionNames)
        names.formUnion(baseCols.keys)
        names.formUnion(localCols.keys)
        names.formUnion(remoteCols.keys)
        var outDoc = empty()
        for colName in names.sorted() {
            let bCol = baseCols[colName] as? [String: Any] ?? [:]
            let lCol = localCols[colName] as? [String: Any] ?? [:]
            let rCol = remoteCols[colName] as? [String: Any] ?? [:]
            var keys = Set(bCol.keys)
            keys.formUnion(lCol.keys)
            keys.formUnion(rCol.keys)
            var outCol: [String: Any] = [:]
            for key in keys.sorted() {
                let resolved = mergeRecord(col: colName, key: key, base: bCol[key], local: lCol[key], remote: rCol[key], ctx: ctx)
                if let resolved, !(resolved is NSNull) {
                    outCol[key] = resolved
                }
            }
            putCollection(&outDoc, colName, outCol)
        }
        let summary = summarize(local: localDoc, merged: outDoc, conflicts: ctx.conflicts.count)
        return Outcome(doc: outDoc, conflicts: ctx.conflicts, summary: summary)
    }

    private static func normalize(_ value: Any?) -> Any? {
        guard let value, !(value is NSNull) else { return nil }
        return value
    }

    private static func mergeRecord(col: String, key: String, base: Any?, local: Any?, remote: Any?, ctx: MergeContext) -> Any? {
        if SyncJSON.equals(local, remote) { return SyncJSON.deepCopy(local) }
        if SyncJSON.equals(local, base) { return SyncJSON.deepCopy(remote) }
        if SyncJSON.equals(remote, base) { return SyncJSON.deepCopy(local) }
        let b = normalize(base)
        let l = normalize(local)
        let r = normalize(remote)
        if l == nil && r != nil {
            ctx.add(collection: col, key: key, path: [], kind: "delete", base: b, local: l, remote: r, preview: nil)
            return SyncJSON.deepCopy(r)
        }
        if r == nil && l != nil {
            ctx.add(collection: col, key: key, path: [], kind: "delete", base: b, local: l, remote: r, preview: nil)
            return SyncJSON.deepCopy(l)
        }
        return mergeValue(col: col, key: key, base: b, local: l, remote: r, path: [], ctx: ctx)
    }

    private static func numberValue(_ value: Any?) -> NSNumber? {
        guard let value, !(value is NSNull) else { return nil }
        if let n = value as? NSNumber { return n }
        if let i = value as? Int { return NSNumber(value: i) }
        if let d = value as? Double { return NSNumber(value: d) }
        if let i = value as? Int64 { return NSNumber(value: i) }
        return nil
    }

    private static func mergeValue(col: String, key: String, base: Any?, local: Any?, remote: Any?, path: [String], ctx: MergeContext) -> Any? {
        if SyncJSON.equals(local, remote) { return SyncJSON.deepCopy(local) }
        if SyncJSON.equals(local, base) { return SyncJSON.deepCopy(remote) }
        if SyncJSON.equals(remote, base) { return SyncJSON.deepCopy(local) }

        let field = path.last
        if let field, metadataNumbers.contains(field), let ln = numberValue(local), let rn = numberValue(remote) {
            let lDouble = ln.doubleValue
            let rDouble = rn.doubleValue
            let maxValue = max(lDouble, rDouble)
            let float = CFNumberIsFloatType(ln) || CFNumberIsFloatType(rn)
            return float ? maxValue : Int64(maxValue)
        }
        if let field, additiveNumbers.contains(field), let ln = numberValue(local), let rn = numberValue(remote) {
            let b = numberValue(base)?.int64Value ?? 0
            return ln.int64Value + rn.int64Value - b
        }
        if field == "tags", let lArr = stringArrayOrNil(local), let rArr = stringArrayOrNil(remote), let bArr = stringArrayOrNil(base) {
            return mergeTagSets(base: bArr, local: lArr, remote: rArr)
        }
        if let l = normalize(local), let r = normalize(remote) {
            if let lObj = l as? [String: Any], let rObj = r as? [String: Any], base == nil || base is [String: Any] {
                let bObj = base as? [String: Any] ?? [:]
                var keys = Set(bObj.keys)
                keys.formUnion(lObj.keys)
                keys.formUnion(rObj.keys)
                var out: [String: Any] = [:]
                for k in keys.sorted() {
                    let merged = mergeValue(col: col, key: key, base: normalize(bObj[k]), local: normalize(lObj[k]), remote: normalize(rObj[k]), path: path + [k], ctx: ctx)
                    if let merged, !(merged is NSNull) { out[k] = merged }
                }
                return out
            }
            if let lStr = l as? String, let rStr = r as? String, base == nil || base is String {
                let baseText = base as? String ?? ""
                let result = SyncDiff3.merge(base: baseText, local: lStr, remote: rStr)
                if result.conflicts == 0 { return result.text }
                ctx.add(collection: col, key: key, path: path, kind: "text", base: baseText, local: lStr, remote: rStr, preview: result.text)
                return lStr
            }
        } else {
            ctx.add(collection: col, key: key, path: path, kind: "delete", base: base, local: local, remote: remote, preview: nil)
            return normalize(local) ?? normalize(remote)
        }
        ctx.add(collection: col, key: key, path: path, kind: "value", base: base, local: local, remote: remote, preview: nil)
        return SyncJSON.deepCopy(local)
    }

    private static func stringArrayOrNil(_ value: Any?) -> [String]? {
        guard let value, !(value is NSNull) else { return [] }
        guard let arr = value as? [Any] else { return nil }
        var out: [String] = []
        for item in arr {
            guard let s = item as? String else { return nil }
            out.append(s)
        }
        return out
    }

    private static func mergeTagSets(base: [String], local: [String], remote: [String]) -> [String] {
        let b = Set(base), l = Set(local), r = Set(remote)
        var out: [String] = []
        for item in Set(base).union(local).union(remote).sorted() {
            let inB = b.contains(item)
            let inL = l.contains(item)
            let inR = r.contains(item)
            let keep: Bool
            if inL == inR { keep = inL }
            else if inL == inB { keep = inR }
            else if inR == inB { keep = inL }
            else { keep = inL || inR }
            if keep { out.append(item) }
        }
        return out
    }

    private static func summarize(local: [String: Any], merged: [String: Any], conflicts: Int) -> Summary {
        let lCols = collections(local)
        let mCols = collections(merged)
        var added = 0, changed = 0, removed = 0
        var per: [String: CollectionSummary] = [:]
        var names = Set(lCols.keys)
        names.formUnion(mCols.keys)
        for name in names.sorted() {
            let l = lCols[name] as? [String: Any] ?? [:]
            let m = mCols[name] as? [String: Any] ?? [:]
            var a = 0, c = 0, r = 0
            var keys = Set(l.keys)
            keys.formUnion(m.keys)
            for key in keys {
                let inL = l[key] != nil
                let inM = m[key] != nil
                if !inL && inM { a += 1 }
                else if inL && !inM { r += 1 }
                else if inL && inM && !SyncJSON.equals(l[key], m[key]) { c += 1 }
            }
            per[name] = CollectionSummary(added: a, changed: c, removed: r)
            added += a
            changed += c
            removed += r
        }
        return Summary(added: added, changed: changed, removed: removed, conflicts: conflicts, collections: per)
    }

    static func applyResolution(_ doc: inout [String: Any], conflict: Conflict, choice: String, customText: String? = nil) {
        var value: Any?
        switch choice {
        case "local": value = SyncJSON.deepCopy(conflict.local)
        case "remote": value = SyncJSON.deepCopy(conflict.remote)
        case "custom": value = customText
        case "preview": value = conflict.preview
        default: value = SyncJSON.deepCopy(conflict.local)
        }
        var cols = collections(doc)
        var col = cols[conflict.collection] as? [String: Any] ?? [:]
        if conflict.path.isEmpty {
            if let value, !(value is NSNull) { col[conflict.key] = value } else { col.removeValue(forKey: conflict.key) }
            cols[conflict.collection] = col
            doc["collections"] = cols
            return
        }
        var record = col[conflict.key] as? [String: Any] ?? [:]
        setAtPath(&record, path: conflict.path, value: value)
        col[conflict.key] = record
        cols[conflict.collection] = col
        doc["collections"] = cols
    }

    private static func setAtPath(_ obj: inout [String: Any], path: [String], value: Any?) {
        guard let first = path.first else { return }
        if path.count == 1 {
            if let value, !(value is NSNull) { obj[first] = value } else { obj.removeValue(forKey: first) }
            return
        }
        var child = obj[first] as? [String: Any] ?? [:]
        setAtPath(&child, path: Array(path.dropFirst()), value: value)
        obj[first] = child
    }

    static func applyResolutions(_ doc: [String: Any], conflicts: [Conflict], resolutions: [String: (String, String?)]) -> [String: Any] {
        var out = (SyncJSON.deepCopy(doc) as? [String: Any]) ?? doc
        for conflict in conflicts {
            let (choice, custom) = resolutions[conflict.id] ?? ("local", nil)
            applyResolution(&out, conflict: conflict, choice: choice, customText: custom)
        }
        return out
    }

    // MARK: Diff3 convenience for tests (kept here as it belongs to the merge)

    static func textMerge(base: String, local: String, remote: String) -> SyncDiff3.Result {
        SyncDiff3.merge(base: base, local: local, remote: remote)
    }
}
