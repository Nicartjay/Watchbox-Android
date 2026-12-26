package space.nicart.watchbox.ui.detail

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import space.nicart.watchbox.R
import space.nicart.watchbox.core.ui.GlassVariant
import space.nicart.watchbox.core.ui.LocalLayoutMetrics
import space.nicart.watchbox.core.ui.WbTokens
import space.nicart.watchbox.core.ui.adaptiveFocus
import space.nicart.watchbox.core.ui.cinemaPressScale
import space.nicart.watchbox.core.ui.liquidGlass
import space.nicart.watchbox.core.ui.rememberFocusInteraction
import space.nicart.watchbox.core.ui.tvParallaxContent
import space.nicart.watchbox.core.ui.wb
import space.nicart.watchbox.core.ui.wbType
import space.nicart.watchbox.domain.EpisodeEntry
import space.nicart.watchbox.domain.formatRuntime
import space.nicart.watchbox.ui.components.WbAsyncImage
import space.nicart.watchbox.ui.components.WbSkeletonBlock
import space.nicart.watchbox.ui.components.WbWatchedBadge
import space.nicart.watchbox.ui.download.EpisodeDownloadButton
import space.nicart.watchbox.ui.download.EpisodeDownloadStatus
import java.text.DateFormat
import java.util.Date

/**
 * Episode presentation adapted by device form factor:
 *  - Phones: scannable Netflix-style vertical 16:9 episode rows with circular download rings.
 *  - Tablets & TV: wide Apple TV 16:9 horizontal episode rail with parallax focus lift.
 *  - Text-only episodes: borderless tonal rows with subtle bottom hairline dividers.
 */
private val THUMBNAIL_BUTTON_SIZE = 40.dp

private val CARD_WIDTH = 300.dp
private val CARD_HEIGHT = 176.dp
private val CARD_RADIUS = WbTokens.Radius.landscapeCard
private val CARD_GAP = 12.dp

private val ROW_RADIUS = 14.dp
private val ROW_GAP = 8.dp

