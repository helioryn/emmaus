import SwiftUI
#if canImport(AppKit)
import AppKit
#elseif canImport(UIKit)
import UIKit
#endif

/// Loads the approved Galilee shore-trail painting once for the Journey card.
/// `journey-scene-v2.webp` ships in the Mac app bundle (copied by
/// `build_app.sh`) and in the iOS app (`project.yml`); WebP decoding is native
/// on macOS 11+ and iOS 14+ (deployment targets are macOS 14 / iOS 17).
enum JourneySceneArt {
    static let resourceName = "journey-scene-v2"
    static let resourceExtension = "webp"

    /// Decoded once and reused across frames; nil falls back to a painted gradient.
    static let image: Image? = loadImage()

    static func resourceURL() -> URL? {
        if let url = Bundle.main.url(forResource: resourceName, withExtension: resourceExtension) {
            return url
        }
        // `swift run` / local tests: repository Resources folder.
        let local = URL(fileURLWithPath: FileManager.default.currentDirectoryPath)
            .appendingPathComponent("Resources/\(resourceName).\(resourceExtension)")
        return FileManager.default.fileExists(atPath: local.path) ? local : nil
    }

    private static func loadImage() -> Image? {
        guard let url = resourceURL() else { return nil }
        #if canImport(AppKit)
        guard let nsImage = NSImage(contentsOf: url) else { return nil }
        return Image(nsImage: nsImage)
        #elseif canImport(UIKit)
        guard let uiImage = UIImage(contentsOfFile: url.path) else { return nil }
        return Image(uiImage: uiImage)
        #else
        return nil
        #endif
    }
}

private struct JourneySceneWidthKey: PreferenceKey {
    static var defaultValue: CGFloat = 0

    static func reduce(value: inout CGFloat, nextValue: () -> CGFloat) {
        value = nextValue()
    }
}

/// The tall Journey scene card: one Canvas draws the Galilee painting, warm
/// lantern glow/flicker, sprouting plants and blooms, drifting motes, vignette
/// and a gentle hover parallax. The painting fills the card width and the
/// visible slice is the shared fit-cover `viewport` for the progress camera,
/// so every overlay drawn through the same mapping stays on the painted
/// lamps. Reduced motion pauses the timeline, holds the end-state camera
/// framing, and renders the finished, static scene.
struct JourneySceneBanner: View {
    let scene: JourneySceneModel.Scene
    let reduceMotion: Bool
    @EnvironmentObject private var user: UserStore

    @Environment(\.scenePhase) private var scenePhase
    @State private var availableWidth: CGFloat = 0
    @State private var hover: CGPoint = .zero
    @State private var openedAt = Date()
    @State private var movieProgress: CGFloat = 0
    @State private var movieActive = false
    @State private var moviePlaying = false
    @State private var movieTask: Task<Void, Never>?

    private var todayKey: String {
        let formatter = DateFormatter()
        formatter.locale = Locale(identifier: "en_US_POSIX")
        formatter.calendar = Calendar(identifier: .gregorian)
        formatter.timeZone = .current
        formatter.dateFormat = "yyyy-MM-dd"
        return formatter.string(from: Date())
    }

    private var locale: String { L10n.resolveLocale(setting: user.string("locale", "system")) }

    private func movieText(_ key: String) -> String { L10n.text(key, locale: locale) }

    private func playMovie() {
        movieTask?.cancel()
        movieActive = true
        if reduceMotion {
            moviePlaying = false
            movieProgress = 1
            user.setSetting("journeyMovieSeenDate", todayKey)
            return
        }
        if movieProgress >= 1 { movieProgress = 0 }
        moviePlaying = true
        let startAt = Date().timeIntervalSince1970
            - Double(movieProgress * JourneySceneModel.movieDurationSeconds)
        movieTask = Task { @MainActor in
            while !Task.isCancelled {
                let elapsed = Date().timeIntervalSince1970 - startAt
                movieProgress = min(1, max(0, CGFloat(elapsed) / JourneySceneModel.movieDurationSeconds))
                if movieProgress >= 1 {
                    moviePlaying = false
                    user.setSetting("journeyMovieSeenDate", todayKey)
                    movieTask = nil
                    return
                }
                try? await Task.sleep(nanoseconds: 33_000_000)
            }
        }
    }

    private func pauseMovie() {
        movieTask?.cancel()
        movieTask = nil
        moviePlaying = false
    }

