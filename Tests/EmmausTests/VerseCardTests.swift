import AppKit
import SwiftUI
import XCTest
@testable import Emmaus

final class VerseCardTests: XCTestCase {
    func testCreditDropsDuplicatesAndCollapsesWhitespace() {
        XCTAssertEqual(
            VerseCardSpec.creditLine(license: "Public Domain.", attribution: "  King James   Version (1769) "),
            "Public Domain. King James Version (1769)"
        )
        XCTAssertEqual(
            VerseCardSpec.creditLine(license: "Public Domain", attribution: "Public Domain."),
            "Public Domain"
        )
    }

    func testCreditIsCapped() {
        let line = VerseCardSpec.creditLine(license: String(repeating: "x", count: 300), attribution: "")
        XCTAssertLessThanOrEqual(line.count, 140)
        XCTAssertTrue(line.hasSuffix("…"))
    }

    func testBackgroundsRotate() {
        var index = 0
        for _ in 0..<VerseCardSpec.paletteCount { index = VerseCardSpec.nextBackground(index) }
        XCTAssertEqual(index, 0)
        XCTAssertEqual(VerseCardSpec.nextBackground(2), 3)
        XCTAssertEqual(VerseCardSpec.nextBackground(3), 0)
    }

    @MainActor
    func testCardRendersAtShareResolution() throws {
        let spec = VerseCardSpec(
            verseText: "In the beginning was the Word, and the Word was with God, and the Word was God.",
            reference: "John 1:1",
            translationName: "King James Version",
            attribution: "Public Domain.",
            background: 1
        )
        let renderer = ImageRenderer(content: VerseCardView(spec: spec))
        renderer.scale = 2
        let image = try XCTUnwrap(renderer.nsImage)
        XCTAssertEqual(image.size, NSSize(width: 600, height: 750))
        let rep = try XCTUnwrap(image.tiffRepresentation.flatMap(NSBitmapImageRep.init(data:)))
        XCTAssertEqual(rep.pixelsWide, 1200)
        XCTAssertEqual(rep.pixelsHigh, 1500)
    }
}