@Composable
fun EpisodeList(
    episodes: List<EpisodeEntry>,
    watchedUrls: Set<String>,
    currentUrl: String?,
    isLoading: Boolean,
    horizontalPadding: Dp,
    onPlay: (EpisodeEntry) -> Unit,
    modifier: Modifier = Modifier,
    downloadStatus: Map<String, EpisodeDownloadStatus> = emptyMap(),
    onDownload: ((EpisodeEntry) -> Unit)? = null,
    onPauseDownload: ((EpisodeEntry) -> Unit)? = null,
    onResumeDownload: ((EpisodeEntry) -> Unit)? = null,
    onDeleteDownload: ((EpisodeEntry) -> Unit)? = null,
    numberedOnly: Boolean = false,
) {
    if (isLoading) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPadding),
            horizontalArrangement = Arrangement.spacedBy(CARD_GAP),
        ) {
            repeat(2) {
                WbSkeletonBlock(
                    modifier = Modifier.width(CARD_WIDTH).height(CARD_HEIGHT),
                    cornerRadius = CARD_RADIUS,
                )
            }
        }
        return
    }

    val seasons = remember(episodes) {
        episodes.mapNotNull { it.season }.distinct().sorted()
    }

    var selectedSeason by remember(episodes, currentUrl) {
        val current = episodes.firstOrNull { it.url == currentUrl }?.season
        mutableStateOf(current ?: seasons.firstOrNull())
    }

    var newestFirst by remember { mutableStateOf(false) }

    val inSeason = remember(episodes, selectedSeason, seasons, newestFirst, numberedOnly) {
        val base = if (seasons.size <= 1 || selectedSeason == null) {
            episodes
        } else {
            episodes.filter { it.season == selectedSeason }
        }
        if (newestFirst && !numberedOnly) base.asReversed() else base
    }

    val watchedInSeason = remember(inSeason, watchedUrls) {
        inSeason.count { it.url in watchedUrls }
    }

    val ranges = remember(inSeason.size, numberedOnly) {
        episodeRanges(inSeason.size, shortReels = numberedOnly)
    }

    var rangeIndex by remember(selectedSeason, inSeason.size, newestFirst) { mutableIntStateOf(0) }

    val shown = remember(inSeason, ranges, rangeIndex) {
        if (ranges.isEmpty()) {
            inSeason
        } else {
            val range = ranges[rangeIndex.coerceIn(0, ranges.lastIndex)]
            inSeason.subList(range.fromIndex, range.toIndex + 1)
        }
    }

    val metrics = LocalLayoutMetrics.current
    val useHorizontalThumbnails = metrics.isFocusDriven || metrics.isTablet

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (!numberedOnly && (seasons.size > 1 || inSeason.size > 1)) {
            EpisodeControlsBar(
                seasons = seasons,
                selectedSeason = selectedSeason ?: seasons.firstOrNull() ?: 1,
                onSelectSeason = { selectedSeason = it },
                totalCount = inSeason.size,
                watchedCount = watchedInSeason,
                newestFirst = newestFirst,
                onToggleOrder = { newestFirst = !newestFirst },
                horizontalPadding = horizontalPadding,
            )
        }

        EpisodeRangeRow(
            ranges = ranges,
            selectedIndex = rangeIndex.coerceIn(0, maxOf(ranges.lastIndex, 0)),
            onSelect = { rangeIndex = it },
            horizontalPadding = horizontalPadding,
        )

        val hasStills = shown.any { it.stillUrl != null }

        if (numberedOnly) {
            ShortReelsEpisodeGrid(
                episodes = shown,
                firstIndex = ranges.getOrNull(rangeIndex.coerceIn(0, maxOf(ranges.lastIndex, 0)))
                    ?.fromIndex ?: 0,
                watchedUrls = watchedUrls,
                currentUrl = currentUrl,
                horizontalPadding = horizontalPadding,
                onPlay = onPlay,
                downloadStatus = downloadStatus,
                onDownload = onDownload,
                onPauseDownload = onPauseDownload,
                onResumeDownload = onResumeDownload,
                onDeleteDownload = onDeleteDownload,
            )
        } else if (hasStills && useHorizontalThumbnails) {
            EpisodeThumbnailRow(
                episodes = shown,
                watchedUrls = watchedUrls,
                currentUrl = currentUrl,
                horizontalPadding = horizontalPadding,
                onPlay = onPlay,
                downloadStatus = downloadStatus,
                onDownload = onDownload,
                onPauseDownload = onPauseDownload,
                onResumeDownload = onResumeDownload,
                onDeleteDownload = onDeleteDownload,
            )
        } else if (hasStills) {
            EpisodeVerticalThumbnailList(
                episodes = shown,
                watchedUrls = watchedUrls,
                currentUrl = currentUrl,
                horizontalPadding = horizontalPadding,
                onPlay = onPlay,
                downloadStatus = downloadStatus,
                onDownload = onDownload,
                onPauseDownload = onPauseDownload,
                onResumeDownload = onResumeDownload,
                onDeleteDownload = onDeleteDownload,
            )
        } else {
            EpisodeTextList(
                episodes = shown,
                watchedUrls = watchedUrls,
                currentUrl = currentUrl,
                horizontalPadding = horizontalPadding,
                onPlay = onPlay,
                downloadStatus = downloadStatus,
                onDownload = onDownload,
                onPauseDownload = onPauseDownload,
                onResumeDownload = onResumeDownload,
                onDeleteDownload = onDeleteDownload,
            )
        }
    }
}

