import XCTest
@testable import Emmaus

/// Pure-model checks for the Swift port of the desktop Journey Galilee
/// shore-trail scene (lanterns, plants, blooms, timing, progress camera,
/// fit-cover viewport mapping and a11y text). Mirrors
/// `DesktopJourneySceneTest` on desktop.
final class JourneySceneModelTests: XCTestCase {
    private let start = Date(timeIntervalSince1970: 1_800_000_000)

    private func day(_ index: Int) -> Date {
        start.addingTimeInterval(TimeInterval(index) * 86_400)
    }

    /// Fourteen days ending today; `read` holds indices where 0 = oldest, 13 = today.
    private func days(read: Set<Int>) -> [JourneySceneModel.Day] {
        (0..<JourneySceneModel.slotCount).map { i in
            JourneySceneModel.Day(date: day(i), read: read.contains(i))
        }
    }

    private func assertClose(_ expected: CGFloat, _ actual: CGFloat, accuracy: CGFloat = 1e-4,
                             file: StaticString = #filePath, line: UInt = #line) {
        XCTAssertLessThanOrEqual(abs(expected - actual), accuracy,
                                 "expected \(expected) but was \(actual)", file: file, line: line)
    }

    func testHashMatchesDesktopWrappingArithmetic() {
        // Reference values from the desktop `DesktopJourneyScene.hash01`.
        assertClose(0.5365491, JourneySceneModel.hash01(0, 1), accuracy: 1e-6)
        assertClose(0.4770257, JourneySceneModel.hash01(1, 4), accuracy: 1e-6)
        assertClose(0.1574823, JourneySceneModel.hash01(9, 1), accuracy: 1e-6)
        assertClose(0.8471712, JourneySceneModel.hash01(9, 2), accuracy: 1e-6)
        assertClose(0.1148816, JourneySceneModel.hash01(9, 4), accuracy: 1e-6)
        assertClose(0.2922727, JourneySceneModel.hash01(13, 4), accuracy: 1e-6)
        assertClose(0.8525243, JourneySceneModel.hash01(0, 11), accuracy: 1e-6)
        assertClose(0.4225337, JourneySceneModel.hash01(19, 11), accuracy: 1e-6)
        for i in 0..<14 {
            for salt in 0..<40 {
                let value = JourneySceneModel.hash01(i, salt)
                XCTAssertTrue(value >= 0 && value <= 1, "hash \(i),\(salt) = \(value)")
            }
        }
    }

    func testSlotsAreCalibratedToPaintedLampsAndInterpolatedBetweenSameSideAnchors() {
        let scene = JourneySceneModel.self
        let slots = scene.slots
        XCTAssertEqual(slots.count, 14)
        XCTAssertEqual(scene.paintedLanterns.count, 12)
        XCTAssertEqual(scene.paintedLanterns.map(\.slotIndex), [0, 1, 2, 3, 5, 6, 7, 8, 10, 11, 12, 13])

        // Painted anchors keep the measured art coordinates exactly.
        for anchor in scene.paintedLanterns {
            let slot = slots[anchor.slotIndex]
            XCTAssertTrue(slot.painted)
            XCTAssertEqual(slot.x, anchor.x)
            XCTAssertEqual(slot.y, anchor.y)
            XCTAssertEqual(slot.size, anchor.size)
            XCTAssertTrue(anchor.x >= 0.14 && anchor.x <= 0.86, "anchor x \(anchor.x)")
            XCTAssertTrue(anchor.y >= 0.37 && anchor.y <= 0.575, "anchor y \(anchor.y)")
            XCTAssertTrue(anchor.size >= 0.06 && anchor.size <= 1.0, "anchor size \(anchor.size)")
        }

        // Measured lamp landmarks from concept-galilee.webp (normalized bowl centres):
        // big foreground bowls left/right of the trail, and the far lamp at the village.
        let left = scene.paintedLanterns.first { $0.slotIndex == 0 }!
        let right = scene.paintedLanterns.first { $0.slotIndex == 1 }!
        XCTAssertEqual(left.size, 1.0)
        XCTAssertTrue(left.x >= 0.15 && left.x <= 0.16 && left.y >= 0.55 && left.y <= 0.565, "left bowl \(left)")
        XCTAssertTrue(right.x >= 0.84 && right.x <= 0.85 && right.y >= 0.56 && right.y <= 0.575, "right bowl \(right)")
        XCTAssertTrue(right.size >= 0.80 && right.size <= 0.86, "right bowl should be a little smaller than left: \(right.size)")
        let far = scene.paintedLanterns.first { $0.slotIndex == 13 }!
        XCTAssertTrue(far.x >= 0.63 && far.x <= 0.64 && far.y >= 0.375 && far.y <= 0.385, "far lamp \(far)")
        XCTAssertTrue(far.size < 0.08, "far lamp should be tiny: \(far.size)")

        // Both sides of the path are represented among the painted lamps.
        XCTAssertTrue(scene.paintedLanterns.contains { $0.x < 0.5 } && scene.paintedLanterns.contains { $0.x > 0.6 })

        // Depth recedes foreground → background (oldest → today): apparent
        // sizes never grow along the slot order.
        for i in 1..<slots.count {
            XCTAssertLessThanOrEqual(slots[i].size, slots[i - 1].size + 1e-5,
                                     "slot \(i) size \(slots[i].size) should not exceed slot \(i - 1) size \(slots[i - 1].size)")
        }

        // Every slot is on the picture, with the same bounds the art calibration used.
        for (i, slot) in slots.enumerated() {
            XCTAssertTrue(slot.x >= 0.02 && slot.x <= 0.98, "slot \(i) x \(slot.x)")
            XCTAssertTrue(slot.y >= 0.36 && slot.y <= 0.60, "slot \(i) y \(slot.y)")
            XCTAssertTrue(slot.size >= 0.06 && slot.size <= 1.0, "slot \(i) size \(slot.size)")
        }
        // No two slots collide (min normalized separation stays above ~0.02).
        for i in slots.indices {
            for j in (i + 1)..<slots.count {
                let dx = slots[i].x - slots[j].x
                let dy = slots[i].y - slots[j].y
                XCTAssertGreaterThanOrEqual(dx * dx + dy * dy, 0.015 * 0.015, "slots \(i) and \(j) too close")
            }
        }
        XCTAssertEqual(slots.filter(\.painted).count, 12)
        XCTAssertEqual(slots.filter { !$0.painted }.count, 2)
        XCTAssertEqual(slots.enumerated().filter { !$0.element.painted }.map { $0.offset }, [4, 9])

        // Interpolated slots sit between their bracketing painted anchors and are deterministic.
        for (i, slot) in slots.enumerated() where !slot.painted {
            let prev = scene.paintedLanterns.last { $0.slotIndex < i }!
            let next = scene.paintedLanterns.first { $0.slotIndex > i }!
            XCTAssertTrue(slot.x >= min(prev.x, next.x) && slot.x <= max(prev.x, next.x),
                          "slot \(i) x \(slot.x) between \(prev.x) and \(next.x)")
            XCTAssertGreaterThanOrEqual(slot.size, min(prev.size, next.size) - 1e-5, "slot \(i) size \(slot.size)")
            XCTAssertLessThanOrEqual(slot.size, max(prev.size, next.size) + 1e-5, "slot \(i) size \(slot.size)")
            let minY = min(prev.y, next.y) - 0.0035
            let maxY = max(prev.y, next.y) + 0.0035
            XCTAssertTrue(slot.y >= minY && slot.y <= maxY, "slot \(i) y \(slot.y) between \(prev.y) and \(next.y)")
        }
        assertClose(0.5845, slots[4].x)
        assertClose(0.6325, slots[9].x)
        XCTAssertEqual(slots, scene.slots)
    }

