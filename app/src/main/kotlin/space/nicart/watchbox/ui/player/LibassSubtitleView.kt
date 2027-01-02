package space.nicart.watchbox.ui.player

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.system.Os
import java.io.File
import androidx.compose.foundation.Canvas as ComposeCanvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import io.github.peerless2012.ass.Ass
import io.github.peerless2012.ass.AssRender
import io.github.peerless2012.ass.AssTexType
import io.github.peerless2012.ass.AssTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Pixel rectangle where the video surface is drawn inside the player container.
 *
 * Aligning libass's rendered subtitle bitmap to this exact rectangle ensures ASS sign masks
 * (`{\p1}...`) and `\pos(x,y)` overlays cover the underlying on-screen text pixel-for-pixel
 * across [AspectMode.FIT], [AspectMode.FILL], and [AspectMode.ZOOM].
 */
internal data class VideoDisplayRect(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
)

/** Computes the video display rectangle matching ExoPlayer's `AspectRatioFrameLayout`. */
internal fun computeVideoDisplayRect(
    containerWidth: Float,
    containerHeight: Float,
    videoWidth: Int,
    videoHeight: Int,
    pixelWidthHeightRatio: Float = 1f,
    aspectMode: AspectMode = AspectMode.FIT,
): VideoDisplayRect {
    if (containerWidth <= 0f || containerHeight <= 0f) {
        return VideoDisplayRect(0f, 0f, 0f, 0f)
    }
    if (videoWidth <= 0 || videoHeight <= 0 || aspectMode == AspectMode.FILL) {
        return VideoDisplayRect(0f, 0f, containerWidth, containerHeight)
    }

    val par = pixelWidthHeightRatio.takeIf { it.isFinite() && it > 0.01f } ?: 1f
    val videoAspect = (videoWidth.toFloat() * par) / videoHeight.toFloat()
    val containerAspect = containerWidth / containerHeight

    val (w, h) = when (aspectMode) {
        AspectMode.FIT -> {
            if (videoAspect > containerAspect) {
                containerWidth to (containerWidth / videoAspect)
            } else {
                (containerHeight * videoAspect) to containerHeight
            }
        }
        AspectMode.ZOOM -> {
            if (videoAspect > containerAspect) {
                (containerHeight * videoAspect) to containerHeight
            } else {
                containerWidth to (containerWidth / videoAspect)
            }
        }
        AspectMode.FILL -> containerWidth to containerHeight
    }

    return VideoDisplayRect(
        left = (containerWidth - w) / 2f,
        top = (containerHeight - h) / 2f,
        width = w,
        height = h,
    )
}

/**
 * Caps libass's offscreen raster resolution to 1080p while preserving the exact video aspect
 * ratio, keeping 4K TV boxes smooth at 30 fps and low memory without softening text.
 */
internal fun computeAssRenderSize(
    displayWidth: Float,
    displayHeight: Float,
    maxWidth: Int = MAX_ASS_RENDER_WIDTH,
    maxHeight: Int = MAX_ASS_RENDER_HEIGHT,
): Pair<Int, Int> {
    if (displayWidth <= 1f || displayHeight <= 1f) return 1280 to 720
    val scale = minOf(
        1f,
        maxWidth.toFloat() / displayWidth,
        maxHeight.toFloat() / displayHeight,
    )
    val w = (displayWidth * scale).roundToInt().coerceIn(64, maxWidth)
    val h = (displayHeight * scale).roundToInt().coerceIn(64, maxHeight)
    return w to h
}

/**
 * Native `libass` subtitle renderer for ASS/SSA tracks.
 *
 * Renders full SubStation Alpha scripts — including vector drawing sign masks (`{\p1}...`),
 * exact `\pos`/`\move`/`\frz` placement, colors, borders, blur, fades, and karaoke — aligned
 * directly over the video frame. Honors [offsetMs] in both positive and negative directions.
 *
 * Calls [onUnavailable] if native `libass` fails to initialize so the caller can seamlessly
 * fall back to [ComposeSubtitleView].
 */
