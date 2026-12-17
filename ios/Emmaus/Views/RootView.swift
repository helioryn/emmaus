import SwiftUI

enum AppTab: Hashable {
    case read, journey, follow
}

struct RootView: View {
    @EnvironmentObject var app: IOSAppModel
    @EnvironmentObject var user: UserStore
    @State private var tab: AppTab

    init() {
        let envTab = ProcessInfo.processInfo.environment["EMMAUS_IOS_TAB"]?.lowercased()
        let initial: AppTab = envTab == "journey" ? .journey : (envTab == "follow" ? .follow : .read)
        _tab = State(initialValue: initial)
    }

    var body: some View {
        let t = app.theme
        TabView(selection: $tab) {
            ReaderScreen()
                .tabItem { Label("Read", systemImage: "book") }
                .tag(AppTab.read)
            JourneyScreen()
                .tabItem { Label("Journey", systemImage: "map") }
                .tag(AppTab.journey)
            FollowScreen(goToReader: { tab = .read })
                .tabItem { Label("Follow", systemImage: "arrow.triangle.branch") }
                .tag(AppTab.follow)
        }
        .tint(t.accent)
        .preferredColorScheme(t.isDark ? .dark : .light)
        .toolbarBackground(t.bg2, for: .tabBar)
        .toolbarBackground(.visible, for: .tabBar)
        .overlay {
            if let milestone = app.celebrationQueue.first {
                MilestoneCelebrationOverlay(milestone: milestone) {
                    app.dismissCelebration()
                }
            }
        }
        .overlay(alignment: .bottom) {
            if let message = app.toast {
                Text(message)
                    .font(.system(size: 12.5, weight: .medium))
                    .foregroundColor(t.bg)
                    .padding(.horizontal, 16)
                    .padding(.vertical, 9)
                    .background(Capsule().fill(t.ink.opacity(0.94)))
                    .padding(.bottom, 12)
                    .transition(.opacity)
                    .allowsHitTesting(false)
            }
        }
        .task(id: app.toast) {
            guard let shown = app.toast else { return }
            try? await Task.sleep(nanoseconds: 2_200_000_000)
            if app.toast == shown { app.toast = nil }
        }
        .animation(.easeOut(duration: 0.18), value: app.toast)
        .animation(.easeOut(duration: 0.2), value: app.celebrationQueue.map { $0.id })
    }
}

struct MilestoneCelebrationOverlay: View {
    let milestone: Milestone
    let onDismiss: () -> Void
    @EnvironmentObject var app: IOSAppModel

    var body: some View {
        let t = app.theme
        ZStack {
            Color.black.opacity(0.5).ignoresSafeArea()
            VStack(spacing: 12) {
                ZStack {
                    Circle().fill(t.accent.opacity(0.14))
                    Circle().strokeBorder(t.accent.opacity(0.6), lineWidth: 1.2)
                    Text(String(milestone.title.prefix(1)).uppercased())
                        .font(Typography.reading(size: 32, serif: true, weight: .semibold))
                        .foregroundColor(t.accent)
                }
                .frame(width: 74, height: 74)
                Text("A NEW MARK")
                    .font(.system(size: 10, weight: .semibold))
                    .tracking(1.6)
                    .foregroundColor(t.accent)
                Text(milestone.title)
                    .font(Typography.reading(size: 24, serif: true, weight: .semibold))
                    .foregroundColor(t.ink)
                    .multilineTextAlignment(.center)
                Text(milestone.detail)
                    .font(.system(size: 13))
                    .foregroundColor(t.secondary)
                    .multilineTextAlignment(.center)
                    .lineSpacing(3)
                    .fixedSize(horizontal: false, vertical: true)
                Text("Tap anywhere to continue")
                    .font(.system(size: 10.5))
                    .foregroundColor(t.secondary.opacity(0.8))
                    .padding(.top, 8)
            }
            .padding(26)
            .frame(maxWidth: 320)
            .background(
                RoundedRectangle(cornerRadius: 20, style: .continuous)
                    .fill(t.card)
                    .overlay(
                        RoundedRectangle(cornerRadius: 20, style: .continuous)
                            .strokeBorder(t.border.opacity(0.8), lineWidth: 0.7)
                    )
                    .shadow(color: .black.opacity(0.25), radius: 26, y: 10)
            )
            .padding(30)
        }
        .contentShape(Rectangle())
        .onTapGesture(perform: onDismiss)
    }
}
