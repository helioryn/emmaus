package com.btaylor.emmaus.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import kotlin.math.abs

class JourneySceneTest {
    private val today = LocalDate.of(2026, 12, 21)

    /** Fourteen days ending today; [read] holds indices where 0 = oldest, 13 = today. */
    private fun days(read: Set<Int>): List<ActivityDay> =
        (0 until JourneyScene.SLOT_COUNT).map { i ->
            ActivityDay(today.minusDays((13 - i).toLong()), i in read)
        }

    private fun assertClose(expected: Float, actual: Float, tolerance: Float = 1e-4f) {
        assertTrue("expected $expected but was $actual", abs(expected - actual) <= tolerance)
    }

    @Test
    fun slotsAreCalibratedToPaintedLanternsAndInterpolatedBetweenThem() {
        val slots = JourneyScene.slots
        assertEquals(14, slots.size)
        assertEquals(6, JourneyScene.paintedLanterns.size)
        assertEquals(listOf(0, 2, 5, 8, 10, 13), JourneyScene.paintedLanterns.map { it.slotIndex })
        assertEquals(
            JourneyScene.paintedLanterns.map { it.x },
            JourneyScene.paintedLanterns.map { it.x }.sorted()
        )

        // Painted anchors keep the measured art coordinates exactly.
        for (anchor in JourneyScene.paintedLanterns) {
            val slot = slots[anchor.slotIndex]
            assertTrue(slot.painted)
            assertClose(anchor.x, slot.x, 1e-6f)
            assertClose(anchor.y, slot.y, 1e-6f)
            assertClose(anchor.size, slot.size, 1e-6f)
        }

        // Every slot is on the picture, the path runs left to right, and slots are unique.
        for (i in slots.indices) {
            val slot = slots[i]
            assertTrue("slot $i x ${slot.x}", slot.x in 0.02f..0.98f)
            assertTrue("slot $i y ${slot.y}", slot.y in 0.50f..0.72f)
            assertTrue("slot $i size ${slot.size}", slot.size in 0.15f..1.0f)
            if (i > 0) {
                assertTrue("slot $i should be right of ${i - 1}", slots[i].x > slots[i - 1].x)
                assertTrue("slot $i spacing", slots[i].x - slots[i - 1].x > 0.025f)
            }
        }
        assertEquals(6, slots.count { it.painted })
        assertEquals(8, slots.count { !it.painted })

        // Interpolated slots sit between their bracketing painted anchors and are deterministic.
        for (i in slots.indices) {
            val slot = slots[i]
            if (slot.painted) continue
            val prev = JourneyScene.paintedLanterns.last { it.slotIndex < i }
            val next = JourneyScene.paintedLanterns.first { it.slotIndex > i }
            assertTrue(
                "slot $i x ${slot.x} between ${prev.x} and ${next.x}",
                slot.x > prev.x && slot.x < next.x
            )
            assertTrue(
                "slot $i size ${slot.size}",
                slot.size >= minOf(prev.size, next.size) - 1e-5f &&
                    slot.size <= maxOf(prev.size, next.size) + 1e-5f
            )
            val minY = minOf(prev.y, next.y) - 0.004f
            val maxY = maxOf(prev.y, next.y) + 0.004f
            assertTrue("slot $i y ${slot.y} between ${prev.y} and ${next.y}", slot.y in minY..maxY)
        }
        assertEquals(slots, JourneyScene.slots)
    }

    @Test
    fun recentDaysBecomeLanternsOldestToToday() {
        val model = JourneyScene.build(days(setOf(1, 4, 13)), readingDaysThisYear = 9)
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
        assertEquals(model, JourneyScene.build(days(setOf(1, 4, 13)), readingDaysThisYear = 9))
    }

