import Foundation

/// Pure model for the Journey's living Galilee shore-trail scene, a Swift port
/// of the desktop `DesktopJourneyScene`. No SwiftUI types live here, so the
/// mapping, camera, timing and accessibility text are unit-tested without a UI
/// harness.
///
/// The scene is one golden-hour oil-painting (1920×1440, 4:3) shown as a tall,
/// display-sized card: the art fills the card width and the visible slice is a
/// cover crop. Fourteen lantern slots follow the stone lamps along the trail
/// from foreground to background — one for each of the last fourteen days
/// (`slotCount`, oldest first, today last) — and each slot is lit when that day
/// was read. A lit lantern grows a small plant beside it, and the year's
/// reading days (`readingDaysThisYear`) add tiny extra blooms along the trail.
/// Twelve of the slots are calibrated to oil lamps already painted into the
/// art (both sides of the path, receding into the village); two are
/// interpolated deterministically between same-side anchors.
///
/// A progress camera (`cameraFor`) gently zooms and pans the cover crop toward
/// the boats and the path's end as the year's reading days accumulate. All
/// overlays are drawn through the same `Band` viewport mapping as the image, so
/// glows, plants and blooms stay anchored to the painting at any card size.
enum JourneySceneModel {
    /// Lanterns along the trail; matches `UserStore.recentActivity(14)`.
    static let slotCount = 14

    /// Committed art dimensions (`Resources/journey-scene-v2.webp`).
    static let sourceWidth = 1920
    static let sourceHeight = 1440
    static let sourceAspect: CGFloat = CGFloat(sourceWidth) / CGFloat(sourceHeight)

    /// Extra blooms from `readingDaysThisYear` are capped so the trail stays calm.
    static let maxExtraBlooms = 20

    /// Card height is proportional to its width (0.45 × width — a tall,
    /// display-sized scene instead of the old banner), clamped to 280–520pt.
    /// `sceneHeight` can also cap the height at 55% of an available window
    /// height when one is measurable; the Journey's ScrollView gives unbounded
    /// height, so the UI relies on the width clamp and the 520pt max cap.
    static let sceneHeightRatio: CGFloat = 0.45
    static let minSceneHeight: CGFloat = 280
    static let maxSceneHeight: CGFloat = 520
    static let maxWindowHeightFraction: CGFloat = 0.55

    /// Vertical centre of the base (zoom 1.0) cover crop. The card is wider than
    /// the 4:3 art, so the crop shows a horizontal band around this source-y:
    /// high enough for the village and the receding lamps (y ≈ 0.38), low enough
    /// for the foreground lamps and their plants (y ≈ 0.62).
    static let bandCenterY: CGFloat = 0.47

    /// Progress camera, driven by the year's reading days:
    /// `progress = clamp(readingDaysThisYear / 60)`. Start (0) shows the widest
    /// view (zoom 1.0, the full art width); end (1) is a modest 1.15× zoom with
    /// the focus panned slightly right/down toward the boats and the trail's
    /// end in the village, while the foreground lamps stay in frame (the end
    /// crop's left edge is 0.080, just inside the left bowl's handle). Total
    /// motion is deliberately small so it never feels like a fly-through.
    /// Reduced motion holds the end-state framing statically.
    static let cameraProgressDays: CGFloat = 60
    static let cameraStartZoom: CGFloat = 1.0
    static let cameraEndZoom: CGFloat = 1.15
    static let cameraStartFocusX: CGFloat = 0.50
    static let cameraEndFocusX: CGFloat = 0.515
    static let cameraStartFocusY: CGFloat = 0.47
    static let cameraEndFocusY: CGFloat = 0.48

    /// Shared 14-second animated walk to the boats, matching Android/desktop.
    static let movieDurationSeconds: CGFloat = 14
    static let movieCaptionFrom: CGFloat = 0.86
    private static let movieKeyframes: [MovieKeyframe] = [
        MovieKeyframe(t: 0.00, zoom: 1.00, focusX: 0.500, focusY: 0.500),
        MovieKeyframe(t: 0.18, zoom: 1.28, focusX: 0.510, focusY: 0.535),
        MovieKeyframe(t: 0.42, zoom: 1.55, focusX: 0.535, focusY: 0.490),
        MovieKeyframe(t: 0.68, zoom: 1.85, focusX: 0.520, focusY: 0.455),
        MovieKeyframe(t: 0.88, zoom: 2.15, focusX: 0.465, focusY: 0.440),
        MovieKeyframe(t: 1.00, zoom: 2.25, focusX: 0.450, focusY: 0.440)
    ]

