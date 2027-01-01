package com.btaylor.emmaus.desktop

import com.btaylor.emmaus.data.ActivityDay
import java.time.LocalDate
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin

/**
 * Pure model for the Journey's living Galilee shore-trail scene (no Compose
 * types, so it is unit-tested without a UI harness).
 *
 * The scene is one golden-hour oil-painting ([SOURCE_WIDTH]×[SOURCE_HEIGHT],
 * 4:3) shown as a tall, display-sized card: the art fills the card width and
 * the visible slice is a cover crop. Fourteen lantern slots follow the stone
 * lamps along the trail from foreground to background — one for each of the
 * last fourteen days ([SLOT_COUNT], oldest first, today last) — and each slot
 * is lit when that day was read. A lit lantern grows a small plant beside it,
 * and the year's reading days ([SceneModel.byYear]) add tiny extra blooms along
 * the trail. Twelve of the slots are calibrated to oil lamps already painted
 * into the art (both sides of the path, receding into the village); two are
 * interpolated deterministically between same-side anchors.
 *
 * A progress camera ([cameraFor]) gently zooms and pans the cover crop toward
 * the boats and the path's end as the year's reading days accumulate. All
 * overlays are drawn through the same [Band] viewport mapping as the image, so
 * glows, plants and blooms stay anchored to the painting at any card size.
 */
object DesktopJourneyScene {
    /** Lanterns along the trail; matches `DesktopUserStore.recentActivityDays(14)`. */
    const val SLOT_COUNT = 14

    /** Committed art dimensions (`desktop/src/main/resources/journey-scene-v2.webp`). */
    const val SOURCE_WIDTH = 1920
    const val SOURCE_HEIGHT = 1440
    const val SOURCE_ASPECT = SOURCE_WIDTH.toFloat() / SOURCE_HEIGHT

    /** Extra blooms from `readingDaysThisYear` are capped so the trail stays calm. */
    const val MAX_EXTRA_BLOOMS = 20

    /**
     * Card height is proportional to its width (0.45 × width — a tall,
     * display-sized scene instead of the old banner), clamped to 280–520dp.
     * [sceneHeightDp] can also cap the height at 55% of an available window
     * height when one is measurable; the Journey's LazyColumn gives unbounded
     * height, so the UI relies on the width clamp and the 520dp max cap
     * (520dp is under 55% of a typical ≥960dp-tall desktop window).
     */
    const val SCENE_HEIGHT_RATIO = 0.45f
    const val MIN_SCENE_HEIGHT_DP = 280f
    const val MAX_SCENE_HEIGHT_DP = 520f
    const val MAX_WINDOW_HEIGHT_FRACTION = 0.55f

    /**
     * Vertical centre of the base (zoom 1.0) cover crop. The card is wider than
     * the 4:3 art, so the crop shows a horizontal band around this source-y:
     * high enough for the village and the receding lamps (y ≈ 0.38), low enough
     * for the foreground lamps and their plants (y ≈ 0.62).
     */
    const val BAND_CENTER_Y = 0.47f

    /**
     * Progress camera, driven by the year's reading days:
     * `progress = clamp(readingDaysThisYear / 60)`. Start (0) shows the widest
     * view (zoom 1.0, the full art width); end (1) is a modest 1.15× zoom with
     * the focus panned slightly right/down toward the boats and the trail's
     * end in the village, while the foreground lamps stay in frame (the end
     * crop's left edge is 0.080, just inside the left bowl's handle). Total
     * motion is deliberately small so it never feels like a fly-through.
     * Reduced motion holds the end-state framing statically.
     */
    const val CAMERA_PROGRESS_DAYS = 60f
    const val CAMERA_START_ZOOM = 1.0f
    const val CAMERA_END_ZOOM = 1.15f
    const val CAMERA_START_FOCUS_X = 0.50f
    const val CAMERA_END_FOCUS_X = 0.515f
    const val CAMERA_START_FOCUS_Y = 0.47f
    const val CAMERA_END_FOCUS_Y = 0.48f
    const val MOVIE_DURATION_MS = 14_000
    const val MOVIE_CAPTION_FROM = 0.86f

