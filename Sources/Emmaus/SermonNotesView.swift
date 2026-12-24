import AppKit
import SwiftUI
import UniformTypeIdentifiers

private struct SermonNoteChipTarget: Identifiable {
    let id: UUID
    let entryId: String
    let start: Int
    let end: Int
    let reference: SermonVerseRef
    let label: String

    init(entryId: String, start: Int, end: Int, reference: SermonVerseRef, label: String) {
        self.id = UUID()
        self.entryId = entryId
        self.start = start
        self.end = end
        self.reference = reference
        self.label = label
    }
}

private struct SermonNoteFilterOption: Identifiable, Hashable {
    let field: String
    let value: String
    var id: String { "\(field):\(value)" }
}

private struct SermonNotebookLink: Identifiable {
    let id: String
    let label: String
    let note: Note
}

/// Sermon Notes mode: a local, during-service capture flow (distinct from the
/// sermon preparation desk). Free text, Bible references that become verse
/// chips with adjustable ranges, main points / to-dos / questions / prayers,
/// series/preacher/church tags, date grouping, optional local photos, notebook
/// backlinks and Markdown/JSON export. Stored in `user.db` (`sermon_notes`).
struct SermonNotesView: View {
    @EnvironmentObject var app: AppState
    @EnvironmentObject var user: UserStore

    @State private var draft: SermonNote?
    @State private var saveTask: Task<Void, Never>?
    @State private var filterField: String?
    @State private var filterValue: String?
    @State private var composerKind: String = SermonNotes.kindNote
    @State private var composerText: String = ""
    @State private var chipTarget: SermonNoteChipTarget?
    @State private var confirmDelete = false
    @State private var photoError: String?

    private var t: Theme { app.theme }

    private var hasVerse: (Int, Int, Int) -> Bool {
        { book, chapter, verse in
            app.bible.hasVerse(translation: app.translationCode, book: book, chapter: chapter, verse: verse)
        }
    }

    var body: some View {
        let t = app.theme
        HStack(spacing: 0) {
            sidebar(t)
                .frame(width: 286)
            Rectangle().fill(t.border.opacity(0.6)).frame(width: 1)
            if let note = draft {
                editor(note, t)
            } else {
                EmptyState(
                    icon: "note.text",
                    title: "No sermon notes yet",
                    message: "Start a note when the service begins. Write freely; a Bible reference like John 3:16-18 becomes a verse chip.",
                    theme: t
                )
            }
        }
        .background(t.bg)
        .onAppear {
            if draft == nil { draft = user.sermonNotes.first }
        }
        .onChange(of: draft) { _, newValue in
            guard let newValue else { return }
            saveTask?.cancel()
            saveTask = Task {
                try? await Task.sleep(nanoseconds: 350_000_000)
                guard !Task.isCancelled else { return }
                user.saveSermonNote(newValue)
            }
        }
        .onDisappear {
            saveTask?.cancel()
            flushDraft()
        }
        .sheet(item: $chipTarget) { target in
            chipSheet(target)
        }
        .confirmationDialog("Delete this sermon note?", isPresented: $confirmDelete) {
            Button("Delete", role: .destructive) { deleteDraft() }
            Button("Cancel", role: .cancel) {}
        }
    }

    // MARK: - List sidebar

    private func filterOptions(_ notes: [SermonNote]) -> [SermonNoteFilterOption] {
        var out: [SermonNoteFilterOption] = []
        for value in SermonNotes.tagValues(notes, field: "series") {
            out.append(SermonNoteFilterOption(field: "series", value: value))
        }
        for value in SermonNotes.tagValues(notes, field: "preacher") {
            out.append(SermonNoteFilterOption(field: "preacher", value: value))
        }
        for value in SermonNotes.tagValues(notes, field: "church") {
            out.append(SermonNoteFilterOption(field: "church", value: value))
        }
        return out
    }

    private func filteredNotes(_ notes: [SermonNote]) -> [SermonNote] {
        guard let field = filterField, let value = filterValue else { return notes }
        return notes.filter { SermonNotes.hasTag($0, field: field, value: value) }
    }

