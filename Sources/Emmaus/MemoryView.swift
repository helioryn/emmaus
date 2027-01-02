import SwiftUI

/// Memory practice: saved verses with a gentle spaced review, first-letter
/// prompts with reveal steps, and an optional recall self-check. Local-only;
/// verse text comes from the installed library in the translation chosen here.
struct MemoryView: View {
    @EnvironmentObject var app: AppState
    @EnvironmentObject var user: UserStore

    @State private var chosenTranslation = ""
    @State private var referenceInput = ""
    @State private var notice: String?
    @State private var noticeIsError = false
    @State private var practiceKey: String?
    @State private var reviewRevealedKey: String?
    @State private var reviewNotice: String?
    @State private var stage: RevealStage = .firstLetters
    @State private var typed = ""
    @State private var recall: RecallResult?

    private var t: Theme { app.theme }
    private var today: String { DayKey.today() }
    private var books: [Book] { app.bible.books }

    private var installed: [Translation] {
        app.bible.translations.filter { app.bible.isInstalled($0.code) }
    }

    private var parsedReference: (book: Int, chapter: Int, verse: Int?)? {
        ReferenceParser.parse(referenceInput)
    }

    private var parsedReferenceVerse: Int? {
        guard let ref = parsedReference else { return nil }
        return ref.verse
    }

