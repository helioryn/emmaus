import SwiftUI

struct HomeView: View {
    @EnvironmentObject var app: AppState
    @EnvironmentObject var user: UserStore

    @State private var yearPlan: ReadingPlan?
    @State private var planDay: PlanDay?
    @State private var showBookBrowser = false

    private var greeting: String {
        let h = Calendar.current.component(.hour, from: Date())
        if h < 12 { return "Good morning" }
        if h < 18 { return "Good afternoon" }
        return "Good evening"
    }

    private var lastLocation: Location {
        // Fall back to the reader's position, not a hardcoded John 3, which also
        // happens to be where the best-known daily verse sits.
        user.lastReading ?? Location(book: app.bookId, chapter: app.chapter, verse: nil)
    }

    var body: some View {
        let t = app.theme
        ScrollView {
            VStack(alignment: .leading, spacing: 20) {
                topBar
                rhythmCard
                followCard
                HStack(alignment: .top, spacing: 18) {
                    VStack(spacing: 18) {
                        continueCard
                        dailyCard
                        jumpBackCard
                        recentNotes
                    }
                    .frame(maxWidth: .infinity)
                    VStack(spacing: 18) {
                        planCard
                        catchUpCard
                        studyCard
                        quickCard
                    }
                    .frame(width: 300)
                }
                Spacer(minLength: 20)
            }
            .padding(.horizontal, 30)
            .padding(.top, 22)
            .padding(.bottom, 30)
            .frame(maxWidth: 1080)
            .frame(maxWidth: .infinity)
        }
        .background(t.bg)
        .onAppear { buildPlan() }
        .sheet(isPresented: $showBookBrowser) { BookBrowserView() }
    }

    @ViewBuilder
    private var catchUpCard: some View {
        let t = app.theme
        let rows = user.catchUpRows(books: app.bible.books)
        if !rows.isEmpty {
            VStack(alignment: .leading, spacing: 8) {
                SectionLabel(text: "Catch up", theme: t)
                ForEach(rows) { row in
                    Button {
                        app.open(book: row.book, chapter: row.chapter)
                    } label: {
                        HStack(spacing: 8) {
                            Image(systemName: "arrow.counterclockwise.circle")
                                .foregroundColor(t.accent)
                            VStack(alignment: .leading, spacing: 2) {
                                Text("\(app.bible.book(row.book)?.name ?? "") \(row.chapter)")
                                    .font(.system(size: 11, weight: .medium))
                                    .foregroundColor(t.ink)
                                Text("Paused \(row.daysSinceRead) days ago · \(row.chaptersRead) of \(row.chaptersTotal) chapters read")
                                    .font(.system(size: 9))
                                    .foregroundColor(t.secondary)
                            }
                            Spacer(minLength: 0)
                            Image(systemName: "arrow.right")
                                .font(.system(size: 9))
                                .foregroundColor(t.secondary)
                        }
                        .padding(9)
                        .background(RoundedRectangle(cornerRadius: 8).fill(t.card))
                    }
                    .buttonStyle(.plain)
                }
            }
            .padding(13)
            .background(RoundedRectangle(cornerRadius: 12).fill(t.bg2))
        }
    }

    private var topBar: some View {
        let t = app.theme
        let date = Date().formatted(.dateTime.weekday(.wide).month(.wide).day())
        return HStack(alignment: .bottom) {
            VStack(alignment: .leading, spacing: 4) {
                Text(greeting)
                    .font(Typography.reading(size: 32, serif: true, weight: .semibold))
                    .foregroundColor(t.ink)
                Text(date)
                    .font(.system(size: 12))
                    .foregroundColor(t.secondary)
            }
            Spacer()
            HStack(spacing: 6) {
                Image(systemName: "flame.fill")
                    .font(.system(size: 12))
                    .foregroundColor(t.accent)
                Text("\(user.streak) day streak")
                    .font(.system(size: 11.5, weight: .medium))
                    .foregroundColor(t.secondary)
            }
            .padding(.horizontal, 11)
            .padding(.vertical, 6)
            .background(Capsule().fill(t.card))
        }
    }