@Composable
private fun EpisodeControlsBar(
    seasons: List<Int>,
    selectedSeason: Int,
    onSelectSeason: (Int) -> Unit,
    totalCount: Int,
    watchedCount: Int,
    newestFirst: Boolean,
    onToggleOrder: () -> Unit,
    horizontalPadding: Dp,
) {
    val tokens = MaterialTheme.wb
    val sortInteraction = rememberFocusInteraction()
    val pillShape = RoundedCornerShape(999.dp)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (seasons.size > 1) {
            SeasonSelector(
                seasons = seasons,
                selected = selectedSeason,
                onSelect = onSelectSeason,
            )
        }

        Text(
            text = if (watchedCount > 0) {
                "$watchedCount / $totalCount watched"
            } else {
                "$totalCount episodes"
            },
            style = MaterialTheme.typography.labelMedium,
            color = tokens.colors.textMuted,
            maxLines = 1,
        )

        Spacer(Modifier.weight(1f))

        if (totalCount > 1) {
            Row(
                modifier = Modifier
                    .defaultMinSize(minHeight = 40.dp)
                    .adaptiveFocus(sortInteraction, pillShape, scale = false)
                    .cinemaPressScale(sortInteraction)
                    .clip(pillShape)
                    .background(
                        if (newestFirst) tokens.colors.accent else tokens.colors.surfaceContainerHigh,
                    )
                    .clickable(
                        interactionSource = sortInteraction,
                        indication = LocalIndication.current,
                        onClick = onToggleOrder,
                    )
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.SwapVert,
                    contentDescription = null,
                    tint = if (newestFirst) tokens.colors.onAccent else tokens.colors.textSecondary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = if (newestFirst) "Newest" else "Oldest",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (newestFirst) tokens.colors.onAccent else tokens.colors.textSecondary,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun SeasonSelector(
    seasons: List<Int>,
    selected: Int,
    onSelect: (Int) -> Unit,
) {
    val tokens = MaterialTheme.wb
    var expanded by remember { mutableStateOf(false) }
    val interaction = rememberFocusInteraction()
    val pillShape = RoundedCornerShape(999.dp)

    Box {
        Row(
            modifier = Modifier
                .defaultMinSize(minHeight = 40.dp)
                .adaptiveFocus(interaction, pillShape, scale = false)
                .cinemaPressScale(interaction)
                .clip(pillShape)
                .background(tokens.colors.surfaceContainerHigh)
                .clickable(
                    interactionSource = interaction,
                    indication = LocalIndication.current,
                    onClick = { expanded = true },
                )
                .padding(start = 16.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = stringResource(R.string.detail_season, selected),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = tokens.colors.textPrimary,
            )
            Icon(
                imageVector = Icons.Rounded.ArrowDropDown,
                contentDescription = null,
                tint = tokens.colors.textSecondary,
                modifier = Modifier.size(20.dp),
            )
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = tokens.colors.surfaceElevated,
        ) {
            seasons.forEach { season ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = stringResource(R.string.detail_season, season),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = if (season == selected) FontWeight.Bold else FontWeight.Normal,
                            color = if (season == selected) {
                                tokens.colors.accent
                            } else {
                                tokens.colors.textPrimary
                            },
                        )
                    },
                    onClick = {
                        onSelect(season)
                        expanded = false
                    },
                )
            }
        }
    }
}

/**
 * Mobile-native Netflix / Apple TV vertical 16:9 episode rows for effortless scanning & tapping.
 */
@Composable
private fun EpisodeVerticalThumbnailList(
    episodes: List<EpisodeEntry>,
    watchedUrls: Set<String>,
    currentUrl: String?,
    horizontalPadding: Dp,
    onPlay: (EpisodeEntry) -> Unit,
    downloadStatus: Map<String, EpisodeDownloadStatus>,
    onDownload: ((EpisodeEntry) -> Unit)?,
    onPauseDownload: ((EpisodeEntry) -> Unit)?,
    onResumeDownload: ((EpisodeEntry) -> Unit)?,
    onDeleteDownload: ((EpisodeEntry) -> Unit)?,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        episodes.forEach { episode ->
            EpisodeVerticalRow(
                episode = episode,
                watched = episode.url in watchedUrls,
                isCurrent = episode.url == currentUrl,
                onClick = { onPlay(episode) },
                downloadStatus = downloadStatus[episode.url],
                onDownload = onDownload?.let { { it(episode) } },
                onPauseDownload = onPauseDownload?.let { { it(episode) } },
                onResumeDownload = onResumeDownload?.let { { it(episode) } },
                onDeleteDownload = onDeleteDownload?.let { { it(episode) } },
            )
        }
    }
}

