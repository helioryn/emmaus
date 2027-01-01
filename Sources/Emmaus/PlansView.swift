import SwiftUI
import AppKit

struct PlansView: View {
    @EnvironmentObject var app: AppState
    @EnvironmentObject var user: UserStore

    @State private var plans: [ReadingPlan] = []
    @State private var selectedID = "bible-year"
    @State private var selectedDay = 1
    @State private var showBuilder = false

    private var selectedPlan: ReadingPlan? { plans.first { $0.id == selectedID } }

    var body: some View {
        let t = app.theme
        VStack(spacing: 0) {
            SectionHeaderBar(title: "Reading Plans", subtitle: "A path through Scripture, with your progress kept on this Mac.", theme: t)
            HStack(spacing: 0) {
                planList
                    .frame(width: 292)
                Rectangle().fill(t.border.opacity(0.6)).frame(width: 1)
                detail
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
            }
        }
        .background(t.bg)
        .sheet(isPresented: $showBuilder) {
            PlanBuilderView { scope, days in
                user.setSetting("customPlan.scope", scope)
                user.setSetting("customPlan.days", days)
                user.clearPlanProgress("custom")
                plans = allPlans()
                selectedID = "custom"
                selectedDay = 1
            }
            .environmentObject(app)
        }
        .onAppear {
            plans = allPlans()
            if let p = selectedPlan {
                selectedDay = nextDay(in: p)
            }
        }
    }

    /// Schedule and thematic plans, plus one the reader shaped themselves.
    private func allPlans() -> [ReadingPlan] {
        var list = PlanLibrary.definitions.map { PlanLibrary.plan(for: $0, books: app.bible.books) }
        if let custom = customDefinition() {
            list.insert(PlanLibrary.plan(for: custom, books: app.bible.books), at: 0)
        }
        return list
    }

    private func customDefinition() -> PlanLibrary.Definition? {
        let scope = user.string("customPlan.scope")
        let days = user.int("customPlan.days")
        guard !scope.isEmpty, days > 0,
              let range = PlanBuilderView.scopes.first(where: { $0.id == scope })?.range else { return nil }
        return PlanLibrary.Definition(id: "custom", name: "Your plan",
                                      subtitle: "\(rangeName(scope)) in \(days) days",
                                      days: days, bookRange: range)
    }

    private func rangeName(_ scope: String) -> String {
        PlanBuilderView.scopes.first { $0.id == scope }?.name ?? "Scripture"
    }

