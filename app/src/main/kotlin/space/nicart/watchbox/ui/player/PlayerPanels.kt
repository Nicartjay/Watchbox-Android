package space.nicart.watchbox.ui.player

import androidx.compose.foundation.shape.CircleShape
import space.nicart.watchbox.core.ui.GlassVariant
import space.nicart.watchbox.core.ui.LiquidGlassSurface
import space.nicart.watchbox.core.ui.WbTokens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import space.nicart.watchbox.R
import space.nicart.watchbox.core.ui.adaptiveFocus
import space.nicart.watchbox.core.ui.rememberFocusInteraction
import space.nicart.watchbox.core.ui.wb
import space.nicart.watchbox.core.ui.wbType
import space.nicart.watchbox.data.remote.SubtitleResult
import space.nicart.watchbox.data.remote.labelRes
import space.nicart.watchbox.domain.EpisodeEntry
import space.nicart.watchbox.domain.ServerVerification
import space.nicart.watchbox.domain.StreamOption
import space.nicart.watchbox.domain.SubtitleGroup
import space.nicart.watchbox.ui.components.EPISODE_NUMBER_GAP
import space.nicart.watchbox.ui.components.EPISODE_NUMBER_MIN_SIZE
import space.nicart.watchbox.ui.components.NumberedEpisodeButton
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.foundation.border
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.RecordVoiceOver
import space.nicart.watchbox.ui.detail.episodeListTitle

/**
 * Player side panels + skip button.
 *
 * Panels follow NuvioMobile `features/player/PlayerSidePanel.kt`: a right-edge
 * drawer capped at 520dp, `surfaceElevated` fill, 16dp leading corners, scrim at
 * `Black@34%`, slide-in 250ms / slide-out 200ms.
 *
 * Internal because it takes internal track types and is only used from this package.
 */