    private var continueCard: some View {
        let t = app.theme
        let book = app.bible.book(lastLocation.book)
        let verse = app.bible.displayVerseText(translation: app.translationCode, book: lastLocation.book, chapter: lastLocation.chapter, verse: 1) ?? ""
        return Button {
            app.open(lastLocation)
        } label: {
            VStack(alignment: .leading, spacing: 14) {
                HStack {
                    Text("CONTINUE READING")
                        .font(.system(size: 9.5, weight: .semibold))
                        .tracking(1.4)
                        .foregroundColor(t.accent)
                    Spacer()
                    Image(systemName: "arrow.right.circle.fill")
                        .font(.system(size: 17))
                        .foregroundColor(t.accent.opacity(0.8))
                }
                HStack(alignment: .firstTextBaseline, spacing: 10) {
                    Text(book?.name ?? "")
                        .font(Typography.reading(size: 30, serif: true, weight: .semibold))
                        .foregroundColor(t.ink)
                    Text("\(lastLocation.chapter)")
                        .font(Typography.reading(size: 32, serif: true, weight: .light))
                        .foregroundColor(t.accent.opacity(0.8))
                }
                Text(verse)
                    .font(Typography.reading(size: 13.5, serif: true))
                    .foregroundColor(t.secondary)
                    .lineSpacing(4)
                    .lineLimit(3)
                    .multilineTextAlignment(.leading)
                HStack(spacing: 8) {
                    Pill(text: app.activeTranslation.short, theme: t)
                    Text("\(book?.chapters ?? 0) chapters in this book")
                        .font(.system(size: 10))
                        .foregroundColor(t.secondary.opacity(0.7))
                }
            }
            .padding(20)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(
                RoundedRectangle(cornerRadius: 14)
                    .fill(
                        LinearGradient(colors: [t.card, t.accent.opacity(0.07)], startPoint: .topLeading, endPoint: .bottomTrailing)
                    )
                    .overlay(RoundedRectangle(cornerRadius: 14).strokeBorder(t.border.opacity(0.7), lineWidth: 0.7))
            )
        }
        .buttonStyle(.plain)
    }

    private var dailyCard: some View {
        let t = app.theme
        let (loc, text) = app.dailyVerse
        return VStack(alignment: .leading, spacing: 10) {
            HStack {
                SectionLabel(text: "Verse for Today", theme: t)
                Spacer()
                Text(ReferenceParser.label(book: loc.book, chapter: loc.chapter, verse: loc.verse))
                    .font(.system(size: 10, weight: .medium))
                    .foregroundColor(t.accent)
            }
            Text(text)
                .font(Typography.reading(size: 17, serif: true))
                .foregroundColor(t.ink)
                .lineSpacing(5)
                .fixedSize(horizontal: false, vertical: true)
            HStack {
                Spacer()
                Button {
                    app.open(loc)
                } label: {
                    Text("Open passage →")
                        .font(.system(size: 10.5, weight: .medium))
                        .foregroundColor(t.accent)
                }
                .buttonStyle(.plain)
            }
        }
        .padding(18)
        .background(RoundedRectangle(cornerRadius: 12).fill(t.card))
        .overlay(RoundedRectangle(cornerRadius: 12).strokeBorder(t.border.opacity(0.7), lineWidth: 0.7))
    }

    /// Chapters visited recently, so the reader can step back to them without
    /// rebuilding the reference by hand.
    @ViewBuilder
    private var jumpBackCard: some View {
        let t = app.theme
        let recent = Array(user.recentReadings.prefix(6))
        if !recent.isEmpty {
            VStack(alignment: .leading, spacing: 9) {
                SectionLabel(text: "Jump Back In", theme: t)
                FlowLayout(spacing: 6, lineSpacing: 6) {
                    ForEach(Array(recent.enumerated()), id: \.offset) { _, loc in
                        Button {
                            app.open(loc)
                        } label: {
                            Text("\(app.bible.book(loc.book)?.short ?? "") \(loc.chapter)")
                                .font(.system(size: 10, weight: .medium))
                                .foregroundColor(t.accent)
                                .padding(.horizontal, 9)
                                .padding(.vertical, 4)
                                .background(Capsule().fill(t.accent.opacity(0.09)))
                        }
                        .buttonStyle(.plain)
                        .help("Open \(app.bible.book(loc.book)?.name ?? "") \(loc.chapter)")
                    }
                }
            }
            .padding(16)
            .background(RoundedRectangle(cornerRadius: 12).fill(t.card))
            .overlay(RoundedRectangle(cornerRadius: 12).strokeBorder(t.border.opacity(0.7), lineWidth: 0.7))
        }
    }