    func testRecentDaysBecomeLanternsOldestToToday() {
        let model = JourneySceneModel.build(days: days(read: [1, 4, 13]), readingDaysThisYear: 9)
        XCTAssertEqual(model.lanternCount, 14)
        XCTAssertEqual(model.litCount, 3)
        XCTAssertEqual(model.lanterns.filter(\.lit).map(\.index), [1, 4, 13])
        // Oldest day is the first lantern, today is the last.
        for (i, lantern) in model.lanterns.enumerated() {
            XCTAssertEqual(lantern.index, i)
            XCTAssertEqual(lantern.date, day(i))
        }
        XCTAssertEqual(model.lanterns.first?.date, day(0))
        XCTAssertEqual(model.lanterns.last?.date, day(13))
        XCTAssertEqual(model, JourneySceneModel.build(days: days(read: [1, 4, 13]), readingDaysThisYear: 9))
    }

    func testLatestLanternIsTodayAtBothEdges() {
        // Nothing read in the window: fourteen unlit lanterns, today is still the latest slot.
        let empty = JourneySceneModel.build(days: days(read: []), readingDaysThisYear: 0)
        XCTAssertEqual(empty.litCount, 0)
        XCTAssertFalse(empty.latestLit)
        XCTAssertEqual(empty.lanterns.filter(\.isLatest).map(\.index), [13])
        XCTAssertFalse(empty.lanterns[13].lit)
        XCTAssertTrue(empty.lanterns.allSatisfy { $0.plant == nil })

        // Only the oldest day read: the start lantern is lit, today's is not.
        let oldestOnly = JourneySceneModel.build(days: days(read: [0]), readingDaysThisYear: 1)
        XCTAssertEqual(oldestOnly.litCount, 1)
        XCTAssertTrue(oldestOnly.lanterns[0].lit)
        XCTAssertFalse(oldestOnly.lanterns[13].lit)
        XCTAssertFalse(oldestOnly.latestLit)
        XCTAssertNotNil(oldestOnly.lanterns[0].plant)
        XCTAssertNil(oldestOnly.lanterns[13].plant)

        // Only today read: the latest lantern is lit (and only that one).
        let todayOnly = JourneySceneModel.build(days: days(read: [13]), readingDaysThisYear: 1)
        XCTAssertEqual(todayOnly.litCount, 1)
        XCTAssertTrue(todayOnly.latestLit)
        XCTAssertTrue(todayOnly.lanterns[13].lit)
        XCTAssertTrue(todayOnly.lanterns.prefix(13).allSatisfy { !$0.lit && !$0.isLatest })

        // All fourteen read.
        let all = JourneySceneModel.build(days: days(read: Set(0..<14)), readingDaysThisYear: 14)
        XCTAssertEqual(all.litCount, 14)
        XCTAssertTrue(all.latestLit)
        XCTAssertEqual(all.plants.count, 14)

        // Short windows are right-aligned so today stays on the last lantern.
        let oneDay = JourneySceneModel.build(
            days: [JourneySceneModel.Day(date: day(13), read: true)],
            readingDaysThisYear: 1
        )
        XCTAssertEqual(oneDay.lanternCount, 14)
        XCTAssertEqual(oneDay.litCount, 1)
        XCTAssertTrue(oneDay.lanterns[13].lit && oneDay.lanterns[13].isLatest)
        XCTAssertEqual(oneDay.lanterns[13].date, day(13))
        XCTAssertTrue(oneDay.lanterns.prefix(13).allSatisfy { !$0.lit && $0.date == nil })

        // Empty window: still fourteen unlit lanterns; longer windows keep the last fourteen days.
        let none = JourneySceneModel.build(days: [], readingDaysThisYear: 0)
        XCTAssertEqual(none.lanternCount, 14)
        XCTAssertEqual(none.litCount, 0)
        let twenty = (0..<20).map { JourneySceneModel.Day(date: day($0), read: true) }
        let longWindow = JourneySceneModel.build(days: twenty, readingDaysThisYear: 20)
        XCTAssertEqual(longWindow.lanterns.first?.date, day(6))
        XCTAssertEqual(longWindow.lanterns.last?.date, day(19))
    }

