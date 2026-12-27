package space.nicart.watchbox.ui.library

import space.nicart.watchbox.core.ui.WbTokens
import space.nicart.watchbox.core.ui.cinemaPressScale

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.VerticalAlignTop
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import space.nicart.watchbox.R
import space.nicart.watchbox.core.ui.adaptiveFocus
import space.nicart.watchbox.core.ui.rememberFocusInteraction
import space.nicart.watchbox.core.ui.wb
import space.nicart.watchbox.data.local.DownloadEntry
import space.nicart.watchbox.data.local.DownloadState
import space.nicart.watchbox.domain.AnimeCard
import space.nicart.watchbox.download.DownloadProgress
import space.nicart.watchbox.ui.components.WbAsyncImage
import space.nicart.watchbox.ui.download.EpisodeDownloadButton
import space.nicart.watchbox.ui.download.EpisodeDownloadStatus
import space.nicart.watchbox.ui.download.formatBytes
import space.nicart.watchbox.ui.download.formatEta
import space.nicart.watchbox.ui.download.formatSpeed

/** A show's downloaded (or downloading) episodes grouped under one Library card. */
internal data class DownloadGroup(
    val titleKey: String,
    val card: AnimeCard,
    val entries: List<DownloadEntry>,
    val totalSizeBytes: Long,
    val activeCount: Int,
    val pausedCount: Int = 0,
    val failedCount: Int = 0,
    val aggregateFraction: Float,
)

/**
 * Groups downloaded/downloading episodes by show ([DownloadEntry.titleKey]).
 *
 * Episodes within a show are sorted by episode number (unnumbered last) then creation time.
 * Groups with active downloads sort first, followed by paused/failed, then most recently added.
 */
internal fun buildDownloadGroups(
    downloads: List<DownloadEntry>,
    progress: Map<String, DownloadProgress> = emptyMap(),
): List<DownloadGroup> = downloads
    .groupBy { it.titleKey }
    .map { (titleKey, rawEntries) ->
        val sortedEpisodes = rawEntries.sortedWith(
            compareBy<DownloadEntry> { it.episodeNumber < 0f }
                .thenBy { it.episodeNumber }
                .thenBy { it.createdAt },
        )
        val representative = sortedEpisodes.first()
        val posterUrl = rawEntries.firstOrNull { !it.posterUrl.isNullOrBlank() }?.posterUrl
            ?: representative.posterUrl
        val activeCount = rawEntries.count { it.isActive }
        val pausedCount = rawEntries.count { it.state == DownloadState.PAUSED }
        val failedCount = rawEntries.count { it.state == DownloadState.FAILED }
        val totalSizeBytes = rawEntries.sumOf { entry ->
            progress[entry.key]?.bytesDownloaded?.takeIf { it > 0L } ?: entry.sizeBytes
        }
        // Count completed episodes as 1.0 alongside active episodes so finishing
        // one episode advances overall progress instead of resetting the bar to 0%.
        val overallFraction = rawEntries.map { entry ->
            if (entry.isComplete) {
                1f
            } else {
                ((progress[entry.key]?.percent ?: 0f) / 100f).coerceIn(0f, 1f)
            }
        }.average().toFloat().coerceIn(0f, 1f)
        DownloadGroup(
            titleKey = titleKey,
            card = AnimeCard(
                sourceId = representative.sourceId,
                url = representative.animeUrl,
                title = representative.title,
                posterUrl = posterUrl,
                sourceName = representative.sourceName,
            ),
            entries = sortedEpisodes,
            totalSizeBytes = totalSizeBytes,
            activeCount = activeCount,
            pausedCount = pausedCount,
            failedCount = failedCount,
            aggregateFraction = overallFraction,
        )
    }
    .sortedWith(
        compareByDescending<DownloadGroup> { it.activeCount > 0 }
            .thenByDescending { it.pausedCount > 0 || it.failedCount > 0 }
            .thenByDescending { group -> group.entries.maxOf { it.createdAt } },
    )

/**
 * Grouped show card for the Library Downloads tab.
 *
 * Keeps poster, title, total size, View detail action, group delete and expand/collapse in one
 * header, with each episode listed cleanly underneath so multi-episode shows do not repeat the
 * same cover art and title down the screen.
 */
