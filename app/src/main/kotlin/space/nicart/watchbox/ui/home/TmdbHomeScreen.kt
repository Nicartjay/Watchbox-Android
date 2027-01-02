package space.nicart.watchbox.ui.home

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import space.nicart.watchbox.R
import space.nicart.watchbox.core.ui.LocalLayoutMetrics
import space.nicart.watchbox.core.ui.LocalPosterScale
import space.nicart.watchbox.core.ui.LocalReduceMotion
import space.nicart.watchbox.core.ui.TvStableBringIntoViewSpec
import space.nicart.watchbox.core.ui.WbTokens
import space.nicart.watchbox.core.ui.adaptiveFocus
import space.nicart.watchbox.core.ui.adaptiveTextFocus
import space.nicart.watchbox.core.ui.cinemaPressScale
import space.nicart.watchbox.core.ui.rememberFocusInteraction
import space.nicart.watchbox.core.ui.tvInitialFocus
import space.nicart.watchbox.core.ui.tvParallaxContent
import space.nicart.watchbox.core.ui.wb
import space.nicart.watchbox.core.ui.wbType
import space.nicart.watchbox.data.local.WatchHistoryEntry
import space.nicart.watchbox.data.local.WatchlistEntry
import space.nicart.watchbox.data.remote.SA_DEFAULT_BRANDS
import space.nicart.watchbox.data.remote.TMDB_NETWORKS
import space.nicart.watchbox.data.remote.TMDB_POPULAR_GENRES
import space.nicart.watchbox.data.remote.TMDB_WATCH_PROVIDERS
import space.nicart.watchbox.data.remote.TmdbGenreTile
import space.nicart.watchbox.data.remote.TmdbMarkLogo
import space.nicart.watchbox.data.remote.tmdbCountryOption
import space.nicart.watchbox.domain.AnimeCard
import space.nicart.watchbox.ui.components.NavOverlayPadding
import space.nicart.watchbox.ui.components.PosterMetrics
import space.nicart.watchbox.ui.components.WbAsyncImage
import space.nicart.watchbox.ui.components.WbContinueCard
import space.nicart.watchbox.ui.components.WbEmptyState
import space.nicart.watchbox.ui.components.WbPillButton
import space.nicart.watchbox.ui.components.WbPosterCard
import space.nicart.watchbox.ui.components.WbSkeletonRow
import space.nicart.watchbox.ui.components.sectionHorizontalPadding
import space.nicart.watchbox.ui.navigation.WbNavBarScrollState
import space.nicart.watchbox.ui.startup.StartupLoadState
import java.util.Calendar
import java.util.Locale