    private val MOVIE_KEYFRAMES = listOf(
        MovieKeyframe(0.00f, 1.00f, 0.500f, 0.500f),
        MovieKeyframe(0.18f, 1.28f, 0.510f, 0.535f),
        MovieKeyframe(0.42f, 1.55f, 0.535f, 0.490f),
        MovieKeyframe(0.68f, 1.85f, 0.520f, 0.455f),
        MovieKeyframe(0.88f, 2.15f, 0.465f, 0.440f),
        MovieKeyframe(1.00f, 2.25f, 0.450f, 0.440f)
    )

    /** Screen radius of a lantern's bright core per relative lantern size × card width. */
    const val CORE_RADIUS_WIDTH_RATIO = 0.030f

    const val GROWTH_DELAY_SECONDS = 0.25f
    const val GROWTH_STAGGER_SECONDS = 0.09f
    const val GROWTH_DURATION_SECONDS = 0.75f
    const val BLOOM_DELAY_SECONDS = 0.55f
    const val BLOOM_STAGGER_SECONDS = 0.055f
    const val LATEST_BLINK_PERIOD_SECONDS = 3.2f

    const val MOTE_COUNT = 12
    val TAU: Float = (PI * 2.0).toFloat()

    /**
     * A plant's base stays this many "lantern sizes" away horizontally from a
     * neighbouring lantern's centre, so leaves never sprout on top of a
     * neighbour (same normalized clearance as Android/macOS). Ported from the
     * Android slice after the PR #60 review (slot 9's plant landed on painted
     * lantern slot 10).
     */
    const val PLANT_LANTERN_CLEARANCE = 0.055f

    /** A procedural lantern post never runs past this fraction of the card height. */
    const val POST_LENGTH_RATIO = 4.4f
    private const val POST_MAX_BOTTOM_RATIO = 0.992f

    /**
     * The scene is drawn with 4% overscan and up to 1.8% hover parallax, so a
     * clamped post is sized against this fraction of the card height: its
     * end stays inside the visible strip even at the worst-case parallax shift
     * (0.992 × 0.965 ≈ 0.957, mapped to ≈ 0.994 of the card by the transform).
     */
    const val POST_VISIBLE_HEIGHT_RATIO = 0.965f

    /**
     * Oil lamps painted into `journey-scene-v2.webp`, measured from the art
     * (normalized 0–1 source coordinates of the bowl/flame centre; `size` is
     * the bowl width relative to the big foreground-left lamp, 1.0). Slots run
     * foreground → background along the trail (oldest → today), so sizes
     * recede with the index. Twelve lamps are visible on both sides of the
     * path: foreground left/right, boats-ledge left, right post, then the
     * line of small lamps receding into the village. `slotIndex` assigns each
     * painted lamp to one of the fourteen day slots (slots 4 and 9 are
     * interpolated between bracketing anchors along the trail).
     */
    val paintedLanterns: List<PaintedLantern> = listOf(
        PaintedLantern(slotIndex = 0, x = 0.155f, y = 0.558f, size = 1.000f),  // foreground-left bowl (oldest)
        PaintedLantern(slotIndex = 1, x = 0.845f, y = 0.568f, size = 0.830f),  // foreground-right bowl
        PaintedLantern(slotIndex = 2, x = 0.383f, y = 0.506f, size = 0.360f),  // left post beside the boats
        PaintedLantern(slotIndex = 3, x = 0.679f, y = 0.476f, size = 0.260f),  // right post mid-trail
        PaintedLantern(slotIndex = 5, x = 0.490f, y = 0.466f, size = 0.180f),  // left bowl above the boat
        PaintedLantern(slotIndex = 6, x = 0.557f, y = 0.442f, size = 0.135f),  // left lamp
        PaintedLantern(slotIndex = 7, x = 0.573f, y = 0.415f, size = 0.100f),  // left lamp
        PaintedLantern(slotIndex = 8, x = 0.677f, y = 0.419f, size = 0.090f),  // right lamp
        PaintedLantern(slotIndex = 10, x = 0.588f, y = 0.401f, size = 0.084f), // left lamp
        PaintedLantern(slotIndex = 11, x = 0.654f, y = 0.395f, size = 0.073f), // right lamp
        PaintedLantern(slotIndex = 12, x = 0.615f, y = 0.388f, size = 0.073f), // left lamp
        PaintedLantern(slotIndex = 13, x = 0.635f, y = 0.379f, size = 0.067f)  // far lamp at the village (today)
    )

