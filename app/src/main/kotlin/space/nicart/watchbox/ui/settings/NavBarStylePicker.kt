package space.nicart.watchbox.ui.settings

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import space.nicart.watchbox.core.ui.adaptiveFocus
import space.nicart.watchbox.core.ui.cinemaPressScale
import space.nicart.watchbox.core.ui.rememberFocusInteraction
import space.nicart.watchbox.core.ui.wb
import space.nicart.watchbox.ui.navigation.NavBarStyle

/**
 * Visual picker gallery showing live theme-aware miniature previews for all 11 [NavBarStyle]
 * designs inside Appearance Settings.
 */
@Composable
internal fun NavBarStyleGallery(
    selected: NavBarStyle,
    onSelect: (NavBarStyle) -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val columns = if (maxWidth >= 520.dp) 2 else 1
        val rows = NavBarStyle.entries.chunked(columns)

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            rows.forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    pair.forEach { style ->
                        NavBarStyleCard(
                            style = style,
                            selected = style == selected,
                            onClick = { onSelect(style) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (pair.size < columns) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun NavBarStyleCard(
    style: NavBarStyle,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()
    val cardShape = RoundedCornerShape(16.dp)

    Column(
        modifier = modifier
            .adaptiveFocus(interaction, cardShape, scale = false)
            .cinemaPressScale(interaction)
            .clip(cardShape)
            .background(
                if (selected) tokens.colors.accent.copy(alpha = 0.08f)
                else tokens.colors.surfaceContainerLow,
            )
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) tokens.colors.accent else tokens.colors.borderSubtle,
                shape = cardShape,
            )
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(
                        if (selected) tokens.colors.accent else tokens.colors.surfaceContainerHigh,
                    )
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = style.number,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = if (selected) tokens.colors.onAccent else tokens.colors.textSecondary,
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = style.label,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = tokens.colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = style.subtitle,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                    color = tokens.colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (selected) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(tokens.colors.accent),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = tokens.colors.onAccent,
                        modifier = Modifier.size(13.dp),
                    )
                }
            }
        }

        NavBarStyleMiniPreview(style = style)
    }
}

private data class MiniTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
)

private val MINI_TABS = listOf(
    MiniTab("Home", Icons.Rounded.Home, Icons.Outlined.Home),
    MiniTab("Explore", Icons.Outlined.Explore, Icons.Outlined.Explore),
    MiniTab("History", Icons.Outlined.History, Icons.Outlined.History),
    MiniTab("My Space", Icons.Outlined.BookmarkBorder, Icons.Outlined.BookmarkBorder),
)

