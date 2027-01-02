package space.nicart.watchbox.ui.player

import space.nicart.watchbox.ui.webview.SourceErrorState
import space.nicart.watchbox.ui.webview.rememberSourceWebView

import android.app.Activity
import android.content.pm.ActivityInfo
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import space.nicart.watchbox.cast.CastManager
import space.nicart.watchbox.cast.CastProtocol
import space.nicart.watchbox.core.ui.AppTheme
import space.nicart.watchbox.core.ui.LocalFoldableState
import space.nicart.watchbox.core.ui.LocalLayoutMetrics
import space.nicart.watchbox.core.ui.WatchBoxDynamicThemeOverride
import space.nicart.watchbox.core.ui.detectPlaybackFormFactor
import space.nicart.watchbox.core.ui.wbThemeTokens
import space.nicart.watchbox.cast.CastPermissions
import space.nicart.watchbox.cast.ExternalCast
import space.nicart.watchbox.cast.CastMedia
import space.nicart.watchbox.cast.CastSubtitle
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.Player
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.delay
import space.nicart.watchbox.R
import space.nicart.watchbox.domain.EpisodeEntry
import space.nicart.watchbox.domain.StreamOption
import space.nicart.watchbox.ui.components.WbBackButton
import space.nicart.watchbox.ui.components.WbEmptyState
import space.nicart.watchbox.WatchBoxApplication
import space.nicart.watchbox.BuildConfig

/** Track groups are valid only for the media item that produced them. */
private data class PlayerTrackIdentity(
    val episodeUrl: String?,
    val streamUrl: String?,
    val subtitleUrls: List<String>,
)

/**
 * Full-screen player.
 *
 * Structure follows NuvioMobile `features/player/PlayerScreenContent.kt`: a black
 * full-size surface with immersive system bars, the video
 * behind, and the control overlay in an `AnimatedVisibility` gated on
 * `controlsVisible && !locked`.
 *
 * Gestures (`PlayerSurfaceGestures.kt`): single tap toggles controls, double tap
 * seeks +/-10s, horizontal drag scrubs with duration-scaled sensitivity. Arvin
 * sources on touch devices use portrait chrome and vertical episode swipes instead.
 */
private const val CONTROLS_AUTO_HIDE_MS = 3_000L

/** Frames to spend chasing focus into the freshly composed controls. */
private const val CONTROL_FOCUS_ATTEMPTS = 12
private const val CONTROL_FOCUS_RETRY_MS = 60L
private const val TAG = "WbPlayer"

/**
 * How long the double-tap seek readout stays after the last tap.
 *
 * Longer than the tap window itself, so a run of taps shows one settled total rather than
 * flickering, and short enough not to sit over the picture once seeking has stopped.
 */
private const val SEEK_TAP_VISIBLE_MS = 800L

/**
 * Height of the control rows below the scrubber: the timecode row and the pill row.
 *
 * Measured from ProgressControls rather than guessed - the timecode row is 4dp vertical padding
 * plus 8dp bottom plus its text, and the pill row is a 48dp target with its own padding. Not in
 * PlayerMetrics because nothing else needs it, but kept named so the reason for the number is
 * findable.
 */
private val CONTROL_STACK_HEIGHT = 92.dp

/**
 * Gap between the skip button and the top of the control stack.
 *
 * Without it the two sit flush: the arithmetic puts the button's bottom edge exactly on the
 * stack's top edge, which is touching rather than clear.
 */
private val SKIP_CLEARANCE = 12.dp

