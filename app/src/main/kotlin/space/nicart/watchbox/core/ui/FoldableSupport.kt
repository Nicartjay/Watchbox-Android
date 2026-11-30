package space.nicart.watchbox.core.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker

/**
 * Physical posture reported by Jetpack WindowManager for foldable devices.
 */
enum class FoldPosture {
    /** Flat screen (regular phone, tablet, TV, or fully unfolded foldable). */
    Flat,

    /** Half-opened horizontally (e.g. Z Flip / Z Fold propped up in laptop/tabletop mode). */
    Tabletop,

    /** Half-opened vertically (book mode with a vertical crease dividing left and right halves). */
    Book,
}

/**
 * Snapshot of the current window's foldable geometry, exposed via [LocalFoldableState].
 *
 * Non-foldable devices receive [FoldableState] with [FoldPosture.Flat] and zero hinge bounds,
 * so screens can read hinge spacing and tabletop geometry unconditionally.
 */
@Immutable
data class FoldableState(
    val posture: FoldPosture = FoldPosture.Flat,
    /** Width of a vertical hinge separating left and right panes, or 0.dp when absent. */
    val verticalHingeWidth: Dp = 0.dp,
    /** Horizontal distance from the window's left edge to a vertical hinge, if present. */
    val verticalHingeLeft: Dp? = null,
    /** Vertical distance from the window's top edge to a horizontal hinge, if present. */
    val horizontalHingeTop: Dp? = null,
    /** Height of a horizontal hinge separating top and bottom halves, or 0.dp when absent. */
    val horizontalHingeHeight: Dp = 0.dp,
    /** True when opened on an unfolded foldable inner display or medium-width window. */
    val isUnfoldedInnerScreen: Boolean = false,
    /** True when the platform currently reports a physical [FoldingFeature]. */
    val hasFoldingFeature: Boolean = false,
) {
    val isTabletop: Boolean get() = posture == FoldPosture.Tabletop && horizontalHingeTop != null
    val isBookMode: Boolean get() = posture == FoldPosture.Book && verticalHingeLeft != null

    /** Column spacing that clears a vertical hinge crease in two-column layouts. */
    fun hingeAwareGap(minGap: Dp = 14.dp): Dp =
        if (verticalHingeWidth > 0.dp) maxOf(minGap, verticalHingeWidth + 12.dp) else minGap

    /**
     * Responsive width for slide-over side panels (e.g. filters): fits cleanly on narrow folded
     * cover screens and stays within the right pane when a vertical hinge is present.
     */
    fun sidePanelWidth(maxWindowWidth: Dp, preferredMax: Dp = 400.dp): Dp {
        val hingeLeft = verticalHingeLeft
        if (hingeLeft != null && maxWindowWidth >= 560.dp) {
            val rightPane = maxWindowWidth - hingeLeft - verticalHingeWidth
            if (rightPane >= 260.dp) return minOf(preferredMax, rightPane)
        }
        return minOf(preferredMax, maxWindowWidth * 0.90f)
    }
}

val LocalFoldableState = staticCompositionLocalOf { FoldableState() }

/**
 * Observes Jetpack WindowManager's [WindowInfoTracker] for the host [Activity] and maps
 * any active [FoldingFeature] plus the current window size into a [FoldableState].
 */
@Composable
fun rememberFoldableState(
    widthDp: Int,
    heightDp: Int,
    isTv: Boolean = false,
): FoldableState {
    val context = LocalContext.current
    val density = LocalDensity.current
    val activity = remember(context) { context.findActivity() }
    var feature by remember { mutableStateOf<FoldingFeature?>(null) }

    LaunchedEffect(activity) {
        if (activity == null) return@LaunchedEffect
        runCatching {
            WindowInfoTracker.getOrCreate(activity)
                .windowLayoutInfo(activity)
                .collect { info ->
                    feature = info.displayFeatures
                        .filterIsInstance<FoldingFeature>()
                        .firstOrNull()
                }
        }
    }

    return remember(feature, widthDp, heightDp, isTv, density.density) {
        val f = feature
        val isUnfoldedBySize = !isTv && widthDp >= 600 && heightDp >= 480
        if (f == null) {
            FoldableState(
                isUnfoldedInnerScreen = isUnfoldedBySize,
                hasFoldingFeature = false,
            )
        } else {
            val bounds = f.bounds
            val isHalfOpened = f.state == FoldingFeature.State.HALF_OPENED
            val isVertical = f.orientation == FoldingFeature.Orientation.VERTICAL
            val isHorizontal = f.orientation == FoldingFeature.Orientation.HORIZONTAL

            val posture = when {
                isHalfOpened && isHorizontal -> FoldPosture.Tabletop
                isHalfOpened && isVertical -> FoldPosture.Book
                else -> FoldPosture.Flat
            }

            with(density) {
                FoldableState(
                    posture = posture,
                    verticalHingeWidth = if (isVertical) bounds.width().toDp() else 0.dp,
                    verticalHingeLeft = if (isVertical) bounds.left.toDp() else null,
                    horizontalHingeTop = if (isHorizontal) bounds.top.toDp() else null,
                    horizontalHingeHeight = if (isHorizontal) bounds.height().toDp() else 0.dp,
                    isUnfoldedInnerScreen = isUnfoldedBySize || (isVertical && widthDp >= 560),
                    hasFoldingFeature = true,
                )
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
