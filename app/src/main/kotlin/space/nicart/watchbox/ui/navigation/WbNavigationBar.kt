package space.nicart.watchbox.ui.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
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
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import space.nicart.watchbox.R
import space.nicart.watchbox.core.ui.LocalReduceMotion
import space.nicart.watchbox.core.ui.WbMotion
import space.nicart.watchbox.core.ui.cinemaPressScale
import space.nicart.watchbox.core.ui.wb
import space.nicart.watchbox.extension.ExtensionUpdateCounts

private const val SCROLL_THRESHOLD = 60f

/**
 * Retained scroll tracker for compatibility with scrolling screens.
 */
@Stable
class WbNavBarScrollState {
    var labelsVisible by mutableStateOf(true)
        private set

    private var accumulated by mutableFloatStateOf(0f)

    fun onScroll(delta: Float) {
        if (delta == 0f) return
        if (delta < 0f && accumulated > 0f) accumulated = 0f
        if (delta > 0f && accumulated < 0f) accumulated = 0f
        accumulated += delta
        if (accumulated <= -SCROLL_THRESHOLD || accumulated >= SCROLL_THRESHOLD) {
            accumulated = 0f
        }
    }

    fun reveal() {
        labelsVisible = true
        accumulated = 0f
    }
}

@Composable
fun rememberWbNavBarScrollState(): WbNavBarScrollState = remember { WbNavBarScrollState() }

/**
 * Bottom navigation bar rendering whichever of the 11 [NavBarStyle] designs the user chose in
 * Appearance settings, keeping WatchBox's theme tokens, update badges, and `>= 48.dp` tap targets.
 */