    @Test
    fun latestLanternIsTodayAtBothEdges() {
        // Nothing read in the window: fourteen unlit lanterns, today is still the latest slot.
        val empty = JourneyScene.build(days(emptySet()), readingDaysThisYear = 0)
        assertEquals(0, empty.litCount)
        assertFalse(empty.latestLit)
        assertEquals(listOf(13), empty.lanterns.filter { it.isLatest }.map { it.index })
        assertFalse(empty.lanterns[13].lit)
        assertTrue(empty.lanterns.all { it.plant == null })

        // Only the oldest day read: the start lantern is lit, but today's lantern is not.
        val oldestOnly = JourneyScene.build(days(setOf(0)), readingDaysThisYear = 1)
        assertEquals(1, oldestOnly.litCount)
        assertTrue(oldestOnly.lanterns[0].lit)
        assertFalse(oldestOnly.lanterns[13].lit)
        assertFalse(oldestOnly.latestLit)
        assertNotNull(oldestOnly.lanterns[0].plant)
        assertNull(oldestOnly.lanterns[13].plant)

        // Only today read: the latest lantern is lit (and only that one).
        val todayOnly = JourneyScene.build(days(setOf(13)), readingDaysThisYear = 1)
        assertEquals(1, todayOnly.litCount)
        assertTrue(todayOnly.latestLit)
        assertTrue(todayOnly.lanterns[13].lit)
        assertTrue(todayOnly.lanterns.take(13).none { it.lit || it.isLatest })

        // All fourteen read.
        val all = JourneyScene.build(days((0 until 14).toSet()), readingDaysThisYear = 14)
        assertEquals(14, all.litCount)
        assertTrue(all.latestLit)
        assertEquals(14, all.plants.size)

        // Short windows are right-aligned so today stays on the last lantern.
        val oneDay = JourneyScene.build(listOf(ActivityDay(today, true)), readingDaysThisYear = 1)
        assertEquals(14, oneDay.lanternCount)
        assertEquals(1, oneDay.litCount)
        assertTrue(oneDay.lanterns[13].lit && oneDay.lanterns[13].isLatest)
        assertEquals(today, oneDay.lanterns[13].date)
        assertTrue(oneDay.lanterns.take(13).all { !it.lit && it.date == null })

        // Empty window: still fourteen unlit lanterns; longer windows keep the last fourteen days.
        val none = JourneyScene.build(emptyList(), readingDaysThisYear = 0)
        assertEquals(14, none.lanternCount)
        assertEquals(0, none.litCount)
        val twenty = (0 until 20).map { ActivityDay(today.minusDays((19 - it).toLong()), true) }
        val longWindow = JourneyScene.build(twenty, readingDaysThisYear = 20)
        assertEquals(today.minusDays(13), longWindow.lanterns.first().date)
        assertEquals(today, longWindow.lanterns.last().date)
    }

    @Test
    fun plantsSproutOnlyBesideLitLanternsAndAreDeterministic() {
        val read = setOf(0, 2, 5, 8, 10, 13)
        val model = JourneyScene.build(days(read), readingDaysThisYear = 0)
        val again = JourneyScene.build(days(read), readingDaysThisYear = 0)
        assertEquals(model, again)
        for (slot in model.lanterns) {
            if (slot.lit) {
                assertNotNull("lit lantern ${slot.index} should grow a plant", slot.plant)
                val plant = slot.plant!!
                assertTrue("plant x ${plant.x}", plant.x in 0.025f..0.975f)
                assertTrue("plant y ${plant.y}", plant.y in 0.56f..0.732f)
                assertTrue("plant scale ${plant.scale}", plant.scale in 0.60f..1.15f)
                assertTrue("plant lean ${plant.lean}", plant.lean in -14f..14f)
                assertTrue("plant phase ${plant.phase}", plant.phase in 0f..JourneyScene.TAU)
                // The plant sits beside its lantern, not on top of it.
                assertTrue("plant offset for slot ${slot.index}", abs(plant.x - slot.x) >= 0.008f)
                assertTrue("plant base below the glass for slot ${slot.index}", plant.y > slot.y)
                assertEquals(plant, again.lanterns[slot.index].plant)
            } else {
                assertNull("unlit lantern ${slot.index} should not grow a plant", slot.plant)
            }
        }
        assertEquals(read.size, model.plants.size)

        // Kinds vary across all fourteen lit slots (no single repeated sprite).
        val all = JourneyScene.build(days((0 until 14).toSet()), readingDaysThisYear = 0)
        val kinds = all.plants.map { it.kind }.distinct()
        assertTrue("expected varied plant kinds, got $kinds", kinds.size >= 3)
        assertTrue(PlantKind.entries.all { kind -> all.plants.any { it.kind == kind } })
    }

