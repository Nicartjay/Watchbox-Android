package space.nicart.watchbox.ui.startup

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import space.nicart.watchbox.R
import space.nicart.watchbox.core.ui.LocalReduceMotion
import space.nicart.watchbox.core.ui.wb
import space.nicart.watchbox.core.ui.wbType
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Live readiness reported by the active Home ViewModel for the start-page packing animation. */
data class StartupLoadState(
    val dataReady: Boolean = false,
    val loadedImages: Int = 0,
    val totalImages: Int = 0,
    /** True once homepage data AND every homepage image preload finished. */
    val allImagesLoaded: Boolean = false,
)

/**
 * Physical animation phases of the WatchBox logo packing sequence:
 *  - `0.00..0.72`: Open cardboard box slowly fills up with cinema items as images load.
 *  - `0.72..0.86`: Box is full -> left and right flaps fold shut.
 *  - `0.86..1.00`: Signature orange WatchBox packing tape seals across the top & front (100% = taped).
 */
internal data class BoxPackingPhases(
    /** `0f..1f` fill progress while the box is open (`0%..72%`). */
    val fillFraction: Float,
    /** `0f..1f` flap closure progress (`72%..86%`): `0` = wide open, `1` = fully closed. */
    val flapCloseFraction: Float,
    /** `0f..1f` orange tape unspool progress (`86%..100%`): `1` = fully taped (100%). */
    val tapeFraction: Float,
    /** `0f..1f` play emblem & shipping stamp pop-in (`92%..100%`). */
    val emblemFraction: Float,
)

internal const val PHASE_FILL_END = 0.72f
internal const val PHASE_CLOSE_END = 0.86f
internal const val PRE_DATA_CREEP_CEILING = 0.38f

/** Maps real homepage data + image load counts into the packing progress ceiling (`0.14..0.72` while loading, `1.0` when all images are ready). */
internal fun computeStartupTargetProgress(state: StartupLoadState): Float {
    if (state.allImagesLoaded) return 1f
    if (!state.dataReady) return 0.14f
    if (state.totalImages <= 0) return PHASE_FILL_END
    val ratio = (state.loadedImages.toFloat() / state.totalImages.toFloat()).coerceIn(0f, 1f)
    return (0.18f + ratio * (PHASE_FILL_END - 0.18f)).coerceIn(0.18f, PHASE_FILL_END)
}

/**
 * Smooth asymptotic creep step used while catalogue data is still being fetched so the packing
 * animation never hard-stops at 14% on a first cold start or slow network.
 */
internal fun stepPreDataProgress(current: Float): Float {
    val clamped = current.coerceIn(0f, PRE_DATA_CREEP_CEILING)
    val remaining = (PRE_DATA_CREEP_CEILING - clamped).coerceAtLeast(0f)
    return (clamped + remaining * 0.085f).coerceAtMost(PRE_DATA_CREEP_CEILING)
}

/** Decomposes overall `0..1` progress into open-fill, flap-close, and tape-seal phases. */
internal fun evaluateBoxPackingPhases(progress: Float): BoxPackingPhases {
    val p = progress.coerceIn(0f, 1f)
    val fill = (p / PHASE_FILL_END).coerceIn(0f, 1f)
    val close = ((p - PHASE_FILL_END) / (PHASE_CLOSE_END - PHASE_FILL_END)).coerceIn(0f, 1f)
    val tape = ((p - PHASE_CLOSE_END) / (1f - PHASE_CLOSE_END)).coerceIn(0f, 1f)
    val emblem = ((p - 0.92f) / 0.08f).coerceIn(0f, 1f)
    return BoxPackingPhases(
        fillFraction = fill,
        flapCloseFraction = close,
        tapeFraction = tape,
        emblemFraction = emblem,
    )
}

/**
 * Full-screen start-page loading overlay featuring the animated WatchBox cardboard logo:
 * items drop in to fill the open box as homepage images load, the flaps fold shut when full,
 * and the orange packing tape seals it to 100% before revealing the fully loaded homepage.
 */
