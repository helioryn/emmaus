import Foundation

/// Pure model for the Journey's living garden-path scene, a Swift port of the
/// desktop `DesktopJourneyScene`. No SwiftUI types live here, so the mapping,
/// timing and accessibility text are unit-tested without a UI harness.
///
/// The scene is one golden-hour panorama (2016×864, 21:9) shown as a wide
/// banner. Fourteen lanterns stand along the winding path — one for each of
/// the last fourteen days (`slotCount`) — and each lantern is lit when that day
/// was read. A lit lantern grows a small plant beside it, and the year's
/// reading days (`readingDaysThisYear`) add up to twenty tiny extra blooms
/// along the path. Six slots are calibrated to lanterns already painted into
/// the art; the rest are interpolated deterministically between them.
enum JourneySceneModel {
    /// Lanterns along the path; matches `UserStore.recentActivity(14)`.
    static let slotCount = 14

    /// Committed panorama dimensions (`Resources/journey-scene.webp`).
    static let sourceWidth = 2016
    static let sourceHeight = 864
    static let sourceAspect: CGFloat = CGFloat(sourceWidth) / CGFloat(sourceHeight)

    /// Extra blooms from `readingDaysThisYear` are capped so the path stays calm.
    static let maxExtraBlooms = 20

    /// The banner crops a horizontal band of the 21:9 art, centred a little
    /// below the middle of the panorama. `visibleBand` keeps the mapping used
    /// for the image and every overlay exact.
    static let bandCenterY: CGFloat = 0.56

    /// Banner height is proportional to width (≈180pt at 1100pt wide), clamped.
    static let bannerHeightRatio: CGFloat = 0.16
    static let minBannerHeight: CGFloat = 112
    static let maxBannerHeight: CGFloat = 360

    /// The crop never ends above this source-y, so lanterns and blooms stay visible.
    private static let bandMaxBottomNeeded: CGFloat = 0.745
    private static let bandMaxCenter: CGFloat = 0.66

    static let growthDelaySeconds: CGFloat = 0.25
    static let growthStaggerSeconds: CGFloat = 0.09
    static let growthDurationSeconds: CGFloat = 0.75
    static let bloomDelaySeconds: CGFloat = 0.55
    static let bloomStaggerSeconds: CGFloat = 0.055
    static let latestBlinkPeriodSeconds: CGFloat = 3.2

    static let moteCount = 12
    static let tau: CGFloat = CGFloat(2 * Double.pi)

    /// The 4% overscan hides the edges during the small hover parallax.
    static let bannerOverscan: CGFloat = 1.04

    /// Procedural lantern posts stop short of the bottom edge so the 4% overscan
    /// zoom, worst-case 1.8% hover parallax and round line cap never clip them.
    /// Mirrors the desktop/Android inset: `POST_VISIBLE_HEIGHT_RATIO (0.965) ×
    /// POST_MAX_BOTTOM_RATIO (0.992)`, which keeps the worst-case on-screen post
    /// end including the round cap just under the banner height.
    static let postBottomFraction: CGFloat = 0.965 * 0.992

    /// Minimum horizontal gap between a planted flower and another lantern, and
    /// between two planted flowers, in normalized source-x coordinates.
    static let plantLanternGap: CGFloat = 0.014
    static let plantPlantGap: CGFloat = 0.014
    static let minPlantOffset: CGFloat = 0.006

    // MARK: - Types

    /// One day in the recent-activity window: oldest first, today last.
    struct Day: Equatable {
        let date: Date?
        let read: Bool
    }

    /// A lantern painted into the panorama, measured from the art.
    struct PaintedLantern: Equatable {
        let slotIndex: Int
        let x: CGFloat
        let y: CGFloat
        let size: CGFloat
    }

    /// A calibrated lantern slot in normalized source-art coordinates.
    struct SlotCalibration: Equatable {
        let x: CGFloat
        let y: CGFloat
        let size: CGFloat
        let painted: Bool
    }

    /// Kinds of small plants that sprout beside lit lanterns and along the path.
    enum PlantKind: String, CaseIterable, Equatable {
        case daisy
        case poppy
        case lavender
        case leafShoot
    }