@Composable
internal fun PlayerPanels(
    panel: PlayerPanel,
    state: PlayerUiState,
    onDismiss: () -> Unit,
    onSelectStream: (StreamOption) -> Unit,
    onSelectSubtitle: (Int) -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onSelectEpisode: (EpisodeEntry) -> Unit,
    onOpenSubtitleSettings: () -> Unit,
    onSearchSubtitles: () -> Unit,
    onApplySubtitle: (SubtitleResult) -> Unit,
    subtitleStyle: SubtitleStyle,
    onSetSubtitleSize: (SubtitleSize) -> Unit,
    onSetSubtitleBackground: (SubtitleBackground) -> Unit,
    onSetSubtitleEdgeWidth: (SubtitleEdgeWidth) -> Unit,
    onSetSubtitleColor: (Int) -> Unit,
    onMarkSync: (SyncMark) -> Unit,
    onCancelSync: () -> Unit,
    onNudgeSubtitleOffset: (Long) -> Unit,
    onResetSubtitleOffset: () -> Unit,
    onOpenSubtitleSync: () -> Unit,
    /**
     * Text tracks carried inside the stream itself, newest track list first.
     *
     * Separate from `state.subtitles`, which holds only what the source handed
     * over or the user downloaded. An MKV routinely embeds its own, and those had
     * no entry anywhere: the panel listed our list alone, so a file whose only
     * subtitles were embedded showed "Off" and nothing else, and the selection
     * effect disabled the text renderer because nothing was selected.
     */
    embeddedSubtitles: List<String> = emptyList(),
    /** Which embedded track is active, or -1. */
    selectedEmbeddedIndex: Int = -1,
    /** Selects an embedded track by index, or -1 to turn subtitles off. */
    onSelectEmbedded: (Int) -> Unit = {},
    /**
     * Audio tracks carried inside the stream itself.
     *
     * Shown in the same panel as the source's dubs because both answer "what language am I
     * hearing", but listed separately: choosing one of these is instant, while a dub reloads
     * the stream.
     */
    embeddedAudioTracks: List<EmbeddedAudioTrack> = emptyList(),
    /** Which embedded audio track is active, or -1 when the player's default stands. */
    selectedAudioIndex: Int = -1,
    /** Selects an embedded audio track by index. */
    onSelectAudioTrack: (Int) -> Unit = {},
    /** Opens the visible WebView for a server that needs manual Cloudflare verification. */
    onVerifyServer: (ServerVerification) -> Unit = {},
    onToggleNormalizeAudio: () -> Unit = {},
) {
    val visible = panel != PlayerPanel.NONE
    val panelFocus = remember { FocusRequester() }

    // Whether focus is anywhere inside the panel, so the retry loop below can stop asking.
    var panelHasFocus by remember { mutableStateOf(false) }

    /**
     * Changes whenever the panel gains something focus can land on.
     *
     * The search panel is the reason this exists. It opens while the request is in flight,
     * drawing a notice with nothing focusable in it, so the retries below all fail and the loop
     * ends. Results arrive hundreds of milliseconds later - longer now that four catalogues are
     * queried at once - and nothing asked for focus again, leaving rows that were perfectly
     * focusable with no way to reach them from a remote.
     *
     * Deliberately does not change while a download is running. That state keeps the same list
     * on screen with a spinner on one row, so re-homing focus would drag the viewer off whatever
     * they had moved to.
     */
    val focusableContent = when {
        panel != PlayerPanel.SUBTITLE_SEARCH -> null
        state.subtitleSearch is SubtitleSearchState.Results -> "results"
        // Both draw a retry button, which is focusable and is the only thing to press.
        state.subtitleSearch is SubtitleSearchState.Empty -> "empty"
        state.subtitleSearch is SubtitleSearchState.Failed -> "failed"
        else -> null
    }

    // Pull focus into the panel when it opens, so the D-pad acts on it rather than the
    // controls behind it, which stay laid out and focusable. Without this the panel could
    // be opened but never used with a remote: it is not adjacent to the controls in any
    // direction, so focus had no way to travel into it.
    //
    // Keyed on the panel, not just visibility, so switching straight from one panel to
    // another re-homes focus instead of leaving it on the row that was just replaced.
    // Retried because requestFocus reports success even when its target has no node yet,
    // which it does while the panel is still animating in.
    //
    // Stops as soon as focus lands. The loop used to run its full 720ms regardless, which
    // meant a viewer who moved down a list quickly was yanked back to the first row by a
    // later retry.
    LaunchedEffect(panel, focusableContent) {
        if (!visible) return@LaunchedEffect

        // Cleared before retrying, not trusted from the last panel. Swapping content removes the
        // focused node and onFocusChanged reports it, but not necessarily before this runs - and
        // a stale `true` would skip the request entirely, which is the very bug being fixed.
        panelHasFocus = false

        repeat(PANEL_FOCUS_ATTEMPTS) {
            withFrameNanos { }
            if (panelHasFocus) return@LaunchedEffect
            runCatching { panelFocus.requestFocus() }
            delay(PANEL_FOCUS_RETRY_MS)
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(200)),
        exit = fadeOut(tween(160)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.52f))
                .clickable(onClick = onDismiss),
        )
    }

    AnimatedVisibility(
        visible = visible,
        enter = slideInHorizontally(tween(250)) { it },
        exit = slideOutHorizontally(tween(200)) { it },
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.CenterEnd) {
            PlayerPanelSurface(
                panelFocus = panelFocus,
                onFocusPresent = { panelHasFocus = it },
            ) {
                when (panel) {
                    // The three axes below all end in the same place: a stream is
                    // chosen, not a track. Changing one axis carries the other two
                    // over where the new server has them, so picking a server does
                    // not silently discard a chosen resolution - see pickStream.
                    PlayerPanel.SERVER -> {
                        val tokens = MaterialTheme.wb
                        val current = state.selectedStream?.facets
                        val servers = state.streams.serverOptions()
                        val best = state.streams.serverBestQuality()
                        val pendingVerifications = state.verificationServers.filter { v ->
                            servers.none { it == v.server || it.startsWith("${v.server}/") }
                        }
                        val entries = pendingVerifications.map { it.server } + servers
                        val activeServerIndex = servers.indexOf(current?.server)
                        PanelList(
                            title = stringResource(R.string.player_server),
                            entries = entries,
                            selectedIndex = if (activeServerIndex >= 0) {
                                pendingVerifications.size + activeServerIndex
                            } else {
                                -1
                            },
                            // Cloudflare-gated servers sit at the top in the app's accent
                            // colour so manual verification is immediately visible; playable
                            // servers follow with their best resolution.
                            secondary = pendingVerifications.map { verification ->
                                if (verification.server in state.verifyingServers) {
                                    stringResource(R.string.player_server_verifying)
                                } else {
                                    stringResource(R.string.player_server_needs_verification)
                                }
                            } + servers.map { server ->
                                best[server]?.let {
                                    stringResource(R.string.player_server_up_to, it)
                                }
                            },
                            secondaryColors = pendingVerifications.map { tokens.colors.accent } +
                                List(servers.size) { null },
                            onSelect = { index ->
                                if (index < pendingVerifications.size) {
                                    pendingVerifications.getOrNull(index)?.let { verification ->
                                        if (verification.server !in state.verifyingServers) {
                                            onVerifyServer(verification)
                                        }
                                    }
                                } else {
                                    servers.getOrNull(index - pendingVerifications.size)?.let { server ->
                                        pickHighestOnServer(
                                            streams = state.streams,
                                            server = server,
                                            dub = current?.dub,
                                        )?.let(onSelectStream)
                                    }
                                }
                            },
                        )
                    }

                    PlayerPanel.QUALITY -> {
                        val current = state.selectedStream?.facets
                        val choices = state.streams.qualityChoices(current?.server, current?.dub)
                        // Falls back to the flat list when the labels carry no
                        // resolution to group by, so this panel is never empty.
                        if (choices.isEmpty()) {
                            PanelList(
                                title = stringResource(R.string.player_quality),
                                entries = state.streams.map { it.label },
                                selectedIndex = state.streams
                                    .indexOfFirst { it.url == state.selectedStream?.url },
                                onSelect = { index ->
                                    state.streams.getOrNull(index)?.let(onSelectStream)
                                },
                            )
                        } else {
                            val requiresDub =
                                stringResource(R.string.player_quality_requires_dub_short)
                            PanelList(
                                title = stringResource(R.string.player_quality),
                                entries = choices.map { it.label },
                                // Matched by URL: a resolution is not unique, so
                                // comparing heights would tick the wrong row when
                                // a server offers the same one twice.
                                selectedIndex = choices.indexOfFirst {
                                    it.stream.url == state.selectedStream?.url
                                },
                                // Size, source and codec, since two rows at one
                                // resolution are otherwise indistinguishable.
                                secondary = choices.map { choice ->
                                    listOfNotNull(
                                        choice.requiresDub?.let { "$it $requiresDub" },
                                        choice.detail,
                                    ).joinToString(" · ").takeIf { it.isNotBlank() }
                                },
                                // The stream itself, not a height to resolve
                                // again - that is what made duplicate rows all
                                // land on the same file.
                                onSelect = { index ->
                                    choices.getOrNull(index)?.let { onSelectStream(it.stream) }
                                },
                            )
                        }
                    }

                    // Both kinds of audio choice in one panel. The tracks in the file come
                    // first: they apply instantly, whereas a dub row swaps the stream and
                    // rebuffers, so the cheaper choice is the one in reach.
                    PlayerPanel.DUB -> Column {
                        val current = state.selectedStream?.facets
                        val dubs = state.streams.dubOptions(current?.server)
                        val inFileLabel = stringResource(R.string.player_subtitle_embedded)
                        val otherLabel = stringResource(R.string.player_audio_other_streams)
                        val mixed = embeddedAudioTracks.isNotEmpty() && dubs.isNotEmpty()

                        PanelList(
                            title = stringResource(R.string.player_dub),
                            entries = embeddedAudioTracks.map { it.label } + dubs,
                            selectedIndex = when {
                                selectedAudioIndex >= 0 -> selectedAudioIndex
                                else -> dubs.indexOf(current?.dub)
                                    .takeIf { it >= 0 }
                                    ?.plus(embeddedAudioTracks.size)
                                    ?: -1
                            },
                            secondary = if (mixed) {
                                embeddedAudioTracks.map { inFileLabel } + dubs.map { otherLabel }
                            } else {
                                emptyList()
                            },
                            onSelect = { index ->
                                if (index < embeddedAudioTracks.size) {
                                    onSelectAudioTrack(index)
                                } else {
                                    dubs.getOrNull(index - embeddedAudioTracks.size)?.let { dub ->
                                        pickStream(
                                            streams = state.streams,
                                            server = current?.server,
                                            quality = current?.quality,
                                            dub = dub,
                                        )?.let(onSelectStream)
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f),
                        )

                        Spacer(Modifier.height(10.dp))

                        PanelActionRow(
                            label = stringResource(R.string.settings_normalize_audio),
                            onClick = onToggleNormalizeAudio,
                            icon = Icons.Rounded.GraphicEq,
                            value = if (state.normalizeAudio) "On" else "Off",
                            highlighted = state.normalizeAudio,
                        )
                    }

                    // Track choice and appearance in one panel: both are "the
                    // subtitle settings" as far as the user is concerned, and
                    // appearance is most often adjusted while watching something
                    // whose subtitles are hard to read.
                    PlayerPanel.SUBTITLES -> Column {
                        // One list over three sources: off, the stream's own tracks,
                        // then ours. Embedded tracks come first because they need no
                        // download and are what a file arrives with.
                        val offLabel = stringResource(R.string.player_subtitles_off)
                        val embeddedLabel = stringResource(R.string.player_subtitle_embedded)
                        val downloadedLabel = stringResource(R.string.player_subtitle_downloaded)
                        PanelList(
                            title = stringResource(R.string.player_subtitles),
                            entries = listOf(offLabel) +
                                embeddedSubtitles +
                                state.subtitles.map { it.label },
                            selectedIndex = when {
                                state.selectedSubtitleIndex >= 0 ->
                                    1 + embeddedSubtitles.size + state.selectedSubtitleIndex
                                selectedEmbeddedIndex >= 0 -> 1 + selectedEmbeddedIndex
                                else -> 0
                            },
                            // Says where a track came from, so an embedded one is not
                            // mistaken for a download that failed to appear, and a
                            // downloaded one keeps the name it was saved under rather
                            // than having a badge folded into it.
                            secondary = listOf(null) +
                                embeddedSubtitles.map { embeddedLabel } +
                                state.subtitles.map { subtitle ->
                                    downloadedLabel.takeIf { subtitle.isDownloaded }
                                },
                            onSelect = { index ->
                                when {
                                    index == 0 -> {
                                        onSelectEmbedded(-1)
                                        onSelectSubtitle(-1)
                                    }
                                    index <= embeddedSubtitles.size -> {
                                        // This selection clears the source override without
                                        // recording an intermediate "Off" preference.
                                        onSelectEmbedded(index - 1)
                                    }
                                    else -> {
                                        onSelectEmbedded(-1)
                                        onSelectSubtitle(index - 1 - embeddedSubtitles.size)
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f, fill = false),
                        )

                        Spacer(Modifier.height(12.dp))

                        // Offered even when the source supplied tracks: the usual reason to
                        // come here is that the ones on offer are absent, wrong or out of sync.
                        if (!state.isShortReels) {
                            PanelActionRow(
                                label = stringResource(R.string.player_subtitle_search),
                                onClick = onSearchSubtitles,
                                icon = Icons.Rounded.Search,
                            )
                            Spacer(Modifier.height(8.dp))
                        }

                        PanelActionRow(
                            label = stringResource(R.string.player_subtitle_appearance),
                            onClick = onOpenSubtitleSettings,
                        )

                        Spacer(Modifier.height(8.dp))

                        // Next to search and appearance because they are the three answers
                        // to "these subtitles are wrong": missing, ugly, or mistimed.
                        //
                        // Carries its own value, and goes amber once a correction is set.
                        // Both, because they answer different questions: the colour says
                        // "this has been changed" at a glance across the whole panel, while
                        // the number says what it was changed to without opening it.
                        //
                        // Amber rather than the accent, matching every other rating and
                        // measurement in the app, and distinct from the accent the other
                        // rows use so an active correction stands out among them.
                        PanelActionRow(
                            label = stringResource(R.string.player_subtitle_sync),
                            onClick = onOpenSubtitleSync,
                            icon = Icons.Rounded.Schedule,
                            value = formatSubtitleOffset(state.subtitleOffsetMs)
                                .takeIf { state.subtitleOffsetMs != 0L },
                            highlighted = state.subtitleOffsetMs != 0L,
                        )
                    }

                    PlayerPanel.SUBTITLE_SEARCH -> SubtitleSearchPanel(
                        search = state.subtitleSearch,
                        onApply = onApplySubtitle,
                        onRetry = onSearchSubtitles,
                    )

                    PlayerPanel.SPEED -> PanelList(
                        title = stringResource(R.string.player_speed),
                        entries = SPEEDS.map { "${it}x" },
                        selectedIndex = SPEEDS.indexOfFirst { it == state.speed },
                        onSelect = { onSelectSpeed(SPEEDS[it]) },
                    )

                    PlayerPanel.EPISODES -> EpisodePanel(
                        state = state,
                        onSelect = onSelectEpisode,
                    )

                    PlayerPanel.SUBTITLE_STYLE -> SubtitleStylePanel(
                        style = subtitleStyle,
                        onSetSize = onSetSubtitleSize,
                        onSetBackground = onSetSubtitleBackground,
                        onSetEdgeWidth = onSetSubtitleEdgeWidth,
                        onSetColor = onSetSubtitleColor,
                    )

                    PlayerPanel.SUBTITLE_SYNC -> SubtitleSyncPanel(
                        offsetMs = state.subtitleOffsetMs,
                        calibration = state.syncCalibration,
                        embedded = state.subtitleIsEmbedded,
                        onMark = onMarkSync,
                        onCancel = onCancelSync,
                        onNudge = onNudgeSubtitleOffset,
                        onReset = onResetSubtitleOffset,
                    )

                    PlayerPanel.NONE -> Unit
                }
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun PlayerPanelSurface(
    panelFocus: FocusRequester,
    /** Reports whether focus is inside the panel, so the caller can stop requesting it. */
    onFocusPresent: (Boolean) -> Unit,
    content: @Composable () -> Unit,
) {
    val drawerShape = RoundedCornerShape(WbTokens.Radius.sheet)
    LiquidGlassSurface(
        shape = drawerShape,
        variant = GlassVariant.Regular,
        contentAlignment = Alignment.TopStart,
        modifier = Modifier
            .padding(top = 12.dp, bottom = 12.dp, end = 12.dp)
            .widthIn(max = 392.dp)
            .fillMaxWidth(0.88f)
            .fillMaxHeight(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                // Keeps D-pad focus inside the panel.
                .focusRequester(panelFocus)
                .onFocusChanged { onFocusPresent(it.hasFocus) }
                .focusProperties { exit = { FocusRequester.Cancel } }
                .focusGroup()
                .padding(22.dp),
        ) {
            content()
        }
    }
}

/**
 * Results from an online subtitle search.
 *
 * Every state of the search draws something, because a panel that opens empty while a request
 * is in flight is indistinguishable from one that is broken. Selecting a row downloads it and
 * turns it on in one step - a user who picked from this list wants to see that subtitle, not to
 * then find it again in the track list.
 */
@Composable
private fun SubtitleSearchPanel(
    search: SubtitleSearchState,
    onApply: (SubtitleResult) -> Unit,
    onRetry: () -> Unit,
) {
    val tokens = MaterialTheme.wb

    Column(modifier = Modifier.fillMaxSize()) {
        Text(
            text = stringResource(R.string.player_subtitle_search),
            style = MaterialTheme.typography.headlineSmall,
            color = tokens.colors.textPrimary,
            fontWeight = FontWeight.SemiBold,
        )

        Spacer(Modifier.height(16.dp))

        when (search) {
            is SubtitleSearchState.Searching -> PanelNotice(
                text = stringResource(R.string.player_subtitle_searching),
                busy = true,
            )

            is SubtitleSearchState.Empty -> PanelNotice(
                text = stringResource(R.string.player_subtitle_search_empty),
                actionLabel = stringResource(R.string.player_subtitle_search_retry),
                onAction = onRetry,
            )

            is SubtitleSearchState.Unsupported -> PanelNotice(
                text = stringResource(R.string.player_subtitle_search_unsupported),
            )

            is SubtitleSearchState.Failed -> PanelNotice(
                text = stringResource(R.string.player_subtitle_search_failed),
                actionLabel = stringResource(R.string.player_subtitle_search_retry),
                onAction = onRetry,
            )

            is SubtitleSearchState.Results -> SubtitleResultList(
                groups = search.groups,
                downloadingId = null,
                onApply = onApply,
            )

            // The list stays on screen during a download, with a spinner on the chosen row:
            // replacing it with a bare spinner would hide what was picked, and the download is
            // brief enough that the flash of an empty panel is worse than the wait.
            is SubtitleSearchState.Downloading -> SubtitleResultList(
                groups = search.previous,
                downloadingId = search.id,
                onApply = onApply,
            )

            // Applied is transient - the player closes this panel on seeing it - so there is
            // nothing to draw for either of these.
            SubtitleSearchState.Idle,
            SubtitleSearchState.Applied,
            -> Unit
        }
    }
}

/**
 * Search results, in a section per provider.
 *
 * Sectioned rather than merged because the catalogues overlap: the same file is listed in
 * several under different release names, so a flat list fills with near-duplicates that have to
 * be downloaded one at a time to tell apart. The heading is also the only way to learn which
 * catalogue suits your releases.
 */
@Composable
private fun SubtitleResultList(
    groups: List<SubtitleGroup>,
    downloadingId: String?,
    onApply: (SubtitleResult) -> Unit,
) {
    val tokens = MaterialTheme.wb

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        groups.forEach { group ->
            // Keyed by provider rather than by index, so a section does not adopt another's
            // scroll position when one of them is turned off in settings.
            item(key = "header-${group.provider.name}") {
                // A spinner beside a section that has not answered yet, so a slow provider
                // reads as "still coming" while the finished ones above are already usable.
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PanelSectionLabel(
                        text = stringResource(group.provider.labelRes()),
                    )
                    if (group.loading) {
                        Spacer(Modifier.width(8.dp))
                        CircularProgressIndicator(
                            color = tokens.colors.textMuted,
                            strokeWidth = 2.dp,
                            modifier = Modifier
                                .padding(top = 10.dp)
                                .size(12.dp),
                        )
                    }
                }
            }

            // Prefixed with the provider: the same file in two catalogues carries the same id,
            // and Compose throws outright on a duplicate key.
            items(group.results, key = { "${group.provider.name}-${it.id}" }) { result ->
            val interaction = rememberFocusInteraction()
            val busy = result.id == downloadingId

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .adaptiveFocus(interaction, RoundedCornerShape(12.dp), scale = false)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White.copy(alpha = 0.05f))
                    .clickable(
                        interactionSource = interaction,
                        indication = LocalIndication.current,
                        // Locked during a download so a second press cannot start a competing
                        // request that would finish out of order.
                        enabled = downloadingId == null,
                    ) { onApply(result) }
                    .padding(horizontal = 13.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = result.name,
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.colors.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        // Download count is the only quality signal these catalogues give that
                        // is not self-reported, so it is worth the second line.
                        text = buildString {
                            append(result.languageName.ifBlank { result.language }.uppercase())
                            if (result.downloads > 0) append("  ·  ${result.downloads} ↓")
                            if (result.hearingImpaired) append("  ·  HI")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.colors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (busy) {
                    CircularProgressIndicator(
                        color = tokens.colors.accent,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp),
                    )
                }
                }
            }
        }
    }
}

/** A line of explanation, optionally with a spinner or a retry action. */
@Composable
private fun PanelNotice(
    text: String,
    busy: Boolean = false,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val tokens = MaterialTheme.wb

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (busy) {
                CircularProgressIndicator(
                    color = tokens.colors.accent,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(18.dp),
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.colors.textMuted,
            )
        }

        if (actionLabel != null && onAction != null) {
            PanelActionRow(
                label = actionLabel,
                onClick = onAction,
                icon = Icons.Rounded.Search,
            )
        }
    }
}

@Composable
private fun PanelList(
    title: String,
    entries: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    /**
     * Optional note under an entry, indexed alongside [entries].
     *
     * Used to say that a row would also change something else - a resolution
     * carried only by another audio track, for instance. Kept as a parallel list
     * rather than folded into the label so the entry text stays the thing being
     * chosen, and a null leaves the row exactly as it was.
     */
    secondary: List<String?> = emptyList(),
    secondaryColors: List<Color?> = emptyList(),
) {
    val tokens = MaterialTheme.wb

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(18.dp)
                    .clip(CircleShape)
                    .background(tokens.colors.accent),
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = tokens.colors.textPrimary,
                fontWeight = FontWeight.Bold,
            )
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .padding(top = 14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            itemsIndexed(entries) { index, label ->
                val selected = index == selectedIndex
                val interaction = rememberFocusInteraction()
                val rowShape = RoundedCornerShape(12.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .adaptiveFocus(interaction, rowShape, scale = false)
                        .clip(rowShape)
                        .background(
                            if (selected) tokens.colors.accent.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.05f),
                        )
                        .clickable(
                            interactionSource = interaction,
                            indication = LocalIndication.current,
                        ) { onSelect(index) }
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = tokens.colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        secondary.getOrNull(index)?.let { note ->
                            Text(
                                text = note,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (selected) {
                                    tokens.colors.accent
                                } else {
                                    secondaryColors.getOrNull(index) ?: tokens.colors.textMuted
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (selected) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(tokens.colors.accent),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = tokens.colors.onAccent,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EpisodePanel(
    state: PlayerUiState,
    onSelect: (EpisodeEntry) -> Unit,
) {
    val tokens = MaterialTheme.wb

    Column(modifier = Modifier.fillMaxSize()) {
        Text(
            text = stringResource(R.string.player_episodes),
            style = MaterialTheme.typography.headlineSmall,
            color = tokens.colors.textPrimary,
            fontWeight = FontWeight.SemiBold,
        )

        if (state.isShortReels) {
            val gridState = rememberLazyGridState(
                initialFirstVisibleItemIndex = state.episodes
                    .indexOfFirst { it.url == state.episode?.url }
                    .coerceAtLeast(0),
            )
            LazyVerticalGrid(
                columns = GridCells.Adaptive(EPISODE_NUMBER_MIN_SIZE),
                state = gridState,
                modifier = Modifier.fillMaxWidth().weight(1f).padding(top = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(EPISODE_NUMBER_GAP),
                verticalArrangement = Arrangement.spacedBy(EPISODE_NUMBER_GAP),
                contentPadding = PaddingValues(bottom = 8.dp),
            ) {
                itemsIndexed(state.episodes, key = { _, episode -> episode.url }) { index, episode ->
                    NumberedEpisodeButton(
                        number = episode.numberLabelOrIndex(index),
                        isCurrent = episode.url == state.episode?.url,
                        onClick = { onSelect(episode) },
                    )
                }
            }
            return@Column
        }

        val seasonGroups = remember(state.episodes) {
            groupEpisodesBySeason(state.episodes)
        }
        val namedSeasons = remember(seasonGroups) {
            seasonGroups.mapNotNull { it.season }
        }
        val showSeasonHeaders = namedSeasons.size > 1 ||
            (namedSeasons.size == 1 && seasonGroups.size > 1)
        val activeSeason = state.episode?.season

        // Precompute the LazyColumn item index of each season header + the currently playing row
        // so opening the panel lands right on the active episode and season chips jump smoothly.
        val (seasonHeaderIndex, activeItemIndex) = remember(seasonGroups, showSeasonHeaders, state.episode?.url) {
            val headerMap = HashMap<Int, Int>()
            var cursor = 0
            var activeIdx = 0
            seasonGroups.forEach { group ->
                if (showSeasonHeaders && group.season != null) {
                    headerMap[group.season] = cursor
                    cursor++
                }
                group.episodes.forEach { ep ->
                    if (ep.url == state.episode?.url) activeIdx = cursor
                    cursor++
                }
            }
            headerMap to activeIdx
        }

        val listState = rememberLazyListState(
            initialFirstVisibleItemIndex = (activeItemIndex - 1).coerceAtLeast(0),
        )
        val scope = rememberCoroutineScope()

        if (namedSeasons.size > 1) {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(namedSeasons, key = { "season-chip-$it" }) { seasonNum ->
                    val isCurrentSeason = seasonNum == activeSeason
                    val chipShape = RoundedCornerShape(999.dp)
                    val chipInteraction = rememberFocusInteraction()
                    Box(
                        modifier = Modifier
                            .adaptiveFocus(chipInteraction, chipShape, scale = false)
                            .clip(chipShape)
                            .background(
                                if (isCurrentSeason) tokens.colors.accent.copy(alpha = 0.22f)
                                else Color.White.copy(alpha = 0.08f),
                            )
                            .border(
                                width = 1.dp,
                                color = if (isCurrentSeason) tokens.colors.accent.copy(alpha = 0.65f)
                                else Color.White.copy(alpha = 0.12f),
                                shape = chipShape,
                            )
                            .clickable(
                                interactionSource = chipInteraction,
                                indication = LocalIndication.current,
                            ) {
                                seasonHeaderIndex[seasonNum]?.let { targetIdx ->
                                    scope.launch { listState.animateScrollToItem(targetIdx) }
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = "Season $seasonNum",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isCurrentSeason) FontWeight.Bold else FontWeight.Medium,
                            color = if (isCurrentSeason) tokens.colors.accent else tokens.colors.textPrimary,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(top = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            seasonGroups.forEachIndexed { groupIdx, group ->
                if (showSeasonHeaders) {
                    val seasonLabel = group.season?.let { "Season $it" } ?: "Episodes"
                    val isCurrentGroup = group.season != null && group.season == activeSeason
                    item(key = "season-header-${group.season ?: "other"}-$groupIdx") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    top = if (groupIdx == 0) 2.dp else 10.dp,
                                    bottom = 2.dp,
                                ),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = seasonLabel.uppercase(),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (isCurrentGroup) tokens.colors.accent else tokens.colors.textSecondary,
                                maxLines = 1,
                            )
                            Text(
                                text = "${group.episodes.size}",
                                style = MaterialTheme.wbType.tabularSm,
                                color = tokens.colors.textMuted,
                                maxLines = 1,
                            )
                            HorizontalDivider(
                                modifier = Modifier.weight(1f),
                                thickness = 0.75.dp,
                                color = if (isCurrentGroup) {
                                    tokens.colors.accent.copy(alpha = 0.35f)
                                } else {
                                    Color.White.copy(alpha = 0.12f)
                                },
                            )
                        }
                    }
                }

                items(items = group.episodes, key = { it.url }) { episode ->
                    val selected = episode.url == state.episode?.url
                    val interaction = rememberFocusInteraction()
                    val rowShape = RoundedCornerShape(12.dp)
                    val cleanTitle = remember(episode.displayName, episode.tmdbName, episode.numberLabel) {
                        episode.episodeListTitle()
                    }
                    val epLabel = episode.numberLabel?.let { "Episode $it" }
                    val showSubLabel = !epLabel.isNullOrBlank() &&
                        !cleanTitle.equals(epLabel, ignoreCase = true)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .adaptiveFocus(interaction, rowShape, scale = false)
                            .clip(rowShape)
                            .background(
                                if (selected) tokens.colors.accent.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.05f),
                            )
                            .clickable(
                                interactionSource = interaction,
                                indication = LocalIndication.current,
                            ) { onSelect(episode) }
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            if (showSubLabel) {
                                Text(
                                    text = epLabel!!,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (selected) tokens.colors.accent else tokens.colors.textMuted,
                                )
                            }
                            Text(
                                text = cleanTitle,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = tokens.colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (selected) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(tokens.colors.accent),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = tokens.colors.onAccent,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

internal data class EpisodeSeasonGroup(
    val season: Int?,
    val episodes: List<EpisodeEntry>,
)

/** Groups episodes sequentially by [EpisodeEntry.season] while preserving episode order within each season. */
internal fun groupEpisodesBySeason(episodes: List<EpisodeEntry>): List<EpisodeSeasonGroup> {
    if (episodes.isEmpty()) return emptyList()
    val groups = LinkedHashMap<Int?, MutableList<EpisodeEntry>>()
    episodes.forEach { ep ->
        groups.getOrPut(ep.season) { mutableListOf() }.add(ep)
    }
    return groups.entries
        .sortedWith(compareBy(nullsLast()) { it.key })
        .map { (season, list) -> EpisodeSeasonGroup(season = season, episodes = list) }
}

private val SPEEDS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)

/**
 * A plain action row for the panel footer.
 *
 * Styled unlike the selectable rows above it: it navigates rather than selecting,
 * and making it look selectable would suggest it is another subtitle track.
 */
@Composable
private fun PanelActionRow(
    label: String,
    onClick: () -> Unit,
    icon: ImageVector = Icons.Rounded.Tune,
    /**
     * When false the row stays in place, dimmed and inert.
     *
     * Disabling beats removing for a row whose own action makes it redundant. A row
     * that vanishes under the D-pad takes the focus with it, and Compose does not
     * re-home focus when the focused node leaves the tree - the remote goes dead and
     * only Back recovers. Keeping the row keeps the focus target.
     */
    enabled: Boolean = true,
    /** Set when another row needs to hand focus here after disabling itself. */
    focusRequester: FocusRequester? = null,
    /**
     * Current value, shown at the trailing edge.
     *
     * For a row that opens a sub-panel this answers "what is it set to" without opening it -
     * otherwise the only way to know a correction is active is to go and look.
     */
    value: String? = null,
    /**
     * Tints the icon, label and value.
     *
     * Used to mark a row as carrying a non-default setting, which a label alone cannot say.
     */
    highlighted: Boolean = false,
) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()

    val rowShape = RoundedCornerShape(12.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(focusRequester?.let { Modifier.focusRequester(it) } ?: Modifier)
            .adaptiveFocus(interaction, rowShape, scale = false)
            .clip(rowShape)
            .background(
                when {
                    highlighted -> tokens.colors.warning.copy(alpha = 0.16f)
                    enabled -> Color.White.copy(alpha = 0.08f)
                    else -> Color.White.copy(alpha = 0.03f)
                },
            )
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                enabled = enabled,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = when {
                !enabled -> tokens.colors.textDisabled
                highlighted -> tokens.colors.warning
                else -> tokens.colors.accent
            },
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = when {
                !enabled -> tokens.colors.textDisabled
                highlighted -> tokens.colors.warning
                else -> tokens.colors.textPrimary
            },
            modifier = Modifier.weight(1f),
        )

        // Trailing, so the label stays left-aligned with the rows above it and the values
        // line up with each other down the panel.
        value?.takeIf { it.isNotBlank() }?.let { shown ->
            Text(
                text = shown,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = if (highlighted) tokens.colors.warning else tokens.colors.textMuted,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

/**
 * Subtitle timing correction.
 *
 * Two ways to set it, because the useful one depends on what the user can tell:
 *
 *  - a measurement, when they can see the desync but not quantify it. They mark the
 *    moment a subtitle appears and the moment the line is spoken, and the gap between
 *    those positions is the correction.
 *  - a stepper, when they already know roughly how far out it is, or want to fine-tune
 *    what a measurement produced.
 *
 * Either mark may be taken first: which one comes first is itself the diagnosis
 * (subtitles early versus late), and requiring a fixed order would make the feature
 * unusable in half the cases it exists for. Once one is taken the other is the only one
 * left enabled, since two taps at the same event measure nothing.
 */
@Composable
private fun SubtitleSyncPanel(
    offsetMs: Long,
    calibration: SyncCalibration,
    /** True when the track is embedded in the stream and can only be delayed. */
    embedded: Boolean,
    onMark: (SyncMark) -> Unit,
    onCancel: () -> Unit,
    onNudge: (Long) -> Unit,
    onReset: () -> Unit,
) {
    val tokens = MaterialTheme.wb

    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = stringResource(R.string.player_subtitle_sync),
            style = MaterialTheme.typography.titleLarge,
            color = tokens.colors.textPrimary,
        )

        PanelSectionLabel(stringResource(R.string.player_subtitle_sync_offset))

        Text(
            text = formatSubtitleOffset(offsetMs),
            style = MaterialTheme.typography.displaySmall,
            fontWeight = FontWeight.Bold,
            color = if (offsetMs == 0L) tokens.colors.textSecondary else tokens.colors.accent,
        )

        Text(
            text = stringResource(R.string.player_subtitle_sync_hint),
            style = MaterialTheme.typography.labelSmall,
            color = tokens.colors.textMuted,
        )

        // Only for a track embedded in the stream, where it is a real constraint.
        //
        // Those have no file to parse, so the only way to move them is to hold the
        // decoder's own cues back - which delays a line but cannot surface one early. Said
        // here rather than left to be discovered by a stepper press that does nothing.
        if (embedded) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(tokens.colors.warning.copy(alpha = 0.14f))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Info,
                    contentDescription = null,
                    tint = tokens.colors.warning,
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = stringResource(R.string.player_subtitle_sync_embedded_warning),
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.colors.warning,
                )
            }
        }

        PanelSectionLabel(stringResource(R.string.player_subtitle_sync_measure))

        // Every row here can disable itself by being pressed, and Compose does not
        // re-home focus when the focused node stops being focusable - the remote goes
        // dead and only Back recovers. So each action names where focus should land
        // afterwards, and the request is made once rather than on a retry loop: these
        // rows are already on screen, so there is no node to wait for, and a loop would
        // fight the user for its duration.
        val subtitleFocus = remember { FocusRequester() }
        val spokenFocus = remember { FocusRequester() }
        val laterFocus = remember { FocusRequester() }

        // Requested on the next frame, not inline: the recomposition that disables the
        // row has to land first, or focus is moved and then immediately invalidated.
        var pendingFocus by remember { mutableStateOf<FocusRequester?>(null) }
        LaunchedEffect(pendingFocus) {
            val target = pendingFocus ?: return@LaunchedEffect
            withFrameNanos { }
            runCatching { target.requestFocus() }
            pendingFocus = null
        }

        // These two are the only controls in the panel that capture a moment rather than
        // set a value, so they are drawn as buttons rather than as list rows. Everything
        // else here is a choice or a nudge; these are a stopwatch, and mistaking one for a
        // menu entry is what makes the measurement hard to find.
        SyncMarkButton(
            label = stringResource(R.string.player_subtitle_sync_mark_subtitle),
            icon = Icons.Rounded.Subtitles,
            armed = calibration.firstMark == SyncMark.SUBTITLE,
            enabled = calibration.isEnabled(SyncMark.SUBTITLE),
            onClick = {
                // Arming disables this button, so focus moves to the mark still
                // outstanding; completing re-enables both, and the stepper is the
                // natural next stop.
                pendingFocus = if (calibration.isArmed) laterFocus else spokenFocus
                onMark(SyncMark.SUBTITLE)
            },
            focusRequester = subtitleFocus,
        )

        Spacer(Modifier.height(8.dp))

        SyncMarkButton(
            label = stringResource(R.string.player_subtitle_sync_mark_spoken),
            icon = Icons.Rounded.RecordVoiceOver,
            armed = calibration.firstMark == SyncMark.SPOKEN,
            enabled = calibration.isEnabled(SyncMark.SPOKEN),
            onClick = {
                pendingFocus = if (calibration.isArmed) laterFocus else subtitleFocus
                onMark(SyncMark.SPOKEN)
            },
            focusRequester = spokenFocus,
        )

        // The prompt is conditional, the button is not.
        //
        // Cancel stays in place and greys out instead of disappearing, because tapping
        // it is what makes it redundant: a row that removes itself under the D-pad takes
        // the focus with it and leaves the remote dead. Same for Reset below.
        if (calibration.isArmed) {
            Text(
                text = if (calibration.firstMark == SyncMark.SUBTITLE) {
                    stringResource(R.string.player_subtitle_sync_waiting_spoken)
                } else {
                    stringResource(R.string.player_subtitle_sync_waiting_subtitle)
                },
                style = MaterialTheme.typography.labelSmall,
                color = tokens.colors.accent,
                modifier = Modifier.padding(top = 4.dp),
            )
        }

        PanelActionRow(
            label = stringResource(R.string.player_subtitle_sync_cancel),
            onClick = {
                pendingFocus = subtitleFocus
                onCancel()
            },
            icon = Icons.Rounded.Close,
            enabled = calibration.isArmed,
        )

        PanelSectionLabel(stringResource(R.string.player_subtitle_sync_adjust))

        // Disabled below zero on an embedded track, where a negative offset cannot be
        // honoured. Leaving it live would let the value go negative and the subtitles not
        // move, which is the silent failure the warning above exists to prevent.
        //
        // Still enabled while the offset is positive: stepping down from +3s to +2s is a
        // reduction of a delay, not a negative shift, and that works.
        PanelActionRow(
            label = stringResource(R.string.player_subtitle_sync_earlier),
            onClick = { onNudge(-SUBTITLE_OFFSET_STEP_MS) },
            icon = Icons.Rounded.Remove,
            enabled = !embedded || offsetMs > 0L,
        )

        PanelActionRow(
            label = stringResource(R.string.player_subtitle_sync_later),
            onClick = { onNudge(SUBTITLE_OFFSET_STEP_MS) },
            icon = Icons.Rounded.Add,
            focusRequester = laterFocus,
        )

        PanelActionRow(
            label = stringResource(R.string.player_subtitle_sync_reset),
            onClick = {
                // Resetting to zero disables this row, so focus goes to the stepper
                // above it, which is always live.
                pendingFocus = laterFocus
                onReset()
            },
            icon = Icons.Rounded.Refresh,
            enabled = offsetMs != 0L,
        )
    }
}

/**
 * A tap-to-mark button for the two-tap sync measurement.
 *
 * Deliberately unlike the panel's other controls. Everything else here selects a value from
 * a list or nudges one; these capture the instant they are pressed, and drawn as list rows
 * they read as settings rather than as a stopwatch.
 *
 * Taller, accent-outlined, with an icon and a hint line, so the pair reads as one action
 * with two halves. The armed one fills solid, which is the clearest available signal that
 * a measurement is in progress and the other button is what completes it.
 */
@Composable
private fun SyncMarkButton(
    label: String,
    icon: ImageVector,
    armed: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    focusRequester: FocusRequester? = null,
) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()

    val background = when {
        armed -> tokens.colors.accent
        !enabled -> Color.White.copy(alpha = 0.03f)
        else -> Color.White.copy(alpha = 0.09f)
    }
    val content = when {
        armed -> tokens.colors.onAccent
        !enabled -> tokens.colors.textDisabled
        else -> tokens.colors.textPrimary
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(focusRequester?.let { Modifier.focusRequester(it) } ?: Modifier)
            .adaptiveFocus(interaction, RoundedCornerShape(14.dp), scale = false)
            .clip(RoundedCornerShape(14.dp))
            .background(background)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                enabled = enabled,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (armed) content else tokens.colors.accent.takeIf { enabled } ?: content,
            modifier = Modifier.size(22.dp),
        )

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = content,
            )
            Text(
                text = stringResource(R.string.player_subtitle_sync_tap_hint),
                style = MaterialTheme.typography.labelSmall,
                color = content.copy(alpha = 0.7f),
            )
        }

        // Only on the armed button, where it names what the fill means.
        if (armed) {
            Text(
                text = stringResource(R.string.player_subtitle_sync_marked),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = content,
            )
        }
    }
}

/**
 * Subtitle appearance, adjusted without leaving the player.
 *
 * Only the options worth changing mid-episode are here: size, background style,
 * edge weight and colour. Opacity and bold live in Settings, where there is room for
 * them and where they are rarely the thing that needs fixing right now.
 */
@Composable
private fun SubtitleStylePanel(
    style: SubtitleStyle,
    onSetSize: (SubtitleSize) -> Unit,
    onSetBackground: (SubtitleBackground) -> Unit,
    onSetEdgeWidth: (SubtitleEdgeWidth) -> Unit,
    onSetColor: (Int) -> Unit,
) {
    val tokens = MaterialTheme.wb

    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = stringResource(R.string.player_subtitle_appearance),
            style = MaterialTheme.typography.titleLarge,
            color = tokens.colors.textPrimary,
        )

        PanelSectionLabel(stringResource(R.string.settings_subtitle_size))
        SubtitleSize.entries.forEach { option ->
            PanelChoiceRow(
                label = option.label,
                selected = style.size == option,
                onClick = { onSetSize(option) },
            )
        }

        PanelSectionLabel(stringResource(R.string.settings_subtitle_background))
        SubtitleBackground.entries.forEach { option ->
            PanelChoiceRow(
                label = option.label,
                selected = style.background == option,
                onClick = { onSetBackground(option) },
            )
        }

        // Hidden unless it applies: an edge width means nothing with no edge drawn.
        if (style.usesEdge) {
            PanelSectionLabel(stringResource(R.string.settings_subtitle_edge_width))
            SubtitleEdgeWidth.entries.forEach { option ->
                PanelChoiceRow(
                    label = option.label,
                    selected = style.edgeWidth == option,
                    onClick = { onSetEdgeWidth(option) },
                )
            }
        }

        PanelSectionLabel(stringResource(R.string.settings_subtitle_color))
        SUBTITLE_TEXT_COLORS.forEach { (name, color) ->
            PanelChoiceRow(
                label = name,
                selected = style.textColor == color,
                onClick = { onSetColor(color) },
            )
        }
    }
}

@Composable
private fun PanelSectionLabel(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.wb.colors.textMuted,
        modifier = Modifier.padding(top = 12.dp, bottom = 2.dp),
    )
}

@Composable
private fun PanelChoiceRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    /**
     * When false the row is inert and dimmed.
     *
     * Disabled rather than hidden: the two sync marks are a pair, and removing one
     * mid-measurement would make the panel appear to lose a button.
     */
    enabled: Boolean = true,
    /** Set when something needs to move focus onto this row programmatically. */
    focusRequester: FocusRequester? = null,
) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(focusRequester?.let { Modifier.focusRequester(it) } ?: Modifier)
            .adaptiveFocus(interaction, RoundedCornerShape(10.dp), scale = false)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) tokens.colors.accent else Color.White.copy(alpha = 0.06f))
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                enabled = enabled,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = when {
                selected -> tokens.colors.onAccent
                !enabled -> tokens.colors.textDisabled
                else -> tokens.colors.textSecondary
            },
            modifier = Modifier.weight(1f),
        )
        if (selected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = tokens.colors.onAccent,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

/**
 * Retry budget for handing focus to a newly opened panel.
 *
 * Matches the controls' own budget: the panel slides in over several frames and has no
 * focusable node until it has composed, so a single attempt lands nowhere.
 */
private const val PANEL_FOCUS_ATTEMPTS = 12
private const val PANEL_FOCUS_RETRY_MS = 60L
