package space.nicart.watchbox.ui.navigation

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import space.nicart.watchbox.R
import space.nicart.watchbox.core.ui.WbTokens
import space.nicart.watchbox.core.ui.rememberFocusInteraction
import space.nicart.watchbox.core.ui.tvFocusOutline
import space.nicart.watchbox.core.ui.wb
import space.nicart.watchbox.extension.ExtensionUpdateCounts

/**
 * Left navigation rail for TV and large tablets.
 *
 * Collapsed it stays an unobtrusive icon rail over TV artwork; expanded (permanently on
 * wide tablets, or while focused on TV) it transitions into an anchored elevated sidebar
 * with the WatchBox brand mark, soft-rounded active nav tiles with a leading accent
 * indicator bar, inline update counts, and an optional bottom source switcher slot.
 */
@Composable
fun WbNavigationRail(
    selected: AppTab,
    onSelect: (AppTab) -> Unit,
    modifier: Modifier = Modifier,
    expanded: Boolean = false,
    updateCounts: ExtensionUpdateCounts = ExtensionUpdateCounts(),
    tabs: List<AppTab> = appTabs(showShortReels = false),
    /**
     * Optional content pinned to the bottom of the rail.
     *
     * A slot rather than a source parameter: the rail is shared with the tablet layout,
     * which has no such concept, and the TV source picker needs the rail's expanded
     * state to decide whether to show its label.
     */
    footer: (@Composable (expanded: Boolean) -> Unit)? = null,
) {
    val tokens = MaterialTheme.wb

    val width by animateDpAsState(
        targetValue = if (expanded) EXPANDED_WIDTH else COLLAPSED_WIDTH,
        animationSpec = tween(180, easing = WbTokens.Motion.standard),
        label = "railWidth",
    )
    val panelAlpha by animateFloatAsState(
        targetValue = if (expanded) 1f else 0f,
        animationSpec = tween(180),
        label = "railPanelAlpha",
    )

    Box(
        modifier = modifier
            .width(width)
            .fillMaxHeight()
            // Translucent scrim when collapsed so hero artwork breathes through.
            .background(
                Brush.horizontalGradient(
                    0f to tokens.colors.background.copy(alpha = 0.90f),
                    0.72f to tokens.colors.background.copy(alpha = 0.56f),
                    1f to Color.Transparent,
                ),
            )
            // Elevated sidebar surface smoothly fades in while expanded.
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        tokens.colors.surface.copy(alpha = 0.96f * panelAlpha),
                        tokens.colors.background.copy(alpha = 0.96f * panelAlpha),
                    ),
                ),
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 18.dp),
            horizontalAlignment = if (expanded) Alignment.Start else Alignment.CenterHorizontally,
        ) {
            RailBrandHeader(expanded = expanded)

            Spacer(Modifier.height(14.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(tokens.colors.borderSubtle.copy(alpha = if (expanded) 0.70f else 0.35f)),
            )

            Spacer(Modifier.height(16.dp))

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
                        onClick = { onSelect(tab) },
                    )
                }
            }

            if (footer != null) {
                Spacer(Modifier.weight(1f))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(tokens.colors.borderSubtle.copy(alpha = if (expanded) 0.70f else 0.35f)),
                )
                Spacer(Modifier.height(12.dp))
                footer(expanded)
            }
        }

        // Crisp right-edge hairline anchors the expanded sidebar against content.
        if (panelAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .width(1.dp)
                    .background(tokens.colors.borderSubtle.copy(alpha = 0.75f * panelAlpha)),
            )
        }
    }
}

@Composable
private fun RailBrandHeader(expanded: Boolean) {
    val tokens = MaterialTheme.wb
    val emblemShape = RoundedCornerShape(10.dp)

    Row(
        modifier = Modifier
            .then(if (expanded) Modifier.fillMaxWidth().padding(horizontal = 4.dp) else Modifier.width(48.dp))
            .height(40.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (expanded) Arrangement.spacedBy(11.dp) else Arrangement.Center,
    ) {
        Image(
            painter = painterResource(R.drawable.ic_watchbox_brand),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(38.dp),
        )

        if (expanded) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.3).sp,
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
    onClick: () -> Unit,
) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()
    val isFocused by interaction.collectIsFocusedAsState()
    val itemShape = RoundedCornerShape(12.dp)

    val background by animateColorAsState(
        targetValue = when {
            selected -> tokens.colors.accent.copy(alpha = 0.16f)
            isFocused -> tokens.colors.overlayHover
            else -> Color.Transparent
        },
        animationSpec = tween(150),
        label = "railItemBg",
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            selected -> tokens.colors.accent.copy(alpha = 0.42f)
            isFocused -> tokens.colors.borderDefault.copy(alpha = 0.85f)
            else -> Color.Transparent
        },
        animationSpec = tween(150),
        label = "railItemBorder",
    )
    val iconTint by animateColorAsState(
        targetValue = when {
            selected -> tokens.colors.accent
            isFocused -> tokens.colors.textPrimary
            else -> tokens.colors.textMuted
        },
        animationSpec = tween(150),
        label = "railIconTint",
    )
    val labelTint by animateColorAsState(
        targetValue = when {
            selected -> tokens.colors.textPrimary
            isFocused -> tokens.colors.textPrimary
            else -> tokens.colors.textSecondary
        },
        animationSpec = tween(150),
        label = "railLabelTint",
    )
    val indicatorHeight by animateDpAsState(
        targetValue = if (selected) 20.dp else 0.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "railIndicatorHeight",
    )
    val indicatorAlpha by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = tween(150),
        label = "railIndicatorAlpha",
    )

    Box(
        modifier = Modifier
            .fillMaxWidthOrIcon(showLabel)
            .tvFocusOutline(interaction, itemShape)
            .clip(itemShape)
            .background(background)
            .border(1.dp, borderColor, itemShape)
            // clickable only - no separate focusable(). clickable already makes the
            // node focusable, and adding focusable() *before* it inserts a focus
            // target that consumes the D-pad centre key before clickable can act on
            // it, so pressing OK moved focus instead of selecting the tab.
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = if (showLabel) Alignment.CenterStart else Alignment.Center,
    ) {
        // Leading vertical accent bar marks the active destination clearly.
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 3.dp)
                .width(3.dp)
                .height(indicatorHeight)
                .graphicsLayer { alpha = indicatorAlpha }
                .clip(RoundedCornerShape(2.dp))
                .background(tokens.colors.accent),
        )

        Row(
            modifier = Modifier
                .then(
                    if (showLabel) {
                        Modifier
                            .fillMaxWidth()
                            .padding(start = 13.dp, end = 12.dp, top = 11.dp, bottom = 11.dp)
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
                    modifier = Modifier.size(23.dp),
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
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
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

/** Square while collapsed, full width once labels are shown. */
private fun Modifier.fillMaxWidthOrIcon(showLabel: Boolean): Modifier =
    if (showLabel) then(Modifier.fillMaxWidth()) else then(Modifier.size(48.dp))

private val COLLAPSED_WIDTH = 72.dp
private val EXPANDED_WIDTH = 220.dp
