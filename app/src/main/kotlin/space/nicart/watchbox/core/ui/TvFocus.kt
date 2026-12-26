package space.nicart.watchbox.core.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * 10-foot TV focus affordances with luminous cinema halos and layered parallax lift.
 *
 * Strictly preserves D-pad focus ergonomics:
 *  - Luminous outer ring + subtle halo + composite `graphicsLayer` scale (`1.07f`) via
 *    [WbMotion.heroExpressive] springs (respecting [LocalReduceMotion]).
 *  - Applied **before `clip`** so neither the focus halo nor the scaled elevation is clipped.
 *  - Always shares a single [MutableInteractionSource] with `clickable`.
 */
@Composable
fun rememberFocusInteraction(): MutableInteractionSource = remember { MutableInteractionSource() }

/**
 * Scales, elevates, and draws a luminous Apple TV / Netflix 10-foot focus halo around a card
 * or button while focused.
 */
fun Modifier.tvFocusable(
    interactionSource: MutableInteractionSource,
    shape: RoundedCornerShape = RoundedCornerShape(10.dp),
    borderColor: Color = Color.White,
    borderWidth: Dp = 2.5.dp,
    focusedScale: Float = 1.07f,
    enabled: Boolean = true,
): Modifier = composed {
    val isFocused by interactionSource.collectIsFocusedAsState()
    val reduceMotion = LocalReduceMotion.current
    val active = isFocused && enabled

    val scale by animateFloatAsState(
        targetValue = if (active) focusedScale else 1f,
        animationSpec = WbMotion.orSnap(reduceMotion, WbMotion.heroExpressive()),
        label = "tvFocusScale",
    )
    val elevation by animateDpAsState(
        targetValue = if (active) 18.dp else 0.dp,
        animationSpec = WbMotion.orSnap(reduceMotion, WbMotion.fastEffects()),
        label = "tvFocusElevation",
    )

    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
            shadowElevation = elevation.toPx()
            this.shape = shape
            ambientShadowColor = borderColor.copy(alpha = 0.45f)
            spotShadowColor = borderColor.copy(alpha = 0.55f)
        }
        .focusOutlineOnTop(
            visible = active,
            shape = shape,
            borderColor = borderColor,
            borderWidth = borderWidth,
        )
}

/**
 * Applies a subtle 2-layer parallax specular sweep + inner depth zoom inside a clipped card
 * when focused on TV (per tvOS HIG parallax layering, gated by [LocalReduceMotion]).
 */
fun Modifier.tvParallaxContent(
    interactionSource: MutableInteractionSource,
    enabled: Boolean = true,
): Modifier = composed {
    val reduceMotion = LocalReduceMotion.current
    val metrics = LocalLayoutMetrics.current
    if (!enabled || !metrics.isFocusDriven) return@composed this

    val isFocused by interactionSource.collectIsFocusedAsState()
    val artworkZoom by animateFloatAsState(
        targetValue = if (isFocused) 1.045f else 1f,
        animationSpec = WbMotion.orSnap(reduceMotion, WbMotion.defaultSpatial()),
        label = "tvParallaxZoom",
    )
    val sheenAlpha by animateFloatAsState(
        targetValue = if (isFocused) 0.18f else 0f,
        animationSpec = WbMotion.orSnap(reduceMotion, WbMotion.fastEffects()),
        label = "tvParallaxSheen",
    )

    this
        .graphicsLayer {
            if (!reduceMotion) {
                scaleX = artworkZoom
                scaleY = artworkZoom
            }
        }
        .drawWithContent {
            drawContent()
            if (sheenAlpha > 0.005f) {
                drawRect(
                    brush = Brush.linearGradient(
                        0.0f to Color.White.copy(alpha = sheenAlpha),
                        0.45f to Color.White.copy(alpha = sheenAlpha * 0.22f),
                        1.0f to Color.Transparent,
                        start = Offset.Zero,
                        end = Offset(size.width * 0.7f, size.height * 0.65f),
                    ),
                )
            }
        }
}

/**
 * Strokes a crisp luminous focus ring + subtle dark inner contrast separator over content
 * once [visible].
 */
