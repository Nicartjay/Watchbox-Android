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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import space.nicart.watchbox.R
import space.nicart.watchbox.core.ui.DisplayFont
import space.nicart.watchbox.core.ui.GlassVariant
import space.nicart.watchbox.core.ui.LocalLayoutMetrics
import space.nicart.watchbox.core.ui.LocalPosterScale
import space.nicart.watchbox.core.ui.LocalReduceMotion
import space.nicart.watchbox.core.ui.WbMotion
import space.nicart.watchbox.core.ui.WbTokens
import space.nicart.watchbox.core.ui.adaptiveFocus
import space.nicart.watchbox.core.ui.adaptiveTextFocus
import space.nicart.watchbox.core.ui.cinemaPressScale
import space.nicart.watchbox.core.ui.cinemaSharedElement
import space.nicart.watchbox.core.ui.liquidGlass
import space.nicart.watchbox.core.ui.tvParallaxContent
import space.nicart.watchbox.core.ui.wb
import space.nicart.watchbox.core.ui.wbType
import space.nicart.watchbox.data.local.WatchHistoryEntry
import space.nicart.watchbox.domain.AnimeCard

/**
 * Borderless Hybrid Cinema poster rails, ranked Top-10 cards, 16:9 Continue Watching cards,
 * and Disney+ inspired Brand-Hub tiles.
 */
object PosterMetrics {
    val Width: Dp = 122.dp
    val Height: Dp = 180.dp
    val CornerRadius: Dp = 12.dp
    val ItemSpacing: Dp = 11.dp
    val HeaderGap: Dp = 10.dp

    const val PORTRAIT_ASPECT = 0.68f
    const val LANDSCAPE_ASPECT = 1.77f

    /** Landscape resume card width. */
    val LandscapeWidth: Dp = 126.dp * (180f / 110f)
}

/** Section horizontal padding by width. */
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
 * A titled horizontal cinema rail.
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

/**
 * Ranked variant of [WbShelfSection] passing the 1-based rank index for Netflix Top-10 shelves.
 */
@Composable
fun <T> WbRankedShelfSection(
    title: String,
    items: List<T>,
    key: (T) -> Any,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 16.dp,
    leadingContent: (@Composable () -> Unit)? = null,
    onViewAll: (() -> Unit)? = null,
    itemContent: @Composable (rank: Int, item: T) -> Unit,
) {
    if (items.isEmpty()) return

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(PosterMetrics.HeaderGap),
    ) {
        WbShelfHeader(
            title = title,
            leadingContent = leadingContent,
            onViewAll = onViewAll,
            modifier = Modifier.padding(horizontal = horizontalPadding),
        )

        LazyRow(
            contentPadding = PaddingValues(horizontal = horizontalPadding),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            itemsIndexed(items = items, key = { _, item -> key(item) }) { index, item ->
                itemContent(index + 1, item)
            }
        }
    }
}

/**
 * Apple TV / Disney+ editorial shelf header: bold clean title with optional frameless source
 * emblem and inline chevron `›` cue (48dp minimum touch height when tappable).
 */
