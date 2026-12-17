import SwiftUI
import AppKit

/// A classy, non-blocking celebration: a seal settles in with a soft spring and
/// fine theme-coloured sparkles. Honors Reduce Motion.
struct MilestoneCelebrationView: View {
    let milestone: Milestone
    let onDismiss: () -> Void

    @EnvironmentObject var app: AppState
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var appeared = false
    @State private var sparkleProgress: CGFloat = 0

    private var t: Theme { app.theme }

    var body: some View {
        let particles = Sparkle.make(seed: milestone.id)
        ZStack {
            Color.black.opacity(0.30)
                .ignoresSafeArea()
                .contentShape(Rectangle())
                .onTapGesture { onDismiss() }

            if !reduceMotion {
                Canvas { context, size in
                    guard sparkleProgress > 0, sparkleProgress < 1 else { return }
                    let p = sparkleProgress
                    let palette = [t.accent, t.highlight, t.selection, t.red.opacity(0.75)]
                    let center = CGPoint(x: size.width / 2, y: size.height * 0.42)
                    let unit = min(size.width, size.height)
                    for (index, s) in particles.enumerated() {
                        let distance = s.distance * unit * (0.25 + p * 1.05)
                        let x = center.x + CoreGraphics.cos(s.angle) * distance
                        let y = center.y + CoreGraphics.sin(s.angle) * distance + p * p * s.drop * unit
                        let alpha = Double(max(0, 1 - p))
                        let color = palette[index % palette.count].opacity(alpha * 0.9)
                        let rect = CGRect(x: x - s.width * unit / 2, y: y - s.height * unit / 2,
                                          width: s.width * unit, height: s.height * unit)
                        var piece = Path(roundedRect: rect, cornerRadius: s.width * unit * 0.35)
                        let rotation = CGAffineTransform(translationX: x, y: y)
                            .rotated(by: s.spin + p * s.turns * .pi * 2)
                            .translatedBy(x: -x, y: -y)
                        piece = piece.applying(rotation)
                        context.fill(piece, with: .color(color))
                    }
                }
                .ignoresSafeArea()
                .allowsHitTesting(false)
            }

            VStack(spacing: 14) {
                ZStack {
                    Circle()
                        .fill(t.accent.opacity(0.12))
                    Circle()
                        .strokeBorder(t.accent.opacity(0.55), lineWidth: 1.4)
                    Text(String(milestone.title.prefix(1)).uppercased())
                        .font(Typography.reading(size: 44, serif: true, weight: .semibold))
                        .foregroundColor(t.accent)
                }
                .frame(width: 104, height: 104)
                .scaleEffect(appeared ? 1 : 0.65)

                Text("A NEW MARK")
                    .font(.system(size: 9.5, weight: .semibold))
                    .tracking(1.6)
                    .foregroundColor(t.accent)
                Text(milestone.title)
                    .font(Typography.reading(size: 24, serif: true, weight: .semibold))
                    .foregroundColor(t.ink)
                    .multilineTextAlignment(.center)
                Text(milestone.detail)
                    .font(.system(size: 12.5))
                    .foregroundColor(t.secondary)
                    .multilineTextAlignment(.center)
                    .lineSpacing(3)
                    .fixedSize(horizontal: false, vertical: true)
                Text("Click anywhere to continue")
                    .font(.system(size: 10))
                    .foregroundColor(t.secondary.opacity(0.7))
                    .padding(.top, 4)
            }
            .padding(.horizontal, 26)
            .padding(.vertical, 28)
            .frame(width: 330)
            .background(
                RoundedRectangle(cornerRadius: 24)
                    .fill(t.card)
                    .overlay(
                        RoundedRectangle(cornerRadius: 24)
                            .strokeBorder(t.accent.opacity(0.35), lineWidth: 0.8)
                    )
            )
            .contentShape(Rectangle())
            .onTapGesture { onDismiss() }
        }
        .onAppear {
            if reduceMotion {
                appeared = true
                return
            }
            NSHapticFeedbackManager.defaultPerformer.perform(.generic, performanceTime: .now)
            withAnimation(.spring(response: 0.55, dampingFraction: 0.62)) {
                appeared = true
            }
            withAnimation(.easeOut(duration: 1.7)) {
                sparkleProgress = 1
            }
        }
    }
}

private struct Sparkle {
    let angle: CGFloat
    let distance: CGFloat
    let drop: CGFloat
    let width: CGFloat
    let height: CGFloat
    let spin: CGFloat
    let turns: CGFloat

    static func make(seed: String) -> [Sparkle] {
        var state = UInt64(bitPattern: Int64(seed.hashValue)) | 1
        func next() -> CGFloat {
            state = state &* 6364136223846793005 &+ 1442695040888963407
            return CGFloat((state >> 33) & 0xFFFFFF) / CGFloat(0xFFFFFF)
        }
        return (0..<46).map { _ in
            Sparkle(
                angle: next() * .pi * 2,
                distance: 0.35 + next() * 0.75,
                drop: 0.08 + next() * 0.22,
                width: 0.009 + next() * 0.006,
                height: 0.012 + next() * 0.010,
                spin: next() * .pi * 2,
                turns: 1 + next() * 2
            )
        }
    }
}