    /** Fourteen calibrated slots: twelve painted anchors plus two interpolated. */
    val slots: List<SlotCalibration> by lazy { calibrateSlots() }

    /** Deterministic drifting dust motes/fireflies (card-normalized coords). */
    val motes: List<Mote> by lazy { List(MOTE_COUNT) { moteAt(it) } }

    private val bloomOrder: List<Int> by lazy {
        (0 until MAX_EXTRA_BLOOMS).sortedBy { hash01(it, 11) }
    }

    private fun calibrateSlots(): List<SlotCalibration> {
        val out = ArrayList<SlotCalibration>(SLOT_COUNT)
        for (i in 0 until SLOT_COUNT) {
            val anchor = paintedLanterns.firstOrNull { it.slotIndex == i }
            if (anchor != null) {
                out += SlotCalibration(anchor.x, anchor.y, anchor.size, painted = true)
                continue
            }
            val prev = paintedLanterns.last { it.slotIndex < i }
            val next = paintedLanterns.first { it.slotIndex > i }
            val t = (i - prev.slotIndex).toFloat() / (next.slotIndex - prev.slotIndex)
            val x = lerp(prev.x, next.x, t)
            // Tiny deterministic wobble so interpolated lanterns do not sit on a ruler line.
            val y = lerp(prev.y, next.y, t) + (hash01(i, 1) - 0.5f) * 0.006f
            val size = lerp(prev.size, next.size, t)
            out += SlotCalibration(
                x.coerceIn(0.02f, 0.98f),
                y.coerceIn(0.36f, 0.60f),
                size,
                painted = false
            )
        }
        return out
    }

    /**
     * Builds the scene for the recent days (`recentActivityDays(14)`, oldest
     * first, today last) and the number of days read this year. Fewer than
     * fourteen days are right-aligned so the newest day is always today's slot;
     * the scene always shows fourteen lanterns.
     */
    fun build(days: List<ActivityDay>, readingDaysThisYear: Int): SceneModel {
        val window = days.takeLast(SLOT_COUNT)
        val offset = SLOT_COUNT - window.size
        val lanterns = slots.mapIndexed { index, slot ->
            val day = window.getOrNull(index - offset)
            val lit = day?.read == true
            LanternSlot(
                index = index,
                date = day?.date,
                x = slot.x,
                y = slot.y,
                size = slot.size,
                painted = slot.painted,
                lit = lit,
                isLatest = index == SLOT_COUNT - 1,
                glowPhase = phaseFor(index),
                plant = if (lit) plantFor(index, slot, slots) else null
            )
        }
        return SceneModel(
            lanterns = lanterns,
            blooms = blooms(readingDaysThisYear),
            byYear = readingDaysThisYear.coerceAtLeast(0)
        )
    }

    /**
     * Small plants/flowers sprouting beside every lit lantern. The base sits
     * below the glass and on whichever side has more room before a neighbouring
     * lantern, so a sprout never grows on top of the next lantern (slot 9 and
     * 10 in the desktop review). Deterministic: ties fall back to index parity.
     */
    private fun plantFor(index: Int, slot: SlotCalibration, allSlots: List<SlotCalibration>): PlantTarget {
        val kind = kindFor(hash01(index, 4))
        val raw = 0.010f + 0.014f * hash01(index, 2) + 0.008f * slot.size
        val preferredSide = if (index % 2 == 0) -1f else 1f
        // Slots follow the trail's depth (both sides of the path), not a left-
        // to-right row, so the clear space is measured against the nearest
        // lantern on each side in source-x order rather than slot index order.
        var leftLimit = 0f
        var rightLimit = 1f
        for (other in allSlots) {
            if (other === slot) continue
            if (other.x < slot.x) {
                leftLimit = maxOf(leftLimit, other.x + PLANT_LANTERN_CLEARANCE * other.size)
            } else if (other.x > slot.x) {
                rightLimit = minOf(rightLimit, other.x - PLANT_LANTERN_CLEARANCE * other.size)
            }
        }
        val leftRoom = (slot.x - leftLimit).coerceIn(0f, raw)
        val rightRoom = (rightLimit - slot.x).coerceIn(0f, raw)
        val side: Float
        val offset: Float
        when {
            leftRoom > rightRoom + 1e-5f -> {
                side = -1f
                offset = leftRoom
            }
            rightRoom > leftRoom + 1e-5f -> {
                side = 1f
                offset = rightRoom
            }
            else -> {
                side = preferredSide
                offset = if (side < 0f) leftRoom else rightRoom
            }
        }
        val dy = 0.024f + 0.016f * slot.size + 0.006f * hash01(index, 3)
        return PlantTarget(
            x = (slot.x + side * offset).coerceIn(0.025f, 0.975f),
            y = (slot.y + dy).coerceIn(0.37f, 0.64f),
            kind = kind,
            // Plants scale with their lantern's apparent size (the foreground
            // bowl gets a full sprig; the far village lamps get a tiny one).
            scale = 0.24f + 0.82f * slot.size + 0.10f * hash01(index, 7),
            lean = (hash01(index, 8) - 0.5f) * 28f,
            phase = hash01(index, 10) * TAU
        )
    }

