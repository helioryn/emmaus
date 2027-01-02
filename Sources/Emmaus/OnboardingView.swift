import SwiftUI

/// What the reader is for. Chosen once in onboarding; it only sets defaults.
enum StudyRole: String, CaseIterable, Identifiable {
    case reading, study, teach
    var id: String { rawValue }
    var title: String {
        switch self {
        case .reading: return "Reading"
        case .study: return "Studying"
        case .teach: return "Teaching"
        }
    }
    var detail: String {
        switch self {
        case .reading: return "Plain text. Tap a verse when you want to look something up."
        case .study: return "Word study marks on the text, and the study panel one tap away."
        case .teach: return "Everything in Studying, with teaching tools as they arrive."
        }
    }
}

struct OnboardingView: View {
    @EnvironmentObject var app: AppState
    @EnvironmentObject var user: UserStore

    /// SELAH_SNAPSHOT_ONBOARDING_STEP lets the snapshot tool open a given step.
    @State private var step = Int(ProcessInfo.processInfo.environment["SELAH_SNAPSHOT_ONBOARDING_STEP"] ?? "") ?? 0
    @State private var role: StudyRole?
    private let lastStep = 6

    private var languageSuggestion: (Translation, RemotePack)? {
        let locale = Locale.current
        let language = locale.language.languageCode?.identifier.lowercased() ?? ""
        guard !language.isEmpty, language != "en" else { return nil }
        let matches = app.bible.translations.filter { $0.langCode.lowercased() == language }
        guard !matches.isEmpty else { return nil }
        let selected: Translation
        if language == "zh" {
            let script = locale.language.script?.identifier.lowercased()
            let traditional = ["tw", "hk", "mo"].contains(locale.region?.identifier.lowercased() ?? "") || script == "hant"
            let preferredCode = traditional ? "CUVT" : "CUVS"
            selected = matches.first(where: { $0.code == preferredCode }) ?? matches[0]
        } else {
            selected = matches[0]
        }
        guard !app.bible.isInstalled(selected.code),
              let pack = app.packCatalog.first(where: { $0.code == selected.code }) else { return nil }
        return (selected, pack)
    }

    var body: some View {
        let t = app.theme
        VStack(spacing: 0) {
            HStack(alignment: .firstTextBaseline) {
                Text("Emmaus")
                    .font(Typography.reading(size: 20, serif: true, weight: .semibold))
                    .foregroundColor(t.ink)
                Spacer()
                Text("\(step + 1) / \(lastStep + 1)")
                    .font(.system(size: 10))
                    .foregroundColor(t.secondary)
                if role != nil {
                    Button("Skip") { finish() }
                        .buttonStyle(.plain)
                        .font(.system(size: 11))
                        .foregroundColor(t.secondary)
                        .padding(.leading, 8)
                }
            }
            .padding(.horizontal, 26)
            .padding(.top, 18)

            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    switch step {
                    case 0: welcome(t)
                    case 1: roleStep(t)
                    case 2: appearance(t)
                    case 3: library(t)
                    case 4: reminders(t)
                    case 5: plan(t)
                    default: done(t)
                    }
                }
                .padding(.horizontal, 26)
                .padding(.top, 16)
                .padding(.bottom, 10)
                .frame(maxWidth: .infinity, alignment: .leading)
            }

