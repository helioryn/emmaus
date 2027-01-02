import SwiftUI
import AppKit
import UniformTypeIdentifiers

struct SettingsView: View {
    @EnvironmentObject var app: AppState
    @EnvironmentObject var user: UserStore
    @EnvironmentObject var speech: SpeechService
    @State private var showSync = false

    var body: some View {
        let t = app.theme
        ScrollView {
            VStack(alignment: .leading, spacing: 18) {
                header
                appearanceCard
                readingCard
                pronunciationCard
                packsCard
                remindersCard
                updateCard
                dataCard
                supportCard
                guideCard
                aboutCard
                Spacer(minLength: 30)
            }
            .padding(.horizontal, 30)
            .padding(.top, 20)
            .padding(.bottom, 30)
            .frame(maxWidth: 860)
            .frame(maxWidth: .infinity)
        }
        .background(t.bg)
        .sheet(isPresented: $showSync) { SyncView() }
    }

    private var header: some View {
        let t = app.theme
        return VStack(alignment: .leading, spacing: 4) {
            Text("Settings")
                .font(Typography.reading(size: 32, serif: true, weight: .semibold))
                .foregroundColor(t.ink)
            Text("Make the reading desk yours.")
                .font(.system(size: 12))
                .foregroundColor(t.secondary)
        }
    }

    private func card<Content: View>(_ title: String, subtitle: String? = nil, @ViewBuilder content: () -> Content) -> some View {
        let t = app.theme
        return VStack(alignment: .leading, spacing: 13) {
            VStack(alignment: .leading, spacing: 2) {
                SectionLabel(text: title, theme: t)
                if let subtitle {
                    Text(subtitle)
                        .font(.system(size: 10.5))
                        .foregroundColor(t.secondary)
                }
            }
            content()
        }
        .padding(18)
        .background(RoundedRectangle(cornerRadius: 13).fill(t.card))
        .overlay(RoundedRectangle(cornerRadius: 13).strokeBorder(t.border.opacity(0.7), lineWidth: 0.7))
    }

