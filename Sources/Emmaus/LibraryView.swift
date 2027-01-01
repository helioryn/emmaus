import SwiftUI

/// The Library hub: study tools and the Bibles kept on this Mac.
struct LibraryView: View {
    @EnvironmentObject var app: AppState

    private struct Entry: Identifiable {
        let section: AppSection
        let subtitle: String
        var id: String { section.rawValue }
    }

    private let entries: [Entry] = [
        Entry(section: .journey, subtitle: "Your rhythm, the shore trail, and the marks along the way"),
        Entry(section: .follow, subtitle: "Threads through Scripture and guided reading paths"),
        Entry(section: .study, subtitle: "Commentaries beside the text, grouped by era, with search"),
        Entry(section: .chapterGuides, subtitle: "What happens, study questions, timeline and Christ in this book"),
        Entry(section: .sermons, subtitle: "Outlines, illustrations and handouts for preaching"),
        Entry(section: .sermonNotes, subtitle: "Notes during the service; references become verse chips"),
        Entry(section: .wordStudy, subtitle: "Strong's numbers, original words and every occurrence"),
        Entry(section: .dictionary, subtitle: "Easton, Smith and Hitchcock Bible dictionaries"),
        Entry(section: .topics, subtitle: "Nave's topical index, by subject"),
        Entry(section: .plans, subtitle: "Structured readings with reminders and streaks"),
        Entry(section: .packs, subtitle: "Install more Bibles, or remove ones you no longer need"),
    ]

    var body: some View {
        let t = app.theme
        VStack(spacing: 0) {
            SectionHeaderBar(
                title: "Library",
                subtitle: "Tools for studying the text, and the Bibles you keep on this Mac.",
                theme: t
            )
            ScrollView {
                VStack(spacing: 9) {
                    ForEach(entries) { entry in
                        row(entry, theme: t)
                    }
                }
                .frame(maxWidth: 640)
                .padding(.horizontal, 24)
                .padding(.vertical, 18)
                .frame(maxWidth: .infinity)
            }
        }
        .background(t.bg)
    }

    private func row(_ entry: Entry, theme t: Theme) -> some View {
        Button {
            if entry.section == .study {
                app.openStudyDesk()
            } else {
                app.section = entry.section
            }
        } label: {
            HStack(spacing: 14) {
                Image(systemName: entry.section.icon)
                    .font(.system(size: 15, weight: .medium))
                    .foregroundColor(t.accent)
                    .frame(width: 26)
                VStack(alignment: .leading, spacing: 3) {
                    Text(entry.section.title)
                        .font(.system(size: 13.5, weight: .semibold))
                        .foregroundColor(t.ink)
                    Text(entry.subtitle)
                        .font(.system(size: 11))
                        .foregroundColor(t.secondary)
                }
                Spacer()
                Image(systemName: "chevron.right")
                    .font(.system(size: 10))
                    .foregroundColor(t.secondary.opacity(0.5))
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 14)
            .background(RoundedRectangle(cornerRadius: 12).fill(t.card))
            .overlay(RoundedRectangle(cornerRadius: 12).strokeBorder(t.border.opacity(0.7), lineWidth: 0.7))
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }
}
