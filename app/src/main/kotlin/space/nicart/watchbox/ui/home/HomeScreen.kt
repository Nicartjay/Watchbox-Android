package space.nicart.watchbox.ui.home

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import space.nicart.watchbox.R
import space.nicart.watchbox.core.ui.LocalReduceMotion
import space.nicart.watchbox.core.ui.WbMotion
import space.nicart.watchbox.core.ui.wb
import space.nicart.watchbox.data.local.WatchHistoryEntry
import space.nicart.watchbox.data.local.WatchlistEntry
import space.nicart.watchbox.domain.AnimeCard
import space.nicart.watchbox.ui.browse.SourceEntry
import space.nicart.watchbox.ui.components.NavOverlayPadding
import space.nicart.watchbox.ui.components.PosterMetrics
import space.nicart.watchbox.ui.components.WbContinueCard
import space.nicart.watchbox.ui.components.WbEmptyState
import space.nicart.watchbox.ui.components.WbGlassButton
import space.nicart.watchbox.ui.components.WbGlassIconButton
import space.nicart.watchbox.ui.components.WbPillButton
import space.nicart.watchbox.ui.components.WbPosterCard
import space.nicart.watchbox.ui.components.WbShelfHeader
import space.nicart.watchbox.ui.components.WbShelfSection
import space.nicart.watchbox.ui.components.WbSkeletonRow
import space.nicart.watchbox.ui.components.WbSourceHubTile
import space.nicart.watchbox.ui.components.sectionHorizontalPadding
import space.nicart.watchbox.ui.extensions.ExtensionIconSlot
import space.nicart.watchbox.ui.navigation.NavigationUpdateBadge
import space.nicart.watchbox.ui.navigation.WbNavBarScrollState
import space.nicart.watchbox.ui.startup.StartupLoadState