@Composable
fun WbShelfHeader(
    title: String,
    modifier: Modifier = Modifier,
    badge: String? = null,
    leadingContent: (@Composable () -> Unit)? = null,
    onViewAll: (() -> Unit)? = null,
) {
    val tokens = MaterialTheme.wb
    val interaction = remember { MutableInteractionSource() }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 36.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (leadingContent != null) {
            leadingContent()
        }

        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(
                fontSize = 18.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.2).sp,
            ),
            color = tokens.colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )

        if (onViewAll != null) {
            val pillShape = RoundedCornerShape(999.dp)
            Box(
                modifier = Modifier
                    .defaultMinSize(minHeight = 40.dp)
                    .adaptiveTextFocus(interaction, pillShape)
                    .clip(pillShape)
                    .clickable(
                        interactionSource = interaction,
                        indication = LocalIndication.current,
                        onClick = onViewAll,
                    )
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Text(
                    text = stringResource(R.string.home_see_all),
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Normal,
                    ),
                    color = tokens.colors.textSecondary,
                    maxLines = 1,
                )
            }
        } else {
            badge?.takeIf { it.isNotBlank() }?.let { tag ->
                Text(
                    text = tag,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    color = tokens.colors.textMuted,
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * Cinevia editorial poster card: borderless rounded artwork with a rich dark bottom scrim,
 * Playfair Display serif title overlaid inside the card, and a quiet single-line caption below.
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
    /** Optional shared element key base for poster-to-detail hero morph. */
    sharedElementKey: String? = null,
    /** Secondary caption below the poster: genre, year, or source name. */
    subtitle: String? = null,
    /** Optional FocusRequester attached directly to the poster box for back-focus restoration. */
    posterFocusRequester: FocusRequester? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val posterScale = LocalPosterScale.current
    val scaledWidth = width?.let { it * posterScale }
    val tokens = MaterialTheme.wb
    val cardShape = RoundedCornerShape(PosterMetrics.CornerRadius)
    val caption = subtitle?.takeIf { it.isNotBlank() }
        ?: card.genres.firstOrNull()?.takeIf { it.isNotBlank() }
        ?: card.sourceName.takeIf { it.isNotBlank() }

    Column(
        modifier = if (scaledWidth != null) modifier.width(scaledWidth) else modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        val artworkModifier = Modifier
            .fillMaxWidth()
            .aspectRatio(aspectRatio)
            .then(
                if (posterFocusRequester != null) {
                    Modifier.focusRequester(posterFocusRequester)
                } else {
                    Modifier
                },
            )
            .adaptiveFocus(interaction, cardShape)
            .cinemaPressScale(interaction)
            .then(
                if (sharedElementKey != null) {
                    Modifier.cinemaSharedElement(sharedElementKey, clipShape = cardShape)
                } else {
                    Modifier
                },
            )
            .clip(cardShape)
            .background(tokens.colors.surfaceContainerLow)
            .combinedClickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
                onLongClick = onLongClick,
            )

        Box(modifier = artworkModifier) {
            WbAsyncImage(
                url = card.displayPoster,
                contentDescription = card.title,
                modifier = Modifier
                    .fillMaxSize()
                    .tvParallaxContent(interaction),
                contentScale = ContentScale.Crop,
                fallbackLabel = card.title,
            )

            WbWatchedBadge(
                visible = watched,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp),
            )

            if (progress > 0.01f && progress < 0.99f) {
                WbProgressBar(
                    progress = progress,
                    height = 3.dp,
                    flush = true,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth(),
                )
            }
        }

        if (showLabels) {
            Text(
                text = card.title,
                style = MaterialTheme.wbType.editorialCardTitle,
                color = tokens.colors.textPrimary,
                minLines = 2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 2.dp),
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .height(16.dp)
                    .padding(horizontal = 2.dp),
            ) {
                if (card.rating > 0.0) {
                    Icon(
                        imageVector = Icons.Rounded.Star,
                        contentDescription = null,
                        tint = tokens.colors.warning,
                        modifier = Modifier.size(12.dp),
                    )
                    Text(
                        text = String.format(java.util.Locale.US, "%.1f", card.rating),
                        style = MaterialTheme.wbType.tabularSm.copy(
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = tokens.colors.warning,
                        maxLines = 1,
                    )
                }
                if (caption != null) {
                    Text(
                        text = caption,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 11.5.sp,
                            lineHeight = 14.sp,
                        ),
                        color = tokens.colors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * Netflix-style Top 10 Ranked Poster card: monumental outlined rank numeral nestled beside
 * and slightly tucked under the left edge of the borderless `2:3` poster.
 */
@Composable
fun WbRankedPosterCard(
    rank: Int,
    card: AnimeCard,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    posterWidth: Dp = 122.dp,
    sharedElementKey: String? = null,
) {
    val tokens = MaterialTheme.wb
    val posterScale = LocalPosterScale.current
    val scaledWidth = posterWidth * posterScale
    val posterHeight = scaledWidth / PosterMetrics.PORTRAIT_ASPECT
    val rankSlotWidth = if (rank >= 10) 54.dp * posterScale else 40.dp * posterScale
    val totalWidth = scaledWidth + rankSlotWidth - 14.dp
    val interaction = remember { MutableInteractionSource() }
    val cardShape = RoundedCornerShape(PosterMetrics.CornerRadius)
    val fontSize = (78f * posterScale).sp

    Column(
        modifier = modifier.width(totalWidth),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(posterHeight),
        ) {
            // Monumental outlined + dark-filled numeral anchored at bottom-start
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(bottom = 2.dp),
            ) {
                val numeralStyle = TextStyle(
                    fontFamily = DisplayFont,
                    fontSize = fontSize,
                    lineHeight = fontSize,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-4).sp,
                )
                // Crisp outer stroke
                Text(
                    text = rank.toString(),
                    style = numeralStyle.copy(
                        drawStyle = Stroke(width = 5f, join = StrokeJoin.Round),
                    ),
                    color = tokens.colors.borderStrong,
                    maxLines = 1,
                )
                // Deep obsidian interior
                Text(
                    text = rank.toString(),
                    style = numeralStyle,
                    color = tokens.colors.background,
                    maxLines = 1,
                )
            }

            // Borderless poster slightly overlapping the numeral's right edge
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .width(scaledWidth)
                    .height(posterHeight)
                    .adaptiveFocus(interaction, cardShape)
                    .cinemaPressScale(interaction)
                    .shadow(
                        elevation = 12.dp,
                        shape = cardShape,
                        ambientColor = Color.Black.copy(alpha = 0.8f),
                        spotColor = Color.Black.copy(alpha = 0.9f),
                    )
                    .then(
                        if (sharedElementKey != null) {
                            Modifier.cinemaSharedElement(sharedElementKey, clipShape = cardShape)
                        } else {
                            Modifier
                        },
                    )
                    .clip(cardShape)
                    .background(tokens.colors.surfaceContainerLow)
                    .clickable(
                        interactionSource = interaction,
                        indication = LocalIndication.current,
                        onClick = onClick,
                    ),
            ) {
                WbAsyncImage(
                    url = card.displayPoster,
                    contentDescription = card.title,
                    contentScale = ContentScale.Crop,
                    fallbackLabel = card.title,
                    modifier = Modifier
                        .fillMaxSize()
                        .tvParallaxContent(interaction),
                )
            }
        }

        Text(
            text = card.title,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = tokens.colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.End)
                .width(scaledWidth),
        )
    }
}

