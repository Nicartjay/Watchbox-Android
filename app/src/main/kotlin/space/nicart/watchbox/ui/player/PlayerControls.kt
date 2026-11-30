package space.nicart.watchbox.ui.player

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.filled.CastConnected
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import space.nicart.watchbox.R
import space.nicart.watchbox.core.ui.LocalLayoutMetrics
import space.nicart.watchbox.core.ui.adaptiveFocus
import space.nicart.watchbox.core.ui.rememberFocusInteraction
import space.nicart.watchbox.core.ui.wb
import space.nicart.watchbox.core.ui.wbType
import space.nicart.watchbox.domain.formatTimecode

/**
 * Cinema player control overlay — soft-rounded frosted glass chrome, left-anchored Back
 * with structured title & stream badges, tactile center transport tiles, accent timeline
 * with remaining-time readout, and a scrollable floating bottom action dock.
 */
data class PlayerMetrics(
    val horizontalPadding: Dp,
    val verticalPadding: Dp,
    val centerGap: Dp,
    val centerLift: Dp,
    val sliderBottomOffset: Dp,
    val sliderTouchHeight: Dp,
    val sliderScaleY: Float,
    val headerIconSize: Dp,
    val sideIconSize: Dp,
    val playIconSize: Dp,
)

fun playerMetricsFor(width: Dp): PlayerMetrics = when {
    width >= 1440.dp -> PlayerMetrics(
        28.dp, 24.dp, 56.dp, 8.dp, 26.dp, 28.dp, 0.72f, 22.dp, 32.dp, 40.dp,
    )

    width >= 1024.dp -> PlayerMetrics(
        24.dp, 20.dp, 44.dp, 8.dp, 22.dp, 26.dp, 0.74f, 21.dp, 30.dp, 38.dp,
    )

    width >= 768.dp -> PlayerMetrics(
        20.dp, 16.dp, 34.dp, 8.dp, 18.dp, 24.dp, 0.78f, 20.dp, 28.dp, 34.dp,
    )

    else -> PlayerMetrics(
        18.dp, 14.dp, 24.dp, 8.dp, 14.dp, 22.dp, 0.82f, 20.dp, 26.dp, 32.dp,
    )
}

/** Which side panel is open, if any. */
enum class PlayerPanel {
    NONE,
    SERVER,
    QUALITY,
    DUB,
    SUBTITLES,
    SUBTITLE_STYLE,
    SUBTITLE_SEARCH,
    SUBTITLE_SYNC,
    SPEED,
    EPISODES,
}

@Composable
fun PlayerControlsOverlay(
    state: PlayerUiState,
    metrics: PlayerMetrics,
    isPlaying: Boolean,
    isBuffering: Boolean,
    positionMs: Long,
    durationMs: Long,
    bufferedMs: Long,
    onPlayPause: () -> Unit,
    onSeek: (Long) -> Unit,
    onSeekBy: (Long) -> Unit,
    onNextEpisode: (() -> Unit)? = null,
    onBack: () -> Unit,
    onToggleLock: () -> Unit,
    onCycleAspect: () -> Unit,
    onOpenPanel: (PlayerPanel) -> Unit,
    isCasting: Boolean = false,
    castDeviceName: String? = null,
    onOpenCast: () -> Unit = {},
    hideTransport: Boolean = false,
    seekable: Boolean = state.selectedStream?.canSeek != false,
    downloadPercent: Int? = null,
    downloadFraction: Float? = null,
    playFocusRequester: FocusRequester? = null,
    onPlayFocusChanged: (Boolean) -> Unit = {},
    audioTrackCount: Int = 0,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize()) {
        // Soft cinematic vignettes keep controls razor-sharp over bright frames.
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(170.dp)
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = 0.80f),
                        0.6f to Color.Black.copy(alpha = 0.36f),
                        1.0f to Color.Transparent,
                    ),
                ),
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(240.dp)
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.4f to Color.Black.copy(alpha = 0.38f),
                        1.0f to Color.Black.copy(alpha = 0.86f),
                    ),
                ),
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = metrics.horizontalPadding),
        ) {
            PlayerHeader(
                state = state,
                metrics = metrics,
                onBack = onBack,
                onToggleLock = onToggleLock,
                isCasting = isCasting,
                castDeviceName = castDeviceName,
                onOpenCast = onOpenCast,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(top = metrics.verticalPadding * 0.6f),
            )

            if (!hideTransport) {
                CenterControls(
                    isPlaying = isPlaying,
                    isBuffering = isBuffering,
                    metrics = metrics,
                    onPlayPause = onPlayPause,
                    onSeekBy = onSeekBy,
                    canSeek = seekable,
                    onNextEpisode = onNextEpisode,
                    playFocusRequester = playFocusRequester,
                    onPlayFocusChanged = onPlayFocusChanged,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(bottom = metrics.centerLift),
                )
            }

            ProgressControls(
                state = state,
                metrics = metrics,
                positionMs = positionMs,
                durationMs = durationMs,
                bufferedMs = bufferedMs,
                onSeek = onSeek,
                seekable = seekable,
                downloadPercent = downloadPercent,
                downloadFraction = downloadFraction,
                onCycleAspect = onCycleAspect,
                onOpenPanel = onOpenPanel,
                audioTrackCount = audioTrackCount,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(bottom = metrics.sliderBottomOffset),
            )
        }
    }
}