@Composable
fun WbNavigationBar(
    selected: AppTab,
    onSelect: (AppTab) -> Unit,
    modifier: Modifier = Modifier,
    style: NavBarStyle = NavBarStyle.Default,
    onOpenSearch: (() -> Unit)? = null,
    onSearchFabClick: ((Offset) -> Unit)? = null,
    @Suppress("UNUSED_PARAMETER") scrollState: WbNavBarScrollState = rememberWbNavBarScrollState(),
    updateCounts: ExtensionUpdateCounts = ExtensionUpdateCounts(),
    tabs: List<AppTab> = phoneTabs(),
) {
    val tokens = MaterialTheme.wb
    val navBarInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val separateShortReels = AppTab.SHORT_REELS in tabs

    when (style) {
        NavBarStyle.MINIMAL_CLEAN,
        NavBarStyle.PILL_HIGHLIGHT,
        NavBarStyle.OUTLINE_ICONS,
        NavBarStyle.TAB_WITH_INDICATOR,
        -> DockedNavBar(
            selected = selected,
            onSelect = onSelect,
            style = style,
            tabs = tabs,
            updateCounts = updateCounts,
            separateShortReels = separateShortReels,
            navBarInset = navBarInset,
            modifier = modifier,
        )

        NavBarStyle.CENTER_FAB -> CenterFabNavBar(
            selected = selected,
            onSelect = onSelect,
            onOpenSearch = onOpenSearch,
            onSearchFabClick = onSearchFabClick,
            tabs = tabs,
            updateCounts = updateCounts,
            separateShortReels = separateShortReels,
            navBarInset = navBarInset,
            modifier = modifier,
        )

        NavBarStyle.GLASSMORPHISM -> FloatingNavBarContainer(
            shape = RoundedCornerShape(28.dp),
            horizontalMargin = 14.dp,
            bottomMargin = navBarInset + 10.dp,
            shadowElevation = 12.dp,
            backgroundModifier = Modifier
                .background(
                    Brush.verticalGradient(
                        0f to tokens.colors.surfaceElevated.copy(alpha = 0.72f),
                        1f to tokens.colors.surface.copy(alpha = 0.54f),
                    ),
                )
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        0f to Color.White.copy(alpha = if (tokens.colors.isLight) 0.75f else 0.28f),
                        1f to tokens.colors.borderDefault.copy(alpha = 0.45f),
                    ),
                    shape = RoundedCornerShape(28.dp),
                ),
            modifier = modifier,
        ) {
            NavItemsRow(selected, onSelect, style, tabs, updateCounts, separateShortReels)
        }

        NavBarStyle.FLOATING_DETACHED -> FloatingNavBarContainer(
            shape = RoundedCornerShape(28.dp),
            horizontalMargin = 16.dp,
            bottomMargin = navBarInset + 10.dp,
            shadowElevation = 12.dp,
            backgroundModifier = Modifier
                .background(tokens.colors.surfaceElevated)
                .border(0.75.dp, tokens.colors.borderDefault, RoundedCornerShape(28.dp)),
            modifier = modifier,
        ) {
            NavItemsRow(selected, onSelect, style, tabs, updateCounts, separateShortReels)
        }

        NavBarStyle.NEUMORPHISM -> FloatingNavBarContainer(
            shape = RoundedCornerShape(24.dp),
            horizontalMargin = 14.dp,
            bottomMargin = navBarInset + 10.dp,
            shadowElevation = 8.dp,
            backgroundModifier = Modifier
                .background(tokens.colors.surfaceContainerHigh)
                .border(
                    width = 1.25.dp,
                    brush = Brush.linearGradient(
                        0f to Color.White.copy(alpha = if (tokens.colors.isLight) 0.9f else 0.18f),
                        0.5f to Color.Transparent,
                        1f to Color.Black.copy(alpha = if (tokens.colors.isLight) 0.12f else 0.42f),
                    ),
                    shape = RoundedCornerShape(24.dp),
                ),
            modifier = modifier,
        ) {
            NavItemsRow(selected, onSelect, style, tabs, updateCounts, separateShortReels)
        }

        NavBarStyle.GRADIENT_BOLD -> FloatingNavBarContainer(
            shape = RoundedCornerShape(26.dp),
            horizontalMargin = 10.dp,
            bottomMargin = navBarInset + 8.dp,
            shadowElevation = 10.dp,
            backgroundModifier = Modifier.background(
                Brush.horizontalGradient(
                    listOf(
                        tokens.colors.accent,
                        Color(0xFF7B3FE4),
                        Color(0xFFEC4899),
                    ),
                ),
            ),
            modifier = modifier,
        ) {
            NavItemsRow(selected, onSelect, style, tabs, updateCounts, separateShortReels)
        }

        NavBarStyle.CURVED_BACKGROUND -> FloatingNavBarContainer(
            shape = RoundedCornerShape(26.dp),
            horizontalMargin = 14.dp,
            bottomMargin = navBarInset + 10.dp,
            shadowElevation = 10.dp,
            backgroundModifier = Modifier.background(
                Brush.linearGradient(
                    listOf(
                        tokens.colors.accent,
                        lerp(tokens.colors.accent, Color(0xFF7C3AED), 0.45f),
                    ),
                ),
            ),
            modifier = modifier,
        ) {
            NavItemsRow(selected, onSelect, style, tabs, updateCounts, separateShortReels)
        }

        NavBarStyle.DOCK_IOS -> FloatingNavBarContainer(
            shape = RoundedCornerShape(999.dp),
            horizontalMargin = 16.dp,
            bottomMargin = navBarInset + 10.dp,
            shadowElevation = 14.dp,
            backgroundModifier = Modifier
                .background(tokens.colors.surfaceElevated.copy(alpha = 0.94f))
                .border(1.dp, tokens.colors.borderDefault, RoundedCornerShape(999.dp)),
            modifier = modifier,
        ) {
            NavItemsRow(selected, onSelect, style, tabs, updateCounts, separateShortReels)
        }
    }
}