/**
 * Mobile & wide-tablet Home in the Hybrid Cinema Glass design language.
 *
 * Full-bleed edge-to-edge spotlight hero, floating Liquid Glass top bar with 48dp circular
 * glass actions, Disney+ inspired Source Hub strip, borderless 16:9 Continue Watching cards,
 * Apple TV editorial Featured banners, Netflix Top-10 ranked numerals, and clean borderless
 * poster shelves.
 */
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onOpenAnime: (AnimeCard) -> Unit,
    onPlayAnime: (AnimeCard) -> Unit = onOpenAnime,
    onResume: (WatchHistoryEntry) -> Unit,
    onOpenSaved: (WatchlistEntry) -> Unit,
    onBrowseSource: (sourceId: Long, sourceName: String) -> Unit,
    onInstallExtensions: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenShortReels: () -> Unit,
    navScrollState: WbNavBarScrollState,
    modifier: Modifier = Modifier,
    onOpenSearch: (() -> Unit)? = null,
    showShortReelsSection: Boolean = false,
    extensionUpdateCount: Int = 0,
    onStartupStateChanged: ((StartupLoadState) -> Unit)? = null,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val personal by viewModel.personal.collectAsStateWithLifecycle()
    val startupState by viewModel.startupState.collectAsStateWithLifecycle()
    LaunchedEffect(startupState) {
        onStartupStateChanged?.invoke(startupState)
    }
    val shortReelsSources by viewModel.shortReelsSources.collectAsStateWithLifecycle()
    val installedSources by viewModel.installedSources.collectAsStateWithLifecycle()
    val selectedSourceId by viewModel.selectedSourceId.collectAsStateWithLifecycle()

    val phoneRows = remember(state.feed?.rows, shortReelsSources) {
        phoneHomeRows(state.feed?.rows.orEmpty(), shortReelsSources)
    }
    val allSourceRows = if (showShortReelsSection) phoneRows.standard else state.feed?.rows.orEmpty()
    val sourceById = remember(installedSources) { installedSources.associateBy { it.id } }

    val activeFilterId = remember(selectedSourceId, allSourceRows) {
        selectedSourceId?.takeIf { id -> allSourceRows.any { it.sourceId == id } }
    }
    val visibleSourceRows = remember(allSourceRows, activeFilterId) {
        if (activeFilterId == null) allSourceRows else allSourceRows.filter { it.sourceId == activeFilterId }
    }
    val filterableSources = remember(allSourceRows, sourceById) {
        allSourceRows.distinctBy { it.sourceId }.map { row ->
            sourceById[row.sourceId] ?: SourceEntry(
                id = row.sourceId,
                name = row.sourceName,
                lang = "",
                supportsLatest = false,
            )
        }
    }

    val listState = rememberLazyListState()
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

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val sectionPadding = sectionHorizontalPadding(maxWidth)
        val viewportHeight = maxHeight

        if (state.hasOnlyShortReels) {
            WbEmptyState(
                title = stringResource(R.string.home_short_reels_title),
                body = stringResource(R.string.home_short_reels_body),
                actionLabel = stringResource(R.string.nav_short_reels),
                onAction = onOpenShortReels,
                modifier = Modifier.align(Alignment.Center),
            )
            return@BoxWithConstraints
        }

        if (state.hasNoSources && !showShortReelsSection) {
            HomeNoSourcesState(
                hasNoRepos = state.hasNoRepos,
                onOpenSettings = onOpenSettings,
                onInstallExtensions = onInstallExtensions,
                modifier = Modifier.align(Alignment.Center),
            )
            return@BoxWithConstraints
        }

        val isHeroVisible by remember {
            derivedStateOf { listState.firstVisibleItemIndex == 0 }
        }
        val heroCarouselState = rememberHeroCarouselState(
            itemCount = state.feed?.hero?.size ?: 0,
            isVisible = isHeroVisible,
        )

        val reduceMotion = LocalReduceMotion.current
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
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .nestedScroll(nestedScroll)
                    .graphicsLayer {
                        if (!reduceMotion) {
                            translationY = pullToRefreshState.distanceFraction
                                .coerceIn(0f, 1.35f) * 28.dp.toPx()
                        }
                    },
                contentPadding = PaddingValues(bottom = 28.dp + NavOverlayPadding),
                verticalArrangement = Arrangement.spacedBy(26.dp),
            ) {
            if (state.hasNoSources) {
                item(key = "onboarding") {
                    HomeNoSourcesState(
                        hasNoRepos = state.hasNoRepos,
                        onOpenSettings = onOpenSettings,
                        onInstallExtensions = onInstallExtensions,
                        modifier = Modifier
                            .statusBarsPadding()
                            .padding(top = 64.dp),
                    )
                }
            }

            item(key = "hero") {
                val hero = state.feed?.hero
                when {
                    state.isLoading -> HomeHeroSkeleton(viewportHeight = viewportHeight)
                    !hero.isNullOrEmpty() -> HomeHeroSection(
                        items = hero,
                        onOpen = onPlayAnime,
                        onMoreInfo = onOpenAnime,
                        viewportHeight = viewportHeight,
                        carouselState = heroCarouselState,
                    )
                }
            }

            // Disney+ style Source Hub strip
            if (!state.isLoading && filterableSources.size >= 2) {
                item(key = "source-quick-strip") {
                    HomeSourceHubStrip(
                        sources = filterableSources,
                        selectedSourceId = activeFilterId,
                        horizontalPadding = sectionPadding,
                        onSelect = viewModel::selectSourceFilter,
                    )
                }
            }

            if (personal.continueWatching.isNotEmpty() && activeFilterId == null) {
                item(key = "continue") {
                    ContinueWatchingSection(
                        entries = personal.continueWatching,
                        horizontalPadding = sectionPadding,
                        onResume = onResume,
                        onRemove = { viewModel.removeFromHistory(it.key) },
                    )
                }
            }

            if (activeFilterId == null) {
                state.feed?.featured?.takeIf { it.isNotEmpty() }?.let { featured ->
                    item(key = "featured") {
                        WbShelfSection(
                            title = stringResource(R.string.section_featured),
                            items = featured,
                            key = { it.key },
                            horizontalPadding = sectionPadding,
                            itemSpacing = 12.dp,
                        ) { card ->
                            FeaturedCard(card = card, onClick = { onOpenAnime(card) })
                        }
                    }
                }
            }

            if (showShortReelsSection && activeFilterId == null) {
                item(key = "short-reels") {
                    PhoneShortReelsSection(
                        sources = shortReelsSources,
                        titles = phoneRows.shortReels,
                        horizontalPadding = sectionPadding,
                        hasRepositories = !state.hasNoRepos,
                        onManageExtensions = if (state.hasNoRepos) onOpenSettings else onInstallExtensions,
                        onBrowseSource = onBrowseSource,
                        onOpenAnime = onOpenAnime,
                    )
                }
            }

            if (personal.myList.isNotEmpty() && activeFilterId == null) {
                item(key = "mylist") {
                    WbShelfSection(
                        title = stringResource(R.string.section_my_list),
                        items = personal.myList,
                        key = { it.key },
                        horizontalPadding = sectionPadding,
                    ) { entry ->
                        WbPosterCard(
                            card = entry.toCard(),
                            subtitle = entry.sourceName,
                            sharedElementKey = "poster-${entry.key}",
                            onClick = { onOpenSaved(entry) },
                            onLongClick = { viewModel.removeFromWatchlist(entry) },
                        )
                    }
                }
            }

            // Clean uniform editorial shelves (no giant Top-10 rank numerals)
            if (state.isLoading) {
                items(3, key = { "skeleton-$it" }) {
                    WbSkeletonRow(horizontalPadding = sectionPadding)
                }
            } else {
                itemsIndexed(
                    items = visibleSourceRows,
                    key = { _, row -> "row-${row.sourceId}-${row.title}" },
                ) { _, row ->
                    val source = sourceById[row.sourceId]
                    WbShelfSection(
                        title = row.title,
                        items = row.items,
                        key = { it.key },
                        horizontalPadding = sectionPadding,
                        leadingContent = source?.let { { HomeSourceBadgeIcon(source = it) } },
                        onViewAll = { onBrowseSource(row.sourceId, row.sourceName) },
                    ) { card ->
                        WbPosterCard(
                            card = card,
                            sharedElementKey = "poster-${card.key}",
                            onClick = { onOpenAnime(card) },
                        )
                    }
                }

                activeFilterId?.let { filteredId ->
                    val filteredSource = filterableSources.firstOrNull { it.id == filteredId }
                    if (filteredSource != null) {
                        item(key = "browse-filtered-cta") {
                            HomeFilteredBrowseCard(
                                source = filteredSource,
                                onBrowse = { onBrowseSource(filteredSource.id, filteredSource.name) },
                                onReset = { viewModel.selectSourceFilter(null) },
                                modifier = Modifier.padding(horizontal = sectionPadding),
                            )
                        }
                    }
                }
            }

            state.errorMessage?.takeIf { state.feed == null }?.let { message ->
                item(key = "error") {
                    WbEmptyState(
                        title = stringResource(R.string.error_generic),
                        body = message,
                        actionLabel = stringResource(R.string.action_retry),
                        onAction = { viewModel.load(refresh = true) },
                    )
                }
            }
        }
        }

        HomeTopBarOverlay(
            solidBackdrop = isScrolledPastHero || state.hasNoSources,
            horizontalPadding = sectionPadding,
            onOpenExtensions = if (state.hasNoRepos) onOpenSettings else onInstallExtensions,
            onOpenSearch = onOpenSearch,
            extensionUpdateCount = extensionUpdateCount,
            modifier = Modifier.align(Alignment.TopCenter),
        )
    }
}