    func testPlantsSproutOnlyBesideLitLanternsAndAreDeterministic() {
        let read: Set<Int> = [0, 2, 5, 8, 10, 13]
        let model = JourneySceneModel.build(days: days(read: read), readingDaysThisYear: 0)
        let again = JourneySceneModel.build(days: days(read: read), readingDaysThisYear: 0)
        XCTAssertEqual(model, again)
        for slot in model.lanterns {
            if slot.lit {
                guard let plant = slot.plant else {
                    XCTFail("lit lantern \(slot.index) should grow a plant")
                    continue
                }
                XCTAssertTrue(plant.x >= 0.025 && plant.x <= 0.975, "plant x \(plant.x)")
                XCTAssertTrue(plant.y >= 0.37 && plant.y <= 0.64, "plant y \(plant.y)")
                XCTAssertTrue(plant.scale >= 0.25 && plant.scale <= 1.2, "plant scale \(plant.scale)")
                XCTAssertTrue(plant.lean >= -14 && plant.lean <= 14, "plant lean \(plant.lean)")
                XCTAssertTrue(plant.phase >= 0 && plant.phase <= JourneySceneModel.tau, "plant phase \(plant.phase)")
                // The plant sits beside its lantern, not on top of it.
                XCTAssertGreaterThan(abs(plant.x - slot.x), 0.008, "plant offset for slot \(slot.index)")
                XCTAssertGreaterThan(plant.y, slot.y, "plant base below the glass for slot \(slot.index)")
                XCTAssertEqual(plant, again.lanterns[slot.index].plant)
            } else {
                XCTAssertNil(slot.plant, "unlit lantern \(slot.index) should not grow a plant")
            }
        }
        XCTAssertEqual(read.count, model.plants.count)

        // Plants scale with the lantern's apparent size: the foreground lamp's
        // sprig is clearly bigger than a far village lamp's.
        let all = JourneySceneModel.build(days: days(read: Set(0..<14)), readingDaysThisYear: 0)
        let frontPlant = all.lanterns[0].plant
        let farPlant = all.lanterns[13].plant
        XCTAssertNotNil(frontPlant)
        XCTAssertNotNil(farPlant)
        if let frontPlant, let farPlant {
            XCTAssertGreaterThan(frontPlant.scale, farPlant.scale * 2,
                                 "front \(frontPlant.scale) far \(farPlant.scale)")
        }

        // Kinds vary across all fourteen lit slots (no single repeated sprite).
        XCTAssertGreaterThanOrEqual(Set(all.plants.map(\.kind)).count, 3)
        for kind in JourneySceneModel.PlantKind.allCases {
            XCTAssertTrue(all.plants.contains { $0.kind == kind }, "missing \(kind)")
        }
    }

    func testPlantsStayClearOfNeighbouringLanterns() {
        let scene = JourneySceneModel.self
        let model = scene.build(days: days(read: Set(0..<14)), readingDaysThisYear: 0)
        for slot in model.lanterns {
            guard let plant = slot.plant else {
                XCTFail("slot \(slot.index) should have a plant")
                continue
            }
            for other in model.lanterns where other.index != slot.index {
                let plantGap = abs(plant.x - other.x)
                let ownGap = abs(slot.x - other.x)
                let wanted = min(ownGap, scene.plantLanternClearance * other.size)
                XCTAssertGreaterThanOrEqual(
                    plantGap, wanted - 1e-4,
                    "slot \(slot.index) plant \(plant.x) too close to lantern \(other.index) at \(other.x)"
                )
            }
        }
        // Side selection and clearance are deterministic across rebuilds.
        let again = scene.build(days: days(read: Set(0..<14)), readingDaysThisYear: 0)
        XCTAssertEqual(model.plants, again.plants)
    }

    func testProceduralLanternPostsStayInsideTheCard() {
        let scene = JourneySceneModel.self
        // Mirrors the renderer's 4% overscan + worst-case hover parallax.
        func worstCaseScreenY(_ y: CGFloat, _ h: CGFloat) -> CGFloat {
            h / 2 + (y - h / 2) * 1.04 + 0.018 * 1.04 * h
        }

        let widths: [CGFloat] = [500, 600, 800, 1100, 1280, 1440, 2400]
        let progresses: [CGFloat] = [0, 0.5, 1]
        for w in widths {
            let h = scene.sceneHeight(width: w)
            for progress in progresses {
                let band = scene.viewport(width: w, height: h, progress: progress, reduceMotion: false)
                for s in scene.slots {
                    let screenY = band.screenY(s.y, height: h)
                    XCTAssertTrue(screenY >= 0 && screenY <= h, "slot y off-card at w=\(w) p=\(progress): \(screenY)")
                    let radius = scene.coreRadiusPx(size: s.size, cardWidth: w)
                    // The shared clamp never passes the card bottom.
                    let end = scene.postEndY(centerY: screenY, core: radius, cardHeight: h)
                    XCTAssertLessThanOrEqual(end, h * scene.postMaxBottomRatio + 1e-3, "post end \(end) past card \(h) at w=\(w)")
                    XCTAssertLessThanOrEqual(end, h, "post end \(end) at w=\(w)")
                    // With the UI's overscan inset, the post also stays on screen after the transform.
                    let clampedForScene = scene.postEndY(
                        centerY: screenY, core: radius, cardHeight: h * scene.postVisibleHeightRatio
                    )
                    let onScreen = worstCaseScreenY(clampedForScene, h)
                    XCTAssertLessThanOrEqual(onScreen, h + 1e-3, "post on-screen end \(onScreen) past card \(h) at w=\(w)")
                    // The clamp still leaves a post below the lantern body
                    // (procedural posts are only drawn for interpolated slots).
                    if !s.painted {
                        XCTAssertGreaterThan(
                            clampedForScene, screenY + radius * 1.15,
                            "post too short at w=\(w) p=\(progress) slot x=\(s.x): \(clampedForScene)"
                        )
                    }
                }
            }
        }
    }