    /// A plant/flower that grows in at a fixed spot beside a lit lantern.
    struct PlantTarget: Equatable {
        let x: CGFloat
        let y: CGFloat
        let kind: PlantKind
        let scale: CGFloat
        let lean: CGFloat
        let phase: CGFloat
    }

    /// One of the fourteen day lanterns in the scene.
    struct LanternSlot: Identifiable, Equatable {
        let index: Int
        let date: Date?
        let x: CGFloat
        let y: CGFloat
        let size: CGFloat
        let painted: Bool
        let lit: Bool
        let isLatest: Bool
        let glowPhase: CGFloat
        let plant: PlantTarget?

        var id: Int { index }
    }

    /// An extra small bloom earned by the year's reading days.
    struct Bloom: Equatable {
        let spot: Int
        let x: CGFloat
        let y: CGFloat
        let kind: PlantKind
        let scale: CGFloat
        let phase: CGFloat
    }

    /// A drifting dust mote / firefly (banner-normalized position).
    struct Mote: Equatable {
        let x: CGFloat
        let y: CGFloat
        let drift: CGFloat
        let rise: CGFloat
        let phase: CGFloat
        let size: CGFloat
    }

    /// The slice of the 21:9 art visible in a width×height banner.
    struct Band: Equatable {
        let top: CGFloat
        let bottom: CGFloat

        var height: CGFloat { bottom - top }

        func screenX(_ nx: CGFloat, width: CGFloat) -> CGFloat { nx * width }

        func screenY(_ ny: CGFloat, height: CGFloat) -> CGFloat {
            (ny - top) / (bottom - top) * height
        }

        func contains(_ ny: CGFloat, margin: CGFloat = 0) -> Bool {
            ny >= top + margin && ny <= bottom - margin
        }
    }

    /// Everything the banner needs to draw the scene for one day's data.
    struct Scene: Equatable {
        let lanterns: [LanternSlot]
        let blooms: [Bloom]
        let byYear: Int

        var lanternCount: Int { lanterns.count }
        var litCount: Int { lanterns.filter(\.lit).count }
        var latest: LanternSlot? { lanterns.last }
        var latestLit: Bool { latest?.lit == true }
        var plants: [PlantTarget] { lanterns.compactMap(\.plant) }
        var accessibilitySummary: String {
            JourneySceneModel.accessibilitySummary(lanternCount: lanternCount, litCount: litCount)
        }
    }

    // MARK: - Static data

    /// Lanterns painted into `journey-scene.webp`, measured from the art
    /// (normalized 0–1 source coordinates). `size` is apparent lantern size
    /// relative to the big foreground lantern (1.0); `slotIndex` assigns each
    /// painted lantern to one of the fourteen day slots.
    static let paintedLanterns: [PaintedLantern] = [
        PaintedLantern(slotIndex: 0, x: 0.143, y: 0.643, size: 1.00),   // big foreground-left lantern
        PaintedLantern(slotIndex: 2, x: 0.203, y: 0.569, size: 0.19),   // small lantern behind it
        PaintedLantern(slotIndex: 5, x: 0.308, y: 0.596, size: 0.19),   // small lantern at the first bend
        PaintedLantern(slotIndex: 8, x: 0.435, y: 0.613, size: 0.185),  // tiny lantern mid-path
        PaintedLantern(slotIndex: 10, x: 0.490, y: 0.641, size: 0.32),  // mid lantern
        PaintedLantern(slotIndex: 13, x: 0.771, y: 0.688, size: 0.54),  // right lantern (today's slot)
    ]

    /// Fourteen calibrated slots: painted anchors plus deterministic interpolation.
    static let slots: [SlotCalibration] = calibrateSlots()

    /// Fixed plant target for every slot (drawn only when that slot is lit).
    /// Placement keeps clear of neighbouring lanterns and of the other plants.
    static let plantTargets: [PlantTarget] = calibratePlants()