private fun Modifier.focusOutlineOnTop(
    visible: Boolean,
    shape: RoundedCornerShape,
    borderColor: Color,
    borderWidth: Dp,
): Modifier = drawWithContent {
    drawContent()

    if (!visible) return@drawWithContent

    val outerStroke = borderWidth.toPx()
    val outerInset = outerStroke / 2f
    val outerWidth = (size.width - outerStroke).coerceAtLeast(0f)
    val outerHeight = (size.height - outerStroke).coerceAtLeast(0f)
    val outerOutline = shape.createOutline(
        size = Size(outerWidth, outerHeight),
        layoutDirection = layoutDirection,
        density = this,
    )

    // Subtle soft glow halo just inside/along the outer perimeter
    val haloStroke = (borderWidth + 3.dp).toPx()
    drawRoundRect(
        color = borderColor.copy(alpha = 0.22f),
        topLeft = Offset(outerInset, outerInset),
        size = Size(outerWidth, outerHeight),
        cornerRadius = CornerRadius(
            shape.topStart.toPx(size, this),
            shape.topStart.toPx(size, this),
        ),
        style = Stroke(width = haloStroke),
    )

    // Thin inner contrast separator so a white ring stays crisp against bright posters/buttons.
    val innerStroke = 1.5.dp.toPx()
    val innerWidth = size.width - outerStroke * 2f - innerStroke
    val innerHeight = size.height - outerStroke * 2f - innerStroke
    if (innerWidth > 2f && innerHeight > 2f) {
        val innerInset = outerStroke + innerStroke / 2f
        val radiusReduction = outerStroke + innerStroke / 2f
        val innerShape = RoundedCornerShape(
            topStart = (shape.topStart.toPx(size, this) - radiusReduction).coerceAtLeast(0f),
            topEnd = (shape.topEnd.toPx(size, this) - radiusReduction).coerceAtLeast(0f),
            bottomEnd = (shape.bottomEnd.toPx(size, this) - radiusReduction).coerceAtLeast(0f),
            bottomStart = (shape.bottomStart.toPx(size, this) - radiusReduction).coerceAtLeast(0f),
        )
        val innerOutline = innerShape.createOutline(
            size = Size(innerWidth, innerHeight),
            layoutDirection = layoutDirection,
            density = this,
        )
        val contrastColor = if (borderColor.luminance() > 0.5f) {
            Color.Black.copy(alpha = 0.72f)
        } else {
            Color.White.copy(alpha = 0.72f)
        }
        translate(left = innerInset, top = innerInset) {
            drawOutline(
                outline = innerOutline,
                color = contrastColor,
                style = Stroke(width = innerStroke),
            )
        }
    }

    translate(left = outerInset, top = outerInset) {
        drawOutline(
            outline = outerOutline,
            color = borderColor,
            style = Stroke(width = outerStroke),
        )
    }
}

/**
 * A focus outline without the scale, for items inside fixed-height scrolling lists or rails.
 */
fun Modifier.tvFocusOutline(
    interactionSource: MutableInteractionSource,
    shape: RoundedCornerShape = RoundedCornerShape(12.dp),
    borderColor: Color = Color.White,
    borderWidth: Dp = 2.5.dp,
): Modifier = composed {
    val isFocused by interactionSource.collectIsFocusedAsState()

    focusOutlineOnTop(
        visible = isFocused,
        shape = shape,
        borderColor = borderColor,
        borderWidth = borderWidth,
    )
}

/**
 * Focus affordance that costs nothing on touchscreens and delivers full 10-foot focus feedback on TV.
 */
@Composable
fun Modifier.adaptiveFocus(
    interactionSource: MutableInteractionSource,
    shape: RoundedCornerShape = RoundedCornerShape(10.dp),
    scale: Boolean = true,
    borderColor: Color = Color.White,
): Modifier {
    val metrics = LocalLayoutMetrics.current
    if (!metrics.isFocusDriven) return this

    return if (scale) {
        tvFocusable(interactionSource, shape, borderColor)
    } else {
        tvFocusOutline(interactionSource, shape, borderColor)
    }
}

/**
 * Claims initial focus for a screen, on TV only.
 */
@Composable
fun Modifier.tvInitialFocus(): Modifier {
    val metrics = LocalLayoutMetrics.current
    if (!metrics.isFocusDriven) return this

    val requester = remember { FocusRequester() }
    var hasFocus by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        repeat(INITIAL_FOCUS_ATTEMPTS) {
            withFrameNanos { }
            runCatching { requester.requestFocus() }
            if (hasFocus) return@LaunchedEffect
            delay(INITIAL_FOCUS_RETRY_MS)
        }
    }

    return this
        .focusRequester(requester)
        .onFocusChanged { hasFocus = it.hasFocus }
        .focusGroup()
}

private const val INITIAL_FOCUS_ATTEMPTS = 12
private const val INITIAL_FOCUS_RETRY_MS = 60L
