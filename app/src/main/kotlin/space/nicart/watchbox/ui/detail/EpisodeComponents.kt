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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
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
import space.nicart.watchbox.core.ui.adaptiveFocus
import space.nicart.watchbox.core.ui.rememberFocusInteraction
import space.nicart.watchbox.core.ui.wb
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
 * Episode list with season selector, ascending/descending sort toggle, watched count
 * summary, episode range chips, and bordered cinema thumbnail or text-row cards.
 */
private val THUMBNAIL_BUTTON_SIZE = 36.dp

private val CARD_WIDTH = 300.dp
private val CARD_HEIGHT = 186.dp
private val CARD_RADIUS = 14.dp
private val CARD_GAP = 12.dp

private val ROW_HEIGHT = 72.dp
private val ROW_RADIUS = 12.dp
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
        } else if (hasStills) {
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
    val buttonShape = RoundedCornerShape(10.dp)
    val countShape = RoundedCornerShape(7.dp)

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

        // Watched / total count readout
        Box(
            modifier = Modifier
                .clip(countShape)
                .background(tokens.colors.surfaceCard)
                .border(1.dp, tokens.colors.borderSubtle, countShape)
                .padding(horizontal = 9.dp, vertical = 6.dp),
        ) {
            Text(
                text = if (watchedCount > 0) {
                    "$watchedCount / $totalCount watched"
                } else {
                    "$totalCount episodes"
                },
                style = MaterialTheme.typography.labelMedium,
                color = tokens.colors.textSecondary,
                maxLines = 1,
            )
        }

        Spacer(Modifier.weight(1f))

        if (totalCount > 1) {
            Row(
                modifier = Modifier
                    .adaptiveFocus(sortInteraction, buttonShape, scale = false)
                    .clip(buttonShape)
                    .background(
                        if (newestFirst) {
                            tokens.colors.accent.copy(alpha = 0.16f)
                        } else {
                            tokens.colors.surfaceCard
                        },
                    )
                    .border(
                        width = 1.dp,
                        color = if (newestFirst) {
                            tokens.colors.accent.copy(alpha = 0.45f)
                        } else {
                            tokens.colors.borderSubtle
                        },
                        shape = buttonShape,
                    )
                    .clickable(
                        interactionSource = sortInteraction,
                        indication = LocalIndication.current,
                        onClick = onToggleOrder,
                    )
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.SwapVert,
                    contentDescription = null,
                    tint = if (newestFirst) tokens.colors.accent else tokens.colors.textMuted,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = if (newestFirst) "Newest" else "Oldest",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (newestFirst) tokens.colors.textPrimary else tokens.colors.textSecondary,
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
    val buttonShape = RoundedCornerShape(10.dp)

    Box {
        Row(
            modifier = Modifier
                .adaptiveFocus(interaction, buttonShape, scale = false)
                .clip(buttonShape)
                .background(tokens.colors.surfaceCard)
                .border(1.dp, tokens.colors.borderSubtle, buttonShape)
                .clickable(
                    interactionSource = interaction,
                    indication = LocalIndication.current,
                    onClick = { expanded = true },
                )
                .padding(start = 12.dp, end = 8.dp, top = 7.dp, bottom = 7.dp),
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
                tint = tokens.colors.accent,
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
    val interaction = rememberFocusInteraction()
    val cardShape = RoundedCornerShape(CARD_RADIUS)
    val badgeShape = RoundedCornerShape(6.dp)

    Box(
        modifier = Modifier
            .width(CARD_WIDTH)
            .height(CARD_HEIGHT)
            .adaptiveFocus(interaction, cardShape, scale = false)
            .clip(cardShape)
            .background(tokens.colors.surfaceCard)
            .border(
                width = if (isCurrent) 1.5.dp else 1.dp,
                color = if (isCurrent) {
                    tokens.colors.accent.copy(alpha = 0.72f)
                } else {
                    tokens.colors.borderSubtle
                },
                shape = cardShape,
            )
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
            modifier = Modifier.fillMaxSize(),
            fallbackLabel = episode.displayName,
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.00f to Color.Black.copy(alpha = 0.28f),
                        0.38f to Color.Transparent,
                        0.56f to Color.Black.copy(alpha = 0.25f),
                        0.72f to Color.Black.copy(alpha = 0.56f),
                        0.86f to Color.Black.copy(alpha = 0.80f),
                        1.00f to Color.Black.copy(alpha = 0.94f),
                    ),
                ),
        )

        if (isCurrent) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
                    .clip(badgeShape)
                    .background(tokens.colors.accent)
                    .padding(horizontal = 7.dp, vertical = 3.dp),
            ) {
                Text(
                    text = "CONTINUE",
                    fontSize = 9.5.sp,
                    lineHeight = 11.sp,
                    letterSpacing = 0.6.sp,
                    fontWeight = FontWeight.Bold,
                    color = tokens.colors.onAccent,
                )
            }
        }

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

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                episode.code.takeIf { it.isNotBlank() }?.let { code ->
                    Box(
                        modifier = Modifier
                            .clip(badgeShape)
                            .background(Color.Black.copy(alpha = 0.65f))
                            .border(1.dp, Color.White.copy(alpha = 0.16f), badgeShape)
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = code,
                            fontSize = 10.sp,
                            lineHeight = 12.sp,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }

                episode.runtimeMinutes?.takeIf { it > 0 }?.let { mins ->
                    Text(
                        text = formatRuntime(mins),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.80f),
                    )
                }

                episode.rating.takeIf { it > 0.0 }?.let { score ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = null,
                            tint = tokens.colors.warning,
                            modifier = Modifier.size(12.dp),
                        )
                        Text(
                            text = "%.1f".format(score),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = tokens.colors.warning,
                        )
                    }
                }
            }

            Text(
                text = episode.displayName,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            if (episode.overview.isNotBlank()) {
                Text(
                    text = episode.overview,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.74f),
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
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding),
        verticalArrangement = Arrangement.spacedBy(ROW_GAP),
    ) {
        episodes.forEach { episode ->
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
    val badgeShape = RoundedCornerShape(10.dp)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(ROW_HEIGHT)
            .adaptiveFocus(interaction, rowShape, scale = false)
            .clip(rowShape)
            .background(
                if (isCurrent) {
                    tokens.colors.accent.copy(alpha = 0.14f)
                } else {
                    tokens.colors.surfaceCard
                },
            )
            .border(
                width = if (isCurrent) 1.5.dp else 1.dp,
                color = if (isCurrent) {
                    tokens.colors.accent.copy(alpha = 0.55f)
                } else {
                    tokens.colors.borderSubtle
                },
                shape = rowShape,
            )
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(badgeShape)
                .background(
                    if (isCurrent) tokens.colors.accent else tokens.colors.surfaceElevated,
                )
                .border(
                    width = 1.dp,
                    color = if (isCurrent) tokens.colors.accent else tokens.colors.borderSubtle,
                    shape = badgeShape,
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
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = episode.displayName,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold,
                color = if (watched && !isCurrent) tokens.colors.textMuted else tokens.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            val meta = listOfNotNull(
                if (isCurrent) "Continue" else null,
                episode.dateUpload.takeIf { it > 0 }?.let(::formatUploadDate),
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