    var body: some View {
        let height = JourneySceneModel.sceneHeight(width: availableWidth)
        // Camera progress is the same "days read this year" signal the card
        // already carries (`Scene.byYear`): clamp(days / 60).
        let cameraProgress = JourneySceneModel.cameraProgress(readingDaysThisYear: scene.byYear)
        // Pause the timeline for reduced motion and while the app is inactive;
        // TimelineView itself stops updating when the view is off screen.
        let paused = reduceMotion || scenePhase != .active
        TimelineView(.animation(minimumInterval: 1.0 / 30.0, paused: paused)) { timeline in
            let time: CGFloat = reduceMotion
                ? 0
                : max(0, CGFloat(timeline.date.timeIntervalSince(openedAt)))
            ZStack(alignment: .bottomTrailing) {
                Canvas { context, size in
                    JourneySceneRenderer.draw(
                        context,
                        size: size,
                        image: JourneySceneArt.image,
                        scene: scene,
                        time: time,
                        reduceMotion: reduceMotion,
                        progressFraction: cameraProgress,
                        hoverX: hover.x,
                        hoverY: hover.y,
                        movieProgress: movieActive ? movieProgress : nil
                    )
                }
                .accessibilityElement(children: .ignore)
                .accessibilityLabel(Text(scene.accessibilitySummary))
                .accessibilityAddTraits(.isImage)

                if movieActive && movieProgress > JourneySceneModel.movieCaptionFrom {
                    let alpha = min(1, max(0, (movieProgress - JourneySceneModel.movieCaptionFrom)
                        / (1 - JourneySceneModel.movieCaptionFrom)))
                    VStack(alignment: .leading, spacing: 3) {
                        Text(movieText("journey_movie_caption"))
                            .font(.system(size: 15, weight: .semibold))
                        Text(movieText("journey_movie_caption_ref"))
                            .font(.system(size: 10))
                    }
                    .foregroundColor(.white.opacity(Double(alpha)))
                    .padding(.horizontal, 12)
                    .padding(.vertical, 8)
                    .background(Color.black.opacity(Double(0.45 * alpha)), in: RoundedRectangle(cornerRadius: 10))
                    .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .bottomLeading)
                    .padding(.leading, 16)
                    .padding(.bottom, 34)
                }

                HStack(spacing: 8) {
                    if movieActive && movieProgress >= 1 && !moviePlaying {
                        movieButton("journey_movie_back", symbol: "arrow.uturn.backward") {
                            movieActive = false
                            movieProgress = 0
                        }
                        movieButton("journey_movie_replay", symbol: "arrow.clockwise") {
                            movieProgress = 0
                            playMovie()
                        }
                    } else if moviePlaying {
                        movieButton("journey_movie_pause", symbol: "pause.fill", action: pauseMovie)
                        movieButton("journey_movie_skip", symbol: "forward.end.fill") {
                            pauseMovie()
                            movieProgress = 1
                            user.setSetting("journeyMovieSeenDate", todayKey)
                        }
                    } else {
                        movieButton("journey_movie_play", symbol: "play.fill", action: playMovie)
                    }
                }
                .padding(.trailing, 12)
                .padding(.bottom, 24)

                if movieActive {
                    ProgressView(value: Double(movieProgress))
                        .tint(.accentColor)
                        .frame(maxWidth: .infinity)
                        .frame(height: 3)
                        .frame(maxHeight: .infinity, alignment: .bottom)
                }
            }
        }
        .frame(maxWidth: .infinity)
        .frame(height: height)
        .clipped()
        .background(
            GeometryReader { geo in
                Color.clear.preference(key: JourneySceneWidthKey.self, value: geo.size.width)
            }
        )
        .onPreferenceChange(JourneySceneWidthKey.self) { width in
            if abs(width - availableWidth) > 0.5 {
                availableWidth = width
            }
        }
        #if os(macOS)
        .onContinuousHover { phase in
            switch phase {
            case .active(let location):
                let w = max(availableWidth, 1)
                let h = max(height, 1)
                hover = CGPoint(
                    x: min(max((location.x / w) * 2 - 1, -1), 1),
                    y: min(max((location.y / h) * 2 - 1, -1), 1)
                )
            case .ended:
                hover = .zero
            }
        }
        #endif
        .onAppear {
            if scenePhase == .active && JourneySceneArt.image != nil && !reduceMotion
                && user.string("journeyMovieSeenDate") != todayKey {
                playMovie()
            }
        }
        .onChange(of: scenePhase) { _, phase in
            if phase != .active && moviePlaying {
                pauseMovie()
            } else if phase == .active && JourneySceneArt.image != nil && !reduceMotion
                && user.string("journeyMovieSeenDate") != todayKey && !moviePlaying {
                playMovie()
            }
        }
        .onDisappear { pauseMovie() }
    }

    private func movieButton(_ key: String, symbol: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Label(movieText(key), systemImage: symbol)
                .font(.system(size: 10, weight: .semibold))
                .padding(.horizontal, 9)
                .padding(.vertical, 7)
                .background(Color.black.opacity(0.52), in: Capsule())
                .foregroundColor(.white)
        }
        .buttonStyle(.plain)
        .accessibilityLabel(movieText(key))
    }
}

