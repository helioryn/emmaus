package com.btaylor.emmaus.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.BitmapFactory
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.fastForEach
import androidx.compose.ui.util.fastForEachIndexed
import com.btaylor.emmaus.AppViewModel
import com.btaylor.emmaus.R
import com.btaylor.emmaus.data.ActivityRhythm
import com.btaylor.emmaus.data.JourneyScene
import com.btaylor.emmaus.data.MilestoneProgress
import com.btaylor.emmaus.data.PlantKind
import com.btaylor.emmaus.data.SceneAccessibilityKind
import com.btaylor.emmaus.data.SceneModel
import com.btaylor.emmaus.data.UserStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Decodes the committed golden-hour Galilee scene off the UI thread once and
 * keeps it for later visits (the asset is already density-independent, so it
 * is decoded from `res/drawable-nodpi` at its 1920×1440 size).
 */
private object JourneySceneArtCache {
    @Volatile
    private var bitmap: ImageBitmap? = null

    @Volatile
    private var attempted: Boolean = false

    fun cached(): ImageBitmap? = if (attempted) bitmap else null

    fun load(context: Context): ImageBitmap? {
        if (attempted) return bitmap
        synchronized(this) {
            if (!attempted) {
                bitmap = runCatching {
                    BitmapFactory.decodeResource(
                        context.applicationContext.resources,
                        R.drawable.journey_scene_v2
                    )?.asImageBitmap()
                }.getOrNull()
                attempted = true
            }
        }
        return bitmap
    }
}

@Composable
private fun rememberJourneySceneImage(): ImageBitmap? {
    val context = LocalContext.current
    val image by produceState<ImageBitmap?>(
        initialValue = JourneySceneArtCache.cached(),
        key1 = context
    ) {
        if (value == null) {
            value = withContext(Dispatchers.IO) { JourneySceneArtCache.load(context) }
        }
    }
    return image
}

/**
 * Android's animator scale (and accessibility "remove animations", which sets
 * it to zero) is read once off the UI thread and cached for later visits.
 */
private object JourneyReduceMotionCache {
    @Volatile
    private var platform: Boolean? = null

    fun cached(): Boolean? = platform

    fun detect(context: Context): Boolean {
        platform?.let { return it }
        return synchronized(this) {
            platform ?: runCatching {
                val scale = Settings.Global.getFloat(
                    context.applicationContext.contentResolver,
                    Settings.Global.ANIMATOR_DURATION_SCALE,
                    1f
                )
                scale == 0f || !ValueAnimator.areAnimatorsEnabled()
            }.getOrDefault(false).also { platform = it }
        }
    }
}

/**
 * Reduced motion honours a stored `reduceMotion` app setting first and
 * otherwise the Android animator scale / accessibility "remove animations"
 * setting. The platform probe runs off the UI thread and is cached, so
 * recomposition never re-queries it.
 */
@Composable
internal fun rememberJourneyReduceMotion(user: UserStore): Boolean {
    val context = LocalContext.current
    val platform by produceState<Boolean?>(
        initialValue = JourneyReduceMotionCache.cached(),
        key1 = context
    ) {
        if (value == null) {
            value = withContext(Dispatchers.IO) { JourneyReduceMotionCache.detect(context) }
        }
    }
    return JourneyScene.reduceMotionFrom(user.setting("reduceMotion"), platform ?: false)
}

/**
 * The merged Journey card: one tall, display-sized Galilee shore-trail scene
 * with fourteen lanterns (one per recent day), lit lantern glows, small plants
 * that sprout beside each lit lantern, extra blooms for the year's reading
 * days, drifting dust motes and a gentle progress camera toward the boats and
 * the path's end. Data comes from the existing store; the pure model lives in
 * [JourneyScene].
 */
