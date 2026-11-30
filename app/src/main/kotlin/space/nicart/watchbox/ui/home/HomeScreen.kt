package space.nicart.watchbox.ui.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import space.nicart.watchbox.R
import space.nicart.watchbox.core.ui.wb
import space.nicart.watchbox.data.local.WatchHistoryEntry
import space.nicart.watchbox.data.local.WatchlistEntry
import space.nicart.watchbox.domain.AnimeCard
import space.nicart.watchbox.ui.browse.SourceEntry
import space.nicart.watchbox.ui.components.NavOverlayPadding
import space.nicart.watchbox.ui.components.PosterMetrics
import space.nicart.watchbox.ui.components.WbAsyncImage
import space.nicart.watchbox.ui.components.WbEmptyState
import space.nicart.watchbox.ui.components.WbPosterCard
import space.nicart.watchbox.ui.components.WbProgressBar
import space.nicart.watchbox.ui.components.WbShelfHeader
import space.nicart.watchbox.ui.components.WbShelfSection
import space.nicart.watchbox.ui.components.WbSkeletonRow
import space.nicart.watchbox.ui.components.sectionHorizontalPadding
import space.nicart.watchbox.ui.extensions.ExtensionIconSlot
import space.nicart.watchbox.ui.navigation.WbNavBarScrollState
import kotlin.math.roundToInt

/**
 * Mobile & wide-tablet Home.
 *
 * Edge-to-edge cinema spotlight hero paired with a floating scroll-aware WatchBox top bar,
 * interactive source quick-filter strip, rich landscape Continue Watching cards, Featured
 * spotlight cards, My List, Short/Reels, and extension-badged source catalogue shelves.
 */
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onOpenAnime: (AnimeCard) -> Unit,
    /** Hero primary action: open the title and start playing it. */
    onPlayAnime: (AnimeCard) -> Unit = onOpenAnime,
    onResume: (WatchHistoryEntry) -> Unit,
    onOpenSaved: (WatchlistEntry) -> Unit,
    onBrowseSource: (sourceId: Long, sourceName: String) -> Unit,
    onInstallExtensions: () -> Unit,
    /** Opens Settings, where repositories are managed. */
    onOpenSettings: () -> Unit,
    onOpenShortReels: () -> Unit,
    navScrollState: WbNavBarScrollState,
    modifier: Modifier = Modifier,
    showShortReelsSection: Boolean = false,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val personal by viewModel.personal.collectAsStateWithLifecycle()
    val shortReelsSources by viewModel.shortReelsSources.collectAsStateWithLifecycle()
    val installedSources by viewModel.installedSources.collectAsStateWithLifecycle()
    val selectedSourceId by viewModel.selectedSourceId.collectAsStateWithLifecycle()

    val phoneRows = remember(state.feed?.rows, shortReelsSources) {
        phoneHomeRows(state.feed?.rows.orEmpty(), shortReelsSources)
    }
    val allSourceRows = if (showShortReelsSection) phoneRows.standard else state.feed?.rows.orEmpty()
    val sourceById = remember(installedSources) { installedSources.associateBy { it.id } }

    // Keep the quick filter valid if the user uninstalls the filtered source.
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

    // Drive the nav-dock collapse from this list's scroll delta.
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

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(nestedScroll),
            contentPadding = PaddingValues(bottom = 24.dp + NavOverlayPadding),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            if (state.hasNoSources) {
                item(key = "onboarding") {
                    HomeNoSourcesState(
                        hasNoRepos = state.hasNoRepos,
                        onOpenSettings = onOpenSettings,
                        onInstallExtensions = onInstallExtensions,
                        modifier = Modifier
                            .statusBarsPadding()
                            .padding(top = 56.dp),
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
                    )
                }
            }

            // Quick source filter strip for instant jump/filtering across installed extensions.
            if (!state.isLoading && filterableSources.size >= 2) {
                item(key = "source-quick-strip") {
                    HomeSourceQuickStrip(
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
                            badge = "${featured.size}",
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
                        badge = "${personal.myList.size}",
                        items = personal.myList,
                        key = { it.key },
                        horizontalPadding = sectionPadding,
                    ) { entry ->
                        WbPosterCard(
                            card = entry.toCard(),
                            subtitle = entry.sourceName,
                            onClick = { onOpenSaved(entry) },
                            onLongClick = { viewModel.removeFromWatchlist(entry) },
                        )
                    }
                }
            }

            if (state.isLoading) {
                items(3, key = { "skeleton-$it" }) {
                    WbSkeletonRow(horizontalPadding = sectionPadding)
                }
            } else {
                visibleSourceRows.forEach { row ->
                    item(key = "row-${row.sourceId}-${row.title}") {
                        val source = sourceById[row.sourceId]
                        WbShelfSection(
                            title = row.title,
                            badge = "${row.items.size}",
                            leadingContent = if (source != null) {
                                { HomeSourceBadgeIcon(source = source) }
                            } else {
                                null
                            },
                            items = row.items,
                            key = { it.key },
                            horizontalPadding = sectionPadding,
                            onViewAll = { onBrowseSource(row.sourceId, row.sourceName) },
                        ) { card ->
                            WbPosterCard(card = card, onClick = { onOpenAnime(card) })
                        }
                    }
                }

                // When filtered to one source, surface a clean one-tap banner to open its full catalogue.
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

        // Floating top bar over the hero with brand mark, refresh action, and extensions shortcut.
        HomeTopBarOverlay(
            solidBackdrop = isScrolledPastHero || state.hasNoSources,
            isRefreshing = state.isRefreshing,
            horizontalPadding = sectionPadding,
            onRefresh = { viewModel.load(refresh = true) },
            onOpenExtensions = if (state.hasNoRepos) onOpenSettings else onInstallExtensions,
            modifier = Modifier.align(Alignment.TopCenter),
        )
    }
}