            HStack(spacing: 10) {
                if step > 0 {
                    Button("Back") { step -= 1 }
                        .buttonStyle(SoftButtonStyle(theme: t))
                }
                Spacer()
                Button(step == lastStep ? "Start reading" : "Continue") {
                    if step == lastStep { finish() } else { step += 1 }
                }
                .buttonStyle(PrimaryButtonStyle(theme: t))
                .disabled(step == 1 && role == nil)
            }
            .padding(.horizontal, 26)
            .padding(.vertical, 18)
        }
        .frame(width: 760, height: 620)
        .background(t.bg)
        .onAppear { app.loadPackCatalog() }
    }

    private func finish() {
        user.setSetting("onboarded", true)
        app.showOnboarding = false
        app.section = .home
    }

    private func heading(_ title: String, _ body: String, _ t: Theme) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(title)
                .font(Typography.reading(size: 30, serif: true, weight: .semibold))
                .foregroundColor(t.ink)
            Text(body)
                .font(.system(size: 12.5))
                .foregroundColor(t.secondary)
                .fixedSize(horizontal: false, vertical: true)
        }
        .padding(.top, 8)
        .padding(.bottom, 8)
    }

    private func bullet(_ title: String, _ body: String, _ t: Theme) -> some View {
        HStack(alignment: .top, spacing: 9) {
            Image(systemName: "checkmark.circle.fill")
                .font(.system(size: 13))
                .foregroundColor(t.accent)
            VStack(alignment: .leading, spacing: 1) {
                Text(title).font(.system(size: 12, weight: .semibold)).foregroundColor(t.ink)
                Text(body).font(.system(size: 10.5)).foregroundColor(t.secondary)
            }
        }
        .padding(.vertical, 3)
    }

    private func welcome(_ t: Theme) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            heading("Scripture, opened.",
                    "A study Bible that lives on your Mac: 78 translations (four bundled, the rest a tap away), the original languages, 344,000 cross-references, notes and reading plans. No account, no ads, no telemetry.", t)
            bullet("Works offline, always", "Bundled texts need no connection; packs download once and stay offline.", t)
            bullet("The study desk is one tap away", "Tap a word for Strong's, morphology and every occurrence.", t)
            bullet("Your notes stay yours", "Highlights, notes and history never leave the device.", t)
        }
    }

    private func roleStep(_ t: Theme) -> some View {
        VStack(alignment: .leading, spacing: 16) {
            heading("What will you use Emmaus for?",
                    "This sets sensible defaults. You can change anything later in Settings.", t)
            ForEach(StudyRole.allCases) { option in
                Button {
                    choose(option)
                } label: {
                    VStack(alignment: .leading, spacing: 4) {
                        Text(option.title)
                            .font(.system(size: 13, weight: .semibold))
                            .foregroundColor(t.ink)
                        Text(option.detail)
                            .font(.system(size: 11.5))
                            .foregroundColor(t.secondary)
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(14)
                    .background(RoundedRectangle(cornerRadius: 12).fill(role == option ? t.accentSoft : t.card))
                    .overlay(RoundedRectangle(cornerRadius: 12).strokeBorder(
                        role == option ? t.accent : t.border.opacity(0.7),
                        lineWidth: role == option ? 1.5 : 0.7
                    ))
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
            }
        }
    }

    private func choose(_ option: StudyRole) {
        role = option
        user.setSetting("role", option.rawValue)
        app.showStrongs = option != .reading
        user.setSetting("showStrongs", option != .reading)
    }

    private func appearance(_ t: Theme) -> some View {
        VStack(alignment: .leading, spacing: 16) {
            heading("Make it yours.", "Pick a reading theme and text size. Both can be changed later in Settings.", t)
            HStack(spacing: 14) {
                ForEach(AppTheme.allCases) { theme in
                    Button {
                        app.setTheme(theme)
                    } label: {
                        VStack(spacing: 4) {
                            Circle()
                                .fill(theme.theme.bg)
                                .overlay(Circle().strokeBorder(
                                    theme == app.themeName ? t.accent : t.border,
                                    lineWidth: theme == app.themeName ? 2 : 1
                                ))
                                .frame(width: 40, height: 40)
                            Text(theme.name)
                                .font(.system(size: 9.5))
                                .foregroundColor(theme == app.themeName ? t.accent : t.secondary)
                        }
                    }
                    .buttonStyle(.plain)
                }
                Spacer()
            }
            VStack(alignment: .leading, spacing: 6) {
                Text("Text size — \(Int(app.fontSize)) pt")
                    .font(.system(size: 11.5, weight: .medium))
                    .foregroundColor(t.ink)
                Slider(value: $app.fontSize, in: 15...28, step: 1)
                    .onChange(of: app.fontSize) { _, _ in app.saveSettings() }
            }
            Text("In the beginning was the Word, and the Word was with God, and the Word was God.")
                .font(Typography.reading(size: app.fontSize, serif: true))
                .foregroundColor(t.ink)
                .lineSpacing(app.lineSpacing * 0.5)
                .padding(14)
                .frame(maxWidth: .infinity, alignment: .leading)
                .background(RoundedRectangle(cornerRadius: 10).fill(t.card))
        }
    }

    private func library(_ t: Theme) -> some View {
        VStack(alignment: .leading, spacing: 14) {
            heading("Four translations bundled, 38 a tap away.",
                    "The core library ships with the app: KJV with Strong's, the Hebrew Bible, the Greek New Testament, cross-references, commentaries and the lexicons. Add other translations as packs when you want them, from the Translations section.", t)
            VStack(alignment: .leading, spacing: 5) {
                row("KJV", "Strong's numbers, red letters", t)
                row("BSB", "Berean Standard Bible (default)", t)
                row("HEB", "Westminster Leningrad Codex", t)
                row("GRK", "Greek New Testament", t)
                row("Reference", "Lexicons, commentary, cross-references", t)
            }
            .padding(14)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(RoundedRectangle(cornerRadius: 10).fill(t.card))
            Text("Every bundled translation is public-domain or freely licensed. Install more from Settings → Translations.")
                .font(.system(size: 9.5))
                .foregroundColor(t.secondary)
            if let (translation, pack) = languageSuggestion {
                HStack(spacing: 10) {
                    VStack(alignment: .leading, spacing: 3) {
                        Text("For your device language: \(translation.name)")
                            .font(.system(size: 11, weight: .medium))
                            .foregroundColor(t.ink)
                        Text("Download only if you choose. It will become your reading translation.")
                            .font(.system(size: 9.5))
                            .foregroundColor(t.secondary)
                    }
                    Spacer()
                    if app.downloadingPacks.contains(pack.code) {
                        ProgressView().controlSize(.small)
                    } else {
                        Button("Download · \(pack.sizeLabel)") {
                            app.downloadPack(pack, setAsDefault: true)
                        }
                        .buttonStyle(SoftButtonStyle(theme: t))
                    }
                }
                .padding(12)
                .background(RoundedRectangle(cornerRadius: 10).fill(t.accent.opacity(0.08)))
            }
        }
    }

    private func row(_ code: String, _ label: String, _ t: Theme) -> some View {
        HStack(spacing: 8) {
            Text(code)
                .font(.system(size: 10, weight: .bold, design: .monospaced))
                .foregroundColor(t.accent)
                .frame(width: 64, alignment: .leading)
            Text(label)
                .font(.system(size: 11))
                .foregroundColor(t.ink)
        }
    }

    private func reminders(_ t: Theme) -> some View {
        VStack(alignment: .leading, spacing: 12) {
            heading("A daily nudge, if you want one.",
                    "Choose a reminder for your reading plan, a verse for the day, or both. Everything is scheduled on this Mac; you can turn it off any time.", t)
            Toggle("Daily reading reminder", isOn: Binding(
                get: { user.bool("reminders", false) },
                set: { on in
                    user.setSetting("reminders", on)
                    if on { Task { _ = await ReminderService.shared.requestAuthorization() } }
                    app.syncReminders()
                }
            ))
            .toggleStyle(EmmausToggleStyle(theme: t))
            Toggle("Verse of the day", isOn: Binding(
                get: { user.bool("verseOfDay", false) },
                set: { on in
                    user.setSetting("verseOfDay", on)
                    if on { Task { _ = await ReminderService.shared.requestAuthorization() } }
                    app.syncReminders()
                }
            ))
            .toggleStyle(EmmausToggleStyle(theme: t))
            HStack {
                Text("Time").font(.system(size: 11.5)).foregroundColor(t.ink)
                Spacer()
                DatePicker(
                    "",
                    selection: Binding(
                        get: {
                            Calendar.current.date(
                                bySettingHour: user.int("reminderHour", 8),
                                minute: user.int("reminderMinute", 0),
                                second: 0,
                                of: Date()
                            ) ?? Date()
                        },
                        set: { date in
                            let parts = Calendar.current.dateComponents([.hour, .minute], from: date)
                            user.setSetting("reminderHour", parts.hour ?? 8)
                            user.setSetting("reminderMinute", parts.minute ?? 0)
                            app.syncReminders()
                        }
                    ),
                    displayedComponents: .hourAndMinute
                )
                .labelsHidden()
                .frame(width: 84)
            }
            Text("macOS will ask for notification permission when you turn either on.")
                .font(.system(size: 9.5))
                .foregroundColor(t.secondary)
        }
    }

    private func plan(_ t: Theme) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            heading("Pick a pace.", "You can change or ignore this later; the Plans section keeps the progress.", t)
            ForEach(PlanLibrary.definitions, id: \.id) { definition in
                let active = user.string("activePlan", "bible-year") == definition.id
                Button {
                    user.setSetting("activePlan", definition.id)
                } label: {
                    HStack(spacing: 10) {
                        Image(systemName: active ? "checkmark.circle.fill" : "circle")
                            .font(.system(size: 14))
                            .foregroundColor(active ? t.accent : t.secondary.opacity(0.5))
                        VStack(alignment: .leading, spacing: 1) {
                            Text(definition.name)
                                .font(.system(size: 11.5, weight: .medium))
                                .foregroundColor(t.ink)
                            Text("\(definition.days) days · \(definition.subtitle)")
                                .font(.system(size: 9.5))
                                .foregroundColor(t.secondary)
                        }
                        Spacer()
                    }
                    .padding(.horizontal, 12)
                    .padding(.vertical, 8)
                    .background(RoundedRectangle(cornerRadius: 9).fill(active ? t.accent.opacity(0.08) : t.card))
                }
                .buttonStyle(.plain)
            }
        }
    }

    private func done(_ t: Theme) -> some View {
        VStack(alignment: .leading, spacing: 12) {
            heading("You’re ready.",
                    "Home keeps your place, Translations adds Bibles, and Journey keeps your rhythm and threads. Everything stays on this Mac.", t)
            VStack(alignment: .leading, spacing: 5) {
                Text("Read: click a word for the original language.")
                Text("Search: phrases, AND/OR, Strong's numbers.")
                Text("Settings: themes, reminders, translations.")
            }
            .font(.system(size: 11))
            .foregroundColor(t.ink)
            .padding(14)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(RoundedRectangle(cornerRadius: 10).fill(t.card))
        }
    }
}
