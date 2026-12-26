package space.nicart.watchbox.ui.download

import androidx.compose.foundation.shape.CircleShape
import space.nicart.watchbox.core.ui.WbTokens
import space.nicart.watchbox.core.ui.cinemaPressScale

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.PlaylistAddCheck
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import okhttp3.Request
import space.nicart.watchbox.R
import space.nicart.watchbox.core.ui.adaptiveFocus
import space.nicart.watchbox.core.ui.rememberFocusInteraction
import space.nicart.watchbox.core.ui.wb
import space.nicart.watchbox.data.local.DownloadState
import space.nicart.watchbox.data.remote.SubtitleResult
import space.nicart.watchbox.domain.EpisodeEntry
import space.nicart.watchbox.domain.ServerVerification
import space.nicart.watchbox.domain.StreamOption
import space.nicart.watchbox.domain.SubtitleOption
import space.nicart.watchbox.ui.detail.episodeListHeading
import space.nicart.watchbox.ui.player.facets
import space.nicart.watchbox.ui.player.groupEpisodesBySeason
import space.nicart.watchbox.ui.player.serverOptions

/** What the picker is showing. */
sealed interface DownloadPickerState {
    data object Hidden : DownloadPickerState

    /**
     * Step 1 for series batch downloads: lets the viewer check/uncheck which episodes to queue
     * before picking the server & quality that will be applied across all selected episodes.
     */
    data class SelectEpisodes(
        val episodes: List<EpisodeEntry>,
        val selectedUrls: Set<String>,
        val isShortReels: Boolean = false,
    ) : DownloadPickerState

    /** Streams are being resolved, which takes as long as opening the player does. */
    data class Resolving(
        val episodeUrl: String,
        val batchEpisodeUrls: List<String> = emptyList(),
    ) : DownloadPickerState

    data class Ready(
        val episodeUrl: String,
        val episodeLabel: String,
        val streams: List<StreamOption>,
        /**
         * Whether the show is absent from the viewer's list.
         *
         * Drives an opt-out inside this step rather than a prompt after it: downloading
         * something is a stronger signal of intent than adding it to a list, so the
         * question is worth asking, but not worth a second dialog.
         */
        val offerWatchlist: Boolean = false,
        /** Whether it will be added, pre-set when offered at all. */
        val addToWatchlist: Boolean = false,
        /**
         * True while a progressive source may still report more servers.
         *
         * The list is usable already - these are real streams and any of them can be picked -
         * so it is shown rather than withheld, with a note that more are on the way.
         */
        val isLoadingMore: Boolean = false,
        /** Servers blocked behind Cloudflare awaiting manual verification in WebView. */
        val verificationServers: List<ServerVerification> = emptyList(),
        /** Servers currently re-resolving after the user completed manual verification. */
        val verifyingServers: Set<String> = emptySet(),
        /** Non-empty (> 1) when picking server & quality for a multi-episode batch download. */
        val batchEpisodeUrls: List<String> = emptyList(),
    ) : DownloadPickerState {
        val isBatch: Boolean get() = batchEpisodeUrls.size > 1
    }

    /**
     * Looking for subtitles to offer alongside the stream's own.
     *
     * Its own step rather than something done in the background, because it is a decision: the
     * files on offer are matched by title and episode, not cut for this release, so which one -
     * or whether to bother - is the viewer's call.
     */
    data class FindingSubtitles(
        val episodeUrl: String,
        val stream: StreamOption,
        val addToWatchlist: Boolean = false,
    ) : DownloadPickerState

    /**
     * What can be saved alongside the video.
     *
     * Carries the stream's own tracks as well as anything found online. Those are listed
     * rather than assumed: a stream supplying one subtitle in a language the viewer does not
     * read used to skip this step entirely and download without asking, which looked like
     * the picker was broken.
     */
    data class SubtitleChoice(
        val episodeUrl: String,
        val stream: StreamOption,
        val results: List<SubtitleResult>,
        val addToWatchlist: Boolean = false,
    ) : DownloadPickerState {
        /** The stream's own subtitles, saved whatever else is chosen here. */
        val ownSubtitles: List<SubtitleOption> get() = stream.subtitles
    }