@Composable
internal fun HomePullRefreshIndicator(
    state: PullToRefreshState,
    isRefreshing: Boolean,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.wb
    val reduceMotion = LocalReduceMotion.current
    val fraction = state.distanceFraction.coerceIn(0f, 1.35f)
    if (!isRefreshing && fraction <= 0.02f) return

    val targetScale = when {
        isRefreshing -> 1f
        fraction >= 1f -> 1.08f
        else -> lerp(0.55f, 1f, fraction.coerceIn(0f, 1f))
    }
    val animatedScale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = if (reduceMotion) {
            tween(0)
        } else {
            spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)
        },
        label = "pullRefreshScale",
    )
    val animatedAlpha by animateFloatAsState(
        targetValue = if (isRefreshing) 1f else (fraction * 1.4f).coerceIn(0f, 1f),
        animationSpec = tween(if (reduceMotion) 0 else 140),
        label = "pullRefreshAlpha",
    )
    val offsetY = lerp(-20f, 8f, if (isRefreshing) 1f else fraction.coerceIn(0f, 1f))

    val infiniteTransition = rememberInfiniteTransition(label = "pullRefreshSpin")
    val spinAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = LinearEasing),
        ),
        label = "pullRefreshAngle",
    )
    val breathingSweep by infiniteTransition.animateFloat(
        initialValue = 70f,
        targetValue = 260f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 680, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pullRefreshSweep",
    )

    val trackColor = tokens.colors.borderSubtle
    val accentColor = tokens.colors.accent

    Box(
        modifier = modifier
            .graphicsLayer {
                translationY = offsetY.dp.toPx()
                scaleX = animatedScale
                scaleY = animatedScale
                alpha = animatedAlpha
            }
            .size(44.dp)
            .shadow(8.dp, CircleShape, clip = false)
            .clip(CircleShape)
            .background(tokens.colors.surfaceElevated)
            .border(1.dp, tokens.colors.borderDefault, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(24.dp)) {
            val strokePx = 2.6.dp.toPx()
            val stroke = Stroke(width = strokePx, cap = StrokeCap.Round)
            drawCircle(
                color = if (isRefreshing) accentColor.copy(alpha = 0.20f) else trackColor,
                style = Stroke(width = strokePx),
            )
            if (isRefreshing) {
                drawArc(
                    color = accentColor,
                    startAngle = spinAngle,
                    sweepAngle = breathingSweep,
                    useCenter = false,
                    style = stroke,
                )
            } else {
                val progress = fraction.coerceIn(0f, 1f)
                drawArc(
                    color = accentColor,
                    startAngle = -90f + progress * 180f,
                    sweepAngle = progress * 300f,
                    useCenter = false,
                    style = stroke,
                )
            }
        }
    }
}

