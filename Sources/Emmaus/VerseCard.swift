import AppKit
import SwiftUI

/// The content and rules for a share card, kept free of views so they can be tested.
struct VerseCardSpec: Equatable {
    var verseText: String
    var reference: String
    var translationName: String
    var attribution: String
    var background: Int = 0

    static let paletteCount = 4

    static func nextBackground(_ index: Int) -> Int { (index + 1) % paletteCount }

    /// One readable credit line; duplicated licences are dropped and long text is capped.
    static func creditLine(license: String, attribution: String) -> String {
        let parts = [license, attribution]
            .map { $0.trimmingCharacters(in: .whitespacesAndNewlines).trimmingCharacters(in: CharacterSet(charactersIn: ".")) }
            .filter { !$0.isEmpty }
        var seen = Set<String>()
        let unique = parts.filter { seen.insert($0).inserted }
        let joined = unique.joined(separator: ". ")
            .replacingOccurrences(of: "\\s+", with: " ", options: .regularExpression)
        return joined.count <= 140 ? joined : String(joined.prefix(137)).trimmingCharacters(in: .whitespaces) + "…"
    }
}

private struct CardPalette {
    let top: Color
    let bottom: Color
    let ink: Color
    let muted: Color
    let accent: Color
}

private let cardPalettes: [CardPalette] = [
    CardPalette(top: Color(hex: "F4EFE5"), bottom: Color(hex: "E7DCC7"), ink: Color(hex: "241F18"),
                muted: Color(hex: "6F6353"), accent: Color(hex: "8A6A3B")),
    CardPalette(top: Color(hex: "1F2531"), bottom: Color(hex: "0E1015"), ink: Color(hex: "F3EEE4"),
                muted: Color(hex: "B7AE9E"), accent: Color(hex: "D2B47F")),
    CardPalette(top: Color(hex: "FBFAF6"), bottom: Color(hex: "EDE8DC"), ink: Color(hex: "23201A"),
                muted: Color(hex: "7A7264"), accent: Color(hex: "7C6A4E")),
    CardPalette(top: Color(hex: "E7EBE2"), bottom: Color(hex: "D3DACC"), ink: Color(hex: "1F241C"),
                muted: Color(hex: "61695A"), accent: Color(hex: "5C6B4C")),
]

/// A 600×750 pt card, rendered at 2× for sharing.
struct VerseCardView: View {
    let spec: VerseCardSpec

    private var palette: CardPalette { cardPalettes[abs(spec.background) % cardPalettes.count] }

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            Rectangle()
                .fill(palette.accent)
                .frame(width: 32, height: 1.5)
                .padding(.bottom, 26)

            Spacer(minLength: 8)

            ViewThatFits(in: .vertical) {
                verse(size: 31)
                verse(size: 28)
                verse(size: 25)
                verse(size: 22)
                verse(size: 19)
                verse(size: 16)
            }

            Spacer(minLength: 12)

            Text(spec.reference)
                .font(.system(size: 22, weight: .semibold))
                .foregroundColor(palette.accent)
            Text(spec.translationName)
                .font(.system(size: 13.5))
                .foregroundColor(palette.muted)
                .padding(.top, 6)
            if !spec.attribution.isEmpty {
                Text(spec.attribution)
                    .font(.system(size: 12))
                    .foregroundColor(palette.muted.opacity(0.9))
                    .lineLimit(2)
                    .padding(.top, 8)
            }
            Text("EMMAUS")
                .font(.system(size: 11, weight: .medium))
                .tracking(2.2)
                .foregroundColor(palette.muted)
                .padding(.top, 22)
        }
        .padding(55)
        .frame(width: 600, height: 750, alignment: .leading)
        .background(
            LinearGradient(colors: [palette.top, palette.bottom], startPoint: .topLeading, endPoint: .bottomTrailing)
        )
    }

    private func verse(size: CGFloat) -> some View {
        Text(spec.verseText)
            .font(Typography.reading(size: size, serif: true))
            .foregroundColor(palette.ink)
            .lineSpacing(size * 0.22)
            .fixedSize(horizontal: false, vertical: true)
    }
}

enum VerseCardShare {
    /// The card at 2×, 1200×1500 pixels.
    @MainActor
    static func image(_ spec: VerseCardSpec) -> NSImage? {
        let renderer = ImageRenderer(content: VerseCardView(spec: spec))
        renderer.scale = 2
        return renderer.nsImage
    }

    /// Writes a 2× PNG and opens the system share picker on the key window.
    @MainActor
    static func share(_ spec: VerseCardSpec) -> Bool {
        guard let image = image(spec) else { return false }
        let name = spec.reference
            .replacingOccurrences(of: ":", with: "-")
            .replacingOccurrences(of: "/", with: "-")
        let url = FileManager.default.temporaryDirectory
            .appendingPathComponent("Emmaus \(name).png")
        guard let tiff = image.tiffRepresentation,
              let rep = NSBitmapImageRep(data: tiff),
              let png = rep.representation(using: .png, properties: [:]) else { return false }
        do { try png.write(to: url) } catch { return false }
        guard let view = NSApp.keyWindow?.contentView else { return false }
        // Share the PNG once. Passing both the image and its file URL made some
        // destinations attach the same card twice.
        NSSharingServicePicker(items: [url]).show(relativeTo: .zero, of: view, preferredEdge: .minY)
        return true
    }
}
