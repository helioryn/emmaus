import SwiftUI

/// Reading log and "Bible read so far": day-by-day chapters read (in-app,
/// hand-added, and dated from the older history table), month/year totals,
/// streaks and a 66-book fill-in map. Opened from Journey.
struct ReadingLogView: View {
    @EnvironmentObject var app: AppState
    @EnvironmentObject var user: UserStore
    var onBack: (() -> Void)? = nil

    @State private var showAdd = false
    @State private var notice: String?

    private var t: Theme { app.theme }
    private var today: String { DayKey.today() }
    private var books: [Book] { app.bible.books }

    var body: some View {
        let t = app.theme
        let stats = user.readingStats(books: books, today: today)
        let progress = user.readingProgress(books: books)
        let entries = user.readingLogEntries()
        let days = ReadingLog.days(entries, books: books)

        VStack(spacing: 0) {
            header
            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    rhythmCard(stats)
                    progressCard(progress)
                    elsewhereCard
                    VStack(alignment: .leading, spacing: 4) {
                        SectionLabel(text: "Day by day", theme: t)
                        Text("Earlier chapters are dated by when each chapter was last opened in Emmaus.")
                            .font(.system(size: 10))
                            .foregroundColor(t.secondary)
                            .fixedSize(horizontal: false, vertical: true)
                    }
                    if days.isEmpty {
                        Text("Nothing logged yet. Open a chapter in Emmaus to start your log, or add reading you did elsewhere.")
                            .font(.system(size: 12))
                            .foregroundColor(t.secondary)
                            .fixedSize(horizontal: false, vertical: true)
                            .cardSurface(t, padding: 18)
                    } else {
                        ForEach(days) { day in
                            dayCard(day)
                        }
                    }
                }
                .frame(maxWidth: 820)
                .padding(.horizontal, 24)
                .padding(.vertical, 18)
                .frame(maxWidth: .infinity)
            }
        }
        .background(t.bg)
        .sheet(isPresented: $showAdd) {
            AddReadingView(
                onAdded: { message in notice = message },
                onCancel: { showAdd = false }
            )
            .environmentObject(app)
            .environmentObject(user)
        }
    }

    private var header: some View {
        VStack(spacing: 0) {
            HStack(alignment: .firstTextBaseline) {
                VStack(alignment: .leading, spacing: 4) {
                    if let onBack {
                        Button("← Journey") { onBack() }
                            .buttonStyle(.plain)
                            .font(.system(size: 11, weight: .medium))
                            .foregroundColor(t.accent)
                            .padding(.bottom, 2)
                            .accessibilityLabel("Back to Journey")
                    }
                    Text("Reading log")
                        .font(Typography.reading(size: 26, serif: true, weight: .semibold))
                        .foregroundColor(t.ink)
                    Text("What you have read, day by day — chapters opened in Emmaus and readings you add yourself. Kept on this device.")
                        .font(.system(size: 11.5))
                        .foregroundColor(t.secondary)
                    if let notice {
                        Text(notice)
                            .font(.system(size: 11, weight: .medium))
                            .foregroundColor(t.accent)
                            .padding(.horizontal, 11)
                            .padding(.vertical, 8)
                            .background(RoundedRectangle(cornerRadius: 9).fill(t.accent.opacity(0.08)))
                            .padding(.top, 4)
                            .accessibilityLabel(notice)
                    }
                }
                Spacer()
            }
            .padding(.horizontal, 26)
            .padding(.top, 14)
            .padding(.bottom, 14)
            Divider().overlay(t.border.opacity(0.6))
        }
        .background(t.bg)
    }

    private func logStat(_ value: String, _ label: String) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(value)
                .font(Typography.reading(size: 19, serif: true, weight: .semibold))
                .foregroundColor(t.ink)
            Text(label)
                .font(.system(size: 9))
                .foregroundColor(t.secondary)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }

    private func rhythmCard(_ stats: ReadingStats) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            SectionLabel(text: "Rhythm", theme: t)
            HStack(spacing: 10) {
                logStat("\(stats.daysThisMonth)", "days this month")
                logStat("\(stats.chaptersThisMonth)", "chapters this month")
            }
            HStack(spacing: 10) {
                logStat("\(stats.daysThisYear)", "days this year")
                logStat("\(stats.chaptersThisYear)", "chapters this year")
            }
            HStack(spacing: 10) {
                logStat("\(stats.currentStreak)", "current streak")
                logStat("\(stats.bestStreak)", "best streak")
            }
            Text("Counts come from the chapters in your log and the days you have read in Emmaus (including hand-added reading).")
                .font(.system(size: 10))
                .foregroundColor(t.secondary)
                .fixedSize(horizontal: false, vertical: true)
        }
        .cardSurface(t, padding: 18)
    }

    private func progressCard(_ progress: BibleProgress) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack(alignment: .firstTextBaseline) {
                SectionLabel(text: "Bible read so far", theme: t)
                Spacer()
                Text(progress.percentLabel)
                    .font(Typography.reading(size: 20, serif: true, weight: .semibold))
                    .foregroundColor(t.accent)
            }
            Text("\(progress.chaptersRead) of \(progress.totalChapters) chapters · \(progress.booksFinished) of \(progress.books.count) books finished")
                .font(.system(size: 12))
                .foregroundColor(t.ink.opacity(0.88))
            ProgressBar(value: progress.fraction, theme: t)
                .frame(height: 6)
                .accessibilityElement(children: .ignore)
                .accessibilityLabel("Bible read so far")
                .accessibilityValue(progress.percentLabel)
            Text("Based on chapters recorded in your reading history and reading log. Filled books are finished; tinted books are started. Select a book to open it.")
                .font(.system(size: 10))
                .foregroundColor(t.secondary)
                .fixedSize(horizontal: false, vertical: true)
            LazyVGrid(columns: [GridItem(.adaptive(minimum: 72), spacing: 6)], spacing: 6) {
                ForEach(progress.books) { item in
                    bookTile(item)
                }
            }
        }
        .cardSurface(t, padding: 18)
    }

    private func bookTile(_ item: BookProgress) -> some View {
        let book = item.book
        let read = item.chaptersRead
        let background: Color = item.complete ? t.accent : (read > 0 ? t.accent.opacity(0.10 + 0.30 * item.fraction) : t.bg2)
        let foreground: Color = item.complete ? t.card : (read > 0 ? t.ink : t.secondary)
        return Button {
            app.open(book: book.id, chapter: 1)
            onBack?()
        } label: {
            VStack(alignment: .leading, spacing: 1) {
                Text(book.short)
                    .font(.system(size: 9, weight: .semibold))
                    .foregroundColor(foreground)
                    .lineLimit(1)
                Text("\(read)/\(item.totalChapters)")
                    .font(.system(size: 9))
                    .foregroundColor(item.complete ? t.card.opacity(0.9) : t.secondary)
            }
            .padding(.horizontal, 7)
            .padding(.vertical, 6)
            .frame(minHeight: 44, alignment: .leading)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(RoundedRectangle(cornerRadius: 9).fill(background))
            .overlay(
                RoundedRectangle(cornerRadius: 9)
                    .strokeBorder(read > 0 ? t.accent.opacity(0.4) : t.border, lineWidth: 0.6)
            )
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .help("Open \(book.name) chapter 1")
        .accessibilityLabel("\(book.name): \(read) of \(item.totalChapters) chapters read")
    }

    private var elsewhereCard: some View {
        HStack(alignment: .center, spacing: 12) {
            VStack(alignment: .leading, spacing: 4) {
                SectionLabel(text: "Reading done elsewhere", theme: t)
                Text("Read on paper or in another app? Add the chapter so your log, streak and Bible read so far include it.")
                    .font(.system(size: 11))
                    .foregroundColor(t.secondary)
                    .fixedSize(horizontal: false, vertical: true)
            }
            Spacer()
            Button("Add reading…") { showAdd = true }
                .buttonStyle(MemoryPillStyle(theme: t, filled: true))
                .accessibilityLabel("Add reading done elsewhere")
        }
        .cardSurface(t, padding: 18)
    }

    private func dayCard(_ day: ReadingLogDay) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack(alignment: .firstTextBaseline, spacing: 8) {
                Text(ReadingLog.dayLabel(day.date, today: today))
                    .font(Typography.reading(size: 17, serif: true, weight: .semibold))
                    .foregroundColor(t.ink)
                Text(day.date)
                    .font(.system(size: 9.5))
                    .foregroundColor(t.secondary)
                Spacer()
                Text("\(day.chapterCount) \(day.chapterCount == 1 ? "chapter" : "chapters")")
                    .font(.system(size: 9.5))
                    .foregroundColor(t.secondary)
            }
            ForEach(day.entries) { entry in
                let bookName = app.bible.book(entry.book)?.name
                    ?? DemoBooks.book(entry.book)?.name
                    ?? "Book \(entry.book)"
                let label = "\(bookName) \(entry.chapter)"
                HStack(alignment: .center, spacing: 8) {
                    Text(label)
                        .font(.system(size: 12))
                        .foregroundColor(t.ink)
                    Spacer()
                    Text(ReadingLog.sourceLabel(entry.source))
                        .font(.system(size: 9.5))
                        .foregroundColor(t.secondary)
                    if entry.source == ReadingLogEntry.sourceManual {
                        Button("Remove") {
                            _ = user.removeManualReading(date: entry.date, book: entry.book, chapter: entry.chapter)
                        }
                        .buttonStyle(.plain)
                        .font(.system(size: 10, weight: .semibold))
                        .foregroundColor(t.accent)
                        .frame(minHeight: 44)
                        .padding(.horizontal, 6)
                        .contentShape(Rectangle())
                        .accessibilityLabel("Remove \(label) from \(day.date)")
                    }
                }
            }
        }
        .cardSurface(t, padding: 18)
    }
}