    data class Failed(
        val message: String,
        val episodeUrl: String = "",
        val verificationRequest: Request? = null,
        val batchEpisodeUrls: List<String> = emptyList(),
    ) : DownloadPickerState
}

/**
 * Download picker modal: supports batch episode selection with checkboxes, resolves streams,
 * surfaces Cloudflare-gated servers for manual WebView verification, groups streams by quality
 * (one entry per server), and optionally picks a subtitle for single-episode downloads.
 */
@Composable
fun DownloadQualityDialog(
    state: DownloadPickerState,
    downloadStatus: Map<String, EpisodeDownloadStatus> = emptyMap(),
    onToggleBatchEpisode: (String) -> Unit = {},
    onSetBatchSelection: (Set<String>) -> Unit = {},
    onProceedBatchSelection: () -> Unit = {},
    onPick: (StreamOption) -> Unit,
    /** Downloads the video with the chosen subtitle alongside it. */
    onPickSubtitle: (SubtitleResult) -> Unit = {},
    /** Downloads the video on its own, leaving it without subtitles. */
    onSkipSubtitle: () -> Unit = {},
    /** Toggles whether the show is added to the viewer's list when the download starts. */
    onToggleWatchlist: (Boolean) -> Unit = {},
    /** Opens the visible WebView to manually verify a Cloudflare-gated server. */
    onVerifyServer: (ServerVerification) -> Unit = {},
    /** Opens the visible WebView when every server failed with a Cloudflare challenge. */
    onVerifyFailed: (Request) -> Unit = {},
    onDismiss: () -> Unit,
) {
    if (state is DownloadPickerState.Hidden) return

    val tokens = MaterialTheme.wb
    val dialogShape = RoundedCornerShape(22.dp)
    val isSelectStep = state is DownloadPickerState.SelectEpisodes
    val isSubtitleStep = state is DownloadPickerState.FindingSubtitles ||
        state is DownloadPickerState.SubtitleChoice
    val isError = state is DownloadPickerState.Failed

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 20.dp, vertical = 24.dp)
                .widthIn(max = DIALOG_MAX_WIDTH)
                .fillMaxWidth()
                .clip(dialogShape)
                .background(tokens.colors.surfaceDialog)
                .border(1.dp, tokens.colors.borderSubtle, dialogShape),
        ) {
            // Modal header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(tokens.colors.surfaceElevated)
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(
                            if (isError) {
                                tokens.colors.danger.copy(alpha = 0.16f)
                            } else {
                                tokens.colors.accent.copy(alpha = 0.16f)
                            },
                        )
                        .border(
                            width = 1.dp,
                            color = if (isError) {
                                tokens.colors.danger.copy(alpha = 0.34f)
                            } else {
                                tokens.colors.accent.copy(alpha = 0.34f)
                            },
                            shape = RoundedCornerShape(11.dp),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = when {
                            isError -> Icons.Rounded.ErrorOutline
                            isSelectStep -> Icons.AutoMirrored.Rounded.PlaylistAddCheck
                            isSubtitleStep -> Icons.Rounded.Subtitles
                            else -> Icons.Rounded.Download
                        },
                        contentDescription = null,
                        tint = if (isError) tokens.colors.danger else tokens.colors.accent,
                        modifier = Modifier.size(20.dp),
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = stringResource(
                            when {
                                isSelectStep -> R.string.download_batch_title
                                isSubtitleStep -> R.string.download_pick_subtitle
                                else -> R.string.download_pick_quality
                            },
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = tokens.colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    when (state) {
                        is DownloadPickerState.SelectEpisodes -> Text(
                            text = stringResource(
                                R.string.download_batch_selected_count,
                                state.selectedUrls.size,
                                state.episodes.size,
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = tokens.colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )

                        is DownloadPickerState.Ready -> Text(
                            text = if (state.isBatch) {
                                stringResource(
                                    R.string.download_batch_quality_subtitle,
                                    state.batchEpisodeUrls.size,
                                )
                            } else {
                                state.episodeLabel
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = tokens.colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )

                        else -> Unit
                    }
                }

                ModalCloseButton(onClick = onDismiss)
            }

            HorizontalDivider(thickness = 1.dp, color = tokens.colors.borderSubtle)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 16.dp),
            ) {
                when (state) {
                    is DownloadPickerState.SelectEpisodes -> {
                        BatchEpisodeSelectionContent(
                            state = state,
                            downloadStatus = downloadStatus,
                            onToggleEpisode = onToggleBatchEpisode,
                            onSetSelection = onSetBatchSelection,
                            onContinue = onProceedBatchSelection,
                            onDismiss = onDismiss,
                        )
                    }

                    is DownloadPickerState.Resolving -> {
                        LoadingStateCard(label = stringResource(R.string.download_resolving))
                    }

                    is DownloadPickerState.Failed -> {
                        Text(
                            text = state.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.colors.textSecondary,
                        )
                        Spacer(Modifier.height(16.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                        ) {
                            if (state.verificationRequest != null) {
                                ModalActionButton(
                                    label = stringResource(R.string.source_open_webview),
                                    icon = Icons.AutoMirrored.Rounded.OpenInNew,
                                    primary = true,
                                    onClick = { onVerifyFailed(state.verificationRequest) },
                                )
                            } else {
                                ModalActionButton(
                                    label = stringResource(R.string.download_delete_cancel),
                                    onClick = onDismiss,
                                )
                            }
                        }
                    }

                    is DownloadPickerState.Ready -> {
                        Text(
                            text = if (state.isBatch) {
                                stringResource(R.string.download_batch_quality_summary)
                            } else {
                                stringResource(R.string.download_pick_quality_summary)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.colors.textMuted,
                        )
                        Spacer(Modifier.height(12.dp))

                        val playableServers = remember(state.streams) {
                            state.streams.serverOptions()
                        }
                        val pendingVerifications = remember(state.verificationServers, playableServers) {
                            state.verificationServers.filter { v ->
                                playableServers.none { it == v.server || it.startsWith("${v.server}/") }
                            }
                        }
                        val groupedStreams = remember(state.streams) {
                            groupStreamsByQuality(state.streams)
                        }

                        // Scrolls rather than expanding: a source can return dozens of streams,
                        // and a dialog taller than the screen cannot be dismissed on a remote.
                        LazyColumn(
                            modifier = Modifier.heightIn(max = LIST_MAX_HEIGHT),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (pendingVerifications.isNotEmpty()) {
                                item(key = "verification-header") {
                                    VerificationSectionHeader()
                                }
                                items(
                                    items = pendingVerifications,
                                    key = { "verify-${it.server}" },
                                ) { verification ->
                                    VerificationServerRow(
                                        verification = verification,
                                        verifying = verification.server in state.verifyingServers,
                                        onVerify = { onVerifyServer(verification) },
                                    )
                                }
                            }

                            groupedStreams.forEach { group ->
                                item(key = "quality-${group.label}") {
                                    QualityGroupHeader(
                                        label = group.label,
                                        count = group.streams.size,
                                    )
                                }
                                itemsIndexed(
                                    items = group.streams,
                                    key = { index, _ -> "${group.label}-$index" },
                                ) { _, stream ->
                                    StreamRow(
                                        stream = stream,
                                        qualityLabel = group.label,
                                        onClick = { onPick(stream) },
                                    )
                                }
                            }
                        }

                        // Says the list is still filling, so a viewer looking for a server that
                        // has not arrived yet waits rather than picking a worse one.
                        if (state.isLoadingMore) {
                            Spacer(Modifier.height(12.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(tokens.colors.surfaceCard)
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                CircularProgressIndicator(
                                    color = tokens.colors.accent,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = stringResource(R.string.download_finding_more_servers),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.colors.textSecondary,
                                )
                            }
                        }

                        if (state.offerWatchlist) {
                            Spacer(Modifier.height(12.dp))
                            WatchlistCheckRow(
                                checked = state.addToWatchlist,
                                onCheckedChange = onToggleWatchlist,
                            )
                        }
                    }

                    is DownloadPickerState.FindingSubtitles -> {
                        LoadingStateCard(label = stringResource(R.string.download_finding_subtitles))
                    }

                    is DownloadPickerState.SubtitleChoice -> {
                        Text(
                            text = when {
                                state.ownSubtitles.isNotEmpty() ->
                                    stringResource(R.string.download_subtitle_included_summary)
                                state.results.isEmpty() ->
                                    stringResource(R.string.download_no_subtitles_found)
                                else -> stringResource(R.string.download_pick_subtitle_summary)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.colors.textMuted,
                        )

                        if (state.ownSubtitles.isNotEmpty() || state.results.isNotEmpty()) {
                            Spacer(Modifier.height(12.dp))
                            LazyColumn(
                                modifier = Modifier.heightIn(max = LIST_MAX_HEIGHT),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                itemsIndexed(
                                    items = state.ownSubtitles,
                                    key = { index, _ -> "own-$index" },
                                ) { _, subtitle ->
                                    IncludedSubtitleRow(subtitle = subtitle)
                                }

                                itemsIndexed(
                                    items = state.results,
                                    key = { index, _ -> "found-$index" },
                                ) { _, result ->
                                    SubtitleResultRow(
                                        result = result,
                                        onClick = { onPickSubtitle(result) },
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(16.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                        ) {
                            ModalActionButton(
                                label = stringResource(
                                    when {
                                        state.ownSubtitles.isNotEmpty() ->
                                            R.string.download_continue
                                        state.results.isEmpty() ->
                                            R.string.download_without_subtitles
                                        else -> R.string.download_skip_subtitles
                                    },
                                ),
                                primary = true,
                                onClick = onSkipSubtitle,
                            )
                        }
                    }

                    DownloadPickerState.Hidden -> Unit
                }
            }
        }
    }
}

private data class QualityStreamGroup(
    val label: String,
    val height: Int,
    val streams: List<StreamOption>,
)

/**
 * Groups streams by quality (highest resolution first) and keeps at most one entry per server
 * inside each quality group so the picker stays scannable.
 */
private fun groupStreamsByQuality(streams: List<StreamOption>): List<QualityStreamGroup> {
    data class Keyed(val label: String, val height: Int, val stream: StreamOption)

    val heightRegex = Regex("""(\d{3,4})""")
    val keyed = streams.map { stream ->
        val facets = stream.facets
        val rawQuality = facets.quality
            ?: stream.resolution.takeIf { it > 0 }?.let { "${it}p" }
        val height = when {
            stream.resolution > 0 -> stream.resolution
            rawQuality.equals("4K", ignoreCase = true) -> 2160
            rawQuality != null -> heightRegex.find(rawQuality)?.groupValues?.get(1)?.toIntOrNull() ?: 0
            else -> 0
        }
        val normalizedLabel = when {
            height >= 2160 -> "2160p (4K)"
            height > 0 -> "${height}p"
            !rawQuality.isNullOrBlank() -> rawQuality
            else -> "Auto"
        }
        Keyed(label = normalizedLabel, height = height, stream = stream)
    }

    return keyed
        .groupBy { it.label }
        .map { (label, items) ->
            val uniquePerServer = items
                .map { it.stream }
                .distinctBy { it.facets.server.lowercase() }
            QualityStreamGroup(
                label = label,
                height = items.first().height,
                streams = uniquePerServer,
            )
        }
        .sortedWith(
            compareByDescending<QualityStreamGroup> { it.height }
                .thenBy { it.label },
        )
}

@Composable
private fun VerificationSectionHeader() {
    val tokens = MaterialTheme.wb
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.VerifiedUser,
            contentDescription = null,
            tint = tokens.colors.accent,
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = stringResource(R.string.download_verification_section),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = tokens.colors.accent,
        )
    }
}

@Composable
private fun VerificationServerRow(
    verification: ServerVerification,
    verifying: Boolean,
    onVerify: () -> Unit,
) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()
    val shape = RoundedCornerShape(14.dp)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .adaptiveFocus(interaction, shape, scale = false)
            .clip(shape)
            .background(tokens.colors.accent.copy(alpha = 0.08f))
            .border(1.dp, tokens.colors.accent.copy(alpha = 0.32f), shape)
            .clickable(
                enabled = !verifying,
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onVerify,
            )
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = verification.server,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = tokens.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(
                    if (verifying) {
                        R.string.player_server_verifying
                    } else {
                        R.string.player_server_needs_verification
                    },
                ),
                style = MaterialTheme.typography.labelSmall,
                color = tokens.colors.accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (verifying) {
            CircularProgressIndicator(
                color = tokens.colors.accent,
                strokeWidth = 2.dp,
                modifier = Modifier.size(18.dp),
            )
        } else {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(tokens.colors.accent)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = null,
                    tint = tokens.colors.onAccent,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = stringResource(R.string.download_verify_button),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.colors.onAccent,
                )
            }
        }
    }
}

