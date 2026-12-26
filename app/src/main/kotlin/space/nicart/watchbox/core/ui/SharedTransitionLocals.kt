package space.nicart.watchbox.core.ui

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape

@OptIn(ExperimentalSharedTransitionApi::class)
val LocalSharedTransitionScope = staticCompositionLocalOf<SharedTransitionScope?> { null }

val LocalAnimatedVisibilityScope = staticCompositionLocalOf<AnimatedVisibilityScope?> { null }

/**
 * Attaches Compose `sharedElement` smoothly when both scopes are present and Reduce Motion is off.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.cinemaSharedElement(
    key: Any,
    clipShape: Shape? = null,
): Modifier {
    if (LocalReduceMotion.current) return this
    val sharedScope = LocalSharedTransitionScope.current ?: return this
    val animatedScope = LocalAnimatedVisibilityScope.current ?: return this

    return with(sharedScope) {
        val state = rememberSharedContentState(key = key)
        if (clipShape != null) {
            this@cinemaSharedElement.sharedElement(
                sharedContentState = state,
                animatedVisibilityScope = animatedScope,
                boundsTransform = { _, _ -> WbMotion.defaultSpatial() },
                clipInOverlayDuringTransition = OverlayClip(clipShape),
            )
        } else {
            this@cinemaSharedElement.sharedElement(
                sharedContentState = state,
                animatedVisibilityScope = animatedScope,
                boundsTransform = { _, _ -> WbMotion.defaultSpatial() },
            )
        }
    }
}

/**
 * Attaches Compose `sharedBounds` smoothly when both scopes are present and Reduce Motion is off.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.cinemaSharedBounds(
    key: Any,
    clipShape: Shape,
): Modifier {
    if (LocalReduceMotion.current) return this
    val sharedScope = LocalSharedTransitionScope.current ?: return this
    val animatedScope = LocalAnimatedVisibilityScope.current ?: return this

    return with(sharedScope) {
        this@cinemaSharedBounds.sharedBounds(
            sharedContentState = rememberSharedContentState(key = key),
            animatedVisibilityScope = animatedScope,
            enter = fadeIn(WbMotion.fastEffects()),
            exit = fadeOut(WbMotion.fastEffects()),
            boundsTransform = { _, _ -> WbMotion.defaultSpatial() },
            clipInOverlayDuringTransition = OverlayClip(clipShape),
        )
    }
}
