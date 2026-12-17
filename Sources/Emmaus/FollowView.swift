import SwiftUI

struct FollowView: View {
    @EnvironmentObject var app: AppState
    @EnvironmentObject var user: UserStore

    @State private var selectedPath: GuidedPath?
    @State private var renaming: SavedThread?
    @State private var renameText = ""

    private var t: Theme { app.theme }

    var body: some View {
        VStack(spacing: 0) {
            SectionHeaderBar(
                title: "Follow",
                subtitle: "Follow a thread through Scripture, or walk a guided path.",
                theme: t
            )
            if let path = selectedPath {
                pathDetail(path)
            } else {
                ScrollView {
                    VStack(alignment: .leading, spacing: 18) {
                        threadsSection
                        pathsSection
                    }
                    .frame(maxWidth: 820)
                    .padding(.horizontal, 24)
                    .padding(.vertical, 18)
                    .frame(maxWidth: .infinity)
                }
            }
        }
        .background(t.bg)
        .sheet(item: $renaming) { thread in
            renameSheet(thread)
        }
        .onAppear {
            if let id = ProcessInfo.processInfo.environment["SELAH_SNAPSHOT_PATH_ID"],
               let path = GuidedPaths.path(id) {
                selectedPath = path
            }
        }
    }

    // MARK: - Threads