@Composable
private fun DockedNavBar(
    selected: AppTab,
    onSelect: (AppTab) -> Unit,
    style: NavBarStyle,
    tabs: List<AppTab>,
    updateCounts: ExtensionUpdateCounts,
    separateShortReels: Boolean,
    navBarInset: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.wb
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(tokens.colors.surface),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.5.dp)
                .background(tokens.colors.borderSubtle),
        )
        NavItemsRow(
            selected = selected,
            onSelect = onSelect,
            style = style,
            tabs = tabs,
            updateCounts = updateCounts,
            separateShortReels = separateShortReels,
            modifier = Modifier
                .padding(bottom = navBarInset)
                .height(62.dp)
                .padding(horizontal = 8.dp),
        )
    }
}

@Composable
private fun CenterFabNavBar(
    selected: AppTab,
    onSelect: (AppTab) -> Unit,
    onOpenSearch: (() -> Unit)?,
    onSearchFabClick: ((Offset) -> Unit)?,
    tabs: List<AppTab>,
    updateCounts: ExtensionUpdateCounts,
    separateShortReels: Boolean,
    navBarInset: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.wb
    val leftTabs = tabs.take(tabs.size / 2)
    val rightTabs = tabs.drop(tabs.size / 2)

    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(tokens.colors.surface),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(0.5.dp)
                    .background(tokens.colors.borderSubtle),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = navBarInset)
                    .height(62.dp)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    leftTabs.forEach { tab ->
                        WbNavItem(
                            tab = tab,
                            selected = tab == selected,
                            style = NavBarStyle.CENTER_FAB,
                            badgeCount = navigationUpdateCount(tab, updateCounts, separateShortReels),
                            onClick = { onSelect(tab) },
                        )
                    }
                }

                Spacer(Modifier.width(56.dp))

                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    rightTabs.forEach { tab ->
                        WbNavItem(
                            tab = tab,
                            selected = tab == selected,
                            style = NavBarStyle.CENTER_FAB,
                            badgeCount = navigationUpdateCount(tab, updateCounts, separateShortReels),
                            onClick = { onSelect(tab) },
                        )
                    }
                }
            }
        }

        // Raised centered Search FAB overlapping the top edge of the docked bar
        val fabInteraction = remember { MutableInteractionSource() }
        var fabCenter by remember { mutableStateOf(Offset.Unspecified) }
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset(y = (-14).dp)
                .size(52.dp)
                .onGloballyPositioned { coords ->
                    fabCenter = coords.boundsInRoot().center
                }
                .cinemaPressScale(fabInteraction)
                .shadow(10.dp, CircleShape, clip = false)
                .clip(CircleShape)
                .background(tokens.colors.background)
                .padding(3.dp)
                .clip(CircleShape)
                .background(tokens.colors.accent)
                .clickable(
                    interactionSource = fabInteraction,
                    indication = null,
                    enabled = onSearchFabClick != null || onOpenSearch != null,
                    onClick = {
                        if (onSearchFabClick != null) {
                            onSearchFabClick(fabCenter)
                        } else {
                            onOpenSearch?.invoke()
                        }
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = stringResource(R.string.nav_search),
                tint = tokens.colors.onAccent,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

@Composable
private fun FloatingNavBarContainer(
    shape: RoundedCornerShape,
    horizontalMargin: androidx.compose.ui.unit.Dp,
    bottomMargin: androidx.compose.ui.unit.Dp,
    shadowElevation: androidx.compose.ui.unit.Dp,
    backgroundModifier: Modifier,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalMargin)
            .padding(bottom = bottomMargin),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .shadow(shadowElevation, shape, clip = false)
                .clip(shape)
                .then(backgroundModifier)
                .padding(horizontal = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            content()
        }
    }
}

@Composable
private fun NavItemsRow(
    selected: AppTab,
    onSelect: (AppTab) -> Unit,
    style: NavBarStyle,
    tabs: List<AppTab>,
    updateCounts: ExtensionUpdateCounts,
    separateShortReels: Boolean,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        tabs.forEach { tab ->
            WbNavItem(
                tab = tab,
                selected = tab == selected,
                style = style,
                badgeCount = navigationUpdateCount(
                    tab = tab,
                    updates = updateCounts,
                    separateShortReels = separateShortReels,
                ),
                onClick = { onSelect(tab) },
            )
        }
    }
}