@Composable
internal fun JourneySceneCard(
    vm: AppViewModel,
    rhythm: ActivityRhythm.Stats,
    next: MilestoneProgress?
) {
    val c = Emmaus.colors
    val context = LocalContext.current
    val user = vm.user
    val recent = user.recentActivityDays(JourneyScene.SLOT_COUNT)
    val daysThisYear = user.readingDaysThisYear
    val model = remember(recent, daysThisYear) { JourneyScene.build(recent, daysThisYear) }
    val elapsed = LocalDate.now().dayOfYear
    val fraction = if (elapsed > 0) (daysThisYear.toFloat() / elapsed).coerceIn(0f, 1f) else 0f
    // Camera progress is the same "days read this year" signal the card
    // already reads: clamp(days / 60), see JourneyScene.cameraProgress.
    val cameraProgress = JourneyScene.cameraProgress(daysThisYear)
    val image = rememberJourneySceneImage()
    val reduceMotion = rememberJourneyReduceMotion(user)
    val shape = RoundedCornerShape(18.dp)

    val accessibility = model.accessibility
    val summaryText = when (accessibility.kind) {
        SceneAccessibilityKind.NONE_LIT -> pluralStringResource(
            R.plurals.journey_scene_a11y_none,
            accessibility.lanternCount,
            accessibility.lanternCount
        )
        SceneAccessibilityKind.SOME_LIT -> pluralStringResource(
            R.plurals.journey_scene_a11y_some,
            accessibility.lanternCount,
            accessibility.lanternCount,
            accessibility.litCount
        )
        SceneAccessibilityKind.ALL_LIT -> pluralStringResource(
            R.plurals.journey_scene_a11y_all,
            accessibility.lanternCount,
            accessibility.lanternCount
        )
    }

    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.surface)
            .border(0.7.dp, c.accent.copy(alpha = 0.25f), shape)
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            // The LazyColumn item has unbounded height, so the height is the
            // pure width clamp (0.45 × width, 280–520dp); the 520dp cap keeps
            // the card under ~55% of a typical phone/tablet window height.
            val sceneHeight = JourneyScene.sceneHeightDp(maxWidth.value).dp
            JourneySceneBanner(
                user = user,
                model = model,
                image = image,
                reduceMotion = reduceMotion,
                progressFraction = cameraProgress,
                summaryText = summaryText,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(sceneHeight)
            )
        }
        Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionLabel(stringResource(R.string.journey_the_garden_path))
                Spacer(Modifier.weight(1f))
                Text(
                    stringResource(R.string.journey_days_of_year, daysThisYear, elapsed),
                    color = c.muted,
                    fontSize = 9.5.sp
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.journey_scene_hint),
                color = c.muted,
                fontSize = 10.sp,
                lineHeight = 15.sp
            )
            Spacer(Modifier.height(12.dp))
            LinearProgressIndicator(
                progress = { fraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp)),
                color = c.accent,
                trackColor = c.border.copy(alpha = 0.6f)
            )
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                JourneyStat("${user.streak}", stringResource(R.string.journey_day_streak), Modifier.weight(1f))
                JourneyStat("${rhythm.bestStreak}", stringResource(R.string.journey_best_streak), Modifier.weight(1f))
                JourneyStat("${user.readingDaysTotal}", stringResource(R.string.journey_days_read), Modifier.weight(1f))
                JourneyStat("$daysThisYear", stringResource(R.string.journey_days_this_year_label), Modifier.weight(1f))
            }
            next?.let { item ->
                Spacer(Modifier.height(12.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(c.accent.copy(alpha = 0.07f))
                        .padding(horizontal = 11.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        stringResource(R.string.journey_next_mark),
                        color = c.accent,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(
                            R.string.journey_milestone_remaining,
                            milestoneTitle(context, item.milestone),
                            item.remaining
                        ),
                        color = c.ink.copy(alpha = 0.85f),
                        fontSize = 10.5.sp
                    )
                }
            }
        }
    }
}

