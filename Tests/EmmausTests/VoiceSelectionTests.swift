import XCTest
@testable import Emmaus

final class VoiceSelectionTests: XCTestCase {
    private func voice(_ name: String, quality: String, gender: String?) -> VoiceDescriptor {
        VoiceDescriptor(id: name, name: name, language: "en-US", quality: quality, gender: gender)
    }

    func testPremiumThenEnhancedThenDefault() {
        let sorted = SpeechService.sorted([
            voice("Compact", quality: "Default", gender: nil),
            voice("Zoe", quality: "Enhanced", gender: "Female"),
            voice("Evan", quality: "Premium", gender: "Male"),
        ])
        XCTAssertEqual(sorted.map(\.name), ["Evan", "Zoe", "Compact"])
    }

    func testNameBreaksTiesWithoutCase() {
        let sorted = SpeechService.sorted([
            voice("samantha", quality: "Enhanced", gender: nil),
            voice("Alex", quality: "Enhanced", gender: nil),
        ])
        XCTAssertEqual(sorted.map(\.name), ["Alex", "samantha"])
    }

    func testLabelShowsGenderAndHidesDefaultQuality() {
        XCTAssertEqual(voice("Samantha", quality: "Enhanced", gender: "Female").label,
                       "Samantha · Female · Enhanced")
        XCTAssertEqual(voice("Daniel", quality: "Default", gender: "Male").label,
                       "Daniel · Male")
        XCTAssertEqual(voice("Unknown", quality: "Default", gender: nil).label, "Unknown")
    }

    func testQualityRanksAreOrdered() {
        XCTAssertGreaterThan(SpeechService.qualityRank("Premium"), SpeechService.qualityRank("Enhanced"))
        XCTAssertGreaterThan(SpeechService.qualityRank("Enhanced"), SpeechService.qualityRank("Default"))
    }

    func testNoveltyVoicesAreExcluded() {
        XCTAssertTrue(SpeechService.isNovelty("Bells"))
        XCTAssertTrue(SpeechService.isNovelty("Zarvox"))
        XCTAssertFalse(SpeechService.isNovelty("Daniel"))
        XCTAssertTrue(SpeechService.descriptors(for: "en").allSatisfy { !SpeechService.isNovelty($0.name) })
    }
}