    /// Screen radius of a lantern's bright core per relative lantern size × card width.
    static let coreRadiusWidthRatio: CGFloat = 0.030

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

    /// A plant's base stays this many "lantern sizes" away horizontally from a
    /// neighbouring lantern's centre, so leaves never sprout on top of a
    /// neighbour (same normalized clearance as desktop/Android).
    static let plantLanternClearance: CGFloat = 0.055

    /// A procedural lantern post never runs past this fraction of the card height.
    static let postLengthRatio: CGFloat = 4.4
    static let postMaxBottomRatio: CGFloat = 0.992

    /// The scene is drawn with 4% overscan and up to 1.8% hover parallax, so a
    /// clamped post is sized against this fraction of the card height: its end
    /// stays inside the visible strip even at the worst-case parallax shift
    /// (0.992 × 0.965 ≈ 0.957, mapped to ≈ 0.994 of the card by the transform).
    static let postVisibleHeightRatio: CGFloat = 0.965

    // MARK: - Types

    /// One day in the recent-activity window: oldest first, today last.
    struct Day: Equatable {
        let date: Date?
        let read: Bool
    }

    /// Progress camera state: zoom (≥1) and source-normalized focus point.
    struct Camera: Equatable {
        let zoom: CGFloat
        let focusX: CGFloat
        let focusY: CGFloat
    }

    private struct MovieKeyframe {
        let t: CGFloat
        let zoom: CGFloat
        let focusX: CGFloat
        let focusY: CGFloat

        var camera: Camera { Camera(zoom: zoom, focusX: focusX, focusY: focusY) }
    }

    /// A lantern painted into the scene art, measured from the art.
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

    /// Kinds of small plants that sprout beside lit lanterns and along the trail.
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

    /// A drifting dust mote / firefly (card-normalized position).
    struct Mote: Equatable {
        let x: CGFloat
        let y: CGFloat
        let drift: CGFloat
        let rise: CGFloat
        let phase: CGFloat
        let size: CGFloat
    }

    /// The visible slice of the art in a card of `width`×`height`, in
    /// normalized source coordinates. Shared by the image draw and every
    /// overlay, so glows, plants and blooms stay on the painted lamps.
    struct Band: Equatable {
        let left: CGFloat
        let top: CGFloat
        let right: CGFloat
        let bottom: CGFloat

        var width: CGFloat { right - left }
        var height: CGFloat { bottom - top }

        func screenX(_ nx: CGFloat, width: CGFloat) -> CGFloat {
            (nx - left) / (right - left) * width
        }

        func screenY(_ ny: CGFloat, height: CGFloat) -> CGFloat {
            (ny - top) / (bottom - top) * height
        }

        func contains(x nx: CGFloat, y ny: CGFloat, margin: CGFloat = 0) -> Bool {
            nx >= left + margin && nx <= right - margin
                && ny >= top + margin && ny <= bottom - margin
        }
    }

    /// Everything the scene card needs to draw the scene for one day's data.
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

    /// Oil lamps painted into `journey-scene-v2.webp`, measured from the art
    /// (normalized 0–1 source coordinates of the bowl/flame centre; `size` is
    /// the bowl width relative to the big foreground-left lamp, 1.0). Slots run
    /// foreground → background along the trail (oldest → today), so sizes
    /// recede with the index. Twelve lamps are visible on both sides of the
    /// path: foreground left/right, boats-ledge left, right post, then the
    /// line of small lamps receding into the village. `slotIndex` assigns each
    /// painted lamp to one of the fourteen day slots (slots 4 and 9 are
    /// interpolated between bracketing anchors along the trail).
    static let paintedLanterns: [PaintedLantern] = [
        PaintedLantern(slotIndex: 0, x: 0.155, y: 0.558, size: 1.000),  // foreground-left bowl (oldest)
        PaintedLantern(slotIndex: 1, x: 0.845, y: 0.568, size: 0.830),  // foreground-right bowl
        PaintedLantern(slotIndex: 2, x: 0.383, y: 0.506, size: 0.360),  // left post beside the boats
        PaintedLantern(slotIndex: 3, x: 0.679, y: 0.476, size: 0.260),  // right post mid-trail
        PaintedLantern(slotIndex: 5, x: 0.490, y: 0.466, size: 0.180),  // left bowl above the boat
        PaintedLantern(slotIndex: 6, x: 0.557, y: 0.442, size: 0.135),  // left lamp
        PaintedLantern(slotIndex: 7, x: 0.573, y: 0.415, size: 0.100),  // left lamp
        PaintedLantern(slotIndex: 8, x: 0.677, y: 0.419, size: 0.090),  // right lamp
        PaintedLantern(slotIndex: 10, x: 0.588, y: 0.401, size: 0.084), // left lamp
        PaintedLantern(slotIndex: 11, x: 0.654, y: 0.395, size: 0.073), // right lamp
        PaintedLantern(slotIndex: 12, x: 0.615, y: 0.388, size: 0.073), // left lamp
        PaintedLantern(slotIndex: 13, x: 0.635, y: 0.379, size: 0.067)  // far lamp at the village (today)
    ]