    private var appearanceCard: some View {
        let t = app.theme
        return card("Appearance") {
            HStack(spacing: 10) {
                ForEach(AppTheme.allCases) { th in
                    Button {
                        app.setTheme(th)
                    } label: {
                        VStack(spacing: 4) {
                            Circle()
                                .fill(th.theme.bg)
                                .overlay(Circle().strokeBorder(th == app.themeName ? t.accent : t.border, lineWidth: th == app.themeName ? 2 : 1))
                                .frame(width: 30, height: 30)
                                .overlay(Circle().fill(th.theme.accent).frame(width: 9, height: 9))
                            Text(th.name)
                                .font(.system(size: 8.5))
                                .foregroundColor(t.secondary)
                        }
                    }
                    .buttonStyle(.plain)
                }
                Spacer()
            }
            HStack(spacing: 12) {
                Text("Text size").font(.system(size: 11.5)).foregroundColor(t.secondary).frame(width: 66, alignment: .leading)
                Slider(value: $app.fontSize, in: 15...28, step: 1)
                Text("\(Int(app.fontSize))").font(.system(size: 10.5, weight: .medium)).foregroundColor(t.ink).frame(width: 22)
            }
            HStack(spacing: 12) {
                Text("Leading").font(.system(size: 11.5)).foregroundColor(t.secondary).frame(width: 66, alignment: .leading)
                Slider(value: $app.lineSpacing, in: 3...16, step: 1)
                Text("\(Int(app.lineSpacing))").font(.system(size: 10.5, weight: .medium)).foregroundColor(t.ink).frame(width: 22)
            }
            HStack(spacing: 20) {
                Toggle("Serif type", isOn: $app.serif)
                Toggle("Red letters", isOn: $app.showRedLetter)
                Toggle("Strong's underlines", isOn: $app.showStrongs)
                Toggle("Verse numbers", isOn: $app.showVerseNumbers)
            }
            .font(.system(size: 11.5))
            .toggleStyle(EmmausToggleStyle(theme: t))
            HStack(spacing: 12) {
                Toggle("Interlinear glosses in the reader", isOn: Binding(
                    get: { app.glossReader },
                    set: { app.setGlossReader($0) }
                ))
                .toggleStyle(EmmausToggleStyle(theme: t))
                .font(.system(size: 11.5))
                Spacer()
            }
            HStack(spacing: 10) {
                Text("Study panel text").font(.system(size: 11.5)).foregroundColor(t.secondary)
                Button("A−") { app.adjustPanelScale(-0.1) }
                    .buttonStyle(.plain)
                    .font(.system(size: 10))
                    .foregroundColor(t.secondary)
                Text("\(Int(app.panelScale * 100))%")
                    .font(.system(size: 10.5, weight: .medium))
                    .foregroundColor(t.ink)
                    .frame(width: 38)
                Button("A+") { app.adjustPanelScale(0.1) }
                    .buttonStyle(.plain)
                    .font(.system(size: 11, weight: .semibold))
                    .foregroundColor(t.accent)
                Spacer()
            }
            HStack(spacing: 12) {
                Text("Parallel translation").font(.system(size: 11.5)).foregroundColor(t.secondary)
                Picker("", selection: Binding(get: { app.parallelCode }, set: { app.setParallel($0) })) {
                    Text("Off").tag("")
                    ForEach(app.bible.translations.filter {
                        $0.code != app.activeTranslation.code && app.bible.isInstalled($0.code)
                    }) { tr in
                        Text("\(tr.short) · \(tr.name)").tag(tr.code)
                    }
                }
                .labelsHidden()
                .frame(width: 260)
            }
        }
        .onChange(of: app.fontSize) { _, _ in app.saveSettings() }
        .onChange(of: app.lineSpacing) { _, _ in app.saveSettings() }
        .onChange(of: app.serif) { _, _ in app.saveSettings() }
        .onChange(of: app.showRedLetter) { _, _ in app.saveSettings() }
        .onChange(of: app.showStrongs) { _, _ in app.saveSettings() }
        .onChange(of: app.showVerseNumbers) { _, _ in app.saveSettings() }
    }

    private var readingCard: some View {
        let t = app.theme
        return card("Reading", subtitle: "Choose the translation that opens by default.") {
            HStack {
                Text("Reading voice")
                    .font(.system(size: 11.5))
                    .foregroundColor(t.secondary)
                Spacer()
                Picker("", selection: Binding(
                    get: { app.voiceID(for: app.activeTranslation.langCode) ?? "" },
                    set: { app.setVoice($0.isEmpty ? nil : $0, for: app.activeTranslation.langCode) }
                )) {
                    Text("Automatic").tag("")
                    let voices = app.availableVoices(for: app.activeTranslation.langCode)
                    ForEach(["Female", "Male"], id: \.self) { gender in
                        let group = voices.filter { $0.gender == gender }
                        if !group.isEmpty {
                            Section(gender) {
                                ForEach(group) { voice in
                                    Text(voice.label).tag(voice.id)
                                }
                            }
                        }
                    }
                    let other = voices.filter { $0.gender == nil }
                    if !other.isEmpty {
                        Section("Other voices") {
                            ForEach(other) { voice in
                                Text(voice.label).tag(voice.id)
                            }
                        }
                    }
                }
                .labelsHidden()
                .frame(width: 300)
            }
            Text("Voices you download in System Settings → Accessibility → Spoken Content appear here. Automatic uses the best installed voice.")
                .font(.system(size: 9.5))
                .foregroundColor(t.secondary)
            HStack(spacing: 12) {
                Text("Reading speed")
                    .font(.system(size: 11.5))
                    .foregroundColor(t.secondary)
                    .frame(width: 86, alignment: .leading)
                Slider(
                    value: Binding(get: { app.readingSpeed }, set: { app.setReadingSpeed($0) }),
                    in: ReadingSpeed.minimum...ReadingSpeed.maximum,
                    step: ReadingSpeed.step
                )
                .accessibilityLabel("Reading speed")
                .accessibilityValue(ReadingSpeed.label(app.readingSpeed))
                Text(ReadingSpeed.label(app.readingSpeed))
                    .font(.system(size: 10.5, weight: .medium))
                    .foregroundColor(t.ink)
                    .frame(width: 42, alignment: .trailing)
                    .accessibilityHidden(true)
            }
            Text("Applies to chapter read-aloud and spoken words. Slower is on the left; 1.0× is the earlier pace, and the default is slower.")
                .font(.system(size: 9.5))
                .foregroundColor(t.secondary)
            HStack {
                Text("Default translation")
                    .font(.system(size: 11.5))
                    .foregroundColor(t.secondary)
                Spacer()
                Menu {
                    ForEach(app.localTranslations) { tr in
                        Button("\(tr.short) — \(tr.name)") { app.changeTranslation(tr.code) }
                    }
                } label: {
                    Text("\(app.activeTranslation.short) · \(app.activeTranslation.name)")
                        .font(.system(size: 11, weight: .medium))
                        .foregroundColor(t.accent)
                }
                .menuStyle(.borderlessButton)
                .fixedSize()
            }
            Toggle("Show the study panel when a verse is selected", isOn: $app.showInspector)
                .font(.system(size: 11.5))
                .toggleStyle(EmmausToggleStyle(theme: t))
                .onChange(of: app.showInspector) { _, _ in app.saveSettings() }
        }
    }

