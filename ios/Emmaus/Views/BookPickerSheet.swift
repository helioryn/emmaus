import SwiftUI

struct BookPickerSheet: View {
    @EnvironmentObject var app: IOSAppModel
    @Environment(\.dismiss) private var dismiss
    @State private var picked: Book?

    var body: some View {
        let t = app.theme
        ZStack {
            t.bg.ignoresSafeArea()
            if let book = picked {
                chapterGrid(book)
            } else {
                bookList
            }
        }
        .preferredColorScheme(t.isDark ? .dark : .light)
    }

    private var bookList: some View {
        let t = app.theme
        return VStack(spacing: 0) {
            HStack {
                Text("Choose a book")
                    .font(Typography.reading(size: 24, serif: true, weight: .semibold))
                    .foregroundColor(t.ink)
                Spacer()
                Button("Done") { dismiss() }
                    .font(.system(size: 13, weight: .medium))
                    .foregroundColor(t.accent)
            }
            .padding(.horizontal, 20)
            .padding(.top, 18)
            .padding(.bottom, 8)

            ScrollView {
                LazyVStack(alignment: .leading, spacing: 0, pinnedViews: []) {
                    ForEach(["OT", "NT"], id: \.self) { testament in
                        let books = app.bible.books.filter { $0.testament == testament }
                        SectionLabel(text: testament == "OT" ? "Old Testament" : "New Testament", theme: t)
                            .padding(.horizontal, 20)
                            .padding(.top, 14)
                            .padding(.bottom, 6)
                        ForEach(books) { book in
                            Button {
                                if app.bookId == book.id {
                                    picked = book
                                } else {
                                    picked = book
                                }
                            } label: {
                                HStack {
                                    Text(book.name)
                                        .font(Typography.reading(size: 16, serif: true, weight: app.bookId == book.id ? .semibold : .regular))
                                        .foregroundColor(app.bookId == book.id ? t.accent : t.ink)
                                    Spacer()
                                    Text("\(book.chapters)")
                                        .font(.system(size: 11))
                                        .foregroundColor(t.secondary.opacity(0.8))
                                    Image(systemName: "chevron.right")
                                        .font(.system(size: 10, weight: .semibold))
                                        .foregroundColor(t.secondary.opacity(0.6))
                                }
                                .padding(.horizontal, 20)
                                .padding(.vertical, 10)
                                .contentShape(Rectangle())
                            }
                            .buttonStyle(.plain)
                            Divider().overlay(t.border.opacity(0.45)).padding(.leading, 20)
                        }
                    }
                }
                .padding(.bottom, 20)
            }
        }
    }

    private func chapterGrid(_ book: Book) -> some View {
        let t = app.theme
        return VStack(spacing: 0) {
            HStack(spacing: 10) {
                Button {
                    picked = nil
                } label: {
                    Label("Books", systemImage: "chevron.left")
                        .font(.system(size: 13, weight: .medium))
                        .foregroundColor(t.accent)
                }
                .buttonStyle(.plain)
                Spacer()
                Button("Done") { dismiss() }
                    .font(.system(size: 13, weight: .medium))
                    .foregroundColor(t.accent)
            }
            .padding(.horizontal, 20)
            .padding(.top, 18)
            .padding(.bottom, 6)
            VStack(alignment: .leading, spacing: 2) {
                Text(book.name)
                    .font(Typography.reading(size: 26, serif: true, weight: .semibold))
                    .foregroundColor(t.ink)
                Text("\(book.chapters) chapters")
                    .font(.system(size: 11))
                    .foregroundColor(t.secondary)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.horizontal, 20)
            .padding(.bottom, 12)

            ScrollView {
                LazyVGrid(columns: [GridItem(.adaptive(minimum: 52), spacing: 10)], spacing: 10) {
                    ForEach(1...max(1, book.chapters), id: \.self) { number in
                        Button {
                            app.open(book: book.id, chapter: number)
                            dismiss()
                        } label: {
                            Text("\(number)")
                                .font(Typography.reading(size: 16, serif: true, weight: .medium))
                                .foregroundColor(app.bookId == book.id && app.chapter == number ? t.bg : t.ink)
                                .frame(width: 52, height: 48)
                                .background(
                                    RoundedRectangle(cornerRadius: 10, style: .continuous)
                                        .fill(app.bookId == book.id && app.chapter == number ? t.accent : t.card)
                                )
                                .overlay(
                                    RoundedRectangle(cornerRadius: 10, style: .continuous)
                                        .strokeBorder(t.border.opacity(0.7), lineWidth: 0.6)
                                )
                        }
                        .buttonStyle(.plain)
                    }
                }
                .padding(.horizontal, 20)
                .padding(.bottom, 24)
            }
        }
    }
}