@Composable
internal fun DownloadGroupCard(
    group: DownloadGroup,
    expanded: Boolean,
    selectionMode: Boolean,
    selectedKeys: Set<String>,
    statusFor: (DownloadEntry) -> EpisodeDownloadStatus,
    onToggleExpand: () -> Unit,
    onToggleGroupSelect: () -> Unit,
    onToggleEpisodeSelect: (String) -> Unit,
    onEnterSelectionWith: (String) -> Unit,
    onOpenDetail: () -> Unit,
    onDeleteGroup: () -> Unit,
    onPlay: (DownloadEntry) -> Unit,
    onPause: (String) -> Unit,
    onResume: (String) -> Unit,
    onPrioritize: (String) -> Unit = {},
    onDeleteEpisode: (DownloadEntry) -> Unit,
    hasMultipleQueued: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.wb
    val cardShape = RoundedCornerShape(18.dp)
    val selectedInGroup = group.entries.count { it.key in selectedKeys }
    val allSelected = selectedInGroup == group.entries.size && group.entries.isNotEmpty()
    val someSelected = selectedInGroup > 0 && !allSelected
    val headerInteraction = rememberFocusInteraction()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(tokens.colors.surfaceCard)
            .border(
                width = 1.dp,
                color = if (selectionMode && selectedInGroup > 0) {
                    tokens.colors.accent.copy(alpha = 0.65f)
                } else {
                    tokens.colors.borderSubtle
                },
                shape = cardShape,
            ),
    ) {
        // Group header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .adaptiveFocus(headerInteraction, RoundedCornerShape(18.dp), scale = false)
                .clickable(
                    interactionSource = headerInteraction,
                    indication = LocalIndication.current,
                    onClick = if (selectionMode) onToggleGroupSelect else onToggleExpand,
                )
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (selectionMode) {
                SelectionIndicator(
                    selected = allSelected,
                    partial = someSelected,
                )
            }

            WbAsyncImage(
                url = group.card.posterUrl,
                contentDescription = group.card.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .width(GROUP_POSTER_WIDTH)
                    .height(GROUP_POSTER_HEIGHT)
                    .clip(RoundedCornerShape(10.dp)),
                fallbackLabel = group.card.title,
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = group.card.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                val episodeCountLabel = if (group.entries.size == 1) {
                    stringResource(R.string.downloads_episode_count_one)
                } else {
                    stringResource(R.string.downloads_episode_count_many, group.entries.size)
                }
                val sizeLabel = group.totalSizeBytes.takeIf { it > 0L }?.let(::formatBytes)
                val metaParts = listOfNotNull(
                    episodeCountLabel,
                    sizeLabel,
                    group.card.sourceName.takeIf { it.isNotBlank() },
                )

                Text(
                    text = metaParts.joinToString(" · "),
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                if (group.activeCount > 0 || group.pausedCount > 0 || group.failedCount > 0) {
                    val percent = (group.aggregateFraction * 100).toInt().coerceIn(0, 100)
                    val statusBadges = buildList {
                        if (group.activeCount > 0) {
                            add("${stringResource(R.string.downloads_active_count, group.activeCount)} · $percent%")
                        }
                        if (group.pausedCount > 0) {
                            add(stringResource(R.string.downloads_paused_count, group.pausedCount))
                        }
                        if (group.failedCount > 0) {
                            add(stringResource(R.string.downloads_failed_count, group.failedCount))
                        }
                    }.joinToString(" · ")
                    Text(
                        text = statusBadges,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = when {
                            group.activeCount > 0 -> tokens.colors.accent
                            group.failedCount > 0 -> tokens.colors.danger
                            else -> tokens.colors.textSecondary
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (group.activeCount > 0 || group.pausedCount > 0) {
                        Spacer(Modifier.height(2.dp))
                        LinearProgressIndicator(
                            progress = { group.aggregateFraction },
                            color = if (group.activeCount > 0) tokens.colors.accent else tokens.colors.textMuted,
                            trackColor = tokens.colors.surface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp)),
                        )
                    }
                }

                if (!selectionMode) {
                    Spacer(Modifier.height(2.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        GroupActionPill(
                            label = stringResource(R.string.downloads_view_detail),
                            icon = Icons.AutoMirrored.Rounded.OpenInNew,
                            onClick = onOpenDetail,
                        )
                        GroupIconPill(
                            contentDescription = stringResource(R.string.downloads_delete_group),
                            icon = Icons.Rounded.DeleteOutline,
                            onClick = onDeleteGroup,
                        )
                    }
                }
            }

            Icon(
                imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = null,
                tint = tokens.colors.textMuted,
                modifier = Modifier.size(22.dp),
            )
        }

        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                HorizontalDivider(
                    thickness = 1.dp,
                    color = tokens.colors.borderSubtle,
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    group.entries.forEach { entry ->
                        val status = statusFor(entry)
                        DownloadEpisodeRow(
                            entry = entry,
                            status = status,
                            selectionMode = selectionMode,
                            selected = entry.key in selectedKeys,
                            onClick = {
                                if (selectionMode) {
                                    onToggleEpisodeSelect(entry.key)
                                } else if (entry.isComplete && !status.unavailable) {
                                    onPlay(entry)
                                }
                            },
                            onLongClick = { onEnterSelectionWith(entry.key) },
                            onPause = { onPause(entry.key) },
                            onResume = { onResume(entry.key) },
                            onPrioritize = if (hasMultipleQueued && entry.state == DownloadState.QUEUED) {
                                { onPrioritize(entry.key) }
                            } else {
                                null
                            },
                            onDelete = { onDeleteEpisode(entry) },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DownloadEpisodeRow(
    entry: DownloadEntry,
    status: EpisodeDownloadStatus,
    selectionMode: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onPrioritize: (() -> Unit)? = null,
    onDelete: () -> Unit,
) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()
    val shape = RoundedCornerShape(12.dp)
    val playable = entry.isComplete && !status.unavailable
    val rowBg = when {
        selectionMode && selected -> tokens.colors.accent.copy(alpha = 0.14f)
        else -> tokens.colors.surfaceElevated
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .adaptiveFocus(interaction, shape, scale = false)
            .clip(shape)
            .background(rowBg)
            .then(
                if (selectionMode && selected) {
                    Modifier.border(1.dp, tokens.colors.accent.copy(alpha = 0.5f), shape)
                } else {
                    Modifier
                },
            )
            .combinedClickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (selectionMode) {
            SelectionIndicator(selected = selected, partial = false)
        } else {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(
                        if (playable) {
                            tokens.colors.accent.copy(alpha = 0.16f)
                        } else {
                            tokens.colors.surfaceCard
                        },
                    )
                    .border(
                        width = 1.dp,
                        color = if (playable) {
                            tokens.colors.accent.copy(alpha = 0.34f)
                        } else {
                            tokens.colors.borderSubtle
                        },
                        shape = RoundedCornerShape(9.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = if (playable) tokens.colors.accent else tokens.colors.textDisabled,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            val etaLabel = if (entry.state == DownloadState.DOWNLOADING && !status.unavailable) {
                formatEta(status.etaSeconds)
            } else {
                ""
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = entry.episodeDisplayName(),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = tokens.colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (etaLabel.isNotBlank()) {
                    Text(
                        text = etaLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = tokens.colors.accent,
                        maxLines = 1,
                    )
                }
            }

            val subtitleParts = listOfNotNull(
                statusLine(entry, status).takeIf { it.isNotBlank() },
                entry.streamLabel.takeIf { it.isNotBlank() && it != entry.episodeDisplayName() },
            )
            Text(
                text = subtitleParts.joinToString(" · "),
                style = MaterialTheme.typography.labelSmall,
                color = if (!entry.isComplete && entry.state != DownloadState.FAILED && !status.unavailable) {
                    tokens.colors.accent
                } else {
                    tokens.colors.textMuted
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            if (!entry.isComplete && !status.unavailable) {
                Spacer(Modifier.height(4.dp))
                val indeterminate = entry.state == DownloadState.QUEUED ||
                    (entry.state == DownloadState.DOWNLOADING && status.fraction <= 0.005f)
                if (indeterminate) {
                    LinearProgressIndicator(
                        color = tokens.colors.accent,
                        trackColor = tokens.colors.surface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp)),
                    )
                } else {
                    LinearProgressIndicator(
                        progress = { status.fraction },
                        color = if (entry.state == DownloadState.FAILED) {
                            tokens.colors.danger
                        } else if (entry.state == DownloadState.PAUSED) {
                            tokens.colors.textMuted
                        } else {
                            tokens.colors.accent
                        },
                        trackColor = tokens.colors.surface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp)),
                    )
                }
            }
        }

        if (!selectionMode) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onPrioritize != null) {
                    RowMiniIconButton(
                        icon = Icons.Rounded.VerticalAlignTop,
                        contentDescription = stringResource(R.string.downloads_move_to_top),
                        tint = tokens.colors.textSecondary,
                        onClick = onPrioritize,
                    )
                }
                EpisodeDownloadButton(
                    status = status,
                    onDownload = onResume,
                    onPause = onPause,
                    onResume = onResume,
                    onDelete = onDelete,
                )
                // Always show an explicit Cancel/Delete action on unfinished rows that offer
                // Pause/Resume/Retry so cancelling is never hidden behind a long-press.
                if (!entry.isComplete && (status.canPause || entry.state == DownloadState.PAUSED || entry.state == DownloadState.FAILED)) {
                    RowMiniIconButton(
                        icon = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.downloads_cancel_episode),
                        tint = tokens.colors.textMuted,
                        onClick = onDelete,
                    )
                }
            }
        }
    }
}