@Composable
fun StartupSplashOverlay(
    state: StartupLoadState,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.wb
    val reduceMotion = LocalReduceMotion.current
    val animatedProgress = remember { Animatable(0.04f) }
    val overlayAlpha = remember { Animatable(1f) }
    val overlayScale = remember { Animatable(1f) }
    var finishing by remember { mutableStateOf(false) }

    val targetProgress = computeStartupTargetProgress(state)

    // Gentle continuous packing motion while waiting for initial catalogue data so the bar
    // never freezes at a hard 14% stop on a fresh launch or slow network.
    LaunchedEffect(state.dataReady, state.allImagesLoaded, reduceMotion) {
        if (state.dataReady || state.allImagesLoaded || finishing) return@LaunchedEffect
        while (!state.dataReady && !state.allImagesLoaded && !finishing) {
            val next = stepPreDataProgress(animatedProgress.value)
            if (next - animatedProgress.value < 0.002f) break
            animatedProgress.animateTo(
                targetValue = next,
                animationSpec = tween(
                    durationMillis = if (reduceMotion) 60 else 180,
                    easing = LinearEasing,
                ),
            )
            delay(40)
        }
    }

    LaunchedEffect(targetProgress, state.dataReady, state.allImagesLoaded) {
        if (finishing) return@LaunchedEffect

        if (!state.allImagesLoaded) {
            if (!state.dataReady) return@LaunchedEffect
            val monotonicTarget = maxOf(animatedProgress.value, targetProgress)
            val delta = (monotonicTarget - animatedProgress.value).coerceAtLeast(0f)
            if (delta > 0.005f) {
                animatedProgress.animateTo(
                    targetValue = monotonicTarget,
                    animationSpec = tween(
                        durationMillis = if (reduceMotion) 60 else (200 + (delta * 460f).toInt()),
                        easing = FastOutSlowInEasing,
                    ),
                )
            }
        } else {
            finishing = true
            if (reduceMotion) {
                animatedProgress.snapTo(1f)
                delay(120)
                onFinished()
                return@LaunchedEffect
            }

            // Ensure the user sees items finish packing into the box cleanly, even on a fast cache hit.
            if (animatedProgress.value < PHASE_FILL_END) {
                animatedProgress.animateTo(
                    targetValue = PHASE_FILL_END,
                    animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
                )
            }
            // Close the left & right cardboard flaps.
            animatedProgress.animateTo(
                targetValue = PHASE_CLOSE_END,
                animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
            )
            // Roll the signature orange packing tape down to seal the box (100%).
            animatedProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
            )
            // Brief celebratory seal beat at 100%, then lift away cleanly.
            delay(200)
            overlayScale.animateTo(1.04f, animationSpec = tween(160, easing = FastOutSlowInEasing))
            overlayAlpha.animateTo(0f, animationSpec = tween(220, easing = LinearEasing))
            onFinished()
        }
    }

    val p = animatedProgress.value.coerceIn(0f, 1f)
    val percent = (p * 100f).toInt().coerceIn(0, 100)
    val statusText = when {
        p >= 0.99f -> stringResource(R.string.startup_ready)
        p >= PHASE_CLOSE_END -> stringResource(R.string.startup_taping_box)
        p >= PHASE_FILL_END -> stringResource(R.string.startup_closing_box)
        state.totalImages > 0 -> stringResource(
            R.string.startup_packing_images,
            state.loadedImages.coerceAtMost(state.totalImages),
            state.totalImages,
        )
        else -> stringResource(R.string.startup_packing_catalogue)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = overlayAlpha.value
                scaleX = overlayScale.value
                scaleY = overlayScale.value
            }
            .background(tokens.colors.background),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 36.dp),
        ) {
            WatchBoxPackingLogo(
                progress = p,
                modifier = Modifier.size(196.dp),
            )

            Spacer(Modifier.height(22.dp))

            Text(
                text = "WATCHBOX",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 4.sp,
                ),
                color = tokens.colors.textPrimary,
            )

            Spacer(Modifier.height(14.dp))

            // Thin branded progress bar matching the orange tape accent at seal time
            val barShape = RoundedCornerShape(999.dp)
            Box(
                modifier = Modifier
                    .width(204.dp)
                    .height(5.dp)
                    .clip(barShape)
                    .background(tokens.colors.surfaceContainerHigh),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(p.coerceAtLeast(0.03f))
                        .height(5.dp)
                        .clip(barShape)
                        .background(if (p >= PHASE_CLOSE_END) TAPE_ORANGE else tokens.colors.accent),
                )
            }

            Spacer(Modifier.height(10.dp))

            Text(
                text = "$statusText  ·  $percent%",
                style = MaterialTheme.wbType.tabularSm.copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                ),
                color = tokens.colors.textMuted,
                maxLines = 1,
            )
        }
    }
}