/**
 * WatchBox Desktop-inspired TMDB Exclusive Home screen, activated when the Rentaro extension is
 * installed and `TMDB Exclusive Home` is enabled in Appearance Settings.
 *
 * Mirrors WatchBox Desktop (`home.rs`):
 * - Spotlight hero carousel
 * - Continue Watching
 * - TOP 10 on WatchBox (#1 featured wide card + #2..#10 ranked posters)
 * - Current & upcoming TV shows (16:9 landscape logo cards with `On air` badge)
 * - Recently Released (16:9 landscape logo cards with `New` badge)
 * - Anime this season (TMDB seasonal Japanese animation)
 * - Only on <Streaming Service> (logo tiles + dynamic landscape rail)
 * - Series from <TV Network> (logo tiles + dynamic landscape rail)
 * - Top rated movies (16:9 landscape logo cards)
 * - Popular Genres (25 colour-washed backdrop tiles opening a live TMDB genre sheet)
 * - My List
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TmdbHomeScreen(
    viewModel: TmdbHomeViewModel,
    onOpenAnime: (AnimeCard) -> Unit,
    onPlayAnime: (AnimeCard) -> Unit = onOpenAnime,
    onResume: (WatchHistoryEntry) -> Unit,
    onOpenSaved: (WatchlistEntry) -> Unit,
    onInstallExtensions: () -> Unit,
    onOpenCountryTrending: (countryCode: String) -> Unit = {},
    navScrollState: WbNavBarScrollState,
    modifier: Modifier = Modifier,
    onOpenSearch: (() -> Unit)? = null,
    extensionUpdateCount: Int = 0,
    showTopBar: Boolean = true,
    onStartupStateChanged: ((StartupLoadState) -> Unit)? = null,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val personal by viewModel.personal.collectAsStateWithLifecycle()
    val startupState by viewModel.startupState.collectAsStateWithLifecycle()
    LaunchedEffect(startupState) {
        onStartupStateChanged?.invoke(startupState)
    }
    val listState = rememberLazyListState()
    val metrics = LocalLayoutMetrics.current
    val currentYear = remember { Calendar.getInstance().get(Calendar.YEAR).toString() }

    val isScrolledPastHero by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 220
        }
    }

    val nestedScroll = remember(navScrollState) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                navScrollState.onScroll(available.y)
                return Offset.Zero
            }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.wb.colors.background),
    ) {
        val sectionPadding = sectionHorizontalPadding(maxWidth)
        val viewportHeight = maxHeight
        val isWide = maxWidth >= 600.dp || metrics.isTv
        val useTvFullscreenHero = metrics.isTv || maxWidth >= 840.dp
        val posterScale = LocalPosterScale.current
        val posterWidth = (PosterMetrics.Width * posterScale).coerceIn(104.dp, 210.dp)
        val wideCardWidth = ((if (isWide) 280f else 232f) * posterScale).dp.coerceIn(196.dp, 360.dp)
        val genreCardWidth = ((if (isWide) 220f else 172f) * posterScale).dp.coerceIn(148.dp, 280.dp)

        val isHeroVisible by remember {
            derivedStateOf { listState.firstVisibleItemIndex == 0 }
        }
        val heroCarouselState = rememberHeroCarouselState(
            itemCount = state.spotlight.size,
            isVisible = isHeroVisible && !useTvFullscreenHero,
        )

        val reduceMotion = LocalReduceMotion.current

        // Full-screen TV/tablet hero state (mirrors non-TMDB TvHomeScreen hero design & scroll fade).
        var tvHeroIndex by rememberSaveable { mutableIntStateOf(0) }
        val tvHeroDwell = remember { Animatable(0f) }
        var trackedTvHeroIndex by remember { mutableIntStateOf(tvHeroIndex) }
        var tvHeroInteraction by remember { mutableIntStateOf(0) }
        var tvHeroFocused by remember { mutableStateOf(false) }
        // Claim initial focus on the hero Play CTA at most ONCE per visit so recomposing
        // the hero after scrolling down never yanks focus back up to the top.
        var heroInitialFocusClaimed by rememberSaveable { mutableStateOf(false) }

        val spotlightCount = state.spotlight.size
        val safeTvHeroIndex = if (spotlightCount > 0) tvHeroIndex.coerceIn(0, spotlightCount - 1) else 0
        LaunchedEffect(spotlightCount) {
            if (spotlightCount > 0 && tvHeroIndex >= spotlightCount) {
                tvHeroIndex = 0
                trackedTvHeroIndex = 0
                tvHeroDwell.snapTo(0f)
            }
        }
        LaunchedEffect(useTvFullscreenHero, spotlightCount, isHeroVisible, tvHeroInteraction, reduceMotion) {
            if (!useTvFullscreenHero || spotlightCount <= 1) {
                tvHeroDwell.snapTo(0f)
                return@LaunchedEffect
            }
            if (tvHeroIndex != trackedTvHeroIndex) {
                trackedTvHeroIndex = tvHeroIndex
                tvHeroDwell.snapTo(0f)
            }
            if (!isHeroVisible) return@LaunchedEffect

            while (true) {
                val remainingMs = remainingHeroDwellMs(tvHeroDwell.value, totalMs = TV_HERO_ROTATE_MS)
                if (reduceMotion) {
                    delay(remainingMs)
                } else {
                    tvHeroDwell.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(
                            durationMillis = remainingMs.toInt(),
                            easing = LinearEasing,
                        ),
                    )
                }
                val next = (tvHeroIndex + 1) % spotlightCount
                trackedTvHeroIndex = next
                tvHeroDwell.snapTo(0f)
                tvHeroIndex = next
            }
        }
        // One-shot scroll back to top ONLY when focus re-enters the hero (never fighting
        // LazyColumn as focus moves Down out of the hero).
        LaunchedEffect(useTvFullscreenHero, tvHeroFocused) {
            if (!useTvFullscreenHero || !tvHeroFocused) return@LaunchedEffect
            heroInitialFocusClaimed = true
            if (listState.firstVisibleItemIndex != 0 || listState.firstVisibleItemScrollOffset != 0) {
                listState.animateScrollToItem(0)
            }
        }

        val heroScrollProgress by remember {
            derivedStateOf {
                val first = listState.layoutInfo.visibleItemsInfo.firstOrNull()
                when {
                    first == null -> 0f
                    listState.firstVisibleItemIndex > 0 -> 1f
                    else -> {
                        val heroHeightPx = first.size.toFloat().coerceAtLeast(1f)
                        val startPx = heroHeightPx * TV_HERO_FADE_START_FRACTION
                        val endPx = (heroHeightPx * TV_HERO_FADE_END_FRACTION).coerceAtLeast(startPx + 1f)
                        val linear = ((listState.firstVisibleItemScrollOffset - startPx) / (endPx - startPx))
                            .coerceIn(0f, 1f)
                        linear * linear * (3f - 2f * linear)
                    }
                }
            }
        }

        val currentTvHero = state.spotlight.getOrNull(safeTvHeroIndex)
        if (useTvFullscreenHero && heroScrollProgress < 1f && currentTvHero != null) {
            TmdbTvHeroBackdrop(
                card = currentTvHero,
                fade = heroScrollProgress,
            )
        }

        val haptic = LocalHapticFeedback.current
        val pullToRefreshState = rememberPullToRefreshState()
        var thresholdHapticFired by remember { mutableStateOf(false) }

        LaunchedEffect(pullToRefreshState.distanceFraction, state.isRefreshing) {
            val pastThreshold = pullToRefreshState.distanceFraction >= 1f
            if (pastThreshold && !state.isRefreshing && !thresholdHapticFired) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                thresholdHapticFired = true
            } else if (!pastThreshold) {
                thresholdHapticFired = false
            }
        }

        val homeColumn: @Composable () -> Unit = {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (metrics.isFocusDriven) {
                            Modifier
                        } else {
                            Modifier
                                .nestedScroll(nestedScroll)
                                .graphicsLayer {
                                    if (!reduceMotion) {
                                        translationY = pullToRefreshState.distanceFraction
                                            .coerceIn(0f, 1.35f) * 28.dp.toPx()
                                    }
                                }
                        },
                    ),
                contentPadding = PaddingValues(bottom = 28.dp + NavOverlayPadding),
                verticalArrangement = Arrangement.spacedBy(26.dp),
            ) {
                // 1. Spotlight Hero Carousel
                item(key = "tmdb-hero") {
                    if (useTvFullscreenHero) {
                        TmdbTvFullscreenHero(
                            card = currentTvHero,
                            isLoading = state.isLoading && state.spotlight.isEmpty(),
                            heroHeight = viewportHeight,
                            startPadding = sectionPadding,
                            endPadding = 48.dp,
                            heroCount = state.spotlight.size,
                            heroIndex = safeTvHeroIndex,
                            heroProgress = { tvHeroDwell.value },
                            claimInitialFocus = !heroInitialFocusClaimed,
                            onSelectSlide = { index ->
                                tvHeroIndex = index
                                tvHeroInteraction++
                            },
                            onPlay = { currentTvHero?.let(onPlayAnime) },
                            onDetails = { currentTvHero?.let(onOpenAnime) },
                            onFocusChanged = { focused ->
                                tvHeroFocused = focused
                                if (focused) heroInitialFocusClaimed = true
                            },
                            onInteraction = { tvHeroInteraction++ },
                        )
                    } else {
                        when {
                            state.isLoading -> HomeHeroSkeleton(viewportHeight = viewportHeight)
                            state.spotlight.isNotEmpty() -> HomeHeroSection(
                                items = state.spotlight,
                                onOpen = onPlayAnime,
                                onMoreInfo = onOpenAnime,
                                viewportHeight = viewportHeight,
                                carouselState = heroCarouselState,
                            )
                        }
                    }
                }

                // Error fallback if TMDB couldn't be reached at all
                if (!state.isLoading && !state.hasContent && state.errorMessage != null) {
                    item(key = "tmdb-error") {
                        WbEmptyState(
                            title = stringResource(R.string.error_generic),
                            body = state.errorMessage!!,
                            actionLabel = stringResource(R.string.action_retry),
                            onAction = { viewModel.load(refresh = true) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = sectionPadding, vertical = 32.dp),
                        )
                    }
                }

                // 2. Continue Watching
                if (personal.continueWatching.isNotEmpty()) {
                    item(key = "tmdb-continue") {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            TmdbSectionHeader(
                                title = stringResource(R.string.section_continue_watching),
                                subtitle = stringResource(R.string.tmdb_home_continue_sub),
                                horizontalPadding = sectionPadding,
                            )
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = sectionPadding),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(personal.continueWatching, key = { it.key }) { entry ->
                                    WbContinueCard(
                                        entry = entry,
                                        onClick = { onResume(entry) },
                                        onLongClick = { viewModel.removeFromHistory(entry.key) },
                                    )
                                }
                            }
                        }
                    }
                }

                // 3. TOP 10 on WatchBox (#1 featured wide card + #2..#10 ranked posters)
                item(key = "tmdb-top10") {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        TmdbSectionHeader(
                            title = stringResource(R.string.tmdb_home_top10_title),
                            subtitle = stringResource(R.string.tmdb_home_top10_sub),
                            horizontalPadding = sectionPadding,
                        )
                        if (state.isLoading && state.top10.isEmpty()) {
                            WbSkeletonRow(horizontalPadding = sectionPadding)
                        } else if (state.top10.isNotEmpty()) {
                            TmdbTopTenRail(
                                items = state.top10,
                                cardLogos = state.cardLogos,
                                posterWidth = posterWidth,
                                horizontalPadding = sectionPadding,
                                onOpen = onOpenAnime,
                                onPlay = onPlayAnime,
                                onRequestLogo = viewModel::requestCardLogo,
                            )
                        }
                    }
                }

                // 3b. Current Country Weekly Trending + "All countries >" link (portrait posters)
                item(key = "tmdb-country-trending") {
                    val country = remember(state.countryCode) { tmdbCountryOption(state.countryCode) }
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        TmdbSectionHeader(
                            title = stringResource(R.string.tmdb_home_country_trending),
                            accentWord = "${country.flag} ${country.name}",
                            subtitle = stringResource(R.string.tmdb_home_country_trending_sub),
                            horizontalPadding = sectionPadding,
                            actionLabel = stringResource(R.string.tmdb_home_all_countries),
                            onAction = { onOpenCountryTrending(state.countryCode) },
                        )
                        TmdbPortraitCardsContent(
                            items = state.countryTrending,
                            isLoading = state.isLoading && state.countryTrending.isEmpty(),
                            posterWidth = posterWidth,
                            horizontalPadding = sectionPadding,
                            badgeFor = { _, index -> "#${index + 1}" },
                            onOpen = onOpenAnime,
                        )
                    }
                }

                // 4. Current & upcoming TV shows (portrait posters)
                item(key = "tmdb-on-air") {
                    val onAirLabel = stringResource(R.string.tmdb_home_on_air_badge)
                    TmdbPortraitRowSection(
                        title = stringResource(R.string.tmdb_home_on_air_title),
                        subtitle = stringResource(R.string.tmdb_home_on_air_sub),
                        items = state.onAir,
                        isLoading = state.isLoading && state.onAir.isEmpty(),
                        posterWidth = posterWidth,
                        horizontalPadding = sectionPadding,
                        badgeFor = { _, _ -> onAirLabel },
                        onOpen = onOpenAnime,
                    )
                }

                // 5. Recently Released (portrait posters)
                item(key = "tmdb-latest") {
                    val newLabel = stringResource(R.string.tmdb_home_new_badge)
                    TmdbPortraitRowSection(
                        title = stringResource(R.string.tmdb_home_latest_title),
                        subtitle = stringResource(R.string.tmdb_home_latest_sub),
                        items = state.latest,
                        isLoading = state.isLoading && state.latest.isEmpty(),
                        posterWidth = posterWidth,
                        horizontalPadding = sectionPadding,
                        badgeFor = { card, _ -> if (card.year == currentYear) newLabel else null },
                        onOpen = onOpenAnime,
                    )
                }

                // 6. Anime this season (same AniList/Jikan/TMDB API as Explore → Anime)
                item(key = "tmdb-anime") {
                    TmdbWideRowSection(
                        title = stringResource(R.string.tmdb_home_anime_title),
                        subtitle = stringResource(
                            R.string.tmdb_home_anime_sub,
                            state.animeSeason.name,
                            state.animeSeason.year,
                        ),
                        items = state.anime,
                        isLoading = state.isLoading && state.anime.isEmpty(),
                        cardLogos = state.cardLogos,
                        cardWidth = wideCardWidth,
                        horizontalPadding = sectionPadding,
                        badgeFor = { null },
                        onOpen = onOpenAnime,
                        onRequestLogo = viewModel::requestCardLogo,
                    )
                }

                // 7. Unified Streaming Brands row:
                //    - With Movie of the Night API key: ONE combined row covering ALL brands
                //      available to the API (replaces both "Only on" and "Series from", no pill).
                //    - Without API key: TMDB "Only on <Provider>" + separate "Series from <Network>".
                item(key = "tmdb-services") {
                    if (state.hasStreamingAvailabilityKey) {
                        val allBrands = state.saBrands.ifEmpty { SA_DEFAULT_BRANDS }
                        val brands = remember(allBrands, state.markLogos) {
                            if (state.markLogos.isEmpty()) {
                                allBrands
                            } else {
                                allBrands.filter { "sa:${it.id}" in state.markLogos }.ifEmpty { allBrands }
                            }
                        }
                        val activeBrand = remember(brands, state.selectedSaBrandId) {
                            brands.firstOrNull { it.id == state.selectedSaBrandId } ?: brands.first()
                        }
                        val brandItems = state.saBrandRows[activeBrand.id].orEmpty()
                        val loadingBrand = state.loadingSaBrandId == activeBrand.id ||
                            (state.isLoading && brandItems.isEmpty())
                        val themeColors = remember(brands) {
                            brands.associate { it.id to it.themeColorHex }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            TmdbSectionHeader(
                                title = stringResource(R.string.tmdb_home_top10_on),
                                accentWord = activeBrand.name,
                                subtitle = stringResource(R.string.tmdb_home_top10_provider_sub),
                                horizontalPadding = sectionPadding,
                            )
                            TmdbMarkTileRail(
                                entries = brands.map { it.id to it.name },
                                keyPrefix = "sa",
                                selectedId = activeBrand.id,
                                markLogos = state.markLogos,
                                horizontalPadding = sectionPadding,
                                themeColors = themeColors,
                                onSelect = viewModel::selectSaBrand,
                            )
                            when {
                                loadingBrand -> WbSkeletonRow(horizontalPadding = sectionPadding)
                                brandItems.isNotEmpty() -> TmdbTopTenRail(
                                    items = brandItems.take(10),
                                    cardLogos = state.cardLogos,
                                    posterWidth = posterWidth,
                                    horizontalPadding = sectionPadding,
                                    onOpen = onOpenAnime,
                                    onPlay = onPlayAnime,
                                    onRequestLogo = viewModel::requestCardLogo,
                                    keyPrefix = "sa-top10-${activeBrand.id}",
                                )
                                else -> Text(
                                    text = stringResource(R.string.tmdb_home_empty_row),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.wb.colors.textMuted,
                                    modifier = Modifier.padding(horizontal = sectionPadding),
                                )
                            }
                        }
                    } else {
                        val activeService = remember(state.selectedServiceId) {
                            TMDB_WATCH_PROVIDERS.firstOrNull { it.id == state.selectedServiceId }
                                ?: TMDB_WATCH_PROVIDERS.first()
                        }
                        val serviceItems = state.serviceRows[state.selectedServiceId].orEmpty()
                        val loadingService = state.loadingServiceId == state.selectedServiceId ||
                            (state.isLoading && serviceItems.isEmpty())

                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            TmdbSectionHeader(
                                title = stringResource(R.string.tmdb_home_only_on),
                                accentWord = activeService.name,
                                subtitle = stringResource(R.string.tmdb_home_only_on_sub),
                                horizontalPadding = sectionPadding,
                            )
                            TmdbMarkTileRail(
                                entries = TMDB_WATCH_PROVIDERS.map { it.id to it.name },
                                keyPrefix = "service",
                                selectedId = state.selectedServiceId,
                                markLogos = state.markLogos,
                                horizontalPadding = sectionPadding,
                                onSelect = viewModel::selectService,
                            )
                            TmdbWideCardsContent(
                                items = serviceItems,
                                isLoading = loadingService,
                                cardLogos = state.cardLogos,
                                cardWidth = wideCardWidth,
                                horizontalPadding = sectionPadding,
                                badgeFor = { null },
                                onOpen = onOpenAnime,
                                onRequestLogo = viewModel::requestCardLogo,
                            )
                        }
                    }
                }

                // 8. Series from <TV Network> (TMDB-only fallback; combined into Section 7 with Movie of the Night)
                if (!state.hasStreamingAvailabilityKey) {
                    item(key = "tmdb-networks") {
                        val activeNetwork = remember(state.selectedNetworkId) {
                            TMDB_NETWORKS.firstOrNull { it.id == state.selectedNetworkId }
                                ?: TMDB_NETWORKS.first()
                        }
                        val networkItems = state.networkRows[state.selectedNetworkId].orEmpty()
                        val loadingNetwork = state.loadingNetworkId == state.selectedNetworkId ||
                            (state.isLoading && networkItems.isEmpty())

                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            TmdbSectionHeader(
                                title = stringResource(R.string.tmdb_home_series_from),
                                accentWord = activeNetwork.name,
                                subtitle = stringResource(R.string.tmdb_home_series_from_sub),
                                horizontalPadding = sectionPadding,
                            )
                            TmdbMarkTileRail(
                                entries = TMDB_NETWORKS.map { it.id to it.name },
                                keyPrefix = "network",
                                selectedId = state.selectedNetworkId,
                                markLogos = state.markLogos,
                                horizontalPadding = sectionPadding,
                                onSelect = viewModel::selectNetwork,
                            )
                            TmdbWideCardsContent(
                                items = networkItems,
                                isLoading = loadingNetwork,
                                cardLogos = state.cardLogos,
                                cardWidth = wideCardWidth,
                                horizontalPadding = sectionPadding,
                                badgeFor = { null },
                                onOpen = onOpenAnime,
                                onRequestLogo = viewModel::requestCardLogo,
                            )
                        }
                    }
                }

                // 9. Top rated movies
                item(key = "tmdb-top-rated") {
                    TmdbWideRowSection(
                        title = stringResource(R.string.tmdb_home_top_rated_title),
                        subtitle = stringResource(R.string.tmdb_home_top_rated_sub),
                        items = state.topRated,
                        isLoading = state.isLoading && state.topRated.isEmpty(),
                        cardLogos = state.cardLogos,
                        cardWidth = wideCardWidth,
                        horizontalPadding = sectionPadding,
                        badgeFor = { null },
                        onOpen = onOpenAnime,
                        onRequestLogo = viewModel::requestCardLogo,
                    )
                }

                // 10. Popular Genres (25 colour-washed backdrop tiles)
                item(key = "tmdb-genres") {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        TmdbSectionHeader(
                            title = stringResource(R.string.tmdb_home_genres_title),
                            subtitle = stringResource(R.string.tmdb_home_genres_sub),
                            horizontalPadding = sectionPadding,
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = sectionPadding),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(TMDB_POPULAR_GENRES, key = { it.name }) { genre ->
                                TmdbGenreWashTile(
                                    genre = genre,
                                    width = genreCardWidth,
                                    onClick = { viewModel.openGenre(genre) },
                                )
                            }
                        }
                    }
                }

                // 11. My List
                if (personal.myList.isNotEmpty()) {
                    item(key = "tmdb-my-list") {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            TmdbSectionHeader(
                                title = stringResource(R.string.section_my_list),
                                subtitle = stringResource(R.string.tmdb_home_my_list_sub),
                                horizontalPadding = sectionPadding,
                            )
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = sectionPadding),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(personal.myList, key = { it.key }) { entry ->
                                    WbPosterCard(
                                        card = AnimeCard(
                                            sourceId = entry.sourceId,
                                            url = entry.animeUrl,
                                            title = entry.title,
                                            posterUrl = entry.posterUrl,
                                            sourceName = entry.sourceName,
                                        ),
                                        subtitle = entry.sourceName,
                                        onClick = { onOpenSaved(entry) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (metrics.isFocusDriven) {
            CompositionLocalProvider(LocalBringIntoViewSpec provides TvStableBringIntoViewSpec) {
                homeColumn()
            }
        } else {
            PullToRefreshBox(
                isRefreshing = state.isRefreshing,
                onRefresh = { viewModel.load(refresh = true) },
                state = pullToRefreshState,
                indicator = {
                    HomePullRefreshIndicator(
                        state = pullToRefreshState,
                        isRefreshing = state.isRefreshing,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .statusBarsPadding()
                            .padding(top = 60.dp),
                    )
                },
                modifier = Modifier.fillMaxSize(),
            ) {
                homeColumn()
            }
        }

        if (showTopBar) {
            HomeTopBarOverlay(
                solidBackdrop = isScrolledPastHero,
                horizontalPadding = sectionPadding,
                onOpenSearch = onOpenSearch,
                onOpenExtensions = onInstallExtensions,
                extensionUpdateCount = extensionUpdateCount,
                modifier = Modifier.align(Alignment.TopCenter),
            )
        }

        state.activeGenre?.let { genre ->
            TmdbGenreBottomSheet(
                genre = genre,
                items = state.genreItems,
                isLoading = state.genreLoading,
                isLoadingMore = state.genreLoadingMore,
                hasMore = state.genreHasMore,
                onLoadMore = viewModel::loadMoreGenre,
                onDismiss = viewModel::dismissGenre,
                onOpenAnime = { card ->
                    viewModel.dismissGenre()
                    onOpenAnime(card)
                },
            )
        }
    }
}

/**
 * Full-bleed background artwork layer for the TV/tablet TMDB Exclusive homepage hero,
 * matching the non-TMDB `TvHomeScreen` backdrop & smooth scroll-fade scrims.
 */
