package space.nicart.watchbox.ui.detail

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.util.lerp
import kotlin.math.roundToInt
import space.nicart.watchbox.ui.components.WbAsyncImage
import space.nicart.watchbox.ui.components.WbOverlayButtonSize
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material3.MaterialTheme
import space.nicart.watchbox.ui.components.WbGlassIconButton
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import space.nicart.watchbox.core.ui.LocalLayoutMetrics
import space.nicart.watchbox.core.ui.LocalReduceMotion
import space.nicart.watchbox.core.ui.TvStableBringIntoViewSpec
import space.nicart.watchbox.core.ui.wb
import space.nicart.watchbox.extension.model.Extension
import space.nicart.watchbox.core.ui.tvInitialFocus
import space.nicart.watchbox.R
import space.nicart.watchbox.core.ui.WatchBoxDynamicThemeOverride
import space.nicart.watchbox.domain.AnimeCard
import space.nicart.watchbox.domain.EpisodeEntry
import space.nicart.watchbox.ui.components.NavOverlayPadding
import space.nicart.watchbox.ui.components.WbBackButton
import space.nicart.watchbox.ui.webview.SourceErrorState
import space.nicart.watchbox.ui.webview.rememberSourceWebView
import space.nicart.watchbox.ui.components.WbLoading
import space.nicart.watchbox.ui.components.WbPosterCard
import space.nicart.watchbox.ui.components.WbShelfSection
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import space.nicart.watchbox.ui.components.openInBrowser
import space.nicart.watchbox.ui.components.openYouTube
import androidx.compose.runtime.mutableIntStateOf
import space.nicart.watchbox.ui.download.DownloadQualityDialog
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.media3.common.util.UnstableApi
import space.nicart.watchbox.ui.download.DownloadDeleteDialog
import space.nicart.watchbox.ui.download.DownloadDeleteTarget
import space.nicart.watchbox.data.local.DownloadState
import space.nicart.watchbox.data.remote.TmdbPerson
import space.nicart.watchbox.domain.Studio
import space.nicart.watchbox.ui.download.BatchSeriesDownloadButton
import space.nicart.watchbox.ui.download.EpisodeDownloadButton
import space.nicart.watchbox.domain.AnimeDetail

/**
 * Title detail page.
 *
 * Keeps Nuvio's structure: a bare `LazyColumn` with the parallax hero as item 0
 * and a collapsing floating header layered above at a higher z-index. Sections
 * are padded 18dp horizontally with 20dp gaps.
 *
 * No season selector, cast rail or recommendations row: `getEpisodeList` returns
 * one flat list and extensions expose no cast or related titles.
 */
