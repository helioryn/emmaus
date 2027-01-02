import SwiftUI

struct JourneyView: View {
    @EnvironmentObject var app: AppState
    @EnvironmentObject var user: UserStore
    @Environment(\.accessibilityReduceMotion) private var reduceMotionSystem

    @State private var selectedMark: MilestoneProgress?
    @State private var showBackfillNotice = false
    @State private var showReadingLog = false

    private var theme: Theme { app.theme }

    var body: some View {
        let t = theme
        Group {
            if showReadingLog {
                ReadingLogView(onBack: { showReadingLog = false })
            } else {
        VStack(spacing: 0) {
            SectionHeaderBar(
                title: "Journey",
                subtitle: "Your rhythm, the shore trail, and the marks along the way.",
                theme: t
            )
            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    journeySceneCard
                    readingLogCard

                    if showBackfillNotice && user.backfillCount > 0 {
                        let noun = user.backfillCount == 1 ? "mark" : "marks"
                        HStack(spacing: 8) {
                            Image(systemName: "sparkles")
                                .font(.system(size: 11))
                                .foregroundColor(t.accent)
                            Text("Quietly added: \(user.backfillCount) \(noun) you had already earned from your earlier reading.")
                                .font(.system(size: 11))
                                .foregroundColor(t.secondary)
                        }
                        .padding(.horizontal, 13)
                        .padding(.vertical, 10)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .background(RoundedRectangle(cornerRadius: 10).fill(t.accent.opacity(0.08)))
                    }

                    marksShelf
                }
                .frame(maxWidth: 820)
                .padding(.horizontal, 24)
                .padding(.vertical, 18)
                .frame(maxWidth: .infinity)
            }
        }
        .background(t.bg)
        .onAppear {
            if user.backfillCount > 0 && !user.bool("milestonesBackfillSeen") {
                showBackfillNotice = true
                user.setSetting("milestonesBackfillSeen", "1")
            }
        }
        .sheet(item: $selectedMark) { item in
            MarkDetailSheet(item: item)
                .environmentObject(app)
        }
            }
        }
    }

    /// Compact preview of "Bible read so far" that opens the full reading log.
    private var readingLogCard: some View {
        let t = theme
        let progress = user.readingProgress(books: app.bible.books)
        let stats = user.readingStats(books: app.bible.books, today: DayKey.today())
        return Button {
            showReadingLog = true
        } label: {
            VStack(alignment: .leading, spacing: 9) {
                HStack {
                    SectionLabel(text: "Reading log", theme: t)
                    Spacer()
                    Text("Bible read so far: \(progress.percentLabel)  →")
                        .font(.system(size: 9.5, weight: .medium))
                        .foregroundColor(t.secondary)
                }
                Text("\(progress.chaptersRead) of \(progress.totalChapters) chapters · \(progress.booksFinished) of \(progress.books.count) books finished")
                    .font(Typography.reading(size: 18, serif: true, weight: .semibold))
                    .foregroundColor(t.ink)
                    .multilineTextAlignment(.leading)
                ProgressBar(value: progress.fraction, theme: t)
                    .frame(height: 5)
                HStack(spacing: 8) {
                    journeyStat("\(stats.daysThisMonth)", "days this month")
                    journeyStat("\(stats.chaptersThisMonth)", "chapters this month")
                    journeyStat("\(stats.currentStreak)", "day streak")
                }
                Text("Day-by-day log, month and year totals, and a 66-book fill-in map. Add reading you did elsewhere too. Based on what is recorded on this device.")
                    .font(.system(size: 10))
                    .foregroundColor(t.secondary)
                    .multilineTextAlignment(.leading)
                    .fixedSize(horizontal: false, vertical: true)
            }
            .padding(18)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(
                RoundedRectangle(cornerRadius: 14)
                    .fill(t.card)
                    .overlay(RoundedRectangle(cornerRadius: 14).strokeBorder(t.border.opacity(0.7), lineWidth: 0.7))
            )
        }
        .buttonStyle(.plain)
        .accessibilityLabel("Reading log. Bible read so far: \(progress.percentLabel). \(progress.chaptersRead) of \(progress.totalChapters) chapters")
    }

    private var rhythm: ActivityRhythm.Stats {
        ActivityRhythm.stats(user.activityDays)
    }

    private var nextMark: MilestoneProgress? {
        app.milestoneProgress()
            .filter { !$0.earned }
            .min { Double($0.remaining) / Double(max(1, $0.target)) < Double($1.remaining) / Double(max(1, $1.target)) }
    }

    // MARK: - Scene

    private var journeySceneCard: some View {
        let t = theme
        let recent = user.recentActivity(JourneySceneModel.slotCount)
            .map { JourneySceneModel.Day(date: $0.date, read: $0.read) }
        let days = user.readingDaysThisYear
        let scene = JourneySceneModel.build(days: recent, readingDaysThisYear: days)
        let elapsed = Calendar.current.ordinality(of: .day, in: .year, for: Date()) ?? 1
        let fraction = elapsed > 0 ? min(1, max(0, Double(days) / Double(elapsed))) : 0
        let reduceMotion = JourneySceneModel.reduceMotionFrom(
            settingsValue: user.string("reduceMotion", ""),
            platformReduceMotion: reduceMotionSystem
        )
        return VStack(alignment: .leading, spacing: 0) {
            JourneySceneBanner(scene: scene, reduceMotion: reduceMotion)
            VStack(alignment: .leading, spacing: 12) {
                HStack {
                    SectionLabel(text: "The shore trail", theme: t)
                    Spacer()
                    Text("\(days) of \(elapsed) days this year")
                        .font(.system(size: 9.5, weight: .medium))
                        .foregroundColor(t.secondary)
                }
                Text(JourneySceneModel.hintText())
                    .font(.system(size: 10))
                    .foregroundColor(t.secondary)
                    .lineSpacing(2)
                    .fixedSize(horizontal: false, vertical: true)
                ProgressBar(value: fraction, theme: t)
                    .frame(height: 5)
                HStack(spacing: 8) {
                    journeyStat("\(user.streak)", "day streak")
                    journeyStat("\(rhythm.bestStreak)", "best streak")
                    journeyStat("\(user.readingDaysTotal)", "days read")
                }
                if let next = nextMark {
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
        }
        .background(RoundedRectangle(cornerRadius: 16, style: .continuous).fill(t.card))
        .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
        .overlay(
            RoundedRectangle(cornerRadius: 16, style: .continuous)
                .strokeBorder(t.accent.opacity(0.22), lineWidth: 0.7)
        )
    }

    private func journeyStat(_ value: String, _ label: String) -> some View {
        let t = theme
        return VStack(alignment: .leading, spacing: 2) {
            Text(value)
                .font(Typography.reading(size: 20, serif: true, weight: .semibold))
                .foregroundColor(t.ink)
            Text(label)
                .font(.system(size: 8.5))
                .foregroundColor(t.secondary)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }

    // MARK: - Marks

    private var marksShelf: some View {
        let t = theme
        let progress = app.milestoneProgress()
        return VStack(alignment: .leading, spacing: 14) {
            ForEach(MilestoneCategory.allCases, id: \.rawValue) { category in
                let items = progress.filter { $0.milestone.category == category }
                let earned = items.filter { $0.earned }.count
                VStack(alignment: .leading, spacing: 8) {
                    HStack {
                        SectionLabel(text: category.label, theme: t)
                        Spacer()
                        Text("\(earned) of \(items.count)")
                            .font(.system(size: 9.5))
                            .foregroundColor(t.secondary)
                    }
                    LazyVGrid(columns: [GridItem(.adaptive(minimum: 128), spacing: 8)], spacing: 8) {
                        ForEach(items) { item in
                            Button {
                                selectedMark = item
                            } label: {
                                markTile(item)
                            }
                            .buttonStyle(.plain)
                        }
                    }
                }
            }
        }
    }

    private func markTile(_ item: MilestoneProgress) -> some View {
        let t = theme
        let earned = item.earned
        return VStack(spacing: 6) {
            ZStack {
                Circle()
                    .fill(earned ? t.accent.opacity(0.14) : t.bg2)
                Circle()
                    .strokeBorder(earned ? t.accent.opacity(0.6) : t.border.opacity(0.8), lineWidth: 1)
                Text(String(item.milestone.title.prefix(1)).uppercased())
                    .font(Typography.reading(size: 15, serif: true, weight: .semibold))
                    .foregroundColor(earned ? t.accent : t.secondary.opacity(0.6))
            }
            .frame(width: 34, height: 34)
            Text(item.milestone.title)
                .font(.system(size: 10, weight: .medium))
                .foregroundColor(earned ? t.ink : t.secondary)
                .multilineTextAlignment(.center)
                .lineLimit(2)
                .fixedSize(horizontal: false, vertical: true)
            if earned {
                Text("Earned")
                    .font(.system(size: 8, weight: .semibold))
                    .foregroundColor(t.accent)
            } else {
                Text("\(item.current) / \(item.target)")
                    .font(.system(size: 8))
                    .foregroundColor(t.secondary.opacity(0.8))
            }
        }
        .frame(maxWidth: .infinity, minHeight: 108)
        .padding(.horizontal, 8)
        .padding(.vertical, 10)
        .background(
            RoundedRectangle(cornerRadius: 12)
                .fill(earned ? t.card : t.card.opacity(0.55))
                .overlay(
                    RoundedRectangle(cornerRadius: 12)
                        .strokeBorder(earned ? t.accent.opacity(0.35) : t.border.opacity(0.6), lineWidth: 0.6)
                )
        )
        .contentShape(Rectangle())
    }
}

struct MarkDetailSheet: View {
    let item: MilestoneProgress
    @EnvironmentObject var app: AppState
    @Environment(\.dismiss) private var dismiss
    @State private var shared = false

    private var t: Theme { app.theme }

    var body: some View {
        VStack(spacing: 14) {
            ZStack {
                Circle().fill(t.accent.opacity(item.earned ? 0.14 : 0.06))
                Circle().strokeBorder(item.earned ? t.accent.opacity(0.6) : t.border, lineWidth: 1.2)
                Text(String(item.milestone.title.prefix(1)).uppercased())
                    .font(Typography.reading(size: 32, serif: true, weight: .semibold))
                    .foregroundColor(item.earned ? t.accent : t.secondary)
            }
            .frame(width: 74, height: 74)
            Text(item.milestone.title)
                .font(Typography.reading(size: 22, serif: true, weight: .semibold))
                .foregroundColor(t.ink)
                .multilineTextAlignment(.center)
            Text(item.milestone.detail)
                .font(.system(size: 12.5))
                .foregroundColor(t.secondary)
                .multilineTextAlignment(.center)
                .lineSpacing(3)
                .fixedSize(horizontal: false, vertical: true)
            if item.earned {
                Text("Earned")
                    .font(.system(size: 10, weight: .semibold))
                    .foregroundColor(t.accent)
                Button {
                    shared = MarkCardShare.share(item.milestone)
                } label: {
                    Label(shared ? "Card opened" : "Save as card", systemImage: "square.and.arrow.up")
                }
                .buttonStyle(SoftButtonStyle(theme: t))
            } else {
                ProgressBar(value: item.fraction, theme: t)
                    .frame(height: 5)
                Text("\(item.current) of \(item.target) · \(item.remaining) to go")
                    .font(.system(size: 10.5))
                    .foregroundColor(t.secondary)
            }
            Button("Close") { dismiss() }
                .buttonStyle(SoftButtonStyle(theme: t))
                .padding(.top, 4)
        }
        .padding(26)
        .frame(width: 320)
        .background(t.bg)
    }
}

/// A small shareable card for an earned mark, matching the verse card style.
struct MarkCardView: View {
    let milestone: Milestone
    let date: Date

    private let palettes: [(top: Color, bottom: Color, ink: Color, muted: Color, accent: Color)] = [
        (Color(hex: "F4EFE5"), Color(hex: "E7DCC7"), Color(hex: "241F18"), Color(hex: "6F6353"), Color(hex: "8A6A3B")),
        (Color(hex: "1F2531"), Color(hex: "0E1015"), Color(hex: "F3EEE4"), Color(hex: "B7AE9E"), Color(hex: "D2B47F")),
    ]

    var body: some View {
        let p = palettes[0]
        VStack(alignment: .leading, spacing: 0) {
            Rectangle()
                .fill(p.accent)
                .frame(width: 32, height: 1.5)
                .padding(.bottom, 26)
            Spacer(minLength: 8)
            Text("A MARK ALONG THE WAY")
                .font(.system(size: 11, weight: .medium))
                .tracking(2.0)
                .foregroundColor(p.muted)
            Text(milestone.title)
                .font(Typography.reading(size: 42, serif: true, weight: .semibold))
                .foregroundColor(p.ink)
                .padding(.top, 14)
                .fixedSize(horizontal: false, vertical: true)
            Text(milestone.detail)
                .font(Typography.reading(size: 21, serif: true))
                .foregroundColor(p.muted)
                .lineSpacing(6)
                .padding(.top, 14)
                .fixedSize(horizontal: false, vertical: true)
            Spacer(minLength: 12)
            Text(date.formatted(.dateTime.month(.wide).day().year()))
                .font(.system(size: 14))
                .foregroundColor(p.accent)
            Text("EMMAUS")
                .font(.system(size: 11, weight: .medium))
                .tracking(2.2)
                .foregroundColor(p.muted)
                .padding(.top, 22)
        }
        .padding(55)
        .frame(width: 600, height: 750, alignment: .leading)
        .background(
            LinearGradient(colors: [p.top, p.bottom], startPoint: .topLeading, endPoint: .bottomTrailing)
        )
    }
}

@MainActor
enum MarkCardShare {
    @MainActor
    static func image(_ milestone: Milestone, date: Date = Date()) -> NSImage? {
        let renderer = ImageRenderer(content: MarkCardView(milestone: milestone, date: date))
        renderer.scale = 2
        return renderer.nsImage
    }

    @MainActor
    static func share(_ milestone: Milestone) -> Bool {
        guard let image = image(milestone) else { return false }
        let name = milestone.title
            .replacingOccurrences(of: ":", with: "-")
            .replacingOccurrences(of: "/", with: "-")
        let url = FileManager.default.temporaryDirectory
            .appendingPathComponent("Emmaus Mark \(name).png")
        guard let tiff = image.tiffRepresentation,
              let rep = NSBitmapImageRep(data: tiff),
              let png = rep.representation(using: .png, properties: [:]) else { return false }
        do { try png.write(to: url) } catch { return false }
        guard let view = NSApp.keyWindow?.contentView else { return false }
        NSSharingServicePicker(items: [url]).show(relativeTo: .zero, of: view, preferredEdge: .minY)
        return true
    }
}
