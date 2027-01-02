package space.nicart.watchbox.ui.navigation

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import space.nicart.watchbox.R
import space.nicart.watchbox.core.ui.LocalReduceMotion
import space.nicart.watchbox.core.ui.WbMotion
import space.nicart.watchbox.core.ui.rememberFocusInteraction
import space.nicart.watchbox.core.ui.tvFocusOutline
import space.nicart.watchbox.core.ui.wb
import space.nicart.watchbox.extension.ExtensionUpdateCounts

/**
 * Liquid Glass expanding left navigation rail for Android TV and large tablets.
 *
 * Collapsed (`72.dp`) it feathers smoothly over full-bleed artwork so hero imagery breathes;
 * expanded (`220.dp`) it reveals a frosted Liquid Glass sidebar with pill-shaped active
 * indicators, brand lockup, inline update counts, and an optional bottom source switcher slot.
 */
@Composable
fun WbNavigationRail(
    selected: AppTab,
    onSelect: (AppTab) -> Unit,
    modifier: Modifier = Modifier,
    expanded: Boolean = false,
    updateCounts: ExtensionUpdateCounts = ExtensionUpdateCounts(),
    tabs: List<AppTab> = appTabs(showShortReels = false),
    selectedItemFocusRequester: FocusRequester? = null,
    footer: (@Composable (expanded: Boolean) -> Unit)? = null,
) {
    val tokens = MaterialTheme.wb
    val reduceMotion = LocalReduceMotion.current

    val width by animateDpAsState(
        targetValue = if (expanded) EXPANDED_WIDTH else COLLAPSED_WIDTH,
        animationSpec = WbMotion.orSnap(reduceMotion, WbMotion.defaultSpatial()),
        label = "railWidth",
    )
    val panelAlpha by animateFloatAsState(
        targetValue = if (expanded) 1f else 0f,
        animationSpec = WbMotion.orSnap(reduceMotion, WbMotion.fastEffects()),
        label = "railPanelAlpha",
    )

    Box(
        modifier = modifier
            .width(width)
            .fillMaxHeight()
            .background(
                Brush.horizontalGradient(
                    0f to tokens.colors.background.copy(alpha = 0.88f),
                    0.75f to tokens.colors.background.copy(alpha = 0.45f),
                    1f to Color.Transparent,
                ),
            )
            .background(tokens.colors.background.copy(alpha = 0.96f * panelAlpha)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 20.dp),
            horizontalAlignment = if (expanded) Alignment.Start else Alignment.CenterHorizontally,
        ) {
            RailBrandHeader(expanded = expanded)

            Spacer(Modifier.height(20.dp))

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                horizontalAlignment = if (expanded) Alignment.Start else Alignment.CenterHorizontally,
            ) {
                tabs.forEach { tab ->
                    RailItem(
                        tab = tab,
                        selected = tab == selected,
                        showLabel = expanded,
                        badgeCount = navigationUpdateCount(
                            tab, updateCounts, separateShortReels = AppTab.SHORT_REELS in tabs,
                        ),
                        focusRequester = if (tab == selected) selectedItemFocusRequester else null,
                        onClick = { onSelect(tab) },
                    )
                }
            }

            if (footer != null) {
                Spacer(Modifier.weight(1f))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(0.5.dp)
                        .background(tokens.colors.borderSubtle),
                )
                Spacer(Modifier.height(14.dp))
                footer(expanded)
            }
        }

        if (panelAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .width(0.5.dp)
                    .background(tokens.colors.borderSubtle.copy(alpha = panelAlpha)),
            )
        }
    }
}