    /** Extra tiny blooms along the path for the year's reading days, capped at [MAX_EXTRA_BLOOMS]. */
    fun blooms(readingDaysThisYear: Int): List<Bloom> {
        val count = readingDaysThisYear.coerceIn(0, MAX_EXTRA_BLOOMS)
        if (count == 0) return emptyList()
        return bloomOrder.take(count).map { spot -> bloomAt(spot) }
    }

    private fun bloomAt(spot: Int): Bloom {
        // Kept inside the region every camera framing shows (both the zoom-out
        // start and the 1.15× end crop at the widest cards), along the flower
        // beds flanking the lower trail.
        val x = 0.13f + spot * (0.81f / (MAX_EXTRA_BLOOMS - 1)) +
            (hash01(spot, 12) - 0.5f) * 0.03f
        val y = 0.48f + hash01(spot, 13) * 0.15f
        return Bloom(
            spot = spot,
            x = x.coerceIn(0.115f, 0.955f),
            y = y.coerceIn(0.47f, 0.64f),
            kind = kindFor(hash01(spot, 14)),
            scale = 0.52f + 0.34f * hash01(spot, 15),
            phase = hash01(spot, 16) * TAU
        )
    }

    private fun kindFor(bucket: Float): PlantKind = when {
        bucket < 0.28f -> PlantKind.POPPY
        bucket < 0.56f -> PlantKind.DAISY
        bucket < 0.82f -> PlantKind.LAVENDER
        else -> PlantKind.LEAF_SHOOT
    }

    private fun phaseFor(index: Int): Float = hash01(index, 9) * TAU

    /**
     * Lantern glow strength at [timeSeconds] since the screen opened.
     * Lit lanterns flicker slowly; today's lantern (the latest slot) breathes
     * with a slower, deeper blink so it is easy to pick out. Unlit lanterns do
     * not glow, and reduced motion is a steady, fully lit frame.
     */
    fun glowIntensity(slot: LanternSlot, timeSeconds: Float, reduceMotion: Boolean): Float {
        if (!slot.lit) return 0f
        if (reduceMotion) return 1f
        if (slot.isLatest) {
            val wave = 0.5f + 0.5f * sin(timeSeconds * (TAU / LATEST_BLINK_PERIOD_SECONDS) + slot.glowPhase)
            return (0.62f + 0.38f * wave.pow(1.6f)).coerceIn(0.5f, 1f)
        }
        val slow = sin(timeSeconds * 2.1f + slot.glowPhase) * sin(timeSeconds * 0.63f + slot.glowPhase * 1.7f)
        val fast = sin(timeSeconds * 7.3f + slot.glowPhase * 2.3f)
        return (0.86f + 0.10f * slow + 0.04f * fast).coerceIn(0.7f, 1f)
    }

    /**
     * Growth (0→1 with a gentle overshoot) of the plant beside lantern [index].
     * Staggered per slot and immediate in reduced-motion mode.
     */
    fun growthProgress(index: Int, timeSeconds: Float, reduceMotion: Boolean): Float {
        if (reduceMotion) return 1f
        val start = GROWTH_DELAY_SECONDS + index * GROWTH_STAGGER_SECONDS
        return easeOutBack(((timeSeconds - start) / GROWTH_DURATION_SECONDS).coerceIn(0f, 1f))
    }