    /// Deterministic drifting dust motes/fireflies (banner-normalized coords).
    static let motes: [Mote] = (0..<moteCount).map { moteAt($0) }

    private static let bloomOrder: [Int] = (0..<maxExtraBlooms).sorted { lhs, rhs in
        let a = hash01(lhs, 11)
        let b = hash01(rhs, 11)
        return a != b ? a < b : lhs < rhs
    }

    // MARK: - Calibration

    private static func calibrateSlots() -> [SlotCalibration] {
        var out: [SlotCalibration] = []
        out.reserveCapacity(slotCount)
        for index in 0..<slotCount {
            if let anchor = paintedLanterns.first(where: { $0.slotIndex == index }) {
                out.append(SlotCalibration(x: anchor.x, y: anchor.y, size: anchor.size, painted: true))
                continue
            }
            guard let prev = paintedLanterns.last(where: { $0.slotIndex < index }),
                  let next = paintedLanterns.first(where: { $0.slotIndex > index }) else { continue }
            let t = CGFloat(index - prev.slotIndex) / CGFloat(next.slotIndex - prev.slotIndex)
            let x = lerp(prev.x, next.x, t)
            // Tiny deterministic wobble so interpolated lanterns do not sit on a ruler line.
            let y = lerp(prev.y, next.y, t) + (hash01(index, 1) - 0.5) * 0.006
            let size = lerp(prev.size, next.size, t)
            out.append(SlotCalibration(
                x: clamp(x, 0.02, 0.98),
                y: clamp(y, 0.50, 0.72),
                size: size,
                painted: false
            ))
        }
        return out
    }

    /// Places every slot's plant beside its lantern while keeping it clear of
    /// neighbouring lanterns and earlier plants. Desktop's alternating-side
    /// rule could drop a flower on top of the next painted lantern; choosing
    /// the roomier side and shortening the offset on tight gaps fixes that.
    private static func calibratePlants() -> [PlantTarget] {
        var placedXs: [CGFloat] = []
        var out: [PlantTarget] = []
        out.reserveCapacity(slotCount)
        for (index, slot) in slots.enumerated() {
            let kind = kindFor(hash01(index, 4))
            let preferredSide: CGFloat = index % 2 == 0 ? -1 : 1
            let baseOffset = 0.010 + 0.014 * hash01(index, 2) + 0.008 * slot.size
            let dy = 0.028 + 0.018 * slot.size + 0.006 * hash01(index, 3)

            func availableOffset(side: CGFloat) -> CGFloat {
                var limit: CGFloat = 1
                for (otherIndex, other) in slots.enumerated() where otherIndex != index {
                    if side > 0, other.x > slot.x {
                        limit = min(limit, other.x - slot.x - plantLanternGap)
                    } else if side < 0, other.x < slot.x {
                        limit = min(limit, slot.x - other.x - plantLanternGap)
                    }
                }
                for px in placedXs {
                    let signed = (px - slot.x) * side
                    if signed > 0 {
                        limit = min(limit, abs(px - slot.x) - plantPlantGap)
                    }
                }
                return limit
            }

            let preferredAvailable = preferredSide > 0
                ? availableOffset(side: 1)
                : availableOffset(side: -1)
            let otherAvailable = preferredSide > 0
                ? availableOffset(side: -1)
                : availableOffset(side: 1)
            let preferredOffset = min(baseOffset, preferredAvailable)
            let otherOffset = min(baseOffset, otherAvailable)

            let side: CGFloat
            let offset: CGFloat
            if preferredOffset >= minPlantOffset && preferredOffset >= otherOffset {
                side = preferredSide
                offset = preferredOffset
            } else if otherOffset >= minPlantOffset {
                side = -preferredSide
                offset = otherOffset
            } else if preferredOffset >= otherOffset {
                side = preferredSide
                offset = max(preferredOffset, 0.004)
            } else {
                side = -preferredSide
                offset = max(otherOffset, 0.004)
            }

            let x = clamp(slot.x + side * offset, 0.025, 0.975)
            placedXs.append(x)
            out.append(PlantTarget(
                x: x,
                y: clamp(slot.y + dy, 0.56, 0.732),
                kind: kind,
                scale: 0.62 + 0.34 * slot.size + 0.12 * hash01(index, 7),
                lean: (hash01(index, 8) - 0.5) * 28,
                phase: hash01(index, 10) * tau
            ))
        }
        return out
    }