@Composable
private fun RailBrandHeader(expanded: Boolean) {
    val tokens = MaterialTheme.wb

    Row(
        modifier = Modifier
            .then(if (expanded) Modifier.fillMaxWidth().padding(horizontal = 8.dp) else Modifier.width(48.dp))
            .height(40.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (expanded) Arrangement.spacedBy(10.dp, Alignment.Start) else Arrangement.Center,
    ) {
        Image(
            painter = painterResource(R.drawable.ic_watchbox_brand),
            contentDescription = if (expanded) null else "WatchBox",
            modifier = Modifier.size(if (expanded) 26.dp else 30.dp),
        )
        if (expanded) {
            Text(
                text = "WATCHBOX",
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 13.sp,
                    letterSpacing = 3.2.sp,
                    fontWeight = FontWeight.Medium,
                ),
                color = tokens.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun RailItem(
    tab: AppTab,
    selected: Boolean,
    showLabel: Boolean,
    badgeCount: Int,
    focusRequester: FocusRequester? = null,
    onClick: () -> Unit,
) {
    val tokens = MaterialTheme.wb
    val reduceMotion = LocalReduceMotion.current
    val interaction = rememberFocusInteraction()
    val isFocused by interaction.collectIsFocusedAsState()
    val itemShape = RoundedCornerShape(999.dp)

    val background by animateColorAsState(
        targetValue = when {
            isFocused -> tokens.colors.accent.copy(alpha = 0.18f)
            selected -> tokens.colors.accent.copy(alpha = 0.12f)
            else -> Color.Transparent
        },
        animationSpec = WbMotion.orSnap(reduceMotion, WbMotion.fastEffects()),
        label = "railItemBg",
    )
    val iconTint by animateColorAsState(
        targetValue = when {
            selected -> tokens.colors.accent
            isFocused -> tokens.colors.textPrimary
            else -> tokens.colors.textMuted
        },
        animationSpec = WbMotion.orSnap(reduceMotion, WbMotion.fastEffects()),
        label = "railIconTint",
    )
    val labelTint by animateColorAsState(
        targetValue = when {
            selected -> tokens.colors.accent
            isFocused -> tokens.colors.textPrimary
            else -> tokens.colors.textSecondary
        },
        animationSpec = WbMotion.orSnap(reduceMotion, WbMotion.fastEffects()),
        label = "railLabelTint",
    )
    val indicatorHeight by animateDpAsState(
        targetValue = if (selected) 16.dp else 0.dp,
        animationSpec = WbMotion.orSnap(reduceMotion, WbMotion.heroExpressive()),
        label = "railIndicatorHeight",
    )
    val indicatorAlpha by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = WbMotion.orSnap(reduceMotion, WbMotion.fastEffects()),
        label = "railIndicatorAlpha",
    )

    Box(
        modifier = Modifier
            .fillMaxWidthOrIcon(showLabel)
            .then(
                if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier,
            )
            .tvFocusOutline(interaction, itemShape, borderWidth = 2.dp)
            .clip(itemShape)
            .background(background)
            // clickable only — never a separate focusable() before it, which would swallow D-pad OK.
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = if (showLabel) Alignment.CenterStart else Alignment.Center,
    ) {
        if (showLabel) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 6.dp)
                    .width(3.dp)
                    .height(indicatorHeight)
                    .graphicsLayer { alpha = indicatorAlpha }
                    .clip(RoundedCornerShape(999.dp))
                    .background(tokens.colors.accent),
            )
        }

        Row(
            modifier = Modifier
                .then(
                    if (showLabel) {
                        Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 14.dp, top = 11.dp, bottom = 11.dp)
                    } else {
                        Modifier.padding(10.dp)
                    },
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (showLabel) Arrangement.spacedBy(12.dp) else Arrangement.Center,
        ) {
            Box(
                modifier = Modifier.size(26.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (selected) tab.icon else tab.unselectedIcon,
                    contentDescription = stringResource(tab.labelRes),
                    tint = iconTint,
                    modifier = Modifier.size(22.dp),
                )
                if (!showLabel) {
                    NavigationUpdateBadge(
                        count = badgeCount,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = 5.dp, y = (-4).dp),
                    )
                }
            }

            if (showLabel) {
                Text(
                    text = stringResource(tab.labelRes),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = labelTint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (badgeCount > 0) {
                    NavigationUpdateBadge(count = badgeCount)
                }
            }
        }
    }
}

private fun Modifier.fillMaxWidthOrIcon(showLabel: Boolean): Modifier =
    if (showLabel) then(Modifier.fillMaxWidth()) else then(Modifier.size(48.dp))

private val COLLAPSED_WIDTH = 72.dp
private val EXPANDED_WIDTH = 220.dp