@Composable
internal fun JourneyStat(value: String, label: String, modifier: Modifier = Modifier) {
    val c = Emmaus.colors
    Column(modifier) {
        Text(
            value,
            color = c.ink,
            fontFamily = ReadingFont,
            fontSize = 19.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
        Text(label, color = c.muted, fontSize = 8.5.sp, lineHeight = 10.sp, maxLines = 2)
    }
}

@Composable
private fun JourneySceneBanner(
    user: UserStore,
    model: SceneModel,
    image: ImageBitmap?,
    reduceMotion: Boolean,
    progressFraction: Float,
    summaryText: String,
    modifier: Modifier = Modifier
) {
    val time = remember { mutableFloatStateOf(0f) }
    val touchX = remember { mutableFloatStateOf(0f) }
    val touchY = remember { mutableFloatStateOf(0f) }
    val smoothX = remember { mutableFloatStateOf(0f) }
    val smoothY = remember { mutableFloatStateOf(0f) }

    LaunchedEffect(reduceMotion) {
        if (reduceMotion) {
            time.floatValue = 0f
            smoothX.floatValue = 0f
            smoothY.floatValue = 0f
            return@LaunchedEffect
        }
        val start = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                time.floatValue = (now - start) / 1_000_000_000f
                smoothX.floatValue += (touchX.floatValue - smoothX.floatValue) * 0.09f
                smoothY.floatValue += (touchY.floatValue - smoothY.floatValue) * 0.09f
            }
        }
    }

    // The Journey movie: a 14-second walk up the path to the boats.
    // Autoplays once a day on first visit; Play/Pause/Skip/Replay after
    // that. Reduced motion never autoplays and jumps straight to the
    // boats still. Destination is never gated by reading progress.
    val scope = rememberCoroutineScope()
    val movieT = remember { Animatable(0f) }
    var movieActive by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(false) }
    val today = remember { LocalDate.now().toString() }

    fun playMovie() {
        movieActive = true
        playing = true
        scope.launch {
            if (movieT.value >= 1f) movieT.snapTo(0f)
            val remaining = ((1f - movieT.value) * JourneyScene.MOVIE_DURATION_MS).toInt()
            movieT.animateTo(1f, tween(remaining.coerceAtLeast(1), easing = LinearEasing))
            playing = false
            if (movieT.value >= 1f) user.setSetting("journeyMovieSeenDate", today)
        }
    }

    LaunchedEffect(image, reduceMotion) {
        if (image != null && !reduceMotion &&
            user.setting("journeyMovieSeenDate") != today && !movieActive
        ) {
            playMovie()
        }
    }

    Box(modifier) {
        Canvas(
            Modifier
                .matchParentSize()
                .semantics {
                    role = Role.Image
                    contentDescription = summaryText
                }
                .pointerInput(reduceMotion) {
                    if (reduceMotion) return@pointerInput
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            when (event.type) {
                                PointerEventType.Press, PointerEventType.Move -> {
                                    val pos = event.changes.firstOrNull()?.position ?: continue
                                    val w = size.width.coerceAtLeast(1)
                                    val h = size.height.coerceAtLeast(1)
                                    touchX.floatValue = ((pos.x / w) * 2f - 1f).coerceIn(-1f, 1f)
                                    touchY.floatValue = ((pos.y / h) * 2f - 1f).coerceIn(-1f, 1f)
                                }
                                PointerEventType.Release, PointerEventType.Exit -> {
                                    touchX.floatValue = 0f
                                    touchY.floatValue = 0f
                                }
                                else -> Unit
                            }
                        }
                    }
                }
        ) {
            drawJourneyScene(
                image = image,
                model = model,
                timeSeconds = time.floatValue,
                reduceMotion = reduceMotion,
                progressFraction = progressFraction,
                parallaxX = if (movieActive) 0f else smoothX.floatValue,
                parallaxY = if (movieActive) 0f else smoothY.floatValue,
                movieT = if (movieActive) movieT.value else null
            )
        }

        val t = movieT.value
        if (movieActive && t > JourneyScene.MOVIE_CAPTION_FROM) {
            val alpha = ((t - JourneyScene.MOVIE_CAPTION_FROM) /
                (1f - JourneyScene.MOVIE_CAPTION_FROM)).coerceIn(0f, 1f)
            Column(
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 16.dp, bottom = 34.dp, end = 120.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.Black.copy(alpha = 0.45f * alpha))
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .semantics { contentDescription = "" }
            ) {
                Text(
                    stringResource(R.string.journey_movie_caption),
                    color = Color.White.copy(alpha = alpha),
                    fontFamily = ReadingFont,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    stringResource(R.string.journey_movie_caption_ref),
                    color = Color.White.copy(alpha = 0.85f * alpha),
                    fontSize = 10.sp
                )
            }
        }

        Row(
            Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 12.dp, bottom = 26.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (movieActive && t >= 1f && !playing) {
                MovieChip(stringResource(R.string.journey_movie_back)) {
                    movieActive = false
                    scope.launch { movieT.snapTo(0f) }
                }
                MovieControl(
                    Icons.Filled.Replay,
                    stringResource(R.string.journey_movie_replay)
                ) {
                    scope.launch { movieT.snapTo(0f) }
                    playMovie()
                }
            } else if (playing) {
                MovieControl(
                    Icons.Filled.Pause,
                    stringResource(R.string.journey_movie_pause)
                ) {
                    playing = false
                    scope.launch { movieT.stop() }
                }
                MovieControl(
                    Icons.Filled.SkipNext,
                    stringResource(R.string.journey_movie_skip)
                ) {
                    playing = false
                    scope.launch {
                        movieT.snapTo(1f)
                        user.setSetting("journeyMovieSeenDate", today)
                    }
                }
            } else {
                MovieControl(
                    Icons.Filled.PlayArrow,
                    stringResource(R.string.journey_movie_play)
                ) {
                    if (reduceMotion) {
                        // No travel: straight to the boats still + caption.
                        movieActive = true
                        scope.launch { movieT.snapTo(1f) }
                    } else {
                        playMovie()
                    }
                }
            }
        }

        if (movieActive) {
            LinearProgressIndicator(
                progress = { movieT.value },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(3.dp),
                color = Emmaus.colors.accent,
                trackColor = Color.Black.copy(alpha = 0.25f)
            )
        }
    }
}

