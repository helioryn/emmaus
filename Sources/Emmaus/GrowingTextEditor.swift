import AppKit
import SwiftUI

/// A text field that grows with what is typed, and can be dragged taller from
/// its bottom edge. Fixed-height TextEditors forced scrolling inside short boxes.
struct GrowingTextEditor: View {
    @Binding var text: String
    var fontSize: CGFloat = 13
    var serif = true
    var minHeight: CGFloat = 56
    var maxHeight: CGFloat = 720
    var prompt: String = ""
    var theme: Theme

    @State private var width: CGFloat = 0
    @State private var autoHeight: CGFloat = 0
    @State private var manualHeight: CGFloat?
    @State private var dragStart: CGFloat?

    private var height: CGFloat {
        let auto = autoHeight == 0 ? minHeight : autoHeight
        return manualHeight ?? min(max(auto, minHeight), maxHeight)
    }

    var body: some View {
        TextEditor(text: $text)
            .font(font)
            .scrollContentBackground(.hidden)
            .frame(height: height)
            .padding(6)
            .background(RoundedRectangle(cornerRadius: 9).fill(theme.card))
            .overlay(alignment: .topLeading) {
                if text.isEmpty, !prompt.isEmpty {
                    Text(prompt)
                        .font(.system(size: 11))
                        .foregroundColor(theme.secondary.opacity(0.75))
                        .padding(.horizontal, 11)
                        .padding(.vertical, 12)
                        .allowsHitTesting(false)
                }
            }
            .overlay(alignment: .bottomTrailing) {
                ResizeGrip(theme: theme, dragging: $dragStart,
                           currentHeight: height, minHeight: minHeight, maxHeight: maxHeight,
                           manualHeight: $manualHeight)
            }
            .background(
                GeometryReader { proxy in
                    Color.clear.preference(key: EditorWidthKey.self, value: proxy.size.width)
                }
            )
            .onPreferenceChange(EditorWidthKey.self) { value in
                width = value
                recalc()
            }
            .onChange(of: text) { _, _ in recalc() }
            .onAppear { recalc() }
    }

    private var font: Font {
        serif ? Typography.reading(size: fontSize, serif: true) : .system(size: fontSize)
    }

    private func recalc() {
        guard width > 20 else { return }
        autoHeight = GrowingTextEditor.measuredHeight(text: text, width: width - 14,
                                                     fontSize: fontSize, serif: serif)
    }

    /// Approximate the wrapped height of the text in the same type.
    static func measuredHeight(text: String, width: CGFloat, fontSize: CGFloat, serif: Bool) -> CGFloat {
        let base = NSFont.systemFont(ofSize: fontSize)
        let font: NSFont
        if serif, let descriptor = base.fontDescriptor.withDesign(.serif) {
            font = NSFont(descriptor: descriptor, size: fontSize) ?? base
        } else {
            font = base
        }
        let sample = text.isEmpty ? " " : text
        let attributed = NSAttributedString(string: sample, attributes: [.font: font])
        let rect = attributed.boundingRect(
            with: NSSize(width: max(40, width), height: .greatestFiniteMagnitude),
            options: [.usesLineFragmentOrigin, .usesFontLeading]
        )
        return ceil(rect.height) + 22
    }
}

private struct EditorWidthKey: PreferenceKey {
    static var defaultValue: CGFloat = 0
    static func reduce(value: inout CGFloat, nextValue: () -> CGFloat) {
        value = max(value, nextValue())
    }
}

/// A bottom-right grip with a real hit area and a resize cursor. The drag is
/// measured from the height it had when grabbed, so it does not run away.
private struct ResizeGrip: View {
    var theme: Theme
    @Binding var dragging: CGFloat?
    var currentHeight: CGFloat
    var minHeight: CGFloat
    var maxHeight: CGFloat
    @Binding var manualHeight: CGFloat?

    @State private var hovering = false

    var body: some View {
        ZStack(alignment: .bottomTrailing) {
            Color.clear
            Capsule()
                .fill(theme.secondary.opacity(hovering ? 0.65 : 0.35))
                .frame(width: 26, height: 4)
                .padding(8)
        }
        .frame(width: 72, height: 26)
        .contentShape(Rectangle())
        .onHover { inside in
            hovering = inside
            if inside { NSCursor.resizeUpDown.push() } else { NSCursor.pop() }
        }
        .highPriorityGesture(
            DragGesture(minimumDistance: 0)
                .onChanged { value in
                    if dragging == nil { dragging = manualHeight ?? currentHeight }
                    let base = dragging ?? currentHeight
                    manualHeight = min(max(base + value.translation.height, minHeight), maxHeight)
                }
                .onEnded { _ in dragging = nil }
        )
        .onTapGesture(count: 2) { manualHeight = nil }
        .help("Drag to resize · double-click to fit the text")
    }
}
