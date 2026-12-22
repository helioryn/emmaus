import XCTest
@testable import Emmaus

/// Pure-model checks for the Swift port of the desktop Journey garden-path
/// scene (lanterns, plants, blooms, timing, band mapping and a11y text).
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

    func testSlotsAreCalibratedToPaintedLanternsAndInterpolatedBetweenThem() {
        let slots = JourneySceneModel.slots
        let scene = JourneySceneModel.self
        XCTAssertEqual(slots.count, 14)
        XCTAssertEqual(scene.paintedLanterns.count, 6)
        XCTAssertEqual(scene.paintedLanterns.map(\.slotIndex), [0, 2, 5, 8, 10, 13])
        XCTAssertEqual(scene.paintedLanterns.map(\.x), scene.paintedLanterns.map(\.x).sorted())

        // Painted anchors keep the measured art coordinates exactly.
        for anchor in scene.paintedLanterns {
            let slot = slots[anchor.slotIndex]
            XCTAssertTrue(slot.painted)
            XCTAssertEqual(slot.x, anchor.x)
            XCTAssertEqual(slot.y, anchor.y)
            XCTAssertEqual(slot.size, anchor.size)
        }

        // Every slot is on the picture, the path runs left to right, and slots are unique.
        for (i, slot) in slots.enumerated() {
            XCTAssertTrue(slot.x >= 0.02 && slot.x <= 0.98, "slot \(i) x \(slot.x)")
            XCTAssertTrue(slot.y >= 0.50 && slot.y <= 0.72, "slot \(i) y \(slot.y)")
            XCTAssertTrue(slot.size >= 0.15 && slot.size <= 1.0, "slot \(i) size \(slot.size)")
            if i > 0 {
                XCTAssertGreaterThan(slot.x, slots[i - 1].x, "slot \(i) should be right of \(i - 1)")
                XCTAssertGreaterThan(slot.x - slots[i - 1].x, 0.025, "slot \(i) gap")
            }
        }
        XCTAssertEqual(slots.filter(\.painted).count, 6)
        XCTAssertEqual(slots.filter { !$0.painted }.count, 8)

        // Interpolated slots sit between their bracketing painted anchors and are deterministic.
        for (i, slot) in slots.enumerated() where !slot.painted {
            let prev = scene.paintedLanterns.last { $0.slotIndex < i }!
            let next = scene.paintedLanterns.first { $0.slotIndex > i }!
            XCTAssertTrue(slot.x > prev.x && slot.x < next.x, "slot \(i) x \(slot.x) between \(prev.x) and \(next.x)")
            XCTAssertGreaterThanOrEqual(slot.size, min(prev.size, next.size) - 1e-5)
            XCTAssertLessThanOrEqual(slot.size, max(prev.size, next.size) + 1e-5)
            let minY = min(prev.y, next.y) - 0.004
            let maxY = max(prev.y, next.y) + 0.004
            XCTAssertTrue(slot.y >= minY && slot.y <= maxY, "slot \(i) y \(slot.y)")
        }
        // A few measured interpolation points (modulo the tiny deterministic wobble).
        assertClose(0.173, slots[1].x)
        assertClose(0.604966, slots[1].y, accuracy: 1e-5)
        assertClose(0.4625, slots[9].x)
        assertClose(0.624945, slots[9].y, accuracy: 1e-5)
        assertClose(0.6773333, slots[12].x, accuracy: 1e-5)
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
        XCTAssertEqual(model.plants.count, read.count)
        for slot in model.lanterns {
            if slot.lit {
                guard let plant = slot.plant else {
                    XCTFail("lit lantern \(slot.index) should grow a plant")
                    continue
                }
                XCTAssertTrue(plant.x >= 0.025 && plant.x <= 0.975, "plant x \(plant.x)")
                XCTAssertTrue(plant.y >= 0.56 && plant.y <= 0.732, "plant y \(plant.y)")
                XCTAssertTrue(plant.scale >= 0.60 && plant.scale <= 1.15, "plant scale \(plant.scale)")
                XCTAssertTrue(plant.lean >= -14 && plant.lean <= 14, "plant lean \(plant.lean)")
                XCTAssertTrue(plant.phase >= 0 && plant.phase <= JourneySceneModel.tau, "plant phase \(plant.phase)")
                // The plant sits beside its lantern, not on top of it, and below the glass.
                XCTAssertGreaterThanOrEqual(abs(plant.x - slot.x), 0.010, "plant offset for slot \(slot.index)")
                XCTAssertGreaterThan(plant.y, slot.y, "plant base below the glass for slot \(slot.index)")
                XCTAssertEqual(plant, again.lanterns[slot.index].plant)
            } else {
                XCTAssertNil(slot.plant, "unlit lantern \(slot.index) should not grow a plant")
            }
        }

        // Kinds vary across all fourteen lit slots (no single repeated sprite).
        let all = JourneySceneModel.build(days: days(read: Set(0..<14)), readingDaysThisYear: 0)
        XCTAssertGreaterThanOrEqual(Set(all.plants.map(\.kind)).count, 3)
        for kind in JourneySceneModel.PlantKind.allCases {
            XCTAssertTrue(all.plants.contains { $0.kind == kind }, "missing \(kind)")
        }
    }

    func testPlantsStayClearOfNeighbouringLanternsAndEachOther() {
        // Review fix: plants keep at least a small gap from every other lantern
        // (desktop's slot-9 flower previously overlapped painted lantern 10)
        // and from each other when every slot is lit.
        let all = JourneySceneModel.build(days: days(read: Set(0..<14)), readingDaysThisYear: 0)
        let slots = JourneySceneModel.slots
        XCTAssertEqual(all.plants.count, 14)
        for (i, plant) in all.plants.enumerated() {
            let nearestLantern = (0..<slots.count)
                .filter { $0 != i }
                .map { abs(plant.x - slots[$0].x) }
                .min() ?? 1
            XCTAssertGreaterThanOrEqual(nearestLantern, 0.0135,
                                        "slot \(i) plant at \(plant.x) too close to a neighbour lantern")
        }
        for i in 0..<all.plants.count {
            for j in (i + 1)..<all.plants.count {
                let gap = abs(all.plants[i].x - all.plants[j].x)
                XCTAssertGreaterThanOrEqual(gap, 0.0135, "plants \(i) and \(j) overlap")
            }
        }
        // Plant targets are independent of which lanterns are lit, so the
        // same spots are reused every day.
        let partial = JourneySceneModel.build(days: days(read: [9]), readingDaysThisYear: 0)
        XCTAssertEqual(partial.plants.count, 1)
        XCTAssertEqual(partial.plants[0], all.plants[9])
        XCTAssertGreaterThanOrEqual(abs(all.plants[9].x - slots[10].x), 0.0135)
    }

    func testGlowPhasesAreDeterministicAndSpreadOut() {
        let model = JourneySceneModel.build(days: days(read: []), readingDaysThisYear: 0)
        let phases = model.lanterns.map(\.glowPhase)
        XCTAssertTrue(phases.allSatisfy { $0 >= 0 && $0 <= JourneySceneModel.tau + 1e-4 })
        XCTAssertGreaterThanOrEqual(Set(phases.map { Int($0 * 1_000_000) }).count, 10)
        XCTAssertNotEqual(phases.first, phases.last)
        XCTAssertEqual(phases, JourneySceneModel.build(days: days(read: []), readingDaysThisYear: 0).lanterns.map(\.glowPhase))
    }

    func testExtraBloomsAreCappedDeterministicAndOnlyAdd() {
        XCTAssertTrue(JourneySceneModel.blooms(0).isEmpty)
        XCTAssertTrue(JourneySceneModel.blooms(-4).isEmpty)
        let five = JourneySceneModel.blooms(5)
        let twenty = JourneySceneModel.blooms(20)
        XCTAssertEqual(five.count, 5)
        XCTAssertEqual(twenty.count, 20)
        XCTAssertEqual(JourneySceneModel.blooms(21).count, 20)
        XCTAssertEqual(JourneySceneModel.blooms(400).count, 20)
        // More days read only adds blooms; the earlier ones stay put.
        XCTAssertEqual(Array(twenty.prefix(5)), five)
        XCTAssertEqual(twenty, JourneySceneModel.blooms(20))
        XCTAssertEqual(Set(twenty.map(\.spot)).count, 20)
        for bloom in twenty {
            XCTAssertTrue(bloom.x >= 0.02 && bloom.x <= 0.98, "bloom x \(bloom.x)")
            XCTAssertTrue(bloom.y >= 0.60 && bloom.y <= 0.728, "bloom y \(bloom.y)")
            XCTAssertTrue(bloom.scale >= 0.52 && bloom.scale <= 0.86, "bloom scale \(bloom.scale)")
            XCTAssertTrue(bloom.phase >= 0 && bloom.phase <= JourneySceneModel.tau)
        }
        let model = JourneySceneModel.build(days: days(read: [13]), readingDaysThisYear: 33)
        XCTAssertEqual(model.blooms.count, 20)
        XCTAssertEqual(model.byYear, 33)
        XCTAssertEqual(JourneySceneModel.build(days: [], readingDaysThisYear: -5).byYear, 0)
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

    func testBannerHeightIsResponsiveAndBandMappingKeepsLanternsInFrame() {
        let scene = JourneySceneModel.self
        let wide = scene.bannerHeight(width: 1100)
        XCTAssertTrue(wide >= 170 && wide <= 185, "1100pt banner should be about 180pt tall, was \(wide)")
        let large = scene.bannerHeight(width: 1440)
        XCTAssertTrue(large >= 220 && large <= 235, "1440pt banner should be about 225pt tall, was \(large)")
        XCTAssertEqual(scene.bannerHeight(width: 500), scene.minBannerHeight)
        XCTAssertEqual(scene.bannerHeight(width: 0), scene.minBannerHeight)
        XCTAssertEqual(scene.bannerHeight(width: 4000), scene.maxBannerHeight)
        let heights = [600, 800, 1000, 1100, 1200, 1440].map { scene.bannerHeight(width: CGFloat($0)) }
        XCTAssertEqual(heights, heights.sorted())
        XCTAssertTrue(heights.allSatisfy { $0 >= scene.minBannerHeight && $0 <= scene.maxBannerHeight })

        // At every width the visible band keeps all fourteen lanterns and their plants inside the strip.
        let model = scene.build(days: days(read: Set(0..<14)), readingDaysThisYear: 20)
        for width in [CGFloat(560), 760, 900, 1100, 1280, 1440, 390] {
            let height = scene.bannerHeight(width: width)
            let band = scene.visibleBand(width: width, height: height)
            XCTAssertTrue(band.top >= 0 && band.bottom <= 1, "band \(band) at w=\(width)")
            assertClose(0.56, (band.top + band.bottom) / 2, accuracy: 1e-4)
            assertClose(height * scene.sourceAspect / width, band.height, accuracy: 1e-3)
            for slot in model.lanterns {
                XCTAssertTrue(band.contains(slot.y, margin: 0.015), "slot \(slot.x),\(slot.y) outside \(band) at w=\(width)")
                let sy = band.screenY(slot.y, height: height)
                let sx = band.screenX(slot.x, width: width)
                XCTAssertTrue(sy >= 0 && sy <= height, "screen y \(sy) at w=\(width)")
                XCTAssertTrue(sx >= 0 && sx <= width, "screen x \(sx) at w=\(width)")
            }
            for plant in model.plants {
                let base = band.screenY(plant.y, height: height)
                XCTAssertTrue(base >= 0 && base <= height, "plant base \(base) at w=\(width) band \(band)")
            }
            for bloom in scene.blooms(20) {
                XCTAssertTrue(band.contains(bloom.y, margin: 0.008), "bloom \(bloom.y) outside \(band) at w=\(width)")
            }
        }

        // Very wide, height-capped banners shift the crop down instead of clipping lanterns.
        for width in [CGFloat(1800), 2400, 3200, 4000] {
            let height = scene.bannerHeight(width: width)
            let expectedHeight = min(scene.maxBannerHeight, width * scene.bannerHeightRatio)
            assertClose(expectedHeight, height, accuracy: 0.01)
            let band = scene.visibleBand(width: width, height: height)
            XCTAssertLessThanOrEqual(band.bottom, 0.7468, "band bottom \(band.bottom) at w=\(width)")
            XCTAssertTrue(band.top >= 0.37 || width > 3000, "band top \(band.top) at w=\(width)")
            for slot in model.lanterns {
                XCTAssertTrue(band.contains(slot.y, margin: 0.012), "wide slot \(slot.x),\(slot.y) outside \(band) at w=\(width)")
            }
            for bloom in scene.blooms(20) {
                XCTAssertTrue(band.contains(bloom.y, margin: 0.005), "wide bloom \(bloom.y) outside \(band) at w=\(width)")
            }
        }

        // Centred band: the middle of the panorama maps to the middle of the banner at 1100×176.
        let band = scene.visibleBand(width: 1100, height: 176)
        assertClose(88, band.screenY(0.56, height: 176), accuracy: 0.01)
        assertClose(0, band.screenY(band.top, height: 176), accuracy: 0.01)
        assertClose(176, band.screenY(band.bottom, height: 176), accuracy: 0.01)
        assertClose(0.5 * 1100, band.screenX(0.5, width: 1100), accuracy: 0.01)
        XCTAssertEqual(scene.visibleBand(width: 0, height: 0), JourneySceneModel.Band(top: 0.37, bottom: 0.75))

        // The big foreground lantern is bigger than the tiny mid-path lanterns.
        let big = scene.coreRadiusPx(size: scene.slots[0].size, bannerHeight: 180)
        let small = scene.coreRadiusPx(size: scene.slots[2].size, bannerHeight: 180)
        XCTAssertGreaterThan(big, small * 3)
        XCTAssertGreaterThan(small, 0)
    }

    func testProceduralPostsStayInsideBannerAndAreNotClipped() {
        let scene = JourneySceneModel.self
        let model = scene.build(days: days(read: []), readingDaysThisYear: 0)
        var worstRatio: CGFloat = 0
        var worstWidth: CGFloat = 0
        var worstSlot: Int?
        var minPostBelowBody = CGFloat.greatestFiniteMagnitude

        // Cover phone width through ultrawide, including the height-capped bands.
        for width in stride(from: CGFloat(320), through: 4000, by: 1) {
            let height = scene.bannerHeight(width: width)
            let band = scene.visibleBand(width: width, height: height)
            var drewAtLeastOne = false
            for slot in model.lanterns where !slot.painted {
                let cy = band.screenY(slot.y, height: height)
                let core = scene.coreRadiusPx(size: slot.size, bannerHeight: height)
                let start = cy + core * 1.15
                let bottom = scene.postBottomY(centerY: cy, core: core, bannerHeight: height)
                XCTAssertLessThanOrEqual(bottom, height * scene.postBottomFraction + 0.0001,
                                         "post bottom \(bottom) beyond clamp at w=\(width)")
                if bottom > start {
                    drewAtLeastOne = true
                    minPostBelowBody = min(minPostBelowBody, bottom - start)
                    // Renderer transform: 4% overscan about the banner centre,
                    // plus worst-case 1.8% hover parallax, plus the round line
                    // cap extending half the stroke width past the endpoint.
                    let strokeWidth = max(core * 0.22, 1.2)
                    let onScreen = height / 2
                        + (bottom - height / 2) * scene.bannerOverscan
                        + height * 0.018 * scene.bannerOverscan
                        + strokeWidth / 2 * scene.bannerOverscan
                    XCTAssertLessThan(onScreen, height,
                                      "post incl. cap clips at w=\(width) slot \(slot.index): \(onScreen) > \(height)")
                    let ratio = onScreen / height
                    if ratio > worstRatio {
                        worstRatio = ratio
                        worstWidth = width
                        worstSlot = slot.index
                    }
                }
            }
            XCTAssertTrue(drewAtLeastOne, "expected procedural posts to draw at w=\(width)")
        }
        // Matches the desktop/Android inset safety (≈0.9999 of the banner).
        XCTAssertLessThan(worstRatio, 0.99995,
                          "worst post ratio \(worstRatio) at w=\(worstWidth) slot \(String(describing: worstSlot))")
        // The clamp never shortens a post above the lantern body at any width.
        XCTAssertGreaterThan(minPostBelowBody, 0, "post must extend below the lantern body")

        // Slot 12 (procedural, right before painted lantern 13) used to clip at
        // the banner bottom; with the clamp it still draws a visible post.
        let height = scene.bannerHeight(width: 1100)
        let band = scene.visibleBand(width: 1100, height: height)
        let slot = model.lanterns[12]
        let cy = band.screenY(slot.y, height: height)
        let core = scene.coreRadiusPx(size: slot.size, bannerHeight: height)
        let start = cy + core * 1.15
        XCTAssertGreaterThan(cy + core * 4.4, height, "slot 12 should need the clamp at 1100")
        let clamped = scene.postBottomY(centerY: cy, core: core, bannerHeight: height)
        XCTAssertGreaterThan(clamped, start)
        XCTAssertLessThanOrEqual(clamped, height * scene.postBottomFraction + 0.0001)
        let capEnd = height / 2
            + (clamped - height / 2) * scene.bannerOverscan
            + height * 0.018 * scene.bannerOverscan
            + max(core * 0.22, 1.2) / 2 * scene.bannerOverscan
        XCTAssertLessThan(capEnd, height, "slot 12 post plus cap must stay inside the banner")
    }

    func testAccessibilitySummaryAndHintDescribeTheScene() {
        let scene = JourneySceneModel.self
        XCTAssertEqual(
            scene.accessibilitySummary(lanternCount: 14, litCount: 4),
            "Garden path with 14 lanterns, 4 lit for days you opened the Word; small flowers grow beside each lit lantern."
        )
        XCTAssertTrue(scene.accessibilitySummary(lanternCount: 14, litCount: 0).contains("none lit yet"))
        XCTAssertEqual(
            scene.accessibilitySummary(lanternCount: 14, litCount: 1),
            "Garden path with 14 lanterns, 1 lit for a day you opened the Word; a small flower grows beside it."
        )
        XCTAssertTrue(scene.accessibilitySummary(lanternCount: 14, litCount: 14)
            .contains("all 14 lit for the days you opened the Word"))
        XCTAssertEqual(
            scene.accessibilitySummary(lanternCount: 1, litCount: 1),
            "Garden path with 1 lantern, lit for a day you opened the Word; a small flower grows beside it."
        )
        XCTAssertTrue(scene.accessibilitySummary(lanternCount: 1, litCount: 0).hasPrefix("Garden path with 1 lantern, none lit yet"))

        let model = scene.build(days: days(read: [1, 4, 13]), readingDaysThisYear: 6)
        XCTAssertEqual(scene.accessibilitySummary(lanternCount: 14, litCount: 3), model.accessibilitySummary)
        XCTAssertEqual(
            model.accessibilitySummary,
            "Garden path with 14 lanterns, 3 lit for days you opened the Word; small flowers grow beside each lit lantern."
        )
        XCTAssertTrue(scene.hintText().contains("14 days · each lantern is a day you opened the Word."))
        XCTAssertTrue(scene.hintText().contains("small blooms along the path"))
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