@Composable
private fun MovieControl(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit
) {
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(Color.Black.copy(alpha = 0.45f))
            .clickable(role = Role.Button) { onClick() }
            .padding(9.dp)
            .semantics { contentDescription = description }
    ) {
        Icon(icon, contentDescription = description, tint = Color.White)
    }
}

@Composable
private fun MovieChip(label: String, onClick: () -> Unit) {
    Text(
        label,
        color = Color.White,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(Color.Black.copy(alpha = 0.45f))
            .clickable(role = Role.Button) { onClick() }
            .padding(horizontal = 12.dp, vertical = 9.dp)
    )
}

/**
 * Draws the whole scene in one pass so the painting and every overlay share
 * the exact same viewport mapping ([JourneyScene.viewport]).
 */
private fun DrawScope.drawJourneyScene(
    image: ImageBitmap?,
    model: SceneModel,
    timeSeconds: Float,
    reduceMotion: Boolean,
    progressFraction: Float = 0f,
    parallaxX: Float = 0f,
    parallaxY: Float = 0f,
    movieT: Float? = null
) {
    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f) return
    val restingBand = JourneyScene.viewport(w, h, progressFraction, reduceMotion)
    val band = if (movieT != null) {
        JourneyScene.viewportForCamera(w, h, JourneyScene.movieCamera(movieT))
    } else {
        restingBand
    }
    // Overlays must grow with the movie zoom or glows/plants shrink
    // relative to the painted lamps they sit on.
    val overlayScale = if (movieT != null) {
        (restingBand.width / band.width).coerceIn(1f, 2.6f)
    } else {
        1f
    }
    fun reveal(slotIndex: Int): Float =
        if (movieT != null) JourneyScene.lanternReveal(slotIndex, movieT) else 1f
    fun onScreen(x: Float, y: Float): Boolean =
        movieT == null || band.contains(x, y, margin = -0.18f)
    val (px, py) = JourneyScene.parallaxShift(parallaxX, parallaxY, reduceMotion)

    // Art and lantern/plant overlays share one transform, so a glow or flower
    // never drifts off its painted lantern. The 4% overscan hides the edges
    // during the small touch parallax.
    val bob = if (movieT != null && !reduceMotion) {
        JourneyScene.walkBob(movieT, timeSeconds) * h
    } else {
        0f
    }
    withTransform({
        scale(1.04f, 1.04f, pivot = center)
        translate(px * w * 0.012f, py * h * 0.018f + bob)
    }) {
        drawSceneImage(image, band, w, h)
        drawAtmosphere(w, h)

        model.lanterns.fastForEach { slot ->
            if (!onScreen(slot.x, slot.y)) return@fastForEach
            if (!slot.lit) {
                val cx = band.screenX(slot.x, w)
                val cy = band.screenY(slot.y, h)
                val core = JourneyScene.coreRadiusPx(slot.size, w) * overlayScale
                // Painted lanterns are dimmed; interpolated slots get their own dark lantern.
                if (slot.painted) drawUnlitDim(cx, cy, core) else drawProceduralLantern(cx, cy, core, lit = false, cardHeight = h)
            }
        }

        // Halos sit behind the procedural frames so the silhouettes stay crisp.
        model.lanterns.fastForEach { slot ->
            if (!slot.lit || !onScreen(slot.x, slot.y)) return@fastForEach
            val cx = band.screenX(slot.x, w)
            val cy = band.screenY(slot.y, h)
            val core = JourneyScene.coreRadiusPx(slot.size, w) * overlayScale
            val intensity = JourneyScene.glowIntensity(slot, timeSeconds, reduceMotion) * reveal(slot.index)
            drawLanternHalo(cx, cy, core, intensity)
        }

        model.lanterns.fastForEach { slot ->
            if (!slot.lit || slot.painted || !onScreen(slot.x, slot.y)) return@fastForEach
            val cx = band.screenX(slot.x, w)
            val cy = band.screenY(slot.y, h)
            val core = JourneyScene.coreRadiusPx(slot.size, w) * overlayScale
            drawProceduralLantern(cx, cy, core, lit = true, cardHeight = h)
        }

        model.lanterns.fastForEach { slot ->
            if (!slot.lit || !onScreen(slot.x, slot.y)) return@fastForEach
            val cx = band.screenX(slot.x, w)
            val cy = band.screenY(slot.y, h)
            val core = JourneyScene.coreRadiusPx(slot.size, w) * overlayScale
            val intensity = JourneyScene.glowIntensity(slot, timeSeconds, reduceMotion) * reveal(slot.index)
            drawLanternCore(cx, cy, core, intensity)
        }

        model.lanterns.fastForEach { slot ->
            if (!onScreen(slot.x, slot.y)) return@fastForEach
            val plant = slot.plant ?: return@fastForEach
            val grow = JourneyScene.growthProgress(slot.index, timeSeconds, reduceMotion) * reveal(slot.index)
            if (grow <= 0f) return@fastForEach
            val sway = if (reduceMotion) 0f else sin(timeSeconds * 0.8f + plant.phase) * 2.6f
            drawPlantShape(
                kind = plant.kind,
                baseX = band.screenX(plant.x, w),
                baseY = band.screenY(plant.y, h),
                height = h * 0.100f * plant.scale * grow * overlayScale,
                rotationDegrees = plant.lean + sway,
                alpha = 1f
            )
        }

        model.blooms.fastForEachIndexed { order, bloom ->
            val grow = JourneyScene.bloomGrowth(order, timeSeconds, reduceMotion)
            if (grow <= 0f) return@fastForEachIndexed
            val sway = if (reduceMotion) 0f else sin(timeSeconds * 0.7f + bloom.phase) * 2.2f
            val lean = (JourneyScene.hash01(bloom.spot, 17) - 0.5f) * 22f
            drawPlantShape(
                kind = bloom.kind,
                baseX = band.screenX(bloom.x, w),
                baseY = band.screenY(bloom.y, h),
                height = h * 0.065f * bloom.scale * grow * overlayScale,
                rotationDegrees = lean + sway,
                alpha = 0.94f
            )
        }
    }

    drawMotes(w, h, timeSeconds, reduceMotion)
    drawVignette(w, h)
}