@Composable
private fun EpisodeVerticalRow(
    episode: EpisodeEntry,
    watched: Boolean,
    isCurrent: Boolean,
    onClick: () -> Unit,
    downloadStatus: EpisodeDownloadStatus?,
    onDownload: (() -> Unit)?,
    onPauseDownload: (() -> Unit)?,
    onResumeDownload: (() -> Unit)?,
    onDeleteDownload: (() -> Unit)?,
) {
    val tokens = MaterialTheme.wb
    val type = MaterialTheme.wbType
    val interaction = rememberFocusInteraction()
    val thumbShape = RoundedCornerShape(10.dp)
    val rowShape = RoundedCornerShape(10.dp)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(rowShape)
            .cinemaPressScale(interaction, pressedScale = 0.985f)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .width(112.dp)
                .height(64.dp)
                .clip(thumbShape)
                .background(tokens.colors.surfaceContainerLow),
        ) {
            WbAsyncImage(
                url = episode.stillUrl,
                contentDescription = episode.displayName,
                contentScale = ContentScale.Crop,
                fallbackLabel = episode.numberLabel ?: episode.displayName,
                modifier = Modifier.fillMaxSize(),
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.16f)),
            )

            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.56f))
                    .border(0.75.dp, Color.White.copy(alpha = 0.28f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp),
                )
            }

            if (isCurrent) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(tokens.colors.accent),
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            val parsedHeading = remember(episode.displayName, episode.tmdbName, episode.numberLabel) {
                episode.episodeListHeading()
            }
            val cleanTitle = parsedHeading.title
            val numberLabel = episode.numberLabel?.takeIf { it.isNotBlank() }
            val heading = if (
                numberLabel != null &&
                !cleanTitle.equals("Episode $numberLabel", ignoreCase = true)
            ) {
                "$numberLabel. $cleanTitle"
            } else {
                cleanTitle
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = heading,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 15.sp,
                        fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Medium,
                    ),
                    color = if (isCurrent) tokens.colors.accent else tokens.colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                parsedHeading.airTag?.let { tag ->
                    EpisodeAirTag(label = tag)
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                episode.runtimeMinutes?.takeIf { it > 0 }?.let { mins ->
                    Text(
                        text = formatRuntime(mins),
                        style = type.tabularSm.copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Normal,
                        ),
                        color = tokens.colors.textMuted,
                    )
                }
                episode.rating.takeIf { it > 0.0 }?.let { score ->
                    if (episode.runtimeMinutes != null && episode.runtimeMinutes > 0) {
                        Text("·", style = MaterialTheme.typography.labelSmall, color = tokens.colors.textMuted)
                    }
                    Icon(
                        imageVector = Icons.Rounded.Star,
                        contentDescription = null,
                        tint = tokens.colors.accent,
                        modifier = Modifier.size(12.dp),
                    )
                    Text(
                        text = "%.1f".format(score),
                        style = type.tabularSm.copy(fontSize = 12.sp),
                        color = tokens.colors.textSecondary,
                    )
                }
            }
        }

        WbWatchedBadge(visible = watched)

        if (onDownload != null) {
            EpisodeDownloadButton(
                status = downloadStatus,
                onDownload = onDownload,
                onPause = onPauseDownload ?: {},
                onResume = onResumeDownload ?: {},
                onDelete = onDeleteDownload ?: {},
                size = 38.dp,
            )
        }
    }
}

@Composable
private fun EpisodeThumbnailRow(
    episodes: List<EpisodeEntry>,
    watchedUrls: Set<String>,
    currentUrl: String?,
    horizontalPadding: Dp,
    onPlay: (EpisodeEntry) -> Unit,
    modifier: Modifier = Modifier,
    downloadStatus: Map<String, EpisodeDownloadStatus> = emptyMap(),
    onDownload: ((EpisodeEntry) -> Unit)? = null,
    onPauseDownload: ((EpisodeEntry) -> Unit)? = null,
    onResumeDownload: ((EpisodeEntry) -> Unit)? = null,
    onDeleteDownload: ((EpisodeEntry) -> Unit)? = null,
) {
    val listState = rememberLazyListState()

    LaunchedEffect(currentUrl, episodes.size) {
        val index = episodes.indexOfFirst { it.url == currentUrl }
        if (index > 0) listState.animateScrollToItem(index)
    }

    LazyRow(
        state = listState,
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = horizontalPadding),
        horizontalArrangement = Arrangement.spacedBy(CARD_GAP),
    ) {
        items(items = episodes, key = { it.url }) { episode ->
            EpisodeThumbnailCard(
                episode = episode,
                watched = episode.url in watchedUrls,
                isCurrent = episode.url == currentUrl,
                onClick = { onPlay(episode) },
                downloadStatus = downloadStatus[episode.url],
                onDownload = onDownload?.let { { it(episode) } },
                onPauseDownload = onPauseDownload?.let { { it(episode) } },
                onResumeDownload = onResumeDownload?.let { { it(episode) } },
                onDeleteDownload = onDeleteDownload?.let { { it(episode) } },
            )
        }
    }
}