@Composable
private fun QualityGroupHeader(label: String, count: Int) {
    val tokens = MaterialTheme.wb
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(tokens.colors.accent.copy(alpha = 0.16f))
                .padding(horizontal = 9.dp, vertical = 3.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = tokens.colors.accent,
            )
        }
        Text(
            text = if (count == 1) {
                stringResource(R.string.downloads_server_count_one)
            } else {
                stringResource(R.string.downloads_server_count_many, count)
            },
            style = MaterialTheme.typography.labelSmall,
            color = tokens.colors.textMuted,
        )
    }
}

@Composable
private fun StreamRow(
    stream: StreamOption,
    qualityLabel: String,
    onClick: () -> Unit,
) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()
    val shape = RoundedCornerShape(14.dp)
    val facets = stream.facets
    val title = if (facets.server.equals(qualityLabel, ignoreCase = true) ||
        facets.server.equals(facets.quality, ignoreCase = true)
    ) {
        stream.label
    } else {
        facets.server
    }
    val subtitle = listOfNotNull(facets.dub, facets.detail)
        .joinToString(" · ")
        .takeIf { it.isNotBlank() && title != stream.label }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .adaptiveFocus(interaction, shape, scale = false)
            .clip(shape)
            .background(tokens.colors.surfaceCard)
            .border(1.dp, tokens.colors.borderSubtle, shape)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = tokens.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(tokens.colors.surfaceElevated)
                .border(1.dp, tokens.colors.borderSubtle, RoundedCornerShape(9.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Download,
                contentDescription = null,
                tint = tokens.colors.textSecondary,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun LoadingStateCard(label: String) {
    val tokens = MaterialTheme.wb
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(tokens.colors.surfaceCard)
            .padding(horizontal = 16.dp, vertical = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircularProgressIndicator(
            color = tokens.colors.accent,
            strokeWidth = 2.5.dp,
            modifier = Modifier.size(22.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = tokens.colors.textSecondary,
        )
    }
}

@Composable
private fun ModalCloseButton(onClick: () -> Unit) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = Modifier
            .size(34.dp)
            .adaptiveFocus(interaction, shape, scale = false)
            .clip(shape)
            .background(tokens.colors.surfaceCard)
            .border(1.dp, tokens.colors.borderSubtle, shape)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.Close,
            contentDescription = stringResource(R.string.downloads_cancel_selection),
            tint = tokens.colors.textSecondary,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun ModalActionButton(
    label: String,
    onClick: () -> Unit,
    icon: ImageVector? = null,
    primary: Boolean = false,
) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()
    val shape = RoundedCornerShape(10.dp)
    val fill = if (primary) tokens.colors.accent else tokens.colors.surfaceCard
    val contentColor = if (primary) tokens.colors.onAccent else tokens.colors.textPrimary

    Row(
        modifier = Modifier
            .adaptiveFocus(interaction, shape, scale = false)
            .clip(shape)
            .background(fill)
            .then(
                if (primary) Modifier else Modifier.border(1.dp, tokens.colors.borderDefault, shape),
            )
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(16.dp),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = contentColor,
        )
    }
}

@Composable
private fun SubtitleResultRow(result: SubtitleResult, onClick: () -> Unit) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()
    val shape = RoundedCornerShape(14.dp)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .adaptiveFocus(interaction, shape, scale = false)
            .clip(shape)
            .background(tokens.colors.surfaceContainerHigh)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 11.dp),
    ) {
        Text(
            text = result.name,
            style = MaterialTheme.typography.bodyMedium,
            color = tokens.colors.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = listOfNotNull(
                result.languageName.takeIf { it.isNotBlank() } ?: result.language,
                result.downloads.takeIf { it > 0 }?.let { "$it downloads" },
                "(HI)".takeIf { result.hearingImpaired },
            ).joinToString(" · "),
            style = MaterialTheme.typography.labelSmall,
            color = tokens.colors.textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun IncludedSubtitleRow(subtitle: SubtitleOption) {
    val tokens = MaterialTheme.wb
    val shape = RoundedCornerShape(14.dp)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(tokens.colors.surfaceContainerHigh)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.Check,
            contentDescription = null,
            tint = tokens.colors.accent,
            modifier = Modifier.size(16.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = subtitle.label,
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(R.string.download_subtitle_from_source),
                style = MaterialTheme.typography.labelSmall,
                color = tokens.colors.textMuted,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun WatchlistCheckRow(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()
    val shape = RoundedCornerShape(12.dp)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .adaptiveFocus(interaction, shape, scale = false)
            .clip(shape)
            .background(tokens.colors.surfaceContainerLow)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = { onCheckedChange(!checked) },
            )
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = null,
            colors = CheckboxDefaults.colors(
                checkedColor = tokens.colors.accent,
                uncheckedColor = tokens.colors.textMuted,
            ),
        )
        Text(
            text = stringResource(R.string.download_add_to_list),
            style = MaterialTheme.typography.bodyMedium,
            color = tokens.colors.textSecondary,
        )
    }
}

@Composable
private fun BatchEpisodeSelectionContent(
    state: DownloadPickerState.SelectEpisodes,
    downloadStatus: Map<String, EpisodeDownloadStatus>,
    onToggleEpisode: (String) -> Unit,
    onSetSelection: (Set<String>) -> Unit,
    onContinue: () -> Unit,
    onDismiss: () -> Unit,
) {
    val tokens = MaterialTheme.wb
    val seasonGroups = remember(state.episodes) { groupEpisodesBySeason(state.episodes) }
    val showSeasonHeaders = seasonGroups.size > 1
    val allUrls = remember(state.episodes) { state.episodes.map { it.url }.toSet() }
    val airedUrls = remember(state.episodes) {
        val now = System.currentTimeMillis()
        state.episodes.filterNot { it.isNotYetAired(now) }.map { it.url }.toSet()
    }
    val undownloadedUrls = remember(state.episodes, downloadStatus) {
        val now = System.currentTimeMillis()
        state.episodes.filter { ep ->
            val st = downloadStatus[ep.url]?.state
            (st == null || st == DownloadState.FAILED) && !ep.isNotYetAired(now)
        }.map { it.url }.toSet()
    }
    val selectAllTarget = airedUrls.ifEmpty { allUrls }
    val allSelected = selectAllTarget.isNotEmpty() && selectAllTarget.all { it in state.selectedUrls }

    // Quick selection chips: Select all / Clear, Not downloaded, and per-season toggles.
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        item(key = "toggle-all") {
            BatchQuickChip(
                label = stringResource(
                    if (allSelected) R.string.download_batch_clear else R.string.download_batch_select_all,
                ),
                selected = allSelected,
                onClick = { onSetSelection(if (allSelected) emptySet() else selectAllTarget) },
            )
        }
        if (undownloadedUrls.isNotEmpty() && undownloadedUrls != selectAllTarget) {
            val isExactUndownloaded = state.selectedUrls == undownloadedUrls
            item(key = "undownloaded") {
                BatchQuickChip(
                    label = stringResource(R.string.download_batch_select_undownloaded),
                    selected = isExactUndownloaded,
                    onClick = { onSetSelection(undownloadedUrls) },
                )
            }
        }
        if (showSeasonHeaders) {
            items(seasonGroups, key = { "season-chip-${it.season ?: -1}" }) { group ->
                val groupAiredUrls = group.episodes.filter { it.url in airedUrls }.map { it.url }.toSet()
                val groupTargetUrls = groupAiredUrls.ifEmpty { group.episodes.map { it.url }.toSet() }
                val groupAllSelected = groupTargetUrls.isNotEmpty() && groupTargetUrls.all { it in state.selectedUrls }
                val seasonLabel = group.season?.let { "Season $it" }
                    ?: stringResource(R.string.detail_episodes)
                BatchQuickChip(
                    label = seasonLabel,
                    selected = groupAllSelected,
                    onClick = {
                        val next = if (groupAllSelected) {
                            state.selectedUrls - group.episodes.map { it.url }.toSet()
                        } else {
                            state.selectedUrls + groupTargetUrls
                        }
                        onSetSelection(next)
                    },
                )
            }
        }
    }

    Spacer(Modifier.height(12.dp))

    LazyColumn(
        modifier = Modifier.heightIn(max = LIST_MAX_HEIGHT),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        seasonGroups.forEach { group ->
            if (showSeasonHeaders) {
                item(key = "batch-season-${group.season ?: -1}") {
                    val seasonLabel = group.season?.let { "Season $it" }
                        ?: stringResource(R.string.detail_episodes)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = seasonLabel,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = tokens.colors.accent,
                        )
                        HorizontalDivider(
                            modifier = Modifier.weight(1f),
                            thickness = 0.75.dp,
                            color = tokens.colors.borderSubtle,
                        )
                    }
                }
            }
            items(
                items = group.episodes,
                key = { "batch-ep-${it.url}" },
            ) { episode ->
                val checked = episode.url in state.selectedUrls
                val status = downloadStatus[episode.url]
                BatchEpisodeCheckboxRow(
                    episode = episode,
                    checked = checked,
                    status = status,
                    onToggle = { onToggleEpisode(episode.url) },
                )
            }
        }
    }

    Spacer(Modifier.height(14.dp))

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ModalActionButton(
            label = stringResource(R.string.download_delete_cancel),
            onClick = onDismiss,
        )
        val count = state.selectedUrls.size
        val continueInteraction = rememberFocusInteraction()
        val buttonShape = RoundedCornerShape(WbTokens.Radius.glassCapsule)
        val enabled = count > 0
        Row(
            modifier = Modifier
                .adaptiveFocus(continueInteraction, buttonShape, scale = false)
                .cinemaPressScale(continueInteraction)
                .clip(buttonShape)
                .background(
                    if (enabled) tokens.colors.heroPrimaryCta else tokens.colors.surfaceContainerHigh,
                )
                .clickable(
                    enabled = enabled,
                    interactionSource = continueInteraction,
                    indication = LocalIndication.current,
                    onClick = onContinue,
                )
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Download,
                contentDescription = null,
                tint = if (enabled) tokens.colors.heroOnPrimaryCta else tokens.colors.textMuted,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = stringResource(
                    if (state.isShortReels) {
                        R.string.download_batch_start_direct
                    } else {
                        R.string.download_batch_next_quality
                    },
                    count,
                ),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (enabled) tokens.colors.heroOnPrimaryCta else tokens.colors.textMuted,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun BatchQuickChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()
    val shape = RoundedCornerShape(999.dp)
    Box(
        modifier = Modifier
            .adaptiveFocus(interaction, shape, scale = false)
            .cinemaPressScale(interaction)
            .clip(shape)
            .background(
                if (selected) tokens.colors.accent.copy(alpha = 0.18f) else tokens.colors.surfaceContainerLow,
            )
            .border(
                width = 1.dp,
                color = if (selected) tokens.colors.accent.copy(alpha = 0.55f) else tokens.colors.borderSubtle,
                shape = shape,
            )
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) tokens.colors.accent else tokens.colors.textSecondary,
            maxLines = 1,
        )
    }
}

