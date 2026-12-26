package space.nicart.watchbox.ui.detail

import android.content.Context
import android.graphics.Matrix
import android.view.TextureView
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import space.nicart.watchbox.R
import space.nicart.watchbox.core.ui.LocalReduceMotion
import space.nicart.watchbox.core.ui.adaptiveFocus
import space.nicart.watchbox.core.ui.cinemaPressScale
import space.nicart.watchbox.core.ui.rememberFocusInteraction
import space.nicart.watchbox.data.remote.Trailer
import space.nicart.watchbox.ui.components.WbOverlayButtonSize

/**
 * Symmetric baked-in letterbox (`verticalBarFraction`) and pillarbox (`horizontalBarFraction`)
 * bar thickness detected in a trailer frame, expressed as fractions of frame height/width (`0..0.33`).
 *
 * Storing the bar fractions rather than a pre-baked zoom lets [computeTrailerMatrixParams] apply
 * ONLY the minimal extra zoom needed when a bar actually extends into the visible container
 * viewport — avoiding false zooms on clean frames or double-zooms when center-crop already hides
 * the bars.
 */
internal data class BlackBarBounds(
    val verticalBarFraction: Float = 0f,
    val horizontalBarFraction: Float = 0f,
) {
    val hasBars: Boolean get() = verticalBarFraction > 0f || horizontalBarFraction > 0f
}

/**
 * Combines multiple sampled frames conservatively: a real baked-in black bar appears on EVERY
 * sampled frame, whereas dark skies, fades, or shadows change between cuts. Requires at least
 * [MIN_CONFIRMED_BAR_SAMPLES] valid frames and takes the minimum bar thickness seen across them.
 */
internal fun confirmBlackBars(samples: List<BlackBarBounds>): BlackBarBounds {
    if (samples.size < MIN_CONFIRMED_BAR_SAMPLES) return BlackBarBounds()
    val minV = samples.minOf { it.verticalBarFraction }
    val minH = samples.minOf { it.horizontalBarFraction }
    return BlackBarBounds(
        verticalBarFraction = if (minV >= MIN_BAR_FRACTION) minV else 0f,
        horizontalBarFraction = if (minH >= MIN_BAR_FRACTION) minH else 0f,
    )
}

/**
 * Scale and translation parameters applied to a [TextureView] around its center pivot so a video
 * center-crops cleanly into its container without distortion or exposed edges.
 */
internal data class TrailerMatrixParams(
    val scaleX: Float,
    val scaleY: Float,
    val translateX: Float,
    val translateY: Float,
)

/**
 * Pure JVM matrix calculation for center-cropping a trailer inside a [TextureView] with
 * viewport-aware black-bar zoom: only zooms beyond base center-crop if detected black bars
 * actually intrude into the currently visible viewport.
 */