    /** Growth of the [order]th extra bloom (already spot-indexed by [blooms]). */
    fun bloomGrowth(order: Int, timeSeconds: Float, reduceMotion: Boolean): Float {
        if (reduceMotion) return 1f
        val start = BLOOM_DELAY_SECONDS + order * BLOOM_STAGGER_SECONDS
        return easeOutBack(((timeSeconds - start) / GROWTH_DURATION_SECONDS).coerceIn(0f, 1f))
    }

    private fun easeOutBack(t: Float): Float {
        if (t <= 0f) return 0f
        if (t >= 1f) return 1f
        val c1 = 1.4f
        val c3 = c1 + 1f
        val u = t - 1f
        return 1f + c3 * u * u * u + c1 * u * u
    }

    private fun moteAt(i: Int): Mote = Mote(
        x = hash01(i, 31),
        y = 0.12f + hash01(i, 32) * 0.76f,
        drift = 0.004f + hash01(i, 33) * 0.010f,
        rise = 0.006f + hash01(i, 34) * 0.010f,
        phase = hash01(i, 35) * TAU,
        size = 0.6f + hash01(i, 36) * 0.8f
    )

    /** Card-normalized position of a mote at [timeSeconds]; static when reduced motion is on. */
    fun motePosition(mote: Mote, timeSeconds: Float, reduceMotion: Boolean): Pair<Float, Float> {
        if (reduceMotion) return mote.x to mote.y
        val x = ((mote.x + mote.drift * timeSeconds) % 1f + 1f) % 1f
        val y = (mote.y +
            sin(timeSeconds * 0.35f + mote.phase) * 0.03f +
            sin(timeSeconds * 0.19f + mote.phase * 1.3f) * mote.rise * 0.5f
            ).coerceIn(0.04f, 0.96f)
        return x to y
    }

    fun moteAlpha(mote: Mote, timeSeconds: Float, reduceMotion: Boolean): Float {
        if (reduceMotion) return (0.20f + 0.10f * mote.size).coerceAtMost(0.5f)
        val pulse = 0.5f + 0.5f * sin(timeSeconds * 0.8f + mote.phase)
        return ((0.16f + 0.30f * pulse) * mote.size).coerceAtMost(0.6f)
    }

    /** Hover parallax shift in [-1, 1]; zero when reduced motion is on. */
    fun parallaxShift(hoverX: Float, hoverY: Float, reduceMotion: Boolean): Pair<Float, Float> =
        if (reduceMotion) 0f to 0f else hoverX.coerceIn(-1f, 1f) to hoverY.coerceIn(-1f, 1f)

    /**
     * Tall display-sized scene-card height for a content [widthDp]:
     * `clamp(width × 0.45, 280, 520)` dp. When [availableHeightDp] is given
     * and positive, the height is also capped at 55% of it (never below the
     * 280dp floor). The Compose Journey list has unbounded item height, so the
     * UI calls this with the width only and relies on the 520dp cap.
     */
    fun sceneHeightDp(widthDp: Float, availableHeightDp: Float? = null): Float {
        val base = if (widthDp <= 0f) {
            MIN_SCENE_HEIGHT_DP
        } else {
            (widthDp * SCENE_HEIGHT_RATIO).coerceIn(MIN_SCENE_HEIGHT_DP, MAX_SCENE_HEIGHT_DP)
        }
        if (availableHeightDp == null || availableHeightDp <= 0f) return base
        val windowCap = (availableHeightDp * MAX_WINDOW_HEIGHT_FRACTION)
            .coerceAtLeast(MIN_SCENE_HEIGHT_DP)
        return base.coerceAtMost(windowCap)
    }

    /** Screen radius of a lantern's bright core: relative [size] × card width. */
    fun coreRadiusPx(size: Float, cardWidthPx: Float): Float =
        cardWidthPx * CORE_RADIUS_WIDTH_RATIO * size