private val BOX_FRONT = Color(0xFF8B5E3C)
private val BOX_TOP = Color(0xFF6B4528)
private val BOX_CAVITY = Color(0xFF472B17)
private val BOX_FLAP_LIGHT = Color(0xFFA6754F)
private val BOX_FLAP_EDGE = Color(0xFF5A3820)
private val TAPE_ORANGE = Color(0xFFFF5A22)
private val TAPE_SHADOW = Color(0xFFC24317)
private val TAPE_CORNER = Color(0xFFFF9A70)
private val LOGO_WHITE = Color(0xFFF3F6F4)

/**
 * Custom Canvas animation faithful to `ic_watchbox_brand.xml`:
 *  1. Open cardboard box fills up with dropping cinema items (`0% -> 72%`)
 *  2. Left and right flaps fold shut cleanly over the top plane (`72% -> 86%`)
 *  3. Orange packing tape rolls down across the top seam and front face (`86% -> 100%`)
 *  4. White Play triangle and shipping stamp pop into place at `100%`
 */
@Composable
fun WatchBoxPackingLogo(
    progress: Float,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val phases = evaluateBoxPackingPhases(progress)
        val w = size.width
        val h = size.height

        // Box geometry matching ic_watchbox_brand proportions
        val left = w * 0.16f
        val right = w * 0.84f
        val boxW = right - left
        val topY = h * 0.31f
        val seamY = h * 0.43f
        val bottomY = h * 0.88f
        val topInset = boxW * 0.058f
        val topLeft = left + topInset
        val topRight = right - topInset
        val corner = boxW * 0.065f

        // Subtle reactive bounce whenever a new item lands or when tape seals at 100%
        val itemPulse = if (phases.fillFraction in 0.05f..0.99f) {
            val cycle = (phases.fillFraction * 6f) % 1f
            if (cycle > 0.78f) sin(((cycle - 0.78f) / 0.22f) * PI).toFloat() * 0.025f else 0f
        } else {
            0f
        }
        val sealPop = if (phases.emblemFraction > 0f) {
            sin(phases.emblemFraction * PI).toFloat() * 0.035f
        } else {
            0f
        }
        val squashY = 1f - itemPulse + sealPop
        val squashX = 1f + itemPulse * 0.7f + sealPop

        val cx = w * 0.5f
        val pivotY = bottomY

        // Soft ground shadow beneath the cardboard box
        drawOval(
            color = Color.Black.copy(alpha = 0.24f),
            topLeft = Offset(left + boxW * 0.06f, bottomY - h * 0.02f),
            size = Size(boxW * 0.88f, h * 0.065f),
        )

        // Apply subtle spring squash around the box base
        val txLeft = cx + (left - cx) * squashX
        val txRight = cx + (right - cx) * squashX
        val txTopLeft = cx + (topLeft - cx) * squashX
        val txTopRight = cx + (topRight - cx) * squashX
        val txTopY = pivotY + (topY - pivotY) * squashY
        val txSeamY = pivotY + (seamY - pivotY) * squashY
        val txBottomY = pivotY

        // 1. Dark interior opening visible while flaps are open
        val cavityPath = Path().apply {
            moveTo(txTopLeft, txTopY)
            lineTo(txTopRight, txTopY)
            lineTo(txRight, txSeamY)
            lineTo(txLeft, txSeamY)
            close()
        }
        drawPath(cavityPath, BOX_CAVITY)

        // 2. Dropping cinema items (6 distinct items falling into the open cavity)
        if (phases.flapCloseFraction < 0.96f) {
            val itemClip = Path().apply {
                moveTo(0f, 0f)
                lineTo(w, 0f)
                lineTo(w, txSeamY + 2f)
                lineTo(txRight, txSeamY + 2f)
                lineTo(txLeft, txSeamY + 2f)
                lineTo(0f, txSeamY + 2f)
                close()
            }
            clipPath(itemClip) {
                drawDroppingItems(
                    fillFraction = phases.fillFraction,
                    flapClose = phases.flapCloseFraction,
                    boxLeft = txLeft,
                    boxRight = txRight,
                    seamY = txSeamY,
                    topY = txTopY,
                )
            }
        }

        // 3. Front cardboard body (trapezoid top rim + rounded front panel)
        val frontBody = Path().apply {
            moveTo(txLeft, txSeamY)
            lineTo(txRight, txSeamY)
            lineTo(txRight, txBottomY - corner)
            quadraticTo(txRight, txBottomY, txRight - corner, txBottomY)
            lineTo(txLeft + corner, txBottomY)
            quadraticTo(txLeft, txBottomY, txLeft, txBottomY - corner)
            close()
        }
        drawPath(frontBody, BOX_FRONT)

        // Subtle fill-gauge glow line inside the cardboard seam while filling
        if (phases.flapCloseFraction < 0.5f) {
            val rimAlpha = (1f - phases.flapCloseFraction * 2f).coerceIn(0f, 1f)
            drawLine(
                color = Color.Black.copy(alpha = 0.16f * rimAlpha),
                start = Offset(txLeft, txSeamY + 1.5f),
                end = Offset(txRight, txSeamY + 1.5f),
                strokeWidth = 2.5f,
            )
        }

        // 4. Animated left & right cardboard flaps swinging shut onto the top plane
        drawAnimatedFlaps(
            closeFraction = phases.flapCloseFraction,
            left = txLeft,
            right = txRight,
            topLeft = txTopLeft,
            topRight = txTopRight,
            topY = txTopY,
            seamY = txSeamY,
        )

        // 5. Full top plane sealed cleanly once flaps finish closing
        if (phases.flapCloseFraction > 0.85f) {
            val topAlpha = ((phases.flapCloseFraction - 0.85f) / 0.15f).coerceIn(0f, 1f)
            drawPath(cavityPath, BOX_TOP.copy(alpha = topAlpha))
            // Center crease line between the closed flaps
            drawLine(
                color = BOX_FLAP_EDGE.copy(alpha = 0.55f * topAlpha),
                start = Offset(cx, txTopY),
                end = Offset(cx, txSeamY),
                strokeWidth = 2f,
            )
        }

        // 6. Signature orange WatchBox packing tape unspooling across the seam & front (86% -> 100%)
        if (phases.tapeFraction > 0f) {
            drawOrangePackingTape(
                tapeFraction = phases.tapeFraction,
                emblemFraction = phases.emblemFraction,
                cx = cx,
                boxW = txRight - txLeft,
                topY = txTopY,
                seamY = txSeamY,
                bottomY = txBottomY,
            )
        }

        // 7. Bottom-right shipping stamp (appears cleanly as the box seals)
        val stampAlpha = (0.35f + 0.65f * phases.tapeFraction).coerceIn(0.35f, 1f)
        drawShippingStamp(
            right = txRight,
            bottomY = txBottomY,
            boxW = txRight - txLeft,
            alpha = stampAlpha,
        )
    }
}

