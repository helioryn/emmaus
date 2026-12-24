import Foundation
import SQLite3

private let SQLITE_TRANSIENT = unsafeBitCast(-1, to: sqlite3_destructor_type.self)

enum DBError: Error, LocalizedError {
    case open(String)
    case prepare(String)
    case step(String)

    var errorDescription: String? {
        switch self {
        case .open(let m): return "Could not open database: \(m)"
        case .prepare(let m): return "Could not prepare database query: \(m)"
        case .step(let m): return "Database error: \(m)"
        }
    }
}

/// Thin, thread-safe SQLite wrapper. The app uses one read-only connection for
/// the Bible library and one read/write connection for personal data.
final class Database {
    private var db: OpaquePointer?
    private let lock = NSRecursiveLock()
    private let isReadOnly: Bool
    let path: String
    /// Last failure from a read or write, so callers can surface it instead of
    /// treating an error as an empty result.
    private(set) var lastError: String?

    init(path: String, readonly: Bool = false) throws {
        self.path = path
        self.isReadOnly = readonly
        var flags = readonly ? SQLITE_OPEN_READONLY : (SQLITE_OPEN_READWRITE | SQLITE_OPEN_CREATE)
        flags |= SQLITE_OPEN_FULLMUTEX
        if sqlite3_open_v2(path, &db, flags, nil) != SQLITE_OK {
            let msg = db.map { String(cString: sqlite3_errmsg($0)) } ?? "unknown"
            if db != nil { sqlite3_close(db) }
            throw DBError.open(msg)
        }
        sqlite3_busy_timeout(db, 4000)
        // Schema objects (views, triggers, CHECK constraints, expression
        // indexes) must not be able to call application-defined functions.
        _ = exec("PRAGMA trusted_schema=OFF;")
        if !readonly {
            _ = exec("PRAGMA journal_mode=WAL;")
            _ = exec("PRAGMA synchronous=NORMAL;")
            restrictPermissions()
        } else {
            // The library and packs are read-only: keep hot pages in memory and
            // map the file instead of copying pages through the cache.
            _ = exec("PRAGMA cache_size=-32768;")
            _ = exec("PRAGMA mmap_size=268435456;")
            _ = exec("PRAGMA query_only=ON;")
        }
    }

    /// Owner-only permissions (0600) for the personal database and its WAL
    /// sidecars. Call again after the first schema writes create them.
    func restrictPermissions() {
        guard !isReadOnly, path != ":memory:" else { return }
        let fm = FileManager.default
        for suffix in ["", "-wal", "-shm"] {
            let file = path + suffix
            if fm.fileExists(atPath: file) {
                try? fm.setAttributes([.posixPermissions: 0o600], ofItemAtPath: file)
            }
        }
    }

    deinit {
        if let db { sqlite3_close(db) }
    }

    @discardableResult
    func exec(_ sql: String) -> Bool {
        lock.lock(); defer { lock.unlock() }
        guard let db else { lastError = "Database is closed"; return false }
        var err: UnsafeMutablePointer<CChar>?
        let rc = sqlite3_exec(db, sql, nil, nil, &err)
        if rc != SQLITE_OK {
            lastError = err.map { String(cString: $0) } ?? String(cString: sqlite3_errmsg(db))
        }
        if let err { sqlite3_free(err) }
        return rc == SQLITE_OK
    }

    func clearError() {
        lock.lock(); defer { lock.unlock() }
        lastError = nil
    }

    func run(_ sql: String, _ params: [Any?] = []) throws {
        lock.lock(); defer { lock.unlock() }
        guard let db else { return }
        var stmt: OpaquePointer?
        guard sqlite3_prepare_v2(db, sql, -1, &stmt, nil) == SQLITE_OK else {
            let message = String(cString: sqlite3_errmsg(db))
            lastError = message
            throw DBError.prepare(message)
        }
        defer { sqlite3_finalize(stmt) }
        bind(stmt, params)
        if sqlite3_step(stmt) != SQLITE_DONE {
            let message = String(cString: sqlite3_errmsg(db))
            lastError = message
            throw DBError.step(message)
        }
    }

