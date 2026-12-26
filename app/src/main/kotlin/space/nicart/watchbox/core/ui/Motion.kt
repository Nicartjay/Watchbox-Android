package space.nicart.watchbox.core.ui

import android.animation.ValueAnimator
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext

/**
 * Calibrated motion physics for WatchBox's Hybrid Cinema Glass UI.
 *
 * Splits motion into **Spatial** springs (position, scale, indicators, focus lift) with
 * natural physical momentum, and **Effects** springs (opacity, color, scrims) that are
 * critically damped (`dampingRatio = 1.0f`) so alpha and color never overshoot.
 */
object WbMotion {
    const val MICRO_MS = 120
    const val STANDARD_MS = 220
    const val EXIT_MS = 160
    const val CINEMATIC_MS = 420

    fun <T> fastSpatial(): FiniteAnimationSpec<T> = spring(
        dampingRatio = 0.85f,
        stiffness = 1200f,
    )

    fun <T> defaultSpatial(): FiniteAnimationSpec<T> = spring(
        dampingRatio = 0.86f,
        stiffness = 520f,
    )

    fun <T> slowSpatial(): FiniteAnimationSpec<T> = spring(
        dampingRatio = 0.88f,
        stiffness = 280f,
    )

    /** Reserved strictly for 1–3% hero moments: nav capsule glide, hero CTAs, TV card focus settle. */
    fun <T> heroExpressive(): FiniteAnimationSpec<T> = spring(
        dampingRatio = 0.78f,
        stiffness = 340f,
    )

    fun <T> fastEffects(): FiniteAnimationSpec<T> = spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = 3200f,
    )

    fun <T> defaultEffects(): FiniteAnimationSpec<T> = spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = 1400f,
    )

    fun <T> slowEffects(): FiniteAnimationSpec<T> = spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = 650f,
    )

    fun <T> orSnap(
        reduceMotion: Boolean,
        spec: FiniteAnimationSpec<T>,
    ): FiniteAnimationSpec<T> = if (reduceMotion) snap() else spec
}

/**
 * True when the user has disabled or reduced platform animations (Accessibility -> Remove animations,
 * Battery Saver, or developer Animator Duration Scale = 0).
 */
val LocalReduceMotion = staticCompositionLocalOf { false }

@Composable
fun rememberReduceMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                !ValueAnimator.areAnimatorsEnabled()
            } else {
                Settings.Global.getFloat(
                    context.contentResolver,
                    Settings.Global.ANIMATOR_DURATION_SCALE,
                    1f,
                ) == 0f
            }
        }.getOrDefault(false)
    }
}

/**
 * Composite-only tactile press scale using `graphicsLayer` so pressing cards and pills
 * never triggers a layout pass.
 */
fun Modifier.cinemaPressScale(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.96f,
    enabled: Boolean = true,
): Modifier = composed {
    val reduceMotion = LocalReduceMotion.current
    if (!enabled || reduceMotion) return@composed this

    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = WbMotion.fastSpatial(),
        label = "cinemaPressScale",
    )
    graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}