    @Test
    fun plantsStayClearOfNeighbouringLanterns() {
        val model = JourneyScene.build(days((0 until 14).toSet()), readingDaysThisYear = 0)
        for (slot in model.lanterns) {
            assertNotNull(slot.plant)
            val plant = slot.plant!!
            for (other in model.lanterns) {
                if (other.index == slot.index) continue
                val plantGap = abs(plant.x - other.x)
                val ownGap = abs(slot.x - other.x)
                val wanted = minOf(ownGap, JourneyScene.PLANT_LANTERN_CLEARANCE * other.size)
                assertTrue(
                    "slot ${slot.index} plant ${plant.x} too close to lantern ${other.index} at ${other.x}",
                    plantGap >= wanted - 1e-4f
                )
            }
        }
        // Slot 9's plant no longer lands on the mid lantern (slot 10) and slot 10's
        // plant uses the open side to the right instead of crowding slot 9.
        val slot9 = model.lanterns[9]
        val slot10 = model.lanterns[10]
        assertNotNull(slot9.plant)
        assertNotNull(slot10.plant)
        val plant9 = slot9.plant!!
        val plant10 = slot10.plant!!
        assertTrue(
            "slot 9 plant should sit on the left of its lantern",
            plant9.x < slot9.x
        )
        assertTrue(
            "slot 10 plant should sit on the right of its lantern",
            plant10.x > slot10.x
        )
        assertTrue(
            "slot 9 plant should be further from lantern 10 than slot 9 itself",
            abs(plant9.x - slot10.x) > abs(slot9.x - slot10.x)
        )
    }

    @Test
    fun glowPhasesAreDeterministicAndSpreadOut() {
        val model = JourneyScene.build(days(emptySet()), readingDaysThisYear = 0)
        val phases = model.lanterns.map { it.glowPhase }
        assertTrue("phases $phases", phases.all { it >= 0f && it < JourneyScene.TAU + 1e-4f })
        assertTrue("expected staggered glow phases, got $phases", phases.distinct().size >= 10)
        assertTrue("phases should not all share one offset", phases.first() != phases.last())
        assertEquals(
            phases,
            JourneyScene.build(days(emptySet()), readingDaysThisYear = 0).lanterns.map { it.glowPhase }
        )
    }

    @Test
    fun extraBloomsAreCappedDeterministicAndOnlyAdd() {
        assertTrue(JourneyScene.blooms(0).isEmpty())
        assertTrue(JourneyScene.blooms(-4).isEmpty())

        val five = JourneyScene.blooms(5)
        val twenty = JourneyScene.blooms(20)
        assertEquals(5, five.size)
        assertEquals(20, twenty.size)
        assertEquals(20, JourneyScene.blooms(21).size)
        assertEquals(20, JourneyScene.blooms(400).size)
        // More days read only adds blooms; the earlier ones stay put.
        assertEquals(five, twenty.take(5))
        assertEquals(twenty, JourneyScene.blooms(20))
        assertEquals(20, twenty.map { it.spot }.distinct().size)
        for (bloom in twenty) {
            assertTrue("bloom x ${bloom.x}", bloom.x in 0.02f..0.98f)
            assertTrue("bloom y ${bloom.y}", bloom.y in 0.60f..0.728f)
            assertTrue("bloom scale ${bloom.scale}", bloom.scale in 0.52f..0.86f)
            assertTrue("bloom phase ${bloom.phase}", bloom.phase in 0f..JourneyScene.TAU)
        }
        val model = JourneyScene.build(days(setOf(13)), readingDaysThisYear = 33)
        assertEquals(20, model.blooms.size)
        assertEquals(33, model.byYear)
    }