/// Add a chapter read elsewhere: a past date and a book/chapter reference.
private struct AddReadingView: View {
    @EnvironmentObject var app: AppState
    @EnvironmentObject var user: UserStore

    @State private var dateText = DayKey.today()
    @State private var refText = ""

    let onAdded: (String) -> Void
    let onCancel: () -> Void

    private var t: Theme { app.theme }
    private var today: String { DayKey.today() }

    private var parsedDate: String? { DayKey.valid(dateText) }
    private var dateError: String? {
        if dateText.trimmingCharacters(in: .whitespaces).isEmpty { return "Enter a date as YYYY-MM-DD." }
        guard let day = parsedDate else { return "Enter a date as YYYY-MM-DD." }
        if day > today { return "Choose today or an earlier date." }
        return nil
    }
    private var parsedRef: (book: Int, chapter: Int, verse: Int?)? { ReferenceParser.parse(refText) }
    private var refError: String? {
        if refText.trimmingCharacters(in: .whitespaces).isEmpty { return nil }
        return parsedRef == nil ? "Try a book and chapter, like John 3, Ps 23 or 1 Cor 13." : nil
    }
    private var refBookName: String? {
        guard let ref = parsedRef else { return nil }
        return app.bible.book(ref.book)?.name ?? DemoBooks.book(ref.book)?.name ?? "Book \(ref.book)"
    }

