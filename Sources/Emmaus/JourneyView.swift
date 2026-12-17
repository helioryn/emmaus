import SwiftUI

struct JourneyView: View {
    @EnvironmentObject var app: AppState
    @EnvironmentObject var user: UserStore

    @State private var viewMode: String = "road"
    @State private var selectedMark: MilestoneProgress?
    @State private var showBackfillNotice = false

    private var theme: Theme { app.theme }

    var body: some View {
        let t = theme
        VStack(spacing: 0) {
            SectionHeaderBar(
                title: "Journey",
                subtitle: "Your rhythm, your garden, and the marks along the way.",
                theme: t
            )
            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    Picker("", selection: $viewMode) {
                        Text("Road").tag("road")
                        Text("Garden").tag("garden")
                    }
                    .pickerStyle(.segmented)
                    .labelsHidden()
                    .frame(width: 200)

                    if viewMode == "road" {
                        roadCard
                    } else {
                        gardenCard
                    }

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
            viewMode = user.string("journeyView", "road") == "garden" ? "garden" : "road"
            if user.backfillCount > 0 && !user.bool("milestonesBackfillSeen") {
                showBackfillNotice = true
                user.setSetting("milestonesBackfillSeen", "1")
            }
        }
        .onChange(of: viewMode) { _, newValue in
            user.setSetting("journeyView", newValue)
        }
        .sheet(item: $selectedMark) { item in
            MarkDetailSheet(item: item)
                .environmentObject(app)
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

    // MARK: - Road

    private var roadCard: some View {
        let t = theme
        let recent = user.recentActivity(14)
        let elapsed = Calendar.current.ordinality(of: .day, in: .year, for: Date()) ?? 1
        let days = user.readingDaysThisYear
        let fraction = elapsed > 0 ? Double(days) / Double(elapsed) : 0
        return VStack(alignment: .leading, spacing: 14) {
            HStack {
                SectionLabel(text: "The Road", theme: t)
                Spacer()
                Text("\(days) of \(elapsed) days this year")
                    .font(.system(size: 9.5, weight: .medium))
                    .foregroundColor(t.secondary)
            }
            ZStack {
                // A gentle lit path behind the lanterns.
                GeometryReader { geo in
                    Path { path in
                        let step = geo.size.width / CGFloat(max(1, recent.count - 1))
                        for (index, _) in recent.enumerated() {
                            let x = CGFloat(index) * step
                            let wave = index == 0 ? 0 : (index % 2 == 0 ? 1 : -1) * geo.size.height * 0.09
                            let y = geo.size.height * 0.56 + wave
                            if index == 0 { path.move(to: CGPoint(x: x, y: y)) }
                            else { path.addLine(to: CGPoint(x: x, y: y)) }
                        }
                    }
                    .stroke(t.border.opacity(0.8), style: StrokeStyle(lineWidth: 1.3, lineCap: .round))
                }
                .frame(height: 56)
                HStack(spacing: 0) {
                    ForEach(Array(recent.enumerated()), id: \.offset) { index, day in
                        VStack(spacing: 3) {
                            Circle()
                                .fill(day.read ? t.accent : t.card)
                                .frame(width: day.read ? 10 : 6, height: day.read ? 10 : 6)
                                .overlay(
                                    Circle().strokeBorder(day.read ? Color.clear : t.border, lineWidth: 1)
                                )
                                .shadow(color: day.read ? t.accent.opacity(0.45) : .clear, radius: 5)
                            Rectangle()
                                .fill(day.read ? t.accent.opacity(0.25) : t.border.opacity(0.35))
                                .frame(width: 1, height: 7)
                        }
                        .frame(maxWidth: .infinity)
                        .offset(y: index == 0 ? 0 : (index % 2 == 0 ? 5 : -5))
                        .accessibilityElement()
                        .accessibilityLabel("\(day.date.formatted(.dateTime.month().day())): \(day.read ? "read" : "no reading")")
                    }
                }
            }
            .frame(height: 64)
            HStack {
                Text("14 days")
                    .font(.system(size: 9))
                    .foregroundColor(t.secondary.opacity(0.7))
                Spacer()
                Text("Each lantern is a day you opened the Word.")
                    .font(.system(size: 9))
                    .foregroundColor(t.secondary.opacity(0.75))
            }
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
        .background(RoundedRectangle(cornerRadius: 16).fill(t.card))
        .overlay(RoundedRectangle(cornerRadius: 16).strokeBorder(t.accent.opacity(0.22), lineWidth: 0.7))
    }

    // MARK: - Garden

    private var gardenCard: some View {
        let t = theme
        let days = user.readingDaysThisYear
        let shown = min(days, 60)
        return VStack(alignment: .leading, spacing: 10) {
            HStack {
                SectionLabel(text: "The Garden", theme: t)
                Spacer()
                Text("\(days) days this year")
                    .font(.system(size: 9.5, weight: .medium))
                    .foregroundColor(t.secondary)
            }
            Text(days == 0
                 ? "Open a chapter and the first sprout appears."
                 : "Every day you read plants something. Nothing ever wilts.")
                .font(.system(size: 11))
                .foregroundColor(t.secondary)
            Canvas { context, size in
                let baseY = size.height * 0.86
                if shown == 0 {
                    var line = Path()
                    line.move(to: CGPoint(x: size.width * 0.08, y: baseY))
                    line.addLine(to: CGPoint(x: size.width * 0.92, y: baseY))
                    context.stroke(line, with: .color(t.border.opacity(0.7)), lineWidth: 1.4)
                    return
                }
                let cols = 12
                let rows = max(1, (shown + cols - 1) / cols)
                let rowGap = size.height * 0.62 / CGFloat(rows)
                let colGap = size.width * 0.84 / CGFloat(cols - 1)
                for i in 0..<shown {
                    let row = i / cols
                    let col = i % cols
                    var x = size.width * 0.08 + CGFloat(col) * colGap
                    if row % 2 == 1 { x += colGap * 0.35 }
                    if x > size.width * 0.95 { continue }
                    let y = baseY - CGFloat(row) * rowGap
                    let height = 28 + CGFloat(i % 3) * 5
                    let sway = CGFloat((i * 37) % 11 - 5) * 0.9
                    var stem = Path()
                    stem.move(to: CGPoint(x: x, y: y))
                    stem.addLine(to: CGPoint(x: x + sway, y: y - height))
                    context.stroke(stem, with: .color(t.accent.opacity(0.58)), lineWidth: 2.1)
                    let leftLeaf = CGRect(x: x - 12, y: y - height * 0.70, width: 13, height: 6.4)
                    context.fill(Path(ellipseIn: leftLeaf), with: .color(t.accent.opacity(0.62)))
                    let rightLeaf = CGRect(x: x + sway - 1, y: y - height * 0.88, width: 13, height: 6.4)
                    context.fill(Path(ellipseIn: rightLeaf), with: .color(t.accent.opacity(0.46)))
                    if i % 5 == 0 {
                        let bloom = CGRect(x: x + sway - 3.2, y: y - height - 6.4, width: 6.4, height: 6.4)
                        context.fill(Path(ellipseIn: bloom), with: .color(t.highlight.opacity(0.95)))
                    }
                }
            }
            .frame(height: 170)
            if days > shown {
                Text("+ \(days - shown) more days growing this year")
                    .font(.system(size: 9.5))
                    .foregroundColor(t.secondary)
            }
            HStack(spacing: 8) {
                journeyStat("\(user.streak)", "day streak")
                journeyStat("\(user.readingDaysTotal)", "days read")
                journeyStat("\(user.chaptersRead)", "chapters")
            }
        }
        .padding(18)
        .background(RoundedRectangle(cornerRadius: 16).fill(t.card))
        .overlay(RoundedRectangle(cornerRadius: 16).strokeBorder(t.accent.opacity(0.22), lineWidth: 0.7))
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