@UnstableApi
@Composable
fun DetailScreen(
    viewModel: DetailViewModel,
    onBack: () -> Unit,
    /** Resolves a source's owning extension, for its icon. */
    extensionForSource: (Long) -> Extension.Installed? = { null },
    onPlay: (episode: EpisodeEntry, resumeMs: Long) -> Unit,
    onOpenAnime: (AnimeCard) -> Unit,
    onOpenPerson: (TmdbPerson) -> Unit = {},
    onOpenStudio: (Studio) -> Unit = {},
    modifier: Modifier = Modifier,
    /**
     * Start playback as soon as the episode list is known.
     *
     * Set by the home hero's "Watch Now", which has no episode list of its own.
     */
    autoPlay: Boolean = false,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val downloadStatus by viewModel.downloadStatus.collectAsStateWithLifecycle()
    val downloadPicker by viewModel.picker.collectAsStateWithLifecycle()
    val automaticDownload by viewModel.automaticDownload.collectAsStateWithLifecycle()
    val batchDownload by viewModel.batchDownload.collectAsStateWithLifecycle()
    val context = LocalContext.current

    // Asked for the first time a download is started, not on arrival.
    //
    // The service runs either way, but from API 33 its progress notification is silently
    // dropped without this - so a download would appear to do nothing at all. Requested at
    // the point of the first download because that is when the reason for it is obvious;
    // asking on page open would be a prompt with no context.
    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { /* Declined is survivable: the download still runs, just quietly. */ }

    fun requestDownloadNotification() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context, android.Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    fun requestEpisodeDownload(episode: EpisodeEntry) {
        if (state.isShortReels) requestDownloadNotification()
        viewModel.requestDownload(episode)
    }

    // Held at screen level, not in the episode row: a row scrolled out of view is destroyed,
    // and a dialog owned by one would vanish with it mid-question.
    var pendingDelete by remember { mutableStateOf<DownloadDeleteTarget?>(null) }
    var pendingDownloadVerifyServer by remember { mutableStateOf<String?>(null) }
    val openDownloadWebView = rememberSourceWebView {
        val server = pendingDownloadVerifyServer
        pendingDownloadVerifyServer = null
        if (server != null) {
            viewModel.retryDownloadServerVerification(server)
        } else {
            viewModel.retryFailedDownload()
        }
    }

    // Which list the tab strip is showing.
    //
    // Screen-local rather than in the view model: a view preference that should reset when
    // the page is left, not survive it.
    //
    // The episode block is not held here. It belongs with the season selector, which
    // EpisodeList owns - keeping it at this level meant the blocks were computed from every
    // season's episodes combined while the filter ran inside, so the two disagreed.
    var detailTab by remember { mutableStateOf(DetailTab.EPISODES) }

    // Reviews are phone-only, so the layout has to know which it is.
    val isFocusDriven = LocalLayoutMetrics.current.isFocusDriven
    val reduceMotion = LocalReduceMotion.current

    // Fires once per back-stack entry, not once per composition: navigating to the
    // player disposes this composable while leaving DetailViewModel and saved state
    // alive, so a plain `remember` latch would reset on return and bounce straight back
    // into the player on every Back press.
    var autoPlayed by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(autoPlay, state.startTarget, autoPlayed) {
        if (!autoPlay || autoPlayed) return@LaunchedEffect
        val target = state.startTarget ?: return@LaunchedEffect
        autoPlayed = true
        if (!viewModel.consumeAutoPlay()) return@LaunchedEffect
        onPlay(target, state.resumeTarget?.second ?: 0L)
    }
    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    /** True while focus is on the action buttons, the first focusable item. */
    var atTopFocusable by remember { mutableStateOf(false) }

    // Owned here rather than by the hero, because the toggle for it sits in the top
    // overlay and the video it applies to sits in the list - two subtrees with only this
    // screen in common.
    //
    // Keyed on the trailer so a new title starts silent again: carrying the choice over
    // would mean navigating from an unmuted page to another one plays sound without it
    // having been asked for there.
    var trailerMuted by remember(state.trailer?.url) { mutableStateOf(true) }

    // The toggle waits on this. Before a frame has rendered there is no video to silence,
    // and the trailer may yet fail outright and never appear at all.
    var trailerPlaying by remember(state.trailer?.url) { mutableStateOf(false) }

    // Inline 30-second soundtrack preview player: stops trailer sound when a track plays,
    // and pauses itself if the user unmutes the hero trailer or starts an episode.
    val soundtrackPlayer = rememberSoundtrackPreviewPlayer(
        resetKey = state.detail?.key,
        onStartPlaying = { trailerMuted = true },
    )
    LaunchedEffect(trailerMuted) {
        if (!trailerMuted) soundtrackPlayer.pause()
    }
    val playEpisode: (EpisodeEntry, Long) -> Unit = remember(onPlay, soundtrackPlayer) {
        { episode, resumeMs ->
            soundtrackPlayer.stop()
            onPlay(episode, resumeMs)
        }
    }

    // Where Down from the overlay controls lands.
    //
    // The overlay is a separate layer stacked above the list, so the two are siblings
    // rather than neighbours: Compose's spatial search finds nothing below a control up
    // there and the remote stops dead. Naming the target explicitly is the same fix the
    // filter panel uses for its own list.
    val actionsFocusRequester = remember { FocusRequester() }
    val detailTabsFocusRequester = remember { FocusRequester() }

    // The two overlay controls, so each can name the other as its neighbour.
    val backFocusRequester = remember { FocusRequester() }
    val muteFocusRequester = remember { FocusRequester() }

    // Undoes the scroll that claiming initial focus causes.
    //
    // On a television the screen focuses its first focusable so the remote is live on
    // arrival, and Compose scrolls whatever it focuses into view. That focusable is the
    // play button, which sits at the foot of a hero as tall as the viewport - so the page
    // opened already scrolled past its own artwork, with the title and summary above the
    // top edge.
    //
    // Latched, and reset per title. Without the latch this would fire again every time
    // focus came back to the play button, dragging the page to the top from wherever the
    // user had scrolled to - so it runs once on arrival and then stays out of the way.
    //
    // Waits for focus to land rather than running immediately, because the request is
    // retried over several frames and a scroll before it arrives would be undone by it.
    // Snapped, not animated: this corrects a movement the user never asked for, so it
    // should not be seen happening at all.
    var openScrollCorrected by remember(state.detail?.key) { mutableStateOf(false) }
    LaunchedEffect(state.detail?.key, atTopFocusable, openScrollCorrected) {
        if (!isFocusDriven || openScrollCorrected || !atTopFocusable) return@LaunchedEffect
        listState.scrollToItem(0)
        openScrollCorrected = true
    }

    // Bumped by any input, and used as the idle timer's key so each one restarts it.
    //
    // Held out here because the root watches for input, while the timer that consumes it
    // has to live inside the constraints scope - it depends on whether the hero is still
    // the thing on screen, which is not known until the viewport is measured.
    var interactionTick by remember { mutableIntStateOf(0) }
    var rootCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { rootCoords = it }
            .background(MaterialTheme.wb.colors.background)
            // Any input revives the faded furniture and restarts its idle timer.
            //
            // Watched at the root and never consumed: this only needs to know that
            // something happened, and swallowing it would cost the press that caused it.
            // A preview handler rather than a plain one so a key taken by the list below -
            // Up returning to the hero, for instance - is still seen here.
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown) interactionTick++
                false
            }
            // Touch as well as the remote: a television may be a tablet in a stand, and
            // the requirement names both. Initial pass, so a tap on a button still
            // reaches it.
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(PointerEventPass.Initial)
                        interactionTick++
                    }
                }
            },
    ) {
        val metrics = LocalLayoutMetrics.current
        val isFocusDriven = metrics.isFocusDriven
        // Treat unfolded foldable inner displays (>= 600dp) as expanded screens so hero height,
        // padding, and readable content width stay cleanly proportioned.
        val isTablet = maxWidth >= 600.dp

        // A wide hero needs room for text *beside* the artwork, which a portrait tablet or
        // square unfolded foldable does not have. Gated on expanded landscape width (>= 840dp).
        val usesWideHero = metrics.isTv || maxWidth >= 840.dp

        val contentPadding = when {
            metrics.isTv -> metrics.screenPadding
            maxWidth >= 720.dp -> 32.dp
            isTablet -> 24.dp
            else -> 18.dp
        }
        val contentMaxWidth = if (isTablet) {
            (maxWidth.value * 0.72f).dp.coerceIn(520.dp, 680.dp)
        } else {
            maxWidth
        }
        // The wide hero is the screen, not a banner above it: it carries the badge,
        // title, metadata, summary and actions, and the Netflix layout depends on that
        // vertical room. The stacked phone hero keeps its own proportional sizing.
        //
        // The full viewport, not a fraction of it. At 78% the backdrop and trailer
        // stopped short of the bottom edge with the action row on flat background
        // beneath, so the cut was on screen - and with it whatever the video happened to
        // be showing along that line, which for a subtitled trailer is a line of someone
        // else's captions. Taking the whole height leaves the artwork no visible edge and
        // puts the copy and actions over it, which is what the hero was imitating.
        val heroHeight = maxHeight.coerceAtLeast(360.dp)

        val detail = state.detail
        // Editorial serif title renders directly in the hero, so PNG logo morphing is off.
        val hasMorphableLogo = false

        // Reset measured logo anchor rects whenever title or window geometry changes (e.g. fold/unfold).
        var heroLogoRestRect by remember(detail?.key, maxWidth, maxHeight, usesWideHero) {
            mutableStateOf<Rect?>(null)
        }
        var headerLogoRect by remember(detail?.key, maxWidth, maxHeight, usesWideHero) {
            mutableStateOf<Rect?>(null)
        }

        val scrollOffset by remember {
            derivedStateOf {
                if (listState.firstVisibleItemIndex == 0) {
                    listState.firstVisibleItemScrollOffset.toFloat()
                } else {
                    with(density) { heroHeight.toPx() }
                }
            }
        }
        val cinemaMode = trailerPlaying && !trailerMuted
        BackHandler(enabled = cinemaMode) { trailerMuted = true }
        LaunchedEffect(cinemaMode, scrollOffset > 48f) {
            if (cinemaMode && scrollOffset > 48f) {
                trailerMuted = true
            }
        }
        val logoMorphProgress by remember(heroLogoRestRect, headerLogoRect, heroHeight) {
            derivedStateOf {
                if (listState.firstVisibleItemIndex > 0) return@derivedStateOf 1f
                val heroRect = heroLogoRestRect
                val headerRect = headerLogoRect
                if (heroRect != null && headerRect != null) {
                    val distance = (heroRect.top - headerRect.top).coerceAtLeast(1f)
                    (scrollOffset / distance).coerceIn(0f, 1f)
                } else {
                    val threshold = with(density) { (heroHeight - 120.dp).toPx() }.coerceAtLeast(1f)
                    (scrollOffset / threshold).coerceIn(0f, 1f)
                }
            }
        }
        val headerProgress by remember(hasMorphableLogo, logoMorphProgress, heroHeight) {
            derivedStateOf {
                if (hasMorphableLogo) {
                    // Reveal the header backdrop right as the morphing logo docks into the top bar.
                    ((logoMorphProgress - 0.55f) / 0.45f).coerceIn(0f, 1f)
                } else {
                    val threshold = with(density) { (heroHeight - 120.dp).toPx() }.coerceAtLeast(1f)
                    if (listState.firstVisibleItemIndex > 0) {
                        1f
                    } else if (usesWideHero) {
                        // Wait until the wide hero's logo clears the top bar before revealing the
                        // floating header so the header never cuts across the hero logo with a dark bar.
                        val raw = (scrollOffset / threshold).coerceIn(0f, 1f)
                        ((raw - 0.55f) / 0.45f).coerceIn(0f, 1f)
                    } else {
                        (scrollOffset / threshold).coerceIn(0f, 1f)
                    }
                }
            }
        }

        // Whether the bare back button is on screen, as opposed to the floating header
        // that replaces it once scrolled. Read here because the action row's Up edge
        // targets it, and naming a control that is not composed throws when followed.
        val backButtonVisible = headerProgress <= 0.05f

        // Whether the page's furniture may fade out to leave the trailer uncovered.
        //
        // Only with the sound on. A muted trailer is decoration behind a synopsis, and
        // hiding the synopsis to show it better would be backwards; unmuting is the point
        // at which the viewer has said they are watching the trailer rather than reading
        // the page.
        //
        // Television only, and only while the hero is still what is on screen. Scrolled
        // down there is no trailer in view to uncover, and on a phone there is no idle
        // state worth the name - a finger is either on the screen or the page is not in
        // use.
        val trailerUncovered = isFocusDriven &&
            trailerPlaying &&
            !trailerMuted &&
            backButtonVisible

        var chromeVisible by remember { mutableStateOf(true) }

        // Restarted by every input, because interactionTick is a key rather than something
        // the body reads.
        LaunchedEffect(trailerUncovered, interactionTick) {
            if (!trailerUncovered) {
                // Covers re-muting, scrolling away and leaving the page: the furniture
                // comes straight back rather than staying hidden until something is
                // pressed.
                chromeVisible = true
                return@LaunchedEffect
            }
            chromeVisible = true
            delay(CHROME_IDLE_MS)
            chromeVisible = false
        }

        // Out slowly, in quickly. A slow fade out reads as the page settling; a slow fade
        // in reads as lag, because by then the viewer has already pressed something and is
        // waiting to see the result.
        val chromeAlpha by animateFloatAsState(
            targetValue = if (chromeVisible) 1f else 0f,
            animationSpec = tween(
                if (reduceMotion) 0 else if (chromeVisible) CHROME_FADE_IN_MS else CHROME_FADE_OUT_MS,
            ),
            label = "detailChromeFade",
        )

        // Hoisted because the action row has two homes: inside the wide hero, overlaid on
        // the artwork, and as a list item of its own on a phone.
        val onOpenInBrowser: (() -> Unit)? = state.webUrl?.let { url ->
            {
                if (!context.openInBrowser(url)) {
                    Toast.makeText(
                        context,
                        context.getString(R.string.source_open_site_failed),
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            }
        }

        // The extension's icon, which stands in for Netflix's "N". Looked up rather
        // than carried on the model: a source has no icon of its own, it belongs to the
        // extension that created it.
        val extensionIcon = remember(detail?.sourceId) {
            detail?.sourceId?.let { extensionForSource(it)?.icon }
        }

        val heroArtworkUrl = if (usesWideHero) detail?.heroImage else (detail?.posterUrl ?: detail?.heroImage)
        val dynamicTokens = rememberDynamicDetailTokens(
            imageUrl = heroArtworkUrl,
            baseTokens = MaterialTheme.wb,
        )

        WatchBoxDynamicThemeOverride(tokens = dynamicTokens) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.wb.colors.background),
        ) {
        when {
            state.isLoading && detail == null -> WbLoading()

            detail == null -> SourceErrorState(
                title = stringResource(R.string.error_generic),
                body = state.errorMessage,
                onRetry = viewModel::retry,
                verificationRequest = state.verificationRequest,
                modifier = Modifier.align(Alignment.Center),
            )

            else -> {
                val sectionBg = MaterialTheme.wb.colors.background

                // Hoisted ahead of the LazyColumn so the hero Play/Actions row knows whether
                // tabs exist and what item index they sit at when pressing Down on a remote.
                val hasVideos = detail.extras.videos.isNotEmpty()
                val hasLogoStudios = detail.studios.any { !it.logoUrl.isNullOrBlank() }
                val hasProviders = detail.extras.providers.isNotEmpty()
                val hasWideCredits = usesWideHero && (
                    resolveDetailDirectors(detail).isNotEmpty() ||
                        resolveDetailCast(detail).isNotEmpty()
                    )
                val hasReviews = !isFocusDriven && detail.extras.reviews.isNotEmpty()

                val showEpisodes = !detail.isMovie && detail.episodes.isNotEmpty()
                val showSimilar = state.suggestions.isNotEmpty() || hasVideos
                val showSoundtrack = state.soundtrack.isNotEmpty()
                val showDetails = hasLogoStudios || hasProviders || hasWideCredits || hasReviews

                val availableTabs = availableDetailTabs(
                    hasEpisodes = showEpisodes,
                    hasSimilar = showSimilar,
                    hasSoundtrack = showSoundtrack,
                    hasDetails = showDetails,
                )
                val effectiveTab = resolveEffectiveDetailTab(detailTab, availableTabs)

                val showShortReelsDownloadBar =
                    state.isShortReels && (detail.episodes.size > 1 || automaticDownload.total > 0)
                val detailTabsItemIndex = if (availableTabs.isNotEmpty() && effectiveTab != null) {
                    1 +
                        (if (!usesWideHero && detail.description.isNotBlank()) 1 else 0) +
                        (if (!usesWideHero) 2 else 0) +
                        (if (batchDownload.isVisible) 1 else 0) +
                        (if (showShortReelsDownloadBar) 1 else 0)
                } else {
                    -1
                }

                @OptIn(ExperimentalFoundationApi::class)
                val bringIntoViewSpec = if (isFocusDriven) {
                    TvStableBringIntoViewSpec
                } else {
                    LocalBringIntoViewSpec.current
                }
                @OptIn(ExperimentalFoundationApi::class)
                CompositionLocalProvider(LocalBringIntoViewSpec provides bringIntoViewSpec) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .background(sectionBg)
                        // Applied to the list rather than the screen: the back button
                        // is overlaid outside it, so a group spanning both traps focus
                        // on the button with no route into the content.
                        .tvInitialFocus()
                        // Returns the hero to view when focus is already on the topmost
                        // focusable item.
                        //
                        // The action buttons are that item: everything above them is
                        // artwork and text, and the two controls in the overlay are
                        // reachable only by being named, not by a spatial search. With
                        // nothing above to move to, Compose has no reason to scroll and
                        // the top of the page becomes unreachable. Handled here rather
                        // than by making the hero focusable, which would add a stop that
                        // does nothing when activated.
                        //
                        // Runs before focus search, so while the list is scrolled this
                        // takes Up. Once the hero is in view it declines, which is what
                        // lets Up out of the content and up to the back button.
                        .onPreviewKeyEvent { event ->
                            if (!isFocusDriven) return@onPreviewKeyEvent false
                            if (event.type != KeyEventType.KeyDown) {
                                return@onPreviewKeyEvent false
                            }
                            if (event.key != Key.DirectionUp) {
                                return@onPreviewKeyEvent false
                            }
                            // Only when already scrolled and nothing focusable is above,
                            // so normal upward movement between rows is untouched.
                            val alreadyAtTop = listState.firstVisibleItemIndex == 0 &&
                                listState.firstVisibleItemScrollOffset == 0
                            if (!atTopFocusable || alreadyAtTop) {
                                return@onPreviewKeyEvent false
                            }
                            scope.launch { listState.animateScrollToItem(0) }
                            true
                        }
                        .zIndex(1f),
                    contentPadding = PaddingValues(bottom = 32.dp + NavOverlayPadding),
                    verticalArrangement = Arrangement.spacedBy(0.dp),
                ) {
                    item(key = "hero") {
                        // Landscape screens get the Netflix-style hero: a full-bleed
                        // backdrop with the copy overlaid on the left. The phone keeps
                        // its stacked layout, which is the only thing that works when
                        // there is no width to place text beside the image.
                        if (usesWideHero) {
                            val trailerActive = listState.firstVisibleItemIndex == 0 &&
                                scrollOffset < with(density) { (heroHeight * 0.85f).toPx() }
                            NetflixDetailHero(
                                detail = detail,
                                extensionIcon = extensionIcon,
                                heroHeight = heroHeight,
                                contentPadding = contentPadding,
                                trailer = state.trailer,
                                trailerMuted = trailerMuted,
                                trailerActive = trailerActive,
                                cinemaMode = cinemaMode,
                                onExitCinemaMode = { trailerMuted = true },
                                onTrailerFirstFrame = { trailerPlaying = true },
                                onTrailerPlaybackError = { failedUrl ->
                                    trailerPlaying = false
                                    viewModel.onTrailerPlaybackError(failedUrl)
                                },
                                onStudioClick = onOpenStudio,
                                chromeAlpha = chromeAlpha,
                                hideLogoImage = hasMorphableLogo && heroLogoRestRect != null && headerLogoRect != null,
                                onLogoPositioned = { coords ->
                                    val root = rootCoords
                                    if (root != null && root.isAttached && coords.isAttached && listState.firstVisibleItemIndex == 0) {
                                        val liveRect = root.localBoundingBoxOf(coords, clipBounds = false)
                                        heroLogoRestRect = liveRect.translate(
                                            0f,
                                            listState.firstVisibleItemScrollOffset.toFloat(),
                                        )
                                    }
                                },
                                // Hosted by the hero rather than placed after it, now
                                // that the artwork takes the whole viewport: as a
                                // sibling below it the row would start one screen down,
                                // leaving Play off screen until the user scrolled for it.
                                actions = {
                                    DetailActions(
                                        state = state,
                                        isTablet = isTablet,
                                        compactButtons = true,
                                        onPlay = playEpisode,
                                        onToggleWatched = viewModel::toggleWatched,
                                        onToggleWatchlist = viewModel::toggleWatchlist,
                                        // Single-episode download control for films; batch episode picker
                                        // for multi-episode series right beside Play/Resume.
                                        downloadSlot = if (!detail.isMovie && detail.episodes.size > 1) {
                                            {
                                                BatchSeriesDownloadButton(
                                                    isRunning = batchDownload.isRunning,
                                                    onClick = { viewModel.requestBatchDownload() },
                                                    size = if (isTablet) 52.dp else 48.dp,
                                                )
                                            }
                                        } else {
                                            detail.singleEpisodeOrNull()?.let { ep ->
                                                {
                                                    EpisodeDownloadButton(
                                                        status = downloadStatus[ep.url],
                                                        onDownload = { requestEpisodeDownload(ep) },
                                                        onPause = { viewModel.pauseDownload(ep.url) },
                                                        onResume = { viewModel.resumeDownload(ep.url) },
                                                        onDelete = {
                                                            pendingDelete = DownloadDeleteTarget(
                                                                key = ep.url,
                                                                label = detail.title,
                                                                sizeBytes = downloadStatus[ep.url]
                                                                    ?.sizeBytes ?: 0L,
                                                                unfinished = downloadStatus[ep.url]
                                                                    ?.state != DownloadState.COMPLETED,
                                                            )
                                                        },
                                                        size = if (isTablet) 52.dp else 48.dp,
                                                    )
                                                }
                                            }
                                        },
                                        onOpenInBrowser = onOpenInBrowser,
                                        modifier = Modifier
                                            .focusRequester(actionsFocusRequester)
                                            .onFocusChanged {
                                                atTopFocusable = it.hasFocus
                                            }
                                            // Up reaches the back button, which a spatial
                                            // search will not find: it sits in a layer
                                            // stacked over the list rather than beside it.
                                            //
                                            // Only while that button is the one on screen.
                                            // Once scrolled the floating header takes its
                                            // place and refuses focus, and by then the
                                            // list's own Up handler is taking the key
                                            // anyway to bring the hero back.
                                            .then(
                                                if (isFocusDriven && backButtonVisible) {
                                                    Modifier.focusProperties {
                                                        up = backFocusRequester
                                                    }
                                                } else {
                                                    Modifier
                                                },
                                            )
                                            // Pressing Down from the Play/actions row lands directly
                                            // on the active detail tab (Episodes by default) instead of
                                            // letting spatial search skip past the thin tab strip into
                                            // the Season dropdown or episode cards below.
                                            .onPreviewKeyEvent { event ->
                                                if (!isFocusDriven || detailTabsItemIndex < 0 || batchDownload.isVisible) {
                                                    return@onPreviewKeyEvent false
                                                }
                                                if (event.type != KeyEventType.KeyDown || event.key != Key.DirectionDown) {
                                                    return@onPreviewKeyEvent false
                                                }
                                                val tabsHeaderClearancePx = with(density) { 80.dp.roundToPx() }
                                                scope.launch {
                                                    val focusedNow = runCatching {
                                                        detailTabsFocusRequester.requestFocus()
                                                    }.getOrDefault(false)
                                                    if (!focusedNow) {
                                                        listState.animateScrollToItem(
                                                            index = detailTabsItemIndex,
                                                            scrollOffset = -tabsHeaderClearancePx,
                                                        )
                                                        withFrameNanos { }
                                                        runCatching { detailTabsFocusRequester.requestFocus() }
                                                    }
                                                }
                                                true
                                            },
                                    )
                                },
                            )
                        } else {
                            val primaryDownloadEpisode = state.resumeTarget?.first ?: state.startTarget
                            DetailHero(
                                detail = detail,
                                heroHeight = heroHeight,
                                scrollOffset = scrollOffset,
                                isTablet = isTablet,
                                contentMaxWidth = contentMaxWidth,
                                artworkUrl = detail.portraitHeroImage,
                                trailer = state.trailer,
                                trailerMuted = trailerMuted,
                                cinemaMode = cinemaMode,
                                onExitCinemaMode = { trailerMuted = true },
                                onTrailerFirstFrame = { trailerPlaying = true },
                                onTrailerPlaybackError = { failedUrl ->
                                    trailerPlaying = false
                                    viewModel.onTrailerPlaybackError(failedUrl)
                                },
                                inWatchlist = state.inWatchlist,
                                onToggleWatchlist = viewModel::toggleWatchlist,
                                bottomContent = {
                                    DetailRatingsAndPlayRow(
                                        detail = detail,
                                        playLabel = stringResource(
                                            if (state.isResume) R.string.action_resume else R.string.action_play,
                                        ),
                                        enabled = state.startTarget != null,
                                        watched = state.history?.isFinished == true,
                                        onPlay = {
                                            val resume = state.resumeTarget
                                            if (resume != null) {
                                                playEpisode(resume.first, resume.second)
                                            } else {
                                                state.startTarget?.let { playEpisode(it, 0L) }
                                            }
                                        },
                                        onToggleWatched = viewModel::toggleWatched,
                                        downloadSlot = if (!detail.isMovie && detail.episodes.size > 1) {
                                            {
                                                BatchSeriesDownloadButton(
                                                    isRunning = batchDownload.isRunning,
                                                    onClick = { viewModel.requestBatchDownload() },
                                                    size = 40.dp,
                                                )
                                            }
                                        } else {
                                            primaryDownloadEpisode?.let { ep ->
                                                {
                                                    EpisodeDownloadButton(
                                                        status = downloadStatus[ep.url],
                                                        onDownload = { requestEpisodeDownload(ep) },
                                                        onPause = { viewModel.pauseDownload(ep.url) },
                                                        onResume = { viewModel.resumeDownload(ep.url) },
                                                        onDelete = {
                                                            pendingDelete = DownloadDeleteTarget(
                                                                key = ep.url,
                                                                label = if (detail.isMovie) detail.title else ep.displayName,
                                                                sizeBytes = downloadStatus[ep.url]?.sizeBytes ?: 0L,
                                                                unfinished = downloadStatus[ep.url]?.state != DownloadState.COMPLETED,
                                                            )
                                                        },
                                                        size = 40.dp,
                                                    )
                                                }
                                            }
                                        },
                                        modifier = Modifier.onFocusChanged { atTopFocusable = it.hasFocus },
                                    )
                                },
                                hideLogoImage = hasMorphableLogo && heroLogoRestRect != null && headerLogoRect != null,
                                onLogoPositioned = { coords ->
                                    val root = rootCoords
                                    if (root != null && root.isAttached && coords.isAttached && listState.firstVisibleItemIndex == 0) {
                                        val liveRect = root.localBoundingBoxOf(coords, clipBounds = false)
                                        heroLogoRestRect = liveRect.translate(
                                            0f,
                                            listState.firstVisibleItemScrollOffset.toFloat(),
                                        )
                                    }
                                },
                            )
                        }
                    }

                    // Phone layout: Storyline -> Directed by -> Cast -> Tabs (Episodes / You May Also Like / Details).
                    if (!usesWideHero && detail.description.isNotBlank()) item(key = "storyline") {
                        DetailStorylineSection(
                            description = detail.description,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = contentPadding)
                                .padding(top = 12.dp, bottom = 18.dp),
                        )
                    }

                    if (!usesWideHero) item(key = "credits") {
                        DetailCreditsSection(
                            detail = detail,
                            onPersonClick = onOpenPerson,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = contentPadding)
                                .padding(bottom = 18.dp),
                        )
                    }

                    if (!usesWideHero) item(key = "cast") {
                        DetailCastGridSection(
                            detail = detail,
                            onPersonClick = onOpenPerson,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = contentPadding)
                                .padding(bottom = 18.dp),
                        )
                    }

                    if (batchDownload.isVisible) {
                        item(key = "batch-download-progress") {
                            BatchDownloadProgressBar(
                                state = batchDownload,
                                onStop = viewModel::cancelBatchDownload,
                                onDismiss = viewModel::dismissBatchDownloadStatus,
                                modifier = Modifier.padding(horizontal = contentPadding),
                            )
                        }
                    }

                    if (showShortReelsDownloadBar) {
                        item(key = "short-reels-download-all") {
                            ShortReelsDownloadBar(
                                episodeCount = detail.episodes.size,
                                state = automaticDownload,
                                onDownloadAll = {
                                    requestDownloadNotification()
                                    viewModel.requestSeriesDownload()
                                },
                                onStopAdding = viewModel::cancelAutomaticDownloads,
                                modifier = Modifier.padding(horizontal = contentPadding),
                            )
                        }
                    }

                    if (availableTabs.isNotEmpty() && effectiveTab != null) {
                        item(key = "detail-tabs") {
                            DetailTabRow(
                                selected = effectiveTab,
                                tabs = availableTabs,
                                onSelect = { detailTab = it },
                                horizontalPadding = contentPadding,
                                selectedTabFocusRequester = detailTabsFocusRequester,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(sectionBg)
                                    .padding(bottom = 14.dp)
                                    // Pressing Up from any detail tab smoothly returns focus
                                    // to the Play button row in the hero and scrolls back to top.
                                    .onPreviewKeyEvent { event ->
                                        if (!isFocusDriven || !usesWideHero || batchDownload.isVisible) {
                                            return@onPreviewKeyEvent false
                                        }
                                        if (event.type != KeyEventType.KeyDown || event.key != Key.DirectionUp) {
                                            return@onPreviewKeyEvent false
                                        }
                                        scope.launch {
                                            if (listState.firstVisibleItemIndex > 0 ||
                                                listState.firstVisibleItemScrollOffset > 0
                                            ) {
                                                listState.animateScrollToItem(0)
                                                withFrameNanos { }
                                            }
                                            runCatching { actionsFocusRequester.requestFocus() }
                                        }
                                        true
                                    },
                            )
                        }
                    }

                    when (effectiveTab) {
                        DetailTab.EPISODES -> if (showEpisodes) {
                            item(key = "episodes") {
                                EpisodeList(
                                    episodes = detail.episodes,
                                    numberedOnly = state.isShortReels,
                                    watchedUrls = state.watchedEpisodeUrls,
                                    currentUrl = state.history?.episodeUrl,
                                    isLoading = false,
                                    horizontalPadding = contentPadding,
                                    onPlay = { playEpisode(it, 0L) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(sectionBg)
                                        .padding(bottom = 20.dp),
                                    downloadStatus = downloadStatus,
                                    onDownload = ::requestEpisodeDownload,
                                    onPauseDownload = { viewModel.pauseDownload(it.url) },
                                    onResumeDownload = { viewModel.resumeDownload(it.url) },
                                    onDeleteDownload = { episode ->
                                        pendingDelete = DownloadDeleteTarget(
                                            key = episode.url,
                                            label = episode.displayName,
                                            sizeBytes = downloadStatus[episode.url]
                                                ?.sizeBytes
                                                ?: 0L,
                                            unfinished = downloadStatus[episode.url]
                                                ?.state != DownloadState.COMPLETED,
                                        )
                                    },
                                )
                            }
                        }

                        DetailTab.SIMILAR -> {
                            if (hasVideos) {
                                item(key = "videos") {
                                    VideoRail(
                                        videos = detail.extras.videos,
                                        onOpen = { video ->
                                            if (!context.openYouTube(video.watchUrl)) {
                                                Toast.makeText(
                                                    context,
                                                    context.getString(
                                                        R.string.source_open_site_failed,
                                                    ),
                                                    Toast.LENGTH_SHORT,
                                                ).show()
                                            }
                                        },
                                        horizontalPadding = contentPadding,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(sectionBg)
                                            .padding(bottom = 20.dp),
                                    )
                                }
                            }
                            if (state.suggestions.isNotEmpty()) {
                                item(key = "suggestions") {
                                    WbShelfSection(
                                        title = stringResource(R.string.detail_you_may_like),
                                        items = state.suggestions,
                                        key = { it.key },
                                        horizontalPadding = contentPadding,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(sectionBg)
                                            .padding(bottom = 20.dp),
                                    ) { card ->
                                        WbPosterCard(
                                            card = card,
                                            subtitle = card.year,
                                            sharedElementKey = "poster-${card.key}",
                                            onClick = { onOpenAnime(card) },
                                        )
                                    }
                                }
                            }
                        }

                        DetailTab.SOUNDTRACK -> if (showSoundtrack) {
                            item(key = "soundtrack-tab") {
                                DetailSoundtrackSection(
                                    tracks = state.soundtrack,
                                    previewPlayer = soundtrackPlayer,
                                    isTablet = isTablet,
                                    horizontalPadding = contentPadding,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(sectionBg)
                                        .padding(bottom = 20.dp),
                                )
                            }
                        }

                        DetailTab.DETAILS -> {
                            if (hasLogoStudios) {
                                item(key = "studios-tab") {
                                    MobileStudioCredits(
                                        studios = detail.studios,
                                        onStudioClick = onOpenStudio,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(sectionBg)
                                            .padding(horizontal = contentPadding)
                                            .padding(bottom = 20.dp),
                                    )
                                }
                            }
                            if (hasProviders) {
                                item(key = "providers-tab") {
                                    ProviderSection(
                                        extras = detail.extras,
                                        isTablet = isTablet,
                                        horizontalPadding = contentPadding,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(sectionBg)
                                            .padding(bottom = 20.dp),
                                    )
                                }
                            }
                            if (usesWideHero) {
                                item(key = "wide-credits-tab") {
                                    DetailCreditsSection(
                                        detail = detail,
                                        onPersonClick = onOpenPerson,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(sectionBg)
                                            .padding(horizontal = contentPadding)
                                            .padding(bottom = 18.dp),
                                    )
                                }
                                item(key = "wide-cast-tab") {
                                    DetailCastGridSection(
                                        detail = detail,
                                        onPersonClick = onOpenPerson,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(sectionBg)
                                            .padding(horizontal = contentPadding)
                                            .padding(bottom = 18.dp),
                                    )
                                }
                            }
                            if (hasReviews) {
                                item(key = "reviews") {
                                    ReviewSection(
                                        reviews = detail.extras.reviews,
                                        isTablet = isTablet,
                                        horizontalPadding = contentPadding,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(sectionBg)
                                            .padding(bottom = 20.dp),
                                    )
                                }
                            }
                        }

                        null -> Unit
                    }
                }
                }

                // Both overlay controls are conditional, and both are named as the target
                // of an explicit focus edge. A redirect to a requester attached to nothing
                // throws when it is followed, so every edge is gated on the same value
                // that decides whether its target exists at all.
                val muteButtonVisible = state.trailerMuteButton &&
                    trailerPlaying &&
                    backButtonVisible

                // The overlay across the top. Full-screen, so its controls sit *above*
                // every row in the list geometrically rather than beside them.
                //
                // The refusal of focus that used to sit here, on the container, is now on
                // the floating header alone. It cannot be applied to the whole overlay: a
                // parent's canFocus overwrites its children's, so a blanket refusal here
                // silently defeated the back button's own opt-in - which left the button
                // unfocusable, the action row's Up pointing at something that could not
                // take focus, and the remote unable to leave the play button at all.
                //
                // What the refusal was for is now done by the explicit edges below: every
                // control up here names the action row as its Down, so focus can always
                // get back into the content and the "stuck on Back" trap stays closed.
                Box(modifier = Modifier.fillMaxSize().zIndex(2f)) {
                    // Always-present invisible anchor measuring the exact header logo slot from
                    // frame 1 so the morph begins smoothly on the very first pixel of scroll.
                    if (hasMorphableLogo) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxWidth()
                                .statusBarsPadding()
                                .padding(
                                    start = 14.dp + WbOverlayButtonSize + 12.dp,
                                    end = 14.dp + WbOverlayButtonSize + 12.dp,
                                    top = 8.dp + (WbOverlayButtonSize - 38.dp) / 2,
                                )
                                .height(38.dp)
                                .onGloballyPositioned { coords ->
                                    val root = rootCoords
                                    if (root != null && root.isAttached && coords.isAttached) {
                                        headerLogoRect = root.localBoundingBoxOf(coords, clipBounds = false)
                                    }
                                },
                        )
                    }

                    DetailFloatingHeader(
                        detail = detail,
                        progress = headerProgress,
                        inWatchlist = state.inWatchlist,
                        onBack = onBack,
                        onToggleWatchlist = viewModel::toggleWatchlist,
                        hideLogoImage = hasMorphableLogo && headerLogoRect != null &&
                            (heroLogoRestRect != null || logoMorphProgress >= 1f),
                        // Still refused focus, and this is the part that always needed to
                        // be: it appears only once scrolled, and both of its controls are
                        // duplicated - Back by the hardware key, the watchlist by the
                        // action row - so neither is worth a stop on the way through.
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .then(
                                if (isFocusDriven) {
                                    Modifier.focusProperties { canFocus = false }
                                } else {
                                    Modifier
                                },
                            ),
                    )

                    // Single shared morphing title logo that rides smoothly from the hero into the
                    // floating header without duplicating or reloading the artwork.
                    val targetHeaderRect = headerLogoRect
                    val startHeroRect = heroLogoRestRect
                    if (detail.logoUrl != null && targetHeaderRect != null &&
                        (startHeroRect != null || logoMorphProgress >= 1f)
                    ) {
                        val effectiveStart = startHeroRect ?: targetHeaderRect
                        val easedT = FastOutSlowInEasing.transform(logoMorphProgress)
                        val currentLeft = lerp(effectiveStart.left, targetHeaderRect.left, easedT)
                        val currentTop = lerp(effectiveStart.top, targetHeaderRect.top, logoMorphProgress)
                        val currentWidthPx = lerp(effectiveStart.width, targetHeaderRect.width, easedT)
                        val currentHeightPx = lerp(effectiveStart.height, targetHeaderRect.height, easedT)
                        val logoAlpha = lerp(chromeAlpha, 1f, logoMorphProgress)
                        val horizontalBias = if (usesWideHero) lerp(-1f, 0f, easedT) else 0f

                        with(density) {
                            WbAsyncImage(
                                url = detail.logoUrl,
                                contentDescription = detail.title,
                                contentScale = ContentScale.Fit,
                                alignment = BiasAlignment(horizontalBias = horizontalBias, verticalBias = 0f),
                                transparentPlaceholder = true,
                                modifier = Modifier
                                    .offset {
                                        IntOffset(currentLeft.roundToInt(), currentTop.roundToInt())
                                    }
                                    .size(
                                        width = currentWidthPx.toDp(),
                                        height = currentHeightPx.toDp(),
                                    )
                                    .alpha(logoAlpha),
                            )
                        }
                    }

                    if (backButtonVisible) {
                        val topBarAlpha = if (cinemaMode) 1f else chromeAlpha
                        WbBackButton(
                            onClick = {
                                if (cinemaMode) {
                                    trailerMuted = true
                                } else {
                                    onBack()
                                }
                            },
                            frameless = true,
                            tint = Color.White,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .statusBarsPadding()
                                .padding(start = 10.dp, top = 6.dp)
                                .alpha(topBarAlpha)
                                .then(
                                    if (isFocusDriven) {
                                        Modifier
                                            .focusRequester(backFocusRequester)
                                            .focusProperties {
                                                down = actionsFocusRequester
                                                if (muteButtonVisible) {
                                                    right = muteFocusRequester
                                                }
                                                left = FocusRequester.Cancel
                                                up = FocusRequester.Cancel
                                            }
                                    } else {
                                        Modifier
                                    },
                                ),
                        )

                        if (!isFocusDriven) {
                            Row(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .statusBarsPadding()
                                    .padding(end = 10.dp, top = 6.dp)
                                    .alpha(topBarAlpha),
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (muteButtonVisible) {
                                    TrailerMuteButton(
                                        muted = trailerMuted,
                                        onToggle = { trailerMuted = !trailerMuted },
                                        background = Color.Black.copy(alpha = 0.52f),
                                    )
                                }
                                onOpenInBrowser?.let { openSite ->
                                    WbGlassIconButton(
                                        icon = Icons.AutoMirrored.Rounded.OpenInNew,
                                        contentDescription = stringResource(R.string.source_open_webview),
                                        tint = Color.White,
                                        frameless = true,
                                        onClick = openSite,
                                    )
                                }
                            }
                        }
                    }

                    // The mute toggle on focus-driven TV: the back button's row, at the opposite end of it.
                    //
                    // A sibling of the back button now that the refusal of focus sits on
                    // the floating header rather than on this container - it needed its own
                    // layer only to escape that blanket.
                    //
                    // Shown on the same terms as the back button, and only once the setting
                    // is on and a frame has actually played.
                    if (muteButtonVisible && isFocusDriven) {
                        TrailerMuteButton(
                            muted = trailerMuted,
                            onToggle = { trailerMuted = !trailerMuted },
                            background = Color.Black.copy(alpha = 0.52f),
                            // Same top inset as the back button so the two sit level, and
                            // the mirror of its start inset at the other edge.
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .statusBarsPadding()
                                .padding(end = 12.dp, top = 8.dp)
                                .alpha(chromeAlpha)
                                .focusRequester(muteFocusRequester)
                                .focusProperties {
                                    // Named rather than left to a spatial
                                    // search, which cannot cross from this
                                    // layer into the list below it.
                                    down = actionsFocusRequester
                                    left = backFocusRequester
                                    right = FocusRequester.Cancel
                                    up = FocusRequester.Cancel
                                },
                        )
                    }
                }
            }
        }
        }
        }

        // Outside the `when`, so it survives the screen going from loaded to reloading -
        // resolving streams is a network call, and a transient reload must not close a
        // prompt the user is reading.
        // Keyed by episode URL rather than the registry's composite key, because that is what
        // the row had in hand; the view model composes the full key itself.
        DownloadDeleteDialog(
            target = pendingDelete,
            onConfirm = {
                pendingDelete?.let { viewModel.deleteDownload(it.key) }
                pendingDelete = null
            },
            onDismiss = { pendingDelete = null },
        )

        DownloadQualityDialog(
            state = downloadPicker,
            downloadStatus = downloadStatus,
            onToggleBatchEpisode = viewModel::toggleBatchEpisode,
            onSetBatchSelection = viewModel::setBatchEpisodeSelection,
            onProceedBatchSelection = {
                requestDownloadNotification()
                viewModel.proceedBatchSelection()
            },
            onPick = { stream ->
                requestDownloadNotification()
                viewModel.confirmDownload(stream)
            },
            onPickSubtitle = viewModel::confirmDownloadWithSubtitle,
            onSkipSubtitle = viewModel::confirmDownloadWithoutSubtitle,
            onToggleWatchlist = viewModel::setDownloadWatchlist,
            onVerifyServer = { verification ->
                pendingDownloadVerifyServer = verification.server
                openDownloadWebView(verification.request)
            },
            onVerifyFailed = { request ->
                pendingDownloadVerifyServer = null
                openDownloadWebView(request)
            },
            onDismiss = viewModel::dismissDownloadPicker,
        )
    }
}