@UnstableApi
@Composable
fun PlayerScreen(
    viewModel: PlayerViewModel,
    castManager: CastManager,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    /**
     * Subtitle appearance, observed live.
     *
     * Passed in rather than read once in the ViewModel so a change in Settings takes
     * effect on a player that is already open.
     */
    subtitleStyle: SubtitleStyle = SubtitleStyle(
        size = SubtitleSize.MEDIUM,
        background = SubtitleBackground.OUTLINE,
        textColor = 0xFFFFFFFF.toInt(),
        backgroundOpacity = 0.6f,
        bold = false,
    ),
    onSetSubtitleSize: (SubtitleSize) -> Unit = {},
    onSetSubtitleBackground: (SubtitleBackground) -> Unit = {},
    onSetSubtitleEdgeWidth: (SubtitleEdgeWidth) -> Unit = {},
    onSetSubtitleColor: (Int) -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activityForBrightness = context as? Activity
    val lifecycleOwner = LocalLifecycleOwner.current
    val metricsForFocus = LocalLayoutMetrics.current
    val foldable = LocalFoldableState.current
    val configuration = LocalConfiguration.current
    val deviceFormFactor = remember(context, configuration.smallestScreenWidthDp, configuration.uiMode) {
        detectPlaybackFormFactor(context, configuration.smallestScreenWidthDp)
    }
    val portraitPlayer = usesPortraitPlayer(state.isShortReels, deviceFormFactor)
    val focusDrivenPlayer = metricsForFocus.isFocusDriven && !portraitPlayer
    // In tabletop posture (half-opened horizontally), let the foldable stay in its physical
    // orientation instead of fighting the hinge with forced landscape.
    val requestedOrientation = when {
        foldable.isTabletop -> ActivityInfo.SCREEN_ORIENTATION_FULL_USER
        portraitPlayer -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
        else -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    }

    // Guards against rapid double-back presses popping both the player and the route underneath,
    // and prevents orientation from being re-locked while the player is animating out.
    var isExiting by remember { mutableStateOf(false) }

    // --- orientation + keep-awake + immersive, restored on exit
    // Captured once when the player opens so mid-session posture/orientation switches
    // (e.g. foldable tabletop or short-reels resolution) never overwrite the original
    // orientation or flash the system bars.
    DisposableEffect(Unit) {
        val activity = context as? Activity
        val originalOrientation = activity?.requestedOrientation
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val insetsController = activity?.window?.let {
            androidx.core.view.WindowCompat.getInsetsController(it, it.decorView)
        }
        insetsController?.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        insetsController?.systemBarsBehavior =
            androidx.core.view.WindowInsetsControllerCompat
                .BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE

        onDispose {
            activity?.requestedOrientation =
                originalOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            insetsController?.show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        }
    }
    LaunchedEffect(requestedOrientation, isExiting) {
        if (isExiting) return@LaunchedEffect
        val activity = context as? Activity
        if (activity != null && activity.requestedOrientation != requestedOrientation) {
            activity.requestedOrientation = requestedOrientation
        }
    }

    // The player outlives a change of stream. Headers are read per request from
    // this holder, so switching quality - or a source handing back a freshly
    // signed credential - no longer needs a new ExoPlayer, and a short-lived
    // token cannot go stale inside the data source.
    val streamHeaders = state.selectedStream?.headers.orEmpty()
    val headerHolder = remember { mutableStateOf(streamHeaders) }
    headerHolder.value = streamHeaders
    // Cache-first, so an episode that was downloaded plays from disk with no extension call
    // and no network request. Passed as a wrapper rather than the player reaching for the
    // engine, which keeps playback working unchanged when nothing has been downloaded.
    val downloadEngine = (context.applicationContext as WatchBoxApplication)
        .container
        .downloadEngine
    // Kept so a stream with separate audio URLs can be merged through the very same chain
    // the player reads with - cache wrapper and per-request headers included.
    //
    // A plain holder rather than state: it is written once while the player is built and
    // only ever read inside an effect, so making it observable would invite a recomposition
    // for a value that never changes again.
    val mediaSourceFactory = remember {
        arrayOfNulls<androidx.media3.exoplayer.source.DefaultMediaSourceFactory>(1)
    }

    // A "no seek" stream is downloaded front to back into a temporary file and played from it,
    // so everything already downloaded can be sought to. One at a time; replaced (and its file
    // deleted) when the stream changes, and closed with the screen.
    var tempStream by remember { mutableStateOf<ProgressiveTempFile?>(null) }
    val tempProgress = tempStream?.progress?.collectAsStateWithLifecycle()?.value
    DisposableEffect(Unit) {
        ProgressiveTempFile.clearStale(context.cacheDir)
        onDispose { tempStream?.close() }
    }
    // Asked on exit when a no-seek stream's temp file finished downloading: keep it as a
    // download, or clear it. Null while no question is pending.
    var keepTempPrompt by remember { mutableStateOf<(() -> Unit)?>(null) }
    val keepScope = rememberCoroutineScope()
    val downloadController = (context.applicationContext as WatchBoxApplication).container.downloadController

    /** Runs [leave] now, or first asks what to do with a completed temp download. */
    fun leaveAfterTempCheck(leave: () -> Unit) {
        if (isExiting) return
        val guardedLeave = {
            if (!isExiting) {
                isExiting = true
                leave()
            }
        }
        val temp = tempStream
        if (temp != null && temp.progress.value.done && temp.file.length() > 0) {
            // Playback is paused by the effect watching keepTempPrompt, below the player.
            keepTempPrompt = guardedLeave
        } else {
            guardedLeave()
        }
    }
    val embeddedAssBridge = remember { LibassEmbeddedBridge() }
    val embeddedAssState by embeddedAssBridge.state.collectAsStateWithLifecycle()
    val exoPlayer = remember {
        PlayerFactory.create(
            context = context,
            headerProvider = { headerHolder.value },
            cacheWrapper = { upstream -> downloadEngine.cacheAwareFactory(upstream) },
            embeddedAssBridge = embeddedAssBridge,
            onMediaSourceFactory = { mediaSourceFactory[0] = it },
        )
    }

    val castState by castManager.state.collectAsStateWithLifecycle()

    // Discovery is retried on grant, so the list fills in without the user having
    // to close and reopen the panel.
    val nearbyPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) castManager.discover()
    }

    // While casting, this screen is a remote control and nothing else: the phone must not
    // play or make a sound.
    //
    // A one-shot pause was not enough. Anything that rebuilds the media item - a quality
    // switch, a downloaded subtitle - sets playWhenReady = true again, and PlayerFactory
    // builds every new instance with it set, so local audio came back mid-session. The
    // volume is therefore zeroed as well as paused, and both are restored when the session
    // ends. Muting is what actually guarantees silence; the pause just stops it buffering
    // a stream nobody is watching.
    //
    // Playback is not resumed automatically when the session ends - stopping a cast is as
    // likely to mean "I am done" as "I will carry on here" - but the local player is moved to
    // where the receiver got to, so pressing play continues from there instead of from
    // wherever the phone was when casting started, which could be an hour earlier.
    var lastCastPositionMs by remember { mutableLongStateOf(0L) }

    LaunchedEffect(castState.isCasting, exoPlayer) {
        if (castState.isCasting) {
            exoPlayer.volume = 0f
            exoPlayer.playWhenReady = false
            exoPlayer.pause()
        } else {
            exoPlayer.volume = 1f

            // Captured before the session cleared it, so it is still meaningful here.
            if (lastCastPositionMs > 0) {
                exoPlayer.seekTo(lastCastPositionMs)
                lastCastPositionMs = 0L
            }
        }
    }

    // The PlayerView must be re-bound whenever the instance above is replaced.
    // AndroidView's factory runs only once, so binding there alone left video
    // attached to the discarded player while audio came from the new one -- the
    // "sound but black screen" symptom.
    var playerView by remember { mutableStateOf<PlayerView?>(null) }
    LaunchedEffect(exoPlayer, playerView) {
        playerView?.player = exoPlayer
    }

    // Media3's own subtitle view is hidden and cues are drawn by
    // ComposeSubtitleView instead. SubtitlePainter hardcodes the outline width to
    // 2dp with no API to change it, so honouring an outline-width setting is only
    // possible by rendering the cues ourselves.
    LaunchedEffect(playerView) {
        playerView?.subtitleView?.visibility = android.view.View.GONE
    }

    var isPlaying by remember { mutableStateOf(false) }
    var isBuffering by remember { mutableStateOf(true) }
    var positionMs by remember { mutableLongStateOf(0L) }

    // Which episode [positionMs] belongs to.
    //
    // The ticker keeps writing a position for whatever is playing, so on an episode change it
    // still holds the previous one's - and the media effect below prefers it over the resume
    // point, which started every new episode partway through the last one. Tracking the owner
    // makes "carry the position over" mean the same episode rather than merely the same session.
    var positionEpisodeUrl by remember { mutableStateOf<String?>(null) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var bufferedMs by remember { mutableLongStateOf(0L) }
    // Keep controls hidden during initial load and right as playback begins; user tap or
    // D-pad brings them up on demand.
    var controlsVisible by remember { mutableStateOf(false) }
    var openPanel by remember { mutableStateOf(PlayerPanel.NONE) }
    var pendingVerificationServer by remember { mutableStateOf<String?>(null) }
    val openServerWebView = rememberSourceWebView {
        val server = pendingVerificationServer ?: return@rememberSourceWebView
        pendingVerificationServer = null
        viewModel.retryVerifiedServer(server)
    }

    /**
     * Bumped on every remote press, to re-arm the auto-hide timer.
     *
     * Counts presses this screen did *not* consume too: moving focus between the
     * controls is exactly the case where they must stay up, and those events are
     * deliberately left for the focus system.
     */
    var lastInteraction by remember { mutableIntStateOf(0) }

    val playerFocusRequester = remember { FocusRequester() }
    val playFocusRequester = remember { FocusRequester() }

    /** Observed focus, not assumed - see the retry below. */
    var playHasFocus by remember { mutableStateOf(false) }

    /**
     * The last error the player reported, or null once it recovers.
     *
     * Declared up here because the focus effect below reads it: the transport row
     * is not composed while an error is showing, so focus must not be sent to it.
     */
    var playbackError by remember { mutableStateOf<PlaybackException?>(null) }
    var speedBoostHeld by remember(exoPlayer) { mutableStateOf(false) }
    val selectedPlaybackSpeed by rememberUpdatedState(state.speed)
    val speedBoostAvailable = supportsHoldToBoost(
        isMobileBuild = BuildConfig.FORM_FACTOR == "mobile",
        formFactor = deviceFormFactor,
    ) && !state.locked && !castState.isCasting && openPanel == PlayerPanel.NONE &&
        keepTempPrompt == null && !state.isResolving && state.selectedStream != null &&
        playbackError == null && (isPlaying || exoPlayer.playWhenReady)
    val speedBoostActive = speedBoostHeld && speedBoostAvailable

    /**
     * Whether the on-screen controls are the D-pad's target.
     *
     * Also gates the video surface's focusability. The surface fills the window, so
     * every control sits geometrically *inside* it: while it is focusable, a
     * directional search from a control finds no candidate beyond the surface's own
     * bounds and focus never leaves the centre row. Dropping it out of the focus
     * order while the controls are up is what lets Up and Down reach the header and
     * the pill row.
     */
    val noServersFound = !state.isResolving &&
        state.selectedStream == null &&
        state.errorMessage != null

    val controlsOwnFocus = controlsVisible &&
        !state.locked &&
        !state.isResolving &&
        !noServersFound &&
        openPanel == PlayerPanel.NONE

    // Focus follows the controls, on TV only.
    //
    // The controls are the D-pad's target while they are up, so something in them has
    // to hold focus or the first press is spent moving off the video surface. When they
    // hide, focus returns to the surface, which is what keeps the reveal-first key
    // handling working.
    //
    // A panel takes precedence over both. It covers the controls and is the only thing
    // the user can act on, so it claims focus itself - sending focus back to the video
    // surface here would leave the panel unreachable, since the surface is not adjacent
    // to it in any direction the D-pad can travel.
    //
    // The retry mirrors tvInitialFocus, including why it watches playHasFocus rather
    // than the call: AnimatedVisibility composes the controls over the frames after
    // this runs, and requestFocus reports success even when its target has no node yet,
    // so trusting the return value exits the loop having moved nothing.
    //
    // `skipButtonOwnsFocus` keeps this effect out of the skip button's way. Both would
    // otherwise claim focus the moment the controls hide - this one for the video surface,
    // the button for itself - and whichever ran second would win, non-deterministically.
    // The button is the useful target while it is showing, so it takes precedence.
    val skipButtonOwnsFocus = focusDrivenPlayer &&
        !controlsOwnFocus &&
        !state.locked &&
        state.skipIntervals.any { it.contains(positionMs) }

    LaunchedEffect(
        controlsVisible,
        openPanel,
        state.locked,
        state.isResolving,
        skipButtonOwnsFocus,
        playbackError,
        focusDrivenPlayer,
    ) {
        if (!focusDrivenPlayer) return@LaunchedEffect

        if (openPanel != PlayerPanel.NONE) return@LaunchedEffect

        if (skipButtonOwnsFocus) return@LaunchedEffect

        // The play button is not composed while an error is showing, so asking for
        // its focus would burn every attempt on a node that does not exist and
        // leave the remote with nothing selected. The error card carries its own
        // retry button, which is the useful target then.
        if (playbackError != null) return@LaunchedEffect

        if (!controlsOwnFocus) {
            runCatching { playerFocusRequester.requestFocus() }
            return@LaunchedEffect
        }

        repeat(CONTROL_FOCUS_ATTEMPTS) {
            withFrameNanos { }
            runCatching { playFocusRequester.requestFocus() }
            if (playHasFocus) return@LaunchedEffect
            delay(CONTROL_FOCUS_RETRY_MS)
        }
    }

    // ----------------------------------------------------------- transport routing
    //
    // Every playback control goes through these three, so casting is handled in one place
    // rather than at each call site. There are six of those - the buttons, the remote keys,
    // the slider, double-tap and drag-to-scrub - and adding an isCasting branch to each is
    // how one of them ends up forgotten and still driving the paused local player.
    //
    // `transportPosition` is the position the controls should act on: the receiver's while
    // casting, the local player's otherwise.

    val transportPosition: () -> Long = {
        if (castState.isCasting) castState.positionMs else exoPlayer.currentPosition
    }

    val transportIsPlaying: () -> Boolean = {
        if (castState.isCasting) castState.isRemotePlaying else exoPlayer.isPlaying
    }

    val transportPlay: () -> Unit = {
        if (castState.isCasting) {
            castManager.play()
        } else {
            if (exoPlayer.playbackState == Player.STATE_ENDED) exoPlayer.seekTo(0L)
            exoPlayer.play()
        }
    }

    val transportPause: () -> Unit = {
        if (castState.isCasting) castManager.pause() else exoPlayer.pause()
    }

    val transportTogglePlay: () -> Unit = {
        if (transportIsPlaying()) transportPause() else transportPlay()
    }

    val transportSeekTo: (Long) -> Unit = seek@{ requested ->
        // A no-seek stream playing over the network would restart its download from byte 0
        // on every jump. Played from its temp file it can seek, but only as far as has been
        // downloaded: the target is clamped a few seconds short of that edge.
        val temp = tempStream
        val target = if (temp != null) {
            val limit = tempSeekLimitMs(tempProgress, durationMs)
            if (limit <= 0L) return@seek
            requested.coerceAtMost(limit)
        } else {
            if (state.selectedStream?.canSeek == false) return@seek
            requested
        }
        // Clamped against whichever duration is known. A receiver rejects a seek past the end
        // outright, and DLNA renderers in particular can drop the session over it.
        val limit = durationMs.coerceAtLeast(0L)
        val clamped = if (limit > 0) target.coerceIn(0L, limit) else target.coerceAtLeast(0L)

        if (castState.isCasting) castManager.seekTo(clamped) else exoPlayer.seekTo(clamped)
    }

    val transportSeekBy: (Long) -> Unit = { delta ->
        transportSeekTo(transportPosition() + delta)
    }

    /**
     * Accumulated double-tap seek, for the on-screen feedback.
     *
     * Accumulated rather than reset per tap so a rapid run reads as one total - four taps show
     * "+40s" instead of flashing "+10s" four times. [seekTapBump] restarts the decay on every
     * tap; without a separate counter, a second tap of the same size would not re-trigger the
     * effect and the indicator would vanish mid-run.
     */
    var seekTapAccumulatedMs by remember { mutableLongStateOf(0L) }
    var seekTapOnLeft by remember { mutableStateOf(false) }
    var seekTapBump by remember { mutableIntStateOf(0) }

    /**
     * Seeks by [delta] and draws the on-screen readout.
     *
     * Every relative seek goes through this, so the feedback cannot be forgotten at one call
     * site. It was: the double-tap gesture and the remote keys each drew the readout
     * themselves, while the +10/-10 buttons called the bare seek and moved the position with
     * no acknowledgement at all - the same action feeling broken depending on how it was
     * invoked.
     */
    fun seekByAnnounced(delta: Long) {
        // No readout either: announcing a seek that did not happen would read as a fault.
        if (tempStream == null && state.selectedStream?.canSeek == false) return
        transportSeekBy(delta)
        seekTapAccumulatedMs = accumulateSeekTap(seekTapAccumulatedMs, delta)
        seekTapOnLeft = delta < 0
        seekTapBump++
    }

    fun flushCurrentProgress() {
        // Ignore the old player's clock between an episode selection and preparation.
        if (!state.isResolving && positionEpisodeUrl != null &&
            positionEpisodeUrl == state.episode?.url
        ) {
            viewModel.flushProgress(
                transportPosition(),
                if (castState.isCasting) durationMs else exoPlayer.duration,
            )
        }
    }

    fun selectEpisode(episode: EpisodeEntry) {
        if (episode.url == state.episode?.url) return
        flushCurrentProgress()
        viewModel.goToEpisode(episode)
        openPanel = PlayerPanel.NONE
        controlsVisible = true
    }

    // Pointer-input coroutines outlive recompositions. These callbacks must see the
    // latest episode, seekability and cast transport without restarting every tick.
    val latestSeekByAnnounced by rememberUpdatedState<(Long) -> Unit>(::seekByAnnounced)
    val latestTogglePlay by rememberUpdatedState(transportTogglePlay)
    val latestReelSwipe by rememberUpdatedState<(Float, Float) -> Unit>({ dragY, threshold ->
        when (reelSwipeAction(dragY, threshold, state.hasNextEpisode, state.hasPreviousEpisode)) {
            ReelSwipeAction.NEXT -> state.nextEpisode?.let(::selectEpisode)
            ReelSwipeAction.PREVIOUS -> state.previousEpisode?.let(::selectEpisode)
            ReelSwipeAction.NONE -> Unit
        }
    })

    /**
     * Applies a mapped remote action.
     *
     * Returns true when the key was consumed, so unhandled keys still fall through to
     * the system - Back in particular must keep working.
     */
    fun handlePlayerKey(action: PlayerKeyAction): Boolean {
        // A seek from the hidden state stays hidden.
        //
        // Revealing here would undo the point of seeking with the controls down: the
        // overlay would cover the picture on every skip, and the next press would go to
        // the focus system rather than the transport. The seek readout provides the
        // feedback instead.
        val seeksBlind = !controlsVisible &&
            (action == PlayerKeyAction.SEEK_BACK || action == PlayerKeyAction.SEEK_FORWARD)

        // Any other handled press re-arms the auto-hide timer, so the controls do not
        // vanish mid-interaction.
        if (action != PlayerKeyAction.NONE && action != PlayerKeyAction.DISMISS && !seeksBlind) {
            controlsVisible = true
        }

        return when (action) {
            PlayerKeyAction.SHOW_CONTROLS -> true

            PlayerKeyAction.TOGGLE_PLAY -> {
                transportTogglePlay()
                true
            }

            PlayerKeyAction.PLAY -> { transportPlay(); true }
            PlayerKeyAction.PAUSE -> { transportPause(); true }

            PlayerKeyAction.SEEK_BACK, PlayerKeyAction.SEEK_FORWARD -> {
                val delta = if (action == PlayerKeyAction.SEEK_FORWARD) {
                    PLAYER_KEY_SEEK_MS
                } else {
                    -PLAYER_KEY_SEEK_MS
                }
                // Draws the readout too, so a remote seek is acknowledged on screen even
                // with the controls hidden.
                seekByAnnounced(delta)
                true
            }

            PlayerKeyAction.NEXT_EPISODE -> {
                state.nextEpisode?.let(::selectEpisode) != null
            }

            PlayerKeyAction.PREVIOUS_EPISODE -> {
                state.previousEpisode?.let(::selectEpisode) != null
            }

            // Returns false so the system handles Back when there is nothing of ours
            // left to dismiss, which is what leaves the player.
            PlayerKeyAction.DISMISS -> when {
                openPanel != PlayerPanel.NONE -> { openPanel = PlayerPanel.NONE; true }
                state.locked -> { viewModel.setLocked(false); true }
                controlsVisible -> { controlsVisible = false; true }
                else -> false
            }

            PlayerKeyAction.NONE -> false
        }
    }

    // Claimed once the surface exists, so the first remote press does something.
    // On TV the effect above takes over from here, moving focus onto the controls
    // whenever they are up; this still matters for the phone and for the window
    // between composition and that effect's first frame.
    LaunchedEffect(Unit) {
        runCatching { playerFocusRequester.requestFocus() }
    }
    var castPanelOpen by remember { mutableStateOf(false) }

    fun openCastingPanel() {
        castPanelOpen = true
        CastPermissions.required
            ?.takeIf { !CastPermissions.isGranted(context) }
            ?.let(nearbyPermission::launch)
        castManager.discover()
    }

    // Brightness is window-scoped, so it is tied to this activity; volume is a
    // system stream and re-synced whenever a gesture starts.
    val brightness = remember(activityForBrightness) {
        BrightnessController(activityForBrightness)
    }

    // Released when the player closes, so the dim level does not follow the user out.
    //
    // The window belongs to the Activity, not to this screen, and this app runs every screen in
    // one Activity - so nothing destroys the window on leaving the player and the override
    // persisted across the whole app. There is no brightness gesture outside the player, which
    // left no way to undo it short of killing the app.
    DisposableEffect(brightness) {
        onDispose { brightness.release() }
    }
    val volume = remember { VolumeController(context) }
    var activeGesture by remember { mutableStateOf(VerticalGesture.NONE) }
    var gestureLevel by remember { mutableFloatStateOf(0f) }

    // Clears the indicator once tapping stops. Keyed on the bump so each tap restarts the wait.
    LaunchedEffect(seekTapBump) {
        if (seekTapAccumulatedMs == 0L) return@LaunchedEffect
        delay(SEEK_TAP_VISIBLE_MS)
        seekTapAccumulatedMs = 0L
    }

    // The player's current track list, mirrored into state so the subtitle-selection effect
    // re-runs when a sideloaded track finishes parsing.
    val trackIdentity = PlayerTrackIdentity(
        state.episode?.url, state.selectedStream?.url, state.subtitles.map { it.url },
    )
    val loadedTrackIdentity = remember { arrayOfNulls<PlayerTrackIdentity>(1) }
    var trackSnapshot by remember {
        mutableStateOf<Pair<PlayerTrackIdentity?, androidx.media3.common.Tracks>?>(null)
    }
    val tracks = trackSnapshot?.takeIf { it.first == trackIdentity }?.second

    /**
     * Text tracks belonging to the stream itself, as opposed to ours.
     *
     * The stream's own tracks come first in Media3's list and the sideloaded ones
     * are appended, so the leading slice is the embedded set. Labelled by language
     * where the container names one, since that is all an MKV usually carries.
     */
    val embeddedTextGroups = remember(tracks, state.subtitles.size) {
        val textGroups = tracks?.groups.orEmpty()
            .filter { it.type == androidx.media3.common.C.TRACK_TYPE_TEXT }
        textGroups.take((textGroups.size - state.subtitles.size).coerceAtLeast(0))
    }

    val subtitleTrackFallback = stringResource(R.string.player_subtitle_track)
    val embeddedSubtitleTracks = remember(embeddedTextGroups, subtitleTrackFallback) {
        embeddedTextGroups.mapIndexed { index, group ->
            val format = group.mediaTrackGroup.getFormat(0)
            EmbeddedSubtitleTrack(
                label = format.label
                    ?: format.language?.takeIf { it.isNotBlank() && it != "und" }
                    ?: "$subtitleTrackFallback ${index + 1}",
                language = format.language.orEmpty(),
            )
        }
    }
    val selectedEmbeddedIndex = state.selectedEmbeddedSubtitleIndex
    LaunchedEffect(trackIdentity, embeddedSubtitleTracks) {
        viewModel.setEmbeddedSubtitleTracks(
            trackIdentity.episodeUrl, trackIdentity.streamUrl, embeddedSubtitleTracks,
        )
    }

    /**
     * Audio tracks the player can choose between, in track-group order.
     *
     * Covers both kinds at once. A file's own tracks come first, then any the source
     * delivered as separate playlists and this screen merged in - the merge appends its
     * sources after the video, so the tail of the list lines up with the stream's own
     * audio list, exactly as it does for sideloaded subtitles.
     */
    val embeddedAudioGroups = remember(tracks) {
        tracks?.groups.orEmpty()
            .filter { it.type == androidx.media3.common.C.TRACK_TYPE_AUDIO }
    }

    val audioTrackFallback = stringResource(R.string.player_audio_track)
    val sideloadedAudio = state.selectedStream?.audioTracks.orEmpty()
    val embeddedAudioTracks = remember(embeddedAudioGroups, audioTrackFallback, sideloadedAudio) {
        val offset = mergedAudioOffset(embeddedAudioGroups.size, sideloadedAudio.size)

        embeddedAudioGroups.mapIndexed { index, group ->
            val format = group.mediaTrackGroup.getFormat(0)
            val supplied = sideloadedAudio.getOrNull(index - offset)

            mergedAudioTrack(
                containerLabel = format.label,
                containerLanguage = format.language,
                suppliedLabel = supplied?.label,
                suppliedLanguage = supplied?.language,
                fallback = "$audioTrackFallback ${index + 1}",
            )
        }
    }

    /**
     * The active audio track, derived from the stored language rather than held as state.
     *
     * Keeping it derived is what makes the preference work across episodes: the next file's
     * track list arrives, this recomputes against it, and the right track is chosen without
     * anything having to remember an index that would not have transferred anyway.
     */
    // The exact row picked in this file. A language alone cannot tell two tracks apart - a
    // release can carry "Hindi 5.1" and "Hindi 2.0", or "English DTS" and "English DD" - so
    // choosing the second one snapped straight back to the first. The pick wins while it
    // still matches the stored language; a new file resets it and the language decides.
    var pickedAudioIndex by remember(state.selectedStream?.url) { mutableIntStateOf(-1) }
    val selectedAudioIndex = remember(embeddedAudioTracks, state.audioLanguage, pickedAudioIndex) {
        val picked = embeddedAudioTracks.getOrNull(pickedAudioIndex)
        if (picked != null && (picked.language.ifBlank { picked.label }) == state.audioLanguage) {
            pickedAudioIndex
        } else {
            embeddedAudioTracks.indexOfLanguage(state.audioLanguage)
        }
    }

    // Audio loudness normalizer attached to ExoPlayer's audio session.
    val audioNormalizer = remember { PlayerAudioNormalizer() }
    var audioSessionId by remember(exoPlayer) { mutableIntStateOf(exoPlayer.audioSessionId) }
    // Held as a single state (never recreated on stream change) so DisposableEffect(exoPlayer)'s
    // listener always writes to the live state rather than a discarded remember(url) instance.
    var renderedStreamUrl by remember { mutableStateOf<String?>(null) }
    val latestStreamUrl by rememberUpdatedState(state.selectedStream?.url)

    LaunchedEffect(audioNormalizer, audioSessionId, state.normalizeAudio, castState.isCasting) {
        audioNormalizer.apply(
            audioSessionId = audioSessionId,
            enabled = state.normalizeAudio && !castState.isCasting,
        )
    }

    // --- player listener
    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onAudioSessionIdChanged(sessionId: Int) {
                audioSessionId = sessionId
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                if (playing) {
                    renderedStreamUrl = latestStreamUrl
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) {
                    durationMs = exoPlayer.duration.coerceAtLeast(0L)
                    playbackError = null
                    renderedStreamUrl = latestStreamUrl
                }
                // A genuine end only. Switching episode calls clearMediaItems() on the player
                // that is still prepared, and media3 reports removing the current item with
                // nothing after it as STATE_ENDED. Treating that as the episode finishing
                // started the auto-next timer against the episode just chosen, which then
                // cleared the player again - so one press of next/previous ran straight
                // through every episode. A real end always still has its media item loaded.
                if (playbackState == Player.STATE_ENDED && exoPlayer.mediaItemCount > 0) {
                    viewModel.onPlaybackEnded(exoPlayer.currentPosition, exoPlayer.duration)
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                playbackError = error
                android.util.Log.e(TAG, "playback error: ${error.errorCodeName}", error)
            }

            // Text tracks arrive asynchronously - a sideloaded subtitle is fetched and parsed
            // after preparation - so the selection effect has to re-run when they land rather
            // than read them once.
            override fun onTracksChanged(newTracks: androidx.media3.common.Tracks) {
                trackSnapshot = loadedTrackIdentity[0] to newTracks
            }

            // Video-surface diagnostics. A black screen with working audio means
            // the renderer never got a surface, so these two are the signals that
            // actually distinguish "not decoding" from "decoding into nowhere".
            override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                android.util.Log.i(TAG, "video size ${videoSize.width}x${videoSize.height}")

            }

            override fun onRenderedFirstFrame() {
                renderedStreamUrl = latestStreamUrl
                android.util.Log.i(TAG, "first frame rendered")
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            audioNormalizer.release()
            exoPlayer.removeListener(listener)
            // Unbind before releasing: a released player left attached keeps the
            // surface and renders black.
            playerView?.player = null
            exoPlayer.release()
        }
    }

    // --- pause on background, flush progress
    //
    // Re-keyed on the player and the setting, not just the owner. The observer closes over both,
    // so an effect keyed on the owner alone would ignore the setting being toggled mid-session.
    // Same class of bug as the tap detector below.
    DisposableEffect(lifecycleOwner, exoPlayer, state.backgroundPlayback) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    // A temporary touch hold must never survive background playback.
                    speedBoostHeld = false
                    exoPlayer.setPlaybackSpeed(selectedPlaybackSpeed)
                    // Paused unless the user asked for background playback. Progress is written
                    // either way: leaving the app is exactly when the position must survive, and
                    // a background session can still be killed by the system at any point.
                    if (!state.backgroundPlayback) exoPlayer.pause()
                    flushCurrentProgress()
                }

                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // --- load / swap media whenever the selected stream or the subtitle set changes
    //
    // Keyed on the subtitle URLs as well as the stream. External subtitles are attached to the
    // MediaItem, so a newly downloaded one only becomes selectable if the item is rebuilt -
    // keyed on the stream alone it silently would not appear until the quality changed.
    //
    // Rebuilding restarts playback from zero, so the current position is captured and restored.
    // `positionMs` is already the live ticker value, which makes this a seek back to where the
    // viewer was rather than a jump to the resume point they had passed.
    //
    // Only for the same episode, though. Switching episode rebuilds the item too, and carrying the
    // position across meant a new episode opened at wherever the last one had reached - so the
    // position is used only when it belongs to the episode being prepared.
    LaunchedEffect(
        state.episode?.url,
        state.selectedStream?.url,
        state.subtitles.map { it.url },
        // Merged audio is part of the source, so it can only change by rebuilding it.
        state.selectedStream?.audioTracks?.map { it.url },
    ) {
        val episodeUrl = state.episode?.url
        val sameEpisode = positionEpisodeUrl != null && positionEpisodeUrl == episodeUrl
        if (!sameEpisode) {
            // Clear the old surface/audio immediately while the next reel resolves.
            // Otherwise the old reel keeps playing under the new episode's title.
            exoPlayer.pause()
            exoPlayer.clearMediaItems()
            tempStream?.close()
            tempStream = null
            positionMs = 0L
            durationMs = 0L
            bufferedMs = 0L
            playbackError = null
            seekTapAccumulatedMs = 0L
        }
        val stream = state.selectedStream ?: return@LaunchedEffect
        // Do not apply the previous file's text groups while the new reel is preparing.
        loadedTrackIdentity[0] = trackIdentity
        trackSnapshot = null

        // A no-seek stream starts from 0: its temp file is empty until the download begins, and
        // a resume point would sit waiting for everything before it to arrive.
        //
        // The one exception is a rebuild of the stream already playing - a subtitle downloaded
        // or an audio track merged in. Its temp download is kept, so the position goes back to
        // where the viewer was, clamped to what has downloaded.
        val usesTempFile = !stream.canSeek && !stream.isHls && !stream.isDash
        val reusedTemp = tempStream?.takeIf { usesTempFile && sameEpisode && it.url == stream.url }
        val resumeFrom = when {
            reusedTemp != null -> positionMs.coerceAtMost(
                tempSeekLimitMs(reusedTemp.progress.value, durationMs),
            ).coerceAtLeast(0L)
            usesTempFile || !stream.canSeek -> 0L
            sameEpisode && positionMs > 0 -> positionMs
            else -> state.resumeMs
        }

        // Cleared before the seek, not after: an episode with no resume point starts at zero, and
        // leaving the old value would let the next rebuild treat it as this episode's own.
        if (!sameEpisode) positionMs = 0L
        positionEpisodeUrl = episodeUrl

        // Cleared before preparing: the error belongs to the stream that failed,
        // and leaving it up would cover the new one's first frame and make a
        // working server look broken.
        playbackError = null

        val mediaItem = PlayerFactory.buildMediaItem(
            stream = stream,
            subtitles = state.subtitles,
            title = state.title,
            // Present only for a downloaded episode, and the reason its bytes can be
            // found: the cache was written under this key rather than under the URL,
            // which has long since expired.
            cacheKey = state.offlineCacheKey,
        )

        // A stream whose audio is a separate playlist has to be merged, or it plays silent:
        // the video rendition carries no audio track of its own. Everything else takes the
        // plain path, so the common case is untouched.
        val merged = mediaSourceFactory[0]?.let { factory ->
            PlayerFactory.buildMergedSource(
                item = mediaItem,
                audioTracks = stream.audioTracks,
                factory = factory,
            )
        }

        // Only a different stream replaces the temp download. The same one keeps downloading
        // across a rebuild instead of starting over from zero.
        if (reusedTemp == null) {
            tempStream?.close()
            tempStream = null
        }

        if (usesTempFile) {
            val temp = reusedTemp ?: ProgressiveTempFile(
                url = stream.url,
                headers = stream.headers,
                client = PlayerFactory.sharedHttp,
                cacheDir = context.cacheDir,
            ).also { it.start() }
            tempStream = temp
            // Most MKV releases keep their seek index (Cues) at the very end, and the extractor
            // jumps there before the first frame. With a file that is still downloading that
            // jump waits for 100%, so playback would not start until the download finished.
            // Skipping it lets playback start at once; seeking then works from the clusters
            // read so far, which is exactly the downloaded part.
            // Without the index the file reports itself unseekable and every seek goes back to
            // zero, so an even-bitrate seek map is substituted; see TempFileExtractorsFactory.
            val extractors = TempFileExtractorsFactory(totalBytes = { temp.progress.value.total })
            val source = androidx.media3.exoplayer.source.DefaultMediaSourceFactory(
                temp.dataSourceFactory(),
                extractors,
            )
                .setSubtitleParserFactory(LibassSubtitleParserFactory)
                .createMediaSource(mediaItem)
            exoPlayer.setMediaSource(source)
        } else if (merged != null) {
            exoPlayer.setMediaSource(merged)
        } else {
            exoPlayer.setMediaItem(mediaItem)
        }
        exoPlayer.prepare()
        if (resumeFrom > 0) exoPlayer.seekTo(resumeFrom)

        // Not while casting. This effect re-runs on a quality switch or a subtitle download,
        // and starting local playback then is what previously brought the phone's audio back
        // in the middle of a cast session.
        exoPlayer.playWhenReady = !castState.isCasting
    }

    // --- skip intervals
    //
    // Requested once the runtime is known rather than when the episode is chosen: AniSkip checks
    // the episode length against the interval it holds, so asking with a duration of zero returns
    // nothing at all. Keyed on the episode too, so a new episode re-asks.
    LaunchedEffect(state.episode?.url, durationMs) {
        if (durationMs > 0) viewModel.loadSkipTimes(durationMs)
    }

    // --- speed
    LaunchedEffect(exoPlayer, state.speed, speedBoostActive) {
        exoPlayer.setPlaybackSpeed(effectivePlaybackSpeed(state.speed, speedBoostActive))
    }

    // Closes the search once a download has succeeded. Keyed on the dedicated Applied state
    // rather than Idle: the search begins from Idle, so testing for that would dismiss the
    // panel in the same frame it opened.
    LaunchedEffect(state.subtitleSearch) {
        if (state.subtitleSearch is SubtitleSearchState.Applied) {
            if (openPanel == PlayerPanel.SUBTITLE_SEARCH) openPanel = PlayerPanel.NONE

            // A subtitle downloaded mid-session is not on the receiver at all: its track list is
            // fixed at load time, so there is nothing to switch to. Reloading is the only way to
            // introduce one, and it resumes from the receiver's own position so the viewer keeps
            // their place.
            //
            // Both protocols, not just Chromecast: DLNA needs it more, since it cannot switch
            // tracks at all and the DIDL metadata is only read when the media is set.
            if (castState.isCasting) {
                castManager.reloadCurrent(
                    state.toCastMedia(
                        runtimeMs = durationMs,
                        preferProgressive = castState.protocol == CastProtocol.DLNA,
                    ),
                )
            }

            viewModel.onSubtitleApplied()
        }
    }

    // --- subtitle selection
    //
    // Selected by track rather than by language. Language is not a unique key: two downloaded
    // English releases both report "en", so `setPreferredTextLanguage` would always resolve to
    // whichever Media3 saw first and the second could never be chosen. An override names the
    // exact track group, which is the only way to tell same-language tracks apart.
    //
    // Text groups are matched positionally against `state.subtitles` because that is the order
    // they were handed to the MediaItem in. Anything already embedded in the stream itself is
    // skipped, since it has no entry in our list to correspond to.
    //
    // The player's own text track is switched off entirely while a timing offset is in
    // effect. This is what actually makes the offset visible: the app draws its own shifted
    // cues, but leaving the decoder enabled meant it went on emitting the same lines at
    // their original times through `onCues`, so the unshifted copy kept appearing and the
    // correction looked like it did nothing.
    //
    // Only when there are cues to draw instead. With an unparsable subtitle - ASS/SSA, or an
    // embedded track with no URL - disabling the track would leave no subtitles at all,
    // which is far worse than ones that are slightly out.
    val rendersOwnCues = (state.subtitleOffsetMs != 0L ||
        state.preferParsedSubtitles ||
        state.assScriptText != null) &&
        (state.offsetCues.isNotEmpty() || state.assScriptText != null)

    LaunchedEffect(
        state.selectedSubtitleIndex,
        state.selectedStream?.url,
        tracks,
        rendersOwnCues,
        selectedEmbeddedIndex,
    ) {
        val wanted = state.selectedSubtitleIndex.takeIf { it >= 0 }

        val textGroups = tracks?.groups.orEmpty()
            .filter { it.type == androidx.media3.common.C.TRACK_TYPE_TEXT }

        val builder = exoPlayer.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(androidx.media3.common.C.TRACK_TYPE_TEXT)
            .setTrackTypeDisabled(
                androidx.media3.common.C.TRACK_TYPE_TEXT,
                wanted == null && selectedEmbeddedIndex < 0 || rendersOwnCues,
            )

        // Nothing further to select when the app is drawing the cues itself.
        if (rendersOwnCues) {
            exoPlayer.trackSelectionParameters = builder.build()
            return@LaunchedEffect
        }

        // An embedded track is chosen from the leading slice of the same list, so
        // its index needs no offset. Handled before ours because the two are
        // mutually exclusive and the panel clears whichever is not in use.
        if (selectedEmbeddedIndex >= 0) {
            textGroups.getOrNull(selectedEmbeddedIndex)?.let { group ->
                builder.addOverride(
                    androidx.media3.common.TrackSelectionOverride(group.mediaTrackGroup, 0),
                )
            }
            exoPlayer.trackSelectionParameters = builder.build()
            return@LaunchedEffect
        }

        // Sideloaded configurations are appended after the stream's own text tracks, so the
        // tail of the list lines up with ours.
        val offset = (textGroups.size - state.subtitles.size).coerceAtLeast(0)
        val group = wanted?.let { textGroups.getOrNull(it + offset) }

        if (group != null) {
            builder.addOverride(
                androidx.media3.common.TrackSelectionOverride(group.mediaTrackGroup, 0),
            )
        } else if (wanted != null) {
            // The chosen track has not been parsed yet - a remote subtitle is fetched lazily.
            // Falling back to the language keeps it working; the override lands once the
            // track list arrives and this effect re-runs.
            state.subtitles.getOrNull(wanted)?.language
                ?.takeIf { it.isNotBlank() }
                ?.let(builder::setPreferredTextLanguage)
        }

        exoPlayer.trackSelectionParameters = builder.build()
    }

    // --- embedded audio track selection
    //
    // Overrides the group rather than setting a preferred language, because a release can tag
    // two tracks with one language - a dub and its commentary both "eng" - and a language
    // preference cannot separate those. The stored language picks the index; the override
    // pins the exact group.
    LaunchedEffect(embeddedAudioGroups, selectedAudioIndex) {
        val group = embeddedAudioGroups.getOrNull(selectedAudioIndex)

        // No preference, or a file with nothing matching it: Media3's default stands. Its
        // choice is usually right, and overriding to track 0 here would override the
        // original audio of every file that happens not to carry the stored language.
        if (group == null) {
            exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                .buildUpon()
                .clearOverridesOfType(androidx.media3.common.C.TRACK_TYPE_AUDIO)
                .build()
            return@LaunchedEffect
        }

        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
            .buildUpon()
            .clearOverridesOfType(androidx.media3.common.C.TRACK_TYPE_AUDIO)
            .addOverride(
                androidx.media3.common.TrackSelectionOverride(group.mediaTrackGroup, 0),
            )
            .build()
    }

    // --- position ticker + throttled history writes
    //
    // While casting the clock comes from the receiver instead of the local player. The local
    // one is paused then, so reading it left the seek bar frozen at the moment casting began
    // while the television played on.
    //
    // History is still written, from whichever clock is authoritative. Keyed on isCasting so
    // the loop switches sources when a session starts or ends.
    LaunchedEffect(exoPlayer, state.episode?.url, state.selectedStream?.url, castState.isCasting) {
        while (true) {
            if (castState.isCasting) {
                positionMs = castState.positionMs.coerceAtLeast(0L)

                // Kept for when the session ends: stopCasting clears the mirrored clock, so
                // reading it after the fact would give zero.
                if (positionMs > 0) lastCastPositionMs = positionMs

                // The receiver's own duration is preferred but not always offered - some DLNA
                // renderers report zero - so the local player's is the fallback. It describes
                // the same stream either way.
                val remoteDuration = castState.durationMs
                if (remoteDuration > 0) {
                    durationMs = remoteDuration
                } else if (exoPlayer.duration > 0) {
                    durationMs = exoPlayer.duration
                }

                // Nothing is buffering locally, and leaving a stale value would draw a
                // buffered bar that has no meaning for the receiver.
                bufferedMs = 0L

                // Recorded even though the phone is not playing: the episode is being
                // watched, and stopping would lose the position and leave Continue Watching
                // pointing at wherever the cast happened to start.
                if (castState.isRemotePlaying && !state.isResolving &&
                    positionEpisodeUrl == state.episode?.url
                ) viewModel.onProgress(positionMs, durationMs)
            } else {
                positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                bufferedMs = tempStream?.let { tempDownloadedMs(tempProgress, durationMs) }
                    ?: exoPlayer.bufferedPosition.coerceAtLeast(0L)
                if (exoPlayer.duration > 0) durationMs = exoPlayer.duration
                if (isPlaying && !state.isResolving &&
                    positionEpisodeUrl == state.episode?.url
                ) viewModel.onProgress(positionMs, durationMs)
            }
            delay(500)
        }
    }

    // --- auto-hide controls
    //
    // Keyed on lastInteraction as well so navigating the controls keeps them up.
    // Directional keys are no longer consumed here - they move focus instead - so
    // without this the controls would hide three seconds in while the user was still
    // moving between buttons, taking the focused button with them.
    LaunchedEffect(controlsVisible, isPlaying, openPanel, lastInteraction) {
        if (controlsVisible && isPlaying && openPanel == PlayerPanel.NONE) {
            delay(CONTROLS_AUTO_HIDE_MS)
            controlsVisible = false
        }
    }

    // Back closes panels first, then leaves.
    //
    // The controls are only a Back layer on a television. There, they are the focus target -
    // dismissing them is a real action, and exiting playback because someone put the scrubber
    // away would be wrong. On a phone they are a transient overlay that a tap already toggles,
    // so treating them as a Back layer means the first press appears to do nothing and the
    // gesture has to be repeated to leave.
    //
    // Panels and the lock stay layered on both: those are things the user opened deliberately,
    // and dismissing them is what Back is for.
    //
    // This lives here rather than in mapPlayerKey because the manifest opts into
    // enableOnBackInvokedCallback, so on API 33+ the system consumes KEYCODE_BACK before the
    // view tree sees it and the DISMISS branch of the key mapping never runs.
    BackHandler {
        val controlsAreABackLayer = focusDrivenPlayer && controlsVisible

        when {
            castPanelOpen -> castPanelOpen = false
            openPanel != PlayerPanel.NONE -> openPanel = PlayerPanel.NONE
            state.locked -> viewModel.setLocked(false)
            controlsAreABackLayer -> controlsVisible = false
            keepTempPrompt != null -> keepTempPrompt = null
            else -> {
                flushCurrentProgress()
                leaveAfterTempCheck(onBack)
            }
        }
    }

    LaunchedEffect(keepTempPrompt != null) {
        if (keepTempPrompt != null) exoPlayer.pause()
    }

    space.nicart.watchbox.ui.download.KeepTempDownloadDialog(
        visible = keepTempPrompt != null,
        sizeBytes = tempStream?.file?.length() ?: 0L,
        onKeep = {
            val leave = keepTempPrompt
            val temp = tempStream
            keepTempPrompt = null
            keepScope.launch {
                if (temp != null) {
                    // Detached first so closing the screen does not delete the file mid-move.
                    tempStream = null
                    val kept = viewModel.keepTempDownload(temp.file, downloadController)
                    temp.detach(deleteFile = !kept)
                }
                leave?.invoke()
            }
        },
        onClear = {
            val leave = keepTempPrompt
            keepTempPrompt = null
            tempStream?.close()
            tempStream = null
            leave?.invoke()
        },
        onDismiss = { keepTempPrompt = null },
    )

    val playerDarkTokens = remember { wbThemeTokens(AppTheme.CINEMA_DARK) }
    WatchBoxDynamicThemeOverride(
        tokens = playerDarkTokens,
        updateSystemBars = false,
    ) {
    PlayerViewport(
        portrait = portraitPlayer,
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            // Remote input, handled at the root.
            //
            // Compose routes a key event up the focused node's ancestors, so this has
            // to sit above both the video surface and the controls: once focus moves
            // onto a control button the surface is no longer an ancestor, and a handler
            // attached there would stop seeing media keys entirely.
            //
            // onKeyEvent rather than onPreviewKeyEvent so the focused control gets
            // first refusal - OK must activate the focused button, not be swallowed
            // here - and unhandled directions still reach the focus system.
            .onKeyEvent { event ->
                // KeyUp only. A held direction repeats KeyDown, which would seek
                // dozens of times from one press.
                if (event.type != KeyEventType.KeyUp) return@onKeyEvent false

                // Counted before the mapping, so a press that moves focus rather
                // than acting still keeps the controls on screen.
                lastInteraction++

                val action = mapPlayerKey(
                    keyCode = event.nativeKeyEvent.keyCode,
                    controlsVisible = controlsVisible,
                    panelOpen = openPanel != PlayerPanel.NONE,
                    isLocked = state.locked,
                )
                handlePlayerKey(action)
            },
    ) {
        val metrics = remember(maxWidth) { playerMetricsFor(maxWidth) }
        val tabletopVideoHeight = foldable.horizontalHingeTop
            ?.takeIf { foldable.isTabletop && !portraitPlayer && it >= 160.dp && it < maxHeight - 120.dp }

        // --- video surface (kept cleanly in the top half above the hinge in tabletop posture)
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                    playerView = this
                }
            },
            update = { view ->
                // Re-asserted here too: on configuration change Compose may reuse
                // the view while the effect above has not re-run yet.
                if (view.player !== exoPlayer) view.player = exoPlayer
                view.resizeMode = if (portraitPlayer) {
                    AspectRatioFrameLayout.RESIZE_MODE_FIT
                } else {
                    when (state.aspectMode) {
                        AspectMode.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                        AspectMode.FILL -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                        AspectMode.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    }
                }
            },
            modifier = if (tabletopVideoHeight != null) {
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(tabletopVideoHeight)
            } else {
                Modifier.fillMaxSize()
            },
        )

        // --- gesture layer
        Box(
            modifier = Modifier
                .fillMaxSize()
                // Remote input. Focusable so key events arrive at all, and focus is
                // claimed on entry: without it the first press is spent establishing
                // focus and the remote appears dead. Key handling itself lives on the
                // root, which stays an ancestor once focus moves onto a control.
                //
                // Focusable only while the controls are down: it covers the whole
                // window, so leaving it in the focus order traps directional movement
                // inside its bounds - see controlsOwnFocus.
                .focusRequester(playerFocusRequester)
                .focusable(enabled = !controlsOwnFocus)
                // Updated callbacks carry the live seek limit and transport into this
                // detector without cancelling a double-tap when a playback tick arrives.
                .pointerInput(
                    state.locked, portraitPlayer, exoPlayer, speedBoostAvailable,
                    state.episode?.url, state.selectedStream?.url,
                ) {
                    detectTapGestures(
                        onPress = {
                            try {
                                tryAwaitRelease()
                            } finally {
                                // Runs on release, gesture cancellation and disposal.
                                speedBoostHeld = false
                            }
                        },
                        onLongPress = if (speedBoostAvailable) {
                            { offset ->
                                val edgePx = SYSTEM_EDGE_EXCLUSION_DP.dp.toPx()
                                if (isSpeedHoldArea(offset.x, size.width) &&
                                    !isInSystemEdgeZone(offset.y, size.height, edgePx)
                                ) {
                                    speedBoostHeld = true
                                }
                            }
                        } else {
                            null
                        },
                        onTap = {
                            if (state.locked) {
                                // Reveal the locked overlay briefly rather than
                                // toggling controls.
                                controlsVisible = false
                            } else if (portraitPlayer) {
                                latestTogglePlay()
                                controlsVisible = true
                                lastInteraction++
                            } else {
                                controlsVisible = !controlsVisible
                            }
                        },
                        onDoubleTap = { offset ->
                            if (state.locked) return@detectTapGestures
                            latestSeekByAnnounced(doubleTapSeekDelta(offset.x, size.width))
                        },
                    )
                }
                // One detector for both axes. Two separate pointerInput
                // modifiers would compete for the same pointer, so the axis is
                // decided once per drag and then locked: a seek never turns into
                // a volume change halfway through.
                .pointerInput(state.locked, portraitPlayer, state.episode?.url, durationMs) {
                    if (state.locked) return@pointerInput

                    val slop = viewConfiguration.touchSlop
                    val edgePx = SYSTEM_EDGE_EXCLUSION_DP.dp.toPx()

                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)

                        if (portraitPlayer) {
                            if (isInSystemEdgeZone(down.position.y, size.height, edgePx)) {
                                return@awaitEachGesture
                            }
                            var dx = 0f
                            var dy = 0f
                            var vertical = false
                            val threshold = maxOf(slop * 3, minOf(size.height * 0.12f, 96.dp.toPx()))
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                // Multi-touch/cancelled gestures never navigate.
                                if (event.changes.any { it.id != down.id && it.pressed } ||
                                    change.isConsumed || speedBoostHeld
                                ) break
                                if (change.changedToUpIgnoreConsumed()) {
                                    if (vertical) latestReelSwipe(dy, threshold)
                                    break
                                }
                                val delta = change.positionChange()
                                dx += delta.x
                                dy += delta.y
                                if (!vertical && kotlin.math.hypot(dx, dy) > slop) {
                                    if (!isVerticalDrag(dx, dy)) break
                                    vertical = true
                                }
                                if (vertical) change.consume()
                            }
                            return@awaitEachGesture
                        }

                        var axis = DragAxis.UNDECIDED
                        var seekAccumulated = 0f
                        var totalDx = 0f
                        var totalDy = 0f

                        // Left half is brightness, right half is volume, matching
                        // the convention every other video player uses.
                        val isLeftHalf = down.position.x < size.width / 2f
                        val nearSystemEdge =
                            isInSystemEdgeZone(down.position.y, size.height, edgePx)

                        var level = 0f

                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (change.isConsumed || speedBoostHeld ||
                                    event.changes.any { it.id != down.id && it.pressed }
                                ) break
                                if (change.changedToUpIgnoreConsumed()) break

                                val delta = change.positionChange()
                                totalDx += delta.x
                                totalDy += delta.y

                                if (axis == DragAxis.UNDECIDED) {
                                    val moved = kotlin.math.hypot(totalDx, totalDy)
                                    if (moved < slop) continue

                                    axis = if (isVerticalDrag(totalDx, totalDy)) {
                                        // Drags beginning at the very top or bottom
                                        // belong to the system shade and nav gesture.
                                        if (nearSystemEdge) DragAxis.IGNORED else DragAxis.VERTICAL
                                    } else {
                                        DragAxis.HORIZONTAL
                                    }
                                    // Taps and holds must not change brightness or volume.
                                    if (axis == DragAxis.VERTICAL) {
                                        if (!isLeftHalf) volume.sync()
                                        level = if (isLeftHalf) brightness.currentOrDefault() else volume.level
                                    }
                                }

                                when (axis) {
                                    DragAxis.VERTICAL -> {
                                        change.consume()
                                        level = (level + verticalDragToDelta(delta.y, size.height))
                                            .coerceIn(0f, 1f)

                                        if (isLeftHalf) {
                                            brightness.apply(level)
                                            activeGesture = VerticalGesture.BRIGHTNESS
                                        } else {
                                            volume.apply(level)
                                            activeGesture = VerticalGesture.VOLUME
                                        }
                                        gestureLevel = level
                                    }

                                    DragAxis.HORIZONTAL -> {
                                        change.consume()
                                        seekAccumulated += delta.x

                                        // Full-width drag spans 60s/90s/120s by runtime.
                                        val window = when {
                                            durationMs >= 3_600_000L -> 120_000f
                                            durationMs >= 1_800_000L -> 90_000f
                                            else -> 60_000f
                                        }
                                        val seekDelta = (seekAccumulated / size.width) * window
                                        if (kotlin.math.abs(seekDelta) >= 1_000f) {
                                            transportSeekBy(seekDelta.toLong())
                                            seekAccumulated = 0f
                                        }
                                        controlsVisible = true
                                    }

                                    else -> Unit
                                }
                            }
                        } finally {
                            activeGesture = VerticalGesture.NONE
                        }
                    }
                }
        )

        // Above the video, below the controls: cues must not be covered by the
        // scrubber, but must not sit above a dialog either.
        // How far the bottom-edge overlays clear the control stack.
        //
        // One value shared by the subtitles and the skip button, derived from the metrics
        // the controls are built from rather than hardcoded: the stack is the slider plus
        // its touch height, the timecode row and the pill row, all of which scale with
        // screen width. Animated so both rise and settle with the overlay instead of
        // jumping between two positions.
        val controlsUp = (portraitPlayer || controlsVisible) &&
            !state.locked &&
            !state.isResolving &&
            !noServersFound
        // The subtitles clear the same stack but need no button clearance, and they have
        // their own resting gap, so they animate on a slightly smaller value.
        val subtitleLift by animateDpAsState(
            targetValue = if (controlsUp && portraitPlayer) {
                SHORT_REELS_BOTTOM_INSET
            } else if (controlsUp) {
                metrics.sliderBottomOffset + metrics.sliderTouchHeight + CONTROL_STACK_HEIGHT
            } else {
                0.dp
            },
            animationSpec = tween(durationMillis = 220),
            label = "subtitle-lift",
        )

        val bottomOverlayLift by animateDpAsState(
            targetValue = if (controlsUp && portraitPlayer) {
                SHORT_REELS_BOTTOM_INSET + SKIP_CLEARANCE
            } else if (controlsUp) {
                metrics.sliderBottomOffset +
                    metrics.sliderTouchHeight +
                    CONTROL_STACK_HEIGHT +
                    SKIP_CLEARANCE
            } else {
                metrics.verticalPadding
            },
            animationSpec = tween(durationMillis = 220),
            label = "bottom-overlay-lift",
        )

        var libassFallback by remember(state.assScriptText, embeddedAssState.trackId) {
            mutableStateOf(false)
        }
        val useLibass = !libassFallback && (state.assScriptText != null || embeddedAssState.isActive)

        if (useLibass) {
            LibassSubtitleView(
                player = exoPlayer,
                assScriptText = state.assScriptText,
                embeddedAssBridge = embeddedAssBridge,
                aspectMode = state.aspectMode,
                portraitPlayer = portraitPlayer,
                offsetMs = state.subtitleOffsetMs,
                positionMs = positionMs,
                onUnavailable = { libassFallback = true },
                modifier = if (tabletopVideoHeight != null) {
                    Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(tabletopVideoHeight)
                } else {
                    Modifier.fillMaxSize()
                },
            )
        } else {
            ComposeSubtitleView(
                player = exoPlayer,
                style = subtitleStyle,
                offsetCues = state.offsetCues,
                preferParsedCues = state.preferParsedSubtitles,
                offsetMs = state.subtitleOffsetMs,
                positionMs = positionMs,
                // Lifted clear of the controls so dialogue is not hidden behind the scrubber
                // while they are on screen.
                //
                // Uses the stack height without the skip button's extra clearance, and drops
                // the resting inset entirely: the subtitle view already carries a 32dp gap of
                // its own, and stacking all three pushed cues into the middle of the picture
                // on a phone.
                bottomInset = if (controlsUp) subtitleLift else 0.dp,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // --- states
        val currentStreamUrl = state.selectedStream?.url
        val hasRenderedFirstFrame = currentStreamUrl != null && renderedStreamUrl == currentStreamUrl
        val showLogoLoader = state.isResolving ||
            (currentStreamUrl != null && !hasRenderedFirstFrame && !castState.isCasting && playbackError == null)

        // Start playback unobstructed once loading completes (unless a side panel is open).
        LaunchedEffect(hasRenderedFirstFrame) {
            if (hasRenderedFirstFrame && openPanel == PlayerPanel.NONE) {
                controlsVisible = false
            }
        }
        AnimatedVisibility(
            visible = showLogoLoader,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(280)),
        ) {
            val serverName = state.selectedStream?.facets?.server?.takeIf { it.isNotBlank() }
            val loadingStatus = when {
                state.isResolving -> stringResource(R.string.player_resolving)
                serverName != null -> stringResource(R.string.player_loading_server, serverName)
                else -> stringResource(R.string.player_loading_stream)
            }
            val slowSecondary = if (state.isResolving && state.resolveSeconds >= 5) {
                stringResource(R.string.player_resolving_slow, state.resolveSeconds)
            } else {
                null
            }
            PlayerLogoLoadingOverlay(
                logoUrl = state.detail?.logoUrl,
                backdropUrl = state.detail?.heroImage,
                title = state.title,
                episodeLabel = state.episodeLabel,
                statusLabel = loadingStatus,
                secondaryLabel = slowSecondary,
            )
        }

        when {
            state.isResolving -> Unit

            noServersFound -> {
                SourceErrorState(
                    title = stringResource(R.string.error_no_source),
                    body = state.errorMessage,
                    onRetry = viewModel::retry,
                    verificationRequest = state.verificationRequest,
                    modifier = Modifier.align(Alignment.Center),
                )
                WbBackButton(
                    onClick = {
                        flushCurrentProgress()
                        leaveAfterTempCheck(onBack)
                    },
                    frameless = true,
                    tint = Color.White,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 12.dp, top = 12.dp),
                )
            }

            // A failed stream otherwise sat behind the buffering spinner with no
            // way to tell it apart from a slow one, so the user waited on
            // something that was never going to start. Retry re-prepares the
            // same stream, which is worth offering because an expired
            // credential is re-signed on the next attempt.
            playbackError != null -> WbEmptyState(
                title = stringResource(R.string.player_error_title),
                body = stringResource(playerErrorMessage(playbackError!!)),
                actionLabel = stringResource(R.string.player_error_retry),
                onAction = {
                    playbackError = null
                    exoPlayer.prepare()
                    exoPlayer.play()
                },
                modifier = Modifier.align(Alignment.Center),
            )
        }

        // --- casting overlay
        //
        // Declared before the controls so they paint over it: in a Box, later children are drawn
        // on top. The overlay's own centred block hides while the controls are up, so the two do
        // not compete for the middle of the screen even though both are centred.
        CastingOverlay(
            isCasting = castState.isCasting,
            controlsVisible = controlsVisible && !state.locked && !state.isResolving,
            deviceName = castState.deviceName,
            title = state.title,
        )

        // --- skip intro / outro
        //
        // Outside the controls overlay on purpose: the controls auto-hide after three seconds and
        // an opening runs for ninety, so a button inside them would vanish for most of its window.
        // Position-driven, so it appears and leaves on its own.
        //
        // Shown while casting too. The earlier objection - that the local clock is not what the
        // receiver plays - no longer applies: the ticker feeds positionMs from
        // castState.positionMs during a session, so the button already tracks the receiver, and
        // transportSeekTo already routes the seek to it.
        //
        // Still hidden while locked, where input is deliberately ignored.
        if (!state.locked) {
            // Shares bottomOverlayLift with the subtitles, so the two never disagree about
            // where the control stack ends.
            SkipSegmentButton(
                intervals = state.skipIntervals,
                positionMs = positionMs,
                onSkip = { target -> transportSeekTo(target) },
                // On TV, and only while the controls are down: the button is then the one
                // actionable thing on screen, so OK should skip without the viewer having
                // to aim at it. With the controls up the play button owns focus, and taking
                // it would move the selection out from under a press in progress.
                autoFocus = skipButtonOwnsFocus,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = metrics.horizontalPadding, bottom = bottomOverlayLift),
            )
        }

        // --- double-tap seek readout
        //
        // On the side that was tapped, so the feedback appears under the finger that caused it.
        // Declared before the controls so they paint over it, and outside the controls overlay so
        // it works whether or not the controls happen to be up - a double-tap does not reveal
        // them, which is exactly when the picture alone gives no confirmation.
        SeekTapIndicator(
            accumulatedMs = seekTapAccumulatedMs,
            positionMs = positionMs,
            modifier = Modifier
                .align(if (seekTapOnLeft) Alignment.CenterStart else Alignment.CenterEnd)
                .padding(horizontal = 40.dp),
        )

        GestureLevelIndicator(
            gesture = activeGesture,
            level = gestureLevel,
            modifier = Modifier.align(Alignment.Center),
        )
        HoldSpeedIndicator(
            visible = speedBoostActive,
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 64.dp),
        )

        // --- controls
        if (portraitPlayer && !state.locked && !noServersFound) {
            ShortReelsControls(
                state = state,
                isPlaying = transportIsPlaying(),
                isBuffering = isBuffering && !castState.isCasting && playbackError == null,
                showPlaybackControl = controlsVisible,
                hideTransport = playbackError != null || showLogoLoader,
                seekable = tempStream != null || state.selectedStream?.canSeek != false,
                positionMs = positionMs,
                durationMs = durationMs,
                isCasting = castState.isCasting,
                audioTrackCount = embeddedAudioTracks.size,
                onPlayPause = {
                    transportTogglePlay()
                    controlsVisible = true
                    lastInteraction++
                },
                onSeek = transportSeekTo,
                onBack = {
                    flushCurrentProgress()
                    leaveAfterTempCheck(onBack)
                },
                onPrevious = { state.previousEpisode?.let(::selectEpisode) },
                onNext = { state.nextEpisode?.let(::selectEpisode) },
                onOpenPanel = { openPanel = it },
                onOpenCast = ::openCastingPanel,
                onLock = { viewModel.setLocked(true) },
            )
        }
        AnimatedVisibility(
            visible = !portraitPlayer &&
                controlsVisible &&
                !state.locked &&
                !state.isResolving &&
                !noServersFound,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            PlayerControlsOverlay(
                state = state,
                metrics = metrics,
                // The receiver's state while casting. The local player is paused then, so the
                // button would otherwise offer "play" for something already playing on the
                // television - and pressing it would pause the receiver, the opposite of what
                // the icon promised.
                isPlaying = transportIsPlaying(),
                // Nothing buffers locally while casting, and a spinner over a picture that is
                // playing elsewhere reads as a fault. A failed stream stops buffering too, so
                // the spinner gives way to the error rather than sitting on top of it.
                isBuffering = isBuffering && !castState.isCasting && playbackError == null,
                // Hide the center transport controls while an error OR the logo loading screen is
                // showing so they never overlap the centered logo or error message.
                hideTransport = playbackError != null || showLogoLoader,
                // A temp-file stream seeks within what has downloaded.
                seekable = tempStream != null || state.selectedStream?.canSeek != false,
                downloadPercent = tempProgress
                    ?.takeIf { tempStream != null && !it.done && it.total > 0 }
                    ?.let { (it.fraction * 100).toInt().coerceIn(0, 99) },
                downloadFraction = tempProgress
                    ?.takeIf { tempStream != null && it.total > 0 }
                    ?.let { if (it.done) 1f else it.fraction },
                positionMs = positionMs,
                durationMs = durationMs,
                bufferedMs = bufferedMs,
                onPlayPause = transportTogglePlay,
                onSeek = { target ->
                    transportSeekTo(target)
                    if (metricsForFocus.isTv) {
                        // A held timeline key must keep controls up and the thumb responsive.
                        if (!castState.isCasting) positionMs = transportPosition().coerceAtLeast(0L)
                        lastInteraction++
                    }
                },
                // Announced, so the buttons draw the same readout as a double-tap.
                onSeekBy = ::seekByAnnounced,
                // Null on the last episode and on a film, so the control is absent rather than
                // present but dead - a stop on the D-pad that does nothing when pressed is worse
                // than one that is not there.
                onNextEpisode = if (state.hasNextEpisode) {
                    {
                        // Flushed first: the episode is about to change, and the position for the
                        // one being left would otherwise be written against the new one.
                        state.nextEpisode?.let(::selectEpisode)
                    }
                } else {
                    null
                },
                onBack = {
                    flushCurrentProgress()
                    leaveAfterTempCheck(onBack)
                },
                onToggleLock = { viewModel.setLocked(true) },
                onCycleAspect = viewModel::cycleAspect,
                onToggleNormalizeAudio = viewModel::toggleNormalizeAudio,
                onOpenPanel = { openPanel = it },
                isCasting = castState.isCasting,
                castDeviceName = castState.deviceName,
                playFocusRequester = playFocusRequester,
                onPlayFocusChanged = { playHasFocus = it },
                audioTrackCount = embeddedAudioTracks.size,
                onOpenCast = ::openCastingPanel,
            )
        }

        AnimatedVisibility(
            visible = state.locked,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            LockedPlayerOverlay(onUnlock = { viewModel.setLocked(false) })
        }

        // --- side panels
        CastPanel(
            state = castState,
            visible = castPanelOpen,
            onSelectDevice = { device ->
                castManager.castTo(
                    device = device,
                    // DLNA renderers get a progressive stream where one exists. Chromecast
                    // decodes HLS itself, so it is left on whatever is playing locally.
                    media = state.toCastMedia(
                        runtimeMs = durationMs,
                        preferProgressive = device.protocol == CastProtocol.DLNA,
                    ),
                    positionMs = exoPlayer.currentPosition,
                )
                // Silenced now rather than when the session reports itself connected, which
                // can take several seconds - the phone should go quiet the moment the user
                // picks a device, not once the handshake finishes.
                exoPlayer.pause()
                castPanelOpen = false
            },
            onSendToExternal = {
                val media = state.toCastMedia(durationMs)
                ExternalCast.sendToWebVideoCaster(
                    context = context,
                    url = media.url,
                    headers = media.headers,
                    title = media.title,
                )
                castPanelOpen = false
            },
            onCastToChromecast = {
                castManager.castToConnectedChromecast(
                    media = state.toCastMedia(durationMs),
                    positionMs = exoPlayer.currentPosition,
                )
                exoPlayer.pause()
                castPanelOpen = false
            },
            onStopCasting = {
                castManager.stopCasting()
                castPanelOpen = false
            },
            onRescan = castManager::discover,
            onSetForceProxy = { enabled ->
                // Applied now and remembered for next time. Both are needed: the manager holds
                // the value the next cast reads, the store makes it survive a restart.
                castManager.setForceProxy(enabled)
                viewModel.setCastForceProxy(enabled)
            },
            onDismiss = { castPanelOpen = false },
        )

        PlayerPanels(
            panel = openPanel,
            state = state,
            embeddedSubtitles = embeddedSubtitleTracks.map { it.label },
            selectedEmbeddedIndex = selectedEmbeddedIndex,
            onSelectEmbedded = { index ->
                // A negative index only clears the old UI path before selecting a source
                // track or Off. Those selections record their own preference below.
                if (index >= 0) viewModel.selectEmbeddedSubtitle(index)
                openPanel = PlayerPanel.NONE
            },
            embeddedAudioTracks = embeddedAudioTracks,
            selectedAudioIndex = selectedAudioIndex,
            onSelectAudioTrack = { index ->
                // Stored as a language, so the choice carries to the next episode. A track
                // the container left untagged falls back to its label, which at least
                // matches the same release again.
                embeddedAudioTracks.getOrNull(index)?.let { track ->
                    pickedAudioIndex = index
                    viewModel.setAudioLanguage(track.language.ifBlank { track.label })
                }
                openPanel = PlayerPanel.NONE
            },
            onDismiss = { openPanel = PlayerPanel.NONE },
            onSelectStream = { stream: StreamOption ->
                viewModel.selectStream(stream)
                openPanel = PlayerPanel.NONE
                controlsVisible = false
            },
            onVerifyServer = { verification ->
                pendingVerificationServer = verification.server
                openServerWebView(verification.request)
            },
            onToggleNormalizeAudio = viewModel::toggleNormalizeAudio,
            onSelectSubtitle = { index ->
                viewModel.selectSubtitle(index)

                // Forwarded to the receiver as well while casting. The local player's track
                // selection is invisible to it - the receiver holds its own copy of the tracks -
                // so without this, changing subtitles mid-session changed nothing on the TV.
                //
                // Identified by URL rather than index: subtitles that could not be published are
                // dropped on the way to the receiver, so the two lists do not line up.
                if (castState.isCasting) {
                    if (castState.protocol == CastProtocol.DLNA) {
                        // DLNA fixes its subtitle in the DIDL metadata at load time, so there is
                        // no track to switch - the media has to be set again with the new choice.
                        castManager.reloadCurrent(
                            state.toCastMedia(runtimeMs = durationMs, preferProgressive = true),
                        )
                    } else {
                        castManager.setSubtitleTrack(state.subtitles.getOrNull(index)?.url)
                    }
                }

                openPanel = PlayerPanel.NONE
            },
            onSelectSpeed = {
                viewModel.setSpeed(it)
                openPanel = PlayerPanel.NONE
            },
            onSelectEpisode = { episode: EpisodeEntry ->
                selectEpisode(episode)
            },
            onOpenSubtitleSettings = { openPanel = PlayerPanel.SUBTITLE_STYLE },
            onSearchSubtitles = {
                // Opened before the search starts so the panel can show it running, rather
                // than the user pressing a row and seeing nothing happen for a second.
                openPanel = PlayerPanel.SUBTITLE_SEARCH
                viewModel.searchSubtitles()
            },
            onApplySubtitle = { result ->
                viewModel.applySubtitle(result)
                // Left open: the download can fail, and this panel is where that is reported.
                // It closes itself when the subtitle is playing.
            },
            subtitleStyle = subtitleStyle,
            // The panel stays open after each change so the effect can be seen on
            // the video behind it and adjusted again without reopening.
            onSetSubtitleSize = onSetSubtitleSize,
            onSetSubtitleBackground = onSetSubtitleBackground,
            onSetSubtitleEdgeWidth = onSetSubtitleEdgeWidth,
            onSetSubtitleColor = onSetSubtitleColor,
            // Marks are taken against the transport position, so a measurement made while
            // casting is measured against what the receiver is actually showing.
            onMarkSync = { mark -> viewModel.markSync(mark, transportPosition()) },
            onCancelSync = viewModel::cancelSync,
            onNudgeSubtitleOffset = viewModel::nudgeSubtitleOffset,
            onResetSubtitleOffset = { viewModel.setSubtitleOffset(0L) },
            onOpenSubtitleSync = { openPanel = PlayerPanel.SUBTITLE_SYNC },
        )
    }
    }
}

