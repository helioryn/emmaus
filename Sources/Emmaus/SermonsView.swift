import AppKit
import SwiftUI

/// A pastor's sermon desk. Everything comes from the shipped library: the text,
/// cross-references and commentary. Nothing is written for the pastor.
struct SermonsView: View {
    @EnvironmentObject var app: AppState
    @EnvironmentObject var user: UserStore

    @State private var draft: Sermon?
    @State private var showPreview = false
    @State private var passage: [(Int, String)] = []
    @State private var crossRefs: [CrossRef] = []
    @State private var commentary: [CommentaryEntry] = []
    @State private var loadedReference = ""
    @State private var saveTask: Task<Void, Never>?
    @State private var confirmDelete = false

    var body: some View {
        let t = app.theme
        HStack(spacing: 0) {
            sidebar(t)
                .frame(width: 268)
            Rectangle().fill(t.border.opacity(0.6)).frame(width: 1)
            if draft != nil {
                editor(Binding(get: { draft ?? Sermon() }, set: { draft = $0 }), t)
            } else {
                emptyState(t)
            }
        }
        .background(t.bg)
        .onAppear {
            if draft == nil { draft = user.sermons.first }
        }
        .onChange(of: draft) { _, new in
            guard let new else { return }
            saveTask?.cancel()
            saveTask = Task {
                try? await Task.sleep(nanoseconds: 350_000_000)
                guard !Task.isCancelled else { return }
                user.saveSermon(new)
            }
        }
        .sheet(isPresented: $showPreview) {
            if let sermon = draft { SermonPreview(sermon: sermon, bible: app.bible, translation: app.activeTranslation.short, theme: t) }
        }
    }

    // MARK: - List

    private func sidebar(_ t: Theme) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack(alignment: .firstTextBaseline) {
                Text("Sermons")
                    .font(Typography.reading(size: 22, serif: true, weight: .semibold))
                    .foregroundColor(t.ink)
                Spacer()
                Menu {
                    ForEach(SermonTemplate.allCases) { template in
                        Button("\(template.title) — \(template.summary)") { create(template) }
                    }
                } label: {
                    Image(systemName: "plus")
                        .font(.system(size: 11, weight: .bold))
                        .foregroundColor(t.accent)
                        .frame(width: 24, height: 22)
                        .background(Circle().fill(t.accent.opacity(0.10)))
                }
                .menuStyle(.borderlessButton)
                .menuIndicator(.hidden)
                .fixedSize()
                .help("New sermon from a template")
            }
            .padding(.horizontal, 14)
            .padding(.top, 16)