@Composable
private fun WbNavItem(
    tab: AppTab,
    selected: Boolean,
    style: NavBarStyle,
    badgeCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.wb
    val reduceMotion = LocalReduceMotion.current
    val interaction = remember { MutableInteractionSource() }
    val isBoldSurface = style == NavBarStyle.GRADIENT_BOLD || style == NavBarStyle.CURVED_BACKGROUND
    val chipShape = RoundedCornerShape(999.dp)

    val tint by animateColorAsState(
        targetValue = when {
            isBoldSurface && selected -> Color.White
            isBoldSurface -> Color.White.copy(alpha = if (style == NavBarStyle.GRADIENT_BOLD) 0.72f else 0.68f)
            selected -> tokens.colors.accent
            else -> tokens.colors.textMuted
        },
        animationSpec = WbMotion.orSnap(reduceMotion, WbMotion.fastEffects()),
        label = "navTint",
    )

    val chipBackground by animateColorAsState(
        targetValue = when {
            !selected -> Color.Transparent
            isBoldSurface -> Color.White.copy(alpha = 0.22f)
            else -> tokens.colors.accent.copy(alpha = 0.15f)
        },
        animationSpec = WbMotion.orSnap(reduceMotion, WbMotion.fastEffects()),
        label = "navChipBg",
    )

    val horizontalPadding by animateDpAsState(
        targetValue = if (selected) 11.dp else 9.dp,
        animationSpec = if (reduceMotion) {
            tween(0)
        } else {
            spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
        },
        label = "navChipPad",
    )

    val iconScale by animateFloatAsState(
        targetValue = if (selected) 1.04f else 1f,
        animationSpec = if (reduceMotion) {
            spring(stiffness = Spring.StiffnessHigh)
        } else {
            spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)
        },
        label = "navIconScale",
    )

    val iconVector = when (style) {
        NavBarStyle.OUTLINE_ICONS -> tab.unselectedIcon
        else -> if (selected) tab.icon else tab.unselectedIcon
    }

    val expandSpec = if (reduceMotion) {
        tween<androidx.compose.ui.unit.IntSize>(0)
    } else {
        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
    }

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 42.dp, minHeight = 48.dp)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (selected && style == NavBarStyle.TAB_WITH_INDICATOR) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .width(34.dp)
                    .height(3.dp)
                    .clip(RoundedCornerShape(bottomStart = 3.dp, bottomEnd = 3.dp))
                    .background(tokens.colors.accent),
            )
        }

        Row(
            modifier = Modifier
                .clip(chipShape)
                .background(chipBackground)
                .animateContentSize(animationSpec = expandSpec)
                .padding(horizontal = horizontalPadding, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.graphicsLayer {
                    scaleX = iconScale
                    scaleY = iconScale
                },
            ) {
                Icon(
                    imageVector = iconVector,
                    contentDescription = stringResource(tab.labelRes),
                    tint = tint,
                    modifier = Modifier.size(if (selected) 20.dp else 22.dp),
                )
                NavigationUpdateBadge(
                    count = badgeCount,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 7.dp, y = (-5).dp),
                )
            }

            AnimatedVisibility(
                visible = selected,
                enter = if (reduceMotion) {
                    fadeIn(tween(0))
                } else {
                    expandHorizontally(
                        animationSpec = expandSpec,
                        expandFrom = Alignment.Start,
                    ) + fadeIn(tween(180))
                },
                exit = if (reduceMotion) {
                    fadeOut(tween(0))
                } else {
                    shrinkHorizontally(
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMedium,
                        ),
                        shrinkTowards = Alignment.Start,
                    ) + fadeOut(tween(110))
                },
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = stringResource(tab.labelRes),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 12.sp,
                            lineHeight = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = tint,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