    func testGlowPhasesAreDeterministicAndSpreadOut() {
        let model = JourneySceneModel.build(days: days(read: []), readingDaysThisYear: 0)
        let phases = model.lanterns.map(\.glowPhase)
        XCTAssertTrue(phases.allSatisfy { $0 >= 0 && $0 <= JourneySceneModel.tau + 1e-4 }, "phases \(phases)")
        XCTAssertGreaterThanOrEqual(Set(phases.map { Int($0 * 1_000_000) }).count, 10)
        XCTAssertNotEqual(phases.first, phases.last)
        XCTAssertEqual(phases, JourneySceneModel.build(days: days(read: []), readingDaysThisYear: 0).lanterns.map(\.glowPhase))
    }

    func testExtraBloomsAreCappedDeterministicAndOnlyAdd() {
        let scene = JourneySceneModel.self
        XCTAssertTrue(scene.blooms(0).isEmpty)
        XCTAssertTrue(scene.blooms(-4).isEmpty)
        let five = scene.blooms(5)
        let twenty = scene.blooms(20)
        XCTAssertEqual(five.count, 5)
        XCTAssertEqual(twenty.count, 20)
        XCTAssertEqual(scene.blooms(21).count, 20)
        XCTAssertEqual(scene.blooms(400).count, 20)
        // More days read only adds blooms; the earlier ones stay put.
        XCTAssertEqual(Array(twenty.prefix(5)), five)
        XCTAssertEqual(twenty, scene.blooms(20))
        XCTAssertEqual(Set(twenty.map(\.spot)).count, 20)
        for bloom in twenty {
            XCTAssertTrue(bloom.x >= 0.115 && bloom.x <= 0.955, "bloom x \(bloom.x)")
            XCTAssertTrue(bloom.y >= 0.47 && bloom.y <= 0.64, "bloom y \(bloom.y)")
            XCTAssertTrue(bloom.scale >= 0.52 && bloom.scale <= 0.86, "bloom scale \(bloom.scale)")
            XCTAssertTrue(bloom.phase >= 0 && bloom.phase <= JourneySceneModel.tau)
        }
        let model = scene.build(days: days(read: [13]), readingDaysThisYear: 33)
        XCTAssertEqual(model.blooms.count, 20)
        XCTAssertEqual(model.byYear, 33)
        XCTAssertEqual(scene.build(days: [], readingDaysThisYear: -5).byYear, 0)
    }

    func testLitLanternsFlickerAndTodayBreathesWhileUnlitStayDark() {
        let scene = JourneySceneModel.self
        let model = scene.build(days: days(read: [0, 13]), readingDaysThisYear: 2)
        let unlit = model.lanterns[5]
        let normal = model.lanterns[0]
        let latest = model.lanterns[13]
        XCTAssertFalse(unlit.lit)
        XCTAssertFalse(normal.isLatest)
        XCTAssertTrue(latest.isLatest)

        // Unlit lanterns never glow, animated or not.
        for t in [CGFloat(0), 0.7, 4.2] {
            XCTAssertEqual(scene.glowIntensity(slot: unlit, time: t, reduceMotion: false), 0)
            XCTAssertEqual(scene.glowIntensity(slot: unlit, time: t, reduceMotion: true), 0)
        }

        // A normal lit lantern flickers gently within bounds.
        let normalSamples = (0..<40).map {
            scene.glowIntensity(slot: normal, time: CGFloat($0) * 0.13, reduceMotion: false)
        }
        XCTAssertTrue(normalSamples.allSatisfy { $0 >= 0.7 && $0 <= 1.0 }, "normal samples \(normalSamples)")
        XCTAssertGreaterThan(Set(normalSamples.map { Int($0 * 100_000) }).count, 10)
        XCTAssertNotEqual(
            scene.glowIntensity(slot: normal, time: 0, reduceMotion: false),
            scene.glowIntensity(slot: normal, time: 0.8, reduceMotion: false)
        )

        // Today's lantern uses a slower pulse that visibly dips and rises.
        let latestSamples = (0..<40).map {
            scene.glowIntensity(slot: latest, time: CGFloat($0) * 0.13, reduceMotion: false)
        }
        XCTAssertTrue(latestSamples.allSatisfy { $0 >= 0.5 && $0 <= 1.0 }, "latest samples \(latestSamples)")
        let dip = (latestSamples.max() ?? 0) - (latestSamples.min() ?? 0)
        XCTAssertGreaterThan(dip, 0.25, "today's lantern should blink")
        XCTAssertNotEqual(
            scene.glowIntensity(slot: latest, time: 0, reduceMotion: false),
            scene.glowIntensity(slot: latest, time: 1.6, reduceMotion: false)
        )

        // Reduced motion holds every lit lantern at a steady glow.
        for t in [CGFloat(0), 1.6, 9.9] {
            XCTAssertEqual(scene.glowIntensity(slot: normal, time: t, reduceMotion: true), 1)
            XCTAssertEqual(scene.glowIntensity(slot: latest, time: t, reduceMotion: true), 1)
        }
    }

