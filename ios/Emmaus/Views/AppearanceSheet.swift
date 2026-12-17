import SwiftUI

struct AppearanceSheet: View {
    @EnvironmentObject var app: IOSAppModel
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        let t = app.theme
        ZStack {
            t.bg.ignoresSafeArea()
            ScrollView {
                VStack(alignment: .leading, spacing: 18) {
                    HStack {
                        Text("Appearance")
                            .font(Typography.reading(size: 24, serif: true, weight: .semibold))
                            .foregroundColor(t.ink)
                        Spacer()
                        Button("Done") { dismiss() }
                            .font(.system(size: 13, weight: .medium))
                            .foregroundColor(t.accent)
                    }

                    VStack(alignment: .leading, spacing: 10) {
                        SectionLabel(text: "Theme", theme: t)
                        HStack(spacing: 12) {
                            ForEach(AppTheme.allCases) { th in
                                Button {
                                    app.setTheme(th)
                                } label: {
                                    VStack(spacing: 5) {
                                        Circle()
                                            .fill(th.theme.bg)
                                            .overlay(Circle().strokeBorder(th == app.themeName ? t.accent : t.border, lineWidth: th == app.themeName ? 2.5 : 1))
                                            .frame(width: 34, height: 34)
                                            .overlay(Circle().fill(th.theme.accent).frame(width: 10, height: 10))
                                        Text(th.name)
                                            .font(.system(size: 10, weight: th == app.themeName ? .semibold : .regular))
                                            .foregroundColor(th == app.themeName ? t.accent : t.secondary)
                                    }
                                }
                                .buttonStyle(.plain)
                            }
                        }
                    }

                    Divider().overlay(t.border)

                    HStack {
                        Text("Text size")
                            .font(.system(size: 13))
                            .foregroundColor(t.ink)
                        Slider(
                            value: Binding(get: { app.fontSize }, set: { app.updateFontSize($0.rounded()) }),
                            in: 15...28, step: 1
                        )
                        .tint(t.accent)
                        Text("\(Int(app.fontSize))")
                            .font(.system(size: 12, weight: .medium))
                            .foregroundColor(t.secondary)
                            .frame(width: 24, alignment: .trailing)
                    }

                    HStack {
                        Text("Line spacing")
                            .font(.system(size: 13))
                            .foregroundColor(t.ink)
                        Slider(
                            value: Binding(get: { app.lineSpacing }, set: { app.updateLineSpacing($0.rounded()) }),
                            in: 3...16, step: 1
                        )
                        .tint(t.accent)
                        Text("\(Int(app.lineSpacing))")
                            .font(.system(size: 12, weight: .medium))
                            .foregroundColor(t.secondary)
                            .frame(width: 24, alignment: .trailing)
                    }

                    VStack(spacing: 2) {
                        toggleRow("Serif type", isOn: Binding(get: { app.serif }, set: { app.setSerif($0) }), theme: t)
                        toggleRow("Red letters", isOn: Binding(get: { app.showRedLetter }, set: { app.setShowRedLetter($0) }), theme: t)
                        toggleRow("Strong's underlines", isOn: Binding(get: { app.showStrongs }, set: { app.setShowStrongs($0) }), theme: t)
                        toggleRow("Verse numbers", isOn: Binding(get: { app.showVerseNumbers }, set: { app.setShowVerseNumbers($0) }), theme: t)
                    }

                    VStack(alignment: .leading, spacing: 6) {
                        SectionLabel(text: "Preview", theme: t)
                        Text("In the beginning was the Word, and the Word was with God, and the Word was God.")
                            .font(Typography.reading(size: app.fontSize, serif: app.serif))
                            .foregroundColor(t.ink)
                            .lineSpacing(max(3, app.lineSpacing * 0.55))
                            .padding(14)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .background(RoundedRectangle(cornerRadius: 10).fill(t.card))
                    }
                }
                .padding(20)
                .padding(.bottom, 20)
            }
        }
        .preferredColorScheme(t.isDark ? .dark : .light)
    }

    private func toggleRow(_ title: String, isOn: Binding<Bool>, theme: Theme) -> some View {
        Toggle(isOn: isOn) {
            Text(title)
                .font(.system(size: 13))
                .foregroundColor(theme.ink)
        }
        .tint(theme.accent)
        .padding(.vertical, 5)
        .overlay(alignment: .bottom) {
            Divider().overlay(theme.border.opacity(0.4))
        }
    }
}