    @Test
    fun litLanternsFlickerAndTodayBreathesWhileUnlitStayDark() {
        val model = JourneyScene.build(days(setOf(0, 13)), readingDaysThisYear = 2)
        val unlit = model.lanterns[5]
        val normal = model.lanterns[0]
        val latest = model.lanterns[13]
        assertFalse(unlit.lit)
        assertFalse(normal.isLatest)
        assertTrue(latest.isLatest)

        // Unlit lanterns never glow, animated or not.
        for (t in listOf(0f, 0.7f, 4.2f)) {
            assertClose(0f, JourneyScene.glowIntensity(unlit, t, reduceMotion = false), 1e-6f)
            assertClose(0f, JourneyScene.glowIntensity(unlit, t, reduceMotion = true), 1e-6f)
        }

        // A normal lit lantern flickers gently within bounds.
        val normalSamples = (0 until 40).map { JourneyScene.glowIntensity(normal, it * 0.13f, false) }
        assertTrue("normal samples $normalSamples", normalSamples.all { it in 0.7f..1.0f })
        assertTrue("normal lantern should flicker", normalSamples.distinct().size > 10)
        assertTrue(
            "normal lantern should change intensity over time",
            abs(
                JourneyScene.glowIntensity(normal, 0f, false) -
                    JourneyScene.glowIntensity(normal, 0.8f, false)
            ) > 1e-4f
        )

        // Today's lantern uses a slower pulse that visibly dips and rises.
        val latestSamples = (0 until 40).map { JourneyScene.glowIntensity(latest, it * 0.13f, false) }
        assertTrue("latest samples $latestSamples", latestSamples.all { it in 0.5f..1.0f })
        assertTrue(
            "today's lantern should blink",
            latestSamples.max() - latestSamples.min() > 0.25f
        )
        assertTrue(
            "today's lantern should change intensity over time",
            abs(
                JourneyScene.glowIntensity(latest, 0f, false) -
                    JourneyScene.glowIntensity(latest, 1.6f, false)
            ) > 1e-4f
        )

        // Reduced motion holds every lit lantern at a steady glow.
        for (t in listOf(0f, 1.6f, 9.9f)) {
            assertClose(1f, JourneyScene.glowIntensity(normal, t, reduceMotion = true), 1e-6f)
            assertClose(1f, JourneyScene.glowIntensity(latest, t, reduceMotion = true), 1e-6f)
        }
    }

    @Test
    fun plantsGrowStaggeredOnOpenAndStaticallyWhenMotionIsReduced() {
        // Nothing has sprouted at the first frame; staggered slots wait their turn.
        for (i in 0 until 14) {
            assertClose(0f, JourneyScene.growthProgress(i, 0f, reduceMotion = false), 1e-6f)
            assertClose(1f, JourneyScene.growthProgress(i, 0f, reduceMotion = true), 1e-6f)
            assertClose(1f, JourneyScene.growthProgress(i, 50f, reduceMotion = false), 1e-6f)
        }
        // Earlier lanterns start before later ones.
        assertTrue(JourneyScene.growthProgress(0, 0.4f, false) > 0f)
        assertClose(0f, JourneyScene.growthProgress(5, 0.4f, false), 1e-6f)
        assertClose(0f, JourneyScene.growthProgress(13, 0.4f, false), 1e-6f)
        // Growth eases in, overshoots slightly, then settles at full size without dipping early.
        val samples = (0..40).map { JourneyScene.growthProgress(0, it * 0.04f, false) }
        val overshootAt = samples.indexOfFirst { it >= 1f }
        assertTrue("growth should reach full size $samples", overshootAt > 0)
        assertTrue(
            "growth should rise until the overshoot $samples",
            samples.take(overshootAt + 1).zipWithNext().all { (a, b) -> b >= a - 1e-4f }
        )
        assertTrue("growth should overshoot slightly $samples", samples.any { it > 1.0f })
        assertTrue("overshoot should stay gentle $samples", samples.all { it <= 1.08f })
        assertTrue(samples.last() == 1f)

        // Extra blooms grow after the lantern plants, with the same reduced-motion guarantee.
        assertClose(0f, JourneyScene.bloomGrowth(0, 0f, false), 1e-6f)
        assertClose(1f, JourneyScene.bloomGrowth(19, 50f, false), 1e-6f)
        assertClose(1f, JourneyScene.bloomGrowth(7, 0f, true), 1e-6f)
        assertTrue(JourneyScene.bloomGrowth(0, 1.0f, false) > JourneyScene.bloomGrowth(10, 1.0f, false))
    }