@Composable
private fun TmdbTvHeroBackdrop(
    card: AnimeCard,
    fade: Float,
) {
    val tokens = MaterialTheme.wb

    Box(modifier = Modifier.fillMaxSize()) {
        Crossfade(
            targetState = card.fullBleedImage,
            animationSpec = tween(durationMillis = TV_HERO_BACKDROP_FADE_MS),
            label = "tmdb-tv-hero-backdrop",
        ) { url ->
            WbAsyncImage(
                url = url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                highQuality = true,
                modifier = Modifier.fillMaxSize(),
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0f to tokens.colors.background.copy(alpha = 0.94f),
                        0.48f to tokens.colors.background.copy(alpha = 0.50f),
                        1f to Color.Transparent,
                    ),
                ),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to tokens.colors.background.copy(alpha = 0.50f),
                        0.28f to Color.Transparent,
                        0.68f to tokens.colors.background.copy(alpha = 0.72f),
                        1f to tokens.colors.background,
                    ),
                ),
        )

        if (fade > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(tokens.colors.background.copy(alpha = fade.coerceIn(0f, 1f))),
            )
        }
    }
}

/**
 * Full-screen TV/tablet spotlight hero matching the non-TMDB `TvHomeScreen` layout:
 * bottom-left TMDB logo + genre eyebrow + facts + 2-line overview + progress dots,
 * bottom-right More Info & Play pill actions.
 */
