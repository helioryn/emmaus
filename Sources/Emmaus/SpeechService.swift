import Foundation
import AVFoundation

/// Read-aloud pace as a multiplier of the rates Emmaus used before this setting
/// existed (1.0×). The default is slower, because readers said the old pace was
/// too fast. Kept free of AVFoundation so the maths can be tested.
enum ReadingSpeed {
    struct Preset: Identifiable {
        let multiplier: Double
        let name: String
        var id: Double { multiplier }
    }

    static let minimum = 0.6
    static let maximum = 1.3
    static let step = 0.05
    static let standard = 0.75

    /// The rates used before this setting: chapter, word, slow word.
    static let chapterBaseRate: Float = 0.46
    static let wordBaseRate: Float = 0.38
    static let slowWordBaseRate: Float = 0.27

    static let presets: [Preset] = [
        Preset(multiplier: 0.6, name: "Slower"),
        Preset(multiplier: standard, name: "Default"),
        Preset(multiplier: 1.0, name: "Original speed"),
        Preset(multiplier: 1.25, name: "Faster"),
    ]

    /// Snaps to the slider's step and stays inside the supported range.
    static func clamped(_ multiplier: Double) -> Double {
        guard multiplier.isFinite else { return standard }
        let snapped = (multiplier / step).rounded() * step
        let bounded = min(maximum, max(minimum, snapped))
        return (bounded * 100).rounded() / 100
    }

    static func fromSetting(_ raw: String?) -> Double {
        guard let raw, let value = Double(raw) else { return standard }
        return clamped(value)
    }

    /// Two decimals with a dot, independent of the system locale.
    private static func decimal(_ multiplier: Double) -> String {
        let hundredths = Int((clamped(multiplier) * 100).rounded())
        let fraction = hundredths % 100
        return "\(hundredths / 100).\(fraction < 10 ? "0\(fraction)" : "\(fraction)")"
    }

    static func storageValue(_ multiplier: Double) -> String {
        decimal(multiplier)
    }

    static func label(_ multiplier: Double) -> String {
        "\(decimal(multiplier))×"
    }

    static func chapterRate(_ multiplier: Double) -> Float {
        chapterBaseRate * Float(clamped(multiplier))
    }

    static func wordRate(_ multiplier: Double, slow: Bool = false) -> Float {
        (slow ? slowWordBaseRate : wordBaseRate) * Float(clamped(multiplier))
    }
}

/// A voice the reader can choose, described without the AVFoundation type so the
/// ordering and labels can be tested.
struct VoiceDescriptor: Identifiable, Hashable {
    let id: String
    let name: String
    let language: String
    let quality: String
    let gender: String?

    var label: String {
        [name, gender, quality == "Default" ? nil : quality]
            .compactMap { $0 }
            .joined(separator: " · ")
    }
}

final class SpeechService: NSObject, ObservableObject, AVSpeechSynthesizerDelegate {
    @Published var isSpeaking = false
    @Published var currentVerse: Int?
    @Published var lastError: String?

    private let synth = AVSpeechSynthesizer()
    private var queue: [(Int, String)] = []
    private var queueLanguage = "en"
    private var queueVoiceID: String?
    private var isChapter = false
    private var currentIndex = 0
    private var isWord = false
    /// The user's reading speed; 1.0× is the pace used before the setting existed.
    var speedMultiplier: Double = ReadingSpeed.standard

    override init() {
        super.init()
        synth.delegate = self
    }

    static func normalizedLanguage(_ code: String) -> String {
        switch code {
        case "he": return "he-IL"
        case "grc", "el": return "el-GR"
        case "ar": return "ar-SA"
        case "la": return "it-IT"
        case "en": return "en-US"
        default: return code
        }
    }

    /// Every installed voice for the language, best first. Used by the picker.
    static func descriptors(for code: String) -> [VoiceDescriptor] {
        let lang = normalizedLanguage(code)
        return sorted(descriptors().filter { $0.language.hasPrefix(String(lang.prefix(2))) })
    }

    /// macOS ships joke voices (Bells, Bad News, Zarvox) beside the real ones.
    /// They are fine for playing, not for reading Scripture aloud.
    static let noveltyVoices: Set<String> = [
        "Bad News", "Bahh", "Bells", "Boing", "Bubbles", "Cellos", "Deranged",
        "Good News", "Jester", "Organ", "Superstar", "Trinoids", "Whisper",
        "Wobble", "Zarvox",
    ]

    static func isNovelty(_ name: String) -> Bool {
        noveltyVoices.contains(name)
    }

    static func descriptors() -> [VoiceDescriptor] {
        AVSpeechSynthesisVoice.speechVoices().filter { !isNovelty($0.name) }.map { voice in
            VoiceDescriptor(
                id: voice.identifier,
                name: voice.name,
                language: voice.language,
                quality: qualityLabel(voice),
                gender: genderLabel(voice)
            )
        }
    }