    /// The hero Rhythm card: lit lanterns for the last fortnight, year progress
    /// and the next mark. Everything comes from local activity days.
    private var rhythmCard: some View {
        let t = app.theme
        let calendar = Calendar.current
        let elapsed = calendar.ordinality(of: .day, in: .year, for: Date()) ?? 1
        let days = user.readingDaysThisYear
        let fraction = elapsed > 0 ? Double(days) / Double(elapsed) : 0
        let recent = user.recentActivity(14)
        let best = ActivityRhythm.stats(user.activityDays).bestStreak
        let next = app.milestoneProgress()
            .filter { !$0.earned }
            .min { Double($0.remaining) / Double(max(1, $0.target)) < Double($1.remaining) / Double(max(1, $1.target)) }
        return Button {
            app.section = .journey
        } label: {
            VStack(alignment: .leading, spacing: 14) {
                HStack {
                    SectionLabel(text: "Reading Rhythm", theme: t)
                    Spacer()
                    Text("\(days) of \(elapsed) days")
                        .font(.system(size: 9.5, weight: .medium))
                        .foregroundColor(t.secondary)
                    Image(systemName: "arrow.right")
                        .font(.system(size: 9.5, weight: .semibold))
                        .foregroundColor(t.accent)
                }
                ZStack {
                    GeometryReader { geo in
                        Path { path in
                            let step = geo.size.width / CGFloat(max(1, recent.count - 1))
                            for (index, _) in recent.enumerated() {
                                let x = CGFloat(index) * step
                                let wave = index == 0 ? 0 : (index % 2 == 0 ? 1 : -1) * geo.size.height * 0.1
                                let y = geo.size.height * 0.56 + wave
                                if index == 0 { path.move(to: CGPoint(x: x, y: y)) }
                                else { path.addLine(to: CGPoint(x: x, y: y)) }
                            }
                        }
                        .stroke(t.border.opacity(0.8), style: StrokeStyle(lineWidth: 1.3, lineCap: .round))
                    }
                    .frame(height: 48)
                    HStack(spacing: 0) {
                        ForEach(Array(recent.enumerated()), id: \.offset) { index, day in
                            Circle()
                                .fill(day.read ? t.accent : t.card)
                                .frame(width: day.read ? 9 : 5, height: day.read ? 9 : 5)
                                .overlay(Circle().strokeBorder(day.read ? Color.clear : t.border, lineWidth: 1))
                                .shadow(color: day.read ? t.accent.opacity(0.45) : .clear, radius: 4)
                                .frame(maxWidth: .infinity)
                                .offset(y: index == 0 ? 0 : (index % 2 == 0 ? 4 : -4))
                                .accessibilityLabel(
                                    "\(day.date.formatted(.dateTime.month().day())): \(day.read ? "read" : "no reading")"
                                )
                        }
                    }
                }
                .frame(height: 48)
                ProgressBar(value: fraction, theme: t)
                    .frame(height: 5)
                    .accessibilityElement(children: .ignore)
                    .accessibilityLabel("Reading days this year")
                    .accessibilityValue("\(days) of \(elapsed) days")
                HStack(spacing: 8) {
                    stat("\(user.streak)", "day streak", "flame")
                    stat("\(best)", "best streak", "flame.fill")
                    stat("\(user.readingDaysTotal)", "days read", "calendar")
                }
                if let next {
                    HStack(spacing: 8) {
                        Text("NEXT MARK")
                            .font(.system(size: 8.5, weight: .semibold))
                            .tracking(0.8)
                            .foregroundColor(t.accent)
                        Text("\(next.milestone.title) · \(next.remaining) to go")
                            .font(.system(size: 10.5))
                            .foregroundColor(t.ink.opacity(0.85))
                    }
                    .padding(.horizontal, 11)
                    .padding(.vertical, 9)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .background(RoundedRectangle(cornerRadius: 9).fill(t.accent.opacity(0.07)))
                }
            }
            .padding(18)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(
                RoundedRectangle(cornerRadius: 16)
                    .fill(LinearGradient(colors: [t.card, t.accent.opacity(0.09)],
                                         startPoint: .topLeading, endPoint: .bottomTrailing))
                    .overlay(RoundedRectangle(cornerRadius: 16).strokeBorder(t.accent.opacity(0.22), lineWidth: 0.7))
            )
        }
        .buttonStyle(.plain)
    }