    @Test
    fun motesAndTouchParallaxRespectReducedMotion() {
        assertEquals(JourneyScene.MOTE_COUNT, JourneyScene.motes.size)
        assertTrue(JourneyScene.motes.map { it.x to it.y }.distinct().size >= 8)
        for (mote in JourneyScene.motes) {
            val (x0, y0) = JourneyScene.motePosition(mote, 0f, reduceMotion = false)
            assertTrue(x0 in 0f..1f && y0 in 0.04f..0.96f)
            val (x1, y1) = JourneyScene.motePosition(mote, 6f, reduceMotion = false)
            assertTrue(x1 in 0f..1f && y1 in 0.04f..0.96f)
            // Reduced motion pins each mote exactly in place.
            assertClose(mote.x, JourneyScene.motePosition(mote, 0f, true).first, 1e-6f)
            assertClose(mote.y, JourneyScene.motePosition(mote, 0f, true).second, 1e-6f)
            assertEquals(
                JourneyScene.motePosition(mote, 0f, true),
                JourneyScene.motePosition(mote, 40f, true)
            )
        }
        assertTrue(
            JourneyScene.motes.any {
                JourneyScene.motePosition(it, 6f, false) != JourneyScene.motePosition(it, 0f, false)
            }
        )
        val alpha0 = JourneyScene.moteAlpha(JourneyScene.motes[0], 0f, false)
        val alpha1 = JourneyScene.moteAlpha(JourneyScene.motes[0], 2.4f, false)
        assertTrue("mote alpha should pulse", abs(alpha0 - alpha1) > 1e-4f)
        assertTrue(JourneyScene.moteAlpha(JourneyScene.motes[0], 0f, true) in 0.1f..0.6f)

        assertEquals(0f to 0f, JourneyScene.parallaxShift(0.8f, -0.6f, reduceMotion = true))
        assertEquals(0.8f to -0.6f, JourneyScene.parallaxShift(0.8f, -0.6f, reduceMotion = false))
        assertEquals(1f to -1f, JourneyScene.parallaxShift(2f, -2f, reduceMotion = false))
    }