    /// Premium, then enhanced, then the compact voices; name breaks ties.
    static func sorted(_ voices: [VoiceDescriptor]) -> [VoiceDescriptor] {
        voices.sorted { a, b in
            let qa = qualityRank(a.quality), qb = qualityRank(b.quality)
            if qa != qb { return qa > qb }
            return a.name.localizedCaseInsensitiveCompare(b.name) == .orderedAscending
        }
    }

    static func qualityRank(_ quality: String) -> Int {
        switch quality {
        case "Premium": return 3
        case "Enhanced": return 2
        default: return 1
        }
    }

    static func qualityLabel(_ voice: AVSpeechSynthesisVoice) -> String {
        switch voice.quality {
        case .premium: return "Premium"
        case .enhanced: return "Enhanced"
        default: return "Default"
        }
    }

    static func genderLabel(_ voice: AVSpeechSynthesisVoice) -> String? {
        switch voice.gender {
        case .male: return "Male"
        case .female: return "Female"
        default: return nil
        }
    }

    /// The chosen voice when it exists for this language, otherwise the best installed one.
    static func voice(for code: String, preferredID: String? = nil) -> AVSpeechSynthesisVoice? {
        let lang = normalizedLanguage(code)
        let prefix = String(lang.prefix(2))
        let all = AVSpeechSynthesisVoice.speechVoices()
        if let preferredID, let match = all.first(where: { $0.identifier == preferredID && $0.language.hasPrefix(prefix) }) {
            return match
        }
        let voices = all.filter { $0.language.hasPrefix(prefix) }
        guard !voices.isEmpty else { return AVSpeechSynthesisVoice(language: lang) }
        return voices.sorted { rank($0) > rank($1) }.first
    }

    private static func rank(_ v: AVSpeechSynthesisVoice) -> Int {
        var r = 0
        switch v.quality {
        case .premium: r += 30
        case .enhanced: r += 20
        default: r += 10
        }
        if v.language.contains("US") { r += 2 }
        if v.name.contains("Samantha") || v.name.contains("Ava") { r += 3 }
        return r
    }

    var voiceDescription: String {
        let voices = AVSpeechSynthesisVoice.speechVoices()
        let groups = ["he-IL": "Hebrew", "el-GR": "Greek", "ar": "Arabic", "it-IT": "Latin (Italian voice)"]
        var lines: [String] = []
        for (code, name) in groups {
            if let v = voices.first(where: { $0.language.hasPrefix(String(code.prefix(2))) && code != "it-IT" }) ?? voices.first(where: { $0.language == code }) {
                lines.append("\(name): \(v.name) (\(v.language))")
            } else {
                lines.append("\(name): not installed — download in System Settings → Accessibility → Spoken Content → System Voice → Manage Voices")
            }
        }
        return lines.joined(separator: "\n")
    }

    func speakWord(_ word: String, language: String, slow: Bool = false, preferredVoiceID: String? = nil) {
        stop()
        let clean = word.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !clean.isEmpty else { return }
        isWord = true
        isChapter = false
        let utterance = AVSpeechUtterance(string: clean)
        utterance.voice = Self.voice(for: language, preferredID: preferredVoiceID)
        utterance.rate = ReadingSpeed.wordRate(speedMultiplier, slow: slow)
        utterance.pitchMultiplier = 1.0
        utterance.preUtteranceDelay = 0.05
        isSpeaking = true
        synth.speak(utterance)
    }

    func speakChapter(_ verses: [(Int, String)], language: String, preferredVoiceID: String? = nil) {
        stop()
        guard !verses.isEmpty else { return }
        isWord = false
        isChapter = true
        queue = verses
        queueLanguage = language
        queueVoiceID = preferredVoiceID
        currentIndex = 0
        isSpeaking = true
        speakNextInQueue()
    }

    private func speakNextInQueue() {
        guard isChapter, currentIndex < queue.count else {
            finish()
            return
        }
        let (verse, text) = queue[currentIndex]
        currentVerse = verse
        let utterance = AVSpeechUtterance(string: text)
        utterance.voice = Self.voice(for: queueLanguage, preferredID: queueVoiceID)
        utterance.rate = ReadingSpeed.chapterRate(speedMultiplier)
        utterance.pitchMultiplier = 0.98
        utterance.postUtteranceDelay = 0.28
        synth.speak(utterance)
    }

    func stop() {
        synth.stopSpeaking(at: .immediate)
        queue = []
        currentVerse = nil
        isSpeaking = false
    }

    private func finish() {
        isSpeaking = false
        isChapter = false
        isWord = false
        currentVerse = nil
        queue = []
    }

    func speechSynthesizer(_ synthesizer: AVSpeechSynthesizer, didFinish utterance: AVSpeechUtterance) {
        if isChapter {
            currentIndex += 1
            speakNextInQueue()
        } else if isWord {
            finish()
        }
    }

    func speechSynthesizer(_ synthesizer: AVSpeechSynthesizer, didCancel utterance: AVSpeechUtterance) {
        finish()
    }
}