@OptIn(ExperimentalCoroutinesApi::class)
@UnstableApi
@Composable
fun LibassSubtitleView(
    player: Player,
    assScriptText: String?,
    embeddedAssBridge: LibassEmbeddedBridge?,
    aspectMode: AspectMode,
    portraitPlayer: Boolean,
    offsetMs: Long = 0L,
    positionMs: Long = 0L,
    onUnavailable: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val embeddedState by (embeddedAssBridge?.state ?: remember {
        kotlinx.coroutines.flow.MutableStateFlow(EmbeddedAssTrackState())
    }).collectAsState()

    val isExternalMode = assScriptText != null
    val sessionKey: Any? = if (isExternalMode) {
        assScriptText
    } else if (embeddedState.isActive) {
        embeddedState.trackId
    } else {
        null
    }
    if (sessionKey == null) return

    var videoWidth by remember(player) { mutableIntStateOf(player.videoSize.width) }
    var videoHeight by remember(player) { mutableIntStateOf(player.videoSize.height) }
    var pixelRatio by remember(player) { mutableFloatStateOf(player.videoSize.pixelWidthHeightRatio) }
    var isPlaying by remember(player) { mutableStateOf(player.isPlaying) }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                videoWidth = videoSize.width
                videoHeight = videoSize.height
                pixelRatio = videoSize.pixelWidthHeightRatio
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds(),
    ) {
        val containerW = with(density) { maxWidth.toPx() }
        val containerH = with(density) { maxHeight.toPx() }
        val effectiveAspect = if (portraitPlayer) AspectMode.FIT else aspectMode

        val displayRect = remember(
            containerW,
            containerH,
            videoWidth,
            videoHeight,
            pixelRatio,
            effectiveAspect,
        ) {
            computeVideoDisplayRect(
                containerWidth = containerW,
                containerHeight = containerH,
                videoWidth = videoWidth,
                videoHeight = videoHeight,
                pixelWidthHeightRatio = pixelRatio,
                aspectMode = effectiveAspect,
            )
        }

        val (renderW, renderH) = remember(displayRect.width, displayRect.height) {
            computeAssRenderSize(displayRect.width, displayRect.height)
        }

        val libassDispatcher = remember { Dispatchers.Default.limitedParallelism(1) }
        var session by remember { mutableStateOf<LibassSession?>(null) }
        var frameBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
        var frameVersion by remember { mutableIntStateOf(0) }
        var fedChunkCount by remember(sessionKey) { mutableIntStateOf(0) }
        var chunkSyncTick by remember(sessionKey) { mutableIntStateOf(0) }

        // Create & own the native libass engine + track off the main thread (Fontconfig scan
        // can take ~100ms on cold start) and release it sequentially on the same dispatcher.
        LaunchedEffect(sessionKey) {
            frameBitmap = null
            fedChunkCount = 0
            val initialBytes = if (isExternalMode) {
                assScriptText.toByteArray(Charsets.UTF_8)
            } else {
                embeddedState.headerBytes ?: return@LaunchedEffect
            }
            val created = withContext(libassDispatcher) {
                runCatching {
                    ensureFontconfigCacheDir(context.cacheDir.absolutePath)
                    LibassSession(initialBytes)
                }
            }.onFailure { err ->
                android.util.Log.w(TAG, "libass init failed, falling back to Compose subtitles", err)
                onUnavailable()
            }.getOrNull() ?: return@LaunchedEffect

            session = created
            try {
                awaitCancellation()
            } finally {
                session = null
                frameBitmap = null
                withContext(NonCancellable + libassDispatcher) {
                    created.release()
                }
            }
        }

        // Stream incoming Matroska ASS chunks into the active native AssTrack as ExoPlayer reads them.
        LaunchedEffect(session, isExternalMode, embeddedState.trackId, embeddedState.chunkVersion) {
            if (isExternalMode) return@LaunchedEffect
            val active = session ?: return@LaunchedEffect
            val bridge = embeddedAssBridge ?: return@LaunchedEffect
            val newChunks = bridge.drainChunksSince(embeddedState.trackId, fedChunkCount)
            if (newChunks.isEmpty()) return@LaunchedEffect
            fedChunkCount += newChunks.size
            withContext(libassDispatcher) {
                active.addChunks(newChunks)
            }
            chunkSyncTick++
        }

        // Update frame/storage geometry whenever the video dimensions or aspect mode change.
        LaunchedEffect(session, renderW, renderH, videoWidth, videoHeight) {
            val active = session ?: return@LaunchedEffect
            withContext(libassDispatcher) {
                active.configureSize(
                    frameWidth = renderW,
                    frameHeight = renderH,
                    storageWidth = videoWidth,
                    storageHeight = videoHeight,
                )
            }
        }

        // Render loop: 30 fps while playing (skipping redraws whenever libass reports
        // `changed == 0`), and a single exact-frame render on pause, seek, new chunk, or offset change.
        LaunchedEffect(
            session,
            renderW,
            renderH,
            videoWidth,
            videoHeight,
            isPlaying,
            offsetMs,
            positionMs,
            chunkSyncTick,
        ) {
            val active = session ?: return@LaunchedEffect

            suspend fun renderCurrentFrame(force: Boolean) {
                // Sample ExoPlayer's position on the main thread; fall back to `positionMs`
                // whenever the two diverge (e.g. immediately after a seek or while casting).
                val livePos = player.currentPosition
                val clock = if (abs(livePos - positionMs) <= LIBASS_CLOCK_TRUST_MS) {
                    livePos
                } else {
                    positionMs
                }
                val targetMs = (clock - offsetMs).coerceAtLeast(0L)
                val result = withContext(libassDispatcher) {
                    active.renderFrame(targetMs, force = force)
                }
                when (result) {
                    is AssRenderResult.Updated -> {
                        frameBitmap = result.image
                        frameVersion++
                    }
                    AssRenderResult.Cleared -> {
                        if (frameBitmap != null) {
                            frameBitmap = null
                            frameVersion++
                        }
                    }
                    AssRenderResult.Unchanged -> Unit
                }
            }

            renderCurrentFrame(force = true)
            if (!isPlaying) return@LaunchedEffect

            while (true) {
                delay(LIBASS_FRAME_INTERVAL_MS)
                renderCurrentFrame(force = false)
            }
        }

        val currentImage = frameBitmap
        if (currentImage != null && displayRect.width > 1f && displayRect.height > 1f) {
            // Read frameVersion so Compose redraws even when the double-buffered ImageBitmap swaps.
            @Suppress("UNUSED_VARIABLE")
            val version = frameVersion
            val dstOffset = IntOffset(
                displayRect.left.roundToInt(),
                displayRect.top.roundToInt(),
            )
            val dstSize = IntSize(
                displayRect.width.roundToInt().coerceAtLeast(1),
                displayRect.height.roundToInt().coerceAtLeast(1),
            )
            ComposeCanvas(modifier = Modifier.fillMaxSize()) {
                drawImage(
                    image = currentImage,
                    dstOffset = dstOffset,
                    dstSize = dstSize,
                    filterQuality = FilterQuality.Medium,
                )
            }
        }
    }
}

