package space.nicart.watchbox.ui.library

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
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.RemoveCircleOutline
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
import space.nicart.watchbox.ui.components.WbAsyncImage
import space.nicart.watchbox.ui.download.EpisodeDownloadButton
import space.nicart.watchbox.ui.download.EpisodeDownloadStatus
import space.nicart.watchbox.ui.download.formatBytes

/** A show's downloaded (or downloading) episodes grouped under one Library card. */
internal data class DownloadGroup(
    val titleKey: String,
    val card: AnimeCard,
    val entries: List<DownloadEntry>,
    val totalSizeBytes: Long,
    val activeCount: Int,
    val aggregateFraction: Float,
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
    onDeleteEpisode: (DownloadEntry) -> Unit,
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

                if (group.activeCount > 0) {
                    val percent = (group.aggregateFraction * 100).toInt().coerceIn(0, 100)
                    Text(
                        text = "${stringResource(R.string.downloads_active_count, group.activeCount)} · $percent%",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = tokens.colors.accent,
                        maxLines = 1,
                    )
                    Spacer(Modifier.height(2.dp))
                    LinearProgressIndicator(
                        progress = { group.aggregateFraction },
                        color = tokens.colors.accent,
                        trackColor = tokens.colors.surface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp)),
                    )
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
            Text(
                text = entry.episodeDisplayName(),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = tokens.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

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
                LinearProgressIndicator(
                    progress = { status.fraction },
                    color = if (entry.state == DownloadState.FAILED) {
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

        if (!selectionMode) {
            EpisodeDownloadButton(
                status = status,
                onDownload = onResume,
                onPause = onPause,
                onResume = onResume,
                onDelete = onDelete,
            )
        }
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
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier = Modifier
            .adaptiveFocus(interaction, shape, scale = false)
            .clip(shape)
            .background(tokens.colors.surfaceElevated)
            .border(1.dp, tokens.colors.borderDefault, shape)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(horizontal = 10.dp, vertical = 6.dp),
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
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = Modifier
            .adaptiveFocus(interaction, shape, scale = false)
            .clip(shape)
            .background(tokens.colors.surfaceElevated)
            .border(1.dp, tokens.colors.borderDefault, shape)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(horizontal = 9.dp, vertical = 6.dp),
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

internal fun DownloadEntry.episodeDisplayName(): String = episodeName.ifBlank {
    episodeNumber.takeIf { it >= 0f }?.let { number ->
        val label = if (number % 1f == 0f) number.toInt().toString() else number.toString()
        "Episode $label"
    } ?: streamLabel.ifBlank { title }
}

/**
 * `47% · 1.2 GB of 2.6 GB`, `Paused · 1.2 GB`, `On removed storage`, `3.4 GB`.
 */
@Composable
private fun statusLine(entry: DownloadEntry, status: EpisodeDownloadStatus): String {
    if (status.unavailable) return stringResource(R.string.download_state_unavailable)

    val done = formatBytes(status.sizeBytes)
    val percent = (status.fraction * 100).toInt()

    return when (entry.state) {
        DownloadState.QUEUED -> stringResource(R.string.download_state_queued)

        DownloadState.DOWNLOADING -> if (status.totalBytes > 0L) {
            stringResource(
                R.string.download_state_downloading_of,
                percent,
                done,
                formatBytes(status.totalBytes),
            )
        } else {
            stringResource(R.string.download_state_downloading, percent, done)
        }

        DownloadState.PAUSED -> stringResource(R.string.download_state_paused, done)
        DownloadState.FAILED -> stringResource(R.string.download_state_failed)
        DownloadState.COMPLETED -> done
    }
}

private val GROUP_POSTER_WIDTH = 74.dp
private val GROUP_POSTER_HEIGHT = 108.dp