private fun DrawScope.drawSceneImage(
    image: ImageBitmap?,
    band: JourneyScene.Band,
    w: Float,
    h: Float
) {
    if (image == null) {
        drawRect(
            Brush.verticalGradient(
                listOf(Color(0xFFFFC98A), Color(0xFF8A9A56), Color(0xFF3E4A2A))
            ),
            size = Size(w, h)
        )
        return
    }
    val imgW = image.width
    val imgH = image.height
    val srcLeft = (band.left * imgW).roundToInt().coerceIn(0, imgW - 1)
    val srcRight = (band.right * imgW).roundToInt().coerceIn(srcLeft + 1, imgW)
    val srcTop = (band.top * imgH).roundToInt().coerceIn(0, imgH - 1)
    val srcBottom = (band.bottom * imgH).roundToInt().coerceIn(srcTop + 1, imgH)
    drawImage(
        image = image,
        srcOffset = IntOffset(srcLeft, srcTop),
        srcSize = IntSize(srcRight - srcLeft, srcBottom - srcTop),
        dstOffset = IntOffset.Zero,
        dstSize = IntSize(w.roundToInt().coerceAtLeast(1), h.roundToInt().coerceAtLeast(1)),
        filterQuality = FilterQuality.Medium
    )
}

private fun DrawScope.drawAtmosphere(w: Float, h: Float) {
    // Warm sunset wash from the upper right, keeping the golden-hour light.
    drawRect(
        Brush.radialGradient(
            colorStops = arrayOf(
                0f to Color(0x44FFC66D),
                0.55f to Color(0x22FFB35A),
                1f to Color(0x00FFB35A)
            ),
            center = Offset(w * 0.86f, -h * 0.1f),
            radius = w * 0.62f
        ),
        size = Size(w, h)
    )
    // Gentle darkening at the bottom so glows and plants read clearly.
    drawRect(
        Brush.verticalGradient(
            colorStops = arrayOf(
                0f to Color.Transparent,
                0.55f to Color.Transparent,
                1f to Color(0x55140D06)
            ),
            startY = 0f,
            endY = h
        ),
        size = Size(w, h)
    )
}