    private var planList: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 12) {
                planListHeading
                buildPlanButton
                ForEach(plans) { plan in
                    planRow(plan)
                }
            }
            .padding(14)
        }
    }

    private var planListHeading: some View {
        let t = app.theme
        return HStack {
            Text("YOUR PLANS")
                .font(.system(size: 9, weight: .semibold))
                .tracking(1.1)
                .foregroundColor(t.secondary)
            Spacer()
            Text("\(plans.count)")
                .font(.system(size: 9, weight: .medium))
                .foregroundColor(t.secondary)
        }
        .padding(.horizontal, 3)
    }

    private var buildPlanButton: some View {
        let t = app.theme
        return Button { showBuilder = true } label: {
            HStack(spacing: 11) {
                Image(systemName: "plus")
                    .font(.system(size: 12, weight: .semibold))
                    .foregroundColor(t.card)
                    .frame(width: 32, height: 32)
                    .background(Circle().fill(t.accent))
                VStack(alignment: .leading, spacing: 2) {
                    Text("Build a plan")
                        .font(.system(size: 11.5, weight: .semibold))
                        .foregroundColor(t.ink)
                    Text("Choose your pace")
                        .font(.system(size: 9.5))
                        .foregroundColor(t.secondary)
                }
                Spacer(minLength: 0)
                Image(systemName: "chevron.right")
                    .font(.system(size: 9, weight: .semibold))
                    .foregroundColor(t.secondary.opacity(0.75))
            }
            .padding(11)
            .background(RoundedRectangle(cornerRadius: 12).fill(t.accent.opacity(0.08)))
            .overlay(RoundedRectangle(cornerRadius: 12).strokeBorder(t.accent.opacity(0.24), lineWidth: 0.8))
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }

    private func planRow(_ plan: ReadingPlan) -> some View {
        let t = app.theme
        let active = plan.id == selectedID
        let amount = progress(plan)
        return Button {
            selectedID = plan.id
            selectedDay = nextDay(in: plan)
        } label: {
            HStack(alignment: .top, spacing: 10) {
                Image(systemName: planSymbol(plan))
                    .font(.system(size: 13, weight: .medium))
                    .foregroundColor(active ? t.accent : t.secondary)
                    .frame(width: 32, height: 32)
                    .background(Circle().fill(active ? t.accent.opacity(0.13) : t.bg2))
                VStack(alignment: .leading, spacing: 7) {
                    HStack(alignment: .top, spacing: 5) {
                        VStack(alignment: .leading, spacing: 2) {
                            Text(plan.name)
                                .font(.system(size: 11.5, weight: .semibold))
                                .foregroundColor(active ? t.accent : t.ink)
                                .lineLimit(2)
                            Text(plan.subtitle)
                                .font(.system(size: 9))
                                .foregroundColor(t.secondary)
                                .multilineTextAlignment(.leading)
                                .lineLimit(2)
                        }
                        Spacer()
                        Text("\(Int(amount * 100))%")
                            .font(.system(size: 9, weight: .semibold))
                            .foregroundColor(active ? t.accent : t.secondary)
                    }
                    ProgressView(value: amount).tint(t.accent)
                    Text("\(completedCount(plan)) of \(plan.days.count) days")
                        .font(.system(size: 8.5))
                        .foregroundColor(t.secondary)
                }
            }
            .padding(11)
            .background(RoundedRectangle(cornerRadius: 12).fill(active ? t.selection : t.card))
            .overlay(RoundedRectangle(cornerRadius: 12).strokeBorder(active ? t.accent.opacity(0.48) : t.border.opacity(0.55), lineWidth: active ? 1 : 0.7))
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }

    @ViewBuilder
    private var detail: some View {
        let t = app.theme
        if let plan = selectedPlan {
            ScrollView {
                VStack(alignment: .leading, spacing: 20) {
                    overviewCard(plan)
                    dayCard(plan: plan)
                    planMapHeading(theme: t)
                    planDayGrid(plan)
                    Spacer(minLength: 20)
                }
                .padding(26)
                .frame(maxWidth: 780, alignment: .leading)
                .frame(maxWidth: .infinity)
            }
        } else {
            EmptyState(icon: "calendar", title: "Choose a plan", message: "Pick a reading plan to begin.", theme: t)
        }
    }

    private func planMapHeading(theme t: Theme) -> some View {
        HStack(alignment: .firstTextBaseline) {
            Text("Plan map")
                .font(Typography.reading(size: 19, serif: true, weight: .semibold))
                .foregroundColor(t.ink)
            Spacer()
            Text("Select a day to preview")
                .font(.system(size: 9.5))
                .foregroundColor(t.secondary)
        }
    }

    private func planDayGrid(_ plan: ReadingPlan) -> some View {
        LazyVGrid(columns: [GridItem(.adaptive(minimum: 48, maximum: 58), spacing: 8)], spacing: 8) {
            ForEach(plan.days) { day in
                planDayButton(day, plan: plan)
            }
        }
    }

    private func planDayButton(_ day: PlanDay, plan: ReadingPlan) -> some View {
        let t = app.theme
        let complete = user.isPlanDayComplete(plan.id, day.day)
        let active = selectedDay == day.day
        let symbol = complete ? "checkmark.circle.fill" : (active ? "circle.inset.filled" : "circle")
        return Button { selectedDay = day.day } label: {
            VStack(spacing: 4) {
                Image(systemName: symbol).font(.system(size: 13, weight: .medium))
                Text("\(day.day)").font(.system(size: 9, weight: active ? .bold : .medium))
            }
            .foregroundColor((complete || active) ? t.accent : t.secondary)
            .frame(maxWidth: .infinity)
            .frame(height: 48)
            .background(RoundedRectangle(cornerRadius: 10).fill(active ? t.selection : t.card))
            .overlay(RoundedRectangle(cornerRadius: 10).strokeBorder(active ? t.accent.opacity(0.45) : t.border.opacity(0.55), lineWidth: 0.7))
        }
        .buttonStyle(.plain)
    }

    private func overviewCard(_ plan: ReadingPlan) -> some View {
        let t = app.theme
        let done = completedCount(plan)
        let remaining = max(0, plan.days.count - done)
        let ratio = progress(plan)
        return VStack(alignment: .leading, spacing: 15) {
            HStack(alignment: .top, spacing: 13) {
                Image(systemName: planSymbol(plan))
                    .font(.system(size: 19, weight: .medium))
                    .foregroundColor(t.accent)
                    .frame(width: 48, height: 48)
                    .background(RoundedRectangle(cornerRadius: 15).fill(t.accent.opacity(0.12)))
                VStack(alignment: .leading, spacing: 4) {
                    Text(plan.name)
                        .font(Typography.reading(size: 25, serif: true, weight: .semibold))
                        .foregroundColor(t.ink)
                    Text(plan.subtitle)
                        .font(.system(size: 11))
                        .foregroundColor(t.secondary)
                }
                Spacer(minLength: 8)
                ProgressRing(progress: ratio, theme: t, size: 48, lineWidth: 4)
            }
            HStack(spacing: 8) {
                statPill("\(plan.days.count) days", icon: "calendar", theme: t)
                statPill("\(done) completed", icon: "checkmark.circle", theme: t)
                statPill("\(remaining) left", icon: "flag", theme: t)
            }
            ProgressView(value: ratio)
                .tint(t.accent)
                .scaleEffect(x: 1, y: 1.5, anchor: .center)
            HStack {
                Text("\(Int(ratio * 100))% complete")
                Spacer()
                Text(remaining == 0 ? "Plan complete" : "Next up · Day \(nextDay(in: plan))")
            }
            .font(.system(size: 9.5, weight: .medium))
            .foregroundColor(t.secondary)
        }
        .padding(19)
        .background(RoundedRectangle(cornerRadius: 16).fill(t.card))
        .overlay(RoundedRectangle(cornerRadius: 16).strokeBorder(t.border.opacity(0.7), lineWidth: 0.8))
    }

    private func statPill(_ title: String, icon: String, theme: Theme) -> some View {
        HStack(spacing: 5) {
            Image(systemName: icon)
                .font(.system(size: 8.5, weight: .semibold))
            Text(title)
                .font(.system(size: 8.5, weight: .medium))
                .lineLimit(1)
        }
        .foregroundColor(theme.secondary)
        .padding(.horizontal, 8)
        .padding(.vertical, 6)
        .background(Capsule().fill(theme.bg2))
    }

    private func dayCard(plan: ReadingPlan) -> some View {
        let t = app.theme
        let day = plan.days.first(where: { $0.day == selectedDay })
        let complete = day.map { user.isPlanDayComplete(plan.id, $0.day) } ?? false
        return VStack(alignment: .leading, spacing: 13) {
            HStack(alignment: .top, spacing: 12) {
                Text(String(format: "%02d", selectedDay))
                    .font(Typography.reading(size: 22, serif: true, weight: .semibold))
                    .foregroundColor(t.accent)
                    .frame(width: 48, height: 48)
                    .background(RoundedRectangle(cornerRadius: 14).fill(t.accent.opacity(0.1)))
                VStack(alignment: .leading, spacing: 4) {
                    Text("DAY \(selectedDay)")
                        .font(.system(size: 8.5, weight: .semibold))
                        .tracking(1.1)
                        .foregroundColor(t.accent)
                    Text(day?.label ?? "No reading")
                        .font(Typography.reading(size: 17, serif: true, weight: .medium))
                        .foregroundColor(t.ink)
                        .fixedSize(horizontal: false, vertical: true)
                }
                Spacer(minLength: 4)
                if let day {
                    Button {
                        user.setPlanDayComplete(plan.id, day.day, complete: !complete)
                        app.syncReminders()
                    } label: {
                        Label(complete ? "Done" : "Mark done", systemImage: complete ? "checkmark.circle.fill" : "circle")
                    }
                    .buttonStyle(SoftButtonStyle(theme: t))
                }
            }
            if let day, !day.focus.isEmpty {
                Text(day.focus)
                    .font(.system(size: 11, weight: .semibold))
                    .foregroundColor(t.accent)
                Text(day.prompt)
                    .font(.system(size: 10.5))
                    .foregroundColor(t.secondary)
                    .fixedSize(horizontal: false, vertical: true)
            }
            if let day, !day.readings.isEmpty {
                FlowLayout(spacing: 6, lineSpacing: 6) {
                    ForEach(Array(day.readings.enumerated()), id: \.offset) { _, loc in
                        Button {
                            app.open(loc)
                        } label: {
                            Text(ReferenceParser.label(book: loc.book, chapter: loc.chapter))
                                .font(.system(size: 10.5, weight: .medium))
                                .foregroundColor(t.accent)
                                .padding(.horizontal, 8)
                                .padding(.vertical, 4)
                                .background(Capsule().fill(t.accent.opacity(0.09)))
                        }
                        .buttonStyle(.plain)
                    }
                }
                Button {
                    if let first = day.readings.first { app.open(first) }
                } label: {
                    Label("Open this reading", systemImage: "book")
                }
                .buttonStyle(PrimaryButtonStyle(theme: t))
            }
        }
        .padding(17)
        .background(RoundedRectangle(cornerRadius: 16).fill(t.card))
        .overlay(RoundedRectangle(cornerRadius: 16).strokeBorder(t.border.opacity(0.7), lineWidth: 0.8))
    }

    private func planSymbol(_ plan: ReadingPlan) -> String {
        switch plan.id {
        case "bible-year": return "book.closed"
        case "nt-90": return "sun.max"
        case "gospels-60": return "cross"
        case "psalms-proverbs-31": return "music.note"
        case "paul-30": return "point.3.connected.trianglepath.dotted"
        case "wisdom-30": return "sparkles"
        case "theme-anxiety": return "wind"
        case "theme-forgiveness": return "heart"
        case "theme-money": return "creditcard"
        case "theme-marriage-family": return "house"
        case "theme-work": return "hammer"
        case "theme-grief": return "sun.horizon"
        case "theme-prayer": return "hands.sparkles"
        case "theme-following-jesus": return "figure.walk"
        case "custom": return "slider.horizontal.3"
        default: return "bookmark"
        }
    }

    private func completedCount(_ plan: ReadingPlan) -> Int {
        plan.days.filter { user.isPlanDayComplete(plan.id, $0.day) }.count
    }

    private func progress(_ plan: ReadingPlan) -> Double {
        guard !plan.days.isEmpty else { return 0 }
        return Double(completedCount(plan)) / Double(plan.days.count)
    }

    private func nextDay(in plan: ReadingPlan) -> Int {
        plan.days.first(where: { !user.isPlanDayComplete(plan.id, $0.day) })?.day ?? plan.days.count
    }
}

struct ProgressRing: View {
    var progress: Double
    var theme: Theme
    var size: CGFloat = 36
    var lineWidth: CGFloat = 4

    var body: some View {
        ZStack {
            Circle().strokeBorder(theme.border.opacity(0.6), lineWidth: lineWidth)
            Circle()
                .trim(from: 0, to: max(0.001, min(1, progress)))
                .stroke(theme.accent, style: StrokeStyle(lineWidth: lineWidth, lineCap: .round))
                .rotationEffect(.degrees(-90))
            Text("\(Int(progress * 100))")
                .font(.system(size: size * 0.26, weight: .semibold))
                .foregroundColor(theme.secondary)
        }
        .frame(width: size, height: size)
    }
}

/// Scope and pace for a plan the reader shapes themselves.
struct PlanBuilderView: View {
    @EnvironmentObject var app: AppState
    @Environment(\.dismiss) private var dismiss

    static let scopes: [(id: String, name: String, range: ClosedRange<Int>)] = [
        ("bible", "The whole Bible", 1...66),
        ("nt", "The New Testament", 40...66),
        ("ot", "The Old Testament", 1...39),
        ("gospels", "The four Gospels", 40...43),
        ("psalms", "Psalms & Proverbs", 19...20),
        ("paul", "Paul's letters", 45...57),
        ("wisdom", "Wisdom literature", 18...22),
    ]

    @State private var scope = "bible"
    @State private var days = 90
    let onCreate: (String, Int) -> Void

    private var chapterCount: Int {
        guard let range = Self.scopes.first(where: { $0.id == scope })?.range else { return 0 }
        return app.bible.books.filter { range.contains($0.id) }
            .reduce(0) { $0 + max(1, $1.chapters) }
    }

    var body: some View {
        let t = app.theme
        VStack(alignment: .leading, spacing: 16) {
            Text("Build a plan")
                .font(Typography.reading(size: 24, serif: true, weight: .semibold))
                .foregroundColor(t.ink)
            Text("Choose what to read and how many days to take. Progress is kept on this Mac.")
                .font(.system(size: 11.5))
                .foregroundColor(t.secondary)

            Picker("Scope", selection: $scope) {
                ForEach(Self.scopes, id: \.id) { item in
                    Text(item.name).tag(item.id)
                }
            }
            .pickerStyle(.menu)

            HStack {
                Text("Days")
                    .font(.system(size: 11.5))
                    .foregroundColor(t.secondary)
                Stepper(value: $days, in: 7...730, step: 1) {
                    Text("\(days)")
                        .font(Typography.reading(size: 15, serif: true, weight: .medium))
                        .foregroundColor(t.ink)
                }
            }

            Text("\(chapterCount) chapters · about \(max(1, chapterCount / max(1, days))) per day")
                .font(.system(size: 10.5))
                .foregroundColor(t.secondary)

            HStack {
                Spacer()
                Button("Cancel") { dismiss() }
                    .buttonStyle(.plain)
                    .foregroundColor(t.secondary)
                Button("Create plan") {
                    onCreate(scope, days)
                    dismiss()
                }
                .buttonStyle(PrimaryButtonStyle(theme: t))
            }
        }
        .padding(24)
        .frame(width: 420)
        .background(t.bg)
    }
}