@Composable
private fun PlayerHeader(
    state: PlayerUiState,
    metrics: PlayerMetrics,
    onBack: () -> Unit,
    onToggleLock: () -> Unit,
    isCasting: Boolean,
    castDeviceName: String?,
    onOpenCast: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.wb
    val type = MaterialTheme.wbType
    val tagShape = RoundedCornerShape(6.dp)

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        // Standard top-left Back tile
        HeaderIconButton(
            icon = Icons.AutoMirrored.Rounded.ArrowBack,
            size = metrics.headerIconSize,
            onClick = onBack,
        )

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = state.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                state.episodeLabel?.takeIf { it.isNotBlank() }?.let { episode ->
                    Text(
                        text = episode,
                        style = type.bodySm,
                        fontWeight = FontWeight.Medium,
                        color = Color.White.copy(alpha = 0.86f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }

                state.detail?.sourceName?.takeIf { it.isNotBlank() }?.let { source ->
                    Box(
                        modifier = Modifier
                            .clip(tagShape)
                            .background(Color.Black.copy(alpha = 0.50f))
                            .border(1.dp, Color.White.copy(alpha = 0.14f), tagShape)
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = source,
                            fontSize = 10.sp,
                            lineHeight = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White.copy(alpha = 0.86f),
                            maxLines = 1,
                        )
                    }
                }

                state.selectedStream?.facets?.quality?.takeIf { it.isNotBlank() }?.let { quality ->
                    Box(
                        modifier = Modifier
                            .clip(tagShape)
                            .background(tokens.colors.accent.copy(alpha = 0.22f))
                            .border(1.dp, tokens.colors.accent.copy(alpha = 0.45f), tagShape)
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = quality,
                            fontSize = 10.sp,
                            lineHeight = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = tokens.colors.accent,
                            maxLines = 1,
                        )
                    }
                }
            }

            if (isCasting && !castDeviceName.isNullOrBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.CastConnected,
                        contentDescription = null,
                        tint = tokens.colors.accent,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = stringResource(R.string.cast_now_casting, castDeviceName),
                        style = type.labelSm,
                        fontWeight = FontWeight.SemiBold,
                        color = tokens.colors.accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CastButton(
                isCasting = isCasting,
                size = metrics.headerIconSize,
                onClick = onOpenCast,
            )
            // Touch-only lock button; omitted on TV where a D-pad can trap itself on lock.
            if (!LocalLayoutMetrics.current.isFocusDriven) {
                HeaderIconButton(
                    icon = if (state.locked) Icons.Filled.Lock else Icons.Filled.LockOpen,
                    size = metrics.headerIconSize,
                    onClick = onToggleLock,
                )
            }
        }
    }
}

@Composable
private fun HeaderIconButton(
    icon: ImageVector,
    size: Dp,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    if (!enabled) return
    val interaction = rememberFocusInteraction()
    val shape = RoundedCornerShape(12.dp)

    Box(
        modifier = Modifier
            .size(size + 18.dp)
            .adaptiveFocus(interaction, shape, scale = false)
            .clip(shape)
            .background(Color.Black.copy(alpha = 0.52f))
            .border(1.dp, Color.White.copy(alpha = 0.16f), shape)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(size),
        )
    }
}

