package com.btaylor.emmaus.desktop

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.fastForEachIndexed
import androidx.compose.ui.util.fastForEach
import com.btaylor.emmaus.data.ActivityRhythm
import com.btaylor.emmaus.data.MilestoneProgress
import java.time.LocalDate
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.launch

/**
 * The Journey card: one tall, display-sized Galilee shore-trail scene with
 * fourteen lanterns (one per recent day), lit lantern glows, small plants that
 * sprout beside each lit lantern, extra blooms for the year's reading days,
 * drifting dust motes and a gentle progress camera toward the boats and the
 * path's end. Data comes from the existing store; the pure model lives in
 * [DesktopJourneyScene].
 */
@Composable
internal fun JourneySceneCard(
    store: DesktopUserStore,
    rhythm: ActivityRhythm.Stats,
    next: MilestoneProgress?,
    reduceMotionOverride: Boolean? = null
) {
    val c = Emmaus.colors
    val recent = store.recentActivityDays(DesktopJourneyScene.SLOT_COUNT)
    val daysThisYear = store.readingDaysThisYear
    val model = DesktopJourneyScene.build(recent, daysThisYear)
    val elapsed = LocalDate.now().dayOfYear
    val fraction = if (elapsed > 0) (daysThisYear.toFloat() / elapsed).coerceIn(0f, 1f) else 0f
    // Camera progress is the same "days read this year" signal the card
    // already reads: clamp(days / 60), see DesktopJourneyScene.cameraProgress.
    val cameraProgress = DesktopJourneyScene.cameraProgress(daysThisYear)
    val image = rememberJourneySceneBitmap()
    val detectedReduceMotion = rememberJourneyReduceMotion(store)
    val reduceMotion = reduceMotionOverride ?: detectedReduceMotion
    val shape = RoundedCornerShape(DesktopMetrics.cardRadius)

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
            // the card under ~55% of a typical desktop window height.
            val sceneHeight = DesktopJourneyScene.sceneHeightDp(maxWidth.value).dp
            JourneySceneBanner(
                model = model,
                image = image,
                reduceMotion = reduceMotion,
                progressFraction = cameraProgress,
                store = store,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(sceneHeight)
            )
        }
        Column(Modifier.padding(horizontal = 22.dp, vertical = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionLabel(DesktopStrings.text(DesktopStringKeys.journey_the_garden_path))
                Spacer(Modifier.weight(1f))
                Text(
                    DesktopStrings.text(DesktopStringKeys.journey_days_of_year, daysThisYear, elapsed),
                    color = c.muted,
                    fontSize = DesktopType.caption
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                DesktopJourneyScene.hintText(),
                color = c.muted,
                fontSize = DesktopType.caption,
                lineHeight = 19.sp
            )
            Spacer(Modifier.height(12.dp))
            LinearProgressIndicator(
                progress = { fraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = c.accent,
                trackColor = c.border.copy(alpha = 0.6f)
            )
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                DesktopStat("${store.streak}", DesktopStrings.text(DesktopStringKeys.journey_day_streak), Modifier.weight(1f))
                DesktopStat("${rhythm.bestStreak}", DesktopStrings.text(DesktopStringKeys.journey_best_streak), Modifier.weight(1f))
                DesktopStat("${store.readingDaysTotal}", DesktopStrings.text(DesktopStringKeys.journey_days_read), Modifier.weight(1f))
                DesktopStat("$daysThisYear", DesktopStrings.text(DesktopStringKeys.journey_days_this_year_label), Modifier.weight(1f))
            }
            next?.let { item ->
                Spacer(Modifier.height(12.dp))
                Text(
                    DesktopStrings.text(
                        DesktopStringKeys.desktop_journey_next_mark_line,
                        milestoneTitle(item.milestone),
                        item.remaining
                    ),
                    color = c.muted,
                    fontSize = DesktopType.label
                )
            }
        }
    }
}