/** A small lantern for interpolated slots the art does not paint itself. */
private fun DrawScope.drawProceduralLantern(
    cx: Float,
    cy: Float,
    core: Float,
    lit: Boolean,
    cardHeight: Float
) {
    val frame = Color(0xFF4A3322).copy(alpha = 0.92f)
    val glass = if (lit) Color(0xFFFFD57C).copy(alpha = 0.96f) else Color(0xFF7A5B37).copy(alpha = 0.88f)
    val edge = (core * 0.14f).coerceAtLeast(1f)

    // Post down to the flowerbed, clamped inside the visible card so it never
    // clips at the bottom edge. The 4% overscan/parallax transform scales and
    // shifts the post, so the clamp uses the inset
    // [JourneyScene.POST_VISIBLE_HEIGHT_RATIO].
    val postTop = cy + core * 1.15f
    val postBottom = JourneyScene.proceduralPostEndY(
        cy,
        core,
        cardHeight * JourneyScene.POST_VISIBLE_HEIGHT_RATIO
    )
    if (postBottom > postTop) {
        drawLine(
            frame,
            Offset(cx, postTop),
            Offset(cx, postBottom),
            strokeWidth = (core * 0.22f).coerceAtLeast(1.2f),
            cap = StrokeCap.Round
        )
    }

    // Tapered glass pane.
    val glassPath = Path().apply {
        moveTo(cx - core * 0.82f, cy - core * 0.95f)
        lineTo(cx + core * 0.82f, cy - core * 0.95f)
        lineTo(cx + core * 0.68f, cy + core * 0.95f)
        lineTo(cx - core * 0.68f, cy + core * 0.95f)
        close()
    }
    drawPath(glassPath, glass)
    drawPath(glassPath, frame, style = Stroke(width = edge))
    drawLine(
        frame,
        Offset(cx, cy - core * 0.95f),
        Offset(cx, cy + core * 0.95f),
        strokeWidth = (core * 0.09f).coerceAtLeast(0.8f)
    )

    // Flared roof, ring handle and base bracket.
    val roof = Path().apply {
        moveTo(cx - core * 1.28f, cy - core * 0.98f)
        lineTo(cx - core * 0.30f, cy - core * 1.72f)
        lineTo(cx + core * 0.30f, cy - core * 1.72f)
        lineTo(cx + core * 1.28f, cy - core * 0.98f)
        close()
    }
    drawPath(roof, frame)
    drawCircle(
        color = frame,
        radius = core * 0.24f,
        center = Offset(cx, cy - core * 1.94f),
        style = Stroke(width = (core * 0.11f).coerceAtLeast(1f))
    )
    drawRoundRect(
        color = frame,
        topLeft = Offset(cx - core * 0.92f, cy + core * 0.95f),
        size = Size(core * 1.84f, core * 0.30f),
        cornerRadius = CornerRadius(core * 0.08f, core * 0.08f)
    )
}