@Composable
private fun RowMiniIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    tint: Color,
    onClick: () -> Unit,
) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()
    val shape = RoundedCornerShape(999.dp)
    Box(
        modifier = Modifier
            .size(34.dp)
            .adaptiveFocus(interaction, shape, scale = false)
            .cinemaPressScale(interaction)
            .clip(shape)
            .background(tokens.colors.surfaceContainerHigh)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
private fun SelectionIndicator(
    selected: Boolean,
    partial: Boolean,
) {
    val tokens = MaterialTheme.wb
    val icon = when {
        selected -> Icons.Rounded.CheckCircle
        partial -> Icons.Rounded.RemoveCircleOutline
        else -> Icons.Rounded.RadioButtonUnchecked
    }
    val tint = if (selected || partial) tokens.colors.accent else tokens.colors.textMuted
    Icon(
        imageVector = icon,
        contentDescription = null,
        tint = tint,
        modifier = Modifier.size(22.dp),
    )
}

@Composable
private fun GroupActionPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()
    val shape = RoundedCornerShape(WbTokens.Radius.glassCapsule)
    Row(
        modifier = Modifier
            .adaptiveFocus(interaction, shape, scale = false)
            .cinemaPressScale(interaction)
            .clip(shape)
            .background(tokens.colors.surfaceContainerHigh)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tokens.colors.textPrimary,
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = tokens.colors.textPrimary,
            maxLines = 1,
        )
    }
}

