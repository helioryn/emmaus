import XCTest
@testable import Emmaus

final class ReferenceParserTests: XCTestCase {

    func testReferenceWithVerse() {
        let ref = ReferenceParser.parse("John 3:16")
        XCTAssertEqual(ref?.book, 43)
        XCTAssertEqual(ref?.chapter, 3)
        XCTAssertEqual(ref?.verse, 16)
    }

    func testReferenceWithoutVerse() {
        let ref = ReferenceParser.parse("Ps 23")
        XCTAssertEqual(ref?.book, 19)
        XCTAssertEqual(ref?.chapter, 23)
        XCTAssertNil(ref?.verse)
    }

    func testNumberedBook() {
        let ref = ReferenceParser.parse("1 Cor 13:4")
        XCTAssertEqual(ref?.book, 46)
        XCTAssertEqual(ref?.chapter, 13)
        XCTAssertEqual(ref?.verse, 4)
    }

    func testCompactNumberedBook() {
        XCTAssertEqual(ReferenceParser.parse("1john 4")?.book, 62)
    }

    func testLowercaseAndPeriodSpacing() {
        let ref = ReferenceParser.parse("  gen. 1:1 ")
        XCTAssertEqual(ref?.book, 1)
        XCTAssertEqual(ref?.chapter, 1)
        XCTAssertEqual(ref?.verse, 1)
    }

    func testCompactReferenceWithPeriodSeparator() {
        let ref = ReferenceParser.parse("Gen.1:1")
        XCTAssertEqual(ref?.book, 1)
        XCTAssertEqual(ref?.chapter, 1)
        XCTAssertEqual(ref?.verse, 1)
    }

    func testNonReferenceIsNil() {
        XCTAssertNil(ReferenceParser.parse("love"))
        XCTAssertNil(ReferenceParser.parse(""))
        XCTAssertNil(ReferenceParser.parse("Narnia 1:1"))
    }

    func testSingleChapterReferencesMapToChapterOneVerse() {
        let cases: [(String, Int, Int, Int)] = [
            ("Jude 3", 65, 1, 3),
            ("Jude 1:3", 65, 1, 3),
            ("Obad 4", 31, 1, 4),
            ("Phlm 6", 57, 1, 6),
            ("2 John 5", 63, 1, 5),
            ("3 John 2", 64, 1, 2),
        ]
        for (input, book, chapter, verse) in cases {
            let ref = ReferenceParser.parse(input)
            XCTAssertEqual(ref?.book, book, input)
            XCTAssertEqual(ref?.chapter, chapter, input)
            XCTAssertEqual(ref?.verse, verse, input)
        }
    }

    func testOutOfRangeChaptersAndVersesAreRejected() {
        XCTAssertNil(ReferenceParser.parse("John 0:1"))
        XCTAssertNil(ReferenceParser.parse("John 3:0"))
        XCTAssertNil(ReferenceParser.parse("John 99:1"))
        XCTAssertNil(ReferenceParser.parse("John 3:16 extra"))
        XCTAssertNil(ReferenceParser.parse("Jude 0"))
        XCTAssertNil(ReferenceParser.parse("Jude 3:2"))
        let jude99 = ReferenceParser.parse("Jude 99")
        XCTAssertEqual(jude99?.book, 65)
        XCTAssertEqual(jude99?.chapter, 1)
        XCTAssertEqual(jude99?.verse, 99)
    }

    func testValidatedDropsAMissingVerse() {
        let existing: Set<String> = ["43:3:16", "65:1:3"]
        let hasVerse: (Int, Int, Int) -> Bool = { book, chapter, verse in
            existing.contains("\(book):\(chapter):\(verse)")
        }
        let valid = ReferenceParser.parse("John 3:16")!
        XCTAssertEqual(ReferenceParser.validated(valid, hasVerse: hasVerse).verse, 16)

        let missing = ReferenceParser.parse("John 3:99")!
        let checked = ReferenceParser.validated(missing, hasVerse: hasVerse)
        XCTAssertEqual(checked.book, 43)
        XCTAssertEqual(checked.chapter, 3)
        XCTAssertNil(checked.verse)

        let jude3 = ReferenceParser.parse("Jude 3")!
        XCTAssertEqual(ReferenceParser.validated(jude3, hasVerse: hasVerse).verse, 3)
    }

    func testLabel() {
        XCTAssertEqual(ReferenceParser.label(book: 43, chapter: 3, verse: 16), "John 3:16")
        XCTAssertEqual(ReferenceParser.label(book: 19, chapter: 23), "Psalms 23")
    }
}