    // MARK: - Model

    /// Builds the scene for the recent days (oldest first, today last) and the
    /// number of days read this year. Fewer than fourteen days are right-aligned
    /// so the newest day is always today's slot; the scene always shows fourteen
    /// lanterns.
    static func build(days: [Day], readingDaysThisYear: Int) -> Scene {
        let window = Array(days.suffix(slotCount))
        let offset = slotCount - window.count
        var lanterns: [LanternSlot] = []
        lanterns.reserveCapacity(slotCount)
        for (index, slot) in slots.enumerated() {
            let dayIndex = index - offset
            let day = (dayIndex >= 0 && dayIndex < window.count) ? window[dayIndex] : nil
            let lit = day?.read == true
            lanterns.append(LanternSlot(
                index: index,
                date: day?.date,
                x: slot.x,
                y: slot.y,
                size: slot.size,
                painted: slot.painted,
                lit: lit,
                isLatest: index == slotCount - 1,
                glowPhase: phaseFor(index),
                plant: lit ? plantTargets[index] : nil
            ))
        }
        return Scene(
            lanterns: lanterns,
            blooms: blooms(readingDaysThisYear),
            byYear: max(0, readingDaysThisYear)
        )
    }

    /// Extra tiny blooms along the path for the year's reading days, capped.
    static func blooms(_ readingDaysThisYear: Int) -> [Bloom] {
        let count = min(max(readingDaysThisYear, 0), maxExtraBlooms)
        if count == 0 { return [] }
        return bloomOrder.prefix(count).map { bloomAt(spot: $0) }
    }

    private static func bloomAt(spot: Int) -> Bloom {
        let x = 0.045 + CGFloat(spot) * (0.91 / CGFloat(maxExtraBlooms - 1))
            + (hash01(spot, 12) - 0.5) * 0.03
        let y = 0.652 + hash01(spot, 13) * 0.070
        return Bloom(
            spot: spot,
            x: clamp(x, 0.02, 0.98),
            y: clamp(y, 0.60, 0.728),
            kind: kindFor(hash01(spot, 14)),
            scale: 0.52 + 0.34 * hash01(spot, 15),
            phase: hash01(spot, 16) * tau
        )
    }

    private static func kindFor(_ bucket: CGFloat) -> PlantKind {
        if bucket < 0.28 { return .poppy }
        if bucket < 0.56 { return .daisy }
        if bucket < 0.82 { return .lavender }
        return .leafShoot
    }

    private static func phaseFor(_ index: Int) -> CGFloat {
        hash01(index, 9) * tau
    }

    private static func moteAt(_ index: Int) -> Mote {
        Mote(
            x: hash01(index, 31),
            y: 0.12 + hash01(index, 32) * 0.76,
            drift: 0.004 + hash01(index, 33) * 0.010,
            rise: 0.006 + hash01(index, 34) * 0.010,
            phase: hash01(index, 35) * tau,
            size: 0.6 + hash01(index, 36) * 0.8
        )
    }

    // MARK: - Animation curves

    /// Lantern glow strength at `time` seconds since the screen opened. Lit
    /// lanterns flicker slowly; today's lantern (the latest slot) breathes with
    /// a slower, deeper blink so it is easy to pick out. Unlit lanterns do not
    /// glow, and reduced motion is a steady, fully lit frame.
    static func glowIntensity(slot: LanternSlot, time: CGFloat, reduceMotion: Bool) -> CGFloat {
        guard slot.lit else { return 0 }
        if reduceMotion { return 1 }
        if slot.isLatest {
            let angle = Double(time) * (2 * Double.pi / Double(latestBlinkPeriodSeconds)) + Double(slot.glowPhase)
            let wave = CGFloat(0.5 + 0.5 * sin(angle))
            let shaped = CGFloat(pow(Double(wave), 1.6))
            return min(max(0.62 + 0.38 * shaped, 0.5), 1)
        }
        let slow = CGFloat(sin(Double(time) * 2.1 + Double(slot.glowPhase)))
            * CGFloat(sin(Double(time) * 0.63 + Double(slot.glowPhase) * 1.7))
        let fast = CGFloat(sin(Double(time) * 7.3 + Double(slot.glowPhase) * 2.3))
        return min(max(0.86 + 0.10 * slow + 0.04 * fast, 0.7), 1)
    }

