package com.btaylor.emmaus.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import kotlin.math.abs

class JourneySceneTest {
    private val today = LocalDate.of(2026, 12, 22)

    /** Fourteen days ending today; [read] holds indices where 0 = oldest, 13 = today. */
    private fun days(read: Set<Int>): List<ActivityDay> =
        (0 until JourneyScene.SLOT_COUNT).map { i ->
            ActivityDay(today.minusDays((13 - i).toLong()), i in read)
        }

    private fun assertClose(expected: Float, actual: Float, tolerance: Float = 1e-4f) {
        assertTrue("expected $expected but was $actual", abs(expected - actual) <= tolerance)
    }

    @Test
    fun slotsAreCalibratedToPaintedLampsAndInterpolatedBetweenSameSideAnchors() {
        val scene = JourneyScene
        assertEquals(1920, scene.SOURCE_WIDTH)
        assertEquals(1440, scene.SOURCE_HEIGHT)
        assertClose(4f / 3f, scene.SOURCE_ASPECT, 1e-6f)

        val slots = scene.slots
        assertEquals(14, slots.size)
        assertEquals(12, scene.paintedLanterns.size)
        assertEquals(
            listOf(0, 1, 2, 3, 5, 6, 7, 8, 10, 11, 12, 13),
            scene.paintedLanterns.map { it.slotIndex }
        )

        // Painted anchors keep the measured art coordinates exactly.
        for (anchor in scene.paintedLanterns) {
            val slot = slots[anchor.slotIndex]
            assertTrue(slot.painted)
            assertEquals(anchor.x, slot.x)
            assertEquals(anchor.y, slot.y)
            assertEquals(anchor.size, slot.size)
            assertTrue("anchor x ${anchor.x}", anchor.x in 0.14f..0.86f)
            assertTrue("anchor y ${anchor.y}", anchor.y in 0.37f..0.575f)
            assertTrue("anchor size ${anchor.size}", anchor.size in 0.06f..1.0f)
        }

        // Measured lamp landmarks from the Galilee art (normalized bowl centres):
        // big foreground bowls left/right of the trail, and the far lamp at the village.
        val left = scene.paintedLanterns.first { it.slotIndex == 0 }
        val right = scene.paintedLanterns.first { it.slotIndex == 1 }
        assertEquals(1.0f, left.size)
        assertTrue("left bowl $left", left.x in 0.15f..0.16f && left.y in 0.55f..0.565f)
        assertTrue("right bowl $right", right.x in 0.84f..0.85f && right.y in 0.56f..0.575f)
        assertTrue("right bowl should be a little smaller than left: ${right.size}", right.size in 0.80f..0.86f)
        val far = scene.paintedLanterns.first { it.slotIndex == 13 }
        assertTrue("far lamp $far", far.x in 0.63f..0.64f && far.y in 0.375f..0.385f)
        assertTrue("far lamp should be tiny: ${far.size}", far.size < 0.08f)

        // Both sides of the path are represented among the painted lamps.
        assertTrue(scene.paintedLanterns.any { it.x < 0.5f } && scene.paintedLanterns.any { it.x > 0.6f })

        // Depth recedes foreground → background (oldest → today): apparent
        // sizes never grow along the slot order.
        for (i in 1 until slots.size) {
            assertTrue(
                "slot $i size ${slots[i].size} should not exceed slot ${i - 1} size ${slots[i - 1].size}",
                slots[i].size <= slots[i - 1].size + 1e-5f
            )
        }

        // Every slot is on the picture, with the same bounds the art calibration used.
        for (i in slots.indices) {
            val slot = slots[i]
            assertTrue("slot $i x ${slot.x}", slot.x in 0.02f..0.98f)
            assertTrue("slot $i y ${slot.y}", slot.y in 0.36f..0.60f)
            assertTrue("slot $i size ${slot.size}", slot.size in 0.06f..1.0f)
        }
        // No two slots collide (min normalized separation stays above ~0.015).
        for (i in slots.indices) for (j in i + 1 until slots.size) {
            val dx = slots[i].x - slots[j].x
            val dy = slots[i].y - slots[j].y
            assertTrue("slots $i and $j too close", dx * dx + dy * dy >= 0.015f * 0.015f)
        }
        assertEquals(12, slots.count { it.painted })
        assertEquals(2, slots.count { !it.painted })

        // Interpolated slots sit between their bracketing same-side painted
        // anchors and are deterministic.
        for (i in slots.indices) {
            val slot = slots[i]
            if (slot.painted) continue
            val prev = scene.paintedLanterns.last { it.slotIndex < i }
            val next = scene.paintedLanterns.first { it.slotIndex > i }
            assertTrue(
                "slot $i x ${slot.x} between ${prev.x} and ${next.x}",
                slot.x in minOf(prev.x, next.x)..maxOf(prev.x, next.x)
            )
            assertTrue(
                "slot $i size ${slot.size}",
                slot.size >= minOf(prev.size, next.size) - 1e-5f &&
                    slot.size <= maxOf(prev.size, next.size) + 1e-5f
            )
            val minY = minOf(prev.y, next.y) - 0.0035f
            val maxY = maxOf(prev.y, next.y) + 0.0035f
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
                assertTrue("plant y ${plant.y}", plant.y in 0.37f..0.64f)
                assertTrue("plant scale ${plant.scale}", plant.scale in 0.25f..1.2f)
                assertTrue("plant lean ${plant.lean}", plant.lean in -14f..14f)
                assertTrue("plant phase ${plant.phase}", plant.phase in 0f..JourneyScene.TAU)
                // The plant sits beside its lantern, not on top of it.
                assertTrue("plant offset for slot ${slot.index}", abs(plant.x - slot.x) > 0.008f)
                assertTrue("plant base below the glass for slot ${slot.index}", plant.y > slot.y)
                assertEquals(plant, again.lanterns[slot.index].plant)
            } else {
                assertNull("unlit lantern ${slot.index} should not grow a plant", slot.plant)
            }
        }
        assertEquals(read.size, model.plants.size)