/// Palette of the fixed golden-hour scene (matching the desktop Compose scene;
/// card surfaces and text still follow the app theme).
private enum JourneyScenePalette {
    static let frame = Color(hex: "4A3322")
    static let glassLit = Color(hex: "FFD57C")
    static let glassUnlit = Color(hex: "7A5B37")
    static let haloCore = Color(hex: "FFDC94")
    static let haloMid = Color(hex: "FFAE44")
    static let haloOuter = Color(hex: "FF8A2A")
    static let coreHot = Color(hex: "FFF6D8")
    static let coreWarm = Color(hex: "FFD983")
    static let unlitDim = Color(hex: "1A1208")
    static let stem = Color(hex: "4A6B33")
    static let leaf = Color(hex: "577A3B")
    static let daisyPetal = Color(hex: "F9F4E4")
    static let daisyCenter = Color(hex: "EFBE4B")
    static let poppyPetal = Color(hex: "DF6C2A")
    static let poppyCenter = Color(hex: "3F2412")
    static let lavender = Color(hex: "8E6BB0")
    static let mote = Color(hex: "FFE6AE")
    static let vignette = Color(hex: "100A04")
    static let fallbackTop = Color(hex: "FFC98A")
    static let fallbackMid = Color(hex: "8A9A56")
    static let fallbackBottom = Color(hex: "3E4A2A")
}