    /// Growth (0→1 with a gentle overshoot) of the plant beside lantern
    /// `index`. Staggered per slot and immediate in reduced-motion mode.
    static func growthProgress(index: Int, time: CGFloat, reduceMotion: Bool) -> CGFloat {
        if reduceMotion { return 1 }
        let start = growthDelaySeconds + CGFloat(index) * growthStaggerSeconds
        let t = min(max((time - start) / growthDurationSeconds, 0), 1)
        return easeOutBack(t)
    }

    /// Growth of the `order`th extra bloom (already spot-indexed by `blooms`).
    static func bloomGrowth(order: Int, time: CGFloat, reduceMotion: Bool) -> CGFloat {
        if reduceMotion { return 1 }
        let start = bloomDelaySeconds + CGFloat(order) * bloomStaggerSeconds
        let t = min(max((time - start) / growthDurationSeconds, 0), 1)
        return easeOutBack(t)
    }

    private static func easeOutBack(_ t: CGFloat) -> CGFloat {
        if t <= 0 { return 0 }
        if t >= 1 { return 1 }
        let c1: CGFloat = 1.4
        let c3 = c1 + 1
        let u = t - 1
        return 1 + c3 * u * u * u + c1 * u * u
    }

    /// Banner-normalized position of a mote at `time`; static when reduced motion is on.
    static func motePosition(mote: Mote, time: CGFloat, reduceMotion: Bool) -> CGPoint {
        if reduceMotion { return CGPoint(x: mote.x, y: mote.y) }
        var x = (mote.x + mote.drift * time).truncatingRemainder(dividingBy: 1)
        if x < 0 { x += 1 }
        let y = mote.y
            + CGFloat(sin(Double(time) * 0.35 + Double(mote.phase))) * 0.03
            + CGFloat(sin(Double(time) * 0.19 + Double(mote.phase) * 1.3)) * mote.rise * 0.5
        return CGPoint(x: x, y: clamp(y, 0.04, 0.96))
    }

    static func moteAlpha(mote: Mote, time: CGFloat, reduceMotion: Bool) -> CGFloat {
        if reduceMotion { return min(0.20 + 0.10 * mote.size, 0.5) }
        let pulse = CGFloat(0.5 + 0.5 * sin(Double(time) * 0.8 + Double(mote.phase)))
        return min((0.16 + 0.30 * pulse) * mote.size, 0.6)
    }

    /// Hover parallax shift in [-1, 1]; zero when reduced motion is on.
    static func parallaxShift(hoverX: CGFloat, hoverY: CGFloat, reduceMotion: Bool) -> CGPoint {
        if reduceMotion { return .zero }
        return CGPoint(x: clamp(hoverX, -1, 1), y: clamp(hoverY, -1, 1))
    }

    /// Banner height for a content width: proportional (≈180pt at 1100pt), clamped.
    static func bannerHeight(width: CGFloat) -> CGFloat {
        guard width > 0 else { return minBannerHeight }
        return clamp(width * bannerHeightRatio, minBannerHeight, maxBannerHeight)
    }

    /// Screen radius of a lantern's bright glass core for a relative `size`
    /// at `bannerHeight`.
    static func coreRadiusPx(size: CGFloat, bannerHeight: CGFloat) -> CGFloat {
        bannerHeight * 0.105 * size
    }