@Composable
private fun EpisodeThumbnailCard(
    episode: EpisodeEntry,
    watched: Boolean,
    isCurrent: Boolean,
    onClick: () -> Unit,
    downloadStatus: EpisodeDownloadStatus? = null,
    onDownload: (() -> Unit)? = null,
    onPauseDownload: (() -> Unit)? = null,
    onResumeDownload: (() -> Unit)? = null,
    onDeleteDownload: (() -> Unit)? = null,
) {
    val tokens = MaterialTheme.wb
    val type = MaterialTheme.wbType
    val interaction = rememberFocusInteraction()
    val cardShape = RoundedCornerShape(CARD_RADIUS)

    Column(
        modifier = Modifier.width(CARD_WIDTH),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(CARD_HEIGHT)
                .adaptiveFocus(interaction, cardShape)
                .cinemaPressScale(interaction)
                .shadow(
                    elevation = 10.dp,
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
                url = episode.stillUrl,
                contentDescription = episode.displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .tvParallaxContent(interaction),
                fallbackLabel = episode.displayName,
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.00f to Color.Transparent,
                            0.55f to Color.Black.copy(alpha = 0.20f),
                            1.00f to Color.Black.copy(alpha = 0.76f),
                        ),
                    ),
            )

            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                WbWatchedBadge(visible = watched)

                if (onDownload != null) {
                    EpisodeDownloadButton(
                        status = downloadStatus,
                        onDownload = onDownload,
                        onPause = onPauseDownload ?: {},
                        onResume = onResumeDownload ?: {},
                        onDelete = onDeleteDownload ?: {},
                        size = THUMBNAIL_BUTTON_SIZE,
                    )
                }
            }

            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .liquidGlass(shape = CircleShape, variant = GlassVariant.Clear),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                }

                episode.code.takeIf { it.isNotBlank() }?.let { code ->
                    Text(
                        text = code,
                        style = type.tabularSm,
                        fontWeight = FontWeight.Bold,
                        color = if (isCurrent) tokens.colors.accent else Color.White,
                    )
                }

                episode.runtimeMinutes?.takeIf { it > 0 }?.let { mins ->
                    Text(
                        text = "· ${formatRuntime(mins)}",
                        style = type.tabularSm,
                        color = Color.White.copy(alpha = 0.80f),
                    )
                }
            }

            if (isCurrent) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .height(3.5.dp)
                        .background(tokens.colors.accent),
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            val parsedHeading = remember(episode.displayName, episode.tmdbName, episode.numberLabel) {
                episode.episodeListHeading()
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = parsedHeading.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold,
                    color = if (isCurrent) tokens.colors.accent else tokens.colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                parsedHeading.airTag?.let { tag ->
                    EpisodeAirTag(label = tag)
                }
            }

            if (episode.overview.isNotBlank()) {
                Text(
                    text = episode.overview,
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.colors.textMuted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun EpisodeTextList(
    episodes: List<EpisodeEntry>,
    watchedUrls: Set<String>,
    currentUrl: String?,
    horizontalPadding: Dp,
    onPlay: (EpisodeEntry) -> Unit,
    modifier: Modifier = Modifier,
    downloadStatus: Map<String, EpisodeDownloadStatus> = emptyMap(),
    onDownload: ((EpisodeEntry) -> Unit)? = null,
    onPauseDownload: ((EpisodeEntry) -> Unit)? = null,
    onResumeDownload: ((EpisodeEntry) -> Unit)? = null,
    onDeleteDownload: ((EpisodeEntry) -> Unit)? = null,
) {
    val tokens = MaterialTheme.wb
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding)
            .clip(RoundedCornerShape(ROW_RADIUS))
            .background(tokens.colors.surfaceContainerLow),
    ) {
        episodes.forEachIndexed { index, episode ->
            EpisodeTextRow(
                episode = episode,
                watched = episode.url in watchedUrls,
                isCurrent = episode.url == currentUrl,
                onClick = { onPlay(episode) },
                downloadStatus = downloadStatus[episode.url],
                onDownload = onDownload?.let { { it(episode) } },
                onPauseDownload = onPauseDownload?.let { { it(episode) } },
                onResumeDownload = onResumeDownload?.let { { it(episode) } },
                onDeleteDownload = onDeleteDownload?.let { { it(episode) } },
            )
            if (index < episodes.lastIndex) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 68.dp, end = 14.dp)
                        .height(0.5.dp)
                        .background(tokens.colors.borderSubtle),
                )
            }
        }
    }
}