/// Draws the whole Journey scene in one pass. Kept as plain functions so the
/// Canvas closure stays cheap and easy to reason about.
enum JourneySceneRenderer {
    static func draw(
        _ context: GraphicsContext,
        size: CGSize,
        image: Image?,
        scene: JourneySceneModel.Scene,
        time: CGFloat,
        reduceMotion: Bool,
        progressFraction: CGFloat = 0,
        hoverX: CGFloat = 0,
        hoverY: CGFloat = 0,
        movieProgress: CGFloat? = nil
    ) {
        let w = size.width
        let h = size.height
        guard w > 0, h > 0 else { return }
        let restingBand = JourneySceneModel.viewport(
            width: w,
            height: h,
            progress: progressFraction,
            reduceMotion: reduceMotion
        )
        let band = movieProgress.map {
            JourneySceneModel.viewport(width: w, height: h, camera: JourneySceneModel.movieCamera(progress: $0))
        } ?? restingBand
        let overlayScale = movieProgress == nil ? 1 : min(2.6, max(1, restingBand.width / max(band.width, 0.0001)))
        func reveal(_ index: Int) -> CGFloat {
            movieProgress.map { JourneySceneModel.lanternReveal(slotIndex: index, progress: $0) } ?? 1
        }
        func onScreen(_ x: CGFloat, _ y: CGFloat) -> Bool {
            movieProgress == nil || band.contains(x: x, y: y, margin: -0.18)
        }
        let parallax = JourneySceneModel.parallaxShift(
            hoverX: hoverX,
            hoverY: hoverY,
            reduceMotion: reduceMotion
        )

        // Art and every overlay share one transform, so a glow or flower never
        // drifts off its painted lantern. The 4% overscan hides the edges
        // during the small hover parallax.
        var canvas = context
        var sceneContext = canvas
        sceneContext.clip(to: Path(CGRect(origin: .zero, size: size)))
        sceneContext.translateBy(x: w / 2, y: h / 2)
        sceneContext.scaleBy(x: JourneySceneModel.bannerOverscan, y: JourneySceneModel.bannerOverscan)
        sceneContext.translateBy(x: -w / 2, y: -h / 2)
        let bob = movieProgress.map { JourneySceneModel.walkBob(progress: $0, time: time) * h } ?? 0
        sceneContext.translateBy(
            x: (movieProgress == nil ? parallax.x : 0) * w * 0.012,
            y: (movieProgress == nil ? parallax.y : 0) * h * 0.018 + bob
        )

        drawSceneImage(&sceneContext, image: image, band: band, size: size)
        drawAtmosphere(&sceneContext, size: size)

        for slot in scene.lanterns where !slot.lit {
            guard onScreen(slot.x, slot.y) else { continue }
            let cx = band.screenX(slot.x, width: w)
            let cy = band.screenY(slot.y, height: h)
            let core = JourneySceneModel.coreRadiusPx(size: slot.size, cardWidth: w) * overlayScale
            // Painted lanterns are dimmed; interpolated slots get their own dark lantern.
            if slot.painted {
                drawUnlitDim(&sceneContext, cx: cx, cy: cy, core: core)
            } else {
                drawProceduralLantern(&sceneContext, cx: cx, cy: cy, core: core, lit: false, cardHeight: h)
            }
        }

        // Halos sit behind the procedural frames so the silhouettes stay crisp.
        for slot in scene.lanterns where slot.lit {
            guard onScreen(slot.x, slot.y) else { continue }
            let cx = band.screenX(slot.x, width: w)
            let cy = band.screenY(slot.y, height: h)
            let core = JourneySceneModel.coreRadiusPx(size: slot.size, cardWidth: w) * overlayScale
            let intensity = JourneySceneModel.glowIntensity(slot: slot, time: time, reduceMotion: reduceMotion) * reveal(slot.index)
            drawLanternHalo(&sceneContext, cx: cx, cy: cy, core: core, intensity: intensity)
        }

        for slot in scene.lanterns where slot.lit && !slot.painted && onScreen(slot.x, slot.y) {
            let cx = band.screenX(slot.x, width: w)
            let cy = band.screenY(slot.y, height: h)
            let core = JourneySceneModel.coreRadiusPx(size: slot.size, cardWidth: w) * overlayScale
            drawProceduralLantern(&sceneContext, cx: cx, cy: cy, core: core, lit: true, cardHeight: h)
        }

        for slot in scene.lanterns where slot.lit {
            guard onScreen(slot.x, slot.y) else { continue }
            let cx = band.screenX(slot.x, width: w)
            let cy = band.screenY(slot.y, height: h)
            let core = JourneySceneModel.coreRadiusPx(size: slot.size, cardWidth: w) * overlayScale
            let intensity = JourneySceneModel.glowIntensity(slot: slot, time: time, reduceMotion: reduceMotion) * reveal(slot.index)
            drawLanternCore(&sceneContext, cx: cx, cy: cy, core: core, intensity: intensity)
        }

        for slot in scene.lanterns {
            guard onScreen(slot.x, slot.y) else { continue }
            guard let plant = slot.plant else { continue }
            let grow = JourneySceneModel.growthProgress(index: slot.index, time: time, reduceMotion: reduceMotion) * reveal(slot.index)
            if grow <= 0 { continue }
            let sway: CGFloat = reduceMotion
                ? 0
                : CGFloat(sin(Double(time) * 0.8 + Double(plant.phase))) * 2.6
            drawPlantShape(
                &sceneContext,
                kind: plant.kind,
                baseX: band.screenX(plant.x, width: w),
                baseY: band.screenY(plant.y, height: h),
                height: h * 0.100 * plant.scale * grow * overlayScale,
                rotationDegrees: plant.lean + sway,
                alpha: 1
            )
        }

        for (order, bloom) in scene.blooms.enumerated() {
            let grow = JourneySceneModel.bloomGrowth(order: order, time: time, reduceMotion: reduceMotion)
            if grow <= 0 { continue }
            let sway: CGFloat = reduceMotion
                ? 0
                : CGFloat(sin(Double(time) * 0.7 + Double(bloom.phase))) * 2.2
            let lean = (JourneySceneModel.hash01(bloom.spot, 17) - 0.5) * 22
            drawPlantShape(
                &sceneContext,
                kind: bloom.kind,
                baseX: band.screenX(bloom.x, width: w),
                baseY: band.screenY(bloom.y, height: h),
                height: h * 0.065 * bloom.scale * grow * overlayScale,
                rotationDegrees: lean + sway,
                alpha: 0.94
            )
        }

        drawMotes(&canvas, size: size, time: time, reduceMotion: reduceMotion)
        drawVignette(&canvas, size: size)
    }

