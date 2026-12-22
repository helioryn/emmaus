package com.btaylor.emmaus.desktop

import com.btaylor.emmaus.data.ActivityDay
import java.time.LocalDate
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin

/**
 * Pure model for the Journey's living garden-path scene (no Compose types, so
 * it is unit-tested without a UI harness).
 *
 * The scene is one golden-hour panorama ([SOURCE_WIDTH]×[SOURCE_HEIGHT], 21:9)
 * shown as a wide banner. Fourteen lanterns stand along the winding path — one
 * for each of the last fourteen days ([SLOT_COUNT]) — and each lantern is lit
 * when that day was read. A lit lantern grows a small plant beside it, and the
 * year's reading days ([SceneModel.byYear]) add tiny extra blooms along the
 * path. Six of the slots are calibrated to lanterns already painted into the
 * art; the rest are interpolated deterministically between them.
 */
object DesktopJourneyScene {
    /** Lanterns along the path; matches `DesktopUserStore.recentActivityDays(14)`. */
    const val SLOT_COUNT = 14

    /** Committed panorama dimensions (`desktop/src/main/resources/journey-scene.webp`). */
    const val SOURCE_WIDTH = 2016
    const val SOURCE_HEIGHT = 864
    const val SOURCE_ASPECT = SOURCE_WIDTH.toFloat() / SOURCE_HEIGHT

    /** Extra blooms from `readingDaysThisYear` are capped so the path stays calm. */
    const val MAX_EXTRA_BLOOMS = 20

    /**
     * The banner crops a horizontal band of the 21:9 art. The band is centred a
     * little below the middle of the panorama (the garden, path and lanterns)
     * and its height is whatever the banner aspect shows; [visibleBand] keeps
     * the mapping used for both the image and every overlay exact.
     */
    const val BAND_CENTER_Y = 0.56f

    /**
     * Banner height is proportional to width (≈180dp at 1100dp wide), clamped.
     * The lower clamp helps narrow windows; the upper clamp only bites on very
     * wide windows, where [visibleBand] shifts the crop to keep the lanterns in frame.
     */
    const val BANNER_HEIGHT_RATIO = 0.16f
    const val MIN_BANNER_HEIGHT_DP = 112f
    const val MAX_BANNER_HEIGHT_DP = 360f

    /** The crop never ends above this source-y, so the lantern row and blooms stay visible. */
    private const val BAND_MAX_BOTTOM_NEEDED = 0.745f
    private const val BAND_MAX_CENTER = 0.66f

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

    /** A procedural lantern post never runs past this fraction of the banner height. */
    const val POST_LENGTH_RATIO = 4.4f
    private const val POST_MAX_BOTTOM_RATIO = 0.992f

    /**
     * The scene is drawn with 4% overscan and up to 1.8% hover parallax, so a
     * clamped post is sized against this fraction of the banner height: its
     * end stays inside the visible strip even at the worst-case parallax shift
     * (0.992 × 0.965 ≈ 0.957, mapped to ≈ 0.994 of the banner by the transform).
     */
    const val POST_VISIBLE_HEIGHT_RATIO = 0.965f

    /**
     * Lanterns painted into `journey-scene.webp`, measured from the art
     * (normalized 0–1 source coordinates). `size` is apparent lantern size
     * relative to the big foreground lantern (1.0); `slotIndex` assigns each
     * painted lantern to one of the fourteen day slots.
     */
    val paintedLanterns: List<PaintedLantern> = listOf(
        PaintedLantern(slotIndex = 0, x = 0.143f, y = 0.643f, size = 1.00f),  // big foreground-left lantern
        PaintedLantern(slotIndex = 2, x = 0.203f, y = 0.569f, size = 0.19f),  // small lantern behind it
        PaintedLantern(slotIndex = 5, x = 0.308f, y = 0.596f, size = 0.19f),  // small lantern at the first bend
        PaintedLantern(slotIndex = 8, x = 0.435f, y = 0.613f, size = 0.185f), // tiny lantern mid-path
        PaintedLantern(slotIndex = 10, x = 0.490f, y = 0.641f, size = 0.32f), // mid lantern
        PaintedLantern(slotIndex = 13, x = 0.771f, y = 0.688f, size = 0.54f)  // right lantern (today's slot)
    )

    /** Fourteen calibrated slots: painted anchors plus deterministic interpolation. */
    val slots: List<SlotCalibration> by lazy { calibrateSlots() }

