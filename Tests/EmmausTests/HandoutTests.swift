import PDFKit
import XCTest
@testable import Emmaus

final class HandoutTests: XCTestCase {
    /// Built from local components so the expected string does not depend on the
    /// machine's timezone (an epoch constant failed on a UTC CI runner).
    private let day = Calendar.current.date(from: DateComponents(year: 2026, month: 12, day: 1))!

    func testIncludesTextCreditAndDate() {
        let md = Handout.chapter(
            reference: "John 1",
            translationName: "King James Version",
            credit: "Public domain.",
            verses: [(1, "In the beginning was the Word."), (2, "The same was in the beginning.")],
            notes: [:],
            exportedOn: day
        )
        XCTAssertTrue(md.hasPrefix("# John 1"))
        XCTAssertTrue(md.contains("**1** In the beginning was the Word."))
        XCTAssertTrue(md.contains("Scripture: Public domain."))
        XCTAssertFalse(md.contains("## Notes"))
        XCTAssertTrue(md.hasSuffix("Prepared with Emmaus on 2026-12-01."))
    }

    func testNotesAreListedInVerseOrderWithLineBreaksFlattened() {
        let md = Handout.chapter(
            reference: "John 1",
            translationName: "KJV",
            credit: "",
            verses: [(1, "a"), (2, "b"), (3, "c")],
            notes: [3: "Third\nline", 1: "First"],
            exportedOn: day
        )
        guard let first = md.range(of: "- **1** First"),
              let third = md.range(of: "- **3** Third line") else {
            return XCTFail("notes missing from handout")
        }
        XCTAssertLessThan(first.lowerBound, third.lowerBound)
        XCTAssertFalse(md.contains("Scripture:"))
    }

    @MainActor
    func testPDFIsPaginatedForALongChapter() throws {
        let verses = (1...176).map { (number: $0, text: "Verse \($0) of a long psalm, with enough words to wrap across the page width.") }
        let content = HandoutContent(
            reference: "Psalms 119",
            translationName: "King James Version",
            credit: "Public domain.",
            verses: verses,
            notes: [1: "A note that is long enough to matter.", 88: "Another note."],
            exportedOn: day
        )
        let url = FileManager.default.temporaryDirectory
            .appendingPathComponent("handout-\(UUID().uuidString).pdf")
        defer { try? FileManager.default.removeItem(at: url) }

        XCTAssertTrue(Handout.writePDF(content, to: url))
        let pages = try XCTUnwrap(PDFDocument(url: url)).pageCount
        XCTAssertGreaterThanOrEqual(pages, 3)
    }
}
