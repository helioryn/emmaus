import XCTest
@testable import Emmaus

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
}