@Composable
private fun HomeTopBarOverlay(
    solidBackdrop: Boolean,
    isRefreshing: Boolean,
    horizontalPadding: Dp,
    onRefresh: () -> Unit,
    onOpenExtensions: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.wb
    val topAlpha by animateFloatAsState(
        targetValue = if (solidBackdrop) 0.88f else 0.56f,
        animationSpec = tween(220),
        label = "homeTopBarTopAlpha",
    )
    val midAlpha by animateFloatAsState(
        targetValue = if (solidBackdrop) 0.56f else 0.22f,
        animationSpec = tween(220),
        label = "homeTopBarMidAlpha",
    )
    val emblemShape = RoundedCornerShape(9.dp)
    val actionShape = RoundedCornerShape(10.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    0.0f to tokens.colors.background.copy(alpha = topAlpha),
                    0.62f to tokens.colors.background.copy(alpha = midAlpha),
                    1.0f to Color.Transparent,
                ),
            )
            .statusBarsPadding()
            .padding(
                start = horizontalPadding,
                end = horizontalPadding,
                top = 10.dp,
                bottom = 22.dp,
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
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(34.dp),
                )

                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.3).sp,
                    color = tokens.colors.textPrimary,
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(actionShape)
                        .background(Color.Black.copy(alpha = 0.52f))
                        .border(1.dp, Color.White.copy(alpha = 0.16f), actionShape)
                        .clickable(enabled = !isRefreshing, onClick = onRefresh),
                    contentAlignment = Alignment.Center,
                ) {
                    if (isRefreshing) {
                        CircularProgressIndicator(
                            color = tokens.colors.accent,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = stringResource(R.string.extensions_refresh),
                            tint = tokens.colors.textPrimary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(actionShape)
                        .background(Color.Black.copy(alpha = 0.52f))
                        .border(1.dp, Color.White.copy(alpha = 0.16f), actionShape)
                        .clickable(onClick = onOpenExtensions),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Extension,
                        contentDescription = stringResource(R.string.title_extensions),
                        tint = tokens.colors.textPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeSourceQuickStrip(
    sources: List<SourceEntry>,
    selectedSourceId: Long?,
    horizontalPadding: Dp,
    onSelect: (Long?) -> Unit,
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = horizontalPadding),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "filter-all") {
            HomeSourceFilterChip(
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
            HomeSourceFilterChip(
                label = source.name,
                selected = selectedSourceId == source.id,
                onClick = { onSelect(source.id) },
                leading = {
                    ExtensionIconSlot(
                        drawable = source.icon,
                        iconUrl = null,
                        modifier = Modifier.size(18.dp),
                    )
                },
            )
        }
    }
}

@Composable
private fun HomeSourceFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    leading: @Composable (Color) -> Unit,
) {
    val tokens = MaterialTheme.wb
    val chipShape = RoundedCornerShape(10.dp)

    val bg by animateColorAsState(
        targetValue = if (selected) tokens.colors.accent.copy(alpha = 0.18f) else tokens.colors.surfaceCard,
        animationSpec = tween(160),
        label = "sourceChipBg",
    )
    val border by animateColorAsState(
        targetValue = if (selected) tokens.colors.accent.copy(alpha = 0.45f) else tokens.colors.borderSubtle,
        animationSpec = tween(160),
        label = "sourceChipBorder",
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) tokens.colors.accent else tokens.colors.textSecondary,
        animationSpec = tween(160),
        label = "sourceChipContent",
    )

    Row(
        modifier = Modifier
            .clip(chipShape)
            .background(bg)
            .border(1.dp, border, chipShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        leading(contentColor)
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) tokens.colors.textPrimary else tokens.colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun HomeSourceBadgeIcon(source: SourceEntry) {
    val tokens = MaterialTheme.wb
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier = Modifier
            .size(26.dp)
            .clip(shape)
            .background(tokens.colors.surfaceCard)
            .border(1.dp, tokens.colors.borderSubtle, shape),
        contentAlignment = Alignment.Center,
    ) {
        ExtensionIconSlot(
            drawable = source.icon,
            iconUrl = null,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun HomeFilteredBrowseCard(
    source: SourceEntry,
    onBrowse: () -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.wb
    val cardShape = RoundedCornerShape(14.dp)
    val buttonShape = RoundedCornerShape(10.dp)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(tokens.colors.surfaceCard)
            .border(1.dp, tokens.colors.borderSubtle, cardShape)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        HomeSourceBadgeIcon(source = source)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Explore all of ${source.name}",
                style = MaterialTheme.typography.titleSmall,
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
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                modifier = Modifier
                    .clip(buttonShape)
                    .background(tokens.colors.surfaceElevated)
                    .border(1.dp, tokens.colors.borderSubtle, buttonShape)
                    .clickable(onClick = onReset)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            ) {
                Text(
                    text = "All",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.colors.textSecondary,
                )
            }
            Row(
                modifier = Modifier
                    .clip(buttonShape)
                    .background(tokens.colors.accent)
                    .clickable(onClick = onBrowse)
                    .padding(start = 11.dp, end = 7.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "Browse",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = tokens.colors.onAccent,
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = tokens.colors.onAccent,
                    modifier = Modifier.size(16.dp),
                )
            }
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

/**
 * Revamped Continue Watching rail: landscape cinema resume cards with episode badge,
 * watched percentage tag, accent Play tile, and progress bar.
 */
@Composable
private fun ContinueWatchingSection(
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
            badge = "${entries.size}",
            modifier = Modifier.padding(horizontal = horizontalPadding),
        )

        LazyRow(
            contentPadding = PaddingValues(horizontal = horizontalPadding),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(items = entries, key = { it.key }) { entry ->
                ContinueWatchingCard(
                    entry = entry,
                    onClick = { onResume(entry) },
                    onLongClick = { onRemove(entry) },
                )
            }
        }
    }
}

@Composable
private fun ContinueWatchingCard(
    entry: WatchHistoryEntry,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val tokens = MaterialTheme.wb
    val cardWidth = PosterMetrics.LandscapeWidth * 1.22f
    val cardHeight = cardWidth / PosterMetrics.LANDSCAPE_ASPECT
    val cardShape = RoundedCornerShape(14.dp)
    val badgeShape = RoundedCornerShape(6.dp)
    val percent = (entry.progress * 100f).roundToInt().coerceIn(1, 99)

    Column(
        modifier = Modifier.width(cardWidth),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(cardHeight)
                .clip(cardShape)
                .background(tokens.colors.surfaceCard)
                .border(1.dp, tokens.colors.borderSubtle, cardShape)
                .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        ) {
            WbAsyncImage(
                url = entry.posterUrl,
                contentDescription = entry.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                fallbackLabel = entry.title,
            )

            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(cardHeight * 0.58f)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.88f)),
                        ),
                    ),
            )

            // Top-start episode tag
            entry.episodeLabel.takeIf { it.isNotBlank() }?.let { label ->
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .clip(badgeShape)
                        .background(Color.Black.copy(alpha = 0.72f))
                        .border(1.dp, Color.White.copy(alpha = 0.14f), badgeShape)
                        .padding(horizontal = 7.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = label,
                        fontSize = 10.sp,
                        lineHeight = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Top-end percent badge
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .clip(badgeShape)
                    .background(Color.Black.copy(alpha = 0.72f))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), badgeShape)
                    .padding(horizontal = 6.dp, vertical = 3.dp),
            ) {
                Text(
                    text = "$percent%",
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = tokens.colors.accent,
                    maxLines = 1,
                )
            }

            // Bottom progress strip + crisp accent Play tile
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = entry.sourceName.ifBlank { "Resume" },
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.82f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(tokens.colors.accent),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = stringResource(R.string.action_play),
                            tint = tokens.colors.onAccent,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                WbProgressBar(progress = entry.progress, modifier = Modifier.fillMaxWidth())
            }
        }

        Text(
            text = entry.title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = tokens.colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun WatchlistEntry.toCard(): AnimeCard = AnimeCard(
    sourceId = sourceId,
    url = animeUrl,
    title = title,
    posterUrl = posterUrl,
    sourceName = sourceName,
)