    func testPlantsGrowStaggeredOnOpenAndStaticallyWhenMotionIsReduced() {
        let scene = JourneySceneModel.self
        // Nothing has sprouted at the first frame; staggered slots wait their turn.
        for i in 0..<14 {
            XCTAssertEqual(scene.growthProgress(index: i, time: 0, reduceMotion: false), 0, "slot \(i) at t=0")
            XCTAssertEqual(scene.growthProgress(index: i, time: 0, reduceMotion: true), 1, "slot \(i) reduced")
            XCTAssertEqual(scene.growthProgress(index: i, time: 50, reduceMotion: false), 1, "slot \(i) settled")
        }
        // Earlier lanterns start before later ones.
        XCTAssertGreaterThan(scene.growthProgress(index: 0, time: 0.4, reduceMotion: false), 0)
        XCTAssertEqual(scene.growthProgress(index: 5, time: 0.4, reduceMotion: false), 0)
        XCTAssertEqual(scene.growthProgress(index: 13, time: 0.4, reduceMotion: false), 0)

        // Growth eases in, overshoots slightly, then settles at full size without dipping early.
        let samples = (0...40).map {
            scene.growthProgress(index: 0, time: CGFloat($0) * 0.04, reduceMotion: false)
        }
        let overshootAt = samples.firstIndex { $0 >= 1 } ?? -1
        XCTAssertGreaterThan(overshootAt, 0, "growth should reach full size \(samples)")
        for i in 1...max(1, overshootAt) {
            XCTAssertGreaterThanOrEqual(samples[i], samples[i - 1] - 1e-4,
                                        "growth should rise until the overshoot \(samples)")
        }
        XCTAssertTrue(samples.contains { $0 > 1.0 }, "growth should overshoot slightly \(samples)")
        XCTAssertTrue(samples.allSatisfy { $0 <= 1.08 }, "overshoot should stay gentle \(samples)")
        XCTAssertEqual(samples.last, 1)

        // Extra blooms grow after the lantern plants, with the same reduced-motion guarantee.
        XCTAssertEqual(scene.bloomGrowth(order: 0, time: 0, reduceMotion: false), 0)
        XCTAssertEqual(scene.bloomGrowth(order: 19, time: 50, reduceMotion: false), 1)
        XCTAssertEqual(scene.bloomGrowth(order: 7, time: 0, reduceMotion: true), 1)
        XCTAssertGreaterThan(
            scene.bloomGrowth(order: 0, time: 1.0, reduceMotion: false),
            scene.bloomGrowth(order: 10, time: 1.0, reduceMotion: false)
        )
    }

    func testMotesAndHoverParallaxRespectReducedMotion() {
        let scene = JourneySceneModel.self
        XCTAssertEqual(scene.motes.count, scene.moteCount)
        let spots = Set(scene.motes.map { "\(Int($0.x * 10_000))-\(Int($0.y * 10_000))" })
        XCTAssertGreaterThanOrEqual(spots.count, 8)
        for mote in scene.motes {
            let p0 = scene.motePosition(mote: mote, time: 0, reduceMotion: false)
            XCTAssertTrue(p0.x >= 0 && p0.x <= 1)
            XCTAssertTrue(p0.y >= 0.04 && p0.y <= 0.96)
            let p1 = scene.motePosition(mote: mote, time: 6, reduceMotion: false)
            XCTAssertTrue(p1.x >= 0 && p1.x <= 1)
            XCTAssertTrue(p1.y >= 0.04 && p1.y <= 0.96)
            // Reduced motion pins each mote exactly in place.
            let pinned = scene.motePosition(mote: mote, time: 0, reduceMotion: true)
            XCTAssertEqual(pinned.x, mote.x)
            XCTAssertEqual(pinned.y, mote.y)
            XCTAssertEqual(pinned, scene.motePosition(mote: mote, time: 40, reduceMotion: true))
        }
        XCTAssertTrue(scene.motes.contains {
            scene.motePosition(mote: $0, time: 6, reduceMotion: false)
                != scene.motePosition(mote: $0, time: 0, reduceMotion: false)
        })
        XCTAssertNotEqual(
            scene.moteAlpha(mote: scene.motes[0], time: 0, reduceMotion: false),
            scene.moteAlpha(mote: scene.motes[0], time: 2.4, reduceMotion: false)
        )
        let stillAlpha = scene.moteAlpha(mote: scene.motes[0], time: 0, reduceMotion: true)
        XCTAssertTrue(stillAlpha >= 0.1 && stillAlpha <= 0.6)

        XCTAssertEqual(scene.parallaxShift(hoverX: 0.8, hoverY: -0.6, reduceMotion: true), .zero)
        XCTAssertEqual(scene.parallaxShift(hoverX: 0.8, hoverY: -0.6, reduceMotion: false),
                       CGPoint(x: 0.8, y: -0.6))
        XCTAssertEqual(scene.parallaxShift(hoverX: 2, hoverY: -2, reduceMotion: false),
                       CGPoint(x: 1, y: -1))
    }