@Composable
internal fun HomeTopBarOverlay(
    solidBackdrop: Boolean,
    horizontalPadding: Dp,
    onOpenExtensions: () -> Unit,
    onOpenSearch: (() -> Unit)? = null,
    extensionUpdateCount: Int = 0,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.wb
    val reduceMotion = LocalReduceMotion.current
    val scrimProgress by animateFloatAsState(
        targetValue = if (solidBackdrop) 1f else 0f,
        animationSpec = WbMotion.orSnap(reduceMotion, WbMotion.defaultEffects()),
        label = "homeTopBarScrim",
    )
    val bg = tokens.colors.background
    val topAlpha = lerp(0.68f, 0.96f, scrimProgress)
    val midAlpha = lerp(0.32f, 0.80f, scrimProgress)
    val lowAlpha = lerp(0.08f, 0.42f, scrimProgress)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    0.00f to bg.copy(alpha = topAlpha),
                    0.50f to bg.copy(alpha = midAlpha),
                    0.78f to bg.copy(alpha = lowAlpha),
                    1.00f to Color.Transparent,
                ),
            )
            .statusBarsPadding()
            .padding(
                start = horizontalPadding,
                end = (horizontalPadding - 8.dp).coerceAtLeast(8.dp),
                top = 8.dp,
                bottom = 26.dp,
            ),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_watchbox_brand),
                    contentDescription = null,
                    modifier = Modifier.size(26.dp),
                )
                Text(
                    text = "WATCHBOX",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 15.sp,
                        letterSpacing = 4.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    color = tokens.colors.textPrimary,
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (onOpenSearch != null) {
                    WbGlassIconButton(
                        icon = Icons.Rounded.Search,
                        contentDescription = stringResource(R.string.nav_search),
                        onClick = onOpenSearch,
                        frameless = true,
                    )
                }

                Box(contentAlignment = Alignment.Center) {
                    WbGlassIconButton(
                        icon = Icons.Rounded.Extension,
                        contentDescription = stringResource(R.string.title_extensions),
                        onClick = onOpenExtensions,
                        frameless = true,
                    )
                    NavigationUpdateBadge(
                        count = extensionUpdateCount,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 6.dp, end = 6.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeSourceHubStrip(
    sources: List<SourceEntry>,
    selectedSourceId: Long?,
    horizontalPadding: Dp,
    onSelect: (Long?) -> Unit,
) {
    val tokens = MaterialTheme.wb
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = stringResource(R.string.home_sources_heading),
            style = MaterialTheme.typography.titleMedium.copy(
                fontSize = 18.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.2).sp,
            ),
            color = tokens.colors.textPrimary,
            modifier = Modifier.padding(horizontal = horizontalPadding),
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = horizontalPadding),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "filter-all") {
                WbSourceHubTile(
                    label = "All",
                    selected = selectedSourceId == null,
                    onClick = { onSelect(null) },
                    leading = { tint ->
                        Icon(
                            imageVector = Icons.Rounded.Apps,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                )
            }

            items(items = sources, key = { "filter-${it.id}" }) { source ->
                WbSourceHubTile(
                    label = source.name,
                    selected = selectedSourceId == source.id,
                    onClick = { onSelect(source.id) },
                    leading = {
                        ExtensionIconSlot(
                            drawable = source.icon,
                            iconUrl = null,
                            modifier = Modifier
                                .size(18.dp)
                                .clip(RoundedCornerShape(4.dp)),
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun HomeSourceBadgeIcon(source: SourceEntry) {
    ExtensionIconSlot(
        drawable = source.icon,
        iconUrl = null,
        modifier = Modifier
            .size(22.dp)
            .clip(RoundedCornerShape(6.dp)),
    )
}

@Composable
private fun HomeFilteredBrowseCard(
    source: SourceEntry,
    onBrowse: () -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.wb
    val cardShape = RoundedCornerShape(16.dp)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(tokens.colors.surfaceContainerLow)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            HomeSourceBadgeIcon(source = source)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Explore all of ${source.name}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = tokens.colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "Browse Popular, Latest & filters",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WbGlassButton(
                label = "All Hubs",
                onClick = onReset,
                modifier = Modifier.weight(1f),
            )
            WbPillButton(
                label = "Browse Catalog",
                onClick = onBrowse,
                leadingIcon = {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = tokens.colors.heroOnPrimaryCta,
                        modifier = Modifier.size(18.dp),
                    )
                },
                modifier = Modifier.weight(1.3f),
            )
        }
    }
}

@Composable
private fun HomeNoSourcesState(
    hasNoRepos: Boolean,
    onOpenSettings: () -> Unit,
    onInstallExtensions: () -> Unit,
    modifier: Modifier = Modifier,
) {
    WbEmptyState(
        title = stringResource(
            if (hasNoRepos) R.string.empty_no_repos_title else R.string.empty_no_sources_title,
        ),
        body = stringResource(
            if (hasNoRepos) R.string.empty_no_repos_body else R.string.empty_no_sources_body,
        ),
        actionLabel = stringResource(
            if (hasNoRepos) R.string.action_add_repository else R.string.action_browse_extensions,
        ),
        onAction = if (hasNoRepos) onOpenSettings else onInstallExtensions,
        modifier = modifier,
    )
}

@Composable
internal fun ContinueWatchingSection(
    entries: List<WatchHistoryEntry>,
    horizontalPadding: Dp,
    onResume: (WatchHistoryEntry) -> Unit,
    onRemove: (WatchHistoryEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(PosterMetrics.HeaderGap),
    ) {
        WbShelfHeader(
            title = stringResource(R.string.section_continue_watching),
            modifier = Modifier.padding(horizontal = horizontalPadding),
        )

        LazyRow(
            contentPadding = PaddingValues(horizontal = horizontalPadding),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(items = entries, key = { it.key }) { entry ->
                WbContinueCard(
                    entry = entry,
                    onClick = { onResume(entry) },
                    onLongClick = { onRemove(entry) },
                )
            }
        }
    }
}

private fun WatchlistEntry.toCard(): AnimeCard = AnimeCard(
    sourceId = sourceId,
    url = animeUrl,
    title = title,
    posterUrl = posterUrl,
    sourceName = sourceName,
)
