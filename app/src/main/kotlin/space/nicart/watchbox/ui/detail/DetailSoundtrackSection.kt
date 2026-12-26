package space.nicart.watchbox.ui.detail

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.delay
import space.nicart.watchbox.R
import space.nicart.watchbox.core.ui.adaptiveFocus
import space.nicart.watchbox.core.ui.cinemaPressScale
import space.nicart.watchbox.core.ui.rememberFocusInteraction
import space.nicart.watchbox.core.ui.wb
import space.nicart.watchbox.data.remote.OstTrack
import space.nicart.watchbox.ui.components.WbAsyncImage
import java.util.Locale

/**
 * Lightweight inline audio-only preview controller for Official Soundtrack / OST tracks.
 *
 * Plays one 30-second iTunes AAC preview at a time, lazily constructing an [ExoPlayer] on first
 * play and releasing it cleanly when the detail screen leaves composition.
 */
@Stable
class SoundtrackPreviewPlayer internal constructor(
    private val createPlayer: () -> ExoPlayer,
    private val onStartPlaying: () -> Unit,
) {
    private var player: ExoPlayer? = null

    var activeUrl by mutableStateOf<String?>(null)
        private set
    var isPlaying by mutableStateOf(false)
        private set
    var positionMs by mutableLongStateOf(0L)
        private set
    var durationMs by mutableLongStateOf(DEFAULT_PREVIEW_MS)
        private set

    fun toggle(url: String) {
        if (activeUrl == url) {
            val p = player ?: return
            if (p.isPlaying) {
                p.pause()
                isPlaying = false
            } else {
                onStartPlaying()
                if (p.playbackState == Player.STATE_ENDED) {
                    p.seekTo(0L)
                }
                p.play()
                isPlaying = true
            }
            return
        }

        val p = ensurePlayer()
        onStartPlaying()
        activeUrl = url
        positionMs = 0L
        durationMs = DEFAULT_PREVIEW_MS
        isPlaying = true
        p.setMediaItem(MediaItem.fromUri(url))
        p.prepare()
        p.playWhenReady = true
    }

    fun pause() {
        player?.pause()
        isPlaying = false
    }

    fun stop() {
        player?.stop()
        player?.clearMediaItems()
        activeUrl = null
        isPlaying = false
        positionMs = 0L
    }

    internal fun pollProgress() {
        val p = player ?: return
        if (activeUrl == null) return
        isPlaying = p.isPlaying
        val pos = p.currentPosition.coerceAtLeast(0L)
        val dur = p.duration.takeIf { it > 0L } ?: DEFAULT_PREVIEW_MS
        positionMs = pos
        durationMs = dur
    }

    fun release() {
        player?.release()
        player = null
        activeUrl = null
        isPlaying = false
        positionMs = 0L
    }

    private fun ensurePlayer(): ExoPlayer {
        player?.let { return it }
        return createPlayer().also { created ->
            created.addListener(
                object : Player.Listener {
                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (playbackState == Player.STATE_ENDED) {
                            activeUrl = null
                            isPlaying = false
                            positionMs = 0L
                        }
                    }

                    override fun onIsPlayingChanged(playing: Boolean) {
                        if (activeUrl != null) {
                            isPlaying = playing
                        }
                    }
                },
            )
            player = created
        }
    }

    companion object {
        private const val DEFAULT_PREVIEW_MS = 30_000L
    }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
fun rememberSoundtrackPreviewPlayer(
    resetKey: Any?,
    onStartPlaying: () -> Unit = {},
): SoundtrackPreviewPlayer {
    val context = LocalContext.current
    val onStartRef = androidx.compose.runtime.rememberUpdatedState(onStartPlaying)
    val controller = remember(context, resetKey) {
        SoundtrackPreviewPlayer(
            createPlayer = {
                val attrs = AudioAttributes.Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .setUsage(C.USAGE_MEDIA)
                    .build()
                ExoPlayer.Builder(context)
                    .setAudioAttributes(attrs, true)
                    .build()
            },
            onStartPlaying = { onStartRef.value() },
        )
    }

    LaunchedEffect(controller, controller.activeUrl, controller.isPlaying) {
        while (controller.activeUrl != null && controller.isPlaying) {
            controller.pollProgress()
            delay(100L)
        }
    }

    DisposableEffect(controller) {
        onDispose { controller.release() }
    }

    return controller
}