    func testSceneHeightIsTallResponsiveAndClamped() {
        let scene = JourneySceneModel.self
        XCTAssertEqual(scene.minSceneHeight, scene.sceneHeight(width: 0))
        XCTAssertEqual(280, scene.sceneHeight(width: 500)) // 0.45×500 would be 225 → floor
        XCTAssertEqual(280, scene.sceneHeight(width: 600)) // 270 → floor
        assertClose(360, scene.sceneHeight(width: 800), accuracy: 0.01)
        assertClose(450, scene.sceneHeight(width: 1000), accuracy: 0.01)
        assertClose(495, scene.sceneHeight(width: 1100), accuracy: 0.01) // tall display card, not the old banner
        XCTAssertEqual(520, scene.sceneHeight(width: 1280)) // 576 → cap
        XCTAssertEqual(520, scene.sceneHeight(width: 1440))
        XCTAssertEqual(520, scene.sceneHeight(width: 4000))
        let heights = [400, 600, 800, 1000, 1100, 1200, 1440, 2000].map { scene.sceneHeight(width: CGFloat($0)) }
        XCTAssertEqual(heights, heights.sorted())
        XCTAssertTrue(heights.allSatisfy { $0 >= scene.minSceneHeight && $0 <= scene.maxSceneHeight })
        XCTAssertGreaterThan(scene.sceneHeight(width: 1100), scene.sceneHeight(width: 600))

        // Optional window-height cap: never more than 55% of an available height,
        // never below the 280pt floor; a generous or unknown height leaves it alone.
        assertClose(495, scene.sceneHeight(width: 1100, availableHeight: nil), accuracy: 0.01)
        assertClose(495, scene.sceneHeight(width: 1100, availableHeight: 0), accuracy: 0.01)
        assertClose(495, scene.sceneHeight(width: 1100, availableHeight: 2000), accuracy: 0.01)
        assertClose(385, scene.sceneHeight(width: 1100, availableHeight: 700), accuracy: 0.01) // 55% of 700
        assertClose(330, scene.sceneHeight(width: 1100, availableHeight: 600), accuracy: 0.01)
        XCTAssertEqual(280, scene.sceneHeight(width: 1100, availableHeight: 400)) // 220 → floor
        XCTAssertEqual(280, scene.sceneHeight(width: 1100, availableHeight: 200))
    }

    func testCameraProgressComesFromReadingDaysAndClampsToStartAndEnd() {
        let scene = JourneySceneModel.self
        XCTAssertEqual(0, scene.cameraProgress(readingDaysThisYear: 0))
        XCTAssertEqual(0, scene.cameraProgress(readingDaysThisYear: -5))
        assertClose(0.5, scene.cameraProgress(readingDaysThisYear: 30))
        XCTAssertEqual(1, scene.cameraProgress(readingDaysThisYear: 60))
        XCTAssertEqual(1, scene.cameraProgress(readingDaysThisYear: 61))
        XCTAssertEqual(1, scene.cameraProgress(readingDaysThisYear: 400))
    }

    func testCameraInterpolationIsMonotonicClampedAndStaticUnderReducedMotion() {
        let scene = JourneySceneModel.self
        let start = scene.cameraFor(progress: 0, reduceMotion: false)
        let end = scene.cameraFor(progress: 1, reduceMotion: false)
        assertClose(1.0, start.zoom)
        assertClose(1.15, end.zoom)
        assertClose(0.50, start.focusX)
        assertClose(0.515, end.focusX)
        assertClose(0.47, start.focusY)
        assertClose(0.48, end.focusY)
        XCTAssertTrue(end.zoom >= 1.05 && end.zoom <= 1.25, "zoom should stay modest: \(end.zoom)")

        // Out-of-range progress clamps to the start/end framings.
        XCTAssertEqual(start, scene.cameraFor(progress: -2, reduceMotion: false))
        XCTAssertEqual(start, scene.cameraFor(progress: 0, reduceMotion: false))
        XCTAssertEqual(end, scene.cameraFor(progress: 1, reduceMotion: false))
        XCTAssertEqual(end, scene.cameraFor(progress: 3, reduceMotion: false))

        // Zoom and focus move monotonically across the 0..1 range with smooth easing.
        let steps = 20
        let samples = (0...steps).map { scene.cameraFor(progress: CGFloat($0) / CGFloat(steps), reduceMotion: false) }
        for i in 1...steps {
            XCTAssertGreaterThanOrEqual(samples[i].zoom, samples[i - 1].zoom - 1e-5, "zoom not monotonic at \(i)")
            XCTAssertGreaterThanOrEqual(samples[i].focusX, samples[i - 1].focusX - 1e-5, "focusX not monotonic at \(i)")
            XCTAssertGreaterThanOrEqual(samples[i].focusY, samples[i - 1].focusY - 1e-5, "focusY not monotonic at \(i)")
        }
        XCTAssertGreaterThanOrEqual(Set(samples.map { Int($0.zoom * 1_000_000) }).count, steps,
                                    "camera should move continuously")
        // Smoothstep midpoint sits half-way between start and end.
        let mid = scene.cameraFor(progress: 0.5, reduceMotion: false)
        assertClose((start.zoom + end.zoom) / 2, mid.zoom)
        assertClose((start.focusX + end.focusX) / 2, mid.focusX)
        assertClose((start.focusY + end.focusY) / 2, mid.focusY)
        // Gentle start and end: the first step moves less than a linear ramp would.
        let firstStep = samples[1].zoom - samples[0].zoom
        let linearStep = (end.zoom - start.zoom) / CGFloat(steps)
        XCTAssertLessThan(firstStep, linearStep, "camera should ease in: \(firstStep) vs \(linearStep)")

        // Reduced motion: static end-state framing, whatever the progress.
        for p in [CGFloat(0), 0.25, 0.5, 1] {
            let reduced = scene.cameraFor(progress: p, reduceMotion: true)
            assertClose(end.zoom, reduced.zoom, accuracy: 1e-9)
            assertClose(end.focusX, reduced.focusX, accuracy: 1e-9)
            assertClose(end.focusY, reduced.focusY, accuracy: 1e-9)
        }
        XCTAssertEqual(scene.cameraFor(progress: 0.25, reduceMotion: true),
                       scene.cameraFor(progress: 0.75, reduceMotion: true))
    }