/**
 * Picks which stream to hand a receiver.
 *
 * [preferProgressive] is set for DLNA, which is effectively HLS-blind: a television handed an
 * `.m3u8` answers "file not supported", naming neither the format nor the app's part in it.
 * A plain-file stream is chosen instead when the source published one.
 *
 * Falls back to [selected] when every stream is HLS, so casting is attempted rather than
 * silently refused - a handful of renderers do manage it, and the receiver's own complaint is
 * more use than a button that does nothing.
 *
 * Top-level so the choice can be tested without a player: it is the difference between a
 * working cast and an error message with no explanation.
 */
internal fun castStreamFor(
    streams: List<StreamOption>,
    selected: StreamOption?,
    preferProgressive: Boolean,
): StreamOption? {
    if (!preferProgressive) return selected

    // Keeps the current stream when it already is progressive, so the quality the user chose
    // is not swapped for a different one unnecessarily. A DASH manifest counts as adaptive
    // here: renderers that reject HLS reject an .mpd for the same reason.
    if (selected != null && !selected.isHls && !selected.isDash) return selected

    return streams.firstOrNull { !it.isHls && !it.isDash } ?: selected
}

/**
 * Builds the payload for a receiver from the current playback state.
 *
 * The upstream headers are carried through deliberately: [CastManager] uses them
 * to decide whether the stream has to be relayed through the local proxy, since a
 * receiver cannot send a `Referer` itself.
 *
 * [preferProgressive] swaps an HLS stream for a plain-file one when the source offers both.
 * DLNA renderers are the reason: nearly none decode HLS, and a television handed an
 * `.m3u8` reports "file not supported" with nothing to say which part failed. Chromecast
 * handles HLS natively, so it keeps whatever the player is using.
 */