@Composable
private fun GroupIconPill(
    contentDescription: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    tint: Color = MaterialTheme.wb.colors.textSecondary,
) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()
    val shape = RoundedCornerShape(WbTokens.Radius.glassCapsule)
    Box(
        modifier = Modifier
            .adaptiveFocus(interaction, shape, scale = false)
            .cinemaPressScale(interaction)
            .clip(shape)
            .background(tokens.colors.surfaceContainerHigh)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(horizontal = 10.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(15.dp),
        )
    }
}

internal fun DownloadEntry.episodeDisplayName(): String {
    val cleaned = episodeName.trim()
        .replace(DOWNLOAD_SEASON_EPISODE_PREFIX, "")
        .trim()
    if (cleaned.isNotBlank()) return cleaned
    return episodeNumber.takeIf { it >= 0f }?.let { number ->
        val label = if (number % 1f == 0f) number.toInt().toString() else number.toString()
        "Episode $label"
    } ?: episodeName.trim().ifBlank { streamLabel.ifBlank { title } }
}

private val DOWNLOAD_SEASON_EPISODE_PREFIX = Regex(
    """(?i)^(?:s(?:eason)?\s*\d+\s*[-xX·:.\s]*e(?:p\.?|pisode)?\s*\d+(?:\.\d+)?)\s*[-–—:|·•\s]*""",
)

/**
 * `47% · 1.2 GB of 2.6 GB · 5.4 MB/s`, `Paused · 1.2 GB`, `On removed storage`, `3.4 GB`.
 */
@Composable
private fun statusLine(entry: DownloadEntry, status: EpisodeDownloadStatus): String {
    if (status.unavailable) return stringResource(R.string.download_state_unavailable)

    val done = formatBytes(status.sizeBytes)
    val percent = (status.fraction * 100).toInt()
    val speed = formatSpeed(status.bytesPerSecond)

    return when (entry.state) {
        DownloadState.QUEUED -> if (status.sizeBytes > 0L) {
            "${stringResource(R.string.download_state_queued)} · $done"
        } else {
            stringResource(R.string.download_state_queued)
        }

        DownloadState.DOWNLOADING -> {
            val base = if (status.totalBytes > 0L) {
                stringResource(
                    R.string.download_state_downloading_of,
                    percent,
                    done,
                    formatBytes(status.totalBytes),
                )
            } else {
                stringResource(R.string.download_state_downloading, percent, done)
            }
            listOfNotNull(
                base,
                speed.takeIf { it.isNotBlank() },
            ).joinToString(" · ")
        }

        DownloadState.PAUSED -> {
            val reason = status.errorMessage.takeIf { it.isNotBlank() && status.pauseReason == "wifi" }
            if (reason != null) {
                listOfNotNull(reason, done.takeIf { status.sizeBytes > 0L }).joinToString(" · ")
            } else if (status.sizeBytes > 0L) {
                stringResource(R.string.download_state_paused, done)
            } else {
                "Paused"
            }
        }

        DownloadState.FAILED -> status.errorMessage.takeIf { it.isNotBlank() }
            ?: stringResource(R.string.download_state_failed)

        DownloadState.COMPLETED -> done
    }
}

private val GROUP_POSTER_WIDTH = 74.dp
private val GROUP_POSTER_HEIGHT = 108.dp