internal fun computeTrailerMatrixParams(
    viewWidth: Int,
    viewHeight: Int,
    videoWidth: Int,
    videoHeight: Int,
    pixelWidthHeightRatio: Float = 1f,
    verticalBarFraction: Float = 0f,
    horizontalBarFraction: Float = 0f,
    fitInsideFraction: Float = 0f,
): TrailerMatrixParams? {
    if (viewWidth <= 0 || viewHeight <= 0 || videoWidth <= 0 || videoHeight <= 0) return null

    val viewAspect = viewWidth.toFloat() / viewHeight.toFloat()
    val videoAspect = (videoWidth.toFloat() * pixelWidthHeightRatio.coerceAtLeast(0.1f)) /
        videoHeight.toFloat()

    // Base center-crop scale so the video always fills the container without distortion.
    val baseScaleX: Float
    val baseScaleY: Float
    if (videoAspect > viewAspect) {
        baseScaleX = videoAspect / viewAspect
        baseScaleY = 1f
    } else {
        baseScaleX = 1f
        baseScaleY = viewAspect / videoAspect
    }

    // Only apply extra zoom if a symmetric black bar extends past what base center-crop already hides.
    val barV = verticalBarFraction.coerceIn(0f, MAX_BAR_FRACTION)
    val barH = horizontalBarFraction.coerceIn(0f, MAX_BAR_FRACTION)

    val visibleFracY = 1f / baseScaleY
    val alreadyCroppedY = (1f - visibleFracY) * 0.5f
    val neededZoomY = if (barV > alreadyCroppedY + VISIBLE_BAR_EPSILON) {
        val activeFracY = (1f - 2f * barV).coerceAtLeast(0.35f)
        (visibleFracY / activeFracY) * BAR_ZOOM_SAFETY_MARGIN
    } else {
        1f
    }

    val visibleFracX = 1f / baseScaleX
    val alreadyCroppedX = (1f - visibleFracX) * 0.5f
    val neededZoomX = if (barH > alreadyCroppedX + VISIBLE_BAR_EPSILON) {
        val activeFracX = (1f - 2f * barH).coerceAtLeast(0.35f)
        (visibleFracX / activeFracX) * BAR_ZOOM_SAFETY_MARGIN
    } else {
        1f
    }

    val extraZoom = maxOf(neededZoomX, neededZoomY).coerceIn(1f, MAX_BAR_ZOOM)
    val cropScaleX = baseScaleX * extraZoom
    val cropScaleY = baseScaleY * extraZoom

    val fitT = fitInsideFraction.coerceIn(0f, 1f)
    if (fitT <= 0.0001f) {
        return TrailerMatrixParams(
            scaleX = cropScaleX,
            scaleY = cropScaleY,
            translateX = 0f,
            translateY = 0f,
        )
    }

    // Cinema / full-fit scale: shows 100% of the active (non-black-bar) frame uncropped inside
    // the container so the user can watch the entire widescreen trailer when unmuted.
    val activeFracX = (1f - 2f * barH).coerceAtLeast(0.35f)
    val activeFracY = (1f - 2f * barV).coerceAtLeast(0.35f)
    val activeVideoAspect = videoAspect * (activeFracX / activeFracY)

    val fitScaleX: Float
    val fitScaleY: Float
    if (activeVideoAspect > viewAspect) {
        fitScaleX = 1f / activeFracX
        fitScaleY = (viewAspect / videoAspect) * fitScaleX
    } else {
        fitScaleY = 1f / activeFracY
        fitScaleX = (videoAspect / viewAspect) * fitScaleY
    }

    val totalScaleX = cropScaleX + (fitScaleX - cropScaleX) * fitT
    val totalScaleY = cropScaleY + (fitScaleY - cropScaleY) * fitT

    return TrailerMatrixParams(
        scaleX = totalScaleX,
        scaleY = totalScaleY,
        translateX = 0f,
        translateY = 0f,
    )
}

/**
 * Pure JVM black-bar detector over an ARGB pixel buffer sampled from a video frame.
 *
 * Returns `null` for frames that are too dark (fade-ins, title cards, night transitions).
 * Requires symmetric, uniformly black bars on both opposing edges so one-sided dark skies or
 * dark floors are never mistaken for letterbox / pillarbox bars.
 */