@Composable
private fun TmdbTvFullscreenHero(
    card: AnimeCard?,
    isLoading: Boolean,
    heroHeight: Dp,
    startPadding: Dp,
    endPadding: Dp,
    heroCount: Int,
    heroIndex: Int,
    heroProgress: () -> Float,
    claimInitialFocus: Boolean,
    onSelectSlide: (Int) -> Unit,
    onPlay: () -> Unit,
    onDetails: () -> Unit,
    onFocusChanged: (Boolean) -> Unit,
    onInteraction: () -> Unit,
) {
    val tokens = MaterialTheme.wb

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(heroHeight)
            .padding(start = startPadding, end = endPadding)
            .onFocusChanged { onFocusChanged(it.hasFocus) },
    ) {
        if (card == null) {
            if (isLoading) {
                Row(
                    modifier = Modifier.align(Alignment.CenterStart),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    CircularProgressIndicator(
                        color = tokens.colors.accent,
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(28.dp),
                    )
                    Text(
                        text = stringResource(R.string.tv_hero_loading),
                        style = MaterialTheme.typography.titleMedium,
                        color = tokens.colors.textMuted,
                    )
                }
            }
            return@Box
        }

        Crossfade(
            targetState = card,
            animationSpec = tween(durationMillis = TV_HERO_BACKDROP_FADE_MS),
            label = "tmdb-tv-hero-title",
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(bottom = TV_HERO_TITLE_BOTTOM, end = 48.dp),
        ) { shown ->
            TmdbTvHeroTitle(card = shown)
        }

        TmdbTvHeroActions(
            onPlay = onPlay,
            onDetails = onDetails,
            onInteraction = onInteraction,
            claimInitialFocus = claimInitialFocus,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(bottom = TV_HERO_ACTIONS_BOTTOM),
        )

        TmdbTvHeroDots(
            count = heroCount,
            current = heroIndex,
            progress = heroProgress,
            onSelect = onSelectSlide,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(bottom = TV_HERO_DOTS_BOTTOM),
        )
    }
}