/** Loads `journey-scene-v2.webp` once; null (with a painted gradient fallback) if missing. */
@Composable
internal fun rememberJourneySceneBitmap(): ImageBitmap? = remember {
    runCatching<ImageBitmap?> {
        val loader = Thread.currentThread().contextClassLoader
            ?: DesktopJourneyScene::class.java.classLoader
        val bytes = loader.getResourceAsStream("journey-scene-v2.webp")?.use { it.readBytes() }
            ?: return@runCatching null
        org.jetbrains.skia.Image.makeFromEncoded(bytes).toComposeImageBitmap()
    }.getOrNull()
}

/**
 * Reduced motion is honoured from the optional `reduceMotion` app setting and
 * otherwise from the OS (GNOME animations off / macOS Reduce Motion).
 */
@Composable
internal fun rememberJourneyReduceMotion(store: DesktopUserStore): Boolean = remember {
    DesktopJourneyScene.reduceMotionFrom(
        store.setting(DesktopSettings.KEY_REDUCE_MOTION),
        DesktopJourneyScene.detectPlatformReduceMotion()
    )
}

@Composable
private fun JourneySceneBanner(
    model: SceneModel,
    image: ImageBitmap?,
    reduceMotion: Boolean,
    progressFraction: Float,
    store: DesktopUserStore,
    modifier: Modifier = Modifier
) {
    val time = remember { mutableFloatStateOf(0f) }
    val hoverX = remember { mutableFloatStateOf(0f) }
    val hoverY = remember { mutableFloatStateOf(0f) }
    val smoothX = remember { mutableFloatStateOf(0f) }
    val smoothY = remember { mutableFloatStateOf(0f) }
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
            val remaining = ((1f - movieT.value) * DesktopJourneyScene.MOVIE_DURATION_MS).toInt()
            movieT.animateTo(1f, tween(remaining.coerceAtLeast(1), easing = LinearEasing))
            playing = false
            if (movieT.value >= 1f) store.setSetting("journeyMovieSeenDate", today)
        }
    }

    LaunchedEffect(image, reduceMotion) {
        if (image != null && !reduceMotion &&
            store.setting("journeyMovieSeenDate") != today && !movieActive
        ) playMovie()
    }

    LaunchedEffect(reduceMotion) {
        if (reduceMotion) {
            time.floatValue = 0f
            smoothX.floatValue = 0f
            smoothY.floatValue = 0f
            return@LaunchedEffect
        }
        val start = androidx.compose.runtime.withFrameNanos { it }
        while (true) {
            androidx.compose.runtime.withFrameNanos { now ->
                time.floatValue = (now - start) / 1_000_000_000f
                smoothX.floatValue += (hoverX.floatValue - smoothX.floatValue) * 0.09f
                smoothY.floatValue += (hoverY.floatValue - smoothY.floatValue) * 0.09f
            }
        }
    }

    Box(modifier) {
      Canvas(
        Modifier
            .matchParentSize()
            .semantics {
                role = Role.Image
                contentDescription = model.accessibilitySummary
            }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        when (event.type) {
                            PointerEventType.Move -> {
                                val pos = event.changes.firstOrNull()?.position ?: continue
                                val w = size.width.coerceAtLeast(1)
                                val h = size.height.coerceAtLeast(1)
                                hoverX.floatValue = ((pos.x / w) * 2f - 1f).coerceIn(-1f, 1f)
                                hoverY.floatValue = ((pos.y / h) * 2f - 1f).coerceIn(-1f, 1f)
                            }
                            PointerEventType.Exit -> {
                                hoverX.floatValue = 0f
                                hoverY.floatValue = 0f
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
            hoverX = smoothX.floatValue,
            hoverY = smoothY.floatValue,
            movieT = if (movieActive) movieT.value else null
        )
      }

      val t = movieT.value
      if (movieActive && t > DesktopJourneyScene.MOVIE_CAPTION_FROM) {
          val alpha = ((t - DesktopJourneyScene.MOVIE_CAPTION_FROM) /
              (1f - DesktopJourneyScene.MOVIE_CAPTION_FROM)).coerceIn(0f, 1f)
          Column(
              Modifier
                  .align(Alignment.BottomStart)
                  .padding(start = 16.dp, bottom = 34.dp, end = 150.dp)
                  .clip(RoundedCornerShape(10.dp))
                  .background(Color.Black.copy(alpha = 0.45f * alpha))
                  .padding(horizontal = 12.dp, vertical = 8.dp)
          ) {
              Text(
                  DesktopStrings.text(DesktopStringKeys.journey_movie_caption),
                  color = Color.White.copy(alpha = alpha),
                  fontSize = 15.sp,
                  fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold
              )
              Text(
                  DesktopStrings.text(DesktopStringKeys.journey_movie_caption_ref),
                  color = Color.White.copy(alpha = 0.85f * alpha),
                  fontSize = 10.sp
              )
          }
      }

      Row(
          Modifier.align(Alignment.BottomEnd).padding(end = 10.dp, bottom = 24.dp),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically
      ) {
          if (movieActive && t >= 1f && !playing) {
              MovieButton(DesktopStringKeys.journey_movie_back) {
                  movieActive = false
                  scope.launch { movieT.snapTo(0f) }
              }
              MovieButton(DesktopStringKeys.journey_movie_replay) {
                  scope.launch { movieT.snapTo(0f) }
                  playMovie()
              }
          } else if (playing) {
              MovieButton(DesktopStringKeys.journey_movie_pause) {
                  playing = false
                  scope.launch { movieT.stop() }
              }
              MovieButton(DesktopStringKeys.journey_movie_skip) {
                  playing = false
                  scope.launch {
                      movieT.snapTo(1f)
                      store.setSetting("journeyMovieSeenDate", today)
                  }
              }
          } else {
              MovieButton(DesktopStringKeys.journey_movie_play) {
                  if (reduceMotion) {
                      movieActive = true
                      scope.launch {
                          movieT.snapTo(1f)
                          store.setSetting("journeyMovieSeenDate", today)
                      }
                  } else playMovie()
              }
          }
      }

      if (movieActive) {
          LinearProgressIndicator(
              progress = { movieT.value },
              modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(3.dp),
              color = Emmaus.colors.accent,
              trackColor = Color.Black.copy(alpha = 0.25f)
          )
      }
    }
}

