import SwiftUI

/// Jump to any book and chapter without leaving the reader.
struct ReferenceJumpView: View {
    @EnvironmentObject var app: AppState
    @Environment(\.dismiss) private var dismiss

    @State private var query = ""
    @State private var bookId: Int = 1
    @FocusState private var searchFocused: Bool

    private var books: [Book] {
        let all = app.bible.books
        guard !query.trimmingCharacters(in: .whitespaces).isEmpty else { return all }
        let needle = query.lowercased()
        return all.filter { $0.name.lowercased().contains(needle) || $0.short.lowercased().contains(needle) }
    }

    private var currentBook: Book? { app.bible.book(bookId) }

    var body: some View {
        let t = app.theme
        VStack(spacing: 0) {
            HStack(alignment: .firstTextBaseline) {
                Text("Go to")
                    .font(Typography.reading(size: 22, serif: true, weight: .semibold))
                    .foregroundColor(t.ink)
                Spacer()
                Button("Done") { dismiss() }
                    .buttonStyle(.plain)
                    .font(.system(size: 11.5))
                    .foregroundColor(t.secondary)
                    .keyboardShortcut(.escape, modifiers: [])
            }
            .padding(.horizontal, 20)
            .padding(.top, 16)
            .padding(.bottom, 10)

            HStack(spacing: 0) {
                bookColumn(t)
                    .frame(width: 292)
                Rectangle().fill(t.border.opacity(0.6)).frame(width: 1)
                chapterColumn(t)
            }
        }
        .frame(width: 780, height: 580)
        .background(t.bg)
        .onAppear {
            bookId = app.bookId
            searchFocused = true
        }
    }

    private func bookColumn(_ t: Theme) -> some View {
        VStack(spacing: 8) {
            HStack(spacing: 6) {
                Image(systemName: "magnifyingglass")
                    .font(.system(size: 10))
                    .foregroundColor(t.secondary)
                TextField("Book name", text: $query)
                    .textFieldStyle(.plain)
                    .font(.system(size: 12))
                    .focused($searchFocused)
            }
            .padding(.horizontal, 10)
            .padding(.vertical, 7)
            .background(RoundedRectangle(cornerRadius: 8).fill(t.card))
            .padding(.horizontal, 12)

            ScrollView {
                LazyVStack(alignment: .leading, spacing: 1) {
                    ForEach(books) { book in
                        Button {
                            bookId = book.id
                        } label: {
                            HStack {
                                Text(book.name)
                                    .font(.system(size: 12, weight: book.id == bookId ? .semibold : .regular))
                                    .foregroundColor(book.id == bookId ? t.accent : t.ink.opacity(0.9))
                                Spacer()
                                Text("\(book.chapters)")
                                    .font(.system(size: 9.5))
                                    .foregroundColor(t.secondary)
                            }
                            .padding(.horizontal, 12)
                            .padding(.vertical, 4)
                            .background(
                                RoundedRectangle(cornerRadius: 6)
                                    .fill(book.id == bookId ? t.accent.opacity(0.10) : .clear)
                            )
                            .contentShape(Rectangle())
                        }
                        .buttonStyle(.plain)
                    }
                }
                .padding(.horizontal, 6)
                .padding(.bottom, 10)
            }
        }
        .padding(.top, 4)
    }

    private func chapterColumn(_ t: Theme) -> some View {
        let chapters = currentBook?.chapters ?? 0
        return VStack(alignment: .leading, spacing: 12) {
            HStack(alignment: .firstTextBaseline, spacing: 8) {
                Text(currentBook?.name ?? "")
                    .font(Typography.reading(size: 20, serif: true, weight: .semibold))
                    .foregroundColor(t.ink)
                Text("\(chapters) chapters")
                    .font(.system(size: 10))
                    .foregroundColor(t.secondary)
                Spacer()
                if let id = currentBook?.id {
                    Button("Overview") {
                        app.openBookOverview(book: id)
                        dismiss()
                    }
                    .buttonStyle(.plain)
                    .font(.system(size: 10.5))
                    .foregroundColor(t.accent)
                }
            }
            ScrollView {
                LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 6), count: 6), spacing: 6) {
                    ForEach(1...max(1, chapters), id: \.self) { number in
                        let current = number == app.chapter && bookId == app.bookId
                        Button {
                            app.open(book: bookId, chapter: number)
                            dismiss()
                        } label: {
                            Text("\(number)")
                                .font(.system(size: 12, weight: current ? .semibold : .regular))
                                .foregroundColor(current ? t.accent : t.ink.opacity(0.9))
                                .frame(maxWidth: .infinity)
                                .frame(height: 30)
                                .background(
                                    RoundedRectangle(cornerRadius: 7)
                                        .fill(current ? t.accent.opacity(0.12) : t.card)
                                )
                                .overlay(
                                    RoundedRectangle(cornerRadius: 7)
                                        .strokeBorder(current ? t.accent.opacity(0.5) : t.border.opacity(0.6), lineWidth: 0.7)
                                )
                                .contentShape(Rectangle())
                        }
                        .buttonStyle(.plain)
                    }
                }
                .padding(.bottom, 12)
            }
        }
        .padding(16)
    }
}
