import SwiftUI

struct JourneyScreen: View {
    @EnvironmentObject var app: IOSAppModel
    @EnvironmentObject var user: UserStore
    @Environment(\.accessibilityReduceMotion) private var reduceMotionSystem

    @State private var selectedMark: MilestoneProgress?
    @State private var showBackfillNotice = false

    private var theme: Theme { app.theme }

    var body: some View {
        let t = theme
        VStack(spacing: 0) {
            ScreenHeader(
                title: "Journey",
                subtitle: "Your rhythm, the shore trail, and the marks along the way.",
                theme: t
            )
            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    journeySceneCard

                    if showBackfillNotice && user.backfillCount > 0 {
                        let noun = user.backfillCount == 1 ? "mark" : "marks"
                        HStack(spacing: 8) {
                            Image(systemName: "sparkles")
                                .font(.system(size: 11))
                                .foregroundColor(t.accent)
                            Text("Quietly added: \(user.backfillCount) \(noun) you had already earned from your earlier reading.")
                                .font(.system(size: 11.5))
                                .foregroundColor(t.secondary)
                        }
                        .padding(.horizontal, 13)
                        .padding(.vertical, 10)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .background(RoundedRectangle(cornerRadius: 10).fill(t.accent.opacity(0.08)))
                    }

                    marksShelf
                }
                .padding(.horizontal, 18)
                .padding(.vertical, 14)
                .frame(maxWidth: .infinity)
            }
        }
        .background(t.bg.ignoresSafeArea())
        .onAppear {
            if user.backfillCount > 0 && !user.bool("milestonesBackfillSeen") {
                showBackfillNotice = true
                user.setSetting("milestonesBackfillSeen", "1")
            }
        }
        .sheet(item: $selectedMark) { item in
            IOSMarkDetailSheet(item: item)
        }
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
                        .font(.system(size: 10.5, weight: .medium))
                        .foregroundColor(t.secondary)
                }
                Text(JourneySceneModel.hintText())
                    .font(.system(size: 11))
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
                            .font(.system(size: 9, weight: .semibold))
                            .tracking(0.8)
                            .foregroundColor(t.accent)
                        Text("\(next.milestone.title) · \(next.remaining) to go")
                            .font(.system(size: 11.5))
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
                .font(Typography.reading(size: 21, serif: true, weight: .semibold))
                .foregroundColor(t.ink)
            Text(label)
                .font(.system(size: 9.5))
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
                            .font(.system(size: 10.5))
                            .foregroundColor(t.secondary)
                    }
                    LazyVGrid(columns: [GridItem(.adaptive(minimum: 100), spacing: 8)], spacing: 8) {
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
                Circle().fill(earned ? t.accent.opacity(0.14) : t.bg2)
                Circle().strokeBorder(earned ? t.accent.opacity(0.6) : t.border.opacity(0.8), lineWidth: 1)
                Text(String(item.milestone.title.prefix(1)).uppercased())
                    .font(Typography.reading(size: 15, serif: true, weight: .semibold))
                    .foregroundColor(earned ? t.accent : t.secondary.opacity(0.6))
            }
            .frame(width: 34, height: 34)
            Text(item.milestone.title)
                .font(.system(size: 10.5, weight: .medium))
                .foregroundColor(earned ? t.ink : t.secondary)
                .multilineTextAlignment(.center)
                .lineLimit(2)
                .fixedSize(horizontal: false, vertical: true)
            if earned {
                Text("Earned")
                    .font(.system(size: 9, weight: .semibold))
                    .foregroundColor(t.accent)
            } else {
                Text("\(item.current) / \(item.target)")
                    .font(.system(size: 9))
                    .foregroundColor(t.secondary.opacity(0.8))
            }
        }
        .frame(maxWidth: .infinity, minHeight: 104)
        .padding(.horizontal, 6)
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

struct IOSMarkDetailSheet: View {
    let item: MilestoneProgress
    @EnvironmentObject var app: IOSAppModel
    @Environment(\.dismiss) private var dismiss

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
                .font(.system(size: 13))
                .foregroundColor(t.secondary)
                .multilineTextAlignment(.center)
                .lineSpacing(3)
                .fixedSize(horizontal: false, vertical: true)
            if item.earned {
                Text("Earned")
                    .font(.system(size: 11, weight: .semibold))
                    .foregroundColor(t.accent)
            } else {
                ProgressBar(value: item.fraction, theme: t)
                    .frame(height: 5)
                Text("\(item.current) of \(item.target) · \(item.remaining) to go")
                    .font(.system(size: 11.5))
                    .foregroundColor(t.secondary)
            }
            Button("Close") { dismiss() }
                .buttonStyle(SoftButtonStyle(theme: t))
                .padding(.top, 4)
        }
        .padding(26)
        .frame(maxWidth: 340)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(t.bg.ignoresSafeArea())
        .presentationDetents([.medium])
        .presentationDragIndicator(.visible)
        .preferredColorScheme(t.isDark ? .dark : .light)
    }
}