    /**
     * Where a procedural lantern's post stops, clamped inside the card so it
     * never clips at the bottom edge (same clamp as Android/macOS). The UI
     * passes the overscan-inset height ([POST_VISIBLE_HEIGHT_RATIO] × card
     * height) so the clamp also survives the 4% overscan and hover parallax
     * transform.
     */
    fun proceduralPostEndY(cy: Float, core: Float, cardHeightPx: Float): Float =
        minOf(cy + core * POST_LENGTH_RATIO, cardHeightPx * POST_MAX_BOTTOM_RATIO)

    /**
     * Camera progress from the year's reading days: `clamp(days / 60)`.
     * `readingDaysThisYear` is the single existing store signal the Journey
     * card already reads; 0 means start framing, 60+ reading days means the
     * fully progressed framing. (Same-day elapsed fraction still drives the
     * progress bar; it is not used for the camera.)
     */
    fun cameraProgress(readingDaysThisYear: Int): Float =
        (readingDaysThisYear.coerceAtLeast(0) / CAMERA_PROGRESS_DAYS).coerceIn(0f, 1f)

    /**
     * Pure progress camera: [p] is clamped to 0..1 and eased with smoothstep so
     * zoom and focus glide without a start/stop jolt. Zoom is monotonic
     * (1.0 → 1.15) and the focus slides slightly right/down toward the boats
     * and the trail's end. Reduced motion returns the end-state framing
     * statically, whatever the progress.
     */
    fun cameraFor(progressFraction: Float, reduceMotion: Boolean): Camera {
        if (reduceMotion) return Camera(CAMERA_END_ZOOM, CAMERA_END_FOCUS_X, CAMERA_END_FOCUS_Y)
        val p = progressFraction.coerceIn(0f, 1f)
        val t = p * p * (3f - 2f * p)
        return Camera(
            zoom = lerp(CAMERA_START_ZOOM, CAMERA_END_ZOOM, t),
            focusX = lerp(CAMERA_START_FOCUS_X, CAMERA_END_FOCUS_X, t),
            focusY = lerp(CAMERA_START_FOCUS_Y, CAMERA_END_FOCUS_Y, t)
        )
    }

    /** Camera path for the 14-second walk, matching Android's Journey movie. */
    fun movieCamera(progress: Float): Camera {
        val t = progress.coerceIn(0f, 1f)
        if (t <= MOVIE_KEYFRAMES.first().t) return MOVIE_KEYFRAMES.first().camera()
        if (t >= MOVIE_KEYFRAMES.last().t) return MOVIE_KEYFRAMES.last().camera()
        val index = MOVIE_KEYFRAMES.indexOfFirst { it.t >= t }.coerceAtLeast(1)
        val from = MOVIE_KEYFRAMES[index - 1]
        val to = MOVIE_KEYFRAMES[index]
        val local = ((t - from.t) / (to.t - from.t).coerceAtLeast(0.0001f)).coerceIn(0f, 1f)
        val eased = local * local * (3f - 2f * local)
        return Camera(
            zoom = exp(lerp(ln(from.zoom), ln(to.zoom), eased)),
            focusX = lerp(from.focusX, to.focusX, eased),
            focusY = lerp(from.focusY, to.focusY, eased)
        )
    }

    fun lanternReveal(slotIndex: Int, progress: Float): Float {
        val start = slotIndex.toFloat() / SLOT_COUNT
        val end = (slotIndex + 1).toFloat() / SLOT_COUNT
        val local = ((progress - start) / (end - start)).coerceIn(0f, 1f)
        return local * local * (3f - 2f * local)
    }

    fun walkBob(progress: Float, timeSeconds: Float): Float =
        sin(PI.toFloat() * progress.coerceIn(0f, 1f)) *
            sin(timeSeconds * 2.2f * TAU / 2f) * 0.003f

    /**
     * The slice of the art visible in a card of [widthPx]×[heightPx] for the
     * given [progressFraction] and reduced-motion flag. The base crop is a
     * fit-cover (full width on wide cards, full height on narrow ones) around
     * [Camera.focusX]/[Camera.focusY], then divided by the camera zoom and
     * clamped inside the image so no edge is ever sampled outside the art.
     * Both the image draw and every overlay use this mapping, so lantern
     * glows, plants and blooms stay on the painted lamps at any card aspect.
     */
    fun viewport(
        widthPx: Float,
        heightPx: Float,
        progressFraction: Float,
        reduceMotion: Boolean
    ): Band {
        if (widthPx <= 0f || heightPx <= 0f) return Band(0f, 0.20f, 1f, 0.74f)
        val camera = cameraFor(progressFraction, reduceMotion)
        return viewportForCamera(widthPx, heightPx, camera)
    }

