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
    private val today = LocalDate.of(2026, 12, 22)

    /** Fourteen days ending today; [read] holds indices where 0 = oldest, 13 = today. */
    private fun days(read: Set<Int>): List<ActivityDay> =
        (0 until DesktopJourneyScene.SLOT_COUNT).map { i ->
            ActivityDay(today.minusDays((13 - i).toLong()), i in read)
        }

    private fun assertClose(expected: Float, actual: Float, tolerance: Float = 1e-4f) {
        assertTrue(abs(expected - actual) <= tolerance, "expected $expected but was $actual")
    }

    @Test
    fun slotsAreCalibratedToPaintedLampsAndInterpolatedBetweenSameSideAnchors() {
        val scene = DesktopJourneyScene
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
            assertTrue(anchor.x in 0.14f..0.86f, "anchor x ${anchor.x}")
            assertTrue(anchor.y in 0.37f..0.575f, "anchor y ${anchor.y}")
            assertTrue(anchor.size in 0.06f..1.0f, "anchor size ${anchor.size}")
        }

        // Measured lamp landmarks from concept-galilee.webp (normalized bowl centres):
        // big foreground bowls left/right of the trail, and the far lamp at the village.
        val left = scene.paintedLanterns.first { it.slotIndex == 0 }
        val right = scene.paintedLanterns.first { it.slotIndex == 1 }
        assertEquals(1.0f, left.size)
        assertTrue(left.x in 0.15f..0.16f && left.y in 0.55f..0.565f, "left bowl $left")
        assertTrue(right.x in 0.84f..0.85f && right.y in 0.56f..0.575f, "right bowl $right")
        assertTrue(right.size in 0.80f..0.86f, "right bowl should be a little smaller than left: ${right.size}")
        val far = scene.paintedLanterns.first { it.slotIndex == 13 }
        assertTrue(far.x in 0.63f..0.64f && far.y in 0.375f..0.385f, "far lamp $far")
        assertTrue(far.size < 0.08f, "far lamp should be tiny: ${far.size}")

        // Both sides of the path are represented among the painted lamps.
        assertTrue(scene.paintedLanterns.any { it.x < 0.5f } && scene.paintedLanterns.any { it.x > 0.6f })

        // Depth recedes foreground → background (oldest → today): apparent
        // sizes never grow along the slot order.
        for (i in 1 until slots.size) {
            assertTrue(
                slots[i].size <= slots[i - 1].size + 1e-5f,
                "slot $i size ${slots[i].size} should not exceed slot ${i - 1} size ${slots[i - 1].size}"
            )
        }

        // Every slot is on the picture, with the same bounds the art calibration used.
        for (i in slots.indices) {
            val slot = slots[i]
            assertTrue(slot.x in 0.02f..0.98f, "slot $i x ${slot.x}")
            assertTrue(slot.y in 0.36f..0.60f, "slot $i y ${slot.y}")
            assertTrue(slot.size in 0.06f..1.0f, "slot $i size ${slot.size}")
        }
        // No two slots collide (min normalized separation stays above ~0.02).
        for (i in slots.indices) for (j in i + 1 until slots.size) {
            val dx = slots[i].x - slots[j].x
            val dy = slots[i].y - slots[j].y
            assertTrue(dx * dx + dy * dy >= 0.015f * 0.015f, "slots $i and $j too close")
        }
        assertEquals(12, slots.count { it.painted })
        assertEquals(2, slots.count { !it.painted })

        // Interpolated slots sit between their bracketing same-side painted anchors
        // and are deterministic.
        for (i in slots.indices) {
            val slot = slots[i]
            if (slot.painted) continue
            val prev = scene.paintedLanterns.last { it.slotIndex < i }
            val next = scene.paintedLanterns.first { it.slotIndex > i }
            assertTrue(
                slot.x in minOf(prev.x, next.x)..maxOf(prev.x, next.x),
                "slot $i x ${slot.x} between ${prev.x} and ${next.x}"
            )
            assertTrue(
                slot.size >= minOf(prev.size, next.size) - 1e-5f &&
                    slot.size <= maxOf(prev.size, next.size) + 1e-5f,
                "slot $i size ${slot.size}"
            )
            val minY = minOf(prev.y, next.y) - 0.0035f
            val maxY = maxOf(prev.y, next.y) + 0.0035f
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
                assertTrue(plant.y in 0.37f..0.64f, "plant y ${plant.y}")
                assertTrue(plant.scale in 0.25f..1.2f, "plant scale ${plant.scale}")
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

        // Plants scale with the lantern's apparent size: the foreground lamp's
        // sprig is clearly bigger than a far village lamp's.
        val all = DesktopJourneyScene.build(days((0 until 14).toSet()), readingDaysThisYear = 0)
        val frontPlant = assertNotNull(all.lanterns[0].plant)
        val farPlant = assertNotNull(all.lanterns[13].plant)
        assertTrue(frontPlant.scale > farPlant.scale * 2f, "front ${frontPlant.scale} far ${farPlant.scale}")

        // Kinds vary across all fourteen lit slots (no single repeated sprite).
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
        // Side selection and clearance are deterministic across rebuilds.
        val again = DesktopJourneyScene.build(days((0 until 14).toSet()), readingDaysThisYear = 0)
        assertEquals(model.plants, again.plants)
        for (slot in model.lanterns) {
            val plant = slot.plant ?: continue
            val side = if (plant.x < slot.x) "left" else "right"
            assertEquals(side, if (again.lanterns[slot.index].plant!!.x < again.lanterns[slot.index].x) "left" else "right")
        }
    }

    @Test
    fun proceduralLanternPostsStayInsideTheCard() {
        val scene = DesktopJourneyScene
        // Mirrors drawJourneyScene's 4% overscan + worst-case hover parallax.
        fun worstCaseScreenY(y: Float, h: Float): Float =
            h / 2f + (y - h / 2f) * 1.04f + 0.018f * 1.04f * h

        for (w in listOf(500f, 600f, 800f, 1100f, 1280f, 1440f, 2400f)) {
            val h = scene.sceneHeightDp(w)
            for (progress in listOf(0f, 0.5f, 1f)) {
                val band = scene.viewport(w, h, progress, reduceMotion = false)
                for (s in scene.slots) {
                    val screenY = band.screenY(s.y, h)
                    assertTrue(screenY in 0f..h, "slot y off-card at w=$w p=$progress: $screenY")
                    val radius = scene.coreRadiusPx(s.size, w)
                    // The shared clamp never passes the card bottom.
                    val end = scene.proceduralPostEndY(screenY, radius, h)
                    assertTrue(end <= h * 0.992f + 1e-3f, "post end $end past card $h at w=$w")
                    assertTrue(end <= h, "post end $end at w=$w")
                    // With the UI's overscan inset, the post also stays on screen after the transform.
                    val clampedForScene = scene.proceduralPostEndY(
                        screenY, radius, h * scene.POST_VISIBLE_HEIGHT_RATIO
                    )
                    val onScreen = worstCaseScreenY(clampedForScene, h)
                    assertTrue(onScreen <= h + 1e-3f, "post on-screen end $onScreen past card $h at w=$w")
                    // The clamp still leaves a post below the lantern body
                    // (procedural posts are only drawn for interpolated slots).
                    if (!s.painted) {
                        assertTrue(
                            clampedForScene > screenY + radius * 1.15f,
                            "post too short at w=$w p=$progress slot x=${s.x}: $clampedForScene"
                        )
                    }
                }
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
            assertTrue(bloom.x in 0.115f..0.955f, "bloom x ${bloom.x}")
            assertTrue(bloom.y in 0.47f..0.64f, "bloom y ${bloom.y}")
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
    fun sceneHeightIsTallResponsiveAndClamped() {
        val scene = DesktopJourneyScene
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
        val scene = DesktopJourneyScene
        assertEquals(0f, scene.cameraProgress(0))
        assertEquals(0f, scene.cameraProgress(-5))
        assertClose(0.5f, scene.cameraProgress(30), 1e-4f)
        assertEquals(1f, scene.cameraProgress(60))
        assertEquals(1f, scene.cameraProgress(61))
        assertEquals(1f, scene.cameraProgress(400))
    }

    @Test
    fun cameraInterpolationIsMonotonicClampedAndStaticUnderReducedMotion() {
        val scene = DesktopJourneyScene
        val start = scene.cameraFor(0f, reduceMotion = false)
        val end = scene.cameraFor(1f, reduceMotion = false)
        assertEquals(1.0f, start.zoom)
        assertEquals(1.15f, end.zoom)
        assertEquals(0.50f, start.focusX)
        assertEquals(0.515f, end.focusX)
        assertEquals(0.47f, start.focusY)
        assertEquals(0.48f, end.focusY)
        assertTrue(end.zoom in 1.05f..1.25f, "zoom should stay modest: ${end.zoom}")

        // Out-of-range progress clamps to the start/end framings.
        assertEquals(start, scene.cameraFor(-2f, reduceMotion = false))
        assertEquals(start, scene.cameraFor(0f, reduceMotion = false))
        assertEquals(end, scene.cameraFor(1f, reduceMotion = false))
        assertEquals(end, scene.cameraFor(3f, reduceMotion = false))

        // Zoom and focus move monotonically across the 0..1 range with smooth easing.
        val steps = 20
        val samples = (0..steps).map { scene.cameraFor(it / steps.toFloat(), reduceMotion = false) }
        for (i in 1..steps) {
            assertTrue(samples[i].zoom >= samples[i - 1].zoom - 1e-5f, "zoom not monotonic at $i")
            assertTrue(samples[i].focusX >= samples[i - 1].focusX - 1e-5f, "focusX not monotonic at $i")
            assertTrue(samples[i].focusY >= samples[i - 1].focusY - 1e-5f, "focusY not monotonic at $i")
        }
        assertTrue(samples.distinct().size >= steps, "camera should move continuously")
        // Smoothstep midpoint sits half-way between start and end.
        val mid = scene.cameraFor(0.5f, reduceMotion = false)
        assertClose((start.zoom + end.zoom) / 2f, mid.zoom)
        assertClose((start.focusX + end.focusX) / 2f, mid.focusX)
        assertClose((start.focusY + end.focusY) / 2f, mid.focusY)
        // Gentle start and end: the first step moves less than a linear ramp would.
        val firstStep = samples[1].zoom - samples[0].zoom
        val linearStep = (end.zoom - start.zoom) / steps
        assertTrue(firstStep < linearStep, "camera should ease in: $firstStep vs $linearStep")

        // Reduced motion: static end-state framing, whatever the progress.
        for (p in listOf(0f, 0.25f, 0.5f, 1f)) {
            assertEquals(end, scene.cameraFor(p, reduceMotion = true))
        }
        assertEquals(end, scene.cameraFor(0.1f, reduceMotion = true))
    }

    @Test
    fun viewportFillsTheCardKeepsAspectAndKeepsLampsInFrame() {
        val scene = DesktopJourneyScene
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
            assertEquals(h, scene.sceneHeightDp(w), "layout height should match sceneHeightDp")
            val startBand = scene.viewport(w, h, 0f, reduceMotion = false)
            val endBand = scene.viewport(w, h, 1f, reduceMotion = false)
            val reducedBand = scene.viewport(w, h, 0f, reduceMotion = true)
            assertEquals(endBand, reducedBand, "reduced motion should hold the end-state crop at w=$w")
            assertEquals(endBand, scene.viewport(w, h, 0.4f, reduceMotion = true))

            for (progress in listOf(0f, 0.25f, 0.5f, 0.75f, 1f)) {
                val band = scene.viewport(w, h, progress, reduceMotion = false)
                assertTrue(band.left >= 0f && band.right <= 1f, "band x $band at w=$w p=$progress")
                assertTrue(band.top >= 0f && band.bottom <= 1f, "band y $band at w=$w p=$progress")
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
                        band.contains(slot.x, slot.y, margin = 0.01f),
                        "slot ${slot.index} (${slot.x},${slot.y}) outside $band at w=$w p=$progress"
                    )
                    val cx = band.screenX(slot.x, w)
                    val cy = band.screenY(slot.y, h)
                    assertTrue(cx in 0f..w && cy in 0f..h)
                }
                for (plant in allLit.plants) {
                    assertTrue(
                        band.contains(plant.x, plant.y, margin = 0.005f),
                        "plant (${plant.x},${plant.y}) outside $band at w=$w p=$progress"
                    )
                }
                for (bloom in allLit.blooms) {
                    assertTrue(
                        band.contains(bloom.x, bloom.y, margin = 0.005f),
                        "bloom ${bloom.spot} (${bloom.x},${bloom.y}) outside $band at w=$w p=$progress"
                    )
                }
            }

            // Camera zoom narrows the crop monotonically; the end crop is tighter
            // than the start crop and stays inside the art.
            val bands = (0..10).map { scene.viewport(w, h, it / 10f, reduceMotion = false) }
            for (i in 1..bands.size - 1) {
                assertTrue(bands[i].width <= bands[i - 1].width + 1e-5f, "crop width not monotonic at w=$w")
                assertTrue(bands[i].height <= bands[i - 1].height + 1e-5f, "crop height not monotonic at w=$w")
            }
            assertTrue(endBand.width < startBand.width - 0.05f, "end crop should be closer at w=$w")
            assertClose(1f / 1.15f, endBand.width, 0.005f)
            // Start framing is centred on BAND_CENTER_Y before vertical clamping.
            assertClose(scene.BAND_CENTER_Y, (startBand.top + startBand.bottom) / 2f, 0.005f)
            // End focus slides right/down toward boats and the path's end.
            val startCenterX = (startBand.left + startBand.right) / 2f
            val endCenterX = (endBand.left + endBand.right) / 2f
            assertTrue(endCenterX > startCenterX, "end camera should pan right: $startCenterX → $endCenterX")
            assertTrue(endBand.left >= 0f && endBand.right <= 1f)
        }
    }

    @Test
    fun sceneFloatMappingBitForBitAndCoreRadiusScalesWithWidthAndSize() {
        val scene = DesktopJourneyScene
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
        assertTrue(big > far * 10f, "big $big far $far")
        assertTrue(far > 0f)
        assertClose(scene.coreRadiusPx(0.5f, 1100f) * 2f, scene.coreRadiusPx(0.5f, 2200f), 0.01f)
        assertEquals(0f, scene.coreRadiusPx(0f, 1100f))
    }

    @Test
    fun accessibilitySummaryDescribesLanternsAndPlants() {
        val scene = DesktopJourneyScene
        assertEquals(
            "Shore trail with 14 lanterns, 4 lit for days you opened the Word; small flowers grow beside each lit lantern.",
            scene.accessibilitySummary(14, 4)
        )
        assertTrue(scene.accessibilitySummary(14, 0).contains("none lit yet"))
        assertTrue(scene.accessibilitySummary(14, 1).contains("1 lit for days you opened the Word"))
        assertTrue(scene.accessibilitySummary(14, 14).contains("all 14 lit"))
        assertTrue(scene.accessibilitySummary(1, 1).startsWith("Shore trail with 1 lantern, all 1 lit"))

        val model = scene.build(days(setOf(1, 4, 13)), readingDaysThisYear = 6)
        assertEquals(scene.accessibilitySummary(14, 3), model.accessibilitySummary)
        assertTrue(scene.hintText().contains("14 days · each lantern along the shore trail is a day you opened the Word."))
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