    // MARK: - Art and atmosphere

    private static func drawSceneImage(
        _ context: inout GraphicsContext,
        image: Image?,
        band: JourneySceneModel.Band,
        size: CGSize
    ) {
        let w = size.width
        let h = size.height
        guard let image else {
            let rect = Path(CGRect(origin: .zero, size: size))
            context.fill(
                rect,
                with: .linearGradient(
                    Gradient(colors: [
                        JourneyScenePalette.fallbackTop,
                        JourneyScenePalette.fallbackMid,
                        JourneyScenePalette.fallbackBottom,
                    ]),
                    startPoint: CGPoint(x: w / 2, y: 0),
                    endPoint: CGPoint(x: w / 2, y: h)
                )
            )
            return
        }
        // The visible band fills the card (fit-cover): the full painting is
        // scaled so the band slice maps edge-to-edge, cropped on both axes.
        let fullWidth = w / max(band.width, 0.001)
        let fullHeight = h / max(band.height, 0.001)
        let destination = CGRect(
            x: -band.left * fullWidth,
            y: -band.top * fullHeight,
            width: fullWidth,
            height: fullHeight
        )
        context.draw(image, in: destination)
    }

    private static func drawAtmosphere(_ context: inout GraphicsContext, size: CGSize) {
        let w = size.width
        let h = size.height
        let rect = Path(CGRect(origin: .zero, size: size))
        // Warm sunset wash from the upper right, keeping the golden-hour light.
        context.fill(
            rect,
            with: .radialGradient(
                Gradient(stops: [
                    .init(color: Color(hex: "FFC66D").opacity(0.27), location: 0),
                    .init(color: Color(hex: "FFB35A").opacity(0.13), location: 0.55),
                    .init(color: Color(hex: "FFB35A").opacity(0), location: 1),
                ]),
                center: CGPoint(x: w * 0.86, y: -h * 0.1),
                startRadius: 0,
                endRadius: w * 0.62
            )
        )
        // Gentle darkening at the bottom so glows and plants read clearly.
        context.fill(
            rect,
            with: .linearGradient(
                Gradient(stops: [
                    .init(color: Color.clear, location: 0),
                    .init(color: Color.clear, location: 0.55),
                    .init(color: Color(hex: "140D06").opacity(0.33), location: 1),
                ]),
                startPoint: .zero,
                endPoint: CGPoint(x: 0, y: h)
            )
        )
    }

    private static func drawVignette(_ context: inout GraphicsContext, size: CGSize) {
        let w = size.width
        let h = size.height
        let rect = Path(CGRect(origin: .zero, size: size))
        context.fill(
            rect,
            with: .radialGradient(
                Gradient(stops: [
                    .init(color: Color.clear, location: 0),
                    .init(color: Color.clear, location: 0.60),
                    .init(color: JourneyScenePalette.vignette.opacity(0.60), location: 1),
                ]),
                center: CGPoint(x: w * 0.5, y: h * 0.44),
                startRadius: 0,
                endRadius: w * 0.62
            )
        )
    }

    // MARK: - Lanterns