    func testViewportFillsTheCardKeepsAspectAndKeepsLampsInFrame() {
        let scene = JourneySceneModel.self
        let allLit = scene.build(days: days(read: Set(0..<14)), readingDaysThisYear: 20)
        let layouts: [(CGFloat, CGFloat)] = [
            (500, 280),   // narrow, floor height
            (600, 280),
            (800, 360),
            (1100, 495),  // default window
            (1280, 520),  // capped height
            (1440, 520),  // wide, capped height
            (390, 280),   // phone-width card (iOS)
        ]
        let progresses: [CGFloat] = [0, 0.25, 0.5, 0.75, 1]
        for (w, h) in layouts {
            assertClose(h, scene.sceneHeight(width: w), accuracy: 0.01)
            let startBand = scene.viewport(width: w, height: h, progress: 0, reduceMotion: false)
            let endBand = scene.viewport(width: w, height: h, progress: 1, reduceMotion: false)
            // Reduced motion holds the end-state crop, whatever the progress.
            // (Component-wise tolerance: Double lerp vs literal end constants
            // can differ by an ulp where the desktop Float lands exact.)
            for reducedBand in [
                scene.viewport(width: w, height: h, progress: 0, reduceMotion: true),
                scene.viewport(width: w, height: h, progress: 0.4, reduceMotion: true),
            ] {
                assertClose(endBand.left, reducedBand.left, accuracy: 1e-9)
                assertClose(endBand.top, reducedBand.top, accuracy: 1e-9)
                assertClose(endBand.right, reducedBand.right, accuracy: 1e-9)
                assertClose(endBand.bottom, reducedBand.bottom, accuracy: 1e-9)
            }

            for progress in progresses {
                let band = scene.viewport(width: w, height: h, progress: progress, reduceMotion: false)
                XCTAssertTrue(band.left >= 0 && band.right <= 1, "band \(band) at w=\(w) p=\(progress)")
                XCTAssertTrue(band.top >= 0 && band.bottom <= 1, "band y \(band) at w=\(w) p=\(progress)")
                XCTAssertTrue(band.width > 0.05 && band.height > 0.05)
                // Fit-cover crop: source pixels shown keep the card's aspect ratio.
                let srcAspect = (band.width * CGFloat(scene.sourceWidth)) / (band.height * CGFloat(scene.sourceHeight))
                assertClose(w / h, srcAspect, accuracy: 1e-3)
                // Edges map to the card edges exactly; the centre maps to the centre.
                assertClose(0, band.screenX(band.left, width: w), accuracy: 0.01)
                assertClose(w, band.screenX(band.right, width: w), accuracy: 0.01)
                assertClose(0, band.screenY(band.top, height: h), accuracy: 0.01)
                assertClose(h, band.screenY(band.bottom, height: h), accuracy: 0.01)
                assertClose(w / 2, band.screenX((band.left + band.right) / 2, width: w), accuracy: 0.01)
                assertClose(h / 2, band.screenY((band.top + band.bottom) / 2, height: h), accuracy: 0.01)

                // Every lantern, plant and bloom stays inside the frame.
                for slot in allLit.lanterns {
                    XCTAssertTrue(
                        band.contains(x: slot.x, y: slot.y, margin: 0.01),
                        "slot \(slot.index) (\(slot.x),\(slot.y)) outside \(band) at w=\(w) p=\(progress)"
                    )
                    let cx = band.screenX(slot.x, width: w)
                    let cy = band.screenY(slot.y, height: h)
                    XCTAssertTrue(cx >= 0 && cx <= w && cy >= 0 && cy <= h)
                }
                for plant in allLit.plants {
                    XCTAssertTrue(
                        band.contains(x: plant.x, y: plant.y, margin: 0.005),
                        "plant (\(plant.x),\(plant.y)) outside \(band) at w=\(w) p=\(progress)"
                    )
                }
                for bloom in allLit.blooms {
                    XCTAssertTrue(
                        band.contains(x: bloom.x, y: bloom.y, margin: 0.005),
                        "bloom \(bloom.spot) (\(bloom.x),\(bloom.y)) outside \(band) at w=\(w) p=\(progress)"
                    )
                }
            }

            // Camera zoom narrows the crop monotonically; the end crop is tighter
            // than the start crop and stays inside the art.
            let bands = (0...10).map {
                scene.viewport(width: w, height: h, progress: CGFloat($0) / 10, reduceMotion: false)
            }
            for i in 1..<bands.count {
                XCTAssertLessThanOrEqual(bands[i].width, bands[i - 1].width + 1e-5, "crop width not monotonic at w=\(w)")
                XCTAssertLessThanOrEqual(bands[i].height, bands[i - 1].height + 1e-5, "crop height not monotonic at w=\(w)")
            }
            if w >= 500 {
                XCTAssertLessThan(endBand.width, startBand.width - 0.05, "end crop should be closer at w=\(w)")
                assertClose(1 / 1.15, endBand.width, accuracy: 0.005)
                // Start framing is centred on bandCenterY before vertical clamping.
                assertClose(scene.bandCenterY, (startBand.top + startBand.bottom) / 2, accuracy: 0.005)
            }
            // End focus slides right/down toward boats and the path's end.
            let startCenterX = (startBand.left + startBand.right) / 2
            let endCenterX = (endBand.left + endBand.right) / 2
            XCTAssertGreaterThan(endCenterX, startCenterX, "end camera should pan right: \(startCenterX) → \(endCenterX)")
            XCTAssertTrue(endBand.left >= 0 && endBand.right <= 1)
        }
    }