@Composable
private fun NavBarStyleMiniPreview(style: NavBarStyle) {
    val tokens = MaterialTheme.wb
    val previewShape = RoundedCornerShape(12.dp)
    val isFloating = style in listOf(
        NavBarStyle.GLASSMORPHISM,
        NavBarStyle.FLOATING_DETACHED,
        NavBarStyle.NEUMORPHISM,
        NavBarStyle.GRADIENT_BOLD,
        NavBarStyle.CURVED_BACKGROUND,
        NavBarStyle.DOCK_IOS,
    )

    val stageModifier = if (style == NavBarStyle.GLASSMORPHISM) {
        Modifier.background(
            Brush.linearGradient(
                listOf(
                    tokens.colors.accent.copy(alpha = 0.42f),
                    Color(0xFF7B3FE4).copy(alpha = 0.35f),
                    Color(0xFFEC4899).copy(alpha = 0.32f),
                ),
            ),
        )
    } else {
        Modifier.background(tokens.colors.background)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(60.dp)
            .clip(previewShape)
            .then(stageModifier)
            .border(0.5.dp, tokens.colors.borderSubtle, previewShape),
        contentAlignment = if (isFloating) Alignment.Center else Alignment.BottomCenter,
    ) {
        when (style) {
            NavBarStyle.CENTER_FAB -> Box(
                modifier = Modifier.fillMaxWidth(),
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
                            .height(38.dp)
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MINI_TABS.take(2).forEachIndexed { idx, tab ->
                            MiniPreviewItem(tab, selected = idx == 0, style = style, modifier = Modifier.weight(1f))
                        }
                        Spacer(Modifier.width(34.dp))
                        MINI_TABS.drop(2).forEach { tab ->
                            MiniPreviewItem(tab, selected = false, style = style, modifier = Modifier.weight(1f))
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .offset(y = (-8).dp)
                        .size(28.dp)
                        .shadow(4.dp, CircleShape, clip = false)
                        .clip(CircleShape)
                        .background(tokens.colors.background)
                        .padding(2.dp)
                        .clip(CircleShape)
                        .background(tokens.colors.accent),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = tokens.colors.onAccent,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }

            else -> {
                val barShape = when (style) {
                    NavBarStyle.DOCK_IOS -> RoundedCornerShape(999.dp)
                    NavBarStyle.GLASSMORPHISM, NavBarStyle.FLOATING_DETACHED -> RoundedCornerShape(16.dp)
                    NavBarStyle.NEUMORPHISM, NavBarStyle.GRADIENT_BOLD, NavBarStyle.CURVED_BACKGROUND -> RoundedCornerShape(14.dp)
                    else -> RoundedCornerShape(0.dp)
                }
                val barBgModifier = when (style) {
                    NavBarStyle.GLASSMORPHISM -> Modifier
                        .background(
                            Brush.verticalGradient(
                                0f to tokens.colors.surfaceElevated.copy(alpha = 0.72f),
                                1f to tokens.colors.surface.copy(alpha = 0.54f),
                            ),
                        )
                        .border(
                            0.75.dp,
                            Brush.verticalGradient(
                                0f to Color.White.copy(alpha = if (tokens.colors.isLight) 0.8f else 0.30f),
                                1f to tokens.colors.borderDefault.copy(alpha = 0.45f),
                            ),
                            barShape,
                        )
                    NavBarStyle.FLOATING_DETACHED -> Modifier
                        .background(tokens.colors.surfaceElevated)
                        .border(0.75.dp, tokens.colors.borderDefault, barShape)
                    NavBarStyle.NEUMORPHISM -> Modifier
                        .background(tokens.colors.surfaceContainerHigh)
                        .border(
                            1.dp,
                            Brush.linearGradient(
                                0f to Color.White.copy(alpha = if (tokens.colors.isLight) 0.9f else 0.2f),
                                1f to Color.Black.copy(alpha = if (tokens.colors.isLight) 0.14f else 0.45f),
                            ),
                            barShape,
                        )
                    NavBarStyle.GRADIENT_BOLD -> Modifier.background(
                        Brush.horizontalGradient(
                            listOf(tokens.colors.accent, Color(0xFF7B3FE4), Color(0xFFEC4899)),
                        ),
                    )
                    NavBarStyle.CURVED_BACKGROUND -> Modifier.background(
                        Brush.linearGradient(
                            listOf(tokens.colors.accent, lerp(tokens.colors.accent, Color(0xFF7C3AED), 0.45f)),
                        ),
                    )
                    NavBarStyle.DOCK_IOS -> Modifier
                        .background(tokens.colors.surfaceElevated.copy(alpha = 0.94f))
                        .border(0.75.dp, tokens.colors.borderDefault, barShape)
                    else -> Modifier.background(tokens.colors.surface)
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (isFloating) Modifier.padding(horizontal = 10.dp) else Modifier)
                        .height(if (isFloating) 42.dp else 44.dp)
                        .then(if (isFloating) Modifier.shadow(4.dp, barShape, clip = false) else Modifier)
                        .clip(barShape)
                        .then(barBgModifier),
                ) {
                    if (!isFloating) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxWidth()
                                .height(0.5.dp)
                                .background(tokens.colors.borderSubtle),
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(if (isFloating) 42.dp else 44.dp)
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MINI_TABS.forEachIndexed { idx, tab ->
                            MiniPreviewItem(
                                tab = tab,
                                selected = idx == 0,
                                style = style,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniPreviewItem(
    tab: MiniTab,
    selected: Boolean,
    style: NavBarStyle,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.wb
    val isBold = style == NavBarStyle.GRADIENT_BOLD || style == NavBarStyle.CURVED_BACKGROUND
    val tint = when {
        isBold && selected -> Color.White
        isBold -> Color.White.copy(alpha = 0.7f)
        selected -> tokens.colors.accent
        else -> tokens.colors.textMuted
    }
    val icon = if (style == NavBarStyle.OUTLINE_ICONS || !selected) tab.unselectedIcon else tab.selectedIcon

    val bgModifier = when {
        selected && style == NavBarStyle.PILL_HIGHLIGHT -> Modifier
            .padding(horizontal = 2.dp, vertical = 3.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(tokens.colors.accent.copy(alpha = 0.16f))
        selected && style == NavBarStyle.NEUMORPHISM -> Modifier
            .padding(horizontal = 2.dp, vertical = 3.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(tokens.colors.accent.copy(alpha = 0.11f))
        selected && style == NavBarStyle.DOCK_IOS -> Modifier
            .padding(horizontal = 2.dp, vertical = 3.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(tokens.colors.accent.copy(alpha = 0.12f))
        else -> Modifier
    }

    Box(
        modifier = modifier.then(bgModifier),
        contentAlignment = Alignment.Center,
    ) {
        if (selected && style == NavBarStyle.TAB_WITH_INDICATOR) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .width(22.dp)
                    .height(2.dp)
                    .background(tokens.colors.accent),
            )
        }
        Column(
            modifier = Modifier.padding(vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = if (selected && style == NavBarStyle.GRADIENT_BOLD) {
                    Modifier
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.22f))
                } else {
                    Modifier
                },
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(if (selected && style == NavBarStyle.GRADIENT_BOLD) 12.dp else 14.dp),
                )
            }
            Text(
                text = tab.label,
                fontSize = 8.sp,
                lineHeight = 9.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = tint,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
            if (selected && style == NavBarStyle.GLASSMORPHISM) {
                Box(
                    modifier = Modifier
                        .size(3.dp)
                        .clip(CircleShape)
                        .background(tokens.colors.accent),
                )
            } else if (selected && style == NavBarStyle.OUTLINE_ICONS) {
                Box(
                    modifier = Modifier
                        .width(10.dp)
                        .height(1.5.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(tokens.colors.accent),
                )
            }
        }
    }
}