private fun PlayerUiState.toCastMedia(
    runtimeMs: Long = 0L,
    preferProgressive: Boolean = false,
): CastMedia {
    val stream = castStreamFor(streams, selectedStream, preferProgressive)

    return CastMedia(
        url = stream?.url.orEmpty(),
        headers = stream?.headers.orEmpty(),
        mimeType = when {
            stream?.isHls == true -> "application/vnd.apple.mpegurl"
            stream?.isDash == true -> "application/dash+xml"
            else -> "video/mp4"
        },
        title = title,
        subtitle = episodeLabel,
        artworkUrl = detail?.posterUrl,
        // The runtime the local player worked out, not zero. DLNA builds its metadata from
        // this, and a renderer told a stream is zero-length can refuse to seek in it at all.
        durationMs = runtimeMs.coerceAtLeast(0L),
        // Downloaded subtitles are cast too, marked so CastManager can republish them.
        //
        // They were previously dropped, on the reasoning that a receiver cannot open a file://
        // path and would ignore SubRip anyway. Both are true and neither is a reason to give up:
        // the proxy already serves the video from this device, so it can serve the subtitle file
        // as well, and converting SubRip to WebVTT on the way out is a small transformation.
        subtitles = subtitles.map {
            CastSubtitle(
                url = it.url,
                label = it.label,
                language = it.language,
                isLocalFile = it.url.startsWith("file:"),
            )
        },
        isMovie = episodes.size <= 1,
        selectedSubtitleIndex = selectedSubtitleIndex,
    )
}

