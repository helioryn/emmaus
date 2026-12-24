import Foundation

/// A translation pack: one SQLite file with `verses` and `search` for a single
/// translation. Packs are data only; they are never executed.
struct TranslationPack {
    let code: String
    let name: String
    let url: URL
    let db: Database
}

/// Finds packs in a directory, validates their schema and keeps them open.
///
/// A pack is trusted only if its `meta` table declares schema 1 and a
/// translation code. The core database has no `translation` key and is skipped.
final class PackStore: @unchecked Sendable {
    let directory: URL
    private var packs: [String: TranslationPack] = [:]
    private let lock = NSLock()

    init(directory: URL) {
        self.directory = directory
        reload()
    }

    func database(for code: String) -> Database? {
        lock.lock()
        defer { lock.unlock() }
        return packs[code]?.db
    }

    func isInstalled(_ code: String) -> Bool {
        lock.lock()
        defer { lock.unlock() }
        return packs[code] != nil
    }

    func installed() -> [TranslationPack] {
        lock.lock()
        defer { lock.unlock() }
        return packs.values.sorted { $0.code < $1.code }
    }

    var count: Int {
        lock.lock()
        defer { lock.unlock() }
        return packs.count
    }

    func codes() -> [String] {
        lock.lock()
        defer { lock.unlock() }
        return packs.keys.sorted()
    }

    func reload() {
        lock.lock()
        defer { lock.unlock() }
        var found: [String: TranslationPack] = [:]
        try? FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        AppPaths.restrictDirectory(directory)
        let files = (try? FileManager.default.contentsOfDirectory(
            at: directory,
            includingPropertiesForKeys: nil
        )) ?? []

        for file in files where file.pathExtension.lowercased() == "db" {
            guard let pack = Self.open(file) else { continue }
            found[pack.code] = pack
        }
        packs = found
    }

    private static let codeRegex = try? NSRegularExpression(pattern: "^[A-Z0-9]{2,8}$")

    /// Pack codes become filename stems under the packs directory, so they use
    /// the same restricted shape as the desktop and Android stores.
    static func isValidCode(_ code: String) -> Bool {
        guard let regex = codeRegex else { return false }
        let range = NSRange(code.startIndex..., in: code)
        return regex.firstMatch(in: code, range: range)?.range == range
    }

    static func open(_ url: URL, requireNameMatch: Bool = true) -> TranslationPack? {
        guard let db = try? Database(path: url.path, readonly: true) else { return nil }
        guard let schema = db.scalarString("SELECT value FROM meta WHERE key='schema'"),
              schema == "1",
              let code = db.scalarString("SELECT value FROM meta WHERE key='translation'"),
              Self.isValidCode(code)
        else { return nil }

        // The filename is not authoritative, but a mismatch is worth refusing.
        // Installed packs are named <CODE>.db, but a file being imported can
        // have any name (browser downloads add "(1)", SAF copies keep labels).
        let stem = url.deletingPathExtension().lastPathComponent
        if requireNameMatch && stem != code { return nil }

        let name = db.scalarString("SELECT name FROM translations WHERE code=? LIMIT 1", [code])
            ?? db.scalarString("SELECT value FROM meta WHERE key='name'")
            ?? code
        let verses = db.scalarInt("SELECT COUNT(*) FROM verses WHERE translation=?", [code])
        guard verses > 0 else { return nil }
        return TranslationPack(code: code, name: name, url: url, db: db)
    }

    /// Copies a downloaded or imported pack into the directory after validating
    /// it. Downloads pass [expectedCode] so `meta.translation` must match the
    /// catalogue entry; the resolved target must stay inside the packs folder.
    @discardableResult
    func install(from source: URL, expectedCode: String? = nil) throws -> String {
        lock.lock()
        defer { lock.unlock() }
        guard source.pathExtension.lowercased() == "db" else {
            throw PackError.notADatabase
        }
        try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        AppPaths.restrictDirectory(directory)
        let staging = directory.appendingPathComponent(".incoming-\(UUID().uuidString).db")

        do {
            try Self.copyLimited(from: source, to: staging, limit: PackCatalog.maxPackBytes)
            AppPaths.restrictFile(staging)
            guard let pack = Self.open(staging, requireNameMatch: false) else { throw PackError.invalidPack }
            if let expectedCode, pack.code != expectedCode {
                throw PackError.unexpectedCode(expected: expectedCode, actual: pack.code)
            }
            // Installed packs must be named by code so the next scan finds them.
            // Defence in depth: the canonical target must be strictly inside
            // the packs directory (no `../`, separators or absolute paths).
            let target = directory.appendingPathComponent("\(pack.code).db").standardizedFileURL
            let base = directory.standardizedFileURL.resolvingSymlinksInPath()
            let parent = target.deletingLastPathComponent().resolvingSymlinksInPath()
            guard parent.path == base.path else { throw PackError.invalidPack }
            // Renaming after validation keeps a half-copied file out of the pack set.
            if FileManager.default.fileExists(atPath: target.path) {
                try FileManager.default.removeItem(at: target)
            }
            try FileManager.default.moveItem(at: staging, to: target)
            AppPaths.restrictFile(target)
            packs[pack.code] = TranslationPack(code: pack.code, name: pack.name, url: target, db: pack.db)
            return pack.code
        } catch {
            try? FileManager.default.removeItem(at: staging)
            throw error
        }
    }

    /// Copies a selected or downloaded pack into staging while refusing files
    /// above the catalogue cap, so an oversized import cannot fill the disk.
    private static func copyLimited(from source: URL, to target: URL, limit: Int64) throws {
        let input = try FileHandle(forReadingFrom: source)
        defer { try? input.close() }
        guard FileManager.default.createFile(atPath: target.path, contents: nil) else {
            throw PackError.invalidPack
        }
        let output = try FileHandle(forWritingTo: target)
        defer { try? output.close() }
        var copied: Int64 = 0
        while true {
            let chunk = try input.read(upToCount: 64 * 1024) ?? Data()
            if chunk.isEmpty { break }
            copied += Int64(chunk.count)
            if copied > limit { throw PackError.tooLarge }
            try output.write(contentsOf: chunk)
        }
    }

    func remove(_ code: String) throws {
        lock.lock()
        defer { lock.unlock() }
        guard let pack = packs[code] else { return }
        packs.removeValue(forKey: code)
        try FileManager.default.removeItem(at: pack.url)
    }
}

enum PackError: LocalizedError {
    case notADatabase
    case invalidPack
    case tooLarge
    case unexpectedCode(expected: String, actual: String)

    var errorDescription: String? {
        switch self {
        case .notADatabase: return "That file is not a database."
        case .invalidPack: return "That file is not an Emmaus translation pack."
        case .tooLarge: return "That pack is too large."
        case .unexpectedCode(let expected, let actual):
            return "That file contains the \(actual) translation, but \(expected) was expected."
        }
    }
}