private sealed interface AssRenderResult {
    data class Updated(val image: ImageBitmap, val imageCount: Int) : AssRenderResult
    data object Cleared : AssRenderResult
    data object Unchanged : AssRenderResult
}

/**
 * Wraps a single native `Ass` + `AssTrack` + `AssRender` pipeline with double-buffered
 * offscreen `Bitmap` compositing. Synchronized via [lock] so [release] can never race
 * with an in-flight [renderFrame].
 */
private class LibassSession(scriptBytes: ByteArray) {
    private val lock = Any()
    private val ass = Ass().also { preloadSystemFallbackFonts(it) }
    private val track: AssTrack = ass.createTrack()
    private val render: AssRender = ass.createRender()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_OVER)
    }

    private var released = false
    private var frameW = 1280
    private var frameH = 720
    private var buffers: Array<Bitmap?> = arrayOfNulls(2)
    private var nextBufferIdx = 0
    private var hasDisplayedContent = false

    init {
        track.readBuffer(scriptBytes)
        render.setCacheLimit(128, 10_000)
        render.setTrack(track)
        val initialW = track.getWidth().takeIf { it > 0 } ?: 1280
        val initialH = track.getHeight().takeIf { it > 0 } ?: 720
        render.setStorageSize(initialW, initialH)
        render.setFrameSize(frameW, frameH)
    }

    fun trackWidth(): Int = synchronized(lock) { if (released) 0 else track.getWidth() }
    fun trackHeight(): Int = synchronized(lock) { if (released) 0 else track.getHeight() }

    fun addChunks(chunks: List<EmbeddedAssChunk>) = synchronized(lock) {
        if (released) return
        for (chunk in chunks) {
            track.readChunk(chunk.startMs, chunk.durationMs, chunk.bytes)
        }
    }

    fun configureSize(
        frameWidth: Int,
        frameHeight: Int,
        storageWidth: Int,
        storageHeight: Int,
    ) = synchronized(lock) {
        if (released) return
        val effectiveStorageW = storageWidth.takeIf { it > 0 }
            ?: track.getWidth().takeIf { it > 0 }
            ?: frameWidth
        val effectiveStorageH = storageHeight.takeIf { it > 0 }
            ?: track.getHeight().takeIf { it > 0 }
            ?: frameHeight

        render.setStorageSize(effectiveStorageW, effectiveStorageH)
        render.setFrameSize(frameWidth, frameHeight)

        if (frameWidth != frameW || frameHeight != frameH) {
            frameW = frameWidth
            frameH = frameHeight
            recycleBuffers()
        }
    }

    fun renderFrame(timeMs: Long, force: Boolean): AssRenderResult = synchronized(lock) {
        if (released) return AssRenderResult.Unchanged

        val frame = render.renderFrame(timeMs, AssTexType.BITMAP_ALPHA)
        if (frame == null) {
            return if (hasDisplayedContent || force) {
                hasDisplayedContent = false
                AssRenderResult.Cleared
            } else {
                AssRenderResult.Unchanged
            }
        }
        if (!force && frame.changed == 0) {
            return AssRenderResult.Unchanged
        }

        val images = frame.images
        if (images.isNullOrEmpty()) {
            return if (hasDisplayedContent || force) {
                hasDisplayedContent = false
                AssRenderResult.Cleared
            } else {
                AssRenderResult.Unchanged
            }
        }

        val target = obtainBuffer(frameW, frameH)
        target.eraseColor(AndroidColor.TRANSPARENT)
        val canvas = Canvas(target)
        for (tex in images) {
            val bmp = tex.bitmap ?: continue
            // libass encodes ASS colors as RRGGBBAA with inverted alpha (0 = opaque, 255 = transparent).
            val c = tex.color
            val r = (c ushr 24) and 0xFF
            val g = (c ushr 16) and 0xFF
            val b = (c ushr 8) and 0xFF
            val a = (255 - (c and 0xFF)) and 0xFF
            paint.color = (a shl 24) or (r shl 16) or (g shl 8) or b
            canvas.drawBitmap(bmp, tex.x.toFloat(), tex.y.toFloat(), paint)
        }
        hasDisplayedContent = true
        return AssRenderResult.Updated(target.asImageBitmap(), images.size)
    }

    fun release() = synchronized(lock) {
        if (released) return
        released = true
        runCatching { render.release() }
        runCatching { track.release() }
        runCatching { ass.release() }
        recycleBuffers()
    }

    private fun obtainBuffer(w: Int, h: Int): Bitmap {
        val idx = nextBufferIdx
        nextBufferIdx = (idx + 1) % buffers.size
        val existing = buffers[idx]
        if (existing != null && !existing.isRecycled && existing.width == w && existing.height == h) {
            return existing
        }
        existing?.takeUnless { it.isRecycled }?.recycle()
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
            buffers[idx] = it
        }
    }

    private fun recycleBuffers() {
        for (i in buffers.indices) {
            buffers[i]?.takeUnless { it.isRecycled }?.recycle()
            buffers[i] = null
        }
    }
}