            Button {
                app.section = .sermonNotes
            } label: {
                HStack(spacing: 5) {
                    Image(systemName: "note.text")
                        .font(.system(size: 10))
                    Text("Sermon notes")
                        .font(.system(size: 10.5, weight: .medium))
                }
                .foregroundColor(t.accent)
                .frame(maxWidth: .infinity, alignment: .leading)
                .frame(minHeight: 44)
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .padding(.horizontal, 14)
            .help("Notes during the service")
            .accessibilityLabel("Open Sermon notes")

            if user.sermons.isEmpty {
                Text("Nothing here yet. Start from a template.")
                    .font(.system(size: 11))
                    .foregroundColor(t.secondary)
                    .padding(.horizontal, 14)
                    .padding(.top, 4)
            }

            ScrollView {
                LazyVStack(alignment: .leading, spacing: 2) {
                    ForEach(user.sermons) { sermon in
                        Button {
                            select(sermon)
                        } label: {
                            VStack(alignment: .leading, spacing: 2) {
                                Text(sermon.title.isEmpty ? "Untitled sermon" : sermon.title)
                                    .font(.system(size: 12, weight: draft?.id == sermon.id ? .semibold : .regular))
                                    .foregroundColor(draft?.id == sermon.id ? t.accent : t.ink.opacity(0.9))
                                    .lineLimit(1)
                                Text("\(sermon.reference.isEmpty ? "No text" : sermon.reference) · \(sermon.status)")
                                    .font(.system(size: 9))
                                    .foregroundColor(t.secondary)
                                    .lineLimit(1)
                            }
                            .padding(.horizontal, 14)
                            .padding(.vertical, 6)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .background(
                                RoundedRectangle(cornerRadius: 7)
                                    .fill(draft?.id == sermon.id ? t.accent.opacity(0.09) : .clear)
                            )
                            .contentShape(Rectangle())
                        }
                        .buttonStyle(.plain)
                        .padding(.horizontal, 6)
                    }
                }
                .padding(.bottom, 12)
            }
        }
        .background(t.bg)
    }

    // MARK: - Editor

    private func editor(_ sermon: Binding<Sermon>, _ t: Theme) -> some View {
        let current = sermon.wrappedValue
        let stats = SermonBuilder.wordStats(current)
        return ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                HStack(alignment: .firstTextBaseline) {
                    TextField("Sermon title", text: sermon.title)
                        .textFieldStyle(.plain)
                        .font(Typography.reading(size: 30, serif: true, weight: .semibold))
                        .foregroundColor(t.ink)
                    Spacer()
                    Menu {
                        ForEach(["draft", "ready", "preached"], id: \.self) { value in
                            Button(value.capitalized) { sermon.wrappedValue.status = value }
                        }
                    } label: {
                        Text(current.status.capitalized)
                            .font(.system(size: 10, weight: .semibold))
                            .foregroundColor(t.accent)
                            .padding(.horizontal, 8)
                            .padding(.vertical, 4)
                            .background(Capsule().fill(t.accent.opacity(0.10)))
                    }
                    .menuStyle(.borderlessButton)
                    .fixedSize()
                    Button {
                        confirmDelete = true
                    } label: {
                        Image(systemName: "trash")
                            .font(.system(size: 10.5))
                            .foregroundColor(t.secondary)
                    }
                    .buttonStyle(.plain)
                    .help("Delete this sermon")
                }
                .confirmationDialog("Delete this sermon?", isPresented: $confirmDelete) {
                    Button("Delete", role: .destructive) { deleteCurrent() }
                    Button("Cancel", role: .cancel) {}
                }

                HStack(spacing: 10) {
                    TextField("Series (optional)", text: sermon.series)
                        .textFieldStyle(.plain)
                        .font(.system(size: 11))
                        .foregroundColor(t.secondary)
                        .frame(width: 200)
                    TextField("YYYY-MM-DD", text: sermon.dateISO)
                        .textFieldStyle(.plain)
                        .font(.system(size: 11))
                        .foregroundColor(t.secondary)
                        .frame(width: 110)
                    Spacer()
                    Text("\(stats.words) words · about \(stats.minutes) min")
                        .font(.system(size: 10))
                        .foregroundColor(t.secondary)
                    Button("Preview") { showPreview = true }
                        .buttonStyle(SoftButtonStyle(theme: t))
                    Button("Export…") { exportMarkdown(current) }
                        .buttonStyle(SoftButtonStyle(theme: t))
                }

                passageCard(sermon, t)

                sectionHeader("Study", "The text in its world, then ours.", t)
                multiline("Context (them/then)", sermon.context,
                          prompt: "Who wrote this, to whom, and why? What would the first hearers have understood?", theme: t)
                multiline("Observe", sermon.observation,
                          prompt: "What does the text say? Repeated words, commands, contrasts, the flow.", theme: t)
                multiline("Interpret", sermon.interpretation,
                          prompt: "What did the author mean? How does the rest of Scripture agree?", theme: t)

                sectionHeader("Shape", "The one point, and the road to it.", t)
                multiline("Big idea", sermon.bigIdea,
                          prompt: template(for: current).bigIdeaPrompt, theme: t, height: 70)
                multiline("Fallen condition", sermon.fallenCondition,
                          prompt: template(for: current).fallenPrompt, theme: t, height: 70)
                multiline("Christ connection", sermon.christConnection,
                          prompt: template(for: current).christPrompt, theme: t, height: 70)
                outline(sermon, t)

                sectionHeader("Proclamation", "What the congregation hears.", t)
                multiline("Introduction", sermon.introduction, prompt: "Where do we begin? Hook, need, or question.", theme: t)
                multiline("Illustration", sermon.illustration, prompt: "An image, story or example that carries the point.", theme: t)
                multiline("Application", sermon.application, prompt: "What does this ask of us this week?", theme: t)
                multiline("For this hearer", sermon.audience,
                          prompt: "Who specifically is this for? Write with one person in mind.", theme: t, height: 60)
                multiline("Response", sermon.response, prompt: "What do we ask them to do, believe or receive?", theme: t, height: 60)
                multiline("Conclusion", sermon.conclusion, prompt: "Where do we land?", theme: t)
                multiline("Prayer", sermon.prayer, prompt: "How do we respond to God together?", theme: t)
                multiline("Study notes", sermon.notes, prompt: "Cross-references, commentary, word study, quotes.", theme: t, height: 140)

                Text("Saved automatically on this Mac.")
                    .font(.system(size: 9.5))
                    .foregroundColor(t.secondary)
                    .padding(.top, 8)
                    .padding(.bottom, 64)
            }
            .padding(.horizontal, 26)
            .padding(.top, 18)
            .frame(maxWidth: 820, alignment: .leading)
        }
        .background(t.bg)
    }

    private func passageCard(_ sermon: Binding<Sermon>, _ t: Theme) -> some View {
        let reference = sermon.wrappedValue.reference
        let isLoaded = loadedReference == reference && !passage.isEmpty
        return VStack(alignment: .leading, spacing: 8) {
            SectionLabel(text: "Text", theme: t)
            HStack(spacing: 8) {
                TextField("John 15:1-11", text: sermon.reference)
                    .textFieldStyle(.plain)
                    .font(Typography.reading(size: 14, serif: true))
                    .foregroundColor(t.ink)
                Button("Load passage") { loadPassage(sermon) }
                    .buttonStyle(SoftButtonStyle(theme: t))
                    .disabled(reference.trimmingCharacters(in: .whitespaces).isEmpty)
            }
            if isLoaded {
                Text(passage.map { "\($0.0)  \($0.1)" }.joined(separator: "\n\n"))
                    .font(Typography.reading(size: 12.5, serif: true))
                    .foregroundColor(t.ink.opacity(0.9))
                    .lineSpacing(2.5)
                    .textSelection(.enabled)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(12)
                    .background(RoundedRectangle(cornerRadius: 9).fill(t.card))
                HStack(spacing: 8) {
                    Button("Add cross-references") { insertCrossRefs(sermon) }
                        .buttonStyle(SoftButtonStyle(theme: t))
                        .disabled(crossRefs.isEmpty)
                    Button("Add commentary") { insertCommentary(sermon) }
                        .buttonStyle(SoftButtonStyle(theme: t))
                        .disabled(commentary.isEmpty)
                    if let ref = ReferenceParser.parse(loadedReference) {
                        Button("Study desk") {
                            app.openStudyDesk(book: ref.book, chapter: ref.chapter, verse: ref.verse ?? 1)
                        }
                        .buttonStyle(SoftButtonStyle(theme: t))
                        .accessibilityLabel("Open the Study desk at \(ReferenceParser.label(book: ref.book, chapter: ref.chapter, verse: ref.verse))")
                    }
                    Spacer()
                    Text("\(passage.count) verses · \(app.activeTranslation.short)")
                        .font(.system(size: 9.5))
                        .foregroundColor(t.secondary)
                }
            }
        }
    }

    private func outline(_ sermon: Binding<Sermon>, _ t: Theme) -> some View {
        let prompts = template(for: sermon.wrappedValue).points
        return VStack(alignment: .leading, spacing: 10) {
            HStack {
                SectionLabel(text: "Outline", theme: t)
                Spacer()
                Button("Add point") {
                    sermon.wrappedValue.points.append(SermonPoint())
                }
                .buttonStyle(.plain)
                .font(.system(size: 10.5, weight: .medium))
                .foregroundColor(t.accent)
            }
            ForEach(Array(sermon.wrappedValue.points.indices), id: \.self) { index in
                VStack(alignment: .leading, spacing: 6) {
                    HStack(spacing: 8) {
                        Text("\(index + 1)")
                            .font(.system(size: 11, weight: .bold))
                            .foregroundColor(t.accent)
                            .frame(width: 16, alignment: .leading)
                        TextField(prompts.indices.contains(index) ? prompts[index].heading : "Point heading",
                                  text: sermon.points[index].heading)
                            .textFieldStyle(.plain)
                            .font(.system(size: 13, weight: .semibold))
                            .foregroundColor(t.ink)
                        TextField("Reference", text: sermon.points[index].reference)
                            .textFieldStyle(.plain)
                            .font(.system(size: 10.5))
                            .foregroundColor(t.secondary)
                            .frame(width: 140)
                        Button {
                            sermon.wrappedValue.points.remove(at: index)
                        } label: {
                            Image(systemName: "trash")
                                .font(.system(size: 9.5))
                                .foregroundColor(t.secondary)
                        }
                        .buttonStyle(.plain)
                        .help("Remove point")
                    }
                    GrowingTextEditor(
                        text: sermon.points[index].notes,
                        fontSize: 12,
                        serif: false,
                        minHeight: 56,
                        prompt: prompts.indices.contains(index) ? prompts[index].prompt : "",
                        theme: t
                    )
                    TextField("Transition to the next point", text: sermon.points[index].transition)
                        .textFieldStyle(.plain)
                        .font(Typography.reading(size: 10.5, serif: true, italic: true))
                        .foregroundColor(t.secondary)
                        .padding(.leading, 24)
                }
                .padding(10)
                .background(RoundedRectangle(cornerRadius: 10).fill(t.bg2.opacity(0.45)))
            }
        }
    }

    private func multiline(_ label: String, _ text: Binding<String>, prompt: String, theme t: Theme, height: CGFloat = 90) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            SectionLabel(text: label, theme: t)
            GrowingTextEditor(text: text, minHeight: height, prompt: prompt, theme: t)
        }
    }

    private func sectionHeader(_ title: String, _ subtitle: String, _ t: Theme) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(title.uppercased())
                .font(.system(size: 9.5, weight: .semibold))
                .tracking(1.4)
                .foregroundColor(t.accent)
            Text(subtitle)
                .font(Typography.reading(size: 11, serif: true, italic: true))
                .foregroundColor(t.secondary)
        }
        .padding(.top, 6)
    }

    private func emptyState(_ t: Theme) -> some View {
        VStack(spacing: 12) {
            EmptyState(icon: "text.book.closed", title: "No sermon selected",
                       message: "Create one from a template on the left, or pick an existing sermon.", theme: t)
            if let first = user.sermons.first {
                Button("Open the most recent") { select(first) }
                    .buttonStyle(SoftButtonStyle(theme: t))
            }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
    }

    // MARK: - Actions

    private func template(for sermon: Sermon) -> SermonTemplate {
        SermonTemplate(rawValue: sermon.template) ?? .expository
    }

    private func create(_ template: SermonTemplate) {
        var sermon = template.scaffold()
        sermon.title = ""
        user.saveSermon(sermon)
        draft = sermon
        passage = []
        crossRefs = []
        commentary = []
        loadedReference = ""
    }

    private func deleteCurrent() {
        guard let id = draft?.id else { return }
        user.deleteSermon(id)
        draft = user.sermons.first
    }

    private func select(_ sermon: Sermon) {
        draft = sermon
        passage = []
        crossRefs = []
        commentary = []
        loadedReference = ""
    }

    private func loadPassage(_ sermon: Binding<Sermon>) {
        let reference = sermon.wrappedValue.reference
        guard let result = SermonBuilder.passage(reference, translation: app.translationCode, bible: app.bible) else {
            passage = []
            return
        }
        passage = result.Verses
        crossRefs = result.CrossRefs
        commentary = result.Commentary
        loadedReference = reference
    }

    private func insertCrossRefs(_ sermon: Binding<Sermon>) {
        let lines = crossRefs.prefix(8).compactMap { ref -> String? in
            let label = ReferenceParser.label(book: ref.toBook, chapter: ref.toChapter, verse: ref.toVerseStart)
            let text = app.bible.verseText(translation: app.translationCode, book: ref.toBook,
                                           chapter: ref.toChapter, verse: ref.toVerseStart) ?? ""
            guard !text.isEmpty else { return nil }
            return "• \(label) — \(text)"
        }
        guard !lines.isEmpty else { return }
        let section = "\n\nCross-references\n" + lines.joined(separator: "\n")
        sermon.wrappedValue.notes += section
    }

    private func insertCommentary(_ sermon: Binding<Sermon>) {
        guard let entry = commentary.first else { return }
        let body = entry.body.trimmingCharacters(in: .whitespacesAndNewlines)
        let excerpt = body.count > 800 ? String(body.prefix(800)).trimmingCharacters(in: .whitespaces) + "…" : body
        sermon.wrappedValue.notes += "\n\n\(entry.work)\n\(excerpt)"
    }

    private func exportMarkdown(_ sermon: Sermon) {
        let markdown = SermonBuilder.markdown(sermon, translationName: app.activeTranslation.short)
        let panel = NSSavePanel()
        panel.nameFieldStringValue = "\(sermon.title.isEmpty ? "Sermon" : sermon.title).md"
        panel.allowedContentTypes = [.plainText]
        guard panel.runModal() == .OK, let url = panel.url else { return }
        do {
            try markdown.write(to: url, atomically: true, encoding: .utf8)
            app.toastMessage("Sermon exported")
        } catch {
            app.toastMessage("Could not export the sermon")
        }
    }
}