/** Dark, soft overlay so an unlit lantern clearly reads as out. */
private fun DrawScope.drawUnlitDim(cx: Float, cy: Float, core: Float) {
    val r = (core * 2.0f).coerceAtLeast(3.dp.toPx())
    drawCircle(
        brush = Brush.radialGradient(
            colorStops = arrayOf(
                0f to Color(0xB31A1208),
                0.5f to Color(0x661A1208),
                1f to Color(0x001A1208)
            ),
            center = Offset(cx, cy),
            radius = r
        ),
        radius = r,
        center = Offset(cx, cy)
    )
}

private fun DrawScope.drawLanternHalo(cx: Float, cy: Float, core: Float, intensity: Float) {
    if (intensity <= 0f) return
    val haloR = (core * 3.4f).coerceAtLeast(6.dp.toPx()) * (0.88f + 0.12f * intensity)
    drawCircle(
        brush = Brush.radialGradient(
            colorStops = arrayOf(
                0f to Color(0xFFFFDC94).copy(alpha = 0.70f * intensity),
                0.32f to Color(0xFFFFAE44).copy(alpha = 0.40f * intensity),
                0.65f to Color(0xFFFF8A2A).copy(alpha = 0.15f * intensity),
                1f to Color(0x00FF8A2A)
            ),
            center = Offset(cx, cy),
            radius = haloR
        ),
        radius = haloR,
        center = Offset(cx, cy),
        blendMode = BlendMode.Screen
    )
}

private fun DrawScope.drawLanternCore(cx: Float, cy: Float, core: Float, intensity: Float) {
    if (intensity <= 0f) return
    val coreR = (core * 1.35f).coerceAtLeast(2.5.dp.toPx())
    drawCircle(
        brush = Brush.radialGradient(
            colorStops = arrayOf(
                0f to Color(0xFFFFF6D8).copy(alpha = 0.62f * intensity),
                0.5f to Color(0xFFFFD983).copy(alpha = 0.34f * intensity),
                1f to Color(0x00FFD983)
            ),
            center = Offset(cx, cy),
            radius = coreR
        ),
        radius = coreR,
        center = Offset(cx, cy),
        blendMode = BlendMode.Screen
    )
}

