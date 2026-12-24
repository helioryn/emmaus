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
    case tooLarge
    case sizeMismatch

    var errorDescription: String? {
        switch self {
        case .network: return "Could not reach the pack catalog."
        case .badManifest: return "The pack catalog has an unsupported format."
        case .checksum: return "The download did not match its checksum."
        case .tooLarge: return "The download is larger than the allowed size."
        case .sizeMismatch: return "The download size did not match the catalog."
        }
    }
}

/// Reads the hosted manifest and downloads packs, verifying each SHA-256.
enum PackCatalog {
    static let manifestURL = URL(
        string: "https://github.com/helioryn/emmaus/releases/download/packs-v2/manifest.json"
    )!
    private static let baseURL = URL(
        string: "https://github.com/helioryn/emmaus/releases/download/packs-v2/"
    )!

    /// Hard caps for remote inputs. The largest published pack in packs-v2 is
    /// about 23 MB (39 packs, 288 MB total), so 128 MB leaves generous headroom
    /// while stopping an abusive response from filling disk or memory.
    static let maxPackBytes: Int64 = 128 * 1024 * 1024
    static let maxManifestBytes: Int64 = 1024 * 1024

    static func fetch() async throws -> [RemotePack] {
        let (bytes, response) = try await URLSession.shared.bytes(from: manifestURL)
        guard let http = response as? HTTPURLResponse, http.statusCode == 200 else {
            throw PackCatalogError.network
        }
        if http.expectedContentLength > maxManifestBytes {
            throw PackCatalogError.tooLarge
        }
        var data = Data()
        for try await byte in bytes {
            if Int64(data.count) >= maxManifestBytes {
                throw PackCatalogError.tooLarge
            }
            data.append(byte)
        }
        return try parseManifest(data)
    }

    /// Parses and validates manifest bytes. Exposed for tests.
    static func parseManifest(_ data: Data) throws -> [RemotePack] {
        guard Int64(data.count) <= maxManifestBytes else { throw PackCatalogError.tooLarge }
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
                  pack.bytes > 0,
                  pack.bytes <= maxPackBytes,
                  full(hashPattern, pack.sha256)
            else { throw PackCatalogError.badManifest }
        }
        return manifest.packs.sorted { $0.code < $1.code }
    }

    /// Streams into the temporary directory and returns the file only after
    /// the size and hash match. The caller installs it with PackStore.
    static func download(_ pack: RemotePack) async throws -> URL {
        guard pack.bytes >= 0, pack.bytes <= maxPackBytes else { throw PackCatalogError.tooLarge }
        let limit = pack.bytes > 0 ? min(maxPackBytes, pack.bytes) : maxPackBytes
        let expected = pack.bytes > 0 ? pack.bytes : nil
        let url = baseURL.appendingPathComponent(pack.file)
        let target = FileManager.default.temporaryDirectory
            .appendingPathComponent("pack-\(UUID().uuidString)-\(pack.file)")
        do {
            let (_, digest) = try await streamDownload(
                from: url,
                to: target,
                limit: limit,
                expectedBytes: expected
            )
            guard digest.caseInsensitiveCompare(pack.sha256) == .orderedSame else {
                throw PackCatalogError.checksum
            }
            return target
        } catch {
            try? FileManager.default.removeItem(at: target)
            throw error
        }
    }

    /// Downloads `url` to `target`, hashing while it writes and cancelling as
    /// soon as `limit` bytes are exceeded. Exposed for tests to inject a
    /// URLSessionConfiguration carrying a stub URLProtocol; production uses
    /// the default ephemeral configuration.
    static func streamDownload(
        from url: URL,
        to target: URL,
        limit: Int64,
        expectedBytes: Int64?,
        configuration: URLSessionConfiguration = .ephemeral
    ) async throws -> (Int64, String) {
        try await withCheckedThrowingContinuation { (continuation: CheckedContinuation<(Int64, String), Error>) in
            let delegate = PackDownloadDelegate(
                target: target,
                limit: limit,
                expectedBytes: expectedBytes,
                continuation: continuation
            )
            let session = URLSession(configuration: configuration, delegate: delegate, delegateQueue: nil)
            delegate.start(session: session, url: url)
        }
    }
}

