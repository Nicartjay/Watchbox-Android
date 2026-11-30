package space.nicart.watchbox.ui.navigation

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import space.nicart.watchbox.core.ui.WbTokens
import space.nicart.watchbox.core.ui.wb
import space.nicart.watchbox.extension.ExtensionUpdateCounts

/**
 * Elevated floating dock bottom navigation for phones.
 *
 * Uses soft-rounded rectangular geometry (`16.dp` dock, `12.dp` active item tile) with
 * theme-aware layered surface styling, a subtle top rim highlight, an animated active
 * accent indicator bar, outlined-to-filled icon transitions, and scroll-driven label collapse.
 */
private const val SCROLL_THRESHOLD = 60f

/**
 * Accumulates scroll delta and exposes whether labels should show.
 */
@Stable
class WbNavBarScrollState {
    var labelsVisible by mutableStateOf(true)
        private set

    private var accumulated by mutableFloatStateOf(0f)

    /** [delta] is the raw scroll delta; negative means scrolling down. */
    fun onScroll(delta: Float) {
        if (delta == 0f) return

        // Reset the accumulator whenever direction flips.
        if (delta < 0f && accumulated > 0f) accumulated = 0f
        if (delta > 0f && accumulated < 0f) accumulated = 0f

        accumulated += delta

        when {
            accumulated <= -SCROLL_THRESHOLD && labelsVisible -> {
                labelsVisible = false
                accumulated = 0f
            }

            accumulated >= SCROLL_THRESHOLD && !labelsVisible -> {
                labelsVisible = true
                accumulated = 0f
            }
        }
    }

    fun reveal() {
        labelsVisible = true
        accumulated = 0f
    }
}

@Composable
fun rememberWbNavBarScrollState(): WbNavBarScrollState = remember { WbNavBarScrollState() }

