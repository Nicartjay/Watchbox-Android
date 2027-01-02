package space.nicart.watchbox.ui.detail

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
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
import space.nicart.watchbox.core.ui.GlassVariant
import space.nicart.watchbox.core.ui.LocalReduceMotion
import space.nicart.watchbox.core.ui.WbMotion
import space.nicart.watchbox.core.ui.WbTokens
import space.nicart.watchbox.core.ui.adaptiveFocus
import space.nicart.watchbox.core.ui.adaptiveTextFocus
import space.nicart.watchbox.core.ui.cinemaPressScale
import space.nicart.watchbox.core.ui.liquidGlass
import space.nicart.watchbox.core.ui.rememberFocusInteraction
import space.nicart.watchbox.core.ui.tvParallaxContent
import space.nicart.watchbox.core.ui.wb
import space.nicart.watchbox.core.ui.wbType
import space.nicart.watchbox.data.remote.ProviderKind
import space.nicart.watchbox.data.remote.TmdbExtras
import space.nicart.watchbox.data.remote.TmdbReview
import space.nicart.watchbox.data.remote.TmdbVideo
import space.nicart.watchbox.ui.components.WbAsyncImage
import space.nicart.watchbox.ui.components.WbChip

/** Which section the detail page is showing beneath the action bar. */
enum class DetailTab { EPISODES, SIMILAR, SOUNDTRACK, DETAILS }

/** Returns only the tabs that actually have content to render on the detail page. */
internal fun availableDetailTabs(
    hasEpisodes: Boolean,
    hasSimilar: Boolean,
    hasSoundtrack: Boolean,
    hasDetails: Boolean,
): List<DetailTab> = buildList(4) {
    if (hasEpisodes) add(DetailTab.EPISODES)
    if (hasSimilar) add(DetailTab.SIMILAR)
    if (hasSoundtrack) add(DetailTab.SOUNDTRACK)
    if (hasDetails) add(DetailTab.DETAILS)
}

/** Keeps [selected] when still visible, otherwise falls back to the first non-empty tab. */
internal fun resolveEffectiveDetailTab(
    selected: DetailTab,
    available: List<DetailTab>,
): DetailTab? = when {
    available.isEmpty() -> null
    selected in available -> selected
    else -> available.first()
}

/** One block of episodes, for titles long enough that a single list is unusable. */
data class EpisodeRange(val label: String, val fromIndex: Int, val toIndex: Int)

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

const val EPISODE_RANGE_SIZE = 50

/**
 * Cinevia underlined tab bar, rendering only tabs in [tabs] that have content.
 */
@Composable
fun DetailTabRow(
    selected: DetailTab,
    tabs: List<DetailTab>,
    onSelect: (DetailTab) -> Unit,
    horizontalPadding: Dp,
    modifier: Modifier = Modifier,
    selectedTabFocusRequester: FocusRequester? = null,
    upFocusRequester: FocusRequester? = null,
) {
    if (tabs.isEmpty()) return
    val tokens = MaterialTheme.wb
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = horizontalPadding, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            tabs.forEach { tab ->
                val labelRes = when (tab) {
                    DetailTab.EPISODES -> R.string.detail_episodes
                    DetailTab.SIMILAR -> R.string.detail_you_may_like
                    DetailTab.SOUNDTRACK -> R.string.detail_soundtrack
                    DetailTab.DETAILS -> R.string.detail_details
                }
                DetailUnderlineTab(
                    label = stringResource(labelRes),
                    selected = selected == tab,
                    onClick = { onSelect(tab) },
                    focusRequester = if (selected == tab) selectedTabFocusRequester else null,
                    upFocusRequester = upFocusRequester,
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPadding)
                .height(0.5.dp)
                .background(tokens.colors.borderSubtle),
        )
    }
}

@Composable
private fun DetailUnderlineTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    focusRequester: FocusRequester? = null,
    upFocusRequester: FocusRequester? = null,
) {
    val tokens = MaterialTheme.wb
    val reduceMotion = LocalReduceMotion.current
    val interaction = rememberFocusInteraction()
    val tabShape = RoundedCornerShape(999.dp)

    val textColor by animateColorAsState(
        targetValue = if (selected) tokens.colors.textPrimary else tokens.colors.textMuted,
        animationSpec = WbMotion.orSnap(reduceMotion, WbMotion.fastEffects()),
        label = "detailTabText",
    )
    val barHeight by animateDpAsState(
        targetValue = if (selected) 2.dp else 0.dp,
        animationSpec = WbMotion.orSnap(reduceMotion, WbMotion.fastSpatial()),
        label = "detailTabUnderline",
    )

    Column(
        modifier = Modifier
            .defaultMinSize(minHeight = 44.dp)
            .then(
                if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier,
            )
            .then(
                if (upFocusRequester != null) {
                    Modifier.focusProperties { up = upFocusRequester }
                } else {
                    Modifier
                },
            )
            .adaptiveTextFocus(interaction, tabShape)
            .clip(tabShape)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 14.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            ),
            color = textColor,
            maxLines = 1,
        )
        Box(
            modifier = Modifier
                .width(if (selected) 56.dp else 0.dp)
                .height(barHeight)
                .clip(RoundedCornerShape(999.dp))
                .background(tokens.colors.accent),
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
            WbChip(
                label = range.label,
                selected = index == selectedIndex,
                onClick = { onSelect(index) },
            )
        }
    }
}