/** A growing plant: stem, leaves and a flower head (or lavender buds / leaf shoot). */
private fun DrawScope.drawPlantShape(
    kind: PlantKind,
    baseX: Float,
    baseY: Float,
    height: Float,
    rotationDegrees: Float,
    alpha: Float
) {
    if (height <= 0.5f) return
    val stemColor = Color(0xFF4A6B33)
    val leafColor = Color(0xFF577A3B)
    val stemWidth = (height * 0.075f).coerceIn(1.1.dp.toPx(), 2.6.dp.toPx())
    rotate(rotationDegrees, pivot = Offset(baseX, baseY)) {
        val topX = baseX + height * 0.06f
        val topY = baseY - height
        val stem = Path().apply {
            moveTo(baseX, baseY)
            quadraticTo(baseX - height * 0.08f, baseY - height * 0.55f, topX, topY)
        }
        drawPath(
            stem,
            color = stemColor.copy(alpha = alpha),
            style = Stroke(width = stemWidth, cap = StrokeCap.Round)
        )

        val leafLen = height * 0.38f
        val leafW = height * 0.16f
        drawLeaf(leafColor, alpha, baseX, baseY - height * 0.34f, -42f, leafLen, leafW)
        drawLeaf(leafColor, alpha, baseX, baseY - height * 0.52f, 40f, leafLen * 0.92f, leafW)
        if (kind == PlantKind.LEAF_SHOOT) {
            drawLeaf(leafColor, alpha, baseX, baseY - height * 0.72f, -30f, leafLen * 0.8f, leafW * 0.9f)
            drawLeaf(leafColor, alpha, baseX, baseY - height * 0.86f, 32f, leafLen * 0.7f, leafW * 0.85f)
        }

        when (kind) {
            PlantKind.DAISY -> drawPetalFlower(
                Offset(topX, topY), height * 0.34f, petals = 8, petalWidthRatio = 0.44f,
                petalColor = Color(0xFFF9F4E4), centerColor = Color(0xFFEFBE4B), alpha = alpha
            )
            PlantKind.POPPY -> drawPetalFlower(
                Offset(topX, topY), height * 0.36f, petals = 5, petalWidthRatio = 0.60f,
                petalColor = Color(0xFFDF6C2A), centerColor = Color(0xFF3F2412), alpha = alpha
            )
            PlantKind.LAVENDER -> {
                val budColor = Color(0xFF8E6BB0)
                for (j in 0 until 7) {
                    val t = 0.56f + j * 0.065f
                    val bx = baseX + (topX - baseX) * t + (if (j % 2 == 0) -1f else 1f) * height * 0.060f
                    val by = baseY - height * t
                    drawCircle(
                        budColor.copy(alpha = alpha * 0.95f),
                        radius = height * (0.085f - j * 0.004f),
                        center = Offset(bx, by)
                    )
                }
                drawCircle(
                    budColor.copy(alpha = alpha),
                    radius = height * 0.07f,
                    center = Offset(topX, topY - height * 0.03f)
                )
            }
            PlantKind.LEAF_SHOOT -> Unit
        }
    }
}

private fun DrawScope.drawLeaf(
    color: Color,
    alpha: Float,
    anchorX: Float,
    anchorY: Float,
    degrees: Float,
    length: Float,
    width: Float
) {
    rotate(degrees, pivot = Offset(anchorX, anchorY)) {
        drawOval(
            color = color.copy(alpha = alpha),
            topLeft = Offset(anchorX - width / 2f, anchorY - length),
            size = Size(width, length)
        )
    }
}

private fun DrawScope.drawPetalFlower(
    center: Offset,
    radius: Float,
    petals: Int,
    petalWidthRatio: Float,
    petalColor: Color,
    centerColor: Color,
    alpha: Float
) {
    val petalW = radius * petalWidthRatio
    for (i in 0 until petals) {
        rotate(i * 360f / petals, pivot = center) {
            drawOval(
                color = petalColor.copy(alpha = alpha * 0.96f),
                topLeft = Offset(center.x - petalW / 2f, center.y - radius),
                size = Size(petalW, radius * 0.92f)
            )
        }
    }
    drawCircle(centerColor.copy(alpha = alpha), radius = radius * 0.28f, center = center)
}

private fun DrawScope.drawMotes(w: Float, h: Float, timeSeconds: Float, reduceMotion: Boolean) {
    val color = Color(0xFFFFE6AE)
    JourneyScene.motes.fastForEach { mote ->
        val (nx, ny) = JourneyScene.motePosition(mote, timeSeconds, reduceMotion)
        val a = JourneyScene.moteAlpha(mote, timeSeconds, reduceMotion)
        if (a <= 0.01f) return@fastForEach
        val x = nx * w
        val y = ny * h
        val r = (h * 0.006f * mote.size).coerceAtLeast(1.1.dp.toPx())
        drawCircle(
            color = color.copy(alpha = a * 0.35f),
            radius = r * 2.6f,
            center = Offset(x, y),
            blendMode = BlendMode.Screen
        )
        drawCircle(
            color = color.copy(alpha = a),
            radius = r,
            center = Offset(x, y),
            blendMode = BlendMode.Screen
        )
    }
}

private fun DrawScope.drawVignette(w: Float, h: Float) {
    drawRect(
        brush = Brush.radialGradient(
            colorStops = arrayOf(
                0f to Color.Transparent,
                0.60f to Color.Transparent,
                1f to Color(0x99100A04)
            ),
            center = Offset(w * 0.5f, h * 0.44f),
            radius = w * 0.62f
        ),
        size = Size(w, h)
    )
}
