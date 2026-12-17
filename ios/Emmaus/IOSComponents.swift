import SwiftUI

// MARK: - Layout

/// Wraps subviews onto as many rows as they need (used for tappable words and chips).
struct FlowLayout: Layout {
    var spacing: CGFloat = 0
    var lineSpacing: CGFloat = 6

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        let maxWidth = proposal.width ?? .infinity
        var x: CGFloat = 0
        var y: CGFloat = 0
        var lineHeight: CGFloat = 0
        var widest: CGFloat = 0
        for subview in subviews {
            let size = subview.sizeThatFits(.unspecified)
            if x > 0 && x + size.width > maxWidth {
                x = 0
                y += lineHeight + lineSpacing
                lineHeight = 0
            }
            x += size.width + spacing
            widest = max(widest, x - spacing)
            lineHeight = max(lineHeight, size.height)
        }
        return CGSize(width: min(widest, maxWidth.isFinite ? maxWidth : widest), height: y + lineHeight)
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        var x = bounds.minX
        var y = bounds.minY
        var lineHeight: CGFloat = 0
        for subview in subviews {
            let size = subview.sizeThatFits(.unspecified)
            if x > bounds.minX && x + size.width > bounds.maxX {
                x = bounds.minX
                y += lineHeight + lineSpacing
                lineHeight = 0
            }
            subview.place(at: CGPoint(x: x, y: y), proposal: ProposedViewSize(size))
            x += size.width + spacing
            lineHeight = max(lineHeight, size.height)
        }
    }
}

// MARK: - Small shared views

struct SectionLabel: View {
    var text: String
    var theme: Theme

    var body: some View {
        Text(text.uppercased())
            .font(.system(size: 10.5, weight: .semibold))
            .tracking(1.1)
            .foregroundColor(theme.secondary)
    }
}

struct ProgressBar: View {
    var value: Double
    var theme: Theme

    var body: some View {
        GeometryReader { geo in
            ZStack(alignment: .leading) {
                Capsule().fill(theme.border.opacity(0.5))
                Capsule()
                    .fill(theme.accent.opacity(0.8))
                    .frame(width: max(3, geo.size.width * min(max(value, 0), 1)))
            }
        }
    }
}

struct SoftButtonStyle: ButtonStyle {
    var theme: Theme
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(.system(size: 13, weight: .medium))
            .foregroundColor(theme.ink)
            .padding(.horizontal, 13)
            .padding(.vertical, 8)
            .background(
                RoundedRectangle(cornerRadius: 9, style: .continuous)
                    .fill(theme.accent.opacity(configuration.isPressed ? 0.18 : 0.09))
            )
            .contentShape(Rectangle())
    }
}

struct ScreenHeader: View {
    var title: String
    var subtitle: String?
    var theme: Theme

    var body: some View {
        VStack(alignment: .leading, spacing: 3) {
            Text(title)
                .font(Typography.reading(size: 30, serif: true, weight: .semibold))
                .foregroundColor(theme.ink)
            if let subtitle, !subtitle.isEmpty {
                Text(subtitle)
                    .font(.system(size: 11.5))
                    .foregroundColor(theme.secondary)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.horizontal, 20)
        .padding(.top, 10)
        .padding(.bottom, 10)
    }
}

struct CircleIconButton: View {
    var systemName: String
    var theme: Theme
    var action: () -> Void

    var body: some View {
        Button(action: action) {
            Image(systemName: systemName)
                .font(.system(size: 14, weight: .medium))
                .foregroundColor(theme.ink.opacity(0.82))
                .frame(width: 36, height: 36)
                .background(Circle().fill(theme.card))
                .overlay(Circle().strokeBorder(theme.border.opacity(0.8), lineWidth: 0.7))
        }
        .buttonStyle(.plain)
    }
}

// MARK: - Misc

enum TextUtil {
    /// Splits text into word chunks with a flag saying whether a space followed.
    static func splitWords(_ text: String) -> [(String, Bool)] {
        var out: [(String, Bool)] = []
        var current = ""
        for ch in text {
            if ch == " " {
                if !current.isEmpty {
                    out.append((current, true))
                    current = ""
                } else if let last = out.last {
                    out[out.count - 1] = (last.0 + " ", last.1)
                } else {
                    current = " "
                }
            } else if ch == "\n" {
                if !current.isEmpty {
                    out.append((current, true))
                    current = ""
                }
            } else {
                current.append(ch)
            }
        }
        if !current.isEmpty { out.append((current, false)) }
        return out
    }
}