@Composable
private fun TmdbTvHeroTitle(card: AnimeCard) {
    val tokens = MaterialTheme.wb
    val eyebrow = card.genres.take(2)
        .takeIf { it.isNotEmpty() }
        ?.joinToString(" · ")
        ?.uppercase()
        .orEmpty()

    Column(modifier = Modifier.fillMaxWidth(0.56f)) {
        if (eyebrow.isNotBlank()) {
            Text(
                text = eyebrow,
                style = MaterialTheme.wbType.eyebrow,
                color = tokens.colors.textSecondary.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(10.dp))
        }

        if (!card.logoUrl.isNullOrBlank()) {
            WbAsyncImage(
                url = card.logoUrl,
                contentDescription = card.title,
                contentScale = ContentScale.Fit,
                alignment = Alignment.BottomStart,
                transparentPlaceholder = true,
                modifier = Modifier
                    .widthIn(max = 360.dp)
                    .heightIn(max = 110.dp),
            )
        } else {
            Text(
                text = card.title,
                style = MaterialTheme.typography.displayMedium.copy(
                    fontSize = 44.sp,
                    lineHeight = 48.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.4).sp,
                ),
                color = tokens.colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(Modifier.height(12.dp))

        TmdbTvHeroFacts(card = card)

        if (card.overview.isNotBlank()) {
            Spacer(Modifier.height(12.dp))
            Text(
                text = card.overview,
                style = MaterialTheme.typography.titleMedium,
                color = tokens.colors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun TmdbTvHeroFacts(card: AnimeCard) {
    val tokens = MaterialTheme.wb
    val typeText = if (card.isMovie) {
        stringResource(R.string.hero_type_movie)
    } else {
        stringResource(R.string.hero_type_series)
    }
    val tail = listOfNotNull(
        card.year?.takeIf { it.isNotBlank() },
        typeText,
    ).joinToString("  ·  ")

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (card.rating > 0.0) {
            val percent = (card.rating * 10).toInt().coerceIn(0, 100)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Star,
                    contentDescription = null,
                    tint = tokens.colors.warning,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "$percent%",
                    style = MaterialTheme.wbType.tabularMd,
                    fontWeight = FontWeight.Bold,
                    color = tokens.colors.textPrimary,
                )
            }
            if (tail.isNotBlank()) {
                Text(
                    text = "·",
                    style = MaterialTheme.typography.titleSmall,
                    color = tokens.colors.textMuted,
                )
            }
        }
        if (tail.isNotBlank()) {
            Text(
                text = tail,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Medium,
                color = tokens.colors.textSecondary,
            )
        }
    }
}

@Composable
private fun TmdbTvHeroActions(
    onPlay: () -> Unit,
    onDetails: () -> Unit,
    onInteraction: () -> Unit,
    claimInitialFocus: Boolean,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.wb
    val playInteraction = rememberFocusInteraction()
    val detailsInteraction = rememberFocusInteraction()

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .height(TV_HERO_BUTTON_HEIGHT)
                .onFocusChanged { if (it.isFocused) onInteraction() }
                .adaptiveFocus(detailsInteraction, TV_HERO_BUTTON_SHAPE)
                .clip(TV_HERO_BUTTON_SHAPE)
                .background(Color.Black.copy(alpha = 0.44f))
                .border(1.dp, tokens.colors.borderDefault, TV_HERO_BUTTON_SHAPE)
                .clickable(
                    interactionSource = detailsInteraction,
                    indication = null,
                    onClick = onDetails,
                )
                .padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Info,
                contentDescription = null,
                tint = tokens.colors.textPrimary,
                modifier = Modifier.size(TV_HERO_BUTTON_ICON),
            )
            Text(
                text = stringResource(R.string.tv_hero_details),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Medium,
                color = tokens.colors.textPrimary,
            )
        }

        Row(
            modifier = Modifier
                .height(TV_HERO_BUTTON_HEIGHT)
                .onFocusChanged { if (it.isFocused) onInteraction() }
                .adaptiveFocus(
                    playInteraction,
                    TV_HERO_BUTTON_SHAPE,
                    borderColor = Color.White,
                )
                .clip(TV_HERO_BUTTON_SHAPE)
                .background(tokens.colors.heroPrimaryCta)
                .tvInitialFocus(enabled = claimInitialFocus)
                .clickable(
                    interactionSource = playInteraction,
                    indication = null,
                    onClick = onPlay,
                )
                .padding(horizontal = 28.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = tokens.colors.heroOnPrimaryCta,
                modifier = Modifier.size(TV_HERO_BUTTON_ICON + 2.dp),
            )
            Text(
                text = stringResource(R.string.action_play),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = tokens.colors.heroOnPrimaryCta,
            )
        }
    }
}

@Composable
private fun TmdbTvHeroDots(
    count: Int,
    current: Int,
    progress: () -> Float,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.wb
    if (count <= 1) return

    val fillColor = tokens.colors.accent
    val trackBase = tokens.colors.textPrimary
    val barShape = RoundedCornerShape(3.dp)

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(count) { index ->
            val isCurrent = index == current
            val width by animateDpAsState(
                targetValue = if (isCurrent) TV_HERO_DOT_BAR_ACTIVE else TV_HERO_DOT_BAR,
                animationSpec = tween(durationMillis = 220),
                label = "tmdb-tv-hero-dot-width",
            )

            val isFocusDriven = LocalLayoutMetrics.current.isFocusDriven
            Box(
                modifier = Modifier
                    .height(TV_HERO_DOT_HEIGHT)
                    .width(width)
                    .clip(barShape)
                    .background(
                        trackBase.copy(
                            alpha = if (isCurrent) TV_HERO_DOT_TRACK_ALPHA else TV_HERO_DOT_ALPHA,
                        ),
                    )
                    .then(
                        if (isFocusDriven) {
                            Modifier.focusProperties { canFocus = false }
                        } else {
                            Modifier.clickable(onClick = { onSelect(index) })
                        },
                    )
                    .drawWithContent {
                        drawContent()
                        if (!isCurrent) return@drawWithContent
                        drawRect(
                            color = fillColor,
                            size = size.copy(
                                width = size.width * progress().coerceIn(0f, 1f),
                            ),
                        )
                    },
            )
        }
    }
}

private const val TV_HERO_ROTATE_MS = 9_000L
private const val TV_HERO_BACKDROP_FADE_MS = 450
private const val TV_HERO_FADE_START_FRACTION = 0.14f
private const val TV_HERO_FADE_END_FRACTION = 0.92f
private val TV_HERO_BUTTON_HEIGHT = 48.dp
private val TV_HERO_BUTTON_ICON = 20.dp
private val TV_HERO_BUTTON_SHAPE = RoundedCornerShape(WbTokens.Radius.glassCapsule)
private val TV_HERO_ACTIONS_BOTTOM = 68.dp
private val TV_HERO_DOT_HEIGHT = 5.dp
private val TV_HERO_DOT_BAR = 12.dp
private val TV_HERO_DOT_BAR_ACTIVE = 42.dp
private const val TV_HERO_DOT_ALPHA = 0.35f
private const val TV_HERO_DOT_TRACK_ALPHA = 0.26f
private val TV_HERO_DOTS_BOTTOM = TV_HERO_ACTIONS_BOTTOM + (TV_HERO_BUTTON_HEIGHT / 2) - (TV_HERO_DOT_HEIGHT / 2)
private val TV_HERO_TITLE_BOTTOM = TV_HERO_DOTS_BOTTOM + TV_HERO_DOT_HEIGHT + 22.dp