@Composable
private fun CenterControls(
    isPlaying: Boolean,
    isBuffering: Boolean,
    metrics: PlayerMetrics,
    onPlayPause: () -> Unit,
    onSeekBy: (Long) -> Unit,
    canSeek: Boolean = true,
    onNextEpisode: (() -> Unit)? = null,
    playFocusRequester: FocusRequester? = null,
    onPlayFocusChanged: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.wb
    val playTileSize = metrics.playIconSize + 30.dp
    val sideTileSize = metrics.sideIconSize + 24.dp
    val playShape = RoundedCornerShape(18.dp)
    val sideShape = RoundedCornerShape(14.dp)

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(metrics.centerGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val backInteraction = rememberFocusInteraction()
        val playInteraction = rememberFocusInteraction()
        val forwardInteraction = rememberFocusInteraction()
        val nextInteraction = rememberFocusInteraction()

        if (canSeek) {
            Box(
                modifier = Modifier
                    .size(sideTileSize)
                    .adaptiveFocus(backInteraction, sideShape)
                    .clip(sideShape)
                    .background(Color.Black.copy(alpha = 0.52f))
                    .border(1.dp, Color.White.copy(alpha = 0.18f), sideShape)
                    .clickable(
                        interactionSource = backInteraction,
                        indication = LocalIndication.current,
                    ) { onSeekBy(-10_000L) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Replay10,
                    contentDescription = "Back 10 seconds",
                    tint = Color.White,
                    modifier = Modifier.size(metrics.sideIconSize),
                )
            }
        }

        // Primary accent Play / Pause cinema tile
        Box(
            modifier = Modifier
                .size(playTileSize)
                .then(playFocusRequester?.let { Modifier.focusRequester(it) } ?: Modifier)
                .onFocusChanged { onPlayFocusChanged(it.isFocused) }
                .adaptiveFocus(playInteraction, playShape, borderColor = Color.White)
                .clip(playShape)
                .background(tokens.colors.accent.copy(alpha = 0.94f))
                .border(1.dp, Color.White.copy(alpha = 0.24f), playShape)
                .clickable(
                    interactionSource = playInteraction,
                    indication = LocalIndication.current,
                    enabled = !isBuffering,
                    onClick = onPlayPause,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (isBuffering) {
                CircularProgressIndicator(
                    color = tokens.colors.onAccent,
                    strokeWidth = 3.dp,
                    modifier = Modifier.size(metrics.playIconSize * 0.82f),
                )
            } else {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    tint = tokens.colors.onAccent,
                    modifier = Modifier.size(metrics.playIconSize),
                )
            }
        }

        if (canSeek) {
            Box(
                modifier = Modifier
                    .size(sideTileSize)
                    .adaptiveFocus(forwardInteraction, sideShape)
                    .clip(sideShape)
                    .background(Color.Black.copy(alpha = 0.52f))
                    .border(1.dp, Color.White.copy(alpha = 0.18f), sideShape)
                    .clickable(
                        interactionSource = forwardInteraction,
                        indication = LocalIndication.current,
                    ) { onSeekBy(10_000L) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Forward10,
                    contentDescription = "Forward 10 seconds",
                    tint = Color.White,
                    modifier = Modifier.size(metrics.sideIconSize),
                )
            }
        }

        if (onNextEpisode != null) {
            Box(
                modifier = Modifier
                    .size(sideTileSize)
                    .adaptiveFocus(nextInteraction, sideShape)
                    .clip(sideShape)
                    .background(Color.Black.copy(alpha = 0.52f))
                    .border(1.dp, Color.White.copy(alpha = 0.18f), sideShape)
                    .clickable(
                        interactionSource = nextInteraction,
                        indication = LocalIndication.current,
                        onClick = onNextEpisode,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = "Next episode",
                    tint = Color.White,
                    modifier = Modifier.size(metrics.sideIconSize),
                )
            }
        }
    }
}

