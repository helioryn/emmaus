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
final class PackStore {
    let directory: URL
    private(set) var packs: [String: TranslationPack] = [:]
    private(set) var lastError: String?

    init(directory: URL) {
        self.directory = directory
        reload()
    }

    func database(for code: String) -> Database? {
        packs[code]?.db
    }

    func isInstalled(_ code: String) -> Bool {
        packs[code] != nil
    }

    func reload() {
        lastError = nil
        var found: [String: TranslationPack] = [:]
        try? FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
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

    static func open(_ url: URL) -> TranslationPack? {
        guard let db = try? Database(path: url.path, readonly: true) else { return nil }
        guard let schema = db.scalarString("SELECT value FROM meta WHERE key='schema'"),
              schema == "1",
              let code = db.scalarString("SELECT value FROM meta WHERE key='translation'"),
              !code.isEmpty
        else { return nil }

        // The filename is not authoritative, but a mismatch is worth refusing.
        let stem = url.deletingPathExtension().lastPathComponent
        guard stem == code else { return nil }

        let name = db.scalarString("SELECT name FROM translations WHERE code=? LIMIT 1", [code])
            ?? db.scalarString("SELECT value FROM meta WHERE key='name'")
            ?? code
        let verses = db.scalarInt("SELECT COUNT(*) FROM verses WHERE translation=?", [code])
        guard verses > 0 else { return nil }
        return TranslationPack(code: code, name: name, url: url, db: db)
    }

    /// Copies a downloaded pack into the directory after validating it.
    @discardableResult
    func install(from source: URL) throws -> String {
        guard source.pathExtension.lowercased() == "db" else {
            throw PackError.notADatabase
        }
        try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        let target = directory.appendingPathComponent(source.lastPathComponent)
        let staging = directory.appendingPathComponent(".incoming-\(UUID().uuidString).db")

        do {
            try FileManager.default.copyItem(at: source, to: staging)
            guard let pack = Self.open(staging) else { throw PackError.invalidPack }
            // Renaming after validation keeps a half-copied file out of the pack set.
            if FileManager.default.fileExists(atPath: target.path) {
                try FileManager.default.removeItem(at: target)
            }
            try FileManager.default.moveItem(at: staging, to: target)
            packs[pack.code] = TranslationPack(code: pack.code, name: pack.name, url: target, db: pack.db)
            return pack.code
        } catch {
            try? FileManager.default.removeItem(at: staging)
            throw error
        }
    }

    func remove(_ code: String) throws {
        guard let pack = packs[code] else { return }
        packs.removeValue(forKey: code)
        try FileManager.default.removeItem(at: pack.url)
    }
}

enum PackError: LocalizedError {
    case notADatabase
    case invalidPack

    var errorDescription: String? {
        switch self {
        case .notADatabase: return "That file is not a database."
        case .invalidPack: return "That file is not an Emmaus translation pack."
        }
    }
}