/**
 * Official Soundtrack / OST list mirroring WatchBox Desktop's `ost_section`:
 * single column on phones, 2 columns on tablets/TV, with inline 30-second AAC preview playback.
 */
@Composable
fun DetailSoundtrackSection(
    tracks: List<OstTrack>,
    previewPlayer: SoundtrackPreviewPlayer,
    isTablet: Boolean,
    horizontalPadding: Dp,
    modifier: Modifier = Modifier,
) {
    if (tracks.isEmpty()) return
    val tokens = MaterialTheme.wb

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            DetailSectionTitle(
                title = stringResource(R.string.detail_soundtrack_heading),
                isTablet = isTablet,
            )
            Text(
                text = stringResource(R.string.detail_soundtrack_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = tokens.colors.textMuted,
            )
        }

        if (isTablet) {
            tracks.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    pair.forEach { track ->
                        SoundtrackTrackRow(
                            track = track,
                            previewPlayer = previewPlayer,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                tracks.forEach { track ->
                    SoundtrackTrackRow(
                        track = track,
                        previewPlayer = previewPlayer,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun SoundtrackTrackRow(
    track: OstTrack,
    previewPlayer: SoundtrackPreviewPlayer,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()
    val cardShape = RoundedCornerShape(14.dp)
    val artShape = RoundedCornerShape(9.dp)

    val isCurrent = previewPlayer.activeUrl == track.previewUrl
    val isPlaying = isCurrent && previewPlayer.isPlaying
    val durationMs = previewPlayer.durationMs.coerceAtLeast(1L)
    val progress = if (isCurrent) {
        (previewPlayer.positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    val containerBg by animateColorAsState(
        targetValue = if (isCurrent) {
            tokens.colors.accent.copy(alpha = 0.14f)
        } else {
            tokens.colors.surfaceContainerLow
        },
        label = "ostRowBg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (isCurrent) {
            tokens.colors.accent.copy(alpha = 0.55f)
        } else {
            tokens.colors.borderSubtle
        },
        label = "ostRowBorder",
    )

    val subtitle = if (isCurrent) {
        val posSec = (previewPlayer.positionMs / 1000L).toInt().coerceAtLeast(0)
        val durSec = (durationMs / 1000L).toInt().coerceAtLeast(1)
        String.format(Locale.US, "%s  ·  0:%02d / 0:%02d", track.artist, posSec, durSec)
    } else if (track.album.isNotBlank()) {
        "${track.artist}  ·  ${track.album}"
    } else {
        track.artist
    }

    Box(
        modifier = modifier
            .adaptiveFocus(interaction, cardShape, scale = false)
            .cinemaPressScale(interaction)
            .clip(cardShape)
            .background(containerBg)
            .border(1.dp, borderColor, cardShape)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = { previewPlayer.toggle(track.previewUrl) },
            ),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(artShape)
                        .background(tokens.colors.surfaceContainerHigh),
                    contentAlignment = Alignment.Center,
                ) {
                    if (!track.artworkUrl.isNullOrBlank()) {
                        WbAsyncImage(
                            url = track.artworkUrl,
                            contentDescription = track.album.ifBlank { track.title },
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = tokens.colors.textMuted,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = if (isCurrent) tokens.colors.accent else tokens.colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (subtitle.isNotBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                            color = tokens.colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(
                            if (isCurrent) tokens.colors.accent else tokens.colors.surfaceContainerHigh,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(
                            if (isPlaying) R.string.detail_soundtrack_pause else R.string.detail_soundtrack_play,
                        ),
                        tint = if (isCurrent) tokens.colors.heroOnPrimaryCta else tokens.colors.textPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            if (isCurrent) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.5.dp)
                        .background(tokens.colors.borderSubtle),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress)
                            .fillMaxHeight()
                            .background(tokens.colors.accent),
                    )
                }
            }
        }
    }
}