    /// Threads you're following plus the next guided path.
    private var followCard: some View {
        let t = app.theme
        let active = user.activeThread
        let path = GuidedPaths.all.first { !user.isPathComplete($0) } ?? GuidedPaths.all.first
        return Button {
            app.section = .follow
        } label: {
            VStack(alignment: .leading, spacing: 9) {
                HStack {
                    SectionLabel(text: "Follow", theme: t)
                    Spacer()
                    Text("\(user.threads.count) \(user.threads.count == 1 ? "thread" : "threads")")
                        .font(.system(size: 9.5, weight: .medium))
                        .foregroundColor(t.secondary)
                    Image(systemName: "arrow.right")
                        .font(.system(size: 9.5, weight: .semibold))
                        .foregroundColor(t.accent)
                }
                Text(active?.title ?? "Follow a thread through Scripture")
                    .font(Typography.reading(size: 18, serif: true, weight: .semibold))
                    .foregroundColor(t.ink)
                Text(threadPreview(active))
                    .font(.system(size: 10.5))
                    .foregroundColor(t.secondary)
                    .lineLimit(2)
                    .multilineTextAlignment(.leading)
                if let path {
                    let done = user.completedPathStops(path)
                    let total = path.stops.count
                    HStack {
                        VStack(alignment: .leading, spacing: 2) {
                            Text("GUIDED PATH")
                                .font(.system(size: 8, weight: .semibold))
                                .tracking(0.9)
                                .foregroundColor(t.accent)
                            Text(path.title)
                                .font(Typography.reading(size: 13.5, serif: true, weight: .medium))
                                .foregroundColor(t.ink)
                        }
                        Spacer()
                        Text(user.isPathComplete(path) ? "Complete ✓" : "\(done) of \(total)")
                            .font(.system(size: 9.5))
                            .foregroundColor(t.secondary)
                    }
                    .padding(.horizontal, 11)
                    .padding(.vertical, 9)
                    .background(RoundedRectangle(cornerRadius: 10).fill(t.accent.opacity(0.07)))
                }
            }
            .padding(18)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(
                RoundedRectangle(cornerRadius: 16)
                    .fill(t.card)
                    .overlay(RoundedRectangle(cornerRadius: 16).strokeBorder(t.border.opacity(0.7), lineWidth: 0.7))
            )
        }
        .buttonStyle(.plain)
    }

    private func threadPreview(_ active: SavedThread?) -> String {
        guard let active, !active.stops.isEmpty else {
            return "Click a cross-reference in Study and it is saved as you go."
        }
        return active.stops.suffix(3).map { loc in
            ReferenceParser.label(book: loc.book, chapter: loc.chapter, verse: loc.verse ?? 1)
        }.joined(separator: "  ·  ")
    }

    @ViewBuilder
    private var recentNotes: some View {
        let t = app.theme
        if !user.allNotes.isEmpty {
            VStack(alignment: .leading, spacing: 8) {
                HStack {
                    SectionLabel(text: "Recent Notes", theme: t)
                    Spacer()
                    Button("All notes") { app.section = .notebook }
                        .buttonStyle(.plain)
                        .font(.system(size: 10, weight: .medium))
                        .foregroundColor(t.accent)
                }
                VStack(spacing: 0) {
                    ForEach(user.allNotes.prefix(4)) { note in
                        Button {
                            app.open(book: note.book, chapter: note.chapter, verse: note.verse)
                            app.inspectorTab = .notes
                        } label: {
                            HStack(alignment: .top, spacing: 10) {
                                Text(ReferenceParser.label(book: note.book, chapter: note.chapter, verse: note.verse))
                                    .font(.system(size: 10, weight: .semibold))
                                    .foregroundColor(t.accent)
                                    .frame(width: 96, alignment: .leading)
                                Text(note.body)
                                    .font(Typography.reading(size: 11.5, serif: true))
                                    .foregroundColor(t.secondary)
                                    .lineLimit(2)
                                    .multilineTextAlignment(.leading)
                                Spacer()
                            }
                            .padding(.vertical, 7)
                            .padding(.horizontal, 11)
                            .contentShape(Rectangle())
                        }
                        .buttonStyle(.plain)
                        if note.id != user.allNotes.prefix(4).last?.id {
                            Divider().overlay(t.border.opacity(0.5)).padding(.leading, 11)
                        }
                    }
                }
                .background(RoundedRectangle(cornerRadius: 10).fill(t.card))
            }
        }
    }