internal fun detectBlackBars(
    pixels: IntArray,
    width: Int,
    height: Int,
): BlackBarBounds? {
    if (width <= 0 || height <= 0 || pixels.size < width * height) return null

    fun luma(argb: Int): Float {
        val r = (argb ushr 16) and 0xFF
        val g = (argb ushr 8) and 0xFF
        val b = argb and 0xFF
        return 0.299f * r + 0.587f * g + 0.114f * b
    }

    var lumaSum = 0.0
    val total = width * height
    for (i in 0 until total) {
        lumaSum += luma(pixels[i])
    }
    val meanLuma = lumaSum / total
    if (meanLuma < BLACK_FRAME_MEAN_LUMA) return null

    fun isUniformBlackRow(y: Int): Boolean {
        val rowOffset = y * width
        var darkCount = 0
        var maxLuma = 0f
        for (x in 0 until width) {
            val l = luma(pixels[rowOffset + x])
            if (l > maxLuma) maxLuma = l
            if (l < BLACK_BAR_PIXEL_LUMA) darkCount++
        }
        return maxLuma <= BLACK_BAR_MAX_PIXEL_LUMA &&
            darkCount.toFloat() / width.toFloat() >= BLACK_BAR_ROW_RATIO
    }

    fun isUniformBlackCol(x: Int): Boolean {
        var darkCount = 0
        var maxLuma = 0f
        for (y in 0 until height) {
            val l = luma(pixels[y * width + x])
            if (l > maxLuma) maxLuma = l
            if (l < BLACK_BAR_PIXEL_LUMA) darkCount++
        }
        return maxLuma <= BLACK_BAR_MAX_PIXEL_LUMA &&
            darkCount.toFloat() / height.toFloat() >= BLACK_BAR_ROW_RATIO
    }

    val maxVerticalScan = height / 3
    val maxHorizontalScan = width / 3

    var topBar = 0
    while (topBar < maxVerticalScan && isUniformBlackRow(topBar)) topBar++

    var bottomBar = 0
    while (bottomBar < maxVerticalScan && isUniformBlackRow(height - 1 - bottomBar)) bottomBar++

    var leftBar = 0
    while (leftBar < maxHorizontalScan && isUniformBlackCol(leftBar)) leftBar++

    var rightBar = 0
    while (rightBar < maxHorizontalScan && isUniformBlackCol(width - 1 - rightBar)) rightBar++

    fun symmetricFraction(a: Int, b: Int, dim: Int): Float {
        if (a < MIN_BAR_PIXELS || b < MIN_BAR_PIXELS) return 0f
        val maxSide = maxOf(a, b)
        val diff = kotlin.math.abs(a - b)
        val allowedDiff = maxOf(2, (maxSide * BAR_SYMMETRY_TOLERANCE).toInt())
        if (diff > allowedDiff) return 0f
        val frac = minOf(a, b).toFloat() / dim.toFloat()
        return if (frac >= MIN_BAR_FRACTION) frac.coerceAtMost(MAX_BAR_FRACTION) else 0f
    }

    return BlackBarBounds(
        verticalBarFraction = symmetricFraction(topBar, bottomBar, height),
        horizontalBarFraction = symmetricFraction(leftBar, rightBar, width),
    )
}

/**
 * [TextureView] subclass that keeps its center-crop / black-bar transform synchronized across
 * layout changes, window re-attachment, and late video-size updates without touching
 * `surfaceTextureListener` (which `ExoPlayer.setVideoTextureView` owns).
 */
private class TransformTextureView(context: Context) : TextureView(context) {
    private var videoWidth: Int = 0
    private var videoHeight: Int = 0
    private var pixelWidthHeightRatio: Float = 1f
    private var verticalBarFraction: Float = 0f
    private var horizontalBarFraction: Float = 0f
    private var fitInsideFraction: Float = 0f
    private val transformMatrix = Matrix()

    fun updateTransform(
        videoWidth: Int,
        videoHeight: Int,
        pixelWidthHeightRatio: Float,
        verticalBarFraction: Float,
        horizontalBarFraction: Float,
        fitInsideFraction: Float = 0f,
    ) {
        this.videoWidth = videoWidth
        this.videoHeight = videoHeight
        this.pixelWidthHeightRatio = pixelWidthHeightRatio
        this.verticalBarFraction = verticalBarFraction
        this.horizontalBarFraction = horizontalBarFraction
        this.fitInsideFraction = fitInsideFraction
        applyCurrentTransform()
    }

    fun applyCurrentTransform() {
        val params = computeTrailerMatrixParams(
            viewWidth = width,
            viewHeight = height,
            videoWidth = videoWidth,
            videoHeight = videoHeight,
            pixelWidthHeightRatio = pixelWidthHeightRatio,
            verticalBarFraction = verticalBarFraction,
            horizontalBarFraction = horizontalBarFraction,
            fitInsideFraction = fitInsideFraction,
        ) ?: return

        transformMatrix.reset()
        transformMatrix.setScale(params.scaleX, params.scaleY, width * 0.5f, height * 0.5f)
        transformMatrix.postTranslate(params.translateX, params.translateY)
        setTransform(transformMatrix)
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        applyCurrentTransform()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        applyCurrentTransform()
        post { applyCurrentTransform() }
    }
}

