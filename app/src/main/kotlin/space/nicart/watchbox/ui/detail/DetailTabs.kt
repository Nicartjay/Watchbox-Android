package space.nicart.watchbox.ui.detail

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.OndemandVideo
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import space.nicart.watchbox.R
import space.nicart.watchbox.core.ui.adaptiveFocus
import space.nicart.watchbox.core.ui.rememberFocusInteraction
import space.nicart.watchbox.core.ui.wb
import space.nicart.watchbox.data.remote.ProviderKind
import space.nicart.watchbox.data.remote.TmdbExtras
import space.nicart.watchbox.data.remote.TmdbProvider
import space.nicart.watchbox.data.remote.TmdbReview
import space.nicart.watchbox.data.remote.TmdbVideo
import space.nicart.watchbox.ui.components.WbAsyncImage

/** Which list the detail page is showing beneath the synopsis. */
enum class DetailTab { EPISODES, VIDEOS }

/** One block of episodes, for titles long enough that a single list is unusable. */
data class EpisodeRange(val label: String, val fromIndex: Int, val toIndex: Int)

/**
 * Splits [count] episodes into blocks of [size], or returns empty when it is not worth it.
 */
fun episodeRanges(
    count: Int,
    size: Int = EPISODE_RANGE_SIZE,
    shortReels: Boolean = false,
): List<EpisodeRange> {
    if (shortReels || count <= size) return emptyList()

    return (0 until count step size).map { start ->
        val end = (start + size - 1).coerceAtMost(count - 1)
        EpisodeRange(
            label = "${start + 1}-${end + 1}",
            fromIndex = start,
            toIndex = end,
        )
    }
}

/** How many episodes go in one block, and the threshold for offering blocks at all. */
const val EPISODE_RANGE_SIZE = 50

/** Soft-rounded segmented tab strip for Episodes and Trailers/Videos. */
@Composable
fun DetailTabRow(
    selected: DetailTab,
    showVideos: Boolean,
    videoCount: Int,
    onSelect: (DetailTab) -> Unit,
    horizontalPadding: Dp,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        DetailTabChip(
            label = stringResource(R.string.detail_episodes),
            icon = Icons.Rounded.VideoLibrary,
            selected = selected == DetailTab.EPISODES,
            onClick = { onSelect(DetailTab.EPISODES) },
        )

        if (showVideos) {
            DetailTabChip(
                label = stringResource(R.string.detail_videos_count, videoCount),
                icon = Icons.Rounded.OndemandVideo,
                selected = selected == DetailTab.VIDEOS,
                onClick = { onSelect(DetailTab.VIDEOS) },
            )
        }
    }
}

@Composable
private fun DetailTabChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    icon: ImageVector? = null,
) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()
    val chipShape = RoundedCornerShape(10.dp)

    val bg by animateColorAsState(
        targetValue = if (selected) tokens.colors.accent.copy(alpha = 0.18f) else tokens.colors.surfaceCard,
        animationSpec = tween(160),
        label = "detailTabBg",
    )
    val border by animateColorAsState(
        targetValue = if (selected) tokens.colors.accent.copy(alpha = 0.48f) else tokens.colors.borderSubtle,
        animationSpec = tween(160),
        label = "detailTabBorder",
    )
    val textColor by animateColorAsState(
        targetValue = if (selected) tokens.colors.textPrimary else tokens.colors.textSecondary,
        animationSpec = tween(160),
        label = "detailTabText",
    )
    val iconColor by animateColorAsState(
        targetValue = if (selected) tokens.colors.accent else tokens.colors.textMuted,
        animationSpec = tween(160),
        label = "detailTabIcon",
    )

    Row(
        modifier = Modifier
            .adaptiveFocus(interaction, chipShape, scale = false)
            .clip(chipShape)
            .background(bg)
            .border(1.dp, border, chipShape)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconColor,
                modifier = Modifier.size(16.dp),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = textColor,
        )
    }
}