    private var planCard: some View {
        let t = app.theme
        let complete = planDay.map { user.isPlanDayComplete("bible-year", $0.day) } ?? false
        return VStack(alignment: .leading, spacing: 10) {
            HStack {
                SectionLabel(text: "Today's Reading", theme: t)
                Spacer()
                if let d = planDay {
                    Text("Day \(d.day)")
                        .font(.system(size: 9.5, weight: .medium))
                        .foregroundColor(t.secondary)
                }
            }
            Text(planDay?.label ?? "—")
                .font(Typography.reading(size: 15, serif: true, weight: .medium))
                .foregroundColor(t.ink)
                .fixedSize(horizontal: false, vertical: true)
            if let d = planDay {
                FlowLayout(spacing: 5, lineSpacing: 5) {
                    ForEach(Array(d.readings.prefix(6).enumerated()), id: \.offset) { _, loc in
                        Button {
                            app.open(loc)
                        } label: {
                            Text("\(app.bible.book(loc.book)?.short ?? "") \(loc.chapter)")
                                .font(.system(size: 9.5, weight: .medium))
                                .foregroundColor(t.accent)
                                .padding(.horizontal, 7)
                                .padding(.vertical, 3)
                                .background(Capsule().fill(t.accent.opacity(0.09)))
                        }
                        .buttonStyle(.plain)
                    }
                }
                Button {
                    user.setPlanDayComplete("bible-year", d.day, complete: !complete)
                } label: {
                    HStack(spacing: 5) {
                        Image(systemName: complete ? "checkmark.circle.fill" : "circle")
                        Text(complete ? "Completed" : "Mark complete")
                    }
                }
                .buttonStyle(SoftButtonStyle(theme: t))
            }
        }
        .padding(16)
        .background(RoundedRectangle(cornerRadius: 12).fill(t.card))
        .overlay(RoundedRectangle(cornerRadius: 12).strokeBorder(t.border.opacity(0.7), lineWidth: 0.7))
    }

    /// Zero-count tiles teach nothing to a new reader, so until there are marks
    /// the card shows tips for the role chosen in onboarding.
    @ViewBuilder private var studyCard: some View {
        if user.notes.isEmpty && user.highlights.isEmpty && user.bookmarks.isEmpty {
            startHereCard
        } else {
            statsCard
        }
    }

    private var startHereCard: some View {
        let t = app.theme
        let studying = user.string("role") == "study" || user.string("role") == "teach"
        let tips = studying ? [
            "Click any word for its Strong's number, original form and every occurrence.",
            "Click a verse number to open cross-references, commentary and the original language.",
            "Open Library, then Word Study, to explore a Hebrew or Greek word directly.",
        ] : [
            "Click a verse number to see its cross-references and commentary.",
            "Search finds any word in the translation you are reading.",
            "Pick a reading plan in Library when you want a path through Scripture.",
        ]
        return VStack(alignment: .leading, spacing: 9) {
            SectionLabel(text: "Start here", theme: t)
            ForEach(tips, id: \.self) { tip in
                Text(tip)
                    .font(.system(size: 11.5))
                    .foregroundColor(t.ink.opacity(0.9))
                    .fixedSize(horizontal: false, vertical: true)
            }
        }
        .padding(16)
        .background(RoundedRectangle(cornerRadius: 12).fill(t.card))
        .overlay(RoundedRectangle(cornerRadius: 12).strokeBorder(t.border.opacity(0.7), lineWidth: 0.7))
    }