/** Accent-barred section header matching WatchBox Desktop's `widgets::section_header`. */
@Composable
private fun TmdbSectionHeader(
    title: String,
    subtitle: String? = null,
    accentWord: String? = null,
    horizontalPadding: Dp,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val tokens = MaterialTheme.wb
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .height(if (subtitle.isNullOrBlank()) 22.dp else 36.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(tokens.colors.accent),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Text(
                text = buildAnnotatedString {
                    append(title)
                    if (!accentWord.isNullOrBlank()) {
                        append(" ")
                        withStyle(SpanStyle(color = tokens.colors.accent)) {
                            append(accentWord)
                        }
                    }
                },
                style = MaterialTheme.typography.titleLarge.copy(
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.2).sp,
                ),
                color = tokens.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    color = tokens.colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (!actionLabel.isNullOrBlank() && onAction != null) {
            val actionInteraction = rememberFocusInteraction()
            val textShape = RoundedCornerShape(999.dp)
            Text(
                text = actionLabel,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = tokens.colors.accent,
                maxLines = 1,
                modifier = Modifier
                    .adaptiveTextFocus(actionInteraction, textShape)
                    .cinemaPressScale(actionInteraction)
                    .clip(textShape)
                    .clickable(
                        interactionSource = actionInteraction,
                        indication = LocalIndication.current,
                        onClick = onAction,
                    )
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }
    }
}

/** TOP 10 rail: #1 featured wide backdrop card with Play button + #2..#10 ranked poster cards. */
@Composable
private fun TmdbTopTenRail(
    items: List<AnimeCard>,
    cardLogos: Map<String, String?>,
    posterWidth: Dp,
    horizontalPadding: Dp,
    onOpen: (AnimeCard) -> Unit,
    onPlay: (AnimeCard) -> Unit,
    onRequestLogo: (AnimeCard) -> Unit,
    keyPrefix: String = "top10",
) {
    val posterHeight = posterWidth * 1.5f
    val featuredWidth = (posterHeight * 1.65f).coerceIn(260.dp, 420.dp)
    val distinctItems = remember(items) { items.distinctBy { it.key } }

    LazyRow(
        contentPadding = PaddingValues(horizontal = horizontalPadding, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        itemsIndexed(distinctItems, key = { _, card -> "$keyPrefix-${card.key}" }) { index, card ->
            if (index == 0) {
                LaunchedEffect(card.key) { onRequestLogo(card) }
                TmdbTopOneFeaturedCard(
                    card = card,
                    logoUrl = cardLogos[card.key] ?: card.logoUrl,
                    width = featuredWidth,
                    height = posterHeight,
                    onOpen = { onOpen(card) },
                    onPlay = { onPlay(card) },
                )
            } else {
                TmdbRankedPosterCard(
                    card = card,
                    rank = index + 1,
                    width = posterWidth,
                    onClick = { onOpen(card) },
                )
            }
        }
    }
}

@Composable
private fun TmdbTopOneFeaturedCard(
    card: AnimeCard,
    logoUrl: String?,
    width: Dp,
    height: Dp,
    onOpen: () -> Unit,
    onPlay: () -> Unit,
) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()
    val cardShape = RoundedCornerShape(14.dp)
    val isFocusDriven = LocalLayoutMetrics.current.isFocusDriven

    Column(
        modifier = Modifier.width(width),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .adaptiveFocus(interaction, cardShape)
                .cinemaPressScale(interaction)
                .clip(cardShape)
                .background(tokens.colors.surfaceContainerHigh)
                .clickable(
                    interactionSource = interaction,
                    indication = LocalIndication.current,
                    onClick = onOpen,
                ),
        ) {
            WbAsyncImage(
                url = card.backdropUrl ?: card.displayPoster,
                contentDescription = card.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .tvParallaxContent(interaction),
            )
            // Left-to-right editorial vignette matching desktop featured_card
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            0f to Color.Black.copy(alpha = 0.90f),
                            0.55f to Color.Black.copy(alpha = 0.56f),
                            1f to Color.Transparent,
                        ),
                    ),
            )
            // TOP 1 ribbon
            RankRibbonBadge(
                rank = 1,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp),
            )

            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth(0.72f)
                    .padding(start = 14.dp, end = 10.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                if (!logoUrl.isNullOrBlank()) {
                    WbAsyncImage(
                        url = logoUrl,
                        contentDescription = card.title,
                        contentScale = ContentScale.Fit,
                        alignment = Alignment.BottomStart,
                        transparentPlaceholder = true,
                        modifier = Modifier
                            .widthIn(max = width * 0.58f)
                            .heightIn(max = 46.dp),
                    )
                } else {
                    Text(
                        text = card.title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                TmdbCardMetaRow(card = card, lightOnDark = true)

                if (card.overview.isNotBlank()) {
                    Text(
                        text = card.overview,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 11.5.sp,
                            lineHeight = 15.sp,
                        ),
                        color = Color.White.copy(alpha = 0.86f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Spacer(Modifier.height(2.dp))
                WbPillButton(
                    label = stringResource(R.string.action_play),
                    onClick = onPlay,
                    horizontalPadding = 14.dp,
                    verticalPadding = 0.dp,
                    minHeight = 36.dp,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = tokens.colors.heroOnPrimaryCta,
                            modifier = Modifier.size(17.dp),
                        )
                    },
                    modifier = Modifier
                        .height(36.dp)
                        .then(
                            if (isFocusDriven) {
                                Modifier.focusProperties { canFocus = false }
                            } else {
                                Modifier
                            },
                        ),
                )
            }
        }

        Column(modifier = Modifier.padding(horizontal = 2.dp)) {
            Text(
                text = card.title,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = tokens.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            TmdbCardMetaRow(card = card, lightOnDark = false)
        }
    }
}

@Composable
private fun TmdbRankedPosterCard(
    card: AnimeCard,
    rank: Int,
    width: Dp,
    onClick: () -> Unit,
) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()
    val posterShape = RoundedCornerShape(12.dp)

    Column(
        modifier = Modifier.width(width),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .adaptiveFocus(interaction, posterShape)
                .cinemaPressScale(interaction)
                .clip(posterShape)
                .background(tokens.colors.surfaceContainerHigh)
                .clickable(
                    interactionSource = interaction,
                    indication = LocalIndication.current,
                    onClick = onClick,
                ),
        ) {
            WbAsyncImage(
                url = card.displayPoster,
                contentDescription = card.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .tvParallaxContent(interaction),
            )
            RankRibbonBadge(
                rank = rank,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(7.dp),
            )
        }
        Column(modifier = Modifier.padding(horizontal = 2.dp)) {
            Text(
                text = card.title,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = tokens.colors.textPrimary,
                minLines = 2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            TmdbCardMetaRow(card = card, lightOnDark = false)
        }
    }
}

@Composable
private fun RankRibbonBadge(
    rank: Int,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.wb
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(tokens.colors.accent)
            .padding(horizontal = 7.dp, vertical = 3.dp),
    ) {
        Text(
            text = "TOP $rank",
            style = MaterialTheme.wbType.tabularMd.copy(
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.4.sp,
            ),
            color = tokens.colors.heroOnPrimaryCta,
            maxLines = 1,
        )
    }
}

@Composable
private fun TmdbPortraitRowSection(
    title: String,
    subtitle: String,
    items: List<AnimeCard>,
    isLoading: Boolean,
    posterWidth: Dp,
    horizontalPadding: Dp,
    badgeFor: (AnimeCard, Int) -> String?,
    onOpen: (AnimeCard) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TmdbSectionHeader(
            title = title,
            subtitle = subtitle,
            horizontalPadding = horizontalPadding,
        )
        TmdbPortraitCardsContent(
            items = items,
            isLoading = isLoading,
            posterWidth = posterWidth,
            horizontalPadding = horizontalPadding,
            badgeFor = badgeFor,
            onOpen = onOpen,
        )
    }
}