@Composable
private fun BatchEpisodeCheckboxRow(
    episode: EpisodeEntry,
    checked: Boolean,
    status: EpisodeDownloadStatus?,
    onToggle: () -> Unit,
) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()
    val shape = RoundedCornerShape(12.dp)
    val parsedHeading = remember(episode.url, episode.name, episode.tmdbName) {
        episode.episodeListHeading()
    }
    val unaired = remember(episode.url, episode.airDate, episode.dateUpload, episode.name) {
        episode.isNotYetAired()
    }
    val badgeText = when (status?.state) {
        DownloadState.COMPLETED -> stringResource(R.string.download_batch_status_downloaded)
        DownloadState.QUEUED,
        DownloadState.DOWNLOADING,
        DownloadState.PAUSED,
        -> stringResource(R.string.download_batch_status_active)
        else -> when {
            !parsedHeading.airTag.isNullOrBlank() -> parsedHeading.airTag
            unaired -> stringResource(R.string.download_batch_status_unaired)
            else -> null
        }
    }
    val episodeNumber = episode.number.takeIf { it > 0f }?.let { n ->
        if (n % 1f == 0f) n.toInt().toString() else n.toString()
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .adaptiveFocus(interaction, shape, scale = false)
            .clip(shape)
            .background(
                if (checked) {
                    tokens.colors.accent.copy(alpha = 0.10f)
                } else {
                    tokens.colors.surfaceContainerLow
                },
            )
            .border(
                width = 1.dp,
                color = if (checked) tokens.colors.accent.copy(alpha = 0.35f) else Color.Transparent,
                shape = shape,
            )
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onToggle,
            )
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = null,
            colors = CheckboxDefaults.colors(
                checkedColor = tokens.colors.accent,
                uncheckedColor = tokens.colors.textMuted,
            ),
        )

        if (episodeNumber != null) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(tokens.colors.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = episodeNumber,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.colors.textSecondary,
                    maxLines = 1,
                )
            }
        }

        Text(
            text = parsedHeading.title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Normal,
            color = if (unaired && !checked) tokens.colors.textSecondary else tokens.colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )

        if (badgeText != null) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(tokens.colors.surfaceContainerHigh)
                    .padding(horizontal = 7.dp, vertical = 2.dp),
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (status?.state == DownloadState.COMPLETED) {
                        tokens.colors.accent
                    } else {
                        tokens.colors.textMuted
                    },
                    maxLines = 1,
                )
            }
        }
    }
}

private val DIALOG_MAX_WIDTH = 460.dp
private val LIST_MAX_HEIGHT = 380.dp
