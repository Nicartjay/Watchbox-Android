package space.nicart.watchbox.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import space.nicart.watchbox.R
import space.nicart.watchbox.core.ui.LocalLayoutMetrics
import space.nicart.watchbox.core.ui.LocalPosterScale
import space.nicart.watchbox.core.ui.WbTokens
import space.nicart.watchbox.core.ui.adaptiveFocus
import space.nicart.watchbox.core.ui.wb
import space.nicart.watchbox.domain.AnimeCard

/**
 * Poster rails and cards.
 *
 * Metrics are taken from NuvioMobile `core/ui/ShelfComponents.kt` and
 * `PosterCardStyleRepository.kt`:
 *   width 126dp, height 189dp (3:2), corner radius 12dp, item spacing 10dp,
 *   header-to-row gap 10dp.
 */
object PosterMetrics {
    val Width: Dp = 136.dp
    val Height: Dp = 212.dp
    val CornerRadius: Dp = 12.dp
    val ItemSpacing: Dp = 10.dp
    val HeaderGap: Dp = 10.dp

    /** Tall cinema portrait poster aspect (width / height ≈ 2:3.12). */
    const val PORTRAIT_ASPECT = 0.64f
    const val LANDSCAPE_ASPECT = 1.77f

    /** Landscape resume card width. */
    val LandscapeWidth: Dp = 126.dp * (180f / 110f)
}

/** Section horizontal padding by width (`HomeSectionLayout.kt:6-12`). */
@Composable
fun sectionHorizontalPadding(maxWidth: Dp): Dp {
    val metrics = LocalLayoutMetrics.current
    if (metrics.isTv) return metrics.screenPadding

    return when {
        maxWidth >= 1440.dp -> 32.dp
        maxWidth >= 1024.dp -> 28.dp
        maxWidth >= 768.dp -> 24.dp
        maxWidth >= 600.dp -> 20.dp
        else -> 16.dp
    }
}

/**
 * A titled horizontal rail (`NuvioShelfSection`).
 *
 * Row content padding equals the section padding so items bleed to the screen
 * edge while scrolling.
 */
@Composable
fun <T> WbShelfSection(
    title: String,
    items: List<T>,
    key: (T) -> Any,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 16.dp,
    itemSpacing: Dp = PosterMetrics.ItemSpacing,
    badge: String? = null,
    leadingContent: (@Composable () -> Unit)? = null,
    onViewAll: (() -> Unit)? = null,
    itemContent: @Composable (T) -> Unit,
) {
    if (items.isEmpty()) return

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(PosterMetrics.HeaderGap),
    ) {
        WbShelfHeader(
            title = title,
            badge = badge,
            leadingContent = leadingContent,
            onViewAll = onViewAll,
            modifier = Modifier.padding(horizontal = horizontalPadding),
        )

        LazyRow(
            contentPadding = PaddingValues(horizontal = horizontalPadding),
            horizontalArrangement = Arrangement.spacedBy(itemSpacing),
        ) {
            items(items = items, key = key) { item -> itemContent(item) }
        }
    }
}

/** Section header with leading accent bar (or custom leading slot), optional badge, and View all button. */
@Composable
fun WbShelfHeader(
    title: String,
    modifier: Modifier = Modifier,
    badge: String? = null,
    leadingContent: (@Composable () -> Unit)? = null,
    onViewAll: (() -> Unit)? = null,
) {
    val tokens = MaterialTheme.wb
    val actionShape = RoundedCornerShape(10.dp)

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (leadingContent != null) {
            leadingContent()
        } else {
            Box(
                modifier = Modifier
                    .width(3.5.dp)
                    .height(18.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(tokens.colors.accent),
            )
        }

        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.2).sp,
                color = tokens.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )

            badge?.takeIf { it.isNotBlank() }?.let { tag ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(tokens.colors.surfaceCard)
                        .border(1.dp, tokens.colors.borderSubtle, RoundedCornerShape(6.dp))
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = tag,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = tokens.colors.textMuted,
                        maxLines = 1,
                    )
                }
            }
        }

        if (onViewAll != null) {
            Row(
                modifier = Modifier
                    .clip(actionShape)
                    .background(tokens.colors.surfaceCard)
                    .border(1.dp, tokens.colors.borderSubtle, actionShape)
                    .combinedClickable(onClick = onViewAll)
                    .padding(start = 10.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = stringResource(R.string.action_view_all),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.colors.accent,
                    maxLines = 1,
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = tokens.colors.accent,
                    modifier = Modifier.size(16.dp),
                )
            }
        } else {
            // Keeps row header height consistent across sections with and without View all.
            Box(modifier = Modifier.height(28.dp).alpha(0f))
        }
    }
}

/**
 * A poster card (`NuvioPosterCard`).
 *
 * Column of bordered artwork + title + optional subtitle, with watched tick,
 * optional TMDB rating tag, and progress strip.
 */