@Composable
private fun TmdbPortraitCardsContent(
    items: List<AnimeCard>,
    isLoading: Boolean,
    posterWidth: Dp,
    horizontalPadding: Dp,
    badgeFor: (AnimeCard, Int) -> String?,
    onOpen: (AnimeCard) -> Unit,
) {
    val tokens = MaterialTheme.wb
    when {
        isLoading -> {
            WbSkeletonRow(horizontalPadding = horizontalPadding)
        }

        items.isEmpty() -> {
            Text(
                text = stringResource(R.string.tmdb_home_empty_row),
                style = MaterialTheme.typography.bodySmall,
                color = tokens.colors.textMuted,
                modifier = Modifier.padding(horizontal = horizontalPadding),
            )
        }

        else -> {
            LazyRow(
                contentPadding = PaddingValues(horizontal = horizontalPadding, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                itemsIndexed(items, key = { _, it -> "portrait-${it.key}" }) { index, card ->
                    TmdbPortraitPosterCard(
                        card = card,
                        badge = badgeFor(card, index),
                        width = posterWidth,
                        onClick = { onOpen(card) },
                    )
                }
            }
        }
    }
}

/** 2:3 portrait poster card with optional top-left badge and title/meta below. */
@Composable
private fun TmdbPortraitPosterCard(
    card: AnimeCard,
    badge: String?,
    width: Dp,
    onClick: () -> Unit,
) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()
    val posterShape = RoundedCornerShape(12.dp)

    Column(
        modifier = Modifier.width(width),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .adaptiveFocus(interaction, posterShape)
                .cinemaPressScale(interaction)
                .clip(posterShape)
                .background(tokens.colors.surfaceContainerHigh)
                .clickable(
                    interactionSource = interaction,
                    indication = LocalIndication.current,
                    onClick = onClick,
                ),
        ) {
            WbAsyncImage(
                url = card.displayPoster,
                contentDescription = card.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .tvParallaxContent(interaction),
            )
            if (!badge.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(7.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(tokens.colors.accent)
                        .padding(horizontal = 7.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = badge,
                        style = MaterialTheme.wbType.tabularMd.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.3.sp,
                        ),
                        color = tokens.colors.heroOnPrimaryCta,
                        maxLines = 1,
                    )
                }
            }
        }
        Column(modifier = Modifier.padding(horizontal = 2.dp)) {
            Text(
                text = card.title,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = tokens.colors.textPrimary,
                minLines = 2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            TmdbCardMetaRow(card = card, lightOnDark = false)
        }
    }
}

@Composable
private fun TmdbWideRowSection(
    title: String,
    subtitle: String,
    items: List<AnimeCard>,
    isLoading: Boolean,
    cardLogos: Map<String, String?>,
    cardWidth: Dp,
    horizontalPadding: Dp,
    badgeFor: @Composable (AnimeCard) -> String?,
    onOpen: (AnimeCard) -> Unit,
    onRequestLogo: (AnimeCard) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TmdbSectionHeader(
            title = title,
            subtitle = subtitle,
            horizontalPadding = horizontalPadding,
        )
        TmdbWideCardsContent(
            items = items,
            isLoading = isLoading,
            cardLogos = cardLogos,
            cardWidth = cardWidth,
            horizontalPadding = horizontalPadding,
            badgeFor = badgeFor,
            onOpen = onOpen,
            onRequestLogo = onRequestLogo,
        )
    }
}

@Composable
private fun TmdbWideCardsContent(
    items: List<AnimeCard>,
    isLoading: Boolean,
    cardLogos: Map<String, String?>,
    cardWidth: Dp,
    horizontalPadding: Dp,
    badgeFor: @Composable (AnimeCard) -> String?,
    onOpen: (AnimeCard) -> Unit,
    onRequestLogo: (AnimeCard) -> Unit,
) {
    val tokens = MaterialTheme.wb
    when {
        isLoading -> {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(cardWidth * 9f / 16f + 42.dp),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(
                    color = tokens.colors.accent,
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.size(26.dp),
                )
            }
        }

        items.isEmpty() -> {
            Text(
                text = stringResource(R.string.tmdb_home_empty_row),
                style = MaterialTheme.typography.bodySmall,
                color = tokens.colors.textMuted,
                modifier = Modifier.padding(horizontal = horizontalPadding),
            )
        }

        else -> {
            LazyRow(
                contentPadding = PaddingValues(horizontal = horizontalPadding, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                itemsIndexed(items, key = { _, it -> it.key }) { _, card ->
                    LaunchedEffect(card.key) { onRequestLogo(card) }
                    TmdbLandscapeLogoCard(
                        card = card,
                        logoUrl = cardLogos[card.key] ?: card.logoUrl,
                        badge = badgeFor(card),
                        width = cardWidth,
                        onClick = { onOpen(card) },
                    )
                }
            }
        }
    }
}

/** 16:9 landscape card with TMDB title logo over bottom scrim, optional badge, and meta below. */
@Composable
private fun TmdbLandscapeLogoCard(
    card: AnimeCard,
    logoUrl: String?,
    badge: String?,
    width: Dp,
    onClick: () -> Unit,
) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()
    val imageShape = RoundedCornerShape(12.dp)

    Column(
        modifier = Modifier.width(width),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .adaptiveFocus(interaction, imageShape)
                .cinemaPressScale(interaction)
                .clip(imageShape)
                .background(tokens.colors.surfaceContainerHigh)
                .clickable(
                    interactionSource = interaction,
                    indication = LocalIndication.current,
                    onClick = onClick,
                ),
        ) {
            WbAsyncImage(
                url = card.cardBackdropUrl ?: card.backdropUrl ?: card.displayPoster,
                contentDescription = card.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .tvParallaxContent(interaction),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .fillMaxHeight(0.62f)
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.80f),
                        ),
                    ),
            )

            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth(if (badge != null) 0.68f else 0.78f)
                    .padding(start = 12.dp, bottom = 10.dp),
            ) {
                if (!logoUrl.isNullOrBlank()) {
                    WbAsyncImage(
                        url = logoUrl,
                        contentDescription = card.title,
                        contentScale = ContentScale.Fit,
                        alignment = Alignment.BottomStart,
                        transparentPlaceholder = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 42.dp),
                    )
                } else {
                    Text(
                        text = card.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (!badge.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 9.dp, bottom = 9.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(tokens.colors.accent)
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = tokens.colors.heroOnPrimaryCta,
                        maxLines = 1,
                    )
                }
            }
        }

        Column(modifier = Modifier.padding(horizontal = 2.dp)) {
            Text(
                text = card.title,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = tokens.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            TmdbCardMetaRow(card = card, lightOnDark = false)
        }
    }
}