    var body: some View {
        let t = app.theme
        let saved = user.memorySavedOrdered()
        let due = user.memoryDue(today: today)
        let reviewedToday = user.memoryReviewedToday(today: today)
        let reviewStreak = user.memoryReviewStreak(today: today)
        let selected = MemoryPractice.practiceTarget(saved: saved, due: due, chosenKey: practiceKey)

        VStack(spacing: 0) {
            SectionHeaderBar(
                title: "Memory",
                subtitle: "Hide the words a little at a time and let them sink in. Nothing is scored, and everything stays on this device.",
                theme: t
            )
            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    statsCard(saved: saved, due: due, reviewedToday: reviewedToday, reviewStreak: reviewStreak)
                    dueCard(due: due, saved: saved)
                    practiceCard(saved: saved, selected: selected)
                    addCard()
                    savedCard(saved: saved)
                }
                .frame(maxWidth: 820)
                .padding(.horizontal, 24)
                .padding(.vertical, 18)
                .frame(maxWidth: .infinity)
            }
        }
        .background(t.bg)
        .onAppear {
            if chosenTranslation.isEmpty { chosenTranslation = app.translationCode }
        }
        .onChange(of: app.translationCode) { _, newValue in
            chosenTranslation = newValue
        }
        .onChange(of: selected?.key) { _, _ in
            stage = .firstLetters
            typed = ""
            recall = nil
        }
    }

    // MARK: - Cards

    private func statsCard(saved: [MemoryVerse], due: [MemoryVerse], reviewedToday: Int, reviewStreak: Int) -> some View {
        HStack(spacing: 12) {
            memoryStat("\(due.count)", "due today")
            memoryStat("\(reviewedToday)", "reviewed today")
            memoryStat("\(reviewStreak)", "review streak")
            memoryStat("\(saved.count)", "saved")
        }
        .cardSurface(t, padding: 16)
    }

    private func memoryStat(_ value: String, _ label: String) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(value)
                .font(Typography.reading(size: 20, serif: true, weight: .semibold))
                .foregroundColor(t.ink)
            Text(label)
                .font(.system(size: 9))
                .foregroundColor(t.secondary)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }

    // MARK: - Due today

    private func dueCard(due: [MemoryVerse], saved: [MemoryVerse]) -> some View {
        VStack(alignment: .leading, spacing: 11) {
            HStack {
                SectionLabel(text: "Due today", theme: t)
                Spacer()
                Text(due.isEmpty ? "All clear" : "\(due.count) to review")
                    .font(.system(size: 10))
                    .foregroundColor(t.secondary)
            }
            if let top = due.first {
                dueVerse(top)
            } else {
                Text(saved.isEmpty
                     ? "Nothing to review yet. Save a verse below to begin."
                     : "Nothing is due today. Come back tomorrow, or practise any saved verse below.")
                    .font(.system(size: 12))
                    .foregroundColor(t.secondary)
                    .fixedSize(horizontal: false, vertical: true)
            }
        }
        .cardSurface(t, padding: 18)
    }

    @ViewBuilder
    private func dueVerse(_ top: MemoryVerse) -> some View {
        let label = top.label(books: books)
        let text = verseText(translation: top.translation, book: top.book, chapter: top.chapter, verse: top.verse, endVerse: top.endVerse)
        let revealed = reviewRevealedKey == top.key
        VStack(alignment: .leading, spacing: 10) {
            HStack(alignment: .center, spacing: 10) {
                VStack(alignment: .leading, spacing: 2) {
                    Text(label)
                        .font(Typography.reading(size: 20, serif: true, weight: .semibold))
                        .foregroundColor(t.ink)
                    Text(translationLine(top.translation, text) + " · " + MemorySchedule.dueLabel(top, today: today))
                        .font(.system(size: 10))
                        .foregroundColor(t.secondary)
                }
                Spacer()
                if isReady(text) {
                    Button(revealed ? "Hide verse" : "Show verse") {
                        reviewRevealedKey = revealed ? nil : top.key
                    }
                    .buttonStyle(MemoryPillStyle(theme: t))
                    .accessibilityLabel(revealed ? "Hide \(label)" : "Show \(label)")
                }
            }
            switch text {
            case .ready(let verseText, _, _):
                let shown = revealed ? verseText : MemoryPrompt.render(verseText, stage: .firstLetters)
                Text(shown)
                    .font(Typography.reading(size: 18, serif: true))
                    .foregroundColor(t.ink)
                    .lineSpacing(6)
                    .fixedSize(horizontal: false, vertical: true)
                    .padding(14)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .background(RoundedRectangle(cornerRadius: 10).fill(t.bg2.opacity(0.6)))
                    .accessibilityLabel((revealed ? "Verse" : "First-letter prompt") + " for \(label). \(shown)")
                FlowLayout(spacing: 8, lineSpacing: 8) {
                    ForEach(MemoryGrade.allCases, id: \.rawValue) { grade in
                        Button(grade.label) {
                            let updated = user.reviewMemoryVerse(key: top.key, grade: grade, today: today)
                            reviewRevealedKey = nil
                            if grade == .again {
                                reviewNotice = "\(label) stays in today's queue."
                            } else {
                                reviewNotice = "\(label) next due \(updated?.due ?? today)."
                            }
                            if selectedPracticeKey == top.key {
                                typed = ""
                                recall = nil
                                stage = .firstLetters
                            }
                        }
                        .buttonStyle(MemoryPillStyle(theme: t, filled: grade == .good))
                        .disabled(!isReady(text))
                        .accessibilityLabel("\(grade.label) for \(label): \(grade.detail)")
                    }
                }
                Text("Rate how well you remembered it. Again brings it back later today; there is no penalty.")
                    .font(.system(size: 10))
                    .foregroundColor(t.secondary)
                    .fixedSize(horizontal: false, vertical: true)
            case .missing:
                Text("Verse text isn't available for this reference.")
                    .font(.system(size: 12))
                    .foregroundColor(t.red)
                    .accessibilityLabel("Verse text isn't available for \(label)")
                Text("The reference may be out of range for this translation, or the verse is missing from the library. Remove it so today's queue can continue.")
                    .font(.system(size: 10))
                    .foregroundColor(t.secondary)
                    .fixedSize(horizontal: false, vertical: true)
                Button("Remove from memory practice") {
                    _ = user.removeMemoryVerse(book: top.book, chapter: top.chapter, verse: top.verse, endVerse: top.endVerse)
                    reviewRevealedKey = nil
                    reviewNotice = "Removed \(label) from memory practice."
                }
                .buttonStyle(MemoryPillStyle(theme: t, filled: true))
                .accessibilityLabel("Remove \(label) from memory practice")
            }
            if let reviewNotice {
                Text(reviewNotice)
                    .font(.system(size: 11, weight: .medium))
                    .foregroundColor(t.accent)
                    .accessibilityLabel(reviewNotice)
            }
        }
    }

    private var selectedPracticeKey: String? {
        let saved = user.memorySavedOrdered()
        let due = user.memoryDue(today: today)
        return MemoryPractice.practiceTarget(saved: saved, due: due, chosenKey: practiceKey)?.key
    }

    // MARK: - Practice

    @ViewBuilder
    private func practiceCard(saved: [MemoryVerse], selected: MemoryVerse?) -> some View {
        VStack(alignment: .leading, spacing: 11) {
            SectionLabel(text: "Practice", theme: t)
            if saved.isEmpty {
                Text("Save a verse below and it will appear here for first-letter practice.")
                    .font(.system(size: 12))
                    .foregroundColor(t.secondary)
            } else if let verse = selected {
                let label = verse.label(books: books)
                let text = verseText(translation: verse.translation, book: verse.book, chapter: verse.chapter, verse: verse.verse, endVerse: verse.endVerse)
                FlowLayout(spacing: 8, lineSpacing: 8) {
                    ForEach(saved) { item in
                        Button(item.label(books: books)) {
                            practiceKey = item.key
                        }
                        .buttonStyle(MemoryPillStyle(theme: t, active: item.key == verse.key))
                        .accessibilityLabel("Practise \(item.label(books: books))")
                    }
                }
                Text(label)
                    .font(Typography.reading(size: 19, serif: true, weight: .semibold))
                    .foregroundColor(t.ink)
                Text(translationLine(verse.translation, text) + " · " + MemorySchedule.dueLabel(verse, today: today))
                    .font(.system(size: 10))
                    .foregroundColor(t.secondary)
                switch text {
                case .ready(let verseText, _, _):
                    FlowLayout(spacing: 8, lineSpacing: 8) {
                        ForEach(RevealStage.allCases, id: \.rawValue) { option in
                            Button(option.label) { stage = option }
                                .buttonStyle(MemoryPillStyle(theme: t, active: stage == option))
                                .accessibilityLabel("Show \(option.label.lowercased()) for \(label)")
                                .accessibilityValue(stage == option ? "Shown" : "")
                        }
                    }
                    let prompt = MemoryPrompt.render(verseText, stage: stage)
                    Text(prompt)
                        .font(Typography.reading(size: 23, serif: true))
                        .foregroundColor(t.ink)
                        .lineSpacing(8)
                        .fixedSize(horizontal: false, vertical: true)
                        .padding(18)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .background(RoundedRectangle(cornerRadius: 12).fill(t.bg2.opacity(0.6)))
                        .accessibilityLabel("\(MemoryPrompt.accessibilityLabel(label, stage: stage)). \(prompt)")
                    if stage != .full {
                        HStack(spacing: 8) {
                            Button("Next hint") { stage = MemoryPrompt.nextStage(stage) }
                                .buttonStyle(MemoryPillStyle(theme: t, filled: true))
                                .accessibilityLabel("Reveal the next hint for \(label)")
                            Button("Full verse") { stage = .full }
                                .buttonStyle(MemoryPillStyle(theme: t))
                                .accessibilityLabel("Show the full verse for \(label)")
                        }
                    } else {
                        Text("This is the whole verse. Hide it again whenever you are ready to try from memory.")
                            .font(.system(size: 10))
                            .foregroundColor(t.secondary)
                            .fixedSize(horizontal: false, vertical: true)
                    }
                    TextField("Type from memory (optional self-check)", text: $typed)
                        .textFieldStyle(.plain)
                        .font(Typography.reading(size: 14, serif: false))
                        .foregroundColor(t.ink)
                        .padding(.horizontal, 11)
                        .padding(.vertical, 9)
                        .background(RoundedRectangle(cornerRadius: 9).fill(t.bg2.opacity(0.5)))
                        .overlay(RoundedRectangle(cornerRadius: 9).strokeBorder(t.border.opacity(0.8), lineWidth: 0.6))
                        .onChange(of: typed) { _, _ in recall = nil }
                        .accessibilityLabel("Type from memory for \(label)")
                    HStack(spacing: 8) {
                        Button("Check") {
                            recall = MemoryRecall.check(typed: typed, actual: verseText)
                        }
                        .buttonStyle(MemoryPillStyle(theme: t, filled: true))
                        .disabled(typed.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
                        .accessibilityLabel("Compare what you typed with \(label)")
                        Button("Clear") {
                            typed = ""
                            recall = nil
                            stage = .firstLetters
                        }
                        .buttonStyle(MemoryPillStyle(theme: t))
                        .accessibilityLabel("Clear the self-check and go back to first letters")
                    }
                    if let recall {
                        Text(recall.message)
                            .font(.system(size: 12))
                            .foregroundColor(recall.perfect ? t.accent : t.ink.opacity(0.85))
                            .fixedSize(horizontal: false, vertical: true)
                            .accessibilityLabel(recall.message)
                    }
                case .missing:
                    Text("Verse text isn't available for this reference.")
                        .font(.system(size: 12))
                        .foregroundColor(t.red)
                    Text("Remove it if the reference is wrong or the verse is missing from your library.")
                        .font(.system(size: 10))
                        .foregroundColor(t.secondary)
                    Button("Remove from memory practice") {
                        _ = user.removeMemoryVerse(book: verse.book, chapter: verse.chapter, verse: verse.verse, endVerse: verse.endVerse)
                        if practiceKey == verse.key { practiceKey = nil }
                    }
                    .buttonStyle(MemoryPillStyle(theme: t, filled: true))
                    .accessibilityLabel("Remove \(label) from memory practice")
                }
            }
        }
        .cardSurface(t, padding: 18)
    }

    // MARK: - Add a verse

    private func addCard() -> some View {
        VStack(alignment: .leading, spacing: 11) {
            HStack {
                SectionLabel(text: "Add a verse", theme: t)
                Spacer()
                Menu {
                    ForEach(installed) { tr in
                        Button("\(tr.short) — \(tr.name)") {
                            chosenTranslation = tr.code
                            if noticeIsError {
                                notice = nil
                                noticeIsError = false
                            }
                        }
                    }
                } label: {
                    Text("Translation: \(app.bible.translation(chosenTranslation)?.short ?? chosenTranslation) ▾")
                        .font(.system(size: 11, weight: .semibold))
                        .foregroundColor(t.accent)
                        .padding(.horizontal, 12)
                        .padding(.vertical, 8)
                        .background(Capsule().fill(t.accent.opacity(0.10)))
                }
                .menuStyle(.borderlessButton)
                .menuIndicator(.hidden)
                .fixedSize()
                .accessibilityLabel("Translation for new memory verses: \(app.bible.translation(chosenTranslation)?.short ?? chosenTranslation). Change translation")
            }
            HStack(spacing: 8) {
                TextField("John 3:16 or Psalm 23:1", text: $referenceInput)
                    .textFieldStyle(.plain)
                    .font(Typography.reading(size: 14, serif: false))
                    .foregroundColor(t.ink)
                    .padding(.horizontal, 11)
                    .padding(.vertical, 9)
                    .background(RoundedRectangle(cornerRadius: 9).fill(t.bg2.opacity(0.5)))
                    .overlay(RoundedRectangle(cornerRadius: 9).strokeBorder(t.border.opacity(0.8), lineWidth: 0.6))
                    .onChange(of: referenceInput) { _, _ in
                        if noticeIsError {
                            notice = nil
                            noticeIsError = false
                        }
                    }
                    .accessibilityLabel("Verse reference to save for memory practice")
                Button("Save verse") { saveReference() }
                    .buttonStyle(MemoryPillStyle(theme: t, filled: true))
                    .disabled(parsedReferenceVerse == nil)
                    .accessibilityLabel("Save the verse for memory practice")
            }
            Text(referenceHint())
                .font(.system(size: 10))
                .foregroundColor(referenceHintIsError ? t.red : t.secondary)
                .fixedSize(horizontal: false, vertical: true)
            if let notice {
                Text(notice)
                    .font(.system(size: 11, weight: .medium))
                    .foregroundColor(noticeIsError ? t.red : t.accent)
                    .fixedSize(horizontal: false, vertical: true)
                    .accessibilityLabel(notice)
            }
            SectionLabel(text: "Starter verses", theme: t)
                .padding(.top, 2)
            Text("Optional. The verse text comes from your installed library in the translation chosen above.")
                .font(.system(size: 10))
                .foregroundColor(t.secondary)
                .fixedSize(horizontal: false, vertical: true)
            ForEach(MemoryStarters.all) { starter in
                starterRow(starter)
            }
        }
        .cardSurface(t, padding: 18)
    }

    private func starterRow(_ starter: StarterVerse) -> some View {
        let already = user.memorySavedOrdered().contains { $0.key == starter.key }
        let text = verseText(
            translation: chosenTranslation,
            book: starter.book,
            chapter: starter.chapter,
            verse: starter.verse,
            endVerse: starter.endVerse
        )
        return HStack(alignment: .center, spacing: 10) {
            VStack(alignment: .leading, spacing: 2) {
                Text(starter.label)
                    .font(.system(size: 12, weight: .medium))
                    .foregroundColor(t.ink)
                switch text {
                case .ready(let preview, let shown, let fallbackFrom):
                    Text(preview)
                        .font(.system(size: 10))
                        .foregroundColor(t.secondary)
                        .lineLimit(2)
                    if let fallbackFrom {
                        Text("Showing \(shown); \(fallbackFrom) is not available here.")
                            .font(.system(size: 10))
                            .foregroundColor(t.secondary)
                    }
                case .missing:
                    Text("Not available in \(chosenTranslation).")
                        .font(.system(size: 10))
                        .foregroundColor(t.secondary)
                }
            }
            Spacer()
            Button(already ? "Saved ✓" : "Add") { addStarter(starter) }
                .buttonStyle(MemoryPillStyle(theme: t))
                .disabled(already)
                .accessibilityLabel(already ? "\(starter.label) is already saved" : "Add \(starter.label) to memory practice")
        }
    }

    // MARK: - Saved verses

    private func savedCard(saved: [MemoryVerse]) -> some View {
        VStack(alignment: .leading, spacing: 11) {
            HStack {
                SectionLabel(text: "Saved verses", theme: t)
                Spacer()
                Text("\(saved.count)")
                    .font(.system(size: 10))
                    .foregroundColor(t.secondary)
            }
            if saved.isEmpty {
                Text("No saved verses yet. Add one above, pick a starter, or choose Memorise on any verse in the reader.")
                    .font(.system(size: 12))
                    .foregroundColor(t.secondary)
                    .fixedSize(horizontal: false, vertical: true)
            } else {
                ForEach(saved) { verse in
                    let label = verse.label(books: books)
                    HStack(alignment: .center, spacing: 8) {
                        VStack(alignment: .leading, spacing: 2) {
                            Text(label)
                                .font(Typography.reading(size: 16, serif: true, weight: .medium))
                                .foregroundColor(t.ink)
                            Text("\(verse.translation) · \(MemorySchedule.dueLabel(verse, today: today))" +
                                 (verse.reps > 0 ? " · reviewed \(verse.reps)×" : ""))
                                .font(.system(size: 10))
                                .foregroundColor(t.secondary)
                        }
                        Spacer()
                        Button("Practise") { practiceKey = verse.key }
                            .buttonStyle(MemoryPillStyle(theme: t))
                            .accessibilityLabel("Practise \(label)")
                        Button("Remove") {
                            _ = user.removeMemoryVerse(book: verse.book, chapter: verse.chapter, verse: verse.verse, endVerse: verse.endVerse)
                            if practiceKey == verse.key { practiceKey = nil }
                        }
                        .buttonStyle(MemoryPillStyle(theme: t))
                        .accessibilityLabel("Remove \(label) from memory practice")
                    }
                }
            }
        }
        .cardSurface(t, padding: 18)
    }

    // MARK: - Actions & helpers

    private func referenceHint() -> String {
        if referenceInput.trimmingCharacters(in: .whitespaces).isEmpty {
            return "Enter a verse like John 3:16 or Psalm 23:1."
        }
        guard let ref = parsedReference, let verse = ref.verse else {
            return "Try a book, chapter and verse — for example John 3:16, Romans 8:28 or Ps 23:1."
        }
        let label = verseLabel(book: ref.book, chapter: ref.chapter, verse: verse)
        return "Will save \(label) (\(chosenTranslation)) for memory practice."
    }

    private var referenceHintIsError: Bool {
        !referenceInput.trimmingCharacters(in: .whitespaces).isEmpty &&
            (parsedReference == nil || parsedReferenceVerse == nil)
    }

    private func verseLabel(book: Int, chapter: Int, verse: Int) -> String {
        MemoryVerse(book: book, chapter: chapter, verse: verse, translation: chosenTranslation, due: today)
            .label(books: books)
    }

    private func referenceError(book: Int, chapter: Int, verse: Int, endVerse: Int? = nil) -> String? {
        MemoryPractice.validateReference(
            book: app.bible.book(book),
            chapter: chapter,
            verse: verse,
            endVerse: endVerse,
            translation: chosenTranslation,
            translationInstalled: app.bible.isInstalled(chosenTranslation),
            hasVerse: { number in
                app.bible.hasVerse(translation: chosenTranslation, book: book, chapter: chapter, verse: number)
            }
        )
    }

    private func saveReference() {
        guard let ref = parsedReference, let verse = ref.verse else { return }
        let label = verseLabel(book: ref.book, chapter: ref.chapter, verse: verse)
        if let error = referenceError(book: ref.book, chapter: ref.chapter, verse: verse) {
            notice = error
            noticeIsError = true
            return
        }
        let added = user.addMemoryVerse(
            book: ref.book, chapter: ref.chapter, verse: verse,
            translation: chosenTranslation, today: today
        )
        notice = added
            ? "Saved \(label) (\(chosenTranslation)) for memory practice."
            : "\(label) is already saved."
        noticeIsError = false
        if added {
            referenceInput = ""
            practiceKey = MemoryPractice.verseKey(book: ref.book, chapter: ref.chapter, verse: verse)
        }
    }

    private func addStarter(_ starter: StarterVerse) {
        if let error = referenceError(
            book: starter.book, chapter: starter.chapter,
            verse: starter.verse, endVerse: starter.endVerse
        ) {
            notice = error
            noticeIsError = true
            return
        }
        let added = user.addMemoryVerse(
            book: starter.book, chapter: starter.chapter, verse: starter.verse,
            endVerse: starter.endVerse, translation: chosenTranslation, today: today
        )
        notice = added
            ? "Saved \(starter.label) (\(chosenTranslation)) for memory practice."
            : "\(starter.label) is already saved."
        noticeIsError = false
    }

    private func isReady(_ text: VerseText) -> Bool {
        if case .ready = text { return true }
        return false
    }

    private func translationLine(_ stored: String, _ text: VerseText) -> String {
        if case .ready(_, let shown, let fallbackFrom) = text, let fallbackFrom {
            return "\(shown) (fallback; \(fallbackFrom) unavailable)"
        }
        return stored
    }

    private func verseText(
        translation: String,
        book: Int,
        chapter: Int,
        verse: Int,
        endVerse: Int?
    ) -> VerseText {
        MemoryPractice.loadVerseText(storedTranslation: translation) { code in
            let end = endVerse ?? verse
            if end < verse { return nil }
            var parts: [String] = []
            for number in verse...end {
                guard let raw = app.bible.displayVerseText(
                    translation: code, book: book, chapter: chapter, verse: number
                ) else { return nil }
                let trimmed = raw.trimmingCharacters(in: .whitespacesAndNewlines)
                if trimmed.isEmpty { return nil }
                parts.append(trimmed)
            }
            return parts.isEmpty ? nil : parts.joined(separator: " ")
        }
    }
}

/// Rounded pill button with a minimum 44pt target, shared by Memory and the
/// reading log.
struct MemoryPillStyle: ButtonStyle {
    var theme: Theme
    var filled: Bool = false
    var active: Bool = false
    @Environment(\.isEnabled) private var isEnabled

    func makeBody(configuration: Configuration) -> some View {
        let lit = filled || active
        configuration.label
            .font(.system(size: 11.5, weight: lit ? .semibold : .medium))
            .foregroundColor(isEnabled ? (lit ? theme.card : theme.ink.opacity(0.9)) : theme.secondary.opacity(0.5))
            .padding(.horizontal, 13)
            .padding(.vertical, 8)
            .frame(minHeight: 44)
            .background(
                Capsule().fill(lit ? theme.accent.opacity(isEnabled ? (configuration.isPressed ? 0.8 : 1) : 0.4)
                                   : theme.bg2)
            )
            .contentShape(Capsule())
    }
}