    /// A small lantern for interpolated slots the art does not paint itself.
    private static func drawProceduralLantern(
        _ context: inout GraphicsContext,
        cx: CGFloat,
        cy: CGFloat,
        core: CGFloat,
        lit: Bool,
        cardHeight: CGFloat
    ) {
        let frame = JourneyScenePalette.frame.opacity(0.92)
        let glass = lit
            ? JourneyScenePalette.glassLit.opacity(0.96)
            : JourneyScenePalette.glassUnlit.opacity(0.88)
        let edge = max(core * 0.14, 0.8)

        // Post down to the flowerbed, clamped inside the card so it never
        // clips at the bottom edge. The 4% overscan/parallax transform scales
        // and shifts the post, so the clamp uses the inset visible height
        // (postVisibleHeightRatio × card height), as on desktop.
        let postStart = cy + core * 1.15
        let postBottom = JourneySceneModel.postEndY(
            centerY: cy,
            core: core,
            cardHeight: cardHeight * JourneySceneModel.postVisibleHeightRatio
        )
        if postBottom > postStart {
            var post = Path()
            post.move(to: CGPoint(x: cx, y: postStart))
            post.addLine(to: CGPoint(x: cx, y: postBottom))
            context.stroke(
                post,
                with: .color(frame),
                style: StrokeStyle(lineWidth: max(core * 0.22, 1.2), lineCap: .round)
            )
        }

        // Tapered glass pane.
        var glassPath = Path()
        glassPath.move(to: CGPoint(x: cx - core * 0.82, y: cy - core * 0.95))
        glassPath.addLine(to: CGPoint(x: cx + core * 0.82, y: cy - core * 0.95))
        glassPath.addLine(to: CGPoint(x: cx + core * 0.68, y: cy + core * 0.95))
        glassPath.addLine(to: CGPoint(x: cx - core * 0.68, y: cy + core * 0.95))
        glassPath.closeSubpath()
        context.fill(glassPath, with: .color(glass))
        context.stroke(glassPath, with: .color(frame), style: StrokeStyle(lineWidth: edge))

        var divider = Path()
        divider.move(to: CGPoint(x: cx, y: cy - core * 0.95))
        divider.addLine(to: CGPoint(x: cx, y: cy + core * 0.95))
        context.stroke(divider, with: .color(frame), lineWidth: max(core * 0.09, 0.8))

        // Flared roof, ring handle and base bracket.
        var roof = Path()
        roof.move(to: CGPoint(x: cx - core * 1.28, y: cy - core * 0.98))
        roof.addLine(to: CGPoint(x: cx - core * 0.30, y: cy - core * 1.72))
        roof.addLine(to: CGPoint(x: cx + core * 0.30, y: cy - core * 1.72))
        roof.addLine(to: CGPoint(x: cx + core * 1.28, y: cy - core * 0.98))
        roof.closeSubpath()
        context.fill(roof, with: .color(frame))

        let ringRadius = core * 0.24
        let ringCenter = CGPoint(x: cx, y: cy - core * 1.94)
        let ring = Path(ellipseIn: CGRect(
            x: ringCenter.x - ringRadius,
            y: ringCenter.y - ringRadius,
            width: ringRadius * 2,
            height: ringRadius * 2
        ))
        context.stroke(
            ring,
            with: .color(frame),
            style: StrokeStyle(lineWidth: max(core * 0.11, 1))
        )

        let bracket = Path(roundedRect: CGRect(
            x: cx - core * 0.92,
            y: cy + core * 0.95,
            width: core * 1.84,
            height: core * 0.30
        ), cornerRadius: core * 0.08)
        context.fill(bracket, with: .color(frame))
    }

    /// Dark, soft overlay so an unlit lantern clearly reads as out.
    private static func drawUnlitDim(
        _ context: inout GraphicsContext,
        cx: CGFloat,
        cy: CGFloat,
        core: CGFloat
    ) {
        let r = max(core * 2.0, 5)
        let center = CGPoint(x: cx, y: cy)
        context.fill(
            Path(ellipseIn: CGRect(x: cx - r, y: cy - r, width: r * 2, height: r * 2)),
            with: .radialGradient(
                Gradient(stops: [
                    .init(color: JourneyScenePalette.unlitDim.opacity(0.70), location: 0),
                    .init(color: JourneyScenePalette.unlitDim.opacity(0.40), location: 0.5),
                    .init(color: JourneyScenePalette.unlitDim.opacity(0), location: 1),
                ]),
                center: center,
                startRadius: 0,
                endRadius: r
            )
        )
    }

    private static func drawLanternHalo(
        _ context: inout GraphicsContext,
        cx: CGFloat,
        cy: CGFloat,
        core: CGFloat,
        intensity: CGFloat
    ) {
        guard intensity > 0 else { return }
        let haloR = max(core * 3.4, 14) * (0.88 + 0.12 * intensity)
        let center = CGPoint(x: cx, y: cy)
        var glow = context
        glow.blendMode = .screen
        glow.fill(
            Path(ellipseIn: CGRect(x: cx - haloR, y: cy - haloR, width: haloR * 2, height: haloR * 2)),
            with: .radialGradient(
                Gradient(stops: [
                    .init(color: JourneyScenePalette.haloCore.opacity(Double(0.70 * intensity)), location: 0),
                    .init(color: JourneyScenePalette.haloMid.opacity(Double(0.40 * intensity)), location: 0.32),
                    .init(color: JourneyScenePalette.haloOuter.opacity(Double(0.15 * intensity)), location: 0.65),
                    .init(color: JourneyScenePalette.haloOuter.opacity(0), location: 1),
                ]),
                center: center,
                startRadius: 0,
                endRadius: haloR
            )
        )
    }