    private var pronunciationCard: some View {
        let t = app.theme
        return card("Pronunciation", subtitle: "Tap a sample to hear the installed macOS voice.") {
            voiceRow("Hebrew", "he", "בְּרֵאשִׁית", "bereshit", theme: t)
            voiceRow("Greek", "grc", "ἀγάπη", "agapē", theme: t)
            voiceRow("Latin", "la", "In principio", "in prin-KEE-pee-oh", theme: t)
            voiceRow("Arabic", "ar", "فِي ٱلْبَدْءِ", "fī l-badʾ", theme: t)
            Text("Hebrew and Greek use modern Israeli and Greek voices. Latin uses an Italian voice for ecclesiastical pronunciation. For the best quality, download enhanced voices in System Settings → Accessibility → Spoken Content → Manage Voices.")
                .font(.system(size: 9.5))
                .foregroundColor(t.secondary.opacity(0.8))
                .fixedSize(horizontal: false, vertical: true)
        }
    }

    private func voiceRow(_ name: String, _ code: String, _ sample: String, _ translit: String, theme t: Theme) -> some View {
        let voice = SpeechService.voice(for: code, preferredID: app.voiceID(for: code))
        return HStack(spacing: 10) {
            VStack(alignment: .leading, spacing: 1) {
                Text(name)
                    .font(.system(size: 11.5, weight: .medium))
                    .foregroundColor(t.ink)
                Text(voice.map { "\($0.name) · \($0.language)" } ?? "No voice installed")
                    .font(.system(size: 9.5))
                    .foregroundColor(t.secondary)
            }
            Spacer()
            Text(sample)
                .font(.system(size: 15))
                .foregroundColor(t.secondary)
                .environment(\.layoutDirection, (code == "he" || code == "ar") ? .rightToLeft : .leftToRight)
            Text(translit)
                .font(Typography.reading(size: 10.5, serif: true, italic: true))
                .foregroundColor(t.secondary.opacity(0.7))
                .frame(width: 110, alignment: .leading)
            Button {
                speech.speakWord(sample, language: code, preferredVoiceID: app.voiceID(for: code))
            } label: {
                Image(systemName: "speaker.wave.2.fill")
                    .font(.system(size: 10))
                    .foregroundColor(t.card)
                    .frame(width: 24, height: 22)
                    .background(Circle().fill(t.accent))
            }
            .buttonStyle(.plain)
            .accessibilityLabel("Play pronunciation")
            Button {
                speech.speakWord(sample, language: code, slow: true)
            } label: {
                Text("slow")
                    .font(.system(size: 9.5, weight: .medium))
                    .foregroundColor(t.accent)
            }
            .buttonStyle(.plain)
        }
        .padding(.vertical, 3)
    }