    fun viewportForCamera(widthPx: Float, heightPx: Float, camera: Camera): Band {
        if (widthPx <= 0f || heightPx <= 0f) return Band(0f, 0.20f, 1f, 0.74f)
        val aspect = widthPx / heightPx
        val baseWidth: Float
        val baseHeight: Float
        if (aspect >= SOURCE_ASPECT) {
            baseWidth = 1f
            baseHeight = SOURCE_ASPECT / aspect
        } else {
            baseHeight = 1f
            baseWidth = aspect / SOURCE_ASPECT
        }
        val visibleWidth = (baseWidth / camera.zoom).coerceIn(0.05f, 1f)
        val visibleHeight = (baseHeight / camera.zoom).coerceIn(0.05f, 1f)
        val left = (camera.focusX - visibleWidth / 2f).coerceIn(0f, 1f - visibleWidth)
        val top = (camera.focusY - visibleHeight / 2f).coerceIn(0f, 1f - visibleHeight)
        return Band(left, top, left + visibleWidth, top + visibleHeight)
    }

    private data class MovieKeyframe(val t: Float, val zoom: Float, val focusX: Float, val focusY: Float) {
        fun camera() = Camera(zoom, focusX, focusY)
    }

    /** Start-framing viewport (zoom 1.0, no camera progress). */
    fun visibleBand(widthPx: Float, heightPx: Float): Band =
        viewport(widthPx, heightPx, progressFraction = 0f, reduceMotion = false)

    /** Pure normalized-to-screen mapping for the visible slice of the art. */
    data class Band(val left: Float, val top: Float, val right: Float, val bottom: Float) {
        val width: Float get() = right - left
        val height: Float get() = bottom - top
        fun screenX(nx: Float, widthPx: Float): Float = (nx - left) / (right - left) * widthPx
        fun screenY(ny: Float, heightPx: Float): Float = (ny - top) / (bottom - top) * heightPx
        fun contains(nx: Float, ny: Float, margin: Float = 0f): Boolean =
            nx >= left + margin && nx <= right - margin &&
                ny >= top + margin && ny <= bottom - margin
    }

    /** One narration for screen readers: lantern count, lit days and how plants follow. */
    fun accessibilitySummary(lanternCount: Int, litCount: Int): String = when {
        litCount <= 0 ->
            DesktopStrings.plural(DesktopStringKeys.journey_scene_a11y_none, lanternCount)
        litCount >= lanternCount ->
            DesktopStrings.plural(DesktopStringKeys.journey_scene_a11y_all, lanternCount)
        else ->
            DesktopStrings.plural(DesktopStringKeys.journey_scene_a11y_some, lanternCount, litCount)
    }

    /** Visible hint under the scene, matching the lanterns and blooms shown. */
    fun hintText(): String = DesktopStrings.text(DesktopStringKeys.journey_scene_hint)

    /**
     * Reduced-motion decision: an explicit app setting wins; otherwise the
     * platform's setting is used. Accepts `1/true/on/yes` and `0/false/off/no`.
     */
    fun reduceMotionFrom(settingsValue: String?, platformReduceMotion: Boolean): Boolean =
        parseOptionalFlag(settingsValue) ?: platformReduceMotion

    fun parseOptionalFlag(raw: String?): Boolean? = when (raw?.trim()?.lowercase()) {
        "1", "true", "on", "yes" -> true
        "0", "false", "off", "no" -> false
        else -> null
    }

    /** `gsettings get org.gnome.desktop.interface enable-animations` → reduced motion when off. */
    fun parseGnomeEnableAnimations(output: String?): Boolean? = parseOptionalFlag(output)

    /** `defaults read com.apple.universalaccess reduceMotion` → `1` means reduced motion. */
    fun parseMacReduceMotion(output: String?): Boolean? {
        val cleaned = output?.trim()?.trim('"')?.lowercase() ?: return null
        return when (cleaned) {
            "1", "true", "yes" -> true
            "0", "false", "no" -> false
            else -> null
        }
    }