/// Writes response chunks straight to the temp file, hashing as it goes and
/// cancelling as soon as the declared size or hard cap is exceeded.
private final class PackDownloadDelegate: NSObject, URLSessionDataDelegate {
    private let target: URL
    private let limit: Int64
    private let expectedBytes: Int64?
    private let continuation: CheckedContinuation<(Int64, String), Error>
    private var session: URLSession?
    private var task: URLSessionDataTask?
    private var handle: FileHandle?
    private var hasher = SHA256()
    private var received: Int64 = 0
    private var finished = false

    init(
        target: URL,
        limit: Int64,
        expectedBytes: Int64?,
        continuation: CheckedContinuation<(Int64, String), Error>
    ) {
        self.target = target
        self.limit = limit
        self.expectedBytes = expectedBytes
        self.continuation = continuation
    }

    func start(session: URLSession, url: URL) {
        self.session = session
        let task = session.dataTask(with: url)
        self.task = task
        task.resume()
    }

    func urlSession(
        _ session: URLSession,
        dataTask: URLSessionDataTask,
        didReceive response: URLResponse,
        completionHandler: @escaping (URLSession.ResponseDisposition) -> Void
    ) {
        guard let http = response as? HTTPURLResponse, (200...299).contains(http.statusCode) else {
            completionHandler(.cancel)
            finish(.failure(PackCatalogError.network))
            return
        }
        if http.expectedContentLength > limit {
            completionHandler(.cancel)
            finish(.failure(PackCatalogError.tooLarge))
            return
        }
        do {
            try? FileManager.default.removeItem(at: target)
            guard FileManager.default.createFile(atPath: target.path, contents: nil) else {
                throw PackCatalogError.network
            }
            handle = try FileHandle(forWritingTo: target)
            completionHandler(.allow)
        } catch {
            completionHandler(.cancel)
            finish(.failure(error))
        }
    }

    func urlSession(_ session: URLSession, dataTask: URLSessionDataTask, didReceive data: Data) {
        guard !finished else { return }
        if received + Int64(data.count) > limit {
            finish(.failure(PackCatalogError.tooLarge))
            return
        }
        guard let handle else {
            finish(.failure(PackCatalogError.network))
            return
        }
        do {
            try handle.write(contentsOf: data)
        } catch {
            finish(.failure(error))
            return
        }
        hasher.update(data: data)
        received += Int64(data.count)
    }

    func urlSession(_ session: URLSession, task: URLSessionTask, didCompleteWithError error: Error?) {
        guard !finished else { return }
        if let error {
            finish(.failure(error))
            return
        }
        if let expectedBytes, expectedBytes > 0, received != expectedBytes {
            finish(.failure(PackCatalogError.sizeMismatch))
            return
        }
        let digest = hasher.finalize().map { String(format: "%02x", $0) }.joined()
        finish(.success((received, digest)))
    }

    private func finish(_ result: Result<(Int64, String), Error>) {
        guard !finished else { return }
        finished = true
        try? handle?.close()
        handle = nil
        let activeTask = task
        task = nil
        let activeSession = session
        session = nil
        switch result {
        case .success:
            // The task already completed; let the session drain and invalidate.
            activeSession?.finishTasksAndInvalidate()
        case .failure:
            // Cancel before invalidating: `finishTasksAndInvalidate()` would let
            // an oversized or failed response keep transferring after the caller
            // has already been handed the error. Clear `task` only after this.
            activeTask?.cancel()
            activeSession?.invalidateAndCancel()
        }
        continuation.resume(with: result)
    }
}