/** Which axis a drag was locked to, decided once per gesture. */
private enum class DragAxis { UNDECIDED, HORIZONTAL, VERTICAL, IGNORED }

/**
 * Turns a [PlaybackException] into something worth showing a user.
 *
 * The error code is the only reliable signal here - the exception message is
 * usually an internal detail, and often absent - so each cause the sources
 * actually hit is mapped to a sentence that says what to do next. Nearly every
 * one of these is a dead or expired link rather than anything the user can fix,
 * so the advice is to try another server.
 */
@StringRes
private fun playerErrorMessage(error: PlaybackException): Int = when (error.errorCode) {
    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
    PlaybackException.ERROR_CODE_IO_NO_PERMISSION,
    PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
    -> R.string.player_error_network

    PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE,
    PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
    PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
    PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED,
    PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED,
    -> R.string.player_error_container

    PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
    PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED,
    PlaybackException.ERROR_CODE_DECODING_FAILED,
    PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
    PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
    -> R.string.player_error_decoder

    PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED,
    PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED,
    -> R.string.player_error_audio

    else -> when (val cause = error.cause) {
        // The HTTP status is the useful part and it is only on the cause, so a
        // 403 can be told apart from a 404 rather than both reading as "network".
        is androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException ->
            when (cause.responseCode) {
                401, 403 -> R.string.player_error_denied
                404, 410 -> R.string.player_error_missing
                else -> R.string.player_error_network
            }
        else -> R.string.player_error_network
    }
}

/**
 * Height at each end of the screen where vertical drags are left to the system.
 *
 * The top is where the notification shade is pulled from and the bottom is the
 * navigation-gesture area; claiming those makes the player fight the system UI.
 */
private const val SYSTEM_EDGE_EXCLUSION_DP = 48

/** How much of a temp-file stream is on disk, as a playback position. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
internal fun tempDownloadedMs(progress: ProgressiveTempFile.Progress?, durationMs: Long): Long {
    if (progress == null || durationMs <= 0) return 0L
    if (progress.done) return durationMs
    return (progress.fraction * durationMs).toLong()
}

/**
 * The furthest a temp-file stream can be sought to: a little short of the downloaded edge, so
 * the player lands on bytes that are already there rather than waiting at the very end.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
internal fun tempSeekLimitMs(progress: ProgressiveTempFile.Progress?, durationMs: Long): Long {
    val downloaded = tempDownloadedMs(progress, durationMs)
    if (progress?.done == true) return downloaded
    return (downloaded - TEMP_SEEK_MARGIN_MS).coerceAtLeast(0L)
}

private const val TEMP_SEEK_MARGIN_MS = 5_000L