    private var threadsSection: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack {
                SectionLabel(text: "Threads", theme: t)
                Spacer()
                if user.activeThread != nil {
                    Button("New thread") { app.newThread() }
                        .buttonStyle(.plain)
                        .font(.system(size: 10.5, weight: .medium))
                        .foregroundColor(t.accent)
                }
            }
            if let active = user.activeThread {
                threadCard(active, active: true)
            } else {
                Text("Open a verse, then click a cross-reference or choose “Follow from this verse” in Study to begin a thread. Threads are saved as you go.")
                    .font(.system(size: 11.5))
                    .foregroundColor(t.secondary)
                    .fixedSize(horizontal: false, vertical: true)
                    .padding(14)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .background(RoundedRectangle(cornerRadius: 12).fill(t.card))
                    .overlay(RoundedRectangle(cornerRadius: 12).strokeBorder(t.border.opacity(0.7), lineWidth: 0.6))
            }
            ForEach(user.threads.filter { $0.id != user.activeThreadID }) { thread in
                threadCard(thread, active: false)
            }
        }
    }

    private func threadCard(_ thread: SavedThread, active: Bool) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack(spacing: 6) {
                Text(thread.title)
                    .font(Typography.reading(size: 16, serif: true, weight: .semibold))
                    .foregroundColor(t.ink)
                if active {
                    Text("Following")
                        .font(.system(size: 9, weight: .semibold))
                        .foregroundColor(t.accent)
                }
                Spacer()
                Button("Rename") {
                    renameText = thread.title
                    renaming = thread
                }
                .buttonStyle(.plain)
                .font(.system(size: 10))
                .foregroundColor(t.secondary)
                Button("Delete") { app.deleteThread(thread.id) }
                    .buttonStyle(.plain)
                    .font(.system(size: 10))
                    .foregroundColor(t.secondary)
            }
            if thread.stops.isEmpty {
                Text("No stops yet")
                    .font(.system(size: 10.5))
                    .foregroundColor(t.secondary)
            } else {
                FlowLayout(spacing: 5, lineSpacing: 5) {
                    ForEach(Array(thread.stops.enumerated()), id: \.offset) { index, location in
                        Button {
                            app.open(location)
                        } label: {
                            HStack(spacing: 4) {
                                Text("\(index + 1)")
                                    .font(.system(size: 8.5, weight: .bold))
                                    .foregroundColor(t.accent)
                                Text(ReferenceParser.label(book: location.book, chapter: location.chapter, verse: location.verse ?? 1))
                                    .font(.system(size: 10))
                                    .foregroundColor(t.ink.opacity(0.9))
                            }
                            .padding(.horizontal, 9)
                            .padding(.vertical, 4)
                            .background(Capsule().fill(t.bg2))
                        }
                        .buttonStyle(.plain)
                    }
                }
            }
        }
        .padding(14)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(
            RoundedRectangle(cornerRadius: 13)
                .fill(active ? t.accent.opacity(0.06) : t.card)
                .overlay(
                    RoundedRectangle(cornerRadius: 13)
                        .strokeBorder(active ? t.accent.opacity(0.35) : t.border.opacity(0.7), lineWidth: 0.7)
                )
        )
        .contentShape(Rectangle())
        .onTapGesture {
            if !active { app.openThread(thread.id) }
        }
    }

    private func renameSheet(_ thread: SavedThread) -> some View {
        VStack(alignment: .leading, spacing: 12) {
            Text("Rename thread")
                .font(Typography.reading(size: 18, serif: true, weight: .semibold))
                .foregroundColor(t.ink)
            TextField("Thread title", text: $renameText)
                .textFieldStyle(.roundedBorder)
                .onSubmit { commitRename(thread) }
            HStack {
                Spacer()
                Button("Cancel") { renaming = nil }
                    .buttonStyle(.plain)
                    .foregroundColor(t.secondary)
                Button("Save") { commitRename(thread) }
                    .buttonStyle(SoftButtonStyle(theme: t))
            }
        }
        .padding(22)
        .frame(width: 320)
        .background(t.bg)
    }

    private func commitRename(_ thread: SavedThread) {
        app.renameThread(thread.id, title: renameText)
        renaming = nil
    }

    // MARK: - Guided paths

    private var pathsSection: some View {
        VStack(alignment: .leading, spacing: 8) {
            SectionLabel(text: "Guided Paths", theme: t)
            ForEach(GuidedPaths.all) { path in
                let done = user.completedPathStops(path)
                let total = path.stops.count
                let complete = user.isPathComplete(path)
                Button {
                    selectedPath = path
                } label: {
                    VStack(alignment: .leading, spacing: 7) {
                        HStack(spacing: 6) {
                            Text(path.title)
                                .font(Typography.reading(size: 15, serif: true, weight: .semibold))
                                .foregroundColor(t.ink)
                            Spacer()
                            Text(complete ? "✓" : "\(done) / \(total)")
                                .font(.system(size: 10, weight: .medium))
                                .foregroundColor(complete ? t.accent : t.secondary)
                        }
                        Text(path.subtitle)
                            .font(.system(size: 10))
                            .foregroundColor(t.secondary)
                        ProgressBar(value: total == 0 ? 0 : Double(done) / Double(total), theme: t)
                            .frame(height: 3)
                    }
                    .padding(.horizontal, 14)
                    .padding(.vertical, 12)
                    .background(
                        RoundedRectangle(cornerRadius: 13)
                            .fill(t.card)
                            .overlay(
                                RoundedRectangle(cornerRadius: 13)
                                    .strokeBorder(complete ? t.accent.opacity(0.4) : t.border.opacity(0.7), lineWidth: 0.6)
                            )
                    )
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
            }
        }
    }

    private func pathDetail(_ path: GuidedPath) -> some View {
        let done = user.completedPathStops(path)
        let total = path.stops.count
        let complete = user.isPathComplete(path)
        return ScrollView {
            VStack(alignment: .leading, spacing: 12) {
                Button("← All paths") { selectedPath = nil }
                    .buttonStyle(.plain)
                    .font(.system(size: 11, weight: .medium))
                    .foregroundColor(t.accent)
                VStack(alignment: .leading, spacing: 10) {
                    Text(path.title)
                        .font(Typography.reading(size: 23, serif: true, weight: .semibold))
                        .foregroundColor(t.ink)
                    Text(path.subtitle)
                        .font(.system(size: 10.5, weight: .medium))
                        .foregroundColor(t.accent)
                    Text(path.intro)
                        .font(.system(size: 12.5))
                        .foregroundColor(t.secondary)
                        .lineSpacing(3)
                        .fixedSize(horizontal: false, vertical: true)
                    ProgressBar(value: total == 0 ? 0 : Double(done) / Double(total), theme: t)
                        .frame(height: 5)
                        .padding(.top, 4)
                    Text("\(done) of \(total) stops")
                        .font(.system(size: 10))
                        .foregroundColor(t.secondary)
                    if complete {
                        VStack(spacing: 4) {
                            Text(path.completionTitle)
                                .font(Typography.reading(size: 17, serif: true, weight: .semibold))
                                .foregroundColor(t.accent)
                            Text(path.completionLine)
                                .font(.system(size: 10.5))
                                .foregroundColor(t.secondary)
                        }
                        .frame(maxWidth: .infinity)
                        .padding(12)
                        .background(RoundedRectangle(cornerRadius: 12).fill(t.accent.opacity(0.09)))
                    }
                }
                .padding(18)
                .background(
                    RoundedRectangle(cornerRadius: 16)
                        .fill(t.card)
                        .overlay(
                            RoundedRectangle(cornerRadius: 16).strokeBorder(t.accent.opacity(0.25), lineWidth: 0.7)
                        )
                )
                ForEach(Array(path.stops.enumerated()), id: \.offset) { index, stop in
                    let checked = user.isPathStopDone(path.id, index)
                    HStack(spacing: 10) {
                        Button {
                            app.togglePathStop(path.id, index)
                        } label: {
                            ZStack {
                                Circle().fill(checked ? t.accent.opacity(0.16) : t.bg2)
                                Circle().strokeBorder(checked ? t.accent.opacity(0.6) : t.border, lineWidth: 1)
                                Text(checked ? "✓" : "\(index + 1)")
                                    .font(.system(size: checked ? 11 : 9, weight: .semibold))
                                    .foregroundColor(checked ? t.accent : t.secondary)
                            }
                            .frame(width: 24, height: 24)
                        }
                        .buttonStyle(.plain)
                        VStack(alignment: .leading, spacing: 2) {
                            Text(ReferenceParser.label(book: stop.book, chapter: stop.chapter, verse: stop.verse ?? 1))
                                .font(.system(size: 10.5, weight: .semibold))
                                .foregroundColor(t.accent)
                            if !stop.prompt.isEmpty {
                                Text(stop.prompt)
                                    .font(Typography.reading(size: 13, serif: true))
                                    .foregroundColor(t.ink)
                            }
                        }
                        Spacer()
                        Button("Open →") {
                            app.openPathStop(path, index)
                        }
                        .buttonStyle(.plain)
                        .font(.system(size: 10.5, weight: .medium))
                        .foregroundColor(t.accent)
                    }
                    .padding(.horizontal, 12)
                    .padding(.vertical, 10)
                    .background(
                        RoundedRectangle(cornerRadius: 12)
                            .fill(t.card)
                            .overlay(
                                RoundedRectangle(cornerRadius: 12)
                                    .strokeBorder(checked ? t.accent.opacity(0.3) : t.border.opacity(0.7), lineWidth: 0.6)
                            )
                    )
                }
            }
            .frame(maxWidth: 820)
            .padding(.horizontal, 24)
            .padding(.vertical, 18)
            .frame(maxWidth: .infinity)
        }
    }
}