/**
 * Apple TV / Netflix 16:9 widescreen Continue Watching card: borderless artwork, subtle bottom
 * vignette, circular frosted glass Play icon, flush bottom progress track, and clean two-line caption.
 */
@Composable
fun WbContinueCard(
    entry: WatchHistoryEntry,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = 232.dp,
    backdropUrl: String? = null,
) {
    val tokens = MaterialTheme.wb
    val interaction = remember { MutableInteractionSource() }
    val posterScale = LocalPosterScale.current
    val scaledWidth = width * posterScale
    val cardHeight = scaledWidth / PosterMetrics.LANDSCAPE_ASPECT
    val cardShape = RoundedCornerShape(WbTokens.Radius.landscapeCard)
    val percent = (entry.progress * 100f).toInt().coerceIn(1, 99)

    Column(
        modifier = modifier.width(scaledWidth),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(cardHeight)
                .adaptiveFocus(interaction, cardShape)
                .cinemaPressScale(interaction)
                .shadow(
                    elevation = 8.dp,
                    shape = cardShape,
                    ambientColor = Color.Black.copy(alpha = 0.65f),
                    spotColor = Color.Black.copy(alpha = 0.75f),
                )
                .clip(cardShape)
                .background(tokens.colors.surfaceContainerLow)
                .combinedClickable(
                    interactionSource = interaction,
                    indication = LocalIndication.current,
                    onClick = onClick,
                    onLongClick = onLongClick,
                ),
        ) {
            WbAsyncImage(
                url = backdropUrl ?: entry.posterUrl,
                contentDescription = entry.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .tvParallaxContent(interaction),
                fallbackLabel = entry.title,
            )

            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(cardHeight * 0.56f)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f)),
                        ),
                    ),
            )

            // Circular dark translucent Play control centered on the 16:9 still
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.56f))
                    .border(0.75.dp, Color.White.copy(alpha = 0.24f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
            }

            WbProgressBar(
                progress = entry.progress,
                height = 3.dp,
                flush = true,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(),
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = entry.title,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                ),
                color = tokens.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val meta = listOfNotNull(
                entry.episodeLabel.takeIf { it.isNotBlank() },
                "$percent%",
            ).joinToString(" · ")
            if (meta.isNotBlank()) {
                Text(
                    text = meta,
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Disney+ Brand-Hub style source selector card with subtle radial specular glow.
 */
@Composable
fun WbSourceHubTile(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leading: @Composable (Color) -> Unit,
) {
    val tokens = MaterialTheme.wb
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(999.dp)
    val contentTint = if (selected) tokens.colors.onAccent else tokens.colors.textSecondary

    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 40.dp)
            .cinemaPressScale(interaction, pressedScale = 0.96f)
            .clip(shape)
            .background(if (selected) tokens.colors.accent else Color.Transparent)
            .then(
                if (!selected) {
                    Modifier.border(
                        width = 1.dp,
                        color = tokens.colors.borderDefault,
                        shape = shape,
                    )
                } else {
                    Modifier
                },
            )
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            leading(contentTint)
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                ),
                color = contentTint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Watched tick: circular crisp accent badge with white checkmark. */
@Composable
fun WbWatchedBadge(visible: Boolean, modifier: Modifier = Modifier) {
    val tokens = MaterialTheme.wb
    val reduceMotion = LocalReduceMotion.current
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(WbMotion.orSnap(reduceMotion, WbMotion.fastEffects())),
        exit = fadeOut(WbMotion.orSnap(reduceMotion, WbMotion.fastEffects())),
        modifier = modifier,
    ) {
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
                modifier = Modifier.size(12.dp),
            )
        }
    }
}