    func rows(_ sql: String, _ params: [Any?] = []) -> [[String: Any]] {
        lock.lock(); defer { lock.unlock() }
        guard let db else { return [] }
        var stmt: OpaquePointer?
        guard sqlite3_prepare_v2(db, sql, -1, &stmt, nil) == SQLITE_OK else {
            lastError = String(cString: sqlite3_errmsg(db))
            return []
        }
        defer { sqlite3_finalize(stmt) }
        bind(stmt, params)
        var result: [[String: Any]] = []
        while true {
            let step = sqlite3_step(stmt)
            if step == SQLITE_DONE { break }
            if step != SQLITE_ROW {
                lastError = String(cString: sqlite3_errmsg(db))
                break
            }
            var row: [String: Any] = [:]
            for i in 0..<sqlite3_column_count(stmt) {
                let name = String(cString: sqlite3_column_name(stmt, i))
                switch sqlite3_column_type(stmt, i) {
                case SQLITE_INTEGER:
                    row[name] = Int(sqlite3_column_int64(stmt, i))
                case SQLITE_FLOAT:
                    row[name] = sqlite3_column_double(stmt, i)
                case SQLITE_TEXT:
                    if let c = sqlite3_column_text(stmt, i) {
                        row[name] = String(cString: c)
                    } else {
                        row[name] = ""
                    }
                case SQLITE_BLOB:
                    let n = Int(sqlite3_column_bytes(stmt, i))
                    if let p = sqlite3_column_blob(stmt, i), n > 0 {
                        row[name] = Data(bytes: p, count: n)
                    } else {
                        row[name] = Data()
                    }
                default:
                    row[name] = NSNull()
                }
            }
            result.append(row)
        }
        return result
    }

    func scalarInt(_ sql: String, _ params: [Any?] = []) -> Int {
        (rows(sql, params).first?.values.first as? Int) ?? 0
    }

    func scalarString(_ sql: String, _ params: [Any?] = []) -> String? {
        rows(sql, params).first?.values.first as? String
    }

    /// Holds the connection lock for the whole transaction. Body statements
    /// reuse the same thread and the recursive lock, so nothing else can
    /// interleave, and BEGIN/COMMIT failures are reported rather than ignored.
    func transaction(_ body: () throws -> Void) throws {
        lock.lock(); defer { lock.unlock() }
        guard let db else { throw DBError.open("Database is closed") }
        var err: UnsafeMutablePointer<CChar>?
        let begin = sqlite3_exec(db, "BEGIN IMMEDIATE", nil, nil, &err)
        if begin != SQLITE_OK {
            let message = err.map { String(cString: $0) } ?? String(cString: sqlite3_errmsg(db))
            if let err { sqlite3_free(err) }
            lastError = message
            throw DBError.step(message)
        }
        do {
            try body()
            let commit = sqlite3_exec(db, "COMMIT", nil, nil, &err)
            if commit != SQLITE_OK {
                let message = err.map { String(cString: $0) } ?? String(cString: sqlite3_errmsg(db))
                if let err { sqlite3_free(err) }
                lastError = message
                throw DBError.step(message)
            }
        } catch {
            _ = sqlite3_exec(db, "ROLLBACK", nil, nil, nil)
            throw error
        }
    }

    private func bind(_ stmt: OpaquePointer?, _ params: [Any?]) {
        for (i, value) in params.enumerated() {
            let idx = Int32(i + 1)
            let rc: Int32
            switch value {
            case nil, is NSNull:
                rc = sqlite3_bind_null(stmt, idx)
            case let v as Int:
                rc = sqlite3_bind_int64(stmt, idx, Int64(v))
            case let v as Int64:
                rc = sqlite3_bind_int64(stmt, idx, v)
            case let v as Bool:
                rc = sqlite3_bind_int64(stmt, idx, v ? 1 : 0)
            case let v as Double:
                rc = sqlite3_bind_double(stmt, idx, v)
            case let v as String:
                rc = sqlite3_bind_text(stmt, idx, v, -1, SQLITE_TRANSIENT)
            case let v as Data:
                rc = v.withUnsafeBytes { buf in
                    sqlite3_bind_blob(stmt, idx, buf.baseAddress, Int32(v.count), SQLITE_TRANSIENT)
                }
            default:
                rc = sqlite3_bind_text(stmt, idx, String(describing: value), -1, SQLITE_TRANSIENT)
            }
            if rc != SQLITE_OK {
                lastError = "Could not bind a database parameter."
            }
        }
    }
}

extension Int {
    var int64: Int64 { Int64(self) }
}