    private static func drawLanternCore(
        _ context: inout GraphicsContext,
        cx: CGFloat,
        cy: CGFloat,
        core: CGFloat,
        intensity: CGFloat
    ) {
        guard intensity > 0 else { return }
        let coreR = max(core * 1.35, 6)
        let center = CGPoint(x: cx, y: cy)
        var glow = context
        glow.blendMode = .screen
        glow.fill(
            Path(ellipseIn: CGRect(x: cx - coreR, y: cy - coreR, width: coreR * 2, height: coreR * 2)),
            with: .radialGradient(
                Gradient(stops: [
                    .init(color: JourneyScenePalette.coreHot.opacity(Double(0.62 * intensity)), location: 0),
                    .init(color: JourneyScenePalette.coreWarm.opacity(Double(0.34 * intensity)), location: 0.5),
                    .init(color: JourneyScenePalette.coreWarm.opacity(0), location: 1),
                ]),
                center: center,
                startRadius: 0,
                endRadius: coreR
            )
        )
    }

    // MARK: - Plants and blooms

    /// A growing plant: stem, leaves and a flower head (or lavender buds / leaf shoot).
    private static func drawPlantShape(
        _ context: inout GraphicsContext,
        kind: JourneySceneModel.PlantKind,
        baseX: CGFloat,
        baseY: CGFloat,
        height: CGFloat,
        rotationDegrees: CGFloat,
        alpha: CGFloat
    ) {
        guard height > 0.5 else { return }
        let stemWidth = min(max(height * 0.075, 1.1), 2.6)

        var rotated = context
        rotated.translateBy(x: baseX, y: baseY)
        rotated.rotate(by: .degrees(Double(rotationDegrees)))
        rotated.translateBy(x: -baseX, y: -baseY)

        let topX = baseX + height * 0.06
        let topY = baseY - height
        var stem = Path()
        stem.move(to: CGPoint(x: baseX, y: baseY))
        stem.addQuadCurve(
            to: CGPoint(x: topX, y: topY),
            control: CGPoint(x: baseX - height * 0.08, y: baseY - height * 0.55)
        )
        rotated.stroke(
            stem,
            with: .color(JourneyScenePalette.stem.opacity(Double(alpha))),
            style: StrokeStyle(lineWidth: stemWidth, lineCap: .round)
        )

        let leafLength = height * 0.38
        let leafWidth = height * 0.16
        drawLeaf(
            &rotated,
            alpha: alpha,
            anchorX: baseX,
            anchorY: baseY - height * 0.34,
            degrees: -42,
            length: leafLength,
            width: leafWidth
        )
        drawLeaf(
            &rotated,
            alpha: alpha,
            anchorX: baseX,
            anchorY: baseY - height * 0.52,
            degrees: 40,
            length: leafLength * 0.92,
            width: leafWidth
        )
        if kind == .leafShoot {
            drawLeaf(
                &rotated,
                alpha: alpha,
                anchorX: baseX,
                anchorY: baseY - height * 0.72,
                degrees: -30,
                length: leafLength * 0.8,
                width: leafWidth * 0.9
            )
            drawLeaf(
                &rotated,
                alpha: alpha,
                anchorX: baseX,
                anchorY: baseY - height * 0.86,
                degrees: 32,
                length: leafLength * 0.7,
                width: leafWidth * 0.85
            )
        }

        switch kind {
        case .daisy:
            drawPetalFlower(
                &rotated,
                center: CGPoint(x: topX, y: topY),
                radius: height * 0.34,
                petals: 8,
                petalWidthRatio: 0.44,
                petalColor: JourneyScenePalette.daisyPetal,
                centerColor: JourneyScenePalette.daisyCenter,
                alpha: alpha
            )
        case .poppy:
            drawPetalFlower(
                &rotated,
                center: CGPoint(x: topX, y: topY),
                radius: height * 0.36,
                petals: 5,
                petalWidthRatio: 0.60,
                petalColor: JourneyScenePalette.poppyPetal,
                centerColor: JourneyScenePalette.poppyCenter,
                alpha: alpha
            )
        case .lavender:
            for j in 0..<7 {
                let t = 0.56 + CGFloat(j) * 0.065
                let offset: CGFloat = j % 2 == 0 ? -1 : 1
                let bx = baseX + (topX - baseX) * t + offset * height * 0.060
                let by = baseY - height * t
                let radius = height * (0.085 - CGFloat(j) * 0.004)
                rotated.fill(
                    Path(ellipseIn: CGRect(
                        x: bx - radius,
                        y: by - radius,
                        width: radius * 2,
                        height: radius * 2
                    )),
                    with: .color(JourneyScenePalette.lavender.opacity(Double(alpha * 0.95)))
                )
            }
            let radius = height * 0.07
            let cx = topX
            let cy = topY - height * 0.03
            rotated.fill(
                Path(ellipseIn: CGRect(
                    x: cx - radius,
                    y: cy - radius,
                    width: radius * 2,
                    height: radius * 2
                )),
                with: .color(JourneyScenePalette.lavender.opacity(Double(alpha)))
            )
        case .leafShoot:
            break
        }
    }