    /// The slice of the 21:9 art visible in a width×height banner. Both the
    /// image draw and every overlay use this mapping, so lantern glows and
    /// planted flowers stay on the painted lanterns at any banner width.
    static func visibleBand(width: CGFloat, height: CGFloat) -> Band {
        if width <= 0 || height <= 0 { return Band(top: 0.37, bottom: 0.75) }
        let fraction = clamp(height * sourceAspect / width, 0.05, 1)
        var center = bandCenterY
        // On very wide, height-capped banners the band gets thinner; shift it
        // down a little so the lanterns and the blooms below them stay in frame.
        if center + fraction / 2 < bandMaxBottomNeeded {
            center = min(bandMaxBottomNeeded - fraction / 2, bandMaxCenter)
        }
        let top = clamp(center - fraction / 2, 0, max(0, 1 - fraction))
        return Band(top: top, bottom: top + fraction)
    }

    /// Lower end of a procedural lantern's post, clamped inside the banner so
    /// the 4% overscan zoom and hover parallax (including the round cap) cannot
    /// clip it at the bottom edge.
    static func postBottomY(centerY: CGFloat, core: CGFloat, bannerHeight: CGFloat) -> CGFloat {
        min(centerY + core * 4.4, bannerHeight * postBottomFraction)
    }

    // MARK: - Accessibility

    /// One narration for screen readers: lantern count, lit days and how
    /// plants follow.
    static func accessibilitySummary(lanternCount: Int, litCount: Int) -> String {
        let lanterns = lanternCount == 1 ? "1 lantern" : "\(lanternCount) lanterns"
        if litCount <= 0 {
            return "Garden path with \(lanterns), none lit yet; each day you open the Word lights one and grows a flower beside it."
        }
        if litCount >= lanternCount {
            if lanternCount == 1 {
                return "Garden path with \(lanterns), lit for a day you opened the Word; a small flower grows beside it."
            }
            return "Garden path with \(lanterns), all \(lanternCount) lit for the days you opened the Word; small flowers grow beside each lit lantern."
        }
        if litCount == 1 {
            return "Garden path with \(lanterns), 1 lit for a day you opened the Word; a small flower grows beside it."
        }
        return "Garden path with \(lanterns), \(litCount) lit for days you opened the Word; small flowers grow beside each lit lantern."
    }

    /// Visible hint under the banner, matching the lanterns and blooms shown.
    static func hintText() -> String {
        "\(slotCount) days · each lantern is a day you opened the Word. Lit lanterns grow a flower beside them; days read this year add small blooms along the path."
    }

    /// Reduced-motion decision: an explicit app setting wins; otherwise the
    /// platform's setting is used. Accepts `1/true/on/yes` and `0/false/off/no`.
    static func reduceMotionFrom(settingsValue: String?, platformReduceMotion: Bool) -> Bool {
        parseOptionalFlag(settingsValue) ?? platformReduceMotion
    }

    static func parseOptionalFlag(_ raw: String?) -> Bool? {
        switch raw?.trimmingCharacters(in: .whitespacesAndNewlines).lowercased() {
        case "1", "true", "on", "yes": return true
        case "0", "false", "off", "no": return false
        default: return nil
        }
    }

    // MARK: - Helpers

    /// Deterministic 0–1 hash from an index and salt (no RNG state). Mirrors
    /// the desktop `hash01` with 32-bit wrapping arithmetic.
    static func hash01(_ index: Int, _ salt: Int) -> CGFloat {
        var h: Int32 = Int32(truncatingIfNeeded: index) &* 374761393
            &+ Int32(truncatingIfNeeded: salt) &* 668265263
        h = (h ^ Int32(bitPattern: UInt32(bitPattern: h) >> 13)) &* 1274126177
        h = h ^ Int32(bitPattern: UInt32(bitPattern: h) >> 16)
        let value = UInt32(bitPattern: h) & 0x7fff_ffff
        return CGFloat(Float(value) / Float(Int32.max))
    }

    private static func lerp(_ a: CGFloat, _ b: CGFloat, _ t: CGFloat) -> CGFloat {
        a + (b - a) * t
    }

    private static func clamp(_ value: CGFloat, _ low: CGFloat, _ high: CGFloat) -> CGFloat {
        min(max(value, low), high)
    }
}