private fun ensureFontconfigCacheDir(cacheDirPath: String) {
    runCatching {
        Os.setenv("XDG_CACHE_HOME", cacheDirPath, /* overwrite = */ false)
    }
}

/**
 * Registers core Android system fonts directly with `libass` so text always renders crisply
 * even on OEM builds (e.g. HarmonyOS/EMUI) where Fontconfig's `/system/fonts` scan may fail.
 */
private fun preloadSystemFallbackFonts(ass: Ass) {
    val candidates = listOf(
        "/system/fonts/Roboto-Regular.ttf",
        "/system/fonts/Roboto-Bold.ttf",
        "/system/fonts/Roboto-Italic.ttf",
        "/system/fonts/Roboto-BoldItalic.ttf",
        "/system/fonts/NotoSans-Regular.ttf",
        "/system/fonts/DroidSans.ttf",
    )
    for (path in candidates) {
        runCatching {
            val f = File(path)
            if (f.isFile && f.canRead() && f.length() in 1L..8_000_000L) {
                ass.addFont(f.name, f.readBytes())
            }
        }
    }
}

private const val TAG = "LibassSubtitleView"
private const val MAX_ASS_RENDER_WIDTH = 1920
private const val MAX_ASS_RENDER_HEIGHT = 1080
private const val LIBASS_FRAME_INTERVAL_MS = 33L
private const val LIBASS_CLOCK_TRUST_MS = 1_500L