    /**
     * Best-effort OS reduced-motion detection for the desktop preview (Linux
     * GNOME's animation setting, macOS Reduce Motion; unsupported platforms
     * report false). `EMMAUS_REDUCE_MOTION` overrides it for manual checks.
     */
    fun detectPlatformReduceMotion(): Boolean {
        parseOptionalFlag(System.getenv("EMMAUS_REDUCE_MOTION"))?.let { return it }
        return runCatching {
            when (DesktopPlatform.os()) {
                DesktopPlatform.Os.LINUX -> {
                    val out = runCommand(
                        listOf("gsettings", "get", "org.gnome.desktop.interface", "enable-animations"),
                        400
                    )
                    parseGnomeEnableAnimations(out) == false
                }
                DesktopPlatform.Os.MACOS -> {
                    val out = runCommand(
                        listOf("defaults", "read", "com.apple.universalaccess", "reduceMotion"),
                        400
                    )
                    parseMacReduceMotion(out) == true
                }
                DesktopPlatform.Os.WINDOWS -> false
            }
        }.getOrDefault(false)
    }

    private fun runCommand(command: List<String>, timeoutMillis: Long): String? {
        val process = ProcessBuilder(command).redirectErrorStream(true).start()
        return try {
            if (!process.waitFor(timeoutMillis, TimeUnit.MILLISECONDS)) {
                process.destroyForcibly()
                null
            } else {
                process.inputStream.bufferedReader().use { it.readText() }.trim()
            }
        } catch (_: Exception) {
            process.destroyForcibly()
            null
        }
    }

    /** Deterministic 0–1 hash from an index and salt (no RNG state). */
    internal fun hash01(index: Int, salt: Int): Float {
        var h = index * 374761393 + salt * 668265263
        h = (h xor (h ushr 13)) * 1274126177
        h = h xor (h ushr 16)
        return (h and 0x7fffffff) / 2147483647f
    }

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t
}

/** A lantern painted into the scene art, measured from the art. */
data class PaintedLantern(
    val slotIndex: Int,
    val x: Float,
    val y: Float,
    val size: Float
)

/** Progress camera state: zoom (≥1) and source-normalized focus point. */
data class Camera(
    val zoom: Float,
    val focusX: Float,
    val focusY: Float
)

/** A calibrated lantern slot in normalized source-art coordinates. */
data class SlotCalibration(
    val x: Float,
    val y: Float,
    val size: Float,
    val painted: Boolean
)

/** Kinds of small plants that sprout beside lit lanterns and along the path. */
enum class PlantKind { DAISY, POPPY, LAVENDER, LEAF_SHOOT }

/** A plant/flower that grows in at a fixed spot beside a lit lantern. */
data class PlantTarget(
    val x: Float,
    val y: Float,
    val kind: PlantKind,
    val scale: Float,
    val lean: Float,
    val phase: Float
)

/** One of the fourteen day lanterns in the scene. */
data class LanternSlot(
    val index: Int,
    val date: LocalDate?,
    val x: Float,
    val y: Float,
    val size: Float,
    val painted: Boolean,
    val lit: Boolean,
    val isLatest: Boolean,
    val glowPhase: Float,
    val plant: PlantTarget?
)

/** An extra small bloom earned by the year's reading days. */
data class Bloom(
    val spot: Int,
    val x: Float,
    val y: Float,
    val kind: PlantKind,
    val scale: Float,
    val phase: Float
)

/** A drifting dust mote / firefly (card-normalized position). */
data class Mote(
    val x: Float,
    val y: Float,
    val drift: Float,
    val rise: Float,
    val phase: Float,
    val size: Float
)

/** Everything the Compose scene card needs to draw the scene for one day's data. */
data class SceneModel(
    val lanterns: List<LanternSlot>,
    val blooms: List<Bloom>,
    val byYear: Int
) {
    val lanternCount: Int get() = lanterns.size
    val litCount: Int get() = lanterns.count { it.lit }
    val latest: LanternSlot? get() = lanterns.lastOrNull()
    val latestLit: Boolean get() = latest?.lit == true
    val plants: List<PlantTarget> get() = lanterns.mapNotNull { it.plant }
    val accessibilitySummary: String
        get() = DesktopJourneyScene.accessibilitySummary(lanternCount, litCount)
}