    private static func drawLeaf(
        _ context: inout GraphicsContext,
        alpha: CGFloat,
        anchorX: CGFloat,
        anchorY: CGFloat,
        degrees: CGFloat,
        length: CGFloat,
        width: CGFloat
    ) {
        var rotated = context
        rotated.translateBy(x: anchorX, y: anchorY)
        rotated.rotate(by: .degrees(Double(degrees)))
        rotated.translateBy(x: -anchorX, y: -anchorY)
        let rect = CGRect(
            x: anchorX - width / 2,
            y: anchorY - length,
            width: width,
            height: length
        )
        rotated.fill(
            Path(ellipseIn: rect),
            with: .color(JourneyScenePalette.leaf.opacity(Double(alpha)))
        )
    }

    private static func drawPetalFlower(
        _ context: inout GraphicsContext,
        center: CGPoint,
        radius: CGFloat,
        petals: Int,
        petalWidthRatio: CGFloat,
        petalColor: Color,
        centerColor: Color,
        alpha: CGFloat
    ) {
        let petalWidth = radius * petalWidthRatio
        for i in 0..<petals {
            let degrees = CGFloat(i) * 360 / CGFloat(petals)
            var rotated = context
            rotated.translateBy(x: center.x, y: center.y)
            rotated.rotate(by: .degrees(Double(degrees)))
            rotated.translateBy(x: -center.x, y: -center.y)
            let rect = CGRect(
                x: center.x - petalWidth / 2,
                y: center.y - radius,
                width: petalWidth,
                height: radius * 0.92
            )
            rotated.fill(
                Path(ellipseIn: rect),
                with: .color(petalColor.opacity(Double(alpha * 0.96)))
            )
        }
        let centerRadius = radius * 0.28
        context.fill(
            Path(ellipseIn: CGRect(
                x: center.x - centerRadius,
                y: center.y - centerRadius,
                width: centerRadius * 2,
                height: centerRadius * 2
            )),
            with: .color(centerColor.opacity(Double(alpha)))
        )
    }

    // MARK: - Motes

    private static func drawMotes(
        _ context: inout GraphicsContext,
        size: CGSize,
        time: CGFloat,
        reduceMotion: Bool
    ) {
        let w = size.width
        let h = size.height
        var glow = context
        glow.blendMode = .screen
        for mote in JourneySceneModel.motes {
            let position = JourneySceneModel.motePosition(mote: mote, time: time, reduceMotion: reduceMotion)
            let alpha = JourneySceneModel.moteAlpha(mote: mote, time: time, reduceMotion: reduceMotion)
            if alpha <= 0.01 { continue }
            let x = position.x * w
            let y = position.y * h
            let r = max(h * 0.006 * mote.size, 1.1)
            let outer = r * 2.6
            glow.fill(
                Path(ellipseIn: CGRect(x: x - outer, y: y - outer, width: outer * 2, height: outer * 2)),
                with: .color(JourneyScenePalette.mote.opacity(Double(alpha * 0.35)))
            )
            glow.fill(
                Path(ellipseIn: CGRect(x: x - r, y: y - r, width: r * 2, height: r * 2)),
                with: .color(JourneyScenePalette.mote.opacity(Double(alpha)))
            )
        }
    }
}