private fun DrawScope.drawDroppingItems(
    fillFraction: Float,
    flapClose: Float,
    boxLeft: Float,
    boxRight: Float,
    seamY: Float,
    topY: Float,
) {
    val boxW = boxRight - boxLeft
    val fadeAsClosed = (1f - flapClose * 1.4f).coerceIn(0f, 1f)
    if (fadeAsClosed <= 0.01f) return

    // 6 iconic cinema items dropping into staggered horizontal slots
    val slots = listOf(
        Triple(0.24f, 0.00f, 0), // Film clapperboard
        Triple(0.50f, 0.15f, 1), // Movie poster
        Triple(0.76f, 0.30f, 2), // Popcorn cup
        Triple(0.35f, 0.45f, 3), // Film reel
        Triple(0.65f, 0.60f, 4), // Golden star
        Triple(0.50f, 0.74f, 5), // Cinema ticket
    )

    val itemSize = boxW * 0.21f
    val startDropY = topY - itemSize * 1.75f

    slots.forEach { (xRatio, trigger, kind) ->
        val local = ((fillFraction - trigger) / 0.24f).coerceIn(0f, 1f)
        if (local <= 0f) return@forEach

        // Smooth ease-out drop into the box opening so items stack higher as the box fills
        val eased = 1f - (1f - local) * (1f - local)
        val stackLift = (kind / 3) * (itemSize * 0.26f)
        val restY = seamY - itemSize * 0.28f - stackLift
        val y = startDropY + (restY - startDropY) * eased
        val x = boxLeft + boxW * xRatio
        val alpha = (local * 2.5f).coerceIn(0f, 1f) * fadeAsClosed
        val tilt = when (kind) {
            0 -> -10f
            1 -> 6f
            2 -> 11f
            3 -> -8f
            4 -> 9f
            else -> -4f
        } * (1f - eased * 0.35f)

        rotate(degrees = tilt, pivot = Offset(x, y)) {
            when (kind) {
                0 -> {
                    // Clapperboard
                    val r = Size(itemSize, itemSize * 0.82f)
                    val tl = Offset(x - r.width / 2f, y - r.height / 2f)
                    drawRoundRect(Color(0xFF23262F).copy(alpha = alpha), tl, r, CornerRadius(4f, 4f))
                    drawRoundRect(
                        Color(0xFFF3F6F4).copy(alpha = alpha),
                        tl,
                        Size(r.width, r.height * 0.28f),
                        CornerRadius(3f, 3f),
                    )
                    // Diagonal slate stripes
                    for (s in 0..2) {
                        val sx = tl.x + r.width * (0.18f + s * 0.28f)
                        drawLine(
                            Color(0xFF181A20).copy(alpha = alpha),
                            Offset(sx, tl.y + 1f),
                            Offset(sx - 5f, tl.y + r.height * 0.28f - 1f),
                            strokeWidth = 3f,
                        )
                    }
                }

                1 -> {
                    // Mini cinema poster
                    val r = Size(itemSize * 0.78f, itemSize * 1.05f)
                    val tl = Offset(x - r.width / 2f, y - r.height / 2f)
                    drawRoundRect(Color(0xFF0068FF).copy(alpha = alpha), tl, r, CornerRadius(5f, 5f))
                    drawRoundRect(
                        Color(0xFFF8B432).copy(alpha = alpha * 0.9f),
                        Offset(tl.x + r.width * 0.16f, tl.y + r.height * 0.18f),
                        Size(r.width * 0.68f, r.height * 0.42f),
                        CornerRadius(3f, 3f),
                    )
                }

                2 -> {
                    // Popcorn bucket
                    val r = Size(itemSize * 0.84f, itemSize * 0.88f)
                    val tl = Offset(x - r.width / 2f, y - r.height / 2f)
                    drawCircle(Color(0xFFFFE599).copy(alpha = alpha), r.width * 0.24f, Offset(x - r.width * 0.2f, tl.y + 3f))
                    drawCircle(Color(0xFFFFF1C1).copy(alpha = alpha), r.width * 0.26f, Offset(x, tl.y))
                    drawCircle(Color(0xFFFFE599).copy(alpha = alpha), r.width * 0.22f, Offset(x + r.width * 0.22f, tl.y + 4f))
                    drawRoundRect(Color(0xFFD93838).copy(alpha = alpha), Offset(tl.x, tl.y + 5f), Size(r.width, r.height - 5f), CornerRadius(4f, 4f))
                    drawRect(Color.White.copy(alpha = alpha * 0.92f), Offset(x - r.width * 0.14f, tl.y + 5f), Size(r.width * 0.28f, r.height - 5f))
                }

                3 -> {
                    // Film reel
                    val radius = itemSize * 0.48f
                    drawCircle(Color(0xFF3A4150).copy(alpha = alpha), radius, Offset(x, y))
                    drawCircle(Color(0xFF1F232C).copy(alpha = alpha), radius * 0.78f, Offset(x, y), style = Stroke(3f))
                    for (hIdx in 0..3) {
                        val a = hIdx * (PI / 2.0) + 0.4
                        drawCircle(
                            Color(0xFFF3F6F4).copy(alpha = alpha * 0.85f),
                            radius * 0.18f,
                            Offset(x + (cos(a) * radius * 0.46f).toFloat(), y + (sin(a) * radius * 0.46f).toFloat()),
                        )
                    }
                    drawCircle(Color(0xFFF8B432).copy(alpha = alpha), radius * 0.16f, Offset(x, y))
                }

                4 -> {
                    // Golden star
                    val starPath = Path()
                    val outer = itemSize * 0.50f
                    val inner = outer * 0.42f
                    for (i in 0 until 10) {
                        val rad = if (i % 2 == 0) outer else inner
                        val angle = -PI / 2.0 + i * (PI / 5.0)
                        val px = x + (cos(angle) * rad).toFloat()
                        val py = y + (sin(angle) * rad).toFloat()
                        if (i == 0) starPath.moveTo(px, py) else starPath.lineTo(px, py)
                    }
                    starPath.close()
                    drawPath(starPath, Color(0xFFF8B432).copy(alpha = alpha))
                }

                else -> {
                    // Orange cinema ticket
                    val r = Size(itemSize * 1.02f, itemSize * 0.62f)
                    val tl = Offset(x - r.width / 2f, y - r.height / 2f)
                    drawRoundRect(TAPE_ORANGE.copy(alpha = alpha), tl, r, CornerRadius(5f, 5f))
                    drawLine(
                        LOGO_WHITE.copy(alpha = alpha * 0.85f),
                        Offset(tl.x + r.width * 0.22f, tl.y + r.height * 0.5f),
                        Offset(tl.x + r.width * 0.78f, tl.y + r.height * 0.5f),
                        strokeWidth = 3f,
                        cap = StrokeCap.Round,
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawAnimatedFlaps(
    closeFraction: Float,
    left: Float,
    right: Float,
    topLeft: Float,
    topRight: Float,
    topY: Float,
    seamY: Float,
) {
    val cx = (left + right) * 0.5f
    val halfTopW = (topRight - topLeft) * 0.5f
    val halfFrontW = (right - left) * 0.5f
    val flapSpan = halfFrontW * 0.82f

    // Angle goes from -132 deg (open outward) to 0 deg (flat closed across the top).
    val eased = closeFraction * closeFraction * (3f - 2f * closeFraction)
    val openAngle = (1f - eased) * 130f * (PI / 180.0)

    // Left flap hinged along (topLeft, topY) -> (left, seamY)
    val leftOuterTopX = topLeft + (cos(openAngle) * halfTopW).toFloat()
    val leftOuterTopY = topY - (sin(openAngle) * flapSpan * 0.55f).toFloat()
    val leftOuterFrontX = left + (cos(openAngle) * halfFrontW).toFloat()
    val leftOuterFrontY = seamY - (sin(openAngle) * flapSpan * 0.55f).toFloat()

    val leftFlapColor = if (eased > 0.5f) BOX_TOP else BOX_FLAP_LIGHT
    val leftFlap = Path().apply {
        moveTo(topLeft, topY)
        lineTo(leftOuterTopX, leftOuterTopY)
        lineTo(leftOuterFrontX, leftOuterFrontY)
        lineTo(left, seamY)
        close()
    }
    drawPath(leftFlap, leftFlapColor)
    drawPath(leftFlap, BOX_FLAP_EDGE.copy(alpha = 0.45f), style = Stroke(width = 1.6f, join = StrokeJoin.Round))

    // Right flap hinged along (topRight, topY) -> (right, seamY)
    val rightOuterTopX = topRight - (cos(openAngle) * halfTopW).toFloat()
    val rightOuterTopY = topY - (sin(openAngle) * flapSpan * 0.55f).toFloat()
    val rightOuterFrontX = right - (cos(openAngle) * halfFrontW).toFloat()
    val rightOuterFrontY = seamY - (sin(openAngle) * flapSpan * 0.55f).toFloat()

    val rightFlap = Path().apply {
        moveTo(topRight, topY)
        lineTo(rightOuterTopX, rightOuterTopY)
        lineTo(rightOuterFrontX, rightOuterFrontY)
        lineTo(right, seamY)
        close()
    }
    drawPath(rightFlap, leftFlapColor)
    drawPath(rightFlap, BOX_FLAP_EDGE.copy(alpha = 0.45f), style = Stroke(width = 1.6f, join = StrokeJoin.Round))

    // Subtle highlight line along hinge crease
    if (eased < 0.98f) {
        drawLine(
            color = Color.White.copy(alpha = 0.14f * (1f - eased)),
            start = Offset(cx - halfFrontW, seamY),
            end = Offset(cx + halfFrontW, seamY),
            strokeWidth = 1.5f,
        )
    }
}

private fun DrawScope.drawOrangePackingTape(
    tapeFraction: Float,
    emblemFraction: Float,
    cx: Float,
    boxW: Float,
    topY: Float,
    seamY: Float,
    bottomY: Float,
) {
    val tapeTopHalf = boxW * 0.125f
    val tapeFrontHalf = boxW * 0.152f
    val targetFrontBottom = seamY + (bottomY - seamY) * 0.53f
    val totalLength = (targetFrontBottom - topY).coerceAtLeast(1f)
    val currentBottom = topY + totalLength * tapeFraction

    // Top-plane darker orange tape fold (#C24317)
    val topFoldEnd = currentBottom.coerceAtMost(seamY)
    if (topFoldEnd > topY) {
        val topT = ((topFoldEnd - topY) / (seamY - topY).coerceAtLeast(1f)).coerceIn(0f, 1f)
        val curHalf = tapeTopHalf + (tapeFrontHalf - tapeTopHalf) * topT
        val topTape = Path().apply {
            moveTo(cx - tapeTopHalf, topY)
            lineTo(cx + tapeTopHalf, topY)
            lineTo(cx + curHalf, topFoldEnd)
            lineTo(cx - curHalf, topFoldEnd)
            close()
        }
        drawPath(topTape, TAPE_SHADOW)
    }

    // Front-face bright orange tape (#FF5A22) + peeled dog-ear corner (#FF9A70)
    if (currentBottom > seamY) {
        val tapeLeft = cx - tapeFrontHalf
        val tapeRight = cx + tapeFrontHalf
        val dogEar = (tapeFrontHalf * 0.58f) * ((tapeFraction - 0.72f) / 0.28f).coerceIn(0f, 1f)

        val frontTape = Path().apply {
            moveTo(tapeLeft, seamY)
            lineTo(tapeRight, seamY)
            lineTo(tapeRight, currentBottom - dogEar)
            lineTo(tapeRight - dogEar, currentBottom)
            lineTo(tapeLeft + 6f, currentBottom)
            quadraticTo(tapeLeft, currentBottom, tapeLeft, currentBottom - 6f)
            close()
        }
        drawPath(frontTape, TAPE_ORANGE)

        if (dogEar > 1f) {
            val fold = Path().apply {
                moveTo(tapeRight, currentBottom - dogEar)
                lineTo(tapeRight - dogEar, currentBottom)
                lineTo(tapeRight - dogEar, currentBottom - dogEar)
                close()
            }
            drawPath(fold, TAPE_CORNER)
        }
    }

    // Crisp white Play triangle popping onto the orange tape as it seals
    if (emblemFraction > 0f) {
        val scale = 0.65f + 0.35f * emblemFraction
        val playCenterY = seamY + (targetFrontBottom - seamY) * 0.48f
        val playH = (targetFrontBottom - seamY) * 0.42f * scale
        val playW = playH * 0.88f
        val playPath = Path().apply {
            moveTo(cx - playW * 0.40f, playCenterY - playH * 0.50f)
            lineTo(cx - playW * 0.40f, playCenterY + playH * 0.50f)
            lineTo(cx + playW * 0.60f, playCenterY)
            close()
        }
        drawPath(playPath, LOGO_WHITE.copy(alpha = emblemFraction))
        drawPath(
            playPath,
            LOGO_WHITE.copy(alpha = emblemFraction),
            style = Stroke(width = 6f * scale, join = StrokeJoin.Round),
        )
    }
}

private fun DrawScope.drawShippingStamp(
    right: Float,
    bottomY: Float,
    boxW: Float,
    alpha: Float,
) {
    val stampW = boxW * 0.26f
    val stampH = stampW * 0.56f
    val stampCenter = Offset(right - stampW * 0.72f, bottomY - stampH * 0.92f)
    rotate(degrees = -2.5f, pivot = stampCenter) {
        val tl = Offset(stampCenter.x - stampW / 2f, stampCenter.y - stampH / 2f)
        drawRoundRect(
            color = LOGO_WHITE.copy(alpha = alpha * 0.9f),
            topLeft = tl,
            size = Size(stampW, stampH),
            cornerRadius = CornerRadius(4f, 4f),
            style = Stroke(width = 2.4f),
        )
        // Two stylized shipping label glyphs matching the bottom-right stamp silhouette
        val lineY1 = tl.y + stampH * 0.34f
        val lineY2 = tl.y + stampH * 0.64f
        drawLine(
            LOGO_WHITE.copy(alpha = alpha * 0.85f),
            Offset(tl.x + stampW * 0.16f, lineY1),
            Offset(tl.x + stampW * 0.44f, lineY1),
            strokeWidth = 2.6f,
            cap = StrokeCap.Round,
        )
        drawLine(
            LOGO_WHITE.copy(alpha = alpha * 0.85f),
            Offset(tl.x + stampW * 0.16f, lineY2),
            Offset(tl.x + stampW * 0.44f, lineY2),
            strokeWidth = 2.6f,
            cap = StrokeCap.Round,
        )
        drawLine(
            LOGO_WHITE.copy(alpha = alpha * 0.85f),
            Offset(tl.x + stampW * 0.56f, lineY1),
            Offset(tl.x + stampW * 0.84f, lineY1),
            strokeWidth = 2.6f,
            cap = StrokeCap.Round,
        )
        drawLine(
            LOGO_WHITE.copy(alpha = alpha * 0.85f),
            Offset(tl.x + stampW * 0.56f, lineY2),
            Offset(tl.x + stampW * 0.84f, lineY2),
            strokeWidth = 2.6f,
            cap = StrokeCap.Round,
        )
    }
}