@Composable
private fun MovieButton(key: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 6.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = Color.Black.copy(alpha = 0.52f),
            contentColor = Color.White
        )
    ) {
        Text(DesktopStrings.text(key), fontSize = DesktopType.caption)
    }
}

/**
 * Draws the whole scene in one pass so the painting and every overlay share
 * the exact same viewport mapping ([DesktopJourneyScene.viewport]). Kept as a
 * plain [DrawScope] function (no state) so headless preview tests can render
 * it without a window.
 */
internal fun DrawScope.drawJourneyScene(
    image: ImageBitmap?,
    model: SceneModel,
    timeSeconds: Float,
    reduceMotion: Boolean,
    progressFraction: Float = 0f,
    hoverX: Float = 0f,
    hoverY: Float = 0f,
    movieT: Float? = null
) {
    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f) return
    val restingBand = DesktopJourneyScene.viewport(w, h, progressFraction, reduceMotion)
    val band = movieT?.let { DesktopJourneyScene.viewportForCamera(w, h, DesktopJourneyScene.movieCamera(it)) }
        ?: restingBand
    val overlayScale = if (movieT != null) (restingBand.width / band.width).coerceIn(1f, 2.6f) else 1f
    fun reveal(index: Int) = movieT?.let { DesktopJourneyScene.lanternReveal(index, it) } ?: 1f
    fun onScreen(x: Float, y: Float) = movieT == null || band.contains(x, y, margin = -0.18f)
    val (parallaxX, parallaxY) = if (movieT != null) 0f to 0f else DesktopJourneyScene.parallaxShift(hoverX, hoverY, reduceMotion)
    val bob = if (movieT != null && !reduceMotion) DesktopJourneyScene.walkBob(movieT, timeSeconds) * h else 0f

    // Art and lantern/plant overlays share one transform, so a glow or flower
    // never drifts off its painted lantern. The 4% overscan hides the edges
    // during the small hover parallax.
    withTransform({
        scale(1.04f, 1.04f, pivot = center)
        translate(parallaxX * w * 0.012f, parallaxY * h * 0.018f + bob)
    }) {
        drawSceneImage(image, band, w, h)
        drawAtmosphere(w, h)

        model.lanterns.fastForEach { slot ->
            if (!onScreen(slot.x, slot.y)) return@fastForEach
            if (!slot.lit) {
                val cx = band.screenX(slot.x, w)
                val cy = band.screenY(slot.y, h)
                val core = DesktopJourneyScene.coreRadiusPx(slot.size, w) * overlayScale
                // Painted lanterns are dimmed; interpolated slots get their own dark lantern.
                if (slot.painted) {
                    drawUnlitDim(cx, cy, core)
                } else {
                    drawProceduralLantern(cx, cy, core, lit = false, cardHeight = h)
                }
            }
        }

        // Halos sit behind the procedural frames so the silhouettes stay crisp.
        model.lanterns.fastForEach { slot ->
            if (!slot.lit || !onScreen(slot.x, slot.y)) return@fastForEach
            val cx = band.screenX(slot.x, w)
            val cy = band.screenY(slot.y, h)
            val core = DesktopJourneyScene.coreRadiusPx(slot.size, w) * overlayScale
            val intensity = DesktopJourneyScene.glowIntensity(slot, timeSeconds, reduceMotion) * reveal(slot.index)
            drawLanternHalo(cx, cy, core, intensity)
        }

        model.lanterns.fastForEach { slot ->
            if (!slot.lit || slot.painted || !onScreen(slot.x, slot.y)) return@fastForEach
            val cx = band.screenX(slot.x, w)
            val cy = band.screenY(slot.y, h)
            val core = DesktopJourneyScene.coreRadiusPx(slot.size, w) * overlayScale
            drawProceduralLantern(cx, cy, core, lit = true, cardHeight = h)
        }

        model.lanterns.fastForEach { slot ->
            if (!slot.lit || !onScreen(slot.x, slot.y)) return@fastForEach
            val cx = band.screenX(slot.x, w)
            val cy = band.screenY(slot.y, h)
            val core = DesktopJourneyScene.coreRadiusPx(slot.size, w) * overlayScale
            val intensity = DesktopJourneyScene.glowIntensity(slot, timeSeconds, reduceMotion) * reveal(slot.index)
            drawLanternCore(cx, cy, core, intensity)
        }

        model.lanterns.fastForEach { slot ->
            if (!onScreen(slot.x, slot.y)) return@fastForEach
            val plant = slot.plant ?: return@fastForEach
            val grow = DesktopJourneyScene.growthProgress(slot.index, timeSeconds, reduceMotion) * reveal(slot.index)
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
            val grow = DesktopJourneyScene.bloomGrowth(order, timeSeconds, reduceMotion)
            if (grow <= 0f) return@fastForEachIndexed
            val sway = if (reduceMotion) 0f else sin(timeSeconds * 0.7f + bloom.phase) * 2.2f
            val lean = (DesktopJourneyScene.hash01(bloom.spot, 17) - 0.5f) * 22f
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
    band: DesktopJourneyScene.Band,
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
    // shifts the post, so the clamp uses the inset [POST_VISIBLE_HEIGHT_RATIO].
    val postTop = cy + core * 1.15f
    val postBottom = DesktopJourneyScene.proceduralPostEndY(
        cy,
        core,
        cardHeight * DesktopJourneyScene.POST_VISIBLE_HEIGHT_RATIO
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
    DesktopJourneyScene.motes.fastForEach { mote ->
        val (nx, ny) = DesktopJourneyScene.motePosition(mote, timeSeconds, reduceMotion)
        val a = DesktopJourneyScene.moteAlpha(mote, timeSeconds, reduceMotion)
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
