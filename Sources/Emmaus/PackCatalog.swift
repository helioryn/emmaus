import Foundation
import CryptoKit

struct RemotePack: Identifiable, Decodable {
    let code: String
    let name: String
    let file: String
    let bytes: Int64
    let sha256: String

    var id: String { code }
    var sizeLabel: String { String(format: "%.1f MB", Double(bytes) / 1_048_576) }
}

private struct PackManifest: Decodable {
    let schema: Int
    let packs: [RemotePack]
}

enum PackCatalogError: LocalizedError {
    case network
    case badManifest
    case checksum

    var errorDescription: String? {
        switch self {
        case .network: return "Could not reach the pack catalog."
        case .badManifest: return "The pack catalog has an unsupported format."
        case .checksum: return "The download did not match its checksum."
        }
    }
}

/// Reads the hosted manifest and downloads packs, verifying each SHA-256.
enum PackCatalog {
    static let manifestURL = URL(
        string: "https://github.com/helioryn/emmaus/releases/download/packs-v1/manifest.json"
    )!
    private static let baseURL = URL(
        string: "https://github.com/helioryn/emmaus/releases/download/packs-v1/"
    )!

    static func fetch() async throws -> [RemotePack] {
        let (data, response) = try await URLSession.shared.data(from: manifestURL)
        guard (response as? HTTPURLResponse)?.statusCode == 200 else {
            throw PackCatalogError.network
        }
        let manifest = try JSONDecoder().decode(PackManifest.self, from: data)
        guard manifest.schema == 1 else { throw PackCatalogError.badManifest }
        let codePattern = try NSRegularExpression(pattern: "^[A-Z0-9]{2,8}$")
        let hashPattern = try NSRegularExpression(pattern: "^[0-9a-fA-F]{64}$")
        func full(_ regex: NSRegularExpression, _ value: String) -> Bool {
            regex.firstMatch(in: value, range: NSRange(value.startIndex..., in: value))?.range == NSRange(value.startIndex..., in: value)
        }
        for pack in manifest.packs {
            guard full(codePattern, pack.code),
                  !pack.file.isEmpty,
                  !pack.file.contains("/"),
                  !pack.file.contains("\\"),
                  !pack.file.contains(".."),
                  pack.file.hasSuffix(".db"),
                  full(hashPattern, pack.sha256)
            else { throw PackCatalogError.badManifest }
        }
        return manifest.packs.sorted { $0.code < $1.code }
    }

    /// Downloads into the temporary directory and returns the file only after
    /// the hash matches. The caller installs it with PackStore.
    static func download(_ pack: RemotePack) async throws -> URL {
        let url = baseURL.appendingPathComponent(pack.file)
        let (data, response) = try await URLSession.shared.data(from: url)
        guard (response as? HTTPURLResponse)?.statusCode == 200 else {
            throw PackCatalogError.network
        }
        let digest = SHA256.hash(data: data)
            .map { String(format: "%02x", $0) }
            .joined()
        guard digest.caseInsensitiveCompare(pack.sha256) == .orderedSame else {
            throw PackCatalogError.checksum
        }
        let target = FileManager.default.temporaryDirectory
            .appendingPathComponent("pack-\(UUID().uuidString)-\(pack.file)")
        try data.write(to: target, options: .atomic)
        return target
    }
}