    private var remindersCard: some View {
        let t = app.theme
        return card(
            "Reminders",
            subtitle: "A daily nudge, a verse for the day, or both. Scheduled on this Mac."
        ) {
            Toggle("Daily reading reminder", isOn: Binding(
                get: { user.bool("reminders", false) },
                set: { setReminder("reminders", $0) }
            ))
            .toggleStyle(EmmausToggleStyle(theme: t))
            Toggle("Verse of the day", isOn: Binding(
                get: { user.bool("verseOfDay", false) },
                set: { setReminder("verseOfDay", $0) }
            ))
            .toggleStyle(EmmausToggleStyle(theme: t))
            HStack {
                Text("Time").font(.system(size: 11)).foregroundColor(t.ink)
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
            HStack(spacing: 10) {
                Button("Send a test") {
                    let settings = app.reminderSettings()
                    Task {
                        let granted = await ReminderService.shared.requestAuthorization()
                        if granted {
                            ReminderService.shared.sendTest(settings)
                        } else {
                            app.toastMessage("Notifications are off for Emmaus in System Settings.")
                        }
                    }
                }
                .buttonStyle(SoftButtonStyle(theme: t))
                Spacer()
                Text("Two weeks are scheduled ahead; opening Emmaus refreshes them.")
                    .font(.system(size: 9))
                    .foregroundColor(t.secondary)
            }
        }
    }

    private func setReminder(_ key: String, _ on: Bool) {
        user.setSetting(key, on)
        if on {
            Task {
                let granted = await ReminderService.shared.requestAuthorization()
                if !granted {
                    app.toastMessage("Notifications are off for Emmaus in System Settings.")
                }
                app.syncReminders()
            }
        } else {
            app.syncReminders()
        }
    }

    private var packsCard: some View {
        let t = app.theme
        let installed = app.bible.packs?.installed() ?? []
        let local = app.bible.translations
        let missing = local.filter { app.bible.needsPack($0.code) }
        return card(
            "Offline translations",
            subtitle: "\(local.count - missing.count) of \(local.count) installed. Packs are data files; import the ones you read."
        ) {
            if missing.isEmpty {
                Text("Every bundled translation is installed.")
                    .font(.system(size: 10.5))
                    .foregroundColor(t.secondary)
            } else {
                Text("Not installed: " + missing.map(\.short).joined(separator: ", "))
                    .font(.system(size: 10.5))
                    .foregroundColor(t.secondary)
                    .lineLimit(3)
            }

            HStack(spacing: 10) {
                Button("Import pack…") { importPacks() }
                    .buttonStyle(SoftButtonStyle(theme: t))
                Button("Open packs folder") { app.openPacksFolder() }
                    .buttonStyle(SoftButtonStyle(theme: t))
                Button("Rescan") { app.reloadPacks() }
                    .buttonStyle(SoftButtonStyle(theme: t))
                Button("Open translations") { app.section = .packs }
                    .buttonStyle(SoftButtonStyle(theme: t))
                Spacer()
                Text("\(app.installedPackCount) packs")
                    .font(.system(size: 9.5))
                    .foregroundColor(t.secondary)
            }

            if !installed.isEmpty {
                Divider().overlay(t.border.opacity(0.5))
                ForEach(installed, id: \.code) { pack in
                    HStack(spacing: 8) {
                        Text(pack.code)
                            .font(.system(size: 9.5, weight: .semibold, design: .monospaced))
                            .foregroundColor(t.accent)
                            .frame(width: 44, alignment: .leading)
                        Text(pack.name)
                            .font(.system(size: 10.5))
                            .foregroundColor(t.ink)
                            .lineLimit(1)
                        Spacer()
                        Button {
                            app.removePack(pack.code)
                        } label: {
                            Image(systemName: "trash")
                                .font(.system(size: 9.5))
                                .foregroundColor(t.secondary)
                        }
                        .buttonStyle(.plain)
                        .help("Remove the \(pack.code) pack")
                        .accessibilityLabel("Remove \(pack.name)")
                    }
                }
            }
        }
    }

    private func importPacks() {
        let panel = NSOpenPanel()
        panel.canChooseDirectories = false
        panel.allowsMultipleSelection = true
        panel.message = "Choose translation packs (.db) made by tools/build_packs.py."
        if let type = UTType(filenameExtension: "db") {
            panel.allowedContentTypes = [type]
        }
        if panel.runModal() == .OK {
            app.importPacks(panel.urls)
        }
    }

    private var updateCard: some View {
        let t = app.theme
        let version = Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "1.4"
        return card("Updates", subtitle: "Emmaus \(version) · checks daily, no account required.") {
            HStack(spacing: 10) {
                Button("Check for updates") { app.updater.checkForUpdates() }
                    .buttonStyle(SoftButtonStyle(theme: t))
                Spacer()
                Text("Updates are signed and verified before macOS installs them.")
                    .font(.system(size: 9))
                    .foregroundColor(t.secondary)
            }
        }
    }

    private var dataCard: some View {
        let t = app.theme
        let attrs = try? FileManager.default.attributesOfItem(atPath: app.bible.db.path)
        let size = (attrs?[.size] as? NSNumber)?.intValue ?? 0
        return card("Data", subtitle: "Everything personal lives in a local SQLite file. Nothing is uploaded.") {
            HStack(spacing: 18) {
                dataStat("\(user.notes.count)", "notes", t)
                dataStat("\(user.highlights.count)", "highlights", t)
                dataStat("\(user.bookmarks.count)", "bookmarks", t)
                dataStat("\(user.chaptersRead)", "chapters read", t)
                Spacer()
            }
            HStack(spacing: 10) {
                Button("Sync with your devices — no account") { showSync = true }
                    .buttonStyle(SoftButtonStyle(theme: t))
                Button("Export notes as Markdown") { exportNotes() }
                    .buttonStyle(SoftButtonStyle(theme: t))
                Button("Open data folder") {
                    NSWorkspace.shared.open(AppPaths.supportDirectory)
                }
                .buttonStyle(SoftButtonStyle(theme: t))
                Button("Show the welcome tour") { app.restartOnboarding() }
                    .buttonStyle(SoftButtonStyle(theme: t))
                Spacer()
                Text("Library \(size / 1_000_000) MB")
                    .font(.system(size: 9.5))
                    .foregroundColor(t.secondary)
            }
        }
    }

    private func dataStat(_ value: String, _ label: String, _ t: Theme) -> some View {
        VStack(alignment: .leading, spacing: 1) {
            Text(value)
                .font(Typography.reading(size: 18, serif: true, weight: .semibold))
                .foregroundColor(t.ink)
            Text(label)
                .font(.system(size: 8.5))
                .foregroundColor(t.secondary)
        }
    }

    private var supportCard: some View {
        let t = app.theme
        return card("Support Emmaus", subtitle: "Free, offline, no ads, no account, no tracking.") {
            Text("Every study tool is unlocked for everyone. If Emmaus has been a help to you, you can support its work — nothing is locked behind it.")
                .font(.system(size: 11))
                .foregroundColor(t.secondary)
                .fixedSize(horizontal: false, vertical: true)
            HStack(spacing: 10) {
                if let donate = Support.donationLink {
                    Link("Donate", destination: donate)
                        .buttonStyle(PrimaryButtonStyle(theme: t))
                } else {
                    Text("A donation page is not open yet. Starring or sharing the project helps more people find it.")
                        .font(.system(size: 10))
                        .foregroundColor(t.secondary.opacity(0.85))
                        .fixedSize(horizontal: false, vertical: true)
                }
                Spacer()
                if let project = Support.projectLink {
                    Link(Support.donationLink == nil ? "Ways to support" : "Open the project",
                         destination: Support.donationLink == nil ? (Support.sponsorsLink ?? project) : project)
                        .buttonStyle(SoftButtonStyle(theme: t))
                }
            }
        }
    }

    private var aboutCard: some View {
        let t = app.theme
        return card("About Emmaus") {
            Text("Emmaus \(Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "1.3") · a personal study Bible for macOS")
                .font(Typography.reading(size: 15, serif: true, weight: .medium))
                .foregroundColor(t.ink)
            Text("""
            Scripture: King James Version with Strong's numbers and red letters (Open Scriptures), Berean Standard Bible, World English Bible, American Standard Version, Young's Literal Translation, Westminster Leningrad Codex, Greek New Testament (STEPBible TAGNT), Textus Receptus, Byzantine Textform, Clementine Vulgate, and Arabic Van Dyck.

            Translation packs include Yorumsuz Türkçe Çeviri (YTC), © 2023-2025 İsmail Serinken and eBible.org, CC BY-ND 4.0 (https://creativecommons.org/licenses/by-nd/4.0/, https://ebible.org/turytc/), and other public-domain texts courtesy of eBible.org.

            Study data: STEPBible (CC BY 4.0, Tyndale House Cambridge), Open Scriptures Strong's dictionaries (CC BY-SA), openbible.info cross references (CC BY 4.0), Matthew Henry, Jamieson–Fausset–Brown, Geneva notes, John Gill, John Lightfoot, Adam Clarke, Keil & Delitzsch and Barnes (public domain), Tyndale Open Study Notes, Copyright © 2022 by Tyndale House Publishers, CC BY-SA 4.0 (https://creativecommons.org/licenses/by-sa/4.0/, https://tyndaleopenresources.com/), NEUU Bible Dictionary Dataset (Biblical Dictionaries from CCEL), © 2026 NEUU, CC BY 4.0 (https://creativecommons.org/licenses/by/4.0/, https://github.com/neuu-org/bible-dictionary-dataset), Hitchcock's Bible Names Dictionary and Nave's Topical Dictionary from BibleData by Brady Stephenson, © 2021–2026 Brady Stephenson, CC BY 4.0 (https://creativecommons.org/licenses/by/4.0/, https://github.com/bradystephenson/bible-data), Easton's Bible Dictionary (1897) and Smith's Bible Dictionary (1863) are public domain.

            """)
                .font(.system(size: 10))
                .foregroundColor(t.secondary)
                .lineSpacing(3)
                .fixedSize(horizontal: false, vertical: true)
            Text("Source-available under the PolyForm Noncommercial License 1.0.0. Free for personal, church, school, charity and government use; commercial use requires a paid licence.")
                .font(.system(size: 10))
                .foregroundColor(t.secondary)
                .fixedSize(horizontal: false, vertical: true)
            if let licensing = Support.licensingLink {
                Link("Commercial licensing", destination: licensing)
                    .font(.system(size: 10.5, weight: .medium))
                    .foregroundColor(t.accent)
            }
        }
    }

    private var guideCard: some View {
        card("Feature guide", subtitle: "A quick tour of the reading and study tools.") {
            Button {
                app.section = .featureGuide
            } label: {
                Label("Open the feature guide", systemImage: "questionmark.circle")
            }
            .buttonStyle(SoftButtonStyle(theme: app.theme))
        }
    }

    // MARK: - actions

    private func exportNotes() {
        let markdown = user.exportMarkdown { app.bible.book($0)?.name ?? "Book \($0)" }
        let panel = NSSavePanel()
        panel.nameFieldStringValue = "Emmaus Notes.md"
        panel.allowedContentTypes = [.plainText]
        if panel.runModal() == .OK, let url = panel.url {
            try? markdown.write(to: url, atomically: true, encoding: .utf8)
            app.toastMessage("Notes exported")
        }
    }
}