@Composable
fun WbPosterCard(
    card: AnimeCard,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    width: Dp? = PosterMetrics.Width,
    aspectRatio: Float = PosterMetrics.PORTRAIT_ASPECT,
    watched: Boolean = false,
    progress: Float = 0f,
    showLabels: Boolean = true,
    /** Secondary line: usually the source name, or resume position. */
    subtitle: String? = null,
) {
    // Shared with adaptiveFocus so the focus state and the indicator cannot disagree.
    val interaction = remember { MutableInteractionSource() }

    // Applied to the explicit width only. A card in a grid passes width = null and
    // fills its cell, so scaling it here as well would fight the grid's own sizing.
    val posterScale = LocalPosterScale.current
    val scaledWidth = width?.let { it * posterScale }

    val tokens = MaterialTheme.wb
    val cardShape = RoundedCornerShape(PosterMetrics.CornerRadius)

    Column(
        // A null width means "fill whatever the parent gives us", which is what
        // the search/library grids need.
        modifier = if (scaledWidth != null) modifier.width(scaledWidth) else modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(aspectRatio)
                .adaptiveFocus(interaction, cardShape)
                .clip(cardShape)
                .background(tokens.colors.surfaceCard)
                .border(1.dp, tokens.colors.borderSubtle.copy(alpha = 0.72f), cardShape)
                .combinedClickable(
                    interactionSource = interaction,
                    indication = LocalIndication.current,
                    onClick = onClick,
                    onLongClick = onLongClick,
                ),
        ) {
            WbAsyncImage(
                url = card.displayPoster,
                contentDescription = card.title,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                fallbackLabel = card.title,
            )

            card.ratingPercent?.let { percent ->
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(alpha = 0.72f))
                        .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Star,
                        contentDescription = null,
                        tint = tokens.colors.warning,
                        modifier = Modifier.size(11.dp),
                    )
                    Text(
                        text = "$percent%",
                        fontSize = 10.sp,
                        lineHeight = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                    )
                }
            }

            WbWatchedBadge(
                visible = watched,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp),
            )

            if (progress > 0.01f && progress < 0.99f) {
                WbProgressBar(
                    progress = progress,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                )
            }
        }

        if (showLabels) {
            Text(
                text = card.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = tokens.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            subtitle?.takeIf { it.isNotBlank() }?.let { line ->
                Text(
                    text = line,
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Watched tick: 20dp soft-rounded accent square with 12dp check. */
@Composable
fun WbWatchedBadge(visible: Boolean, modifier: Modifier = Modifier) {
    val tokens = MaterialTheme.wb
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier,
    ) {
        Box(
            modifier = Modifier
                .size(WbTokens.Icon.md)
                .clip(RoundedCornerShape(7.dp))
                .background(tokens.colors.accent),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = tokens.colors.onAccent,
                modifier = Modifier.size(12.dp),
            )
        }
    }
}

/** Small soft-rounded tag used for "SOON" / quality corners. */
@Composable
fun WbCornerBadge(text: String, modifier: Modifier = Modifier) {
    val tokens = MaterialTheme.wb
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(tokens.colors.accent),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = tokens.colors.onAccent,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
        )
    }
}

/** 4dp soft-rounded progress strip; track white@28%, fill accent. */
@Composable
fun WbProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    height: Dp = 4.dp,
) {
    val tokens = MaterialTheme.wb
    val barShape = RoundedCornerShape(3.dp)
    Box(
        modifier = modifier
            .height(height)
            .clip(barShape)
            .background(tokens.colors.playerTimelineTrack),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(progress.coerceIn(0f, 1f))
                .height(height)
                .clip(barShape)
                .background(tokens.colors.playerTimelineFill),
        )
    }
}

/**
 * Shimmer placeholder brush (`HomeSkeletonLoading.kt:40-61`):
 * linear gradient [surface, surface@50%, surface] swept 0 -> 1000px over 1200ms.
 */
@Composable
fun rememberShimmerBrush(): Brush {
    val tokens = MaterialTheme.wb
    val transition = rememberInfiniteTransition(label = "shimmer")
    val offset by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1000f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "shimmerOffset",
    )

    return Brush.linearGradient(
        colors = listOf(
            tokens.colors.surface,
            tokens.colors.surface.copy(alpha = 0.5f),
            tokens.colors.surface,
        ),
        start = androidx.compose.ui.geometry.Offset(offset - 500f, 0f),
        end = androidx.compose.ui.geometry.Offset(offset, 0f),
    )
}

/** A single shimmering block. */
@Composable
fun WbSkeletonBlock(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 8.dp,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(cornerRadius))
            .background(rememberShimmerBrush()),
    )
}

/** Placeholder rail: 140x18 title block then four poster blocks. */
@Composable
fun WbSkeletonRow(
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 16.dp,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(PosterMetrics.HeaderGap),
    ) {
        WbSkeletonBlock(
            modifier = Modifier
                .padding(horizontal = horizontalPadding)
                .width(140.dp)
                .height(18.dp),
            cornerRadius = 6.dp,
        )
        Row(
            modifier = Modifier.padding(horizontal = horizontalPadding),
            horizontalArrangement = Arrangement.spacedBy(PosterMetrics.ItemSpacing),
        ) {
            repeat(4) {
                WbSkeletonBlock(
                    modifier = Modifier
                        .width(PosterMetrics.Width)
                        .height(PosterMetrics.Height),
                    cornerRadius = PosterMetrics.CornerRadius,
                )
            }
        }
    }
}
