import XCTest
@testable import Emmaus

final class StrongsSearchTests: XCTestCase {
    func testInflectionsAreStemmed() {
        XCTAssertTrue(StrongsSearch.terms(for: "sanctified").contains("sanctify"))
        XCTAssertEqual(StrongsSearch.terms(for: "Christ"), ["christ"])
    }

    func testNumberParsing() {
        XCTAssertEqual(StrongsSearch.number(of: "G5547"), 5547)
        XCTAssertEqual(StrongsSearch.number(of: "H6942G"), 6942)
        XCTAssertEqual(StrongsSearch.number(of: "G20010"), 20010)
    }

    func testChristFindsTheGreekWordNotGaius() throws {
        let store = BibleStore(db: try openLibraryDatabase())
        let results = store.searchStrongs("Christ")
        XCTAssertEqual(results.first?.id, "G5547")
    }

    func testSanctifiedFindsTheCommonVerb() throws {
        let store = BibleStore(db: try openLibraryDatabase())
        let ids = store.searchStrongs("sanctified").prefix(6).map(\.id)
        XCTAssertTrue(ids.contains("G37"), "expected G37 among \(ids)")
        XCTAssertEqual(ids.first, "G37")
    }
}