/**
 * A muted trailer that fades in over the hero backdrop once a first frame renders.
 *
 * Uses a [TransformTextureView] with a live transformation matrix so:
 *  - As the hero container shrinks on scroll, the trailer re-centers and fills the visible
 *    container height cleanly without letterboxing or distortion.
 *  - Baked-in black bars (e.g. 2.39:1 cinema trailers or 4:3 pillarboxes inside a 16:9 stream)
 *    are detected from sampled frames and smoothly zoomed away.
 */
@UnstableApi
@Composable
fun HeroTrailerLayer(
    trailer: Trailer?,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    videoModifier: Modifier = Modifier,
    muted: Boolean = true,
    fitInside: Boolean = false,
    active: Boolean = true,
    onFirstFrame: () -> Unit = {},
    onPlaybackError: (String) -> Unit = {},
) {
    if (trailer == null || !enabled) return

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val reduceMotion = LocalReduceMotion.current

    val player = remember(trailer.url) {
        val httpFactory = DefaultHttpDataSource.Factory()
            .setConnectTimeoutMs(STREAM_CONNECT_TIMEOUT_MS)
            .setReadTimeoutMs(STREAM_READ_TIMEOUT_MS)
            .setAllowCrossProtocolRedirects(true)
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(httpFactory))
            .build()
            .apply {
                volume = 0f
                repeatMode = Player.REPEAT_MODE_ONE
                playWhenReady = false
            }
    }

    var hasFrame by remember(trailer.url) { mutableStateOf(false) }
    var prepared by remember(trailer.url) { mutableStateOf(false) }
    var playbackStarted by remember(trailer.url) { mutableStateOf(false) }
    var firstFrameReported by remember(trailer.url) { mutableStateOf(false) }
    var failed by remember(trailer.url) { mutableStateOf(false) }
    var videoWidth by remember(trailer.url) {
        mutableIntStateOf(player.videoSize.width.coerceAtLeast(0))
    }
    var videoHeight by remember(trailer.url) {
        mutableIntStateOf(player.videoSize.height.coerceAtLeast(0))
    }
    var pixelAspect by remember(trailer.url) {
        mutableFloatStateOf(
            if (player.videoSize.width > 0 && player.videoSize.height > 0) {
                player.videoSize.pixelWidthHeightRatio
            } else {
                1f
            },
        )
    }
    var barBounds by remember(trailer.url) { mutableStateOf(BlackBarBounds()) }
    var textureViewRef by remember(trailer.url) { mutableStateOf<TransformTextureView?>(null) }

    val videoAlpha by animateFloatAsState(
        targetValue = if (hasFrame && playbackStarted && !failed) 1f else 0f,
        animationSpec = tween(durationMillis = if (reduceMotion) 0 else FADE_IN_MS),
        label = "heroTrailerFade",
    )
    val animatedVerticalBar by animateFloatAsState(
        targetValue = barBounds.verticalBarFraction,
        animationSpec = tween(durationMillis = if (reduceMotion) 0 else BAR_ZOOM_ANIM_MS),
        label = "heroTrailerBarV",
    )
    val animatedHorizontalBar by animateFloatAsState(
        targetValue = barBounds.horizontalBarFraction,
        animationSpec = tween(durationMillis = if (reduceMotion) 0 else BAR_ZOOM_ANIM_MS),
        label = "heroTrailerBarH",
    )
    val animatedFitFraction by animateFloatAsState(
        targetValue = if (fitInside) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (reduceMotion) 0 else CINEMA_FIT_ANIM_MS,
            easing = FastOutSlowInEasing,
        ),
        label = "heroTrailerCinemaFit",
    )

    val latestVerticalBar by rememberUpdatedState(animatedVerticalBar)
    val latestHorizontalBar by rememberUpdatedState(animatedHorizontalBar)
    val latestFitFraction by rememberUpdatedState(animatedFitFraction)
    val latestActive by rememberUpdatedState(active)
    val latestOnFirstFrame by rememberUpdatedState(onFirstFrame)
    val latestOnPlaybackError by rememberUpdatedState(onPlaybackError)

    LaunchedEffect(hasFrame, playbackStarted, failed) {
        if (hasFrame && playbackStarted && !failed && !firstFrameReported) {
            firstFrameReported = true
            latestOnFirstFrame()
        }
    }

    LaunchedEffect(player, muted) {
        player.volume = if (muted) 0f else 1f
    }

    LaunchedEffect(player, active, prepared, failed) {
        if (failed) return@LaunchedEffect
        if (!active) {
            player.pause()
        } else if (prepared) {
            player.play()
        }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                hasFrame = true
                textureViewRef?.applyCurrentTransform()
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    videoWidth = videoSize.width
                    videoHeight = videoSize.height
                    pixelAspect = videoSize.pixelWidthHeightRatio
                    textureViewRef?.updateTransform(
                        videoWidth = videoSize.width,
                        videoHeight = videoSize.height,
                        pixelWidthHeightRatio = videoSize.pixelWidthHeightRatio,
                        verticalBarFraction = latestVerticalBar,
                        horizontalBarFraction = latestHorizontalBar,
                        fitInsideFraction = latestFitFraction,
                    )
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                if (!failed) {
                    failed = true
                    latestOnPlaybackError(trailer.url)
                }
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    LaunchedEffect(trailer.url, failed) {
        if (failed) return@LaunchedEffect
        // Start fetching headers and buffering immediately while the poster is showcased,
        // so playback begins with near-zero extra wait once AUTOPLAY_DELAY_MS elapses.
        player.playWhenReady = false
        player.setMediaItem(
            MediaItem.Builder()
                .setUri(trailer.url)
                .setMimeType(trailer.mimeType.takeIf { it.isNotBlank() })
                .build(),
        )
        player.prepare()
        delay(AUTOPLAY_DELAY_MS)
        if (failed) return@LaunchedEffect
        prepared = true
        playbackStarted = true
        if (latestActive) player.play()
    }

    DisposableEffect(lifecycleOwner, player, active, prepared, failed) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> player.pause()
                Lifecycle.Event.ON_RESUME -> if (active && prepared && !failed) player.play()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var trailerPlaying by remember(trailer.url) { mutableStateOf(false) }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                trailerPlaying = isPlaying
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            trailerPlaying = false
        }
    }

    // Sample multiple bright frames after playback starts and only zoom when symmetric black
    // bars are consistently confirmed across at least two frames.
    LaunchedEffect(trailer.url, hasFrame, playbackStarted, failed, textureViewRef) {
        if (!hasFrame || !playbackStarted || failed) return@LaunchedEffect
        val view = textureViewRef ?: return@LaunchedEffect
        val samples = mutableListOf<BlackBarBounds>()
        for (delayMs in BLACK_BAR_SAMPLE_DELAYS_MS) {
            delay(delayMs)
            if (!view.isAvailable || !latestActive) continue
            val bitmap = runCatching { view.getBitmap(SAMPLE_WIDTH, SAMPLE_HEIGHT) }.getOrNull()
                ?: continue
            val w = bitmap.width
            val h = bitmap.height
            val pixels = IntArray(w * h)
            bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
            bitmap.recycle()

            val detected = withContext(Dispatchers.Default) {
                detectBlackBars(pixels, w, h)
            } ?: continue

            samples += detected
            // A single bright frame with zero bars proves this trailer isn't letterboxed/pillarboxed.
            if (!detected.hasBars) {
                barBounds = BlackBarBounds()
                break
            }
            if (samples.size >= MIN_CONFIRMED_BAR_SAMPLES) {
                barBounds = confirmBlackBars(samples)
            }
        }
    }

    val keepAwake = trailerPlaying && hasFrame && !failed

    DisposableEffect(keepAwake) {
        val window = (context as? android.app.Activity)?.window
        if (keepAwake) {
            window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            if (keepAwake) {
                window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
    }

    if (failed) return

    Box(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .alpha(videoAlpha)
            .background(Color.Black.copy(alpha = animatedFitFraction * 0.96f))
            .then(videoModifier),
    ) {
        AndroidView(
            factory = { ctx ->
                // Wrap TextureView inside a hardware-clipped FrameLayout (clipChildren +
                // clipToOutline) so zoomed TextureView matrices never bleed past the hero bounds
                // into below-the-fold LazyColumn items on Mali/HarmonyOS GPUs.
                val textureView = TransformTextureView(ctx).apply {
                    isFocusable = false
                    isClickable = false
                    isOpaque = false
                    outlineProvider = ViewOutlineProvider.BOUNDS
                    clipToOutline = true
                    player.setVideoTextureView(this)
                    textureViewRef = this
                    updateTransform(
                        videoWidth = videoWidth,
                        videoHeight = videoHeight,
                        pixelWidthHeightRatio = pixelAspect,
                        verticalBarFraction = animatedVerticalBar,
                        horizontalBarFraction = animatedHorizontalBar,
                        fitInsideFraction = animatedFitFraction,
                    )
                }
                FrameLayout(ctx).apply {
                    isFocusable = false
                    isClickable = false
                    clipChildren = true
                    clipToPadding = true
                    outlineProvider = ViewOutlineProvider.BOUNDS
                    clipToOutline = true
                    addView(
                        textureView,
                        FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        ),
                    )
                }
            },
            update = { container ->
                val view = container.getChildAt(0) as? TransformTextureView ?: return@AndroidView
                if (textureViewRef !== view) {
                    textureViewRef = view
                    player.setVideoTextureView(view)
                }
                // Read every transform input directly inside update so Compose never skips it.
                view.updateTransform(
                    videoWidth = videoWidth,
                    videoHeight = videoHeight,
                    pixelWidthHeightRatio = pixelAspect,
                    verticalBarFraction = animatedVerticalBar,
                    horizontalBarFraction = animatedHorizontalBar,
                    fitInsideFraction = animatedFitFraction,
                )
            },
            onRelease = { container ->
                val view = container.getChildAt(0) as? TransformTextureView
                if (view != null) {
                    if (textureViewRef === view) textureViewRef = null
                    player.clearVideoTextureView(view)
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds(),
        )
    }
}

/**
 * Frameless mute toggle for the Detail hero overlay.
 */
@Composable
fun TrailerMuteButton(
    muted: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = WbOverlayButtonSize,
    @Suppress("UNUSED_PARAMETER") background: Color? = null,
) {
    val interaction = rememberFocusInteraction()

    Box(
        modifier = modifier
            .size(size)
            .adaptiveFocus(interaction, CircleShape, scale = false)
            .cinemaPressScale(interaction)
            .clip(CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onToggle,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = if (muted) {
                Icons.AutoMirrored.Rounded.VolumeOff
            } else {
                Icons.AutoMirrored.Rounded.VolumeUp
            },
            contentDescription = stringResource(
                if (muted) R.string.detail_trailer_unmute else R.string.detail_trailer_mute,
            ),
            tint = Color.White,
            modifier = Modifier.size(22.dp),
        )
    }
}

private const val AUTOPLAY_DELAY_MS = 1_200L
private const val STREAM_CONNECT_TIMEOUT_MS = 5_000
private const val STREAM_READ_TIMEOUT_MS = 6_000
private const val FADE_IN_MS = 550
private const val BAR_ZOOM_ANIM_MS = 380
private const val CINEMA_FIT_ANIM_MS = 360
private const val SAMPLE_WIDTH = 64
private const val SAMPLE_HEIGHT = 36
private const val BLACK_FRAME_MEAN_LUMA = 24.0
private const val BLACK_BAR_PIXEL_LUMA = 16f
private const val BLACK_BAR_MAX_PIXEL_LUMA = 36f
private const val BLACK_BAR_ROW_RATIO = 0.96f
private const val MIN_BAR_PIXELS = 2
private const val MIN_BAR_FRACTION = 0.05f
private const val MAX_BAR_FRACTION = 0.30f
private const val BAR_SYMMETRY_TOLERANCE = 0.25f
private const val VISIBLE_BAR_EPSILON = 0.01f
private const val BAR_ZOOM_SAFETY_MARGIN = 1.02f
private const val MAX_BAR_ZOOM = 2.0f
private const val MIN_CONFIRMED_BAR_SAMPLES = 2
private val BLACK_BAR_SAMPLE_DELAYS_MS = longArrayOf(700L, 900L, 1_200L, 1_600L, 2_200L)