/// A quiet read-through, sized for the pulpit rather than the desk.
private struct SermonPreview: View {
    let sermon: Sermon
    let bible: BibleStore
    let translation: String
    let theme: Theme
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        VStack(spacing: 0) {
            HStack {
                Text(sermon.title.isEmpty ? "Untitled sermon" : sermon.title)
                    .font(Typography.reading(size: 24, serif: true, weight: .semibold))
                    .foregroundColor(theme.ink)
                Spacer()
                Button("Done") { dismiss() }
                    .buttonStyle(.plain)
                    .font(.system(size: 11.5))
                    .foregroundColor(theme.secondary)
                    .keyboardShortcut(.escape, modifiers: [])
            }
            .padding(20)
            Divider().overlay(theme.border.opacity(0.7))
            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    if !sermon.reference.isEmpty {
                        Text("\(sermon.reference) · \(translation)")
                            .font(.system(size: 11, weight: .semibold))
                            .foregroundColor(theme.accent)
                    }
                    if !sermon.bigIdea.isEmpty {
                        Text(sermon.bigIdea)
                            .font(Typography.reading(size: 17, serif: true, weight: .medium))
                            .foregroundColor(theme.ink)
                    }
                    ForEach(Array(sermon.points.enumerated()), id: \.element.id) { index, point in
                        if !point.heading.isEmpty || !point.notes.isEmpty {
                            VStack(alignment: .leading, spacing: 6) {
                                Text("\(index + 1). \(point.heading)")
                                    .font(Typography.reading(size: 18, serif: true, weight: .semibold))
                                    .foregroundColor(theme.ink)
                                if !point.reference.isEmpty {
                                    Text(point.reference)
                                        .font(.system(size: 10.5))
                                        .foregroundColor(theme.accent)
                                }
                                Text(point.notes)
                                    .font(Typography.reading(size: 14, serif: true))
                                    .foregroundColor(theme.ink.opacity(0.9))
                                    .lineSpacing(3)
                                if !point.transition.isEmpty {
                                    Text(point.transition)
                                        .font(Typography.reading(size: 11, serif: true, italic: true))
                                        .foregroundColor(theme.secondary)
                                }
                            }
                        }
                    }
                    ForEach([("Introduction", sermon.introduction), ("Illustration", sermon.illustration),
                             ("Application", sermon.application), ("Response", sermon.response),
                             ("Conclusion", sermon.conclusion),
                             ("Prayer", sermon.prayer)], id: \.0) { heading, body in
                        if !body.isEmpty {
                            VStack(alignment: .leading, spacing: 5) {
                                Text(heading.uppercased())
                                    .font(.system(size: 9.5, weight: .semibold))
                                    .tracking(1.2)
                                    .foregroundColor(theme.secondary)
                                Text(body)
                                    .font(Typography.reading(size: 14, serif: true))
                                    .foregroundColor(theme.ink.opacity(0.9))
                                    .lineSpacing(3)
                            }
                        }
                    }
                }
                .padding(24)
                .frame(maxWidth: .infinity, alignment: .leading)
            }
        }
        .frame(width: 640, height: 620)
        .background(theme.bg)
    }
}