/**
 * The action row, wired to the screen's state.
 *
 * Extracted because the row has two homes and the wiring is the bulk of it: the wide
 * hero draws it over the artwork, a phone places it in the list below the hero.
 */
@Composable
private fun DetailActions(
    state: DetailUiState,
    isTablet: Boolean,
    compactButtons: Boolean,
    onPlay: (episode: EpisodeEntry, resumeMs: Long) -> Unit,
    onToggleWatched: () -> Unit,
    onToggleWatchlist: () -> Unit,
    onOpenInBrowser: (() -> Unit)?,
    modifier: Modifier = Modifier,
    /** Download control for a film, which has no episode list to carry one. */
    downloadSlot: (@Composable () -> Unit)? = null,
) {
    DetailActionButtons(
        playLabel = stringResource(
            if (state.isResume) R.string.action_resume else R.string.action_play,
        ),
        enabled = state.startTarget != null,
        watched = state.history?.isFinished == true,
        inWatchlist = state.inWatchlist,
        isTablet = isTablet,
        onPlay = {
            val resume = state.resumeTarget
            if (resume != null) {
                onPlay(resume.first, resume.second)
            } else {
                state.startTarget?.let { onPlay(it, 0L) }
            }
        },
        onToggleWatched = onToggleWatched,
        onToggleWatchlist = onToggleWatchlist,
        onOpenInBrowser = onOpenInBrowser,
        compactButtons = compactButtons,
        modifier = modifier,
        downloadSlot = downloadSlot,
    )
}

/**
 * How long the page waits, after the last input, before uncovering an unmuted trailer.
 *
 * Long enough to read the summary that is about to disappear, short enough that someone
 * who unmuted deliberately is not left waiting for the page to get out of the way.
 */
private const val CHROME_IDLE_MS = 3_000L

/** Slow enough to read as the page settling rather than as a cut. */
private const val CHROME_FADE_OUT_MS = 600

/**
 * Quicker than the fade out.
 *
 * By the time this runs the viewer has already pressed something, so anything slower
 * reads as the remote lagging rather than as an animation.
 */
private const val CHROME_FADE_IN_MS = 180

/**
 * The one episode a film is made of, or null for a series.
 *
 * A film is not a special kind of title in this ecosystem - `getEpisodeList` simply returns a
 * single entry, which is where `isMovie` comes from. The detail page hides the episode list for
 * one, so this is how the action row reaches the thing to download.
 */
private fun AnimeDetail.singleEpisodeOrNull(): EpisodeEntry? =
    episodes.singleOrNull().takeIf { isMovie }