/** Borderless 16:9 trailer rail with centered circular Liquid Glass play controls. */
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
    val cardShape = RoundedCornerShape(WbTokens.Radius.landscapeCard)

    Column(
        modifier = Modifier.width(VIDEO_CARD_WIDTH),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .adaptiveFocus(interaction, cardShape)
                .cinemaPressScale(interaction)
                .shadow(
                    elevation = 8.dp,
                    shape = cardShape,
                    ambientColor = Color.Black.copy(alpha = 0.7f),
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
                url = video.thumbnailUrl,
                contentDescription = video.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .tvParallaxContent(interaction),
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.35f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.56f),
                        ),
                    ),
            )

            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(46.dp)
                    .liquidGlass(shape = CircleShape, variant = GlassVariant.Clear),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(26.dp),
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (video.type.isNotBlank()) {
                Text(
                    text = video.type.uppercase(),
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                    letterSpacing = 0.8.sp,
                    fontWeight = FontWeight.Bold,
                    color = tokens.colors.accent,
                    maxLines = 1,
                )
            }
            Text(
                text = video.name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = tokens.colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private val VIDEO_CARD_WIDTH = 248.dp

/**
 * Containerless editorial "Where to Watch" icon rail matching [MobileStudioCredits] /
 * [StudioLogoRow] — shows crisp streaming/store provider icons separated by subtle vertical
 * dividers without Watch/Rent/Buy labels.
 */
@Composable
fun ProviderSection(
    extras: TmdbExtras,
    isTablet: Boolean,
    horizontalPadding: Dp,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.wb
    val logoShape = RoundedCornerShape(10.dp)

    val providers = remember(extras.providers) {
        val ordered = extras.providers.sortedBy {
            when (it.kind) {
                ProviderKind.STREAM -> 0
                ProviderKind.FREE -> 1
                ProviderKind.RENT -> 2
                ProviderKind.BUY -> 3
            }
        }
        ordered.distinctBy { it.name.trim().lowercase() }.take(MAX_PROVIDERS_PER_ROW)
    }
    if (providers.isEmpty()) return

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding)
            .padding(vertical = 2.dp),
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

            if (extras.providerCountry.isNotBlank()) {
                Text(
                    text = stringResource(R.string.detail_provider_country, extras.providerCountry),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = tokens.colors.textMuted,
                )
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
        ) {
            providers.forEachIndexed { index, provider ->
                if (index > 0) {
                    Box(
                        modifier = Modifier
                            .width(0.75.dp)
                            .height(PROVIDER_LOGO_SIZE * 0.56f)
                            .background(tokens.colors.borderSubtle),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(PROVIDER_LOGO_SIZE)
                        .clip(logoShape)
                        .background(tokens.colors.surfaceContainerHigh),
                ) {
                    WbAsyncImage(
                        url = provider.logoUrl,
                        contentDescription = provider.name,
                        contentScale = ContentScale.Crop,
                        fallbackLabel = provider.name.take(2),
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}

/** Borderless tonal TMDB viewer review cards with circular avatars and tabular ratings. */
@Composable
fun ReviewSection(
    reviews: List<TmdbReview>,
    isTablet: Boolean,
    horizontalPadding: Dp,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.wb
    val type = MaterialTheme.wbType
    val cardShape = RoundedCornerShape(16.dp)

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
                    .background(tokens.colors.surfaceContainerLow)
                    .padding(16.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(tokens.colors.surfaceContainerHigh),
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
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Star,
                                contentDescription = null,
                                tint = tokens.colors.warning,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = "$rating/10",
                                style = type.tabularSm,
                                fontWeight = FontWeight.Bold,
                                color = tokens.colors.textPrimary,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                var expanded by remember(review.content) { mutableStateOf(false) }
                var overflows by remember(review.content) { mutableStateOf(false) }

                Text(
                    text = review.content,
                    style = MaterialTheme.typography.bodySmall.copy(lineHeight = 20.sp),
                    color = tokens.colors.textSecondary,
                    maxLines = if (expanded) Int.MAX_VALUE else MAX_REVIEW_LINES,
                    overflow = TextOverflow.Ellipsis,
                    onTextLayout = { layout ->
                        if (!expanded) overflows = layout.hasVisualOverflow
                    },
                    modifier = Modifier.animateContentSize(animationSpec = WbMotion.defaultSpatial()),
                )

                if (overflows) {
                    Spacer(Modifier.height(8.dp))
                    val moreInteraction = rememberFocusInteraction()
                    Text(
                        text = if (expanded) {
                            stringResource(R.string.review_show_less)
                        } else {
                            stringResource(R.string.review_show_more)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = tokens.colors.textPrimary,
                        modifier = Modifier
                            .adaptiveTextFocus(moreInteraction)
                            .clickable(
                                interactionSource = moreInteraction,
                                indication = LocalIndication.current,
                                onClick = { expanded = !expanded },
                            )
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}

private val PROVIDER_LOGO_SIZE = 38.dp
private const val MAX_PROVIDERS_PER_ROW = 16
private const val MAX_REVIEWS = 3
private const val MAX_REVIEW_LINES = 6