@Composable
private fun TmdbCardMetaRow(
    card: AnimeCard,
    lightOnDark: Boolean,
) {
    val tokens = MaterialTheme.wb
    val textColor = if (lightOnDark) Color.White.copy(alpha = 0.85f) else tokens.colors.textMuted
    val typeLabel = stringResource(if (card.isMovie) R.string.hero_type_movie else R.string.hero_type_series)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (card.rating > 0.0) {
            Icon(
                imageVector = Icons.Rounded.Star,
                contentDescription = null,
                tint = tokens.colors.warning,
                modifier = Modifier.size(12.dp),
            )
            Text(
                text = String.format(Locale.US, "%.1f", card.rating),
                style = MaterialTheme.wbType.tabularMd.copy(
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = tokens.colors.warning,
                maxLines = 1,
            )
        }
        val tail = listOfNotNull(
            card.year?.takeIf { it.isNotBlank() },
            typeLabel,
        ).joinToString(" · ")
        if (tail.isNotBlank()) {
            val prefix = if (card.rating > 0.0) "· " else ""
            Text(
                text = prefix + tail,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Streaming service / TV network logo tiles matching WatchBox Desktop's `mark_rail`. */
@Composable
private fun TmdbMarkTileRail(
    entries: List<Pair<String, String>>,
    keyPrefix: String,
    selectedId: String,
    markLogos: Map<String, TmdbMarkLogo>,
    horizontalPadding: Dp,
    themeColors: Map<String, String?> = emptyMap(),
    onSelect: (String) -> Unit,
) {
    val tokens = MaterialTheme.wb
    val tileShape = RoundedCornerShape(12.dp)

    LazyRow(
        contentPadding = PaddingValues(horizontal = horizontalPadding),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(entries, key = { "$keyPrefix-${it.first}" }) { (id, name) ->
            val selected = id == selectedId
            val mark = markLogos["$keyPrefix:$id"]
            val brandTint = remember(id, themeColors) { parseHexBrandColor(themeColors[id]) }
            val interaction = rememberFocusInteraction()

            val isDarkSurface = !tokens.colors.isLight
            val logoSurface = when {
                isDarkSurface && selected -> Color(0xFF232329)
                isDarkSurface -> Color(0xFF17171B)
                selected -> tokens.colors.surfaceContainerHigh
                else -> tokens.colors.surfaceContainerLow
            }
            val borderColor = when {
                selected -> tokens.colors.accent
                isDarkSurface -> Color.White.copy(alpha = 0.10f)
                else -> tokens.colors.borderSubtle
            }
            val logoAlpha = if (selected) 1f else 0.86f
            val context = LocalContext.current

            Box(
                modifier = Modifier
                    .width(120.dp)
                    .height(56.dp)
                    .adaptiveFocus(interaction, tileShape, scale = false)
                    .cinemaPressScale(interaction)
                    .clip(tileShape)
                    .background(logoSurface)
                    .border(
                        width = if (selected) 2.dp else 1.dp,
                        color = borderColor,
                        shape = tileShape,
                    )
                    .clickable(
                        interactionSource = interaction,
                        indication = LocalIndication.current,
                        onClick = { onSelect(id) },
                    )
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (mark != null) {
                    val markModifier = if (mark.isIcon) {
                        Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(8.dp))
                    } else {
                        Modifier.fillMaxSize()
                    }
                    if (isDarkSurface) {
                        val request = remember(context, mark.url) {
                            ImageRequest.Builder(context)
                                .data(mark.url)
                                .memoryCacheKey("${mark.url}#dark-logo")
                                .diskCacheKey(mark.url)
                                .memoryCachePolicy(CachePolicy.ENABLED)
                                .diskCachePolicy(CachePolicy.ENABLED)
                                .allowHardware(false)
                                .transformations(DarkBackgroundLogoTransformation)
                                .crossfade(180)
                                .build()
                        }
                        AsyncImage(
                            model = request,
                            contentDescription = name,
                            contentScale = ContentScale.Fit,
                            alpha = logoAlpha,
                            modifier = markModifier,
                        )
                    } else {
                        WbAsyncImage(
                            url = mark.url,
                            contentDescription = name,
                            contentScale = ContentScale.Fit,
                            transparentPlaceholder = true,
                            modifier = markModifier.graphicsLayer { alpha = logoAlpha },
                        )
                    }
                } else {
                    val textColor = when {
                        brandTint != null -> brandTint.copy(alpha = logoAlpha)
                        selected -> tokens.colors.accent
                        else -> tokens.colors.textPrimary.copy(alpha = logoAlpha)
                    }
                    Text(
                        text = name,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-0.2).sp,
                        ),
                        color = textColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** Parses a `#RRGGBB` Movie of the Night brand theme color, ensuring readability on dark tiles. */
private fun parseHexBrandColor(raw: String?): Color? {
    val clean = raw?.trim()?.removePrefix("#")?.takeIf { it.length == 6 } ?: return null
    val rgb = clean.toLongOrNull(16) ?: return null
    val r = ((rgb shr 16) and 0xFF).toInt()
    val g = ((rgb shr 8) and 0xFF).toInt()
    val b = (rgb and 0xFF).toInt()
    // Lift very dark brand colors (e.g. near-black) so text remains legible on dark #17171B tiles.
    val luminance = 0.299f * r + 0.587f * g + 0.114f * b
    return if (luminance < 70f) {
        Color(
            red = ((r + 165).coerceAtMost(255)) / 255f,
            green = ((g + 165).coerceAtMost(255)) / 255f,
            blue = ((b + 165).coerceAtMost(255)) / 255f,
        )
    } else {
        Color(0xFF000000L or rgb)
    }
}

/** Colour-washed 16:9 genre backdrop tile matching WatchBox Desktop's `genre_tile`. */
@Composable
private fun TmdbGenreWashTile(
    genre: TmdbGenreTile,
    width: Dp,
    onClick: () -> Unit,
) {
    val washColor = remember(genre.washRgb) { Color(0xFF000000L or genre.washRgb) }
    val interaction = rememberFocusInteraction()
    val shape = RoundedCornerShape(12.dp)

    Box(
        modifier = Modifier
            .width(width)
            .aspectRatio(16f / 9f)
            .adaptiveFocus(interaction, shape)
            .cinemaPressScale(interaction)
            .clip(shape)
            .background(washColor)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            ),
    ) {
        WbAsyncImage(
            url = genre.backdropUrl,
            contentDescription = genre.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        // Horizontal genre colour wash (100% left -> 72% at 32% -> 18% at 68% -> 0% right)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0.00f to washColor,
                        0.32f to washColor.copy(alpha = 0.72f),
                        0.68f to washColor.copy(alpha = 0.18f),
                        1.00f to Color.Transparent,
                    ),
                ),
        )
        // Lower darkening scrim for crisp white typography
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.42f to Color.Transparent,
                        1.00f to Color.Black.copy(alpha = 0.48f),
                    ),
                ),
        )
        Text(
            text = genre.name,
            style = MaterialTheme.typography.titleMedium.copy(
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.2).sp,
            ),
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(horizontal = 12.dp, vertical = 10.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TmdbGenreBottomSheet(
    genre: TmdbGenreTile,
    items: List<AnimeCard>,
    isLoading: Boolean,
    isLoadingMore: Boolean,
    hasMore: Boolean,
    onLoadMore: () -> Unit,
    onDismiss: () -> Unit,
    onOpenAnime: (AnimeCard) -> Unit,
) {
    val tokens = MaterialTheme.wb
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val gridState = rememberLazyGridState()

    // Prefetch the next TMDB page when the viewer nears the bottom of the grid.
    LaunchedEffect(gridState, items.size, isLoading, isLoadingMore, hasMore) {
        if (isLoading || isLoadingMore || !hasMore || items.isEmpty()) return@LaunchedEffect
        snapshotFlow {
            val info = gridState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            lastVisible >= (info.totalItemsCount - 7).coerceAtLeast(0)
        }
            .distinctUntilChanged()
            .filter { it }
            .collect { onLoadMore() }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = tokens.colors.surface,
        contentColor = tokens.colors.textPrimary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = genre.name,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = tokens.colors.textPrimary,
                )
                val closeInteraction = rememberFocusInteraction()
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .adaptiveFocus(closeInteraction, CircleShape, scale = false)
                        .clip(CircleShape)
                        .background(tokens.colors.surfaceContainerHigh)
                        .clickable(
                            interactionSource = closeInteraction,
                            indication = LocalIndication.current,
                            onClick = onDismiss,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = null,
                        tint = tokens.colors.textPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            if (isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        color = tokens.colors.accent,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(28.dp),
                    )
                }
            } else if (items.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.tmdb_home_empty_row),
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.colors.textMuted,
                    )
                }
            } else {
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Adaptive(minSize = 104.dp),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(0.82f),
                ) {
                    gridItems(items, key = { it.key }) { card ->
                        WbPosterCard(
                            card = card,
                            subtitle = card.year,
                            onClick = { onOpenAnime(card) },
                        )
                    }

                    if (isLoadingMore) {
                        item(
                            key = "genre-loading-more",
                            span = { GridItemSpan(maxLineSpan) },
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 14.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(
                                    color = tokens.colors.accent,
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