    @Test
    fun bannerHeightIsResponsiveAndBandMappingKeepsLanternsInFrame() {
        val wide = JourneyScene.bannerHeightDp(1100f)
        assertTrue("1100dp banner should be about 180dp tall, was $wide", wide in 170f..185f)
        val large = JourneyScene.bannerHeightDp(1440f)
        assertTrue("1440dp banner should be about 225dp tall, was $large", large in 220f..235f)
        assertClose(JourneyScene.MIN_BANNER_HEIGHT_DP, JourneyScene.bannerHeightDp(500f), 1e-4f)
        assertClose(JourneyScene.MAX_BANNER_HEIGHT_DP, JourneyScene.bannerHeightDp(4000f), 1e-4f)
        val heights = listOf(600, 800, 1000, 1100, 1200, 1440).map { JourneyScene.bannerHeightDp(it.toFloat()) }
        assertEquals(heights.sorted(), heights)
        assertTrue(heights.all { it in JourneyScene.MIN_BANNER_HEIGHT_DP..JourneyScene.MAX_BANNER_HEIGHT_DP })

        // At every width the visible band keeps all fourteen lanterns and their plants inside the strip.
        // Phone-width banners hit the minimum height and crop a taller slice of the art.
        val widths = listOf(320f, 360f, 560f, 760f, 900f, 1100f, 1280f, 1440f)
        for (width in widths) {
            val height = JourneyScene.bannerHeightDp(width)
            val band = JourneyScene.visibleBand(width, height)
            assertTrue("band $band at w=$width", band.top >= 0f && band.bottom <= 1f)
            assertClose(0.56f, (band.top + band.bottom) / 2f, 1e-4f)
            assertClose(height * JourneyScene.SOURCE_ASPECT / width, band.height, 1e-3f)
            for (slot in JourneyScene.slots) {
                assertTrue("slot ${slot.x},${slot.y} outside $band at w=$width", band.contains(slot.y, margin = 0.015f))
                val sy = band.screenY(slot.y, height)
                val sx = band.screenX(slot.x, width)
                assertTrue("screen y $sy at w=$width", sy in 0f..height)
                assertTrue("screen x $sx at w=$width", sx in 0f..width)
            }
            for (plant in JourneyScene.build(days((0 until 14).toSet()), 20).plants) {
                val base = band.screenY(plant.y, height)
                assertTrue("plant base $base at w=$width band $band", base in 0f..height)
            }
            for (bloom in JourneyScene.blooms(20)) {
                assertTrue("bloom ${bloom.y} outside $band at w=$width", band.contains(bloom.y, margin = 0.008f))
            }
        }

        // Very wide, height-capped banners shift the crop down instead of clipping lanterns.
        for (width in listOf(1800f, 2400f, 3200f, 4000f)) {
            val height = JourneyScene.bannerHeightDp(width)
            val expectedHeight = minOf(JourneyScene.MAX_BANNER_HEIGHT_DP, width * JourneyScene.BANNER_HEIGHT_RATIO)
            assertClose(expectedHeight, height, 0.01f)
            val band = JourneyScene.visibleBand(width, height)
            assertTrue("band bottom ${band.bottom} at w=$width", band.bottom <= 0.7468f)
            assertTrue("band top ${band.top} at w=$width", band.top >= 0.37f || width > 3000f)
            for (slot in JourneyScene.slots) {
                assertTrue("wide slot ${slot.x},${slot.y} outside $band at w=$width", band.contains(slot.y, margin = 0.012f))
            }
            for (bloom in JourneyScene.blooms(20)) {
                assertTrue("wide bloom ${bloom.y} outside $band at w=$width", band.contains(bloom.y, margin = 0.005f))
            }
        }

        // Centred band: the middle of the panorama maps to the middle of the banner at 1100×176.
        val band = JourneyScene.visibleBand(1100f, 176f)
        assertClose(88f, band.screenY(0.56f, 176f), 0.01f)
        assertClose(0f, band.screenY(band.top, 176f), 0.01f)
        assertClose(176f, band.screenY(band.bottom, 176f), 0.01f)
        assertClose(0.5f * 1100f, band.screenX(0.5f, 1100f), 0.01f)

        // The big foreground lantern is bigger than the tiny mid-path lanterns.
        val big = JourneyScene.coreRadiusPx(JourneyScene.slots[0].size, 180f)
        val small = JourneyScene.coreRadiusPx(JourneyScene.slots[2].size, 180f)
        assertTrue("big $big small $small", big > small * 3f)
        assertTrue(small > 0f)
    }

    @Test
    fun proceduralLanternPostsStayInsideTheBanner() {
        // Slot 12's post used to clip a couple of pixels at the bottom (desktop review).
        val height = 176f
        val width = 1100f
        val band = JourneyScene.visibleBand(width, height)
        val slot = JourneyScene.slots[12]
        val cy = band.screenY(slot.y, height)
        val core = JourneyScene.coreRadiusPx(slot.size, height)
        val rawEnd = cy + core * JourneyScene.POST_LENGTH_RATIO
        assertTrue("expected slot 12 post to exceed the banner before clamping, was $rawEnd", rawEnd > height)

        // Mirrors drawJourneyScene's 4% overscan + worst-case touch parallax.
        fun worstCaseScreenY(y: Float, h: Float): Float =
            h / 2f + (y - h / 2f) * 1.04f + 0.018f * 1.04f * h

        // Sweep every pixel width from narrow phones to very wide windows.
        for (wInt in 320..4000) {
            val w = wInt.toFloat()
            val h = JourneyScene.bannerHeightDp(w)
            val b = JourneyScene.visibleBand(w, h)
            for (s in JourneyScene.slots) {
                // Only interpolated slots draw a procedural lantern (and post).
                if (s.painted) continue
                val screenY = b.screenY(s.y, h)
                val r = JourneyScene.coreRadiusPx(s.size, h)
                // The shared clamp never passes the banner bottom.
                val end = JourneyScene.proceduralPostEndY(screenY, r, h)
                assertTrue("post end $end past banner $h at w=$wInt", end <= h * 0.992f + 1e-3f)
                assertTrue("post end $end at w=$wInt", end <= h)
                // With the UI's overscan inset, the post (including the round
                // line cap) also stays on screen after the worst-case transform.
                val clampedForScene = JourneyScene.proceduralPostEndY(
                    screenY,
                    r,
                    h * JourneyScene.POST_VISIBLE_HEIGHT_RATIO
                )
                val strokeWidth = (r * 0.22f).coerceAtLeast(1.2f)
                val capOnScreen = strokeWidth / 2f * 1.04f
                val onScreenEnd = worstCaseScreenY(clampedForScene, h) + capOnScreen
                assertTrue(
                    "post on-screen end (incl. round cap) $onScreenEnd past banner $h at w=$wInt slot x=${s.x}",
                    onScreenEnd < h
                )
                // The clamp still leaves a post below the lantern body.
                assertTrue(
                    "post too short at w=$wInt slot x=${s.x}: $clampedForScene",
                    clampedForScene > screenY + r * 1.15f
                )
            }
        }
    }