    func testBandFloatMappingBitForBitAndCoreRadiusScalesWithWidthAndSize() {
        let scene = JourneySceneModel.self
        let band = scene.viewport(width: 1100, height: 495, progress: 0.5, reduceMotion: false)
        assertClose(0, band.screenX(band.left, width: 1100), accuracy: 0.001)
        assertClose(1100, band.screenX(band.right, width: 1100), accuracy: 0.001)
        assertClose(0, band.screenY(band.top, height: 495), accuracy: 0.001)
        assertClose(495, band.screenY(band.bottom, height: 495), accuracy: 0.001)
        // Band coordinates are deterministic and progress moves them smoothly.
        XCTAssertEqual(band, scene.viewport(width: 1100, height: 495, progress: 0.5, reduceMotion: false))
        XCTAssertNotEqual(band, scene.viewport(width: 1100, height: 495, progress: 0, reduceMotion: false))
        XCTAssertNotEqual(band, scene.viewport(width: 1100, height: 495, progress: 1, reduceMotion: false))
        // Degenerate sizes fall back to a fixed band.
        XCTAssertEqual(scene.visibleBand(width: 0, height: 0),
                       JourneySceneModel.Band(left: 0, top: 0.20, right: 1, bottom: 0.74))

        // Core radius: relative lantern size × card width (not card height) so
        // glows match the painted bowls at any card aspect.
        let big = scene.coreRadiusPx(size: scene.slots[0].size, cardWidth: 1100)
        let far = scene.coreRadiusPx(size: scene.slots[13].size, cardWidth: 1100)
        assertClose(33, big, accuracy: 0.01)
        XCTAssertGreaterThan(big, far * 10, "big \(big) far \(far)")
        XCTAssertGreaterThan(far, 0)
        assertClose(scene.coreRadiusPx(size: 0.5, cardWidth: 1100) * 2,
                    scene.coreRadiusPx(size: 0.5, cardWidth: 2200), accuracy: 0.01)
        XCTAssertEqual(0, scene.coreRadiusPx(size: 0, cardWidth: 1100))
    }

    func testAccessibilitySummaryAndHintDescribeTheScene() {
        let scene = JourneySceneModel.self
        XCTAssertEqual(
            scene.accessibilitySummary(lanternCount: 14, litCount: 4),
            "Shore trail with 14 lanterns, 4 lit for days you opened the Word; small flowers grow beside each lit lantern."
        )
        XCTAssertTrue(scene.accessibilitySummary(lanternCount: 14, litCount: 0).contains("none lit yet"))
        XCTAssertTrue(scene.accessibilitySummary(lanternCount: 14, litCount: 1)
            .contains("1 lit for a day you opened the Word"))
        XCTAssertTrue(scene.accessibilitySummary(lanternCount: 14, litCount: 14).contains("all 14 lit"))
        XCTAssertEqual(
            scene.accessibilitySummary(lanternCount: 1, litCount: 1),
            "Shore trail with 1 lantern, lit for a day you opened the Word; a small flower grows beside it."
        )
        XCTAssertTrue(scene.accessibilitySummary(lanternCount: 1, litCount: 0)
            .hasPrefix("Shore trail with 1 lantern, none lit yet"))

        let model = scene.build(days: days(read: [1, 4, 13]), readingDaysThisYear: 6)
        XCTAssertEqual(scene.accessibilitySummary(lanternCount: 14, litCount: 3), model.accessibilitySummary)
        XCTAssertTrue(scene.hintText().contains("14 days · each lantern is a day you opened the Word."))
        XCTAssertTrue(scene.hintText().contains("flower"))
        XCTAssertTrue(scene.hintText().contains("shore trail"))
    }

    func testReduceMotionSettingParsesSafely() {
        let scene = JourneySceneModel.self
        XCTAssertFalse(scene.reduceMotionFrom(settingsValue: nil, platformReduceMotion: false))
        XCTAssertTrue(scene.reduceMotionFrom(settingsValue: nil, platformReduceMotion: true))
        XCTAssertTrue(scene.reduceMotionFrom(settingsValue: "1", platformReduceMotion: false))
        XCTAssertTrue(scene.reduceMotionFrom(settingsValue: "true", platformReduceMotion: false))
        XCTAssertTrue(scene.reduceMotionFrom(settingsValue: "on", platformReduceMotion: false))
        XCTAssertTrue(scene.reduceMotionFrom(settingsValue: "YES", platformReduceMotion: false))
        XCTAssertFalse(scene.reduceMotionFrom(settingsValue: "0", platformReduceMotion: true))
        XCTAssertFalse(scene.reduceMotionFrom(settingsValue: "false", platformReduceMotion: true))
        XCTAssertFalse(scene.reduceMotionFrom(settingsValue: "off", platformReduceMotion: true))
        XCTAssertTrue(scene.reduceMotionFrom(settingsValue: "garbage", platformReduceMotion: true))
        XCTAssertFalse(scene.reduceMotionFrom(settingsValue: "", platformReduceMotion: false))
        XCTAssertTrue(scene.reduceMotionFrom(settingsValue: "  yes\n", platformReduceMotion: false))

        XCTAssertNil(scene.parseOptionalFlag(""))
        XCTAssertNil(scene.parseOptionalFlag("maybe"))
        XCTAssertNil(scene.parseOptionalFlag(nil))
        XCTAssertEqual(scene.parseOptionalFlag("1"), true)
        XCTAssertEqual(scene.parseOptionalFlag(" NO "), false)
    }
}
