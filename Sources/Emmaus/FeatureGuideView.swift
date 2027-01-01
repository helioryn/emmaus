import SwiftUI

struct FeatureGuideView: View {
    @EnvironmentObject var app: AppState
    @EnvironmentObject var user: UserStore

    private let sections = [
        "reading", "position", "study", "word", "saved", "guides", "search",
        "plans", "journey", "memory", "translations", "listen", "themes", "privacy"
    ]

    private var locale: String {
        L10n.resolveLocale(setting: user.string("locale", "system"))
    }

    var body: some View {
        let theme = app.theme
        ScrollView {
            VStack(alignment: .leading, spacing: 12) {
                Button("Back to Settings") { app.section = .settings }
                    .buttonStyle(SoftButtonStyle(theme: theme))
                VStack(alignment: .leading, spacing: 4) {
                    Text(L10n.text("guide_title", locale: locale))
                        .font(Typography.reading(size: 30, serif: true, weight: .semibold))
                        .foregroundColor(theme.ink)
                    Text(L10n.text("guide_subtitle", locale: locale))
                        .font(.system(size: 12))
                        .foregroundColor(theme.secondary)
                }
                ForEach(sections, id: \.self) { section in
                    VStack(alignment: .leading, spacing: 6) {
                        Text(L10n.text("guide_\(section)_title", locale: locale))
                            .font(.system(size: 12, weight: .semibold))
                            .foregroundColor(theme.accent)
                        Text(L10n.text("guide_\(section)_body", locale: locale))
                            .font(Typography.reading(size: 13, serif: true))
                            .foregroundColor(theme.ink)
                            .fixedSize(horizontal: false, vertical: true)
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(16)
                    .background(RoundedRectangle(cornerRadius: 12).fill(theme.card))
                    .overlay(RoundedRectangle(cornerRadius: 12).strokeBorder(theme.border.opacity(0.7), lineWidth: 0.7))
                }
            }
            .padding(24)
            .frame(maxWidth: 900)
            .frame(maxWidth: .infinity)
        }
        .background(theme.bg)
    }
}