/** Range chips, shown only when [ranges] is non-empty. */
@Composable
fun EpisodeRangeRow(
    ranges: List<EpisodeRange>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    horizontalPadding: Dp,
    modifier: Modifier = Modifier,
) {
    if (ranges.isEmpty()) return

    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = horizontalPadding),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ranges.forEachIndexed { index, range ->
            DetailTabChip(
                label = range.label,
                selected = index == selectedIndex,
                onClick = { onSelect(index) },
            )
        }
    }
}

/** Trailer rail with bordered 16:9 cards and soft-rounded accent play tiles. */
@Composable
fun VideoRail(
    videos: List<TmdbVideo>,
    onOpen: (TmdbVideo) -> Unit,
    horizontalPadding: Dp,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = horizontalPadding),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(videos.size) { index ->
            VideoCard(video = videos[index], onClick = { onOpen(videos[index]) })
        }
    }
}

@Composable
private fun VideoCard(video: TmdbVideo, onClick: () -> Unit) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()
    val cardShape = RoundedCornerShape(12.dp)
    val playShape = RoundedCornerShape(10.dp)
    val tagShape = RoundedCornerShape(6.dp)

    Column(
        modifier = Modifier
            .width(VIDEO_CARD_WIDTH)
            .adaptiveFocus(interaction, cardShape, scale = false)
            .clip(cardShape)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(cardShape)
                .background(tokens.colors.surfaceCard)
                .border(1.dp, tokens.colors.borderSubtle, cardShape),
        ) {
            WbAsyncImage(
                url = video.thumbnailUrl,
                contentDescription = video.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.35f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.62f),
                        ),
                    ),
            )

            if (video.type.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .clip(tagShape)
                        .background(Color.Black.copy(alpha = 0.72f))
                        .border(1.dp, Color.White.copy(alpha = 0.14f), tagShape)
                        .padding(horizontal = 7.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = video.type.uppercase(),
                        fontSize = 9.5.sp,
                        lineHeight = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                    )
                }
            }

            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(42.dp)
                    .clip(playShape)
                    .background(tokens.colors.accent.copy(alpha = 0.94f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = tokens.colors.onAccent,
                    modifier = Modifier.size(26.dp),
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        Text(
            text = video.name,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = tokens.colors.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private val VIDEO_CARD_WIDTH = 248.dp

/** Framed streaming availability card in the viewer's own country. */
@Composable
fun ProviderSection(
    extras: TmdbExtras,
    isTablet: Boolean,
    horizontalPadding: Dp,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.wb
    val cardShape = RoundedCornerShape(14.dp)

    val watch = extras.providers.filter {
        it.kind == ProviderKind.STREAM || it.kind == ProviderKind.FREE
    }
    val buy = extras.providers.filter {
        it.kind == ProviderKind.RENT || it.kind == ProviderKind.BUY
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding)
            .clip(cardShape)
            .background(tokens.colors.surfaceCard)
            .border(1.dp, tokens.colors.borderSubtle, cardShape)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            DetailSectionTitle(
                title = stringResource(R.string.detail_where_to_watch),
                isTablet = isTablet,
            )

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(tokens.colors.surfaceElevated)
                    .border(1.dp, tokens.colors.borderSubtle, RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            ) {
                Text(
                    text = stringResource(R.string.detail_provider_country, extras.providerCountry),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.colors.textSecondary,
                )
            }
        }

        if (watch.isNotEmpty()) {
            ProviderRow(
                label = stringResource(R.string.provider_column_watch),
                providers = watch,
            )
        }
        if (buy.isNotEmpty()) {
            ProviderRow(
                label = stringResource(R.string.provider_column_buy),
                providers = buy,
            )
        }
    }
}

@Composable
private fun ProviderRow(
    label: String,
    providers: List<TmdbProvider>,
) {
    val tokens = MaterialTheme.wb
    val logoShape = RoundedCornerShape(10.dp)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = label.uppercase(),
            fontSize = 10.sp,
            lineHeight = 12.sp,
            letterSpacing = 0.7.sp,
            fontWeight = FontWeight.Bold,
            color = tokens.colors.textMuted,
            maxLines = 1,
            modifier = Modifier.width(PROVIDER_LABEL_WIDTH),
        )

        providers.take(MAX_PROVIDERS_PER_ROW).forEach { provider ->
            Box(
                modifier = Modifier
                    .size(PROVIDER_LOGO_SIZE)
                    .clip(logoShape)
                    .background(tokens.colors.surfaceElevated)
                    .border(1.dp, tokens.colors.borderSubtle, logoShape),
            ) {
                WbAsyncImage(
                    url = provider.logoUrl,
                    contentDescription = provider.name,
                    contentScale = ContentScale.Fit,
                    fallbackLabel = provider.name.take(2),
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

/** Bordered TMDB viewer review cards with soft-rounded avatar frames and score tags. */
@Composable
fun ReviewSection(
    reviews: List<TmdbReview>,
    isTablet: Boolean,
    horizontalPadding: Dp,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.wb
    val cardShape = RoundedCornerShape(14.dp)
    val avatarShape = RoundedCornerShape(10.dp)
    val ratingShape = RoundedCornerShape(6.dp)

    Column(modifier = modifier.fillMaxWidth()) {
        DetailSectionTitle(
            title = stringResource(R.string.detail_reviews),
            badge = "${reviews.size}",
            isTablet = isTablet,
            modifier = Modifier
                .padding(horizontal = horizontalPadding)
                .padding(bottom = 12.dp),
        )

        reviews.take(MAX_REVIEWS).forEach { review ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = horizontalPadding)
                    .padding(bottom = 12.dp)
                    .clip(cardShape)
                    .background(tokens.colors.surfaceCard)
                    .border(1.dp, tokens.colors.borderSubtle, cardShape)
                    .padding(14.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(avatarShape)
                            .background(tokens.colors.surfaceElevated)
                            .border(1.dp, tokens.colors.borderSubtle, avatarShape),
                    ) {
                        WbAsyncImage(
                            url = review.avatarUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            fallbackLabel = review.author.take(1).uppercase(),
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    Text(
                        text = review.author,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = tokens.colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )

                    review.rating?.let { rating ->
                        Row(
                            modifier = Modifier
                                .clip(ratingShape)
                                .background(tokens.colors.warning.copy(alpha = 0.14f))
                                .border(1.dp, tokens.colors.warning.copy(alpha = 0.35f), ratingShape)
                                .padding(horizontal = 7.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Star,
                                contentDescription = null,
                                tint = tokens.colors.warning,
                                modifier = Modifier.size(12.dp),
                            )
                            Text(
                                text = "$rating/10",
                                fontSize = 11.sp,
                                lineHeight = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = tokens.colors.warning,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                var expanded by remember(review.content) { mutableStateOf(false) }
                var overflows by remember(review.content) { mutableStateOf(false) }

                Text(
                    text = review.content,
                    style = MaterialTheme.typography.bodySmall.copy(lineHeight = 19.sp),
                    color = tokens.colors.textSecondary,
                    maxLines = if (expanded) Int.MAX_VALUE else MAX_REVIEW_LINES,
                    overflow = TextOverflow.Ellipsis,
                    onTextLayout = { layout ->
                        if (!expanded) overflows = layout.hasVisualOverflow
                    },
                    modifier = Modifier.animateContentSize(),
                )

                if (overflows) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = if (expanded) {
                            stringResource(R.string.review_show_less)
                        } else {
                            stringResource(R.string.review_show_more)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = tokens.colors.accent,
                        modifier = Modifier.clickable { expanded = !expanded },
                    )
                }
            }
        }
    }
}

private val PROVIDER_LOGO_SIZE = 44.dp
private val PROVIDER_LABEL_WIDTH = 56.dp
private const val MAX_PROVIDERS_PER_ROW = 12
private const val MAX_REVIEWS = 3
private const val MAX_REVIEW_LINES = 6