    /** Deterministic drifting dust motes/fireflies (banner-normalized coords). */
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
                y.coerceIn(0.50f, 0.72f),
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
        val prev = allSlots.getOrNull(index - 1)
        val next = allSlots.getOrNull(index + 1)
        val leftRoom = if (prev == null) raw else {
            (slot.x - prev.x - PLANT_LANTERN_CLEARANCE * prev.size).coerceIn(0f, raw)
        }
        val rightRoom = if (next == null) raw else {
            (next.x - slot.x - PLANT_LANTERN_CLEARANCE * next.size).coerceIn(0f, raw)
        }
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
        val dy = 0.028f + 0.018f * slot.size + 0.006f * hash01(index, 3)
        return PlantTarget(
            x = (slot.x + side * offset).coerceIn(0.025f, 0.975f),
            y = (slot.y + dy).coerceIn(0.56f, 0.732f),
            kind = kind,
            scale = 0.62f + 0.34f * slot.size + 0.12f * hash01(index, 7),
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
        val x = 0.045f + spot * (0.91f / (MAX_EXTRA_BLOOMS - 1)) +
            (hash01(spot, 12) - 0.5f) * 0.03f
        val y = 0.652f + hash01(spot, 13) * 0.070f
        return Bloom(
            spot = spot,
            x = x.coerceIn(0.02f, 0.98f),
            y = y.coerceIn(0.60f, 0.728f),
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

    /** Banner-normalized position of a mote at [timeSeconds]; static when reduced motion is on. */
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

    /** Banner height for a content width: proportional (≈180dp at 1100dp), clamped. */
    fun bannerHeightDp(widthDp: Float): Float {
        if (widthDp <= 0f) return MIN_BANNER_HEIGHT_DP
        return (widthDp * BANNER_HEIGHT_RATIO).coerceIn(MIN_BANNER_HEIGHT_DP, MAX_BANNER_HEIGHT_DP)
    }

    /** Screen radius of a lantern's bright glass core for a relative [size] at [bannerHeightPx]. */
    fun coreRadiusPx(size: Float, bannerHeightPx: Float): Float = bannerHeightPx * 0.105f * size

    /**
     * Where a procedural lantern's post stops, clamped inside the banner so it
     * never clips at the bottom edge (desktop review: slot 12 clipped 2–3px;
     * same clamp as Android/macOS). The UI passes the overscan-inset height
     * ([POST_VISIBLE_HEIGHT_RATIO] × banner height) so the clamp also survives
     * the 4% overscan and hover parallax transform.
     */
    fun proceduralPostEndY(cy: Float, core: Float, bannerHeightPx: Float): Float =
        minOf(cy + core * POST_LENGTH_RATIO, bannerHeightPx * POST_MAX_BOTTOM_RATIO)

    /**
     * The slice of the 21:9 art visible in a width×height banner. Both the
     * image draw and every overlay use this mapping, so lantern glows and
     * planted flowers stay on the painted lanterns at any banner width.
     */
    fun visibleBand(widthPx: Float, heightPx: Float): Band {
        if (widthPx <= 0f || heightPx <= 0f) return Band(0.37f, 0.75f)
        val fraction = (heightPx * SOURCE_ASPECT / widthPx).coerceIn(0.05f, 1f)
        var center = BAND_CENTER_Y
        // On very wide, height-capped banners the band gets thinner; shift it
        // down a little so the lanterns and the blooms below them stay in frame.
        if (center + fraction / 2f < BAND_MAX_BOTTOM_NEEDED) {
            center = (BAND_MAX_BOTTOM_NEEDED - fraction / 2f).coerceAtMost(BAND_MAX_CENTER)
        }
        val top = (center - fraction / 2f).coerceIn(0f, (1f - fraction).coerceAtLeast(0f))
        return Band(top, top + fraction)
    }

    /** Pure x/y mapping from normalized source art coordinates to banner pixels. */
    data class Band(val top: Float, val bottom: Float) {
        val height: Float get() = bottom - top
        fun screenX(nx: Float, width: Float): Float = nx * width
        fun screenY(ny: Float, height: Float): Float = (ny - top) / (bottom - top) * height
        fun contains(ny: Float, margin: Float = 0f): Boolean = ny >= top + margin && ny <= bottom - margin
    }

    /** One narration for screen readers: lantern count, lit days and how plants follow. */
    fun accessibilitySummary(lanternCount: Int, litCount: Int): String {
        val lanterns = if (lanternCount == 1) "1 lantern" else "$lanternCount lanterns"
        return when {
            litCount <= 0 ->
                "Garden path with $lanterns, none lit yet; each day you open the Word lights one and grows a flower beside it."
            litCount >= lanternCount ->
                "Garden path with $lanterns, all $litCount lit for days you opened the Word; small flowers grow beside each lit lantern."
            else ->
                "Garden path with $lanterns, $litCount lit for days you opened the Word; small flowers grow beside each lit lantern."
        }
    }

    /** Visible hint under the banner, matching the lanterns and blooms shown. */
    fun hintText(): String =
        "14 days · each lantern is a day you opened the Word. Lit lanterns grow a flower beside them; days read this year add small blooms along the path."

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

/** A lantern painted into the panorama, measured from the art. */
data class PaintedLantern(
    val slotIndex: Int,
    val x: Float,
    val y: Float,
    val size: Float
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

/** A drifting dust mote / firefly (banner-normalized position). */
data class Mote(
    val x: Float,
    val y: Float,
    val drift: Float,
    val rise: Float,
    val phase: Float,
    val size: Float
)

/** Everything the Compose banner needs to draw the scene for one day's data. */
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