@Composable
private fun EpisodeTextRow(
    episode: EpisodeEntry,
    watched: Boolean,
    isCurrent: Boolean,
    onClick: () -> Unit,
    downloadStatus: EpisodeDownloadStatus? = null,
    onDownload: (() -> Unit)? = null,
    onPauseDownload: (() -> Unit)? = null,
    onResumeDownload: (() -> Unit)? = null,
    onDeleteDownload: (() -> Unit)? = null,
) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()
    val rowShape = RoundedCornerShape(ROW_RADIUS)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 68.dp)
            .adaptiveFocus(interaction, rowShape, scale = false)
            .background(
                if (isCurrent) tokens.colors.accent.copy(alpha = 0.12f) else Color.Transparent,
            )
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(
                    if (isCurrent) tokens.colors.accent else tokens.colors.surfaceContainerHigh,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = episode.numberLabel ?: "–",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = if (isCurrent) tokens.colors.onAccent else tokens.colors.textPrimary,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            val parsedHeading = remember(episode.displayName, episode.tmdbName, episode.numberLabel) {
                episode.episodeListHeading()
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = parsedHeading.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold,
                    color = if (watched && !isCurrent) tokens.colors.textMuted else tokens.colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                parsedHeading.airTag?.let { tag ->
                    EpisodeAirTag(label = tag)
                }
            }

            val meta = listOfNotNull(
                if (isCurrent) "Continue" else null,
                // Avoid repeating the same date when the Airs/Releases tag already shows it.
                if (parsedHeading.airTag == null) {
                    episode.dateUpload.takeIf { it > 0 }?.let(::formatUploadDate)
                } else {
                    null
                },
                episode.scanlator,
            )
            if (meta.isNotEmpty()) {
                Text(
                    text = meta.joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isCurrent) tokens.colors.accent else tokens.colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (onDownload != null) {
            EpisodeDownloadButton(
                status = downloadStatus,
                onDownload = onDownload,
                onPause = onPauseDownload ?: {},
                onResume = onResumeDownload ?: {},
                onDelete = onDeleteDownload ?: {},
            )
        }

        WbWatchedBadge(visible = watched)
    }
}

private fun formatUploadDate(raw: Long): String? {
    val millis = if (raw < 100_000_000_000L) raw * 1000 else raw
    return runCatching {
        DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(millis))
    }.getOrNull()
}

@Composable
private fun EpisodeAirTag(
    label: String,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.wb
    val shape = RoundedCornerShape(6.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(tokens.colors.accent.copy(alpha = 0.16f))
            .border(0.75.dp, tokens.colors.accent.copy(alpha = 0.42f), shape)
            .padding(horizontal = 7.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.5.sp,
                lineHeight = 13.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.1.sp,
            ),
            color = tokens.colors.accent,
            maxLines = 1,
            softWrap = false,
        )
    }
}

private val SEASON_EPISODE_PREFIX = Regex(
    """(?i)^(?:s(?:eason)?\s*\d+\s*[-xX·:.\s]*e(?:p\.?|pisode)?\s*\d+(?:\.\d+)?)\s*[-–—:|·•\s]*""",
)

private val AIR_SCHEDULE_SUFFIX = Regex(
    """(?i)\s*[·•|–—-]\s*((?:airs|airing|releases?)\s+.+?)\s*$""",
)

internal data class EpisodeListHeading(
    val title: String,
    val airTag: String? = null,
)

/**
 * Splits an episode's list heading into a clean title (without `S1E1` prefixes or trailing
 * `· Airs <date>` / `· Releases <date>` text) plus an optional schedule tag badge, while
 * keeping [EpisodeEntry.displayName] untouched for the video player.
 */
internal fun EpisodeEntry.episodeListHeading(): EpisodeListHeading {
    val rawNoPrefix = displayName.trim().replace(SEASON_EPISODE_PREFIX, "").trim()
    val match = AIR_SCHEDULE_SUFFIX.find(rawNoPrefix)
    val airTag = match?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
    val strippedTitle = if (match != null) {
        rawNoPrefix.substring(0, match.range.first).trim()
    } else {
        rawNoPrefix
    }

    val title = when {
        strippedTitle.isNotBlank() -> strippedTitle
        !tmdbName.isNullOrBlank() -> tmdbName.trim()
        !numberLabel.isNullOrBlank() -> "Episode $numberLabel"
        else -> "Episode"
    }
    return EpisodeListHeading(title = title, airTag = airTag)
}

/**
 * Title formatted for the Detail page episode list: strips leading `S1E1` / `Season 1 Episode 1`
 * prefixes and trailing schedule notes while keeping [EpisodeEntry.displayName] untouched for
 * the video player.
 */
internal fun EpisodeEntry.episodeListTitle(): String = episodeListHeading().title