    private var statsCard: some View {
        let t = app.theme
        return VStack(alignment: .leading, spacing: 10) {
            SectionLabel(text: "Your Study", theme: t)
            HStack(spacing: 8) {
                stat("\(user.chaptersRead)", "chapters", "book")
                stat("\(user.notes.count)", "notes", "note.text")
                stat("\(user.highlights.count)", "highlights", "highlighter")
            }
            HStack(spacing: 8) {
                stat("\(user.bookmarks.count)", "bookmarks", "bookmark")
                stat("\(user.sermons.count)", "sermons", "text.book.closed")
            }
        }
        .padding(16)
        .background(RoundedRectangle(cornerRadius: 12).fill(t.card))
        .overlay(RoundedRectangle(cornerRadius: 12).strokeBorder(t.border.opacity(0.7), lineWidth: 0.7))
    }

    private func stat(_ value: String, _ label: String, _ icon: String) -> some View {
        let t = app.theme
        return Button {
            switch label {
            case "chapters": app.section = .read
            case "notes": app.notebookTab = "Notes"; app.section = .notebook
            case "highlights": app.notebookTab = "Highlights"; app.section = .notebook
            case "bookmarks": app.notebookTab = "Bookmarks"; app.section = .notebook
            case "sermons": app.section = .sermons
            default: break
            }
        } label: {
            VStack(alignment: .leading, spacing: 2) {
                Image(systemName: icon)
                    .font(.system(size: 9.5))
                    .foregroundColor(t.accent.opacity(0.8))
                Text(value)
                    .font(Typography.reading(size: 20, serif: true, weight: .semibold))
                    .foregroundColor(t.ink)
                Text(label)
                    .font(.system(size: 8.5))
                    .foregroundColor(t.secondary)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(8)
            .background(RoundedRectangle(cornerRadius: 8).fill(t.bg2.opacity(0.6)))
        }
        .buttonStyle(.plain)
        .accessibilityHint("Open \(label)")
    }

    private var quickCard: some View {
        let t = app.theme
        return VStack(alignment: .leading, spacing: 6) {
            SectionLabel(text: "Study Tools", theme: t)
            quick("Browse books", "books.vertical") { showBookBrowser = true }
            quick("Search the Bible", "magnifyingglass") { app.section = .search }
            quick("Study desk", "book.pages") { app.openStudyDesk() }
            quick("Chapter guides", "map") { app.section = .chapterGuides }
            quick("Word Study", "character.book.closed") { app.section = .wordStudy }
            quick("Dictionary", "text.book.closed") { app.section = .dictionary }
            quick("Topics", "list.bullet.rectangle") { app.section = .topics }
            quick("Sermons", "text.book.closed") { app.section = .sermons }
            quick("Sermon notes", "note.text") { app.section = .sermonNotes }
            quick("Memory practice", "graduationcap") { app.section = .memory }
            quick("Reading Plans", "calendar") { app.section = .plans }
        }
        .padding(16)
        .background(RoundedRectangle(cornerRadius: 12).fill(t.card))
        .overlay(RoundedRectangle(cornerRadius: 12).strokeBorder(t.border.opacity(0.7), lineWidth: 0.7))
    }

    private func quick(_ title: String, _ icon: String, action: @escaping () -> Void) -> some View {
        let t = app.theme
        return Button(action: action) {
            HStack(spacing: 8) {
                Image(systemName: icon)
                    .font(.system(size: 10.5))
                    .foregroundColor(t.accent)
                    .frame(width: 15)
                Text(title)
                    .font(.system(size: 11.5))
                    .foregroundColor(t.ink.opacity(0.9))
                Spacer()
                Image(systemName: "chevron.right")
                    .font(.system(size: 8))
                    .foregroundColor(t.secondary.opacity(0.4))
            }
            .padding(.vertical, 4)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }

    private func buildPlan() {
        guard yearPlan == nil else { return }
        let def = PlanLibrary.definitions.first { $0.id == "bible-year" }!
        let plan = PlanLibrary.plan(for: def, books: app.bible.books)
        yearPlan = plan
        let doy = Calendar.current.ordinality(of: .day, in: .year, for: Date()) ?? 1
        let clamped = max(1, min(plan.days.count, doy))
        planDay = plan.days.first { $0.day == clamped }
    }
}