@Composable
fun WbNavigationBar(
    selected: AppTab,
    onSelect: (AppTab) -> Unit,
    modifier: Modifier = Modifier,
    scrollState: WbNavBarScrollState = rememberWbNavBarScrollState(),
    updateCounts: ExtensionUpdateCounts = ExtensionUpdateCounts(),
    tabs: List<AppTab> = appTabs(showShortReels = false),
) {
    val tokens = MaterialTheme.wb
    val labelsVisible = scrollState.labelsVisible

    val labelFraction by animateFloatAsState(
        targetValue = if (labelsVisible) 1f else 0f,
        animationSpec = tween(WbTokens.Motion.SHEET_ENTER, easing = WbTokens.Motion.standard),
        label = "navLabelFraction",
    )
    val horizontalPadding by animateDpAsState(
        targetValue = if (labelsVisible) 16.dp else 44.dp,
        animationSpec = tween(WbTokens.Motion.SHEET_ENTER, easing = WbTokens.Motion.standard),
        label = "navHorizontalPadding",
    )

    val navBarInset = WindowInsets.navigationBars.asPaddingValues()
        .calculateBottomPadding()
    val dockShape = RoundedCornerShape(16.dp)
    val maxDockWidth by animateDpAsState(
        targetValue = when {
            labelsVisible && tabs.size >= 6 -> 560.dp
            labelsVisible -> 460.dp
            tabs.size >= 6 -> 440.dp
            else -> 360.dp
        },
        animationSpec = tween(WbTokens.Motion.SHEET_ENTER, easing = WbTokens.Motion.standard),
        label = "navMaxDockWidth",
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            // Subtle bottom fade keeps scrolling posters from clashing with the dock edge.
            .background(
                Brush.verticalGradient(
                    0f to Color.Transparent,
                    0.55f to tokens.colors.background.copy(alpha = 0.58f),
                    1f to tokens.colors.background.copy(alpha = 0.88f),
                ),
            )
            .padding(
                start = horizontalPadding,
                end = horizontalPadding,
                top = 10.dp,
                bottom = navBarInset + 10.dp,
            ),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Row(
            modifier = Modifier
                .widthIn(max = maxDockWidth)
                .fillMaxWidth()
                .shadow(
                    elevation = 16.dp,
                    shape = dockShape,
                    ambientColor = Color.Black.copy(alpha = 0.85f),
                    spotColor = Color.Black.copy(alpha = 0.90f),
                )
                .clip(dockShape)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            tokens.colors.surfaceElevated.copy(alpha = 0.95f),
                            tokens.colors.surface.copy(alpha = 0.97f),
                        ),
                    ),
                )
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.14f),
                            tokens.colors.borderSubtle.copy(alpha = 0.65f),
                        ),
                    ),
                    shape = dockShape,
                )
                .padding(horizontal = 6.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEach { tab ->
                WbNavItem(
                    tab = tab,
                    selected = tab == selected,
                    labelFraction = labelFraction,
                    badgeCount = navigationUpdateCount(
                        tab, updateCounts, separateShortReels = AppTab.SHORT_REELS in tabs,
                    ),
                    onClick = { onSelect(tab) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun WbNavItem(
    tab: AppTab,
    selected: Boolean,
    labelFraction: Float,
    badgeCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.wb
    val itemShape = RoundedCornerShape(12.dp)

    val iconTint by animateColorAsState(
        targetValue = if (selected) tokens.colors.accent else tokens.colors.textMuted,
        animationSpec = tween(WbTokens.Motion.NORMAL),
        label = "navIconTint",
    )
    val labelTint by animateColorAsState(
        targetValue = if (selected) tokens.colors.textPrimary else tokens.colors.textMuted,
        animationSpec = tween(WbTokens.Motion.NORMAL),
        label = "navLabelTint",
    )
    val tileFillTop by animateColorAsState(
        targetValue = if (selected) tokens.colors.accent.copy(alpha = 0.20f) else Color.Transparent,
        animationSpec = tween(WbTokens.Motion.NORMAL),
        label = "navTileTop",
    )
    val tileFillBottom by animateColorAsState(
        targetValue = if (selected) tokens.colors.accent.copy(alpha = 0.08f) else Color.Transparent,
        animationSpec = tween(WbTokens.Motion.NORMAL),
        label = "navTileBottom",
    )
    val tileBorder by animateColorAsState(
        targetValue = if (selected) tokens.colors.accent.copy(alpha = 0.36f) else Color.Transparent,
        animationSpec = tween(WbTokens.Motion.NORMAL),
        label = "navTileBorder",
    )
    val indicatorWidth by animateDpAsState(
        targetValue = if (selected) 20.dp else 0.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "navIndicatorWidth",
    )
    val indicatorAlpha by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = tween(WbTokens.Motion.FAST),
        label = "navIndicatorAlpha",
    )
    val iconScale by animateFloatAsState(
        targetValue = if (selected) 1.07f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "navIconScale",
    )

    val interaction = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .clip(itemShape)
            .background(Brush.verticalGradient(listOf(tileFillTop, tileFillBottom)))
            .border(1.dp, tileBorder, itemShape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        // Crisp top accent bar anchors the active tab cleanly.
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 2.dp)
                .width(indicatorWidth)
                .height(2.5.dp)
                .graphicsLayer { alpha = indicatorAlpha }
                .clip(RoundedCornerShape(2.dp))
                .background(tokens.colors.accent),
        )

        Column(
            modifier = Modifier.padding(top = 8.dp, bottom = 6.dp, start = 2.dp, end = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier.size(28.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (selected) tab.icon else tab.unselectedIcon,
                    contentDescription = stringResource(tab.labelRes),
                    tint = iconTint,
                    modifier = Modifier
                        .size(23.dp)
                        .graphicsLayer {
                            scaleX = iconScale
                            scaleY = iconScale
                        },
                )
                NavigationUpdateBadge(
                    count = badgeCount,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 6.dp, y = (-4).dp),
                )
            }

            Spacer(Modifier.height(2.dp * labelFraction))

            // 13dp-tall slot scaled by the collapse fraction, so hiding the label
            // compacts the dock cleanly instead of leaving empty vertical space.
            Box(
                modifier = Modifier
                    .height(13.dp * labelFraction)
                    .graphicsLayer {
                        alpha = labelFraction
                        scaleY = labelFraction
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(tab.labelRes),
                    fontSize = 10.5.sp,
                    lineHeight = 13.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    color = labelTint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