    private func sidebar(_ t: Theme) -> some View {
        let all = user.sermonNotes
        let filtered = filteredNotes(all)
        let options = filterOptions(all)
        return VStack(alignment: .leading, spacing: 8) {
            HStack(alignment: .firstTextBaseline) {
                VStack(alignment: .leading, spacing: 2) {
                    Text("Sermon notes")
                        .font(Typography.reading(size: 22, serif: true, weight: .semibold))
                        .foregroundColor(t.ink)
                    Text("\(all.count) note\(all.count == 1 ? "" : "s")")
                        .font(.system(size: 10))
                        .foregroundColor(t.secondary)
                }
                Spacer()
                Button {
                    newNote()
                } label: {
                    Image(systemName: "plus")
                        .font(.system(size: 11, weight: .bold))
                        .foregroundColor(t.accent)
                        .frame(width: 44, height: 44)
                        .background(Circle().fill(t.accent.opacity(0.10)))
                        .contentShape(Circle())
                }
                .buttonStyle(.plain)
                .help("Start a note")
                .accessibilityLabel("Start a note")
            }
            .padding(.horizontal, 14)
            .padding(.top, 16)

            if !options.isEmpty {
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 5) {
                        filterChip("All", field: nil, value: nil, theme: t)
                        ForEach(options) { option in
                            filterChip(option.value, field: option.field, value: option.value, theme: t)
                        }
                    }
                    .padding(.horizontal, 14)
                }
            }