    var body: some View {
        let t = app.theme
        VStack(alignment: .leading, spacing: 12) {
            Text("Add reading")
                .font(Typography.reading(size: 22, serif: true, weight: .semibold))
                .foregroundColor(t.ink)
            Text("Record a chapter you read on paper or in another app. It counts toward your log, streak and Bible read so far.")
                .font(.system(size: 12))
                .foregroundColor(t.secondary)
                .fixedSize(horizontal: false, vertical: true)
            VStack(alignment: .leading, spacing: 4) {
                Text("Date (YYYY-MM-DD)")
                    .font(.system(size: 10, weight: .semibold))
                    .foregroundColor(t.secondary)
                TextField("2026-12-24", text: $dateText)
                    .textFieldStyle(.plain)
                    .font(Typography.reading(size: 14, serif: false))
                    .foregroundColor(t.ink)
                    .padding(.horizontal, 11)
                    .padding(.vertical, 9)
                    .background(RoundedRectangle(cornerRadius: 9).fill(t.bg2.opacity(0.5)))
                    .overlay(RoundedRectangle(cornerRadius: 9).strokeBorder((dateError != nil ? t.red : t.border).opacity(0.8), lineWidth: 0.6))
                    .accessibilityLabel("Reading date as YYYY-MM-DD")
                if let dateError {
                    Text(dateError)
                        .font(.system(size: 10))
                        .foregroundColor(t.red)
                }
            }
            VStack(alignment: .leading, spacing: 4) {
                Text("Reference")
                    .font(.system(size: 10, weight: .semibold))
                    .foregroundColor(t.secondary)
                TextField("John 3 or Ps 23", text: $refText)
                    .textFieldStyle(.plain)
                    .font(Typography.reading(size: 14, serif: false))
                    .foregroundColor(t.ink)
                    .padding(.horizontal, 11)
                    .padding(.vertical, 9)
                    .background(RoundedRectangle(cornerRadius: 9).fill(t.bg2.opacity(0.5)))
                    .overlay(RoundedRectangle(cornerRadius: 9).strokeBorder((refError != nil ? t.red : t.border).opacity(0.8), lineWidth: 0.6))
                    .accessibilityLabel("Reference read, like John 3")
                if let refError {
                    Text(refError)
                        .font(.system(size: 10))
                        .foregroundColor(t.red)
                } else if let ref = parsedRef, let name = refBookName {
                    Text(previewLine(name: name, chapter: ref.chapter))
                        .font(.system(size: 10, weight: .medium))
                        .foregroundColor(t.accent)
                } else {
                    Text("Enter a book and chapter, like John 3 or Ps 23.")
                        .font(.system(size: 10))
                        .foregroundColor(t.secondary)
                }
            }
            HStack(spacing: 8) {
                Spacer()
                Button("Cancel") { onCancel() }
                    .buttonStyle(MemoryPillStyle(theme: t))
                Button("Add reading") { submit() }
                    .buttonStyle(MemoryPillStyle(theme: t, filled: true))
                    .disabled(dateError != nil || parsedRef == nil)
            }
        }
        .padding(24)
        .frame(minWidth: 420)
        .background(t.card)
    }

    private func previewLine(name: String, chapter: Int) -> String {
        if let date = parsedDate, dateError == nil {
            return "Logs \(name) \(chapter) on \(date)."
        }
        return "\(name) \(chapter)"
    }

    private func submit() {
        guard let date = parsedDate, dateError == nil, let ref = parsedRef else { return }
        let name = refBookName ?? "Book \(ref.book)"
        let label = "\(name) \(ref.chapter)"
        let added = user.addManualReading(date: date, book: ref.book, chapter: ref.chapter)
        onAdded(added
                ? "Added \(label) on \(date)."
                : "\(label) is already in your log for \(date).")
        onCancel()
    }
}