    @Test
    fun accessibilitySummaryDescribesLanternsAndPlants() {
        assertEquals(
            "Garden path with 14 lanterns, 4 lit for days you opened the Word; small flowers grow beside each lit lantern.",
            JourneyScene.accessibilitySummary(14, 4)
        )
        assertTrue(JourneyScene.accessibilitySummary(14, 0).contains("none lit yet"))
        assertTrue(JourneyScene.accessibilitySummary(14, 1).contains("1 lit for days you opened the Word"))
        assertTrue(JourneyScene.accessibilitySummary(14, 14).contains("all 14 lit"))
        assertTrue(JourneyScene.accessibilitySummary(1, 1).startsWith("Garden path with 1 lantern, all 1 lit"))
        assertTrue(JourneyScene.hintText().contains("14 days · each lantern is a day you opened the Word."))
        assertTrue(JourneyScene.hintText().contains("flower"))

        // The Android UI picks a localized plural string from these counts/kinds.
        val none = JourneyScene.accessibility(14, 0)
        assertEquals(14, none.lanternCount)
        assertEquals(0, none.litCount)
        assertEquals(SceneAccessibilityKind.NONE_LIT, none.kind)
        assertEquals(SceneAccessibilityKind.SOME_LIT, JourneyScene.accessibility(14, 4).kind)
        assertEquals(SceneAccessibilityKind.ALL_LIT, JourneyScene.accessibility(14, 14).kind)
        assertEquals(SceneAccessibilityKind.ALL_LIT, JourneyScene.accessibility(14, 15).kind)
        assertEquals(SceneAccessibilityKind.ALL_LIT, JourneyScene.accessibility(1, 1).kind)

        val model = JourneyScene.build(days(setOf(1, 4, 13)), readingDaysThisYear = 6)
        assertEquals(SceneAccessibilityKind.SOME_LIT, model.accessibility.kind)
        assertEquals(14, model.accessibility.lanternCount)
        assertEquals(3, model.accessibility.litCount)
        assertEquals(JourneyScene.accessibilitySummary(14, 3), model.accessibilitySummary)
    }

    @Test
    fun reduceMotionSettingParsesSafely() {
        assertFalse(JourneyScene.reduceMotionFrom(null, platformReduceMotion = false))
        assertTrue(JourneyScene.reduceMotionFrom(null, platformReduceMotion = true))
        assertTrue(JourneyScene.reduceMotionFrom("1", false))
        assertTrue(JourneyScene.reduceMotionFrom("true", false))
        assertTrue(JourneyScene.reduceMotionFrom("on", false))
        assertTrue(JourneyScene.reduceMotionFrom("YES", false))
        assertFalse(JourneyScene.reduceMotionFrom("0", true))
        assertFalse(JourneyScene.reduceMotionFrom("false", true))
        assertFalse(JourneyScene.reduceMotionFrom("off", true))
        assertTrue(JourneyScene.reduceMotionFrom("garbage", true))
        assertFalse(JourneyScene.reduceMotionFrom("", false))
        assertNull(JourneyScene.parseOptionalFlag("maybe"))
        assertTrue(JourneyScene.parseOptionalFlag(" true \n") == true)
        assertFalse(JourneyScene.parseOptionalFlag("no") == true)
    }
}
