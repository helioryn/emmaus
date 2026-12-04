import SwiftUI

/// Global book picker, matching the mobile app's Browse books flow.
struct BookBrowserView: View {
    @EnvironmentObject var app: AppState
    @Environment(\.dismiss) private var dismiss

    @State private var query = ""
    @State private var testament = "OT"

    private var books: [Book] {
        let all = app.bible.books.filter { testament == "OT" ? $0.isOT : !$0.isOT }
        guard !query.isEmpty else { return all }
        return all.filter {
            $0.name.localizedCaseInsensitiveContains(query)
                || $0.short.localizedCaseInsensitiveContains(query)
        }
    }

    var body: some View {
        let t = app.theme
        VStack(spacing: 0) {
            HStack(alignment: .firstTextBaseline) {
                Text("Browse books")
                    .font(Typography.reading(size: 26, serif: true, weight: .semibold))
                    .foregroundColor(t.ink)
                Spacer()
                Button {
                    dismiss()
                } label: {
                    Image(systemName: "xmark")
                        .font(.system(size: 11, weight: .semibold))
                        .foregroundColor(t.secondary)
                }
                .buttonStyle(.plain)
                .accessibilityLabel("Close")
            }
            .padding(.horizontal, 22)
            .padding(.top, 18)

            HStack(spacing: 10) {
                Picker("Testament", selection: $testament) {
                    Text("Old Testament").tag("OT")
                    Text("New Testament").tag("NT")
                }
                .pickerStyle(.segmented)
                .labelsHidden()
                .frame(width: 260)

                HStack(spacing: 6) {
                    Image(systemName: "magnifyingglass")
                        .font(.system(size: 11))
                        .foregroundColor(t.secondary)
                    TextField("Search books", text: $query)
                        .textFieldStyle(.plain)
                        .font(.system(size: 12))
                        .foregroundColor(t.ink)
                }
                .padding(.horizontal, 9)
                .padding(.vertical, 6)
                .background(RoundedRectangle(cornerRadius: 7).fill(t.card))
                .overlay(RoundedRectangle(cornerRadius: 7).strokeBorder(t.border.opacity(0.7), lineWidth: 0.6))
            }
            .padding(.horizontal, 22)
            .padding(.vertical, 14)

            ScrollView {
                LazyVGrid(columns: [GridItem(.adaptive(minimum: 150), spacing: 8)], spacing: 8) {
                    ForEach(books) { book in
                        Button {
                            app.openBookOverview(book: book.id)
                            dismiss()
                        } label: {
                            VStack(alignment: .leading, spacing: 3) {
                                Text(book.name)
                                    .font(.system(size: 12.5, weight: .medium))
                                    .foregroundColor(t.ink)
                                    .lineLimit(1)
                                Text("\(book.chapters) chapters · \(book.genre)")
                                    .font(.system(size: 9.5))
                                    .foregroundColor(t.secondary)
                                    .lineLimit(1)
                            }
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .padding(.horizontal, 10)
                            .padding(.vertical, 8)
                            .background(RoundedRectangle(cornerRadius: 8).fill(t.card))
                            .overlay(RoundedRectangle(cornerRadius: 8).strokeBorder(t.border.opacity(0.6), lineWidth: 0.6))
                        }
                        .buttonStyle(.plain)
                    }
                }
                .padding(.horizontal, 22)
                .padding(.bottom, 20)
            }
        }
        .frame(width: 620, height: 560)
        .background(t.bg)
    }
}
