package com.btaylor.emmaus.desktop

import com.btaylor.emmaus.data.ActivityDay
import java.time.LocalDate
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopJourneySceneTest {
    private val today = LocalDate.of(2026, 12, 21)

    /** Fourteen days ending today; [read] holds indices where 0 = oldest, 13 = today. */
    private fun days(read: Set<Int>): List<ActivityDay> =
        (0 until DesktopJourneyScene.SLOT_COUNT).map { i ->
            ActivityDay(today.minusDays((13 - i).toLong()), i in read)
        }

    private fun assertClose(expected: Float, actual: Float, tolerance: Float = 1e-4f) {
        assertTrue(abs(expected - actual) <= tolerance, "expected $expected but was $actual")
    }

    @Test
    fun slotsAreCalibratedToPaintedLanternsAndInterpolatedBetweenThem() {
        val scene = DesktopJourneyScene
        val slots = scene.slots
        assertEquals(14, slots.size)
        assertEquals(6, scene.paintedLanterns.size)
        assertEquals(listOf(0, 2, 5, 8, 10, 13), scene.paintedLanterns.map { it.slotIndex })
        assertEquals(scene.paintedLanterns.map { it.x }, scene.paintedLanterns.map { it.x }.sorted())

        // Painted anchors keep the measured art coordinates exactly.
        for (anchor in scene.paintedLanterns) {
            val slot = slots[anchor.slotIndex]
            assertTrue(slot.painted)
            assertEquals(anchor.x, slot.x)
            assertEquals(anchor.y, slot.y)
            assertEquals(anchor.size, slot.size)
        }

        // Every slot is on the picture, the path runs left to right, and slots are unique.
        for (i in slots.indices) {
            val slot = slots[i]
            assertTrue(slot.x in 0.02f..0.98f, "slot $i x ${slot.x}")
            assertTrue(slot.y in 0.50f..0.72f, "slot $i y ${slot.y}")
            assertTrue(slot.size in 0.15f..1.0f, "slot $i size ${slot.size}")
            if (i > 0) {
                assertTrue(slots[i].x > slots[i - 1].x, "slot $i should be right of ${i - 1}")
                assertTrue(slots[i].x - slots[i - 1].x > 0.025f)
            }
        }
        assertEquals(6, slots.count { it.painted })
        assertEquals(8, slots.count { !it.painted })

        // Interpolated slots sit between their bracketing painted anchors and are deterministic.
        for (i in slots.indices) {
            val slot = slots[i]
            if (slot.painted) continue
            val prev = scene.paintedLanterns.last { it.slotIndex < i }
            val next = scene.paintedLanterns.first { it.slotIndex > i }
            assertTrue(slot.x > prev.x && slot.x < next.x, "slot $i x ${slot.x} between ${prev.x} and ${next.x}")
            assertTrue(slot.size >= minOf(prev.size, next.size) - 1e-5f && slot.size <= maxOf(prev.size, next.size) + 1e-5f, "slot $i size ${slot.size}")
            val minY = minOf(prev.y, next.y) - 0.004f
            val maxY = maxOf(prev.y, next.y) + 0.004f
            assertTrue(slot.y in minY..maxY, "slot $i y ${slot.y} between ${prev.y} and ${next.y}")
        }
        assertEquals(slots, DesktopJourneyScene.slots)
    }

    @Test
    fun recentDaysBecomeLanternsOldestToToday() {
        val model = DesktopJourneyScene.build(days(setOf(1, 4, 13)), readingDaysThisYear = 9)
        assertEquals(14, model.lanternCount)
        assertEquals(3, model.litCount)
        assertEquals(listOf(1, 4, 13), model.lanterns.filter { it.lit }.map { it.index })
        // Oldest day is the first lantern, today is the last.
        assertEquals(today.minusDays(13), model.lanterns.first().date)
        assertEquals(today, model.lanterns.last().date)
        for (i in model.lanterns.indices) {
            assertEquals(i, model.lanterns[i].index)
            assertEquals(today.minusDays((13 - i).toLong()), model.lanterns[i].date)
        }
        assertEquals(model, DesktopJourneyScene.build(days(setOf(1, 4, 13)), readingDaysThisYear = 9))
    }

    @Test
    fun latestLanternIsTodayAtBothEdges() {
        // Nothing read in the window: fourteen unlit lanterns, today is still the latest slot.
        val empty = DesktopJourneyScene.build(days(emptySet()), readingDaysThisYear = 0)
        assertEquals(0, empty.litCount)
        assertFalse(empty.latestLit)
        assertEquals(listOf(13), empty.lanterns.filter { it.isLatest }.map { it.index })
        assertFalse(empty.lanterns[13].lit)
        assertTrue(empty.lanterns.all { it.plant == null })

        // Only the oldest day read: the start lantern is lit, but today's lantern is not.
        val oldestOnly = DesktopJourneyScene.build(days(setOf(0)), readingDaysThisYear = 1)
        assertEquals(1, oldestOnly.litCount)
        assertTrue(oldestOnly.lanterns[0].lit)
        assertFalse(oldestOnly.lanterns[13].lit)
        assertFalse(oldestOnly.latestLit)
        assertNotNull(oldestOnly.lanterns[0].plant)
        assertNull(oldestOnly.lanterns[13].plant)

        // Only today read: the latest lantern is lit (and only that one).
        val todayOnly = DesktopJourneyScene.build(days(setOf(13)), readingDaysThisYear = 1)
        assertEquals(1, todayOnly.litCount)
        assertTrue(todayOnly.latestLit)
        assertTrue(todayOnly.lanterns[13].lit)
        assertTrue(todayOnly.lanterns.take(13).none { it.lit || it.isLatest })

        // All fourteen read.
        val all = DesktopJourneyScene.build(days((0 until 14).toSet()), readingDaysThisYear = 14)
        assertEquals(14, all.litCount)
        assertTrue(all.latestLit)
        assertEquals(14, all.plants.size)

        // Short windows are right-aligned so today stays on the last lantern.
        val oneDay = DesktopJourneyScene.build(listOf(ActivityDay(today, true)), readingDaysThisYear = 1)
        assertEquals(14, oneDay.lanternCount)
        assertEquals(1, oneDay.litCount)
        assertTrue(oneDay.lanterns[13].lit && oneDay.lanterns[13].isLatest)
        assertEquals(today, oneDay.lanterns[13].date)
        assertTrue(oneDay.lanterns.take(13).all { !it.lit && it.date == null })

        // Empty window: still fourteen unlit lanterns; longer windows keep the last fourteen days.
        val none = DesktopJourneyScene.build(emptyList(), readingDaysThisYear = 0)
        assertEquals(14, none.lanternCount)
        assertEquals(0, none.litCount)
        val twenty = (0 until 20).map { ActivityDay(today.minusDays((19 - it).toLong()), true) }
        val longWindow = DesktopJourneyScene.build(twenty, readingDaysThisYear = 20)
        assertEquals(today.minusDays(13), longWindow.lanterns.first().date)
        assertEquals(today, longWindow.lanterns.last().date)
    }

    @Test
    fun plantsSproutOnlyBesideLitLanternsAndAreDeterministic() {
        val read = setOf(0, 2, 5, 8, 10, 13)
        val model = DesktopJourneyScene.build(days(read), readingDaysThisYear = 0)
        val again = DesktopJourneyScene.build(days(read), readingDaysThisYear = 0)
        assertEquals(model, again)
        for (slot in model.lanterns) {
            if (slot.lit) {
                val plant = assertNotNull(slot.plant, "lit lantern ${slot.index} should grow a plant")
                assertTrue(plant.x in 0.025f..0.975f, "plant x ${plant.x}")
                assertTrue(plant.y in 0.56f..0.732f, "plant y ${plant.y}")
                assertTrue(plant.scale in 0.60f..1.15f, "plant scale ${plant.scale}")
                assertTrue(plant.lean in -14f..14f, "plant lean ${plant.lean}")
                assertTrue(plant.phase in 0f..DesktopJourneyScene.TAU, "plant phase ${plant.phase}")
                // The plant sits beside its lantern, not on top of it.
                assertTrue(abs(plant.x - slot.x) > 0.008f, "plant offset for slot ${slot.index}")
                assertTrue(plant.y > slot.y, "plant base below the glass for slot ${slot.index}")
                assertEquals(plant, again.lanterns[slot.index].plant)
            } else {
                assertNull(slot.plant, "unlit lantern ${slot.index} should not grow a plant")
            }
        }
        assertEquals(read.size, model.plants.size)

        // Kinds vary across all fourteen lit slots (no single repeated sprite).
        val all = DesktopJourneyScene.build(days((0 until 14).toSet()), readingDaysThisYear = 0)
        val kinds = all.plants.map { it.kind }.distinct()
        assertTrue(kinds.size >= 3, "expected varied plant kinds, got $kinds")
        assertTrue(PlantKind.entries.all { kind -> all.plants.any { it.kind == kind } })
    }

    @Test
    fun plantsStayClearOfNeighbouringLanterns() {
        val model = DesktopJourneyScene.build(days((0 until 14).toSet()), readingDaysThisYear = 0)
        for (slot in model.lanterns) {
            val plant = assertNotNull(slot.plant, "slot ${slot.index} should have a plant")
            for (other in model.lanterns) {
                if (other.index == slot.index) continue
                val plantGap = abs(plant.x - other.x)
                val ownGap = abs(slot.x - other.x)
                val wanted = minOf(ownGap, DesktopJourneyScene.PLANT_LANTERN_CLEARANCE * other.size)
                assertTrue(
                    plantGap >= wanted - 1e-4f,
                    "slot ${slot.index} plant ${plant.x} too close to lantern ${other.index} at ${other.x}"
                )
            }
        }
        // Slot 9's plant no longer lands on the mid lantern (slot 10), and slot
        // 10's plant uses the open side to the right instead of crowding slot 9.
        val slot9 = model.lanterns[9]
        val slot10 = model.lanterns[10]
        val plant9 = assertNotNull(slot9.plant, "slot 9 should have a plant")
        val plant10 = assertNotNull(slot10.plant, "slot 10 should have a plant")
        assertTrue(plant9.x < slot9.x, "slot 9 plant should sit on the left of its lantern, was ${plant9.x}")
        assertTrue(plant10.x > slot10.x, "slot 10 plant should sit on the right of its lantern, was ${plant10.x}")
        assertTrue(
            abs(plant9.x - slot10.x) > abs(slot9.x - slot10.x),
            "slot 9 plant ${plant9.x} should be further from lantern 10 than slot 9 (${slot9.x})"
        )
        // Side selection and clearance are deterministic across rebuilds.
        val again = DesktopJourneyScene.build(days((0 until 14).toSet()), readingDaysThisYear = 0)
        assertEquals(model.plants, again.plants)
        assertEquals(plant9, again.lanterns[9].plant)
        assertEquals(plant10, again.lanterns[10].plant)
        for (slot in model.lanterns) {
            val plant = slot.plant ?: continue
            val side = if (plant.x < slot.x) "left" else "right"
            assertEquals(side, if (again.lanterns[slot.index].plant!!.x < again.lanterns[slot.index].x) "left" else "right")
        }
    }

    @Test
    fun proceduralLanternPostsStayInsideTheBanner() {
        val scene = DesktopJourneyScene
        // Slot 12's post used to clip a couple of pixels at the bottom (PR #60 review).
        val width = 1100f
        val height = 176f
        val band = scene.visibleBand(width, height)
        val slot = scene.slots[12]
        val cy = band.screenY(slot.y, height)
        val core = scene.coreRadiusPx(slot.size, height)
        val rawEnd = cy + core * scene.POST_LENGTH_RATIO
        assertTrue(rawEnd > height, "expected slot 12 post to exceed the banner before clamping, was $rawEnd")

        // Mirrors drawJourneyScene's 4% overscan + worst-case hover parallax.
        fun worstCaseScreenY(y: Float, h: Float): Float =
            h / 2f + (y - h / 2f) * 1.04f + 0.018f * 1.04f * h

        for (w in listOf(320f, 360f, 600f, 1100f, 1280f, 1440f, 2400f, 4000f)) {
            val h = scene.bannerHeightDp(w)
            val b = scene.visibleBand(w, h)
            for (s in scene.slots) {
                val screenY = b.screenY(s.y, h)
                val radius = scene.coreRadiusPx(s.size, h)
                // The shared clamp never passes the banner bottom.
                val end = scene.proceduralPostEndY(screenY, radius, h)
                assertTrue(end <= h * 0.992f + 1e-3f, "post end $end past banner $h at w=$w")
                assertTrue(end <= h, "post end $end at w=$w")
                // With the UI's overscan inset, the post also stays on screen after the transform.
                val clampedForScene = scene.proceduralPostEndY(
                    screenY, radius, h * scene.POST_VISIBLE_HEIGHT_RATIO
                )
                val onScreen = worstCaseScreenY(clampedForScene, h)
                assertTrue(onScreen <= h + 1e-3f, "post on-screen end $onScreen past banner $h at w=$w")
                // The clamp still leaves a post below the lantern body.
                assertTrue(
                    clampedForScene > screenY + radius * 1.15f,
                    "post too short at w=$w slot x=${s.x}: $clampedForScene"
                )
            }
        }
    }

    @Test
    fun glowPhasesAreDeterministicAndSpreadOut() {
        val model = DesktopJourneyScene.build(days(emptySet()), readingDaysThisYear = 0)
        val phases = model.lanterns.map { it.glowPhase }
        assertTrue(phases.all { it >= 0f && it < DesktopJourneyScene.TAU + 1e-4f }, "phases $phases")
        assertTrue(phases.distinct().size >= 10, "expected staggered glow phases, got $phases")
        assertNotEquals(phases.first(), phases.last())
        assertEquals(phases, DesktopJourneyScene.build(days(emptySet()), readingDaysThisYear = 0).lanterns.map { it.glowPhase })
    }

    @Test
    fun extraBloomsAreCappedDeterministicAndOnlyAdd() {
        val scene = DesktopJourneyScene
        assertTrue(scene.blooms(0).isEmpty())
        assertTrue(scene.blooms(-4).isEmpty())

        val five = scene.blooms(5)
        val twenty = scene.blooms(20)
        assertEquals(5, five.size)
        assertEquals(20, twenty.size)
        assertEquals(20, scene.blooms(21).size)
        assertEquals(20, scene.blooms(400).size)
        // More days read only adds blooms; the earlier ones stay put.
        assertEquals(five, twenty.take(5))
        assertEquals(twenty, scene.blooms(20))
        assertEquals(20, twenty.map { it.spot }.distinct().size)
        for (bloom in twenty) {
            assertTrue(bloom.x in 0.02f..0.98f, "bloom x ${bloom.x}")
            assertTrue(bloom.y in 0.60f..0.728f, "bloom y ${bloom.y}")
            assertTrue(bloom.scale in 0.52f..0.86f, "bloom scale ${bloom.scale}")
            assertTrue(bloom.phase in 0f..scene.TAU)
        }
        val model = scene.build(days(setOf(13)), readingDaysThisYear = 33)
        assertEquals(20, model.blooms.size)
        assertEquals(33, model.byYear)
    }

    @Test
    fun litLanternsFlickerAndTodayBreathesWhileUnlitStayDark() {
        val model = DesktopJourneyScene.build(days(setOf(0, 13)), readingDaysThisYear = 2)
        val unlit = model.lanterns[5]
        val normal = model.lanterns[0]
        val latest = model.lanterns[13]
        assertFalse(unlit.lit)
        assertFalse(normal.isLatest)
        assertTrue(latest.isLatest)

        // Unlit lanterns never glow, animated or not.
        for (t in listOf(0f, 0.7f, 4.2f)) {
            assertEquals(0f, DesktopJourneyScene.glowIntensity(unlit, t, reduceMotion = false))
            assertEquals(0f, DesktopJourneyScene.glowIntensity(unlit, t, reduceMotion = true))
        }

        // A normal lit lantern flickers gently within bounds.
        val normalSamples = (0 until 40).map { DesktopJourneyScene.glowIntensity(normal, it * 0.13f, false) }
        assertTrue(normalSamples.all { it in 0.7f..1.0f }, "normal samples $normalSamples")
        assertTrue(normalSamples.distinct().size > 10, "normal lantern should flicker")
        assertNotEquals(
            DesktopJourneyScene.glowIntensity(normal, 0f, false),
            DesktopJourneyScene.glowIntensity(normal, 0.8f, false)
        )

        // Today's lantern uses a slower pulse that visibly dips and rises.
        val latestSamples = (0 until 40).map { DesktopJourneyScene.glowIntensity(latest, it * 0.13f, false) }
        assertTrue(latestSamples.all { it in 0.5f..1.0f }, "latest samples $latestSamples")
        assertTrue(latestSamples.max() - latestSamples.min() > 0.25f, "today's lantern should blink")
        assertNotEquals(
            DesktopJourneyScene.glowIntensity(latest, 0f, false),
            DesktopJourneyScene.glowIntensity(latest, 1.6f, false)
        )

        // Reduced motion holds every lit lantern at a steady glow.
        for (t in listOf(0f, 1.6f, 9.9f)) {
            assertEquals(1f, DesktopJourneyScene.glowIntensity(normal, t, reduceMotion = true))
            assertEquals(1f, DesktopJourneyScene.glowIntensity(latest, t, reduceMotion = true))
        }
    }

    @Test
    fun plantsGrowStaggeredOnOpenAndStaticallyWhenMotionIsReduced() {
        val scene = DesktopJourneyScene
        // Nothing has sprouted at the first frame; staggered slots wait their turn.
        for (i in 0 until 14) {
            assertEquals(0f, scene.growthProgress(i, 0f, reduceMotion = false), "slot $i at t=0")
            assertEquals(1f, scene.growthProgress(i, 0f, reduceMotion = true), "slot $i reduced at t=0")
            assertEquals(1f, scene.growthProgress(i, 50f, reduceMotion = false), "slot $i settled")
        }
        // Earlier lanterns start before later ones.
        assertTrue(scene.growthProgress(0, 0.4f, false) > 0f)
        assertEquals(0f, scene.growthProgress(5, 0.4f, false))
        assertEquals(0f, scene.growthProgress(13, 0.4f, false))
        // Growth eases in, overshoots slightly, then settles at full size without dipping early.
        val samples = (0..40).map { scene.growthProgress(0, it * 0.04f, false) }
        val overshootAt = samples.indexOfFirst { it >= 1f }
        assertTrue(overshootAt > 0, "growth should reach full size $samples")
        assertTrue(
            samples.take(overshootAt + 1).zipWithNext().all { (a, b) -> b >= a - 1e-4f },
            "growth should rise until the overshoot $samples"
        )
        assertTrue(samples.any { it > 1.0f }, "growth should overshoot slightly $samples")
        assertTrue(samples.all { it <= 1.08f }, "overshoot should stay gentle $samples")
        assertTrue(samples.last() == 1f)

        // Extra blooms grow after the lantern plants, with the same reduced-motion guarantee.
        assertEquals(0f, scene.bloomGrowth(0, 0f, false))
        assertEquals(1f, scene.bloomGrowth(19, 50f, false))
        assertEquals(1f, scene.bloomGrowth(7, 0f, true))
        assertTrue(scene.bloomGrowth(0, 1.0f, false) > scene.bloomGrowth(10, 1.0f, false))
    }

    @Test
    fun motesAndHoverParallaxRespectReducedMotion() {
        val scene = DesktopJourneyScene
        assertEquals(DesktopJourneyScene.MOTE_COUNT, scene.motes.size)
        assertTrue(scene.motes.map { it.x to it.y }.distinct().size >= 8)
        for (mote in scene.motes) {
            val (x0, y0) = scene.motePosition(mote, 0f, reduceMotion = false)
            assertTrue(x0 in 0f..1f && y0 in 0.04f..0.96f)
            val (x1, y1) = scene.motePosition(mote, 6f, reduceMotion = false)
            assertTrue(x1 in 0f..1f && y1 in 0.04f..0.96f)
            // Reduced motion pins each mote exactly in place.
            assertEquals(mote.x, scene.motePosition(mote, 0f, true).first)
            assertEquals(mote.y, scene.motePosition(mote, 0f, true).second)
            assertEquals(scene.motePosition(mote, 0f, true), scene.motePosition(mote, 40f, true))
        }
        assertTrue(scene.motes.any { scene.motePosition(it, 6f, false) != scene.motePosition(it, 0f, false) })
        val alpha0 = scene.moteAlpha(scene.motes[0], 0f, false)
        val alpha1 = scene.moteAlpha(scene.motes[0], 2.4f, false)
        assertNotEquals(alpha0, alpha1)
        assertTrue(scene.moteAlpha(scene.motes[0], 0f, true) in 0.1f..0.6f)

        assertEquals(0f to 0f, scene.parallaxShift(0.8f, -0.6f, reduceMotion = true))
        assertEquals(0.8f to -0.6f, scene.parallaxShift(0.8f, -0.6f, reduceMotion = false))
        assertEquals(1f to -1f, scene.parallaxShift(2f, -2f, reduceMotion = false))
    }

    @Test
    fun bannerHeightIsResponsiveAndBandMappingKeepsLanternsInFrame() {
        val scene = DesktopJourneyScene
        val wide = scene.bannerHeightDp(1100f)
        assertTrue(wide in 170f..185f, "1100dp banner should be about 180dp tall, was $wide")
        val large = scene.bannerHeightDp(1440f)
        assertTrue(large in 220f..235f, "1440dp banner should be about 225dp tall, was $large")
        assertEquals(DesktopJourneyScene.MIN_BANNER_HEIGHT_DP, scene.bannerHeightDp(500f))
        assertEquals(DesktopJourneyScene.MAX_BANNER_HEIGHT_DP, scene.bannerHeightDp(4000f))
        val heights = listOf(600, 800, 1000, 1100, 1200, 1440).map { scene.bannerHeightDp(it.toFloat()) }
        assertEquals(heights.sorted(), heights)
        assertTrue(heights.all { it in DesktopJourneyScene.MIN_BANNER_HEIGHT_DP..DesktopJourneyScene.MAX_BANNER_HEIGHT_DP })

        // At every width the visible band keeps all fourteen lanterns and their plants inside the strip.
        for (width in listOf(560f, 760f, 900f, 1100f, 1280f, 1440f)) {
            val height = scene.bannerHeightDp(width)
            val band = scene.visibleBand(width, height)
            assertTrue(band.top >= 0f && band.bottom <= 1f, "band $band at w=$width")
            assertEquals(0.56f, (band.top + band.bottom) / 2f, 1e-4f)
            assertClose(height * DesktopJourneyScene.SOURCE_ASPECT / width, band.height, 1e-3f)
            for (slot in scene.slots) {
                assertTrue(band.contains(slot.y, margin = 0.015f), "slot ${slot.x},${slot.y} outside $band at w=$width")
                val sy = band.screenY(slot.y, height)
                val sx = band.screenX(slot.x, width)
                assertTrue(sy in 0f..height, "screen y $sy at w=$width")
                assertTrue(sx in 0f..width, "screen x $sx at w=$width")
            }
            for (plant in DesktopJourneyScene.build(days((0 until 14).toSet()), 20).plants) {
                val base = band.screenY(plant.y, height)
                assertTrue(base in 0f..height, "plant base $base at w=$width band $band")
            }
            for (bloom in scene.blooms(20)) {
                assertTrue(band.contains(bloom.y, margin = 0.008f), "bloom ${bloom.y} outside $band at w=$width")
            }
        }

        // Very wide, height-capped banners shift the crop down instead of clipping lanterns.
        for (width in listOf(1800f, 2400f, 3200f, 4000f)) {
            val height = scene.bannerHeightDp(width)
            val expectedHeight = minOf(DesktopJourneyScene.MAX_BANNER_HEIGHT_DP, width * DesktopJourneyScene.BANNER_HEIGHT_RATIO)
            assertClose(expectedHeight, height, 0.01f)
            val band = scene.visibleBand(width, height)
            assertTrue(band.bottom <= 0.7468f, "band bottom ${band.bottom} at w=$width")
            assertTrue(band.top >= 0.37f || width > 3000f, "band top ${band.top} at w=$width")
            for (slot in scene.slots) {
                assertTrue(band.contains(slot.y, margin = 0.012f), "wide slot ${slot.x},${slot.y} outside $band at w=$width")
            }
            for (bloom in scene.blooms(20)) {
                assertTrue(band.contains(bloom.y, margin = 0.005f), "wide bloom ${bloom.y} outside $band at w=$width")
            }
        }

        // Centred band: the middle of the panorama maps to the middle of the banner at 1100×176.
        val band = scene.visibleBand(1100f, 176f)
        assertClose(88f, band.screenY(0.56f, 176f), 0.01f)
        assertClose(0f, band.screenY(band.top, 176f), 0.01f)
        assertClose(176f, band.screenY(band.bottom, 176f), 0.01f)
        assertClose(0.5f * 1100f, band.screenX(0.5f, 1100f), 0.01f)

        // The big foreground lantern is bigger than the tiny mid-path lanterns.
        val big = scene.coreRadiusPx(scene.slots[0].size, 180f)
        val small = scene.coreRadiusPx(scene.slots[2].size, 180f)
        assertTrue(big > small * 3f, "big $big small $small")
        assertTrue(small > 0f)
    }

    @Test
    fun accessibilitySummaryDescribesLanternsAndPlants() {
        val scene = DesktopJourneyScene
        assertEquals(
            "Garden path with 14 lanterns, 4 lit for days you opened the Word; small flowers grow beside each lit lantern.",
            scene.accessibilitySummary(14, 4)
        )
        assertTrue(scene.accessibilitySummary(14, 0).contains("none lit yet"))
        assertTrue(scene.accessibilitySummary(14, 1).contains("1 lit for days you opened the Word"))
        assertTrue(scene.accessibilitySummary(14, 14).contains("all 14 lit"))
        assertTrue(scene.accessibilitySummary(1, 1).startsWith("Garden path with 1 lantern, all 1 lit"))

        val model = scene.build(days(setOf(1, 4, 13)), readingDaysThisYear = 6)
        assertEquals(scene.accessibilitySummary(14, 3), model.accessibilitySummary)
        assertTrue(scene.hintText().contains("14 days · each lantern is a day you opened the Word."))
        assertTrue(scene.hintText().contains("flower"))
    }

    @Test
    fun reduceMotionSettingAndPlatformOutputsParseSafely() {
        val scene = DesktopJourneyScene
        assertFalse(scene.reduceMotionFrom(null, platformReduceMotion = false))
        assertTrue(scene.reduceMotionFrom(null, platformReduceMotion = true))
        assertTrue(scene.reduceMotionFrom("1", false))
        assertTrue(scene.reduceMotionFrom("true", false))
        assertTrue(scene.reduceMotionFrom("on", false))
        assertTrue(scene.reduceMotionFrom("YES", false))
        assertFalse(scene.reduceMotionFrom("0", true))
        assertFalse(scene.reduceMotionFrom("false", true))
        assertFalse(scene.reduceMotionFrom("off", true))
        assertTrue(scene.reduceMotionFrom("garbage", true))
        assertFalse(scene.reduceMotionFrom("", false))

        // GNOME's enable-animations is the inverse of reduced motion.
        assertEquals(false, scene.parseGnomeEnableAnimations("false\n"))
        assertEquals(true, scene.parseGnomeEnableAnimations("true"))
        assertNull(scene.parseGnomeEnableAnimations(""))
        assertNull(scene.parseGnomeEnableAnimations("not a boolean"))

        assertEquals(true, scene.parseMacReduceMotion("1"))
        assertEquals(true, scene.parseMacReduceMotion("\"1\"\n"))
        assertEquals(false, scene.parseMacReduceMotion("0"))
        assertNull(scene.parseMacReduceMotion("nope"))

        // OS detection itself spawns gsettings/defaults, so only its pure
        // helpers are asserted here; whitespace and unknown values stay safe.
        assertEquals(true, scene.parseOptionalFlag(" TRUE "))
        assertEquals(false, scene.parseOptionalFlag("0"))
        assertNull(scene.parseOptionalFlag("maybe"))
    }
}