            if all.isEmpty {
                Text("No notes yet. Start one when the service begins.")
                    .font(.system(size: 11))
                    .foregroundColor(t.secondary)
                    .padding(.horizontal, 14)
                    .padding(.top, 4)
                Spacer()
            } else if filtered.isEmpty {
                Text("No notes match this filter.")
                    .font(.system(size: 11))
                    .foregroundColor(t.secondary)
                    .padding(.horizontal, 14)
                    .padding(.top, 4)
                Spacer()
            } else {
                ScrollView {
                    LazyVStack(alignment: .leading, spacing: 2) {
                        ForEach(SermonNotes.groupByDate(filtered)) { group in
                            Text(dateHeading(group.date))
                                .font(.system(size: 9.5, weight: .semibold))
                                .foregroundColor(t.accent)
                                .padding(.horizontal, 14)
                                .padding(.top, 8)
                                .padding(.bottom, 2)
                            ForEach(group.notes) { note in
                                noteRow(note, theme: t)
                            }
                        }
                    }
                    .padding(.bottom, 12)
                }
            }
        }
        .background(t.bg)
    }

    private func filterChip(_ label: String, field: String?, value: String?, theme t: Theme) -> some View {
        let active = filterValue == value && filterField == field
        return Button {
            filterField = field
            filterValue = value
        } label: {
            Text(label)
                .font(.system(size: 10, weight: active ? .semibold : .regular))
                .foregroundColor(active ? t.card : t.secondary)
                .padding(.horizontal, 9)
                .frame(minHeight: 44)
                .background(Capsule().fill(active ? t.accent : t.card))
                .contentShape(Capsule())
        }
        .buttonStyle(.plain)
        .accessibilityLabel(label)
        .accessibilityValue(active ? "Selected" : "")
    }

    private func dateHeading(_ raw: String) -> String {
        let date = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        if date.isEmpty { return "Date" }
        let today = DayKey.today()
        if date == today { return "Today" }
        if let yesterday = DayKey.add(-1, to: today), date == yesterday { return "Yesterday" }
        return date
    }

    private func noteRow(_ note: SermonNote, theme t: Theme) -> some View {
        let active = draft?.id == note.id
        let title = note.title.trimmingCharacters(in: .whitespacesAndNewlines)
        let displayTitle = title.isEmpty ? "Untitled sermon note" : title
        let meta = [note.series, note.preacher, note.church]
            .map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }
            .filter { !$0.isEmpty }
            .joined(separator: " · ")
        let entryLabel = "\(note.entries.count) \(note.entries.count == 1 ? "entry" : "entries")"
        let photoLabel = note.photos.isEmpty ? "" : " · \(note.photos.count) photo\(note.photos.count == 1 ? "" : "s")"
        return Button {
            select(note)
        } label: {
            VStack(alignment: .leading, spacing: 2) {
                Text(displayTitle)
                    .font(.system(size: 12.5, weight: active ? .semibold : .regular))
                    .foregroundColor(active ? t.accent : t.ink.opacity(0.9))
                    .lineLimit(1)
                if !meta.isEmpty {
                    Text(meta)
                        .font(.system(size: 9.5))
                        .foregroundColor(t.secondary)
                        .lineLimit(1)
                }
                Text(entryLabel + photoLabel)
                    .font(.system(size: 9))
                    .foregroundColor(t.secondary.opacity(0.8))
                    .lineLimit(1)
            }
            .padding(.horizontal, 14)
            .padding(.vertical, 8)
            .frame(maxWidth: .infinity, alignment: .leading)
            .frame(minHeight: 44)
            .background(RoundedRectangle(cornerRadius: 7).fill(active ? t.accent.opacity(0.09) : .clear))
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .padding(.horizontal, 6)
        .accessibilityLabel("Open sermon note \(displayTitle)")
    }

    // MARK: - Editor

    private func editor(_ note: SermonNote, _ t: Theme) -> some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 14) {
                headerRow(note, t)
                metaCard(t)
                composerCard(note, t)
                entriesSection(note, t)
                photosCard(note, t)
                notebookCard(note, t)
                exportRow(note, t)
            }
            .frame(maxWidth: 820)
            .padding(.horizontal, 24)
            .padding(.vertical, 18)
            .frame(maxWidth: .infinity)
        }
    }

    private func headerRow(_ note: SermonNote, _ t: Theme) -> some View {
        HStack(alignment: .center, spacing: 10) {
            TextField("Untitled sermon note", text: fieldBinding(\.title))
                .textFieldStyle(.plain)
                .font(Typography.reading(size: 24, serif: true, weight: .semibold))
                .foregroundColor(t.ink)
                .accessibilityLabel("Title")
            Button {
                exportMarkdown(note)
            } label: {
                Label("Export", systemImage: "square.and.arrow.up")
            }
            .buttonStyle(SoftButtonStyle(theme: t))
            .frame(minHeight: 44)
            .accessibilityLabel("Export this note")
            Button {
                confirmDelete = true
            } label: {
                Image(systemName: "trash")
                    .font(.system(size: 11))
                    .foregroundColor(t.secondary)
                    .frame(width: 44, height: 44)
                    .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .help("Delete note")
            .accessibilityLabel("Delete note")
        }
    }

    private func fieldBinding(_ keyPath: WritableKeyPath<SermonNote, String>) -> Binding<String> {
        Binding(
            get: { draft?[keyPath: keyPath] ?? "" },
            set: { value in
                if let current = draft {
                    var next = current
                    next[keyPath: keyPath] = value
                    draft = next
                }
            }
        )
    }

    private func metaCard(_ t: Theme) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack(spacing: 10) {
                labelledField("Series", binding: fieldBinding(\.series), theme: t)
                labelledField("Preacher", binding: fieldBinding(\.preacher), theme: t)
            }
            HStack(spacing: 10) {
                labelledField("Church", binding: fieldBinding(\.church), theme: t)
                labelledField("Date", binding: fieldBinding(\.dateISO), theme: t)
            }
        }
        .cardSurface(t, padding: 14)
    }

    private func labelledField(_ label: String, binding: Binding<String>, theme t: Theme) -> some View {
        VStack(alignment: .leading, spacing: 3) {
            Text(label)
                .font(.system(size: 9.5))
                .foregroundColor(t.secondary)
            TextField(label, text: binding)
                .textFieldStyle(.plain)
                .font(.system(size: 12))
                .foregroundColor(t.ink)
                .padding(.horizontal, 8)
                .padding(.vertical, 6)
                .background(RoundedRectangle(cornerRadius: 7).fill(t.bg2.opacity(0.6)))
                .accessibilityLabel(label)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }

    private func composerCard(_ note: SermonNote, _ t: Theme) -> some View {
        let hintIssue = SermonNotes.referenceHint(composerText, hasVerse: hasVerse)
        let previewChips = SermonNotes.chips(composerText, hasVerse: hasVerse)
        return VStack(alignment: .leading, spacing: 8) {
            SectionLabel(text: "Add a note", theme: t)
            FlowLayout(spacing: 6, lineSpacing: 6) {
                ForEach(SermonNotes.kinds, id: \.self) { kind in
                    Button(kindLabel(kind)) {
                        composerKind = kind
                    }
                    .buttonStyle(MemoryPillStyle(theme: t, active: composerKind == kind))
                    .accessibilityLabel("Type: \(kindLabel(kind))")
                }
            }
            TextField("Write a note, or a reference like John 3:16-18", text: $composerText, axis: .vertical)
                .textFieldStyle(.plain)
                .font(Typography.reading(size: 13, serif: true))
                .foregroundColor(t.ink)
                .lineLimit(2...6)
                .padding(10)
                .background(RoundedRectangle(cornerRadius: 9).fill(t.bg2.opacity(0.6)))
                .overlay(RoundedRectangle(cornerRadius: 9).strokeBorder(t.border.opacity(0.7), lineWidth: 0.6))
                .accessibilityLabel("New note text")
            if let hintIssue {
                Text(hintLabel(hintIssue))
                    .font(.system(size: 10))
                    .foregroundColor(t.red)
            } else {
                Text("Shortcuts: * main point · [ ] to-do · ? question · ! prayer")
                    .font(.system(size: 10))
                    .foregroundColor(t.secondary)
            }
            HStack(spacing: 8) {
                Button("Add") {
                    addComposerEntry()
                }
                .buttonStyle(PrimaryButtonStyle(theme: t))
                .disabled(composerText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
                .frame(minHeight: 44)
                .accessibilityLabel("Add")
                if !previewChips.isEmpty {
                    Text(previewChips.map { $0.label }.joined(separator: " · "))
                        .font(.system(size: 10, weight: .medium))
                        .foregroundColor(t.accent)
                }
            }
        }
        .cardSurface(t, padding: 14)
    }

    private func kindLabel(_ kind: String) -> String {
        let normalized = SermonNotes.normalizeKind(kind)
        if normalized == SermonNotes.kindPoint { return "Main point" }
        if normalized == SermonNotes.kindTodo { return "To-do" }
        if normalized == SermonNotes.kindQuestion { return "Question" }
        if normalized == SermonNotes.kindPrayer { return "Prayer" }
        return "Note"
    }

    private func hintLabel(_ issue: SermonReferenceIssue) -> String {
        switch issue {
        case .badChapter: return "That chapter isn't in that book."
        case .missingVerse: return "That verse isn't in this translation."
        case .badRange: return "Check the verse range."
        }
    }

    @ViewBuilder
    private func entriesSection(_ note: SermonNote, _ t: Theme) -> some View {
        if note.entries.isEmpty {
            Text("Nothing added yet. Write your first note above.")
                .font(.system(size: 11.5))
                .foregroundColor(t.secondary)
        } else {
            VStack(alignment: .leading, spacing: 8) {
                SectionLabel(text: "Entries", theme: t)
                ForEach(note.entries) { entry in
                    entryCard(entry, t)
                }
            }
        }
    }

    private func entryCard(_ entry: SermonNoteEntry, _ t: Theme) -> some View {
        let chips = SermonNotes.chips(entry.text, hasVerse: hasVerse)
        let kind = kindLabel(entry.kind)
        return VStack(alignment: .leading, spacing: 6) {
            HStack(spacing: 6) {
                Menu {
                    ForEach(SermonNotes.kinds, id: \.self) { option in
                        Button(kindLabel(option)) {
                            update { SermonNotes.setEntryKind($0, entryId: entry.id, kind: option) }
                        }
                    }
                } label: {
                    Text(kind)
                        .font(.system(size: 10, weight: .semibold))
                        .foregroundColor(t.accent)
                        .padding(.horizontal, 9)
                        .frame(minHeight: 44)
                        .background(Capsule().fill(t.accent.opacity(0.10)))
                        .contentShape(Capsule())
                }
                .menuStyle(.borderlessButton)
                .menuIndicator(.hidden)
                .fixedSize()
                .accessibilityLabel("Change type. Currently \(kind)")
                Spacer()
                Button {
                    update { SermonNotes.removeEntry($0, entryId: entry.id) }
                } label: {
                    Text("Remove entry")
                        .font(.system(size: 10, weight: .medium))
                        .foregroundColor(t.red)
                        .padding(.horizontal, 6)
                        .frame(minHeight: 44)
                        .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .accessibilityLabel("Remove entry")
            }
            Text(entry.text)
                .font(Typography.reading(size: 14, serif: true))
                .foregroundColor(t.ink)
                .fixedSize(horizontal: false, vertical: true)
                .multilineTextAlignment(.leading)
                .frame(maxWidth: .infinity, alignment: .leading)
            if !chips.isEmpty {
                FlowLayout(spacing: 6, lineSpacing: 6) {
                    ForEach(chips.indices, id: \.self) { index in
                        let chip = chips[index]
                        Button {
                            chipTarget = SermonNoteChipTarget(
                                entryId: entry.id,
                                start: chip.start,
                                end: chip.end,
                                reference: chip.reference,
                                label: chip.label
                            )
                        } label: {
                            Text(chip.label)
                                .font(.system(size: 10.5, weight: .semibold))
                                .foregroundColor(t.accent)
                        }
                        .buttonStyle(MemoryPillStyle(theme: t))
                        .accessibilityLabel("Open \(chip.label)")
                    }
                }
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .cardSurface(t, padding: 14)
    }

    private func photosCard(_ note: SermonNote, _ t: Theme) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack {
                SectionLabel(text: "Photos", theme: t)
                Spacer()
                Button("Add photo") {
                    pickPhoto()
                }
                .buttonStyle(MemoryPillStyle(theme: t))
                .frame(minHeight: 44)
                .accessibilityLabel("Add photo")
            }
            if !note.photos.isEmpty {
                FlowLayout(spacing: 8, lineSpacing: 8) {
                    ForEach(note.photos, id: \.self) { path in
                        VStack(alignment: .leading, spacing: 4) {
                            if let image = NSImage(contentsOfFile: path) {
                                Image(nsImage: image)
                                    .resizable()
                                    .aspectRatio(contentMode: .fill)
                                    .frame(width: 120, height: 90)
                                    .clipShape(RoundedRectangle(cornerRadius: 8))
                                    .overlay(
                                        RoundedRectangle(cornerRadius: 8)
                                            .strokeBorder(t.border.opacity(0.7), lineWidth: 0.6)
                                    )
                                    .accessibilityLabel("Photo of slides or bulletin")
                            } else {
                                Text(URL(fileURLWithPath: path).lastPathComponent)
                                    .font(.system(size: 9.5))
                                    .foregroundColor(t.secondary)
                                    .frame(width: 120, alignment: .leading)
                            }
                            Button("Remove photo") {
                                _ = SermonPhotoStore.removeOwned(path)
                                update { SermonNotes.removePhoto($0, path: path) }
                            }
                            .buttonStyle(.plain)
                            .font(.system(size: 10, weight: .medium))
                            .foregroundColor(t.red)
                            .frame(minHeight: 44)
                            .accessibilityLabel("Remove photo")
                        }
                    }
                }
            }
            if let photoError {
                Text(photoError)
                    .font(.system(size: 10))
                    .foregroundColor(t.red)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .cardSurface(t, padding: 14)
    }

    private func pickPhoto() {
        let panel = NSOpenPanel()
        panel.allowedContentTypes = [.image]
        panel.allowsMultipleSelection = false
        panel.canChooseDirectories = false
        if panel.runModal() == .OK, let url = panel.url {
            if let imported = SermonPhotoStore.importPhoto(from: url) {
                photoError = nil
                update { SermonNotes.addPhoto($0, path: imported) }
            } else {
                photoError = "Could not add that photo: \(url.lastPathComponent)"
            }
        }
    }

    private func notebookLinks(_ note: SermonNote) -> [SermonNotebookLink] {
        var out: [SermonNotebookLink] = []
        var seen = Set<String>()
        for (reference, label) in SermonNotes.referencedVerses(note, hasVerse: hasVerse) {
            if let verse = reference.verse {
                let key = VerseKey(book: reference.book, chapter: reference.chapter, verse: verse)
                if let body = user.notes[key] {
                    let id = "\(key.book)-\(key.chapter)-\(key.verse)"
                    if !seen.contains(id) {
                        seen.insert(id)
                        out.append(SermonNotebookLink(id: id, label: label, note: body))
                    }
                }
            }
            let exclusion = VerseKey(book: reference.book, chapter: reference.chapter, verse: reference.verse ?? 1)
            for mentioned in user.notesMentioning(label, excluding: exclusion, limit: 3) {
                let id = "\(mentioned.book)-\(mentioned.chapter)-\(mentioned.verse)"
                if !seen.contains(id) {
                    seen.insert(id)
                    out.append(SermonNotebookLink(id: id, label: label, note: mentioned))
                }
            }
        }
        return out
    }

    private func notebookCard(_ note: SermonNote, _ t: Theme) -> some View {
        let links = notebookLinks(note)
        return VStack(alignment: .leading, spacing: 8) {
            HStack {
                SectionLabel(text: "Notebook", theme: t)
                Spacer()
                Button("Open Notebook") {
                    flushDraft()
                    app.section = .notebook
                }
                .buttonStyle(MemoryPillStyle(theme: t))
                .frame(minHeight: 44)
                .accessibilityLabel("Open Notebook")
            }
            if links.isEmpty {
                Text("No notebook notes for these verses yet.")
                    .font(.system(size: 10.5))
                    .foregroundColor(t.secondary)
            } else {
                ForEach(links) { link in
                    Button {
                        flushDraft()
                        app.open(book: link.note.book, chapter: link.note.chapter, verse: link.note.verse)
                    } label: {
                        VStack(alignment: .leading, spacing: 2) {
                            Text(ReferenceParser.label(book: link.note.book, chapter: link.note.chapter, verse: link.note.verse))
                                .font(.system(size: 10.5, weight: .semibold))
                                .foregroundColor(t.accent)
                            Text(link.note.body)
                                .font(.system(size: 11))
                                .foregroundColor(t.secondary)
                                .lineLimit(2)
                                .multilineTextAlignment(.leading)
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .frame(minHeight: 44)
                        .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("Open note on \(link.label) \(link.note.chapter):\(link.note.verse)")
                }
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .cardSurface(t, padding: 14)
    }

    private func exportRow(_ note: SermonNote, _ t: Theme) -> some View {
        HStack(spacing: 8) {
            Button("Export Markdown") {
                exportMarkdown(note)
            }
            .buttonStyle(SoftButtonStyle(theme: t))
            .frame(minHeight: 44)
            Button("Export JSON") {
                exportJson(note)
            }
            .buttonStyle(SoftButtonStyle(theme: t))
            .frame(minHeight: 44)
            Spacer()
            Button("Delete note") {
                confirmDelete = true
            }
            .buttonStyle(SoftButtonStyle(theme: t))
            .foregroundColor(t.red)
            .frame(minHeight: 44)
        }
    }

    // MARK: - Actions

    private func update(_ transform: (SermonNote) -> SermonNote) {
        guard let current = draft else { return }
        draft = transform(current)
    }

    private func flushDraft() {
        guard let current = draft else { return }
        if SermonNotes.needsSave(current, stored: user.sermonNote(id: current.id)) {
            user.saveSermonNote(current)
        }
    }

    private func newNote() {
        flushDraft()
        photoError = nil
        composerText = ""
        composerKind = SermonNotes.kindNote
        let note = SermonNote(dateISO: DayKey.today())
        user.saveSermonNote(note)
        draft = user.sermonNote(id: note.id) ?? note
    }

    private func select(_ note: SermonNote) {
        flushDraft()
        photoError = nil
        composerText = ""
        composerKind = SermonNotes.kindNote
        draft = user.sermonNote(id: note.id) ?? note
    }

    private func deleteDraft() {
        guard let current = draft else { return }
        saveTask?.cancel()
        photoError = nil
        composerText = ""
        composerKind = SermonNotes.kindNote
        for path in current.photos {
            _ = SermonPhotoStore.removeOwned(path)
        }
        user.deleteSermonNote(current.id)
        draft = user.sermonNotes.first
    }

    private func addComposerEntry() {
        guard let current = draft else { return }
        let next = SermonNotes.addEntry(current, kind: composerKind, raw: composerText)
        guard next.entries.count > current.entries.count else { return }
        var normalized = next
        if let lastIndex = normalized.entries.indices.last {
            normalized.entries[lastIndex].text = SermonNotes.normalizeReferences(
                normalized.entries[lastIndex].text,
                hasVerse: hasVerse
            )
        }
        draft = normalized
        composerText = ""
        composerKind = SermonNotes.kindNote
    }

    private func fileBase(_ note: SermonNote) -> String {
        let title = note.title.trimmingCharacters(in: .whitespacesAndNewlines)
        let base = title.isEmpty ? "Sermon note" : title
        let date = note.dateISO.trimmingCharacters(in: .whitespacesAndNewlines)
        return date.isEmpty ? base : "\(base) \(date)"
    }

    private func safeFileName(_ raw: String, ext: String) -> String {
        let cleaned = raw
            .replacingOccurrences(of: #"[\\/:*?"<>|]"#, with: " ", options: .regularExpression)
            .replacingOccurrences(of: #"[\r\n\t]+"#, with: " ", options: .regularExpression)
            .trimmingCharacters(in: .whitespacesAndNewlines)
        let base = cleaned.isEmpty ? "Sermon note" : String(cleaned.prefix(80))
        return "\(base).\(ext)"
    }

    private func exportMarkdown(_ note: SermonNote) {
        let panel = NSSavePanel()
        panel.nameFieldStringValue = safeFileName(fileBase(note), ext: "md")
        panel.allowedContentTypes = [.plainText]
        if panel.runModal() == .OK, let url = panel.url {
            do {
                try SermonNotes.markdown(note).write(to: url, atomically: true, encoding: .utf8)
                app.toastMessage("Sermon note exported")
            } catch {
                app.toastMessage("Could not save: \(error.localizedDescription)")
            }
        }
    }

    private func exportJson(_ note: SermonNote) {
        let panel = NSSavePanel()
        panel.nameFieldStringValue = safeFileName(fileBase(note), ext: "json")
        panel.allowedContentTypes = [.json]
        if panel.runModal() == .OK, let url = panel.url {
            do {
                try SermonNotes.exportJson(note).write(to: url, atomically: true, encoding: .utf8)
                app.toastMessage("Sermon note exported")
            } catch {
                app.toastMessage("Could not save: \(error.localizedDescription)")
            }
        }
    }

    // MARK: - Verse chip sheet

    private func chipSheet(_ target: SermonNoteChipTarget) -> some View {
        SermonNoteChipSheet(
            target: target,
            theme: t,
            hasVerse: hasVerse,
            onOpen: {
                app.open(
                    book: target.reference.book,
                    chapter: target.reference.chapter,
                    verse: target.reference.verse
                )
                chipTarget = nil
            },
            onSave: { endVerse in
                guard let current = draft,
                      let entry = current.entries.first(where: { $0.id == target.entryId }),
                      let updated = SermonNotes.setChipRange(
                        entry.text,
                        start: target.start,
                        end: target.end,
                        reference: target.reference,
                        newEndVerse: endVerse,
                        hasVerse: hasVerse
                      ) else { return false }
                draft = SermonNotes.updateEntry(current, entryId: target.entryId, text: updated)
                chipTarget = nil
                return true
            }
        )
    }
}

private struct SermonNoteChipSheet: View {
    let target: SermonNoteChipTarget
    let theme: Theme
    let hasVerse: (Int, Int, Int) -> Bool
    let onOpen: () -> Void
    let onSave: (Int?) -> Bool

    @Environment(\.dismiss) private var dismiss
    @State private var endVerse: Int?
    @State private var error = false

    init(
        target: SermonNoteChipTarget,
        theme: Theme,
        hasVerse: @escaping (Int, Int, Int) -> Bool,
        onOpen: @escaping () -> Void,
        onSave: @escaping (Int?) -> Bool
    ) {
        self.target = target
        self.theme = theme
        self.hasVerse = hasVerse
        self.onOpen = onOpen
        self.onSave = onSave
        _endVerse = State(initialValue: target.reference.endVerse ?? target.reference.verse)
    }

    private func canUse(_ next: Int?) -> Bool {
        guard let start = target.reference.verse else { return false }
        let end = next ?? start
        if end < start { return false }
        if end - start + 1 > SermonNotes.maxRangeVerses { return false }
        for number in start...end where !hasVerse(target.reference.book, target.reference.chapter, number) {
            return false
        }
        return true
    }

    private func previewLabel(_ end: Int?) -> String {
        guard let verse = target.reference.verse else { return target.label }
        var updated = target.reference
        updated.endVerse = (end != nil && end != verse) ? end : nil
        return SermonNotes.refLabel(updated)
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text(target.label)
                .font(Typography.reading(size: 22, serif: true, weight: .semibold))
                .foregroundColor(theme.ink)
                .accessibilityAddTraits(.isHeader)
            if let start = target.reference.verse {
                Text("Adjust range")
                    .font(.system(size: 10))
                    .foregroundColor(theme.secondary)
                Text("Last verse")
                    .font(.system(size: 11, weight: .medium))
                    .foregroundColor(theme.ink)
                HStack(spacing: 8) {
                    Button("−") {
                        error = false
                        endVerse = max(start, (endVerse ?? start) - 1)
                    }
                    .buttonStyle(MemoryPillStyle(theme: theme))
                    .disabled(!(endVerse != nil && canUse((endVerse ?? start) - 1)))
                    .frame(minHeight: 44)
                    .accessibilityLabel("Earlier last verse")
                    Text("\(endVerse ?? start)")
                        .font(.system(size: 18, weight: .semibold))
                        .foregroundColor(theme.ink)
                        .frame(minWidth: 30)
                    Button("+") {
                        error = false
                        endVerse = (endVerse ?? start) + 1
                    }
                    .buttonStyle(MemoryPillStyle(theme: theme))
                    .disabled(!canUse((endVerse ?? start) + 1))
                    .frame(minHeight: 44)
                    .accessibilityLabel("Later last verse")
                    Spacer()
                    Text(previewLabel(endVerse))
                        .font(.system(size: 11, weight: .semibold))
                        .foregroundColor(theme.accent)
                }
                if error {
                    Text("That range doesn't work. Check the verse numbers.")
                        .font(.system(size: 10))
                        .foregroundColor(theme.red)
                }
                HStack(spacing: 8) {
                    Button("Open passage") {
                        onOpen()
                    }
                    .buttonStyle(SoftButtonStyle(theme: theme))
                    .frame(minHeight: 44)
                    Button("Save range") {
                        let chosen: Int? = ((endVerse ?? start) == start) ? nil : endVerse
                        if onSave(chosen) {
                            error = false
                        } else {
                            error = true
                        }
                    }
                    .buttonStyle(PrimaryButtonStyle(theme: theme))
                    .frame(minHeight: 44)
                    Button("Cancel") {
                        dismiss()
                    }
                    .buttonStyle(SoftButtonStyle(theme: theme))
                    .frame(minHeight: 44)
                }
            } else {
                HStack(spacing: 8) {
                    Button("Open passage") {
                        onOpen()
                    }
                    .buttonStyle(PrimaryButtonStyle(theme: theme))
                    .frame(minHeight: 44)
                    Button("Cancel") {
                        dismiss()
                    }
                    .buttonStyle(SoftButtonStyle(theme: theme))
                    .frame(minHeight: 44)
                }
            }
        }
        .padding(22)
        .frame(minWidth: 380)
        .background(theme.bg)
    }
}