        // Plants scale with the lantern's apparent size: the foreground lamp's
        // sprig is clearly bigger than a far village lamp's.
        val all = JourneyScene.build(days((0 until 14).toSet()), readingDaysThisYear = 0)
        val frontPlant = all.lanterns[0].plant
        val farPlant = all.lanterns[13].plant
        assertNotNull(frontPlant)
        assertNotNull(farPlant)
        assertTrue(
            "front ${frontPlant!!.scale} far ${farPlant!!.scale}",
            frontPlant.scale > farPlant.scale * 2f
        )

        // Kinds vary across all fourteen lit slots (no single repeated sprite).
        val kinds = all.plants.map { it.kind }.distinct()
        assertTrue("expected varied plant kinds, got $kinds", kinds.size >= 3)
        assertTrue(PlantKind.entries.all { kind -> all.plants.any { it.kind == kind } })
    }

    @Test
    fun plantsStayClearOfNeighbouringLanterns() {
        val model = JourneyScene.build(days((0 until 14).toSet()), readingDaysThisYear = 0)
        for (slot in model.lanterns) {
            assertNotNull("slot ${slot.index} should have a plant", slot.plant)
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
        // Side selection and clearance are deterministic across rebuilds.
        val again = JourneyScene.build(days((0 until 14).toSet()), readingDaysThisYear = 0)
        assertEquals(model.plants, again.plants)
        for (slot in model.lanterns) {
            val plant = slot.plant ?: continue
            val side = if (plant.x < slot.x) "left" else "right"
            assertEquals(
                side,
                if (again.lanterns[slot.index].plant!!.x < again.lanterns[slot.index].x) "left" else "right"
            )
        }
    }

    @Test
    fun proceduralLanternPostsStayInsideTheCard() {
        val scene = JourneyScene
        // Mirrors drawJourneyScene's 4% overscan + worst-case touch parallax.
        fun worstCaseScreenY(y: Float, h: Float): Float =
            h / 2f + (y - h / 2f) * 1.04f + 0.018f * 1.04f * h

        for (w in listOf(500f, 600f, 800f, 1100f, 1280f, 1440f, 2400f)) {
            val h = scene.sceneHeightDp(w)
            for (progress in listOf(0f, 0.5f, 1f)) {
                val band = scene.viewport(w, h, progress, reduceMotion = false)
                for (s in scene.slots) {
                    val screenY = band.screenY(s.y, h)
                    assertTrue("slot y off-card at w=$w p=$progress: $screenY", screenY in 0f..h)
                    val radius = scene.coreRadiusPx(s.size, w)
                    // The shared clamp never passes the card bottom.
                    val end = scene.proceduralPostEndY(screenY, radius, h)
                    assertTrue("post end $end past card $h at w=$w", end <= h * 0.992f + 1e-3f)
                    assertTrue("post end $end at w=$w", end <= h)
                    // With the UI's overscan inset, the post also stays on screen after the transform.
                    val clampedForScene = scene.proceduralPostEndY(
                        screenY, radius, h * scene.POST_VISIBLE_HEIGHT_RATIO
                    )
                    val onScreen = worstCaseScreenY(clampedForScene, h)
                    assertTrue("post on-screen end $onScreen past card $h at w=$w", onScreen <= h + 1e-3f)
                    // The clamp still leaves a post below the lantern body
                    // (procedural posts are only drawn for interpolated slots).
                    if (!s.painted) {
                        assertTrue(
                            "post too short at w=$w p=$progress slot x=${s.x}: $clampedForScene",
                            clampedForScene > screenY + radius * 1.15f
                        )
                    }
                }
            }
        }
    }

    @Test
    fun glowPhasesAreDeterministicAndSpreadOut() {
        val model = JourneyScene.build(days(emptySet()), readingDaysThisYear = 0)
        val phases = model.lanterns.map { it.glowPhase }
        assertTrue("phases $phases", phases.all { it >= 0f && it < JourneyScene.TAU + 1e-4f })
        assertTrue("expected staggered glow phases, got $phases", phases.distinct().size >= 10)
        assertNotEquals(phases.first(), phases.last())
        assertEquals(
            phases,
            JourneyScene.build(days(emptySet()), readingDaysThisYear = 0).lanterns.map { it.glowPhase }
        )
    }

    @Test
    fun extraBloomsAreCappedDeterministicAndOnlyAdd() {
        val scene = JourneyScene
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
            assertTrue("bloom x ${bloom.x}", bloom.x in 0.115f..0.955f)
            assertTrue("bloom y ${bloom.y}", bloom.y in 0.47f..0.64f)
            assertTrue("bloom scale ${bloom.scale}", bloom.scale in 0.52f..0.86f)
            assertTrue("bloom phase ${bloom.phase}", bloom.phase in 0f..scene.TAU)
        }
        val model = scene.build(days(setOf(13)), readingDaysThisYear = 33)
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
            assertEquals(0f, JourneyScene.glowIntensity(unlit, t, reduceMotion = false))
            assertEquals(0f, JourneyScene.glowIntensity(unlit, t, reduceMotion = true))
        }

        // A normal lit lantern flickers gently within bounds.
        val normalSamples = (0 until 40).map { JourneyScene.glowIntensity(normal, it * 0.13f, false) }
        assertTrue("normal samples $normalSamples", normalSamples.all { it in 0.7f..1.0f })
        assertTrue("normal lantern should flicker", normalSamples.distinct().size > 10)
        assertNotEquals(
            JourneyScene.glowIntensity(normal, 0f, false),
            JourneyScene.glowIntensity(normal, 0.8f, false)
        )

        // Today's lantern uses a slower pulse that visibly dips and rises.
        val latestSamples = (0 until 40).map { JourneyScene.glowIntensity(latest, it * 0.13f, false) }
        assertTrue("latest samples $latestSamples", latestSamples.all { it in 0.5f..1.0f })
        assertTrue("today's lantern should blink", latestSamples.max() - latestSamples.min() > 0.25f)
        assertNotEquals(
            JourneyScene.glowIntensity(latest, 0f, false),
            JourneyScene.glowIntensity(latest, 1.6f, false)
        )

        // Reduced motion holds every lit lantern at a steady glow.
        for (t in listOf(0f, 1.6f, 9.9f)) {
            assertEquals(1f, JourneyScene.glowIntensity(normal, t, reduceMotion = true))
            assertEquals(1f, JourneyScene.glowIntensity(latest, t, reduceMotion = true))
        }
    }

    @Test
    fun plantsGrowStaggeredOnOpenAndStaticallyWhenMotionIsReduced() {
        val scene = JourneyScene
        // Nothing has sprouted at the first frame; staggered slots wait their turn.
        for (i in 0 until 14) {
            assertEquals(0f, scene.growthProgress(i, 0f, reduceMotion = false))
            assertEquals(1f, scene.growthProgress(i, 0f, reduceMotion = true))
            assertEquals(1f, scene.growthProgress(i, 50f, reduceMotion = false))
        }
        // Earlier lanterns start before later ones.
        assertTrue(scene.growthProgress(0, 0.4f, false) > 0f)
        assertEquals(0f, scene.growthProgress(5, 0.4f, false))
        assertEquals(0f, scene.growthProgress(13, 0.4f, false))
        // Growth eases in, overshoots slightly, then settles at full size without dipping early.
        val samples = (0..40).map { scene.growthProgress(0, it * 0.04f, false) }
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
        assertEquals(0f, scene.bloomGrowth(0, 0f, false))
        assertEquals(1f, scene.bloomGrowth(19, 50f, false))
        assertEquals(1f, scene.bloomGrowth(7, 0f, true))
        assertTrue(scene.bloomGrowth(0, 1.0f, false) > scene.bloomGrowth(10, 1.0f, false))
    }

    @Test
    fun motesAndTouchParallaxRespectReducedMotion() {
        val scene = JourneyScene
        assertEquals(JourneyScene.MOTE_COUNT, scene.motes.size)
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
    fun sceneHeightIsTallResponsiveAndClamped() {
        val scene = JourneyScene
        assertEquals(scene.MIN_SCENE_HEIGHT_DP, scene.sceneHeightDp(0f))
        assertEquals(280f, scene.sceneHeightDp(500f)) // 0.45×500 would be 225 → floor
        assertEquals(280f, scene.sceneHeightDp(600f)) // 270 → floor
        assertEquals(360f, scene.sceneHeightDp(800f))
        assertClose(450f, scene.sceneHeightDp(1000f), 0.01f)
        assertEquals(495f, scene.sceneHeightDp(1100f)) // tall display card, not the old 176dp banner
        assertEquals(520f, scene.sceneHeightDp(1280f)) // 576 → cap
        assertEquals(520f, scene.sceneHeightDp(1440f))
        assertEquals(520f, scene.sceneHeightDp(4000f))
        val heights = listOf(400, 600, 800, 1000, 1100, 1200, 1440, 2000).map { scene.sceneHeightDp(it.toFloat()) }
        assertEquals(heights.sorted(), heights)
        assertTrue(heights.all { it in scene.MIN_SCENE_HEIGHT_DP..scene.MAX_SCENE_HEIGHT_DP })
        assertTrue(scene.sceneHeightDp(1100f) > scene.sceneHeightDp(600f))

        // Optional window-height cap: never more than 55% of an available height,
        // never below the 280dp floor; a generous or unknown height leaves it alone.
        assertEquals(495f, scene.sceneHeightDp(1100f, null))
        assertEquals(495f, scene.sceneHeightDp(1100f, 0f))
        assertEquals(495f, scene.sceneHeightDp(1100f, 2000f))
        assertEquals(385f, scene.sceneHeightDp(1100f, 700f)) // 55% of 700
        assertEquals(330f, scene.sceneHeightDp(1100f, 600f))
        assertEquals(280f, scene.sceneHeightDp(1100f, 400f)) // 220 → floor
        assertEquals(280f, scene.sceneHeightDp(1100f, 200f))
    }

    @Test
    fun cameraProgressComesFromReadingDaysAndClampsToStartAndEnd() {
        val scene = JourneyScene
        assertEquals(0f, scene.cameraProgress(0))
        assertEquals(0f, scene.cameraProgress(-5))
        assertClose(0.5f, scene.cameraProgress(30), 1e-4f)
        assertEquals(1f, scene.cameraProgress(60))
        assertEquals(1f, scene.cameraProgress(61))
        assertEquals(1f, scene.cameraProgress(400))
    }

    @Test
    fun cameraInterpolationIsMonotonicClampedAndStaticUnderReducedMotion() {
        val scene = JourneyScene
        val start = scene.cameraFor(0f, reduceMotion = false)
        val end = scene.cameraFor(1f, reduceMotion = false)
        assertEquals(1.0f, start.zoom)
        assertEquals(1.15f, end.zoom)
        assertEquals(0.50f, start.focusX)
        assertEquals(0.515f, end.focusX)
        assertEquals(0.47f, start.focusY)
        assertEquals(0.48f, end.focusY)
        assertTrue("zoom should stay modest: ${end.zoom}", end.zoom in 1.05f..1.25f)

        // Out-of-range progress clamps to the start/end framings.
        assertEquals(start, scene.cameraFor(-2f, reduceMotion = false))
        assertEquals(start, scene.cameraFor(0f, reduceMotion = false))
        assertEquals(end, scene.cameraFor(1f, reduceMotion = false))
        assertEquals(end, scene.cameraFor(3f, reduceMotion = false))

        // Zoom and focus move monotonically across the 0..1 range with smooth easing.
        val steps = 20
        val samples = (0..steps).map { scene.cameraFor(it / steps.toFloat(), reduceMotion = false) }
        for (i in 1..steps) {
            assertTrue("zoom not monotonic at $i", samples[i].zoom >= samples[i - 1].zoom - 1e-5f)
            assertTrue("focusX not monotonic at $i", samples[i].focusX >= samples[i - 1].focusX - 1e-5f)
            assertTrue("focusY not monotonic at $i", samples[i].focusY >= samples[i - 1].focusY - 1e-5f)
        }
        assertTrue("camera should move continuously", samples.distinct().size >= steps)
        // Smoothstep midpoint sits half-way between start and end.
        val mid = scene.cameraFor(0.5f, reduceMotion = false)
        assertClose((start.zoom + end.zoom) / 2f, mid.zoom)
        assertClose((start.focusX + end.focusX) / 2f, mid.focusX)
        assertClose((start.focusY + end.focusY) / 2f, mid.focusY)
        // Gentle start and end: the first step moves less than a linear ramp would.
        val firstStep = samples[1].zoom - samples[0].zoom
        val linearStep = (end.zoom - start.zoom) / steps
        assertTrue("camera should ease in: $firstStep vs $linearStep", firstStep < linearStep)

        // Reduced motion: static end-state framing, whatever the progress.
        for (p in listOf(0f, 0.25f, 0.5f, 1f)) {
            assertEquals(end, scene.cameraFor(p, reduceMotion = true))
        }
        assertEquals(end, scene.cameraFor(0.1f, reduceMotion = true))
    }

    @Test
    fun viewportFillsTheCardKeepsAspectAndKeepsLampsInFrame() {
        val scene = JourneyScene
        val allLit = scene.build(days((0 until 14).toSet()), readingDaysThisYear = 20)
        val layouts = listOf(
            500f to 280f,  // narrow, floor height
            600f to 280f,
            800f to 360f,
            1100f to 495f, // default window
            1280f to 520f, // capped height
            1440f to 520f  // wide, capped height
        )
        for ((w, h) in layouts) {
            assertEquals("layout height should match sceneHeightDp", h, scene.sceneHeightDp(w))
            val startBand = scene.viewport(w, h, 0f, reduceMotion = false)
            val endBand = scene.viewport(w, h, 1f, reduceMotion = false)
            val reducedBand = scene.viewport(w, h, 0f, reduceMotion = true)
            assertEquals("reduced motion should hold the end-state crop at w=$w", endBand, reducedBand)
            assertEquals(endBand, scene.viewport(w, h, 0.4f, reduceMotion = true))

            for (progress in listOf(0f, 0.25f, 0.5f, 0.75f, 1f)) {
                val band = scene.viewport(w, h, progress, reduceMotion = false)
                assertTrue("band x $band at w=$w p=$progress", band.left >= 0f && band.right <= 1f)
                assertTrue("band y $band at w=$w p=$progress", band.top >= 0f && band.bottom <= 1f)
                assertTrue(band.width > 0.05f && band.height > 0.05f)
                // Fit-cover crop: source pixels shown keep the card's aspect ratio.
                val srcAspect = (band.width * scene.SOURCE_WIDTH) / (band.height * scene.SOURCE_HEIGHT)
                assertClose(w / h, srcAspect, 1e-3f)
                // Edges map to the card edges exactly; the centre maps to the centre.
                assertClose(0f, band.screenX(band.left, w), 0.01f)
                assertClose(w, band.screenX(band.right, w), 0.01f)
                assertClose(0f, band.screenY(band.top, h), 0.01f)
                assertClose(h, band.screenY(band.bottom, h), 0.01f)
                assertClose(w / 2f, band.screenX((band.left + band.right) / 2f, w), 0.01f)
                assertClose(h / 2f, band.screenY((band.top + band.bottom) / 2f, h), 0.01f)

                // Every lantern, plant and bloom stays inside the frame.
                for (slot in allLit.lanterns) {
                    assertTrue(
                        "slot ${slot.index} (${slot.x},${slot.y}) outside $band at w=$w p=$progress",
                        band.contains(slot.x, slot.y, margin = 0.01f)
                    )
                    val cx = band.screenX(slot.x, w)
                    val cy = band.screenY(slot.y, h)
                    assertTrue(cx in 0f..w && cy in 0f..h)
                }
                for (plant in allLit.plants) {
                    assertTrue(
                        "plant (${plant.x},${plant.y}) outside $band at w=$w p=$progress",
                        band.contains(plant.x, plant.y, margin = 0.005f)
                    )
                }
                for (bloom in allLit.blooms) {
                    assertTrue(
                        "bloom ${bloom.spot} (${bloom.x},${bloom.y}) outside $band at w=$w p=$progress",
                        band.contains(bloom.x, bloom.y, margin = 0.005f)
                    )
                }
            }

            // Camera zoom narrows the crop monotonically; the end crop is tighter
            // than the start crop and stays inside the art.
            val bands = (0..10).map { scene.viewport(w, h, it / 10f, reduceMotion = false) }
            for (i in 1..bands.size - 1) {
                assertTrue("crop width not monotonic at w=$w", bands[i].width <= bands[i - 1].width + 1e-5f)
                assertTrue("crop height not monotonic at w=$w", bands[i].height <= bands[i - 1].height + 1e-5f)
            }
            assertTrue("end crop should be closer at w=$w", endBand.width < startBand.width - 0.05f)
            assertClose(1f / 1.15f, endBand.width, 0.005f)
            // Start framing is centred on BAND_CENTER_Y before vertical clamping.
            assertClose(scene.BAND_CENTER_Y, (startBand.top + startBand.bottom) / 2f, 0.005f)
            // End focus slides right/down toward boats and the path's end.
            val startCenterX = (startBand.left + startBand.right) / 2f
            val endCenterX = (endBand.left + endBand.right) / 2f
            assertTrue("end camera should pan right: $startCenterX → $endCenterX", endCenterX > startCenterX)
            assertTrue(endBand.left >= 0f && endBand.right <= 1f)
        }
    }

    @Test
    fun sceneFloatMappingBitForBitAndCoreRadiusScalesWithWidthAndSize() {
        val scene = JourneyScene
        val band = scene.viewport(1100f, 495f, 0.5f, reduceMotion = false)
        assertClose(0f, band.screenX(band.left, 1100f), 0.001f)
        assertClose(1100f, band.screenX(band.right, 1100f), 0.001f)
        assertClose(0f, band.screenY(band.top, 495f), 0.001f)
        assertClose(495f, band.screenY(band.bottom, 495f), 0.001f)
        // Band coordinates are deterministic and progress moves them smoothly.
        assertEquals(band, scene.viewport(1100f, 495f, 0.5f, reduceMotion = false))
        assertFalse(band == scene.viewport(1100f, 495f, 0.0f, reduceMotion = false))
        assertFalse(band == scene.viewport(1100f, 495f, 1.0f, reduceMotion = false))

        // Core radius: relative lantern size × card width (not card height) so
        // glows match the painted bowls at any card aspect.
        val big = scene.coreRadiusPx(scene.slots[0].size, 1100f)
        val far = scene.coreRadiusPx(scene.slots[13].size, 1100f)
        assertClose(33f, big, 0.01f)
        assertTrue("big $big far $far", big > far * 10f)
        assertTrue(far > 0f)
        assertClose(scene.coreRadiusPx(0.5f, 1100f) * 2f, scene.coreRadiusPx(0.5f, 2200f), 0.01f)
        assertEquals(0f, scene.coreRadiusPx(0f, 1100f))
    }

    @Test
    fun accessibilitySummaryDescribesShoreTrailLanternsAndPlants() {
        val scene = JourneyScene
        assertEquals(
            "Shore trail with 14 lanterns, 4 lit for days you opened the Word; small flowers grow beside each lit lantern.",
            scene.accessibilitySummary(14, 4)
        )
        assertTrue(scene.accessibilitySummary(14, 0).contains("none lit yet"))
        assertTrue(scene.accessibilitySummary(14, 1).contains("1 lit for days you opened the Word"))
        assertTrue(scene.accessibilitySummary(14, 14).contains("all 14 lit"))
        assertTrue(scene.accessibilitySummary(1, 1).startsWith("Shore trail with 1 lantern, all 1 lit"))
        assertTrue(scene.hintText().contains("14 days · each lantern along the shore trail is a day you opened the Word."))
        assertTrue(scene.hintText().contains("flower"))

        // The Android UI picks a localized plural string from these counts/kinds.
        val none = scene.accessibility(14, 0)
        assertEquals(14, none.lanternCount)
        assertEquals(0, none.litCount)
        assertEquals(SceneAccessibilityKind.NONE_LIT, none.kind)
        assertEquals(SceneAccessibilityKind.SOME_LIT, scene.accessibility(14, 4).kind)
        assertEquals(SceneAccessibilityKind.ALL_LIT, scene.accessibility(14, 14).kind)
        assertEquals(SceneAccessibilityKind.ALL_LIT, scene.accessibility(14, 15).kind)
        assertEquals(SceneAccessibilityKind.ALL_LIT, scene.accessibility(1, 1).kind)

        val model = scene.build(days(setOf(1, 4, 13)), readingDaysThisYear = 6)
        assertEquals(SceneAccessibilityKind.SOME_LIT, model.accessibility.kind)
        assertEquals(14, model.accessibility.lanternCount)
        assertEquals(3, model.accessibility.litCount)
        assertEquals(scene.accessibilitySummary(14, 3), model.accessibilitySummary)
    }

    @Test
    fun reduceMotionSettingParsesSafely() {
        val scene = JourneyScene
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
        assertNull(scene.parseOptionalFlag("maybe"))
        assertEquals(true, scene.parseOptionalFlag(" TRUE "))
        assertEquals(false, scene.parseOptionalFlag("0"))
    }

    @Test
    fun movieCameraWalksPathAndEndsOnBoats() {
        val scene = JourneyScene
        val start = scene.movieCamera(0f)
        val end = scene.movieCamera(1f)
        assertEquals(1.0f, start.zoom, 0.001f)
        assertEquals(2.25f, end.zoom, 0.001f)
        // Ends turned left toward the boats, not at the village.
        assertTrue(end.focusX < start.focusX)
        // Zoom never goes backwards during the walk.
        var previous = 0f
        for (i in 0..100) {
            val zoom = scene.movieCamera(i / 100f).zoom
            assertTrue("zoom decreased at $i", zoom >= previous - 0.0001f)
            previous = zoom
        }
        // Out-of-range fractions clamp to the ends.
        assertEquals(start, scene.movieCamera(-1f))
        assertEquals(end, scene.movieCamera(2f))
    }

    @Test
    fun movieViewportStaysInsideArtAndFramesBoats() {
        val scene = JourneyScene
        for ((w, h) in listOf(324f to 280f, 700f to 315f, 1080f to 520f)) {
            for (i in 0..20) {
                val band = scene.viewportForCamera(w, h, scene.movieCamera(i / 20f))
                assertTrue(band.left >= 0f && band.top >= 0f)
                assertTrue(band.right <= 1f && band.bottom <= 1f)
                assertTrue(band.width > 0f && band.height > 0f)
            }
            // The nearest boats (about 0.40, 0.45) are in frame at the hold.
            val endBand = scene.viewportForCamera(w, h, scene.movieCamera(1f))
            assertTrue("boats out of frame at ${w}x$h", endBand.contains(0.40f, 0.45f))
        }
    }

    @Test
    fun lanternsLightAsCameraPasses() {
        val scene = JourneyScene
        assertEquals(0f, scene.lanternReveal(0, 0f), 0.001f)
        assertEquals(1f, scene.lanternReveal(0, 1f), 0.001f)
        assertEquals(1f, scene.lanternReveal(13, 1f), 0.001f)
        // Foreground lanterns reveal before far ones.
        assertTrue(scene.lanternReveal(0, 0.2f) > scene.lanternReveal(13, 0.2f))
    }

    @Test
    fun walkBobSettlesAtBothEnds() {
        val scene = JourneyScene
        assertEquals(0f, scene.walkBob(0f, 1.3f), 0.0001f)
        assertEquals(0f, scene.walkBob(1f, 1.3f), 0.0001f)
        assertTrue(kotlin.math.abs(scene.walkBob(0.5f, 0.36f)) > 0f)
    }
}
