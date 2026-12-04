import SwiftUI

/// The full text of a dictionary or lexicon entry, when the inline preview is clipped.
struct DictionaryDetailView: View {
    @EnvironmentObject var app: AppState
    @Environment(\.dismiss) private var dismiss
    let entry: DictionaryEntry

    var body: some View {
        let t = app.theme
        VStack(alignment: .leading, spacing: 0) {
            HStack(alignment: .firstTextBaseline) {
                VStack(alignment: .leading, spacing: 3) {
                    Text(entry.headword)
                        .font(Typography.reading(size: 26, serif: true, weight: .semibold))
                        .foregroundColor(t.ink)
                    Text(entry.source)
                        .font(.system(size: 10, weight: .medium))
                        .foregroundColor(t.secondary)
                }
                Spacer()
                Button("Done") { dismiss() }
                    .buttonStyle(.plain)
                    .font(.system(size: 11.5))
                    .foregroundColor(t.secondary)
                    .keyboardShortcut(.escape, modifiers: [])
            }
            .padding(.horizontal, 22)
            .padding(.top, 20)
            .padding(.bottom, 12)

            Divider().overlay(t.border.opacity(0.7))

            ScrollView {
                Text(entry.body)
                    .font(Typography.reading(size: 13.5, serif: true))
                    .foregroundColor(t.ink.opacity(0.92))
                    .lineSpacing(4)
                    .textSelection(.enabled)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(22)
            }
        }
        .frame(width: 600, height: 560)
        .background(t.bg)
    }
}