    /// Fourteen calibrated slots: twelve painted anchors plus two interpolated.
    static let slots: [SlotCalibration] = calibrateSlots()

    /// Fixed plant target for every slot (drawn only when that slot is lit).
    static let plantTargets: [PlantTarget] = slots.enumerated().map { index, slot in
        plantFor(index: index, slot: slot, allSlots: slots)
    }

    /// Deterministic drifting dust motes/fireflies (card-normalized coords).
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
                y: clamp(y, 0.36, 0.60),
                size: size,
                painted: false
            ))
        }
        return out
    }

    /// Small plants/flowers sprouting beside every lit lantern. The base sits
    /// below the glass and on whichever side has more room before a neighbouring
    /// lantern, so a sprout never grows on top of the next lantern (slot 9 and
    /// 10 in the desktop review). Deterministic: ties fall back to index parity.
    private static func plantFor(
        index: Int,
        slot: SlotCalibration,
        allSlots: [SlotCalibration]
    ) -> PlantTarget {
        let kind = kindFor(hash01(index, 4))
        let raw = 0.010 + 0.014 * hash01(index, 2) + 0.008 * slot.size
        let preferredSide: CGFloat = index % 2 == 0 ? -1 : 1
        // Slots follow the trail's depth (both sides of the path), not a left-
        // to-right row, so the clear space is measured against the nearest
        // lantern on each side in source-x order rather than slot index order.
        var leftLimit: CGFloat = 0
        var rightLimit: CGFloat = 1
        for (otherIndex, other) in allSlots.enumerated() where otherIndex != index {
            if other.x < slot.x {
                leftLimit = max(leftLimit, other.x + plantLanternClearance * other.size)
            } else if other.x > slot.x {
                rightLimit = min(rightLimit, other.x - plantLanternClearance * other.size)
            }
        }
        let leftRoom = clamp(slot.x - leftLimit, 0, raw)
        let rightRoom = clamp(rightLimit - slot.x, 0, raw)
        let side: CGFloat
        let offset: CGFloat
        if leftRoom > rightRoom + 1e-5 {
            side = -1
            offset = leftRoom
        } else if rightRoom > leftRoom + 1e-5 {
            side = 1
            offset = rightRoom
        } else {
            side = preferredSide
            offset = side < 0 ? leftRoom : rightRoom
        }
        let dy = 0.024 + 0.016 * slot.size + 0.006 * hash01(index, 3)
        return PlantTarget(
            x: clamp(slot.x + side * offset, 0.025, 0.975),
            y: clamp(slot.y + dy, 0.37, 0.64),
            kind: kind,
            // Plants scale with their lantern's apparent size (the foreground
            // bowl gets a full sprig; the far village lamps get a tiny one).
            scale: 0.24 + 0.82 * slot.size + 0.10 * hash01(index, 7),
            lean: (hash01(index, 8) - 0.5) * 28,
            phase: hash01(index, 10) * tau
        )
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

    /// Extra tiny blooms along the trail for the year's reading days, capped at
    /// `maxExtraBlooms`.
    static func blooms(_ readingDaysThisYear: Int) -> [Bloom] {
        let count = min(max(readingDaysThisYear, 0), maxExtraBlooms)
        if count == 0 { return [] }
        return bloomOrder.prefix(count).map { bloomAt(spot: $0) }
    }

    private static func bloomAt(spot: Int) -> Bloom {
        // Kept inside the region every camera framing shows (both the zoom-out
        // start and the 1.15× end crop at the widest cards), along the flower
        // beds flanking the lower trail.
        let x = 0.13 + CGFloat(spot) * (0.81 / CGFloat(maxExtraBlooms - 1))
            + (hash01(spot, 12) - 0.5) * 0.03
        let y = 0.48 + hash01(spot, 13) * 0.15
        return Bloom(
            spot: spot,
            x: clamp(x, 0.115, 0.955),
            y: clamp(y, 0.47, 0.64),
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

    /// Card-normalized position of a mote at `time`; static when reduced motion is on.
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

    // MARK: - Layout, camera and mapping

    /// Tall display-sized scene-card height for a content `width`:
    /// `clamp(width × 0.45, 280, 520)` pt. When `availableHeight` is given and
    /// positive, the height is also capped at 55% of it (never below the 280pt
    /// floor). The Journey ScrollView has unbounded item height, so the UI
    /// calls this with the width only and relies on the 520pt cap.
    static func sceneHeight(width: CGFloat, availableHeight: CGFloat? = nil) -> CGFloat {
        let base: CGFloat
        if width <= 0 {
            base = minSceneHeight
        } else {
            base = clamp(width * sceneHeightRatio, minSceneHeight, maxSceneHeight)
        }
        guard let availableHeight, availableHeight > 0 else { return base }
        let windowCap = max(availableHeight * maxWindowHeightFraction, minSceneHeight)
        return min(base, windowCap)
    }

    /// Screen radius of a lantern's bright core: relative `size` × card width.
    static func coreRadiusPx(size: CGFloat, cardWidth: CGFloat) -> CGFloat {
        cardWidth * coreRadiusWidthRatio * size
    }

    /// Where a procedural lantern's post stops, clamped inside the card so it
    /// never clips at the bottom edge. The UI passes the overscan-inset height
    /// (`postVisibleHeightRatio` × card height) so the clamp also survives the
    /// 4% overscan and hover parallax transform.
    static func postEndY(centerY: CGFloat, core: CGFloat, cardHeight: CGFloat) -> CGFloat {
        min(centerY + core * postLengthRatio, cardHeight * postMaxBottomRatio)
    }

    /// Camera progress from the year's reading days: `clamp(days / 60)`.
    /// `readingDaysThisYear` is the single existing store signal the Journey
    /// card already reads; 0 means start framing, 60+ reading days means the
    /// fully progressed framing.
    static func cameraProgress(readingDaysThisYear: Int) -> CGFloat {
        clamp(CGFloat(max(0, readingDaysThisYear)) / cameraProgressDays, 0, 1)
    }

    /// Pure progress camera: `progress` is clamped to 0..1 and eased with
    /// smoothstep so zoom and focus glide without a start/stop jolt. Zoom is
    /// monotonic (1.0 → 1.15) and the focus slides slightly right/down toward
    /// the boats and the trail's end. Reduced motion returns the end-state
    /// framing statically, whatever the progress.
    static func cameraFor(progress: CGFloat, reduceMotion: Bool) -> Camera {
        if reduceMotion {
            return Camera(zoom: cameraEndZoom, focusX: cameraEndFocusX, focusY: cameraEndFocusY)
        }
        let p = clamp(progress, 0, 1)
        let t = p * p * (3 - 2 * p)
        return Camera(
            zoom: lerp(cameraStartZoom, cameraEndZoom, t),
            focusX: lerp(cameraStartFocusX, cameraEndFocusX, t),
            focusY: lerp(cameraStartFocusY, cameraEndFocusY, t)
        )
    }

    /// Smooth camera path that follows the trail, bends toward the boats and holds.
    static func movieCamera(progress: CGFloat) -> Camera {
        let t = clamp(progress, 0, 1)
        guard let first = movieKeyframes.first, let last = movieKeyframes.last else {
            return Camera(zoom: 1, focusX: 0.5, focusY: 0.5)
        }
        if t <= first.t { return first.camera }
        if t >= last.t { return last.camera }
        let index = movieKeyframes.firstIndex { $0.t >= t } ?? (movieKeyframes.count - 1)
        let from = movieKeyframes[index - 1]
        let to = movieKeyframes[index]
        let span = max(0.0001, to.t - from.t)
        let local = clamp((t - from.t) / span, 0, 1)
        let eased = local * local * (3 - 2 * local)
        let logFrom = Foundation.log(Double(from.zoom))
        let logTo = Foundation.log(Double(to.zoom))
        let zoom = CGFloat(Foundation.exp(logFrom + (logTo - logFrom) * Double(eased)))
        return Camera(
            zoom: zoom,
            focusX: lerp(from.focusX, to.focusX, eased),
            focusY: lerp(from.focusY, to.focusY, eased)
        )
    }

    static func lanternReveal(slotIndex: Int, progress: CGFloat) -> CGFloat {
        let start = CGFloat(slotIndex) / CGFloat(slotCount)
        let end = CGFloat(slotIndex + 1) / CGFloat(slotCount)
        let local = clamp((progress - start) / (end - start), 0, 1)
        return local * local * (3 - 2 * local)
    }

    static func walkBob(progress: CGFloat, time: CGFloat) -> CGFloat {
        let p = Double(clamp(progress, 0, 1))
        let elapsed = Double(time)
        return CGFloat(sin(Double.pi * p) * sin(elapsed * 2.2 * Double.pi) * 0.003)
    }

    /// The slice of the art visible in a card of `width`×`height` for the given
    /// `progress` and reduced-motion flag. The base crop is a fit-cover (full
    /// width on wide cards, full height on narrow ones) around the camera's
    /// focus, then divided by the camera zoom and clamped inside the image so
    /// no edge is ever sampled outside the art. Both the image draw and every
    /// overlay use this mapping, so lantern glows, plants and blooms stay on the
    /// painted lamps at any card aspect.
    static func viewport(
        width: CGFloat,
        height: CGFloat,
        progress: CGFloat,
        reduceMotion: Bool
    ) -> Band {
        if width <= 0 || height <= 0 {
            return Band(left: 0, top: 0.20, right: 1, bottom: 0.74)
        }
        let camera = cameraFor(progress: progress, reduceMotion: reduceMotion)
        return viewport(width: width, height: height, camera: camera)
    }

    static func viewport(width: CGFloat, height: CGFloat, camera: Camera) -> Band {
        if width <= 0 || height <= 0 {
            return Band(left: 0, top: 0.20, right: 1, bottom: 0.74)
        }
        let aspect = width / height
        let baseWidth: CGFloat
        let baseHeight: CGFloat
        if aspect >= sourceAspect {
            baseWidth = 1
            baseHeight = sourceAspect / aspect
        } else {
            baseHeight = 1
            baseWidth = aspect / sourceAspect
        }
        let visibleWidth = clamp(baseWidth / camera.zoom, 0.05, 1)
        let visibleHeight = clamp(baseHeight / camera.zoom, 0.05, 1)
        let left = clamp(camera.focusX - visibleWidth / 2, 0, 1 - visibleWidth)
        let top = clamp(camera.focusY - visibleHeight / 2, 0, 1 - visibleHeight)
        return Band(left: left, top: top, right: left + visibleWidth, bottom: top + visibleHeight)
    }

    /// Start-framing viewport (zoom 1.0, no camera progress).
    static func visibleBand(width: CGFloat, height: CGFloat) -> Band {
        viewport(width: width, height: height, progress: 0, reduceMotion: false)
    }

    // MARK: - Accessibility

    /// One narration for screen readers: lantern count, lit days and how
    /// plants follow.
    static func accessibilitySummary(lanternCount: Int, litCount: Int) -> String {
        let lanterns = lanternCount == 1 ? "1 lantern" : "\(lanternCount) lanterns"
        if litCount <= 0 {
            return "Shore trail with \(lanterns), none lit yet; each day you open the Word lights one and grows a flower beside it."
        }
        if litCount >= lanternCount {
            if lanternCount == 1 {
                return "Shore trail with \(lanterns), lit for a day you opened the Word; a small flower grows beside it."
            }
            return "Shore trail with \(lanterns), all \(lanternCount) lit for the days you opened the Word; small flowers grow beside each lit lantern."
        }
        if litCount == 1 {
            return "Shore trail with \(lanterns), 1 lit for a day you opened the Word; a small flower grows beside it."
        }
        return "Shore trail with \(lanterns), \(litCount) lit for days you opened the Word; small flowers grow beside each lit lantern."
    }

    /// Visible hint under the scene, matching the lanterns and blooms shown.
    static func hintText() -> String {
        "\(slotCount) days · each lantern is a day you opened the Word. Lit lanterns grow a flower beside them; days read this year add small blooms along the shore trail."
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