@Composable
private fun ProgressControls(
    state: PlayerUiState,
    metrics: PlayerMetrics,
    positionMs: Long,
    durationMs: Long,
    bufferedMs: Long,
    onSeek: (Long) -> Unit,
    seekable: Boolean = true,
    downloadPercent: Int? = null,
    downloadFraction: Float? = null,
    onCycleAspect: () -> Unit,
    onOpenPanel: (PlayerPanel) -> Unit,
    audioTrackCount: Int = 0,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.wb
    val isFocusDriven = LocalLayoutMetrics.current.isFocusDriven
    val sliderInteraction = rememberFocusInteraction()
    val timelineSeek = remember(state.episode?.url, state.selectedStream?.url, seekable) {
        TimelineKeySeek()
    }
    val bufferedFraction = when {
        downloadFraction != null -> downloadFraction
        durationMs > 0 && bufferedMs > positionMs -> (bufferedMs.toFloat() / durationMs).coerceIn(0f, 1f)
        else -> 0f
    }
    val remainingMs = (durationMs - positionMs).coerceAtLeast(0L)

    Column(modifier = modifier) {
        // Timecode bar above scrubber: current position on left, remaining & total on right.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp)
                .padding(bottom = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TimeBadge(text = formatTimecode(positionMs), emphasize = true)

            downloadPercent?.let {
                TimeBadge(text = "Downloaded $it%", accent = true)
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (durationMs > 0L) {
                    Text(
                        text = "-${formatTimecode(remainingMs)}",
                        style = MaterialTheme.wbType.labelSm,
                        color = Color.White.copy(alpha = 0.65f),
                    )
                }
                TimeBadge(text = formatTimecode(durationMs))
            }
        }

        // Timeline scrubber with skip-segment markers and buffered progress band.
        Box(modifier = Modifier.fillMaxWidth()) {
            SkipSegmentMarkers(
                intervals = state.skipIntervals,
                durationMs = durationMs,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(metrics.sliderTouchHeight)
                    .padding(horizontal = SLIDER_THUMB_INSET),
            )

            Slider(
                enabled = seekable,
                value = if (durationMs > 0) {
                    (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
                } else {
                    0f
                },
                onValueChange = { fraction ->
                    if (durationMs > 0) onSeek((fraction * durationMs).toLong())
                },
                interactionSource = sliderInteraction,
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = tokens.colors.accent,
                    inactiveTrackColor = Color.White.copy(alpha = 0.22f),
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(metrics.sliderTouchHeight)
                    .then(
                        if (isFocusDriven) {
                            Modifier
                                .adaptiveFocus(sliderInteraction, RoundedCornerShape(6.dp), scale = false)
                                .onFocusChanged { if (!it.isFocused) timelineSeek.reset() }
                                .focusable(
                                    enabled = seekable && durationMs > 0L,
                                    interactionSource = sliderInteraction,
                                )
                                .onPreviewKeyEvent { event ->
                                    val native = event.nativeKeyEvent
                                    if (event.type == KeyEventType.KeyUp) {
                                        timelineSeek.keyUp(native.keyCode)
                                        return@onPreviewKeyEvent false
                                    }
                                    if (event.type != KeyEventType.KeyDown) {
                                        return@onPreviewKeyEvent false
                                    }
                                    if (!seekable) return@onPreviewKeyEvent false
                                    val target = timelineSeek.keyDown(
                                        keyCode = native.keyCode,
                                        repeatCount = native.repeatCount,
                                        eventTimeMs = native.eventTime,
                                        positionMs = positionMs,
                                        durationMs = durationMs,
                                    ) ?: return@onPreviewKeyEvent false
                                    onSeek(target)
                                    true
                                }
                        } else {
                            Modifier
                        },
                    )
                    .graphicsLayer { scaleY = metrics.sliderScaleY },
            )

            if (bufferedFraction > 0f) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .padding(horizontal = SLIDER_THUMB_INSET),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(bufferedFraction)
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(Color.White.copy(alpha = 0.30f)),
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Floating soft-rounded bottom action dock
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
        ) {
            val dockShape = RoundedCornerShape(14.dp)
            Surface(
                color = Color.Black.copy(alpha = 0.64f),
                shape = dockShape,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
            ) {
                Row(
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 5.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    ActionTile(
                        icon = Icons.Rounded.AspectRatio,
                        label = state.aspectMode.label,
                        onClick = onCycleAspect,
                    )
                    ActionTile(
                        icon = Icons.Rounded.Speed,
                        label = "${state.speed.formatSpeed()}x",
                        onClick = { onOpenPanel(PlayerPanel.SPEED) },
                        accented = state.speed != 1f,
                    )

                    val facets = state.selectedStream?.facets
                    val servers = state.streams.serverOptions()
                    val pendingVerificationCount = state.verificationServers.count { v ->
                        servers.none { it == v.server || it.startsWith("${v.server}/") }
                    }
                    val totalServers = servers.size + pendingVerificationCount
                    val qualities = state.streams.qualityChoices(facets?.server, facets?.dub)
                    val dubs = state.streams.dubOptions(facets?.server)

                    if (totalServers > 1 || (state.isLoadingMoreStreams && totalServers > 0)) {
                        ActionTile(
                            icon = Icons.Rounded.Dns,
                            label = facets?.server ?: stringResource(R.string.player_server),
                            onClick = { onOpenPanel(PlayerPanel.SERVER) },
                            loading = state.isLoadingMoreStreams,
                        )
                    }
                    if (qualities.size > 1) {
                        ActionTile(
                            icon = Icons.Rounded.HighQuality,
                            label = facets?.quality ?: stringResource(R.string.player_quality),
                            onClick = { onOpenPanel(PlayerPanel.QUALITY) },
                        )
                    }
                    if (dubs.size > 1 || audioTrackCount > 1) {
                        ActionTile(
                            icon = Icons.Rounded.Translate,
                            label = facets?.dub ?: stringResource(R.string.player_dub),
                            onClick = { onOpenPanel(PlayerPanel.DUB) },
                        )
                    }
                    if (servers.size <= 1 && qualities.size <= 1 && dubs.size <= 1 &&
                        state.streams.size > 1
                    ) {
                        ActionTile(
                            icon = Icons.Rounded.HighQuality,
                            label = facets?.quality
                                ?: facets?.server
                                ?: stringResource(R.string.player_quality),
                            onClick = { onOpenPanel(PlayerPanel.QUALITY) },
                        )
                    }
                    ActionTile(
                        icon = Icons.Rounded.ClosedCaption,
                        label = stringResource(R.string.player_subtitles),
                        onClick = { onOpenPanel(PlayerPanel.SUBTITLES) },
                        highlighted = state.subtitleOffsetMs != 0L,
                    )
                    if (state.episodes.size > 1) {
                        ActionTile(
                            icon = Icons.Filled.VideoLibrary,
                            label = stringResource(R.string.player_episodes),
                            onClick = { onOpenPanel(PlayerPanel.EPISODES) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TimeBadge(
    text: String,
    emphasize: Boolean = false,
    accent: Boolean = false,
) {
    val tokens = MaterialTheme.wb
    val shape = RoundedCornerShape(7.dp)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(
                if (accent) tokens.colors.accent.copy(alpha = 0.22f) else Color.Black.copy(alpha = 0.50f),
            )
            .border(
                width = 1.dp,
                color = if (accent) tokens.colors.accent.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.14f),
                shape = shape,
            )
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.wbType.labelSm,
            fontWeight = if (emphasize || accent) FontWeight.Bold else FontWeight.Medium,
            color = if (accent) tokens.colors.accent else Color.White,
        )
    }
}

@Composable
private fun ActionTile(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    highlighted: Boolean = false,
    accented: Boolean = false,
    loading: Boolean = false,
) {
    val tokens = MaterialTheme.wb
    val type = MaterialTheme.wbType
    val interaction = rememberFocusInteraction()
    val tileShape = RoundedCornerShape(10.dp)

    val tint = when {
        highlighted -> tokens.colors.warning
        accented -> tokens.colors.accent
        else -> Color.White
    }

    Row(
        modifier = Modifier
            .adaptiveFocus(interaction, tileShape, scale = false)
            .clip(tileShape)
            .background(
                when {
                    highlighted -> tokens.colors.warning.copy(alpha = 0.14f)
                    accented -> tokens.colors.accent.copy(alpha = 0.14f)
                    else -> Color.Transparent
                },
            )
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(horizontal = 11.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (loading) {
            CircularProgressIndicator(
                color = tint,
                strokeWidth = 2.dp,
                modifier = Modifier.size(17.dp),
            )
        } else {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(17.dp),
            )
        }
        Text(
            text = label,
            style = type.labelSm,
            fontWeight = FontWeight.SemiBold,
            color = tint,
            maxLines = 1,
        )
    }
}

/** Soft-rounded frosted unlock overlay when touch controls are locked. */
@Composable
fun LockedPlayerOverlay(
    onUnlock: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.wb
    val type = MaterialTheme.wbType
    val tileShape = RoundedCornerShape(18.dp)
    val badgeShape = RoundedCornerShape(8.dp)

    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(220.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f)),
                    ),
                ),
        )

        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(tileShape)
                    .background(Color.Black.copy(alpha = 0.62f))
                    .border(1.dp, tokens.colors.accent.copy(alpha = 0.45f), tileShape)
                    .clickable(onClick = onUnlock),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = "Unlock",
                    tint = tokens.colors.accent,
                    modifier = Modifier.size(30.dp),
                )
            }

            Box(
                modifier = Modifier
                    .clip(badgeShape)
                    .background(Color.Black.copy(alpha = 0.56f))
                    .border(1.dp, Color.White.copy(alpha = 0.16f), badgeShape)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text(
                    text = stringResource(R.string.player_locked),
                    style = type.bodySm,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                )
            }
        }
    }
}

private fun Float.formatSpeed(): String =
    if (this == this.toInt().toFloat()) this.toInt().toString() else "%.2f".format(this).trimEnd('0').trimEnd('.')

private val SLIDER_THUMB_INSET = 10.dp