/** Small pill corner tag used for "SOON" / quality indicators. */
@Composable
fun WbCornerBadge(text: String, modifier: Modifier = Modifier) {
    val tokens = MaterialTheme.wb
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(tokens.colors.accent),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = tokens.colors.onAccent,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

/** Sleek playback progress strip; flush rectangular edge when inside artwork, rounded pill otherwise. */
@Composable
fun WbProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    height: Dp = 3.5.dp,
    flush: Boolean = false,
) {
    val tokens = MaterialTheme.wb
    val barShape = if (flush) RoundedCornerShape(0.dp) else RoundedCornerShape(999.dp)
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
 * Smooth cinema skeleton shimmer brush that respects [LocalReduceMotion].
 */
@Composable
fun rememberShimmerBrush(): Brush {
    val tokens = MaterialTheme.wb
    val reduceMotion = LocalReduceMotion.current

    if (reduceMotion) {
        return Brush.linearGradient(
            colors = listOf(
                tokens.colors.surfaceContainerLow,
                tokens.colors.surfaceContainerLow,
            ),
        )
    }

    val transition = rememberInfiniteTransition(label = "shimmer")
    val offset by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1000f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1350, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "shimmerOffset",
    )

    return Brush.linearGradient(
        colors = listOf(
            tokens.colors.surfaceContainerLow,
            tokens.colors.surfaceContainerHigh,
            tokens.colors.surfaceContainerLow,
        ),
        start = Offset(offset - 500f, 0f),
        end = Offset(offset, 260f),
    )
}

/** A single shimmering block. */
@Composable
fun WbSkeletonBlock(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = PosterMetrics.CornerRadius,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(cornerRadius))
            .background(rememberShimmerBrush()),
    )
}

/** Placeholder cinema rail: editorial header block then four borderless poster blocks. */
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
                .width(156.dp)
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
