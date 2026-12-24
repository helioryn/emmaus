import XCTest
@testable import Emmaus

/// Serves one response that exceeds the test cap and never finishes on its
/// own, so the download delegate has to cancel the transfer explicitly.
final class OversizedPackProtocol: URLProtocol {
    static var onStopLoading: (() -> Void)?
    static var startCount = 0
    static var stopCount = 0

    override class func canInit(with request: URLRequest) -> Bool { true }
    override class func canInit(with task: URLSessionTask) -> Bool { true }
    override class func canonicalRequest(for request: URLRequest) -> URLRequest { request }

    override func startLoading() {
        Self.startCount += 1
        guard let url = request.url,
              let response = HTTPURLResponse(
                  url: url,
                  statusCode: 200,
                  httpVersion: "HTTP/1.1",
                  headerFields: ["Content-Type": "application/octet-stream"]
              ) else {
            client?.urlProtocol(self, didFailWithError: URLError(.badURL))
            return
        }
        client?.urlProtocol(self, didReceive: response, cacheStoragePolicy: .notAllowed)
        // More than the 8-byte cap; the response is left open on purpose so
        // only an explicit cancel ends the transfer. If nothing cancels it,
        // finish after a few seconds so the test fails with a timeout instead
        // of hanging until URLSession's 60 s request timeout.
        client?.urlProtocol(self, didLoad: Data(repeating: 0x41, count: 64))
        DispatchQueue.global().asyncAfter(deadline: .now() + 3) { [weak self] in
            guard let self else { return }
            self.client?.urlProtocolDidFinishLoading(self)
        }
    }

    override func stopLoading() {
        Self.stopCount += 1
        Self.onStopLoading?()
    }
}

/// Manifest validation for the hosted pack catalog.
final class PackCatalogTests: XCTestCase {
    private func entry(
        code: String = "WEB",
        bytes: Int = 1024,
        sha: String = String(repeating: "a", count: 64),
        file: String? = nil
    ) -> [String: Any] {
        [
            "code": code,
            "name": code,
            "file": file ?? "\(code).db",
            "bytes": bytes,
            "sha256": sha
        ]
    }

    private func manifest(_ packs: [[String: Any]]) throws -> Data {
        try JSONSerialization.data(withJSONObject: ["schema": 1, "packs": packs])
    }

    func testParseManifestAcceptsValidPacksSortedByCode() throws {
        let data = try manifest([
            entry(code: "WEB"),
            entry(code: "ASV")
        ])
        let packs = try PackCatalog.parseManifest(data)
        XCTAssertEqual(packs.map(\.code), ["ASV", "WEB"])
        XCTAssertEqual(packs.first?.bytes ?? -1, Int64(1024))
    }

    func testParseManifestRejectsOversizedPacksAndBadFields() throws {
        let tooLarge = try manifest([entry(bytes: Int(PackCatalog.maxPackBytes) + 1)])
        XCTAssertThrowsError(try PackCatalog.parseManifest(tooLarge))

        let zero = try manifest([entry(bytes: 0)])
        XCTAssertThrowsError(try PackCatalog.parseManifest(zero))

        let badHash = try manifest([entry(sha: "not-a-sha")])
        XCTAssertThrowsError(try PackCatalog.parseManifest(badHash))

        let traversal = try manifest([entry(file: "../WEB.db")])
        XCTAssertThrowsError(try PackCatalog.parseManifest(traversal))
    }

    func testParseManifestRejectsOversizedManifestData() {
        let oversized = Data(repeating: 0x20, count: Int(PackCatalog.maxManifestBytes) + 1)
        XCTAssertThrowsError(try PackCatalog.parseManifest(oversized)) { error in
            guard case PackCatalogError.tooLarge = error else {
                return XCTFail("expected tooLarge, got \(error)")
            }
        }
    }

    func testDownloadRejectsOversizedCatalogEntryBeforeRequesting() async {
        let pack = RemotePack(
            code: "WEB",
            name: "World English Bible",
            file: "WEB.db",
            bytes: PackCatalog.maxPackBytes + 1,
            sha256: String(repeating: "a", count: 64)
        )
        do {
            _ = try await PackCatalog.download(pack)
            XCTFail("expected tooLarge")
        } catch PackCatalogError.tooLarge {
            // Expected: rejected before any network request.
        } catch {
            XCTFail("unexpected error: \(error)")
        }
    }

    func testOversizedTransferIsCancelled() async throws {
        OversizedPackProtocol.startCount = 0
        OversizedPackProtocol.stopCount = 0
        let stopped = expectation(description: "oversized download is cancelled")
        OversizedPackProtocol.onStopLoading = { stopped.fulfill() }
        defer { OversizedPackProtocol.onStopLoading = nil }

        let configuration = URLSessionConfiguration.ephemeral
        configuration.protocolClasses = [OversizedPackProtocol.self]
        configuration.timeoutIntervalForRequest = 5
        let target = FileManager.default.temporaryDirectory
            .appendingPathComponent("emmaus-pack-oversize-\(UUID().uuidString).db")
        defer { try? FileManager.default.removeItem(at: target) }
        let url = URL(string: "https://example.invalid/WEB.db")!

        do {
            _ = try await PackCatalog.streamDownload(
                from: url,
                to: target,
                limit: 8,
                expectedBytes: nil,
                configuration: configuration
            )
            XCTFail("expected tooLarge (started=\(OversizedPackProtocol.startCount), stopped=\(OversizedPackProtocol.stopCount))")
        } catch PackCatalogError.tooLarge {
            // Expected: the cap stopped the download.
        } catch {
            XCTFail("unexpected error: \(error) (started=\(OversizedPackProtocol.startCount), stopped=\(OversizedPackProtocol.stopCount))")
        }

        await fulfillment(of: [stopped], timeout: 5)
        XCTAssertEqual(OversizedPackProtocol.startCount, 1)
    }
}
