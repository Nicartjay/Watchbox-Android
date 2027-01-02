package space.nicart.watchbox.ui.browse

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FeaturedPlayList
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import space.nicart.watchbox.R
import space.nicart.watchbox.core.ui.LocalLayoutMetrics
import space.nicart.watchbox.core.ui.LocalPosterScale
import space.nicart.watchbox.core.ui.LocalReduceMotion
import space.nicart.watchbox.core.ui.TvStableBringIntoViewSpec
import space.nicart.watchbox.core.ui.WbMotion
import space.nicart.watchbox.core.ui.adaptiveFocus
import space.nicart.watchbox.core.ui.adaptiveTextFocus
import space.nicart.watchbox.core.ui.cinemaPressScale
import space.nicart.watchbox.core.ui.rememberFocusInteraction
import space.nicart.watchbox.core.ui.wb
import space.nicart.watchbox.core.ui.wbType
import space.nicart.watchbox.data.remote.DesktopScheduleDay
import space.nicart.watchbox.data.remote.DesktopScheduleSlot
import space.nicart.watchbox.data.remote.MDBLIST_PREFERENCES_URL
import space.nicart.watchbox.data.remote.MdbListMeta
import space.nicart.watchbox.data.remote.TMDB_ALL_GENRES
import space.nicart.watchbox.data.remote.TMDB_BROWSE_LISTS
import space.nicart.watchbox.data.remote.TMDB_CERTIFICATIONS
import space.nicart.watchbox.data.remote.TMDB_FILTER_LANGUAGES
import space.nicart.watchbox.data.remote.TMDB_FILTER_REGIONS
import space.nicart.watchbox.data.remote.TMDB_FILTER_TYPES
import space.nicart.watchbox.data.remote.TMDB_MAX_RATINGS
import space.nicart.watchbox.data.remote.TMDB_MIN_RATINGS
import space.nicart.watchbox.data.remote.TMDB_MIN_VOTES
import space.nicart.watchbox.data.remote.TMDB_MONETIZATION_TYPES
import space.nicart.watchbox.data.remote.TMDB_NETWORKS
import space.nicart.watchbox.data.remote.TMDB_ORIGIN_COUNTRIES
import space.nicart.watchbox.data.remote.TMDB_RELEASE_TYPES
import space.nicart.watchbox.data.remote.TMDB_RUNTIMES
import space.nicart.watchbox.data.remote.TMDB_SERIES_STATUS
import space.nicart.watchbox.data.remote.TMDB_SERIES_TYPES
import space.nicart.watchbox.data.remote.TMDB_SORT_OPTIONS
import space.nicart.watchbox.data.remote.TMDB_WATCH_PROVIDERS
import space.nicart.watchbox.data.remote.TmdbAnimeBrowseTab
import space.nicart.watchbox.data.remote.TmdbBrowseMode
import space.nicart.watchbox.data.remote.TmdbDiscoverFilters
import space.nicart.watchbox.domain.AnimeCard
import space.nicart.watchbox.extension.SourceCollection
import space.nicart.watchbox.ui.components.NavOverlayPadding
import space.nicart.watchbox.ui.components.PosterMetrics
import space.nicart.watchbox.ui.components.WbAsyncImage
import space.nicart.watchbox.ui.components.WbEmptyState
import space.nicart.watchbox.ui.components.WbPillButton
import space.nicart.watchbox.ui.components.WbPosterCard
import space.nicart.watchbox.ui.components.sectionHorizontalPadding
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * TMDB Exclusive Explore screen matching WatchBox Desktop's Browse section (`browse.rs`):
 * - Top-right animated sliding switch separating Movie/TV from Shorts.
 * - Identical upstream APIs to WatchBox Desktop: TMDB (Popular, Latest, Discover),
 *   AniList GraphQL (seasonal anime), Jikan v4 + AniList fallback (Upcoming / Popular /
 *   Top Rated / Movies), and Simkl calendar JSON (TV Schedule & Anime Schedule).
 * - Full TMDB `/discover/{movie|tv}` filter set.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TmdbExploreScreen(
    viewModel: TmdbExploreViewModel,
    onOpenAnime: (AnimeCard) -> Unit,
    shortsContent: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    showShortsSwitch: Boolean = true,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val tokens = MaterialTheme.wb
    val posterScale = LocalPosterScale.current
    var filterSheetOpen by remember { mutableStateOf(false) }

    // Capture the card key opened before leaving for Detail once per mount so clicking a
    // card never fires restoration on exit, while returning via Back restores focus straight
    // onto that exact poster.
    var lastOpenedCardKey by remember(viewModel) { mutableStateOf(viewModel.lastOpenedCardKey) }
    val clearRestoredCard: () -> Unit = remember(viewModel) {
        {
            lastOpenedCardKey = null
            viewModel.clearOpenedCard()
        }
    }
    val openCard: (AnimeCard) -> Unit = remember(viewModel, onOpenAnime) {
        { card ->
            viewModel.rememberOpenedCard(card.key)
            onOpenAnime(card)
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val horizontalPadding = sectionHorizontalPadding(maxWidth)
        val useSideFilterPanel = maxWidth >= 840.dp
        val posterMinWidth = (108f * posterScale).dp.coerceIn(96.dp, 152.dp)

        val isShortsMode = showShortsSwitch && state.collection == SourceCollection.SHORT_REELS

        if (isShortsMode) {
            // Full-bleed Shorts screen behind a softly faded floating Explore + switch header
            Box(modifier = Modifier.fillMaxSize()) {
                shortsContent()

                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                0.00f to Color.Black.copy(alpha = 0.72f),
                                0.65f to Color.Black.copy(alpha = 0.36f),
                                1.00f to Color.Transparent,
                            ),
                        )
                        .statusBarsPadding()
                        .padding(start = horizontalPadding, end = horizontalPadding, top = 12.dp, bottom = 18.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.title_browse),
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        ExploreCollectionSwitch(
                            active = state.collection,
                            onSelect = viewModel::selectCollection,
                        )
                    }
                }
            }
        } else {
            // Subtle atmospheric accent wash at top matching Explore & Home
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
                    .background(
                        Brush.verticalGradient(
                            0f to tokens.colors.accent.copy(alpha = 0.09f),
                            0.6f to tokens.colors.accent.copy(alpha = 0.02f),
                            1f to Color.Transparent,
                        ),
                    ),
            )

            Column(modifier = Modifier.fillMaxSize()) {
                // Top bar: Explore title + sliding Movie/TV | Shorts switch
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(start = horizontalPadding, end = horizontalPadding, top = 12.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = stringResource(R.string.title_browse),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = tokens.colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (showShortsSwitch) {
                        ExploreCollectionSwitch(
                            active = state.collection,
                            onSelect = viewModel::selectCollection,
                        )
                    }
                }

                // WatchBox Desktop Browse mode tab strip: Popular · Latest · TV Schedule · Anime · Discover
                TmdbBrowseModeStrip(
                    selected = state.mode,
                    activeFilterCount = state.activeFilterCount,
                    horizontalPadding = horizontalPadding,
                    onSelect = viewModel::selectMode,
                )

                // Secondary contextual chips
                if (state.mode == TmdbBrowseMode.ANIME) {
                    TmdbAnimeTabChipRow(
                        selected = state.animeTab,
                        horizontalPadding = horizontalPadding,
                        onSelect = viewModel::selectAnimeTab,
                    )
                }

                if (state.isScheduleView && state.scheduleDays.isNotEmpty()) {
                    ScheduleDayChipRow(
                        days = state.scheduleDays,
                        selectedDateIso = state.selectedScheduleDateIso,
                        horizontalPadding = horizontalPadding,
                        onSelect = viewModel::selectScheduleDay,
                    )
                }

                if (state.mode == TmdbBrowseMode.DISCOVER && !useSideFilterPanel) {
                    TmdbMobileFilterTriggerBar(
                        activeCount = state.activeFilterCount,
                        hasUnapplied = state.hasUnappliedChanges,
                        horizontalPadding = horizontalPadding,
                        onOpenFilters = { filterSheetOpen = true },
                        onReset = viewModel::resetFilters,
                    )
                }

                Spacer(Modifier.height(6.dp))

                // Main content: Lists OR Schedule timeline OR Browse/Discover grid (+ right side panel on wide tablets)
                val discoverApplyFocusRequester = remember { FocusRequester() }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .then(
                                if (state.mode == TmdbBrowseMode.DISCOVER && useSideFilterPanel) {
                                    Modifier.focusProperties {
                                        onExit = {
                                            if (requestedFocusDirection == FocusDirection.Right) {
                                                discoverApplyFocusRequester.requestFocus()
                                            }
                                        }
                                    }
                                } else {
                                    Modifier
                                },
                            ),
                    ) {
                        when {
                            state.mode == TmdbBrowseMode.LISTS -> {
                                TmdbMdbListsContent(
                                    state = state,
                                    posterMinWidth = posterMinWidth,
                                    posterWidth = PosterMetrics.Width * posterScale,
                                    horizontalPadding = horizontalPadding,
                                    lastOpenedCardKey = lastOpenedCardKey,
                                    onRestoredCardFocus = clearRestoredCard,
                                    onSaveKey = viewModel::saveMdblistApiKey,
                                    onRetryLists = viewModel::retryMdbLists,
                                    onEnsureRowLoaded = viewModel::ensureMdbRowLoaded,
                                    onOpenList = viewModel::openMdbList,
                                    onCloseOpenList = viewModel::closeOpenMdbList,
                                    onOpenAnime = openCard,
                                )
                            }

                            state.isScheduleView -> {
                                TmdbScheduleTimeline(
                                    state = state,
                                    horizontalPadding = horizontalPadding,
                                    lastOpenedCardKey = lastOpenedCardKey,
                                    onRestoredCardFocus = clearRestoredCard,
                                    onOpenAnime = openCard,
                                    onRetry = viewModel::retry,
                                )
                            }

                            else -> {
                                TmdbExploreResultsGrid(
                                    state = state,
                                    posterMinWidth = posterMinWidth,
                                    horizontalPadding = horizontalPadding,
                                    lastOpenedCardKey = lastOpenedCardKey,
                                    onRestoredCardFocus = clearRestoredCard,
                                    onOpenAnime = openCard,
                                    onLoadMore = viewModel::loadNextPage,
                                    onRetry = viewModel::retry,
                                )
                            }
                        }
                    }

                    if (state.mode == TmdbBrowseMode.DISCOVER && useSideFilterPanel) {
                        HorizontalDivider(
                            color = tokens.colors.borderSubtle,
                            modifier = Modifier
                                .fillMaxHeight()
                                .width(1.dp),
                        )
                        TmdbDiscoverFilterPanel(
                            draft = state.draftFilters,
                            applied = state.appliedFilters,
                            onUpdateDraft = viewModel::updateDraftFilters,
                            onApply = viewModel::applyFilters,
                            onReset = viewModel::resetFilters,
                            applyFocusRequester = discoverApplyFocusRequester,
                            modifier = Modifier
                                .width(310.dp)
                                .fillMaxHeight()
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }

        if (filterSheetOpen && !useSideFilterPanel) {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ModalBottomSheet(
                onDismissRequest = { filterSheetOpen = false },
                sheetState = sheetState,
                containerColor = tokens.colors.surface,
                contentColor = tokens.colors.textPrimary,
            ) {
                TmdbDiscoverFilterPanel(
                    draft = state.draftFilters,
                    applied = state.appliedFilters,
                    onUpdateDraft = viewModel::updateDraftFilters,
                    onApply = {
                        viewModel.applyFilters()
                        filterSheetOpen = false
                    },
                    onReset = viewModel::resetFilters,
                    onClose = { filterSheetOpen = false },
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(0.88f)
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp),
                )
            }
        }
    }
}

@Composable
private fun ExploreCollectionSwitch(
    active: SourceCollection,
    onSelect: (SourceCollection) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.wb
    val reduceMotion = LocalReduceMotion.current
    val pillShape = RoundedCornerShape(999.dp)
    val slideFraction by animateFloatAsState(
        targetValue = if (active == SourceCollection.SHORT_REELS) 1f else 0f,
        animationSpec = if (reduceMotion) {
            tween(0)
        } else {
            spring(
                dampingRatio = Spring.DampingRatioLowBouncy,
                stiffness = Spring.StiffnessMediumLow,
            )
        },
        label = "exploreSwitchSlide",
    )

    Box(
        modifier = modifier
            .clip(pillShape)
            .background(tokens.colors.surfaceContainerHigh)
            .border(1.dp, tokens.colors.borderSubtle, pillShape)
            .padding(3.dp),
    ) {
        Layout(
            content = {
                Box(
                    modifier = Modifier
                        .clip(pillShape)
                        .background(tokens.colors.accent),
                )
                ExploreCollectionSegment(
                    icon = Icons.Rounded.Movie,
                    label = stringResource(R.string.search_mode_movies_tv),
                    selected = active != SourceCollection.SHORT_REELS,
                    onClick = { onSelect(SourceCollection.STANDARD) },
                )
                ExploreCollectionSegment(
                    icon = Icons.Rounded.SmartDisplay,
                    label = stringResource(R.string.search_mode_shorts),
                    selected = active == SourceCollection.SHORT_REELS,
                    onClick = { onSelect(SourceCollection.SHORT_REELS) },
                )
            },
        ) { measurables, constraints ->
            val gapPx = 2.dp.roundToPx()
            val loose = constraints.copy(minWidth = 0, minHeight = 0)
            val leftIntrinsic = measurables[1].maxIntrinsicWidth(Int.MAX_VALUE)
            val rightIntrinsic = measurables[2].maxIntrinsicWidth(Int.MAX_VALUE)
            val segmentWidth = maxOf(leftIntrinsic, rightIntrinsic)

            val leftPlaceable = measurables[1].measure(
                loose.copy(minWidth = segmentWidth, maxWidth = segmentWidth),
            )
            val rightPlaceable = measurables[2].measure(
                loose.copy(minWidth = segmentWidth, maxWidth = segmentWidth),
            )
            val segmentHeight = maxOf(leftPlaceable.height, rightPlaceable.height)
            val thumbPlaceable = measurables[0].measure(
                Constraints.fixed(segmentWidth, segmentHeight),
            )

            val totalWidth = segmentWidth * 2 + gapPx
            layout(totalWidth, segmentHeight) {
                val thumbX = (slideFraction * (segmentWidth + gapPx)).roundToInt()
                thumbPlaceable.placeRelative(thumbX, 0)
                leftPlaceable.placeRelative(0, (segmentHeight - leftPlaceable.height) / 2)
                rightPlaceable.placeRelative(
                    segmentWidth + gapPx,
                    (segmentHeight - rightPlaceable.height) / 2,
                )
            }
        }
    }
}

@Composable
private fun ExploreCollectionSegment(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val tokens = MaterialTheme.wb
    val reduceMotion = LocalReduceMotion.current
    val interaction = rememberFocusInteraction()
    val segmentShape = RoundedCornerShape(999.dp)

    val contentTint by animateColorAsState(
        targetValue = if (selected) tokens.colors.onAccent else tokens.colors.textSecondary,
        animationSpec = WbMotion.orSnap(reduceMotion, WbMotion.fastEffects()),
        label = "exploreSegmentTint",
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
        modifier = Modifier
            .adaptiveFocus(interaction, segmentShape, scale = false)
            .clip(segmentShape)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(horizontal = 11.dp, vertical = 6.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentTint,
            modifier = Modifier.size(15.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = contentTint,
            maxLines = 1,
        )
    }
}

@Composable
private fun TmdbBrowseModeStrip(
    selected: TmdbBrowseMode,
    activeFilterCount: Int,
    horizontalPadding: Dp,
    onSelect: (TmdbBrowseMode) -> Unit,
) {
    val tokens = MaterialTheme.wb
    val modes = listOf(
        Triple(TmdbBrowseMode.POPULAR, Icons.Rounded.LocalFireDepartment, stringResource(R.string.tmdb_explore_tab_popular)),
        Triple(TmdbBrowseMode.LATEST, Icons.Rounded.AutoAwesome, stringResource(R.string.tmdb_explore_tab_latest)),
        Triple(TmdbBrowseMode.ANIME, Icons.Rounded.Animation, stringResource(R.string.tmdb_explore_tab_anime)),
        Triple(TmdbBrowseMode.LISTS, Icons.AutoMirrored.Rounded.FeaturedPlayList, stringResource(R.string.tmdb_explore_tab_lists)),
        Triple(TmdbBrowseMode.DISCOVER, Icons.Rounded.Tune, stringResource(R.string.tmdb_explore_tab_discover)),
    )

    Column(modifier = Modifier.fillMaxWidth()) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = horizontalPadding),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            items(modes, key = { it.first.name }) { (mode, icon, label) ->
                val isSelected = mode == selected
                val interaction = rememberFocusInteraction()
                val textColor = if (isSelected) tokens.colors.textPrimary else tokens.colors.textMuted
                val iconColor = if (isSelected) tokens.colors.accent else tokens.colors.textMuted
                val displayLabel = if (mode == TmdbBrowseMode.DISCOVER && activeFilterCount > 0) {
                    "$label ($activeFilterCount)"
                } else {
                    label
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .adaptiveTextFocus(interaction, RoundedCornerShape(999.dp))
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(
                            interactionSource = interaction,
                            indication = LocalIndication.current,
                            onClick = { onSelect(mode) },
                        )
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(vertical = 2.dp),
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = iconColor,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = displayLabel,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontSize = 14.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            ),
                            color = textColor,
                            maxLines = 1,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .width(if (isSelected) 32.dp else 0.dp)
                            .height(2.5.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (isSelected) tokens.colors.accent else Color.Transparent),
                    )
                }
            }
        }
        HorizontalDivider(color = tokens.colors.borderSubtle.copy(alpha = 0.55f))
    }
}

@Composable
private fun TmdbAnimeTabChipRow(
    selected: TmdbAnimeBrowseTab,
    horizontalPadding: Dp,
    onSelect: (TmdbAnimeBrowseTab) -> Unit,
) {
    val tokens = MaterialTheme.wb
    val tabs = remember { TmdbAnimeBrowseTab.all() }
    Column(modifier = Modifier.fillMaxWidth()) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = horizontalPadding),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            items(tabs, key = { it.toString() }) { tab ->
                val isSelected = tab == selected
                val interaction = rememberFocusInteraction()
                val label = when (tab) {
                    TmdbAnimeBrowseTab.Schedule -> stringResource(R.string.tmdb_explore_anime_schedule)
                    is TmdbAnimeBrowseTab.Season -> tab.resolve().label
                    TmdbAnimeBrowseTab.Upcoming -> stringResource(R.string.tmdb_explore_anime_upcoming)
                    TmdbAnimeBrowseTab.Popular -> stringResource(R.string.tmdb_explore_anime_popular)
                    TmdbAnimeBrowseTab.TopRated -> stringResource(R.string.tmdb_explore_anime_top_rated)
                    TmdbAnimeBrowseTab.TopMovies -> stringResource(R.string.tmdb_explore_anime_movies)
                    TmdbAnimeBrowseTab.Newest -> stringResource(R.string.tmdb_explore_anime_newest)
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .adaptiveTextFocus(interaction, RoundedCornerShape(999.dp))
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(
                            interactionSource = interaction,
                            indication = LocalIndication.current,
                            onClick = { onSelect(tab) },
                        )
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = 13.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        ),
                        color = if (isSelected) tokens.colors.accent else tokens.colors.textMuted,
                        maxLines = 1,
                        modifier = Modifier.padding(vertical = 2.dp),
                    )
                    Box(
                        modifier = Modifier
                            .width(if (isSelected) 22.dp else 0.dp)
                            .height(2.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (isSelected) tokens.colors.accent else Color.Transparent),
                    )
                }
            }
        }
        HorizontalDivider(color = tokens.colors.borderSubtle.copy(alpha = 0.35f))
    }
}

@Composable
private fun ScheduleDayChipRow(
    days: List<DesktopScheduleDay>,
    selectedDateIso: String?,
    horizontalPadding: Dp,
    onSelect: (String) -> Unit,
) {
    val tokens = MaterialTheme.wb
    Column(modifier = Modifier.fillMaxWidth()) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = horizontalPadding, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            items(days, key = { it.dateIso }) { day ->
                val isSelected = day.dateIso == selectedDateIso
                val interaction = rememberFocusInteraction()
                val (topTag, dayNum) = remember(day.dateIso, day.label) {
                    parseScheduleDayHeader(day.dateIso, day.label)
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .adaptiveTextFocus(interaction, RoundedCornerShape(12.dp))
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(
                            interactionSource = interaction,
                            indication = LocalIndication.current,
                            onClick = { onSelect(day.dateIso) },
                        )
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = topTag,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            letterSpacing = 0.6.sp,
                        ),
                        color = if (isSelected) tokens.colors.accent else tokens.colors.textMuted,
                        maxLines = 1,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = dayNum,
                        style = MaterialTheme.wbType.tabularMd.copy(
                            fontSize = 16.sp,
                            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                        ),
                        color = if (isSelected) tokens.colors.textPrimary else tokens.colors.textSecondary,
                        maxLines = 1,
                    )
                    Spacer(Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .width(if (isSelected) 20.dp else 0.dp)
                            .height(2.5.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (isSelected) tokens.colors.accent else Color.Transparent),
                    )
                }
            }
        }
        HorizontalDivider(color = tokens.colors.borderSubtle.copy(alpha = 0.35f))
    }
}

private fun parseScheduleDayHeader(dateIso: String, label: String): Pair<String, String> {
    val dayNumber = dateIso.takeLast(2).trimStart('0').ifBlank { dateIso }
    val top = when {
        label.equals("Today", ignoreCase = true) -> "TODAY"
        label.equals("Tomorrow", ignoreCase = true) -> "TMRW"
        else -> {
            val parsed = runCatching {
                SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(dateIso)
            }.getOrNull()
            if (parsed != null) {
                SimpleDateFormat("EEE", Locale.US).format(parsed).uppercase(Locale.US)
            } else {
                label.take(3).uppercase(Locale.US)
            }
        }
    }
    return top to dayNumber
}

@Composable
private fun TmdbMobileFilterTriggerBar(
    activeCount: Int,
    hasUnapplied: Boolean,
    horizontalPadding: Dp,
    onOpenFilters: () -> Unit,
    onReset: () -> Unit,
) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()
    val shape = RoundedCornerShape(999.dp)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .adaptiveFocus(interaction, shape, scale = false)
                .cinemaPressScale(interaction)
                .clip(shape)
                .background(if (activeCount > 0) tokens.colors.accent else tokens.colors.surfaceContainerHigh)
                .border(
                    width = 1.dp,
                    color = if (activeCount > 0) tokens.colors.accent else tokens.colors.borderSubtle,
                    shape = shape,
                )
                .clickable(
                    interactionSource = interaction,
                    indication = LocalIndication.current,
                    onClick = onOpenFilters,
                )
                .padding(horizontal = 14.dp, vertical = 8.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.FilterList,
                contentDescription = null,
                tint = if (activeCount > 0) tokens.colors.onAccent else tokens.colors.textPrimary,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = if (activeCount > 0) {
                    "${stringResource(R.string.tmdb_explore_filters_title)} · $activeCount"
                } else {
                    stringResource(R.string.tmdb_explore_filters_title)
                },
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (activeCount > 0) tokens.colors.onAccent else tokens.colors.textPrimary,
            )
        }

        if (activeCount > 0 || hasUnapplied) {
            val resetInteraction = rememberFocusInteraction()
            Text(
                text = stringResource(R.string.tmdb_explore_filters_reset),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = tokens.colors.accent,
                modifier = Modifier
                    .adaptiveTextFocus(resetInteraction, RoundedCornerShape(999.dp))
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(
                        interactionSource = resetInteraction,
                        indication = LocalIndication.current,
                        onClick = onReset,
                    )
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }
    }
}

private val TIMELINE_DOT_COLORS = listOf(
    Color(0xFF34C78A), // Emerald
    Color(0xFFE85D9E), // Rose Pink
    Color(0xFFF5A623), // Warm Amber
    Color(0xFF4C8BFF), // Cinema Blue
)

/**
 * Vertical airing timeline modeled on the user's reference:
 * Left stacked 12h air time + episode tag | Center colored dot + fading vertical connector line |
 * Right rounded card with poster thumbnail, bold title, rating/meta line, and expandable synopsis.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TmdbScheduleTimeline(
    state: TmdbExploreUiState,
    horizontalPadding: Dp,
    lastOpenedCardKey: String?,
    onRestoredCardFocus: () -> Unit,
    onOpenAnime: (AnimeCard) -> Unit,
    onRetry: () -> Unit,
) {
    val tokens = MaterialTheme.wb
    val metrics = LocalLayoutMetrics.current
    when {
        state.scheduleLoading -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    color = tokens.colors.accent,
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.size(30.dp),
                )
            }
        }

        state.errorMessage != null && state.scheduleEntries.isEmpty() -> {
            WbEmptyState(
                title = stringResource(R.string.error_generic),
                body = state.errorMessage,
                actionLabel = stringResource(R.string.action_retry),
                onAction = onRetry,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = horizontalPadding),
            )
        }

        state.scheduleEntries.isEmpty() -> {
            WbEmptyState(
                title = stringResource(R.string.tmdb_explore_empty),
                body = "",
                actionLabel = stringResource(R.string.action_retry),
                onAction = onRetry,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = horizontalPadding),
            )
        }

        else -> {
            var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
            LaunchedEffect(Unit) {
                while (true) {
                    delay(30_000L)
                    nowMs = System.currentTimeMillis()
                }
            }

            val isToday = remember(state.selectedScheduleDateIso, state.scheduleDays, nowMs) {
                val todayIso = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(nowMs))
                state.selectedScheduleDateIso == todayIso ||
                    state.scheduleDays.firstOrNull { it.dateIso == state.selectedScheduleDateIso }?.label == "Today"
            }

            val entries = state.scheduleEntries
            val nowMarkerIndex = remember(entries, nowMs, isToday) {
                if (!isToday) -1 else scheduleNowMarkerIndex(entries.map { it.first.airMillis }, nowMs)
            }
            val listState = rememberLazyListState()
            val restoreFocusRequester = remember { FocusRequester() }
            val restoreTargetEntryIndex = remember(entries, lastOpenedCardKey) {
                if (lastOpenedCardKey == null) -1 else entries.indexOfFirst { it.second.key == lastOpenedCardKey }
            }
            var initialScrollDate by rememberSaveable { mutableStateOf<String?>(null) }
            LaunchedEffect(state.selectedScheduleDateIso, entries.size, isToday, lastOpenedCardKey) {
                if (lastOpenedCardKey != null && restoreTargetEntryIndex >= 0) return@LaunchedEffect
                val dateKey = state.selectedScheduleDateIso
                if (isToday && entries.isNotEmpty() && nowMarkerIndex > 0 && initialScrollDate != dateKey) {
                    initialScrollDate = dateKey
                    // Position right above the NOW indicator so the user sees current & upcoming shows first.
                    listState.scrollToItem((nowMarkerIndex - 1).coerceAtLeast(0))
                }
            }
            LaunchedEffect(metrics.isFocusDriven, lastOpenedCardKey, restoreTargetEntryIndex) {
                if (!metrics.isFocusDriven || lastOpenedCardKey == null || restoreTargetEntryIndex < 0) {
                    return@LaunchedEffect
                }
                val itemIndex = if (isToday && nowMarkerIndex in 0..restoreTargetEntryIndex) {
                    restoreTargetEntryIndex + 1
                } else {
                    restoreTargetEntryIndex
                }
                val isVisible = listState.layoutInfo.visibleItemsInfo.any { it.index == itemIndex }
                if (!isVisible) {
                    listState.scrollToItem(itemIndex)
                }
                for (attempt in 0 until 6) {
                    withFrameNanos { }
                    if (runCatching { restoreFocusRequester.requestFocus() }.getOrDefault(false)) {
                        onRestoredCardFocus()
                        break
                    }
                }
            }

            val bringIntoViewSpec = if (metrics.isFocusDriven) {
                TvStableBringIntoViewSpec
            } else {
                LocalBringIntoViewSpec.current
            }
            CompositionLocalProvider(LocalBringIntoViewSpec provides bringIntoViewSpec) {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(
                        start = horizontalPadding,
                        end = horizontalPadding,
                        top = 10.dp,
                        bottom = 28.dp + NavOverlayPadding,
                    ),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    entries.forEachIndexed { index, (slot, card) ->
                        if (isToday && index == nowMarkerIndex) {
                            item(key = "schedule-now-marker") {
                                ScheduleNowMarkerRow(nowMs = nowMs)
                            }
                        }
                        val dotColor = TIMELINE_DOT_COLORS[index % TIMELINE_DOT_COLORS.size]
                        val isNextUp = isToday && index == nowMarkerIndex
                        item(key = "${slot.id}-${card.key}") {
                            ScheduleTimelineRow(
                                slot = slot,
                                card = card,
                                nowMs = nowMs,
                                dotColor = dotColor,
                                isNextUp = isNextUp,
                                isLast = index == entries.lastIndex && !(isToday && nowMarkerIndex == entries.size),
                                cardFocusRequester = if (card.key == lastOpenedCardKey) restoreFocusRequester else null,
                                onOpen = { onOpenAnime(card) },
                            )
                        }
                    }
                    if (isToday && nowMarkerIndex == entries.size) {
                        item(key = "schedule-now-marker-end") {
                            ScheduleNowMarkerRow(nowMs = nowMs)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScheduleNowMarkerRow(nowMs: Long) {
    val tokens = MaterialTheme.wb
    val (hourMin, amPm) = remember(nowMs) { formatStacked12Hour(nowMs, "") }
    val timeLabel = if (amPm.isNotEmpty()) "$hourMin $amPm" else hourMin

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Highlighted current time pill in the left time column
        Box(
            modifier = Modifier
                .width(58.dp)
                .padding(end = 6.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(
                text = timeLabel,
                style = MaterialTheme.wbType.tabularSm.copy(
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    lineHeight = 13.sp,
                ),
                color = tokens.colors.accent,
                maxLines = 1,
            )
        }

        // Glowing accent dot centered on the timeline rail
        Box(
            modifier = Modifier.width(22.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(tokens.colors.accent.copy(alpha = 0.24f)),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(tokens.colors.accent),
                )
            }
        }

        Spacer(Modifier.width(8.dp))

        // Crisp "NOW" pill + fading horizontal accent bar across the schedule
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(tokens.colors.accent)
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            ) {
                Text(
                    text = "NOW",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.6.sp,
                    ),
                    color = tokens.colors.onAccent,
                    maxLines = 1,
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(2.dp)
                    .background(
                        Brush.horizontalGradient(
                            0f to tokens.colors.accent,
                            0.75f to tokens.colors.accent.copy(alpha = 0.35f),
                            1f to Color.Transparent,
                        ),
                    ),
            )
        }
    }
}

@Composable
private fun ScheduleTimelineRow(
    slot: DesktopScheduleSlot,
    card: AnimeCard,
    nowMs: Long,
    dotColor: Color,
    isNextUp: Boolean,
    isLast: Boolean,
    cardFocusRequester: FocusRequester? = null,
    onOpen: () -> Unit,
) {
    val tokens = MaterialTheme.wb
    var expanded by remember(slot.id) { mutableStateOf(false) }
    val cardInteraction = rememberFocusInteraction()
    val cardShape = RoundedCornerShape(16.dp)

    val (hourMin, amPm) = remember(slot.airMillis, slot.airTimeLocal) {
        formatStacked12Hour(slot.airMillis, slot.airTimeLocal)
    }
    val relative = remember(slot.airMillis, nowMs) {
        formatScheduleRelativeTime(slot.airMillis, nowMs)
    }
    val isHighlighted = relative.timing == ScheduleSlotTiming.AIRING_NOW || isNextUp
    val isPast = relative.timing == ScheduleSlotTiming.PAST
    val activeDotColor = if (isHighlighted) tokens.colors.accent else dotColor

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
    ) {
        // Left time column (stacked 2:00 / PM + live time left relative to now)
        Column(
            modifier = Modifier
                .width(58.dp)
                .padding(top = 4.dp, end = 6.dp),
            horizontalAlignment = Alignment.Start,
        ) {
            Text(
                text = hourMin,
                style = MaterialTheme.wbType.tabularMd.copy(
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 16.sp,
                ),
                color = when {
                    isHighlighted -> tokens.colors.accent
                    isPast -> tokens.colors.textSecondary
                    else -> tokens.colors.textPrimary
                },
                maxLines = 1,
            )
            if (amPm.isNotEmpty()) {
                Text(
                    text = amPm,
                    style = MaterialTheme.wbType.tabularSm.copy(
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = 14.sp,
                    ),
                    color = when {
                        isHighlighted -> tokens.colors.accent.copy(alpha = 0.85f)
                        isPast -> tokens.colors.textMuted
                        else -> tokens.colors.textSecondary
                    },
                    maxLines = 1,
                )
            }
            if (relative.label.isNotEmpty()) {
                Spacer(Modifier.height(5.dp))
                Text(
                    text = relative.label,
                    style = MaterialTheme.wbType.tabularSm.copy(
                        fontSize = 10.5.sp,
                        fontWeight = if (isHighlighted) FontWeight.Bold else FontWeight.Medium,
                        lineHeight = 13.sp,
                    ),
                    color = when {
                        isHighlighted -> tokens.colors.accent
                        isPast -> tokens.colors.textMuted.copy(alpha = 0.72f)
                        else -> tokens.colors.textMuted
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        // Center vertical timeline rail (colored dot + fading gradient connector line)
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .width(22.dp)
                .fillMaxHeight(),
        ) {
            Spacer(Modifier.height(7.dp))
            Box(
                modifier = Modifier
                    .size(if (isHighlighted) 13.dp else 11.dp)
                    .clip(CircleShape)
                    .background(activeDotColor),
            )
            if (!isLast) {
                Box(
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .width(2.dp)
                        .weight(1f)
                        .background(
                            Brush.verticalGradient(
                                0f to activeDotColor.copy(alpha = if (isPast) 0.30f else 0.55f),
                                1f to activeDotColor.copy(alpha = 0.12f),
                            ),
                        ),
                )
            }
        }

        Spacer(Modifier.width(8.dp))

        // Right elevated event card
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(bottom = if (isLast) 4.dp else 14.dp)
                .animateContentSize()
                .then(if (cardFocusRequester != null) Modifier.focusRequester(cardFocusRequester) else Modifier)
                .adaptiveFocus(cardInteraction, cardShape, scale = false)
                .cinemaPressScale(cardInteraction)
                .clip(cardShape)
                .background(
                    if (isHighlighted) tokens.colors.accent.copy(alpha = 0.10f)
                    else tokens.colors.surfaceCard,
                )
                .border(
                    width = if (isHighlighted) 1.25.dp else 1.dp,
                    color = if (isHighlighted) tokens.colors.accent.copy(alpha = 0.65f) else tokens.colors.borderSubtle,
                    shape = cardShape,
                )
                .clickable(
                    interactionSource = cardInteraction,
                    indication = LocalIndication.current,
                    onClick = onOpen,
                )
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Rounded poster thumbnail badge
                Box(
                    modifier = Modifier
                        .width(46.dp)
                        .aspectRatio(2f / 3f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(dotColor.copy(alpha = 0.14f)),
                ) {
                    WbAsyncImage(
                        url = card.displayPoster,
                        contentDescription = card.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = card.title,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = 19.sp,
                        ),
                        color = tokens.colors.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        if (card.rating > 0.0) {
                            Icon(
                                imageVector = Icons.Rounded.Star,
                                contentDescription = null,
                                tint = tokens.colors.warning,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = String.format(Locale.US, "%.1f", card.rating),
                                style = MaterialTheme.wbType.tabularSm.copy(
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = tokens.colors.warning,
                            )
                            Text(
                                text = "·",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.colors.textMuted,
                            )
                        }
                        val metaLabel = buildString {
                            slot.episodeNumber?.takeIf { it > 0 }?.let { append("Episode $it") }
                            if (slot.kind.isNotBlank()) {
                                if (isNotEmpty()) append(" · ")
                                append(slot.kind)
                            }
                            card.year?.takeIf { it.isNotBlank() }?.let {
                                if (isNotEmpty()) append(" · ")
                                append(it)
                            }
                        }
                        Text(
                            text = metaLabel,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                            color = tokens.colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            if (card.overview.isNotBlank()) {
                val expandInteraction = rememberFocusInteraction()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = card.overview,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                        ),
                        color = tokens.colors.textMuted,
                        maxLines = if (expanded) 8 else 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = tokens.colors.textMuted,
                        modifier = Modifier
                            .size(18.dp)
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = expandInteraction,
                                indication = LocalIndication.current,
                                onClick = { expanded = !expanded },
                            ),
                    )
                }
            }
        }
    }
}

private fun formatStacked12Hour(airMillis: Long, fallback: String): Pair<String, String> {
    if (airMillis <= 0L) return fallback to ""
    val date = Date(airMillis)
    val hm = SimpleDateFormat("h:mm", Locale.US).format(date)
    val amPm = SimpleDateFormat("a", Locale.US).format(date).uppercase(Locale.US)
    return hm to amPm
}

internal enum class ScheduleSlotTiming { PAST, AIRING_NOW, UPCOMING }

internal data class ScheduleRelativeTime(
    val label: String,
    val timing: ScheduleSlotTiming,
)

private const val AIRING_NOW_WINDOW_MS = 25L * 60_000L

/**
 * Formats an anime schedule slot's time left (or time elapsed) relative to [nowMs] for the
 * compact left timeline column.
 */
internal fun formatScheduleRelativeTime(airMillis: Long, nowMs: Long): ScheduleRelativeTime {
    if (airMillis <= 0L) return ScheduleRelativeTime("", ScheduleSlotTiming.UPCOMING)
    val diffMs = airMillis - nowMs
    return when {
        diffMs > 0L -> {
            val totalMinutes = (diffMs + 59_999L) / 60_000L // round up so "in 0m" never shows
            val label = when {
                totalMinutes < 1L -> "in <1m"
                totalMinutes < 60L -> "in ${totalMinutes}m"
                totalMinutes < 24L * 60L -> {
                    val h = totalMinutes / 60L
                    val m = totalMinutes % 60L
                    if (m == 0L) "in ${h}h" else "in ${h}h ${m}m"
                }
                else -> {
                    val d = totalMinutes / (24L * 60L)
                    val remH = (totalMinutes % (24L * 60L)) / 60L
                    if (remH == 0L) "in ${d}d" else "in ${d}d ${remH}h"
                }
            }
            ScheduleRelativeTime(label, ScheduleSlotTiming.UPCOMING)
        }
        -diffMs <= AIRING_NOW_WINDOW_MS -> ScheduleRelativeTime("Now", ScheduleSlotTiming.AIRING_NOW)
        else -> {
            val elapsedMin = (-diffMs) / 60_000L
            val label = when {
                elapsedMin < 60L -> "${elapsedMin}m ago"
                elapsedMin < 24L * 60L -> "${elapsedMin / 60L}h ago"
                else -> "${elapsedMin / (24L * 60L)}d ago"
            }
            ScheduleRelativeTime(label, ScheduleSlotTiming.PAST)
        }
    }
}

/**
 * Returns the index in a chronologically sorted list of [airMillisList] where the current-time
 * `"NOW"` divider should be inserted (right before the first upcoming slot, or at the end if
 * every slot today has already started).
 */
internal fun scheduleNowMarkerIndex(airMillisList: List<Long>, nowMs: Long): Int {
    val firstUpcoming = airMillisList.indexOfFirst { it > nowMs }
    return if (firstUpcoming >= 0) firstUpcoming else airMillisList.size
}

/**
 * WatchBox Desktop's `Browse → Lists` tab (`mdblist_ui`):
 * - Inline MDBList API key setup when not yet configured.
 * - Curated community & personal list shelves loaded lazily as they scroll into view.
 * - Full `"Show all"` grid view for any opened list category.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TmdbMdbListsContent(
    state: TmdbExploreUiState,
    posterMinWidth: Dp,
    posterWidth: Dp,
    horizontalPadding: Dp,
    lastOpenedCardKey: String?,
    onRestoredCardFocus: () -> Unit,
    onSaveKey: (String) -> Unit,
    onRetryLists: () -> Unit,
    onEnsureRowLoaded: (listId: Long, force: Boolean) -> Unit,
    onOpenList: (MdbListMeta) -> Unit,
    onCloseOpenList: () -> Unit,
    onOpenAnime: (AnimeCard) -> Unit,
) {
    val tokens = MaterialTheme.wb
    val metrics = LocalLayoutMetrics.current
    val bringIntoViewSpec = if (metrics.isFocusDriven) {
        TvStableBringIntoViewSpec
    } else {
        LocalBringIntoViewSpec.current
    }

    // 1. Setup prompt when MDBList API key has not been added yet
    if (state.mdblistApiKey.isBlank()) {
        var draftKey by remember { mutableStateOf("") }
        val uriHandler = LocalUriHandler.current
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = horizontalPadding),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(tokens.colors.surfaceCard)
                    .border(1.dp, tokens.colors.borderSubtle, RoundedCornerShape(18.dp))
                    .padding(22.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.FeaturedPlayList,
                    contentDescription = null,
                    tint = tokens.colors.accent,
                    modifier = Modifier.size(34.dp),
                )
                Text(
                    text = stringResource(R.string.tmdb_explore_lists_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = tokens.colors.textPrimary,
                )
                Text(
                    text = stringResource(R.string.tmdb_explore_lists_setup_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.colors.textSecondary,
                )
                val linkInteraction = rememberFocusInteraction()
                val linkShape = RoundedCornerShape(999.dp)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .adaptiveFocus(linkInteraction, linkShape, scale = false)
                        .clip(linkShape)
                        .background(tokens.colors.accent.copy(alpha = 0.12f))
                        .border(1.dp, tokens.colors.accent.copy(alpha = 0.35f), linkShape)
                        .clickable(
                            interactionSource = linkInteraction,
                            indication = LocalIndication.current,
                        ) {
                            runCatching { uriHandler.openUri(MDBLIST_PREFERENCES_URL) }
                        }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                ) {
                    Text(
                        text = stringResource(R.string.tmdb_explore_lists_get_key),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = tokens.colors.accent,
                        textDecoration = TextDecoration.Underline,
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        tint = tokens.colors.accent,
                        modifier = Modifier.size(14.dp),
                    )
                }
                OutlinedTextField(
                    value = draftKey,
                    onValueChange = { draftKey = it },
                    singleLine = true,
                    placeholder = {
                        Text(
                            text = stringResource(R.string.settings_mdblist_key_hint),
                            color = tokens.colors.textMuted,
                        )
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = tokens.colors.accent,
                        unfocusedBorderColor = tokens.colors.borderSubtle,
                        focusedTextColor = tokens.colors.textPrimary,
                        unfocusedTextColor = tokens.colors.textPrimary,
                        focusedContainerColor = tokens.colors.surfaceContainerHigh,
                        unfocusedContainerColor = tokens.colors.surfaceContainerHigh,
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                WbPillButton(
                    label = stringResource(R.string.tmdb_explore_lists_save_load),
                    onClick = { onSaveKey(draftKey) },
                    enabled = draftKey.trim().isNotEmpty(),
                )
            }
        }
        return
    }

    // 2. Expanded "Show all" full grid view for one list category
    val opened = state.openMdbList
    if (opened != null) {
        BackHandler(onBack = onCloseOpenList)
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = horizontalPadding, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val backInteraction = rememberFocusInteraction()
                val backShape = RoundedCornerShape(999.dp)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .adaptiveFocus(backInteraction, backShape, scale = false)
                        .clip(backShape)
                        .background(tokens.colors.surfaceContainerHigh)
                        .border(1.dp, tokens.colors.borderSubtle, backShape)
                        .clickable(
                            interactionSource = backInteraction,
                            indication = LocalIndication.current,
                            onClick = onCloseOpenList,
                        )
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = null,
                        tint = tokens.colors.textPrimary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = stringResource(R.string.tmdb_explore_lists_all_lists),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = tokens.colors.textPrimary,
                    )
                }

                Icon(
                    imageVector = if (opened.mine) Icons.Rounded.Person else Icons.AutoMirrored.Rounded.FeaturedPlayList,
                    contentDescription = null,
                    tint = tokens.colors.accent,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = opened.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = tokens.colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (opened.items > 0) {
                    Text(
                        text = "${opened.items}",
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.colors.textMuted,
                    )
                }
            }

            when {
                state.openMdbListLoading && state.openMdbListItems.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(
                            color = tokens.colors.accent,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(30.dp),
                        )
                    }
                }

                state.openMdbListError != null && state.openMdbListItems.isEmpty() -> {
                    WbEmptyState(
                        title = stringResource(R.string.error_generic),
                        body = state.openMdbListError,
                        actionLabel = stringResource(R.string.action_retry),
                        onAction = { onOpenList(opened) },
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = horizontalPadding),
                    )
                }

                else -> {
                    val openListGridState = rememberLazyGridState()
                    val restoreFocusRequester = remember { FocusRequester() }
                    val restoreIndex = remember(state.openMdbListItems, lastOpenedCardKey) {
                        if (lastOpenedCardKey == null) -1
                        else state.openMdbListItems.indexOfFirst { it.key == lastOpenedCardKey }
                    }
                    LaunchedEffect(metrics.isFocusDriven, lastOpenedCardKey, restoreIndex) {
                        if (!metrics.isFocusDriven || lastOpenedCardKey == null || restoreIndex < 0) {
                            return@LaunchedEffect
                        }
                        if (openListGridState.layoutInfo.visibleItemsInfo.none { it.index == restoreIndex }) {
                            openListGridState.scrollToItem(restoreIndex)
                        }
                        for (attempt in 0 until 6) {
                            withFrameNanos { }
                            if (runCatching { restoreFocusRequester.requestFocus() }.getOrDefault(false)) {
                                onRestoredCardFocus()
                                break
                            }
                        }
                    }
                    CompositionLocalProvider(LocalBringIntoViewSpec provides bringIntoViewSpec) {
                        LazyVerticalGrid(
                            state = openListGridState,
                            columns = GridCells.Adaptive(minSize = posterMinWidth),
                            contentPadding = PaddingValues(
                                start = horizontalPadding,
                                end = horizontalPadding,
                                top = 6.dp,
                                bottom = 28.dp + NavOverlayPadding,
                            ),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            gridItems(state.openMdbListItems, key = { it.key }) { card ->
                                WbPosterCard(
                                    card = card,
                                    subtitle = card.year,
                                    posterFocusRequester = if (card.key == lastOpenedCardKey) restoreFocusRequester else null,
                                    onClick = { onOpenAnime(card) },
                                )
                            }
                        }
                    }
                }
            }
        }
        return
    }

    // 3. Shelves overview (personal lists first, then community top lists)
    when {
        state.mdbListsLoading && state.mdbLists.isEmpty() -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    color = tokens.colors.accent,
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.size(30.dp),
                )
            }
        }

        state.mdbListsError != null && state.mdbLists.isEmpty() -> {
            WbEmptyState(
                title = stringResource(R.string.error_generic),
                body = state.mdbListsError,
                actionLabel = stringResource(R.string.action_retry),
                onAction = onRetryLists,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = horizontalPadding),
            )
        }

        state.mdbLists.isEmpty() -> {
            WbEmptyState(
                title = stringResource(R.string.tmdb_explore_lists_empty),
                body = "",
                actionLabel = stringResource(R.string.action_retry),
                onAction = onRetryLists,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = horizontalPadding),
            )
        }

        else -> {
            val shelvesListState = rememberLazyListState()
            val restoreFocusRequester = remember { FocusRequester() }
            val restoreRowIndex = remember(state.mdbLists, state.mdbRowItems, lastOpenedCardKey) {
                if (lastOpenedCardKey == null) -1
                else state.mdbLists.indexOfFirst { meta ->
                    state.mdbRowItems[meta.id]?.any { it.key == lastOpenedCardKey } == true
                }
            }
            LaunchedEffect(metrics.isFocusDriven, lastOpenedCardKey, restoreRowIndex) {
                if (!metrics.isFocusDriven || lastOpenedCardKey == null || restoreRowIndex < 0) {
                    return@LaunchedEffect
                }
                if (shelvesListState.layoutInfo.visibleItemsInfo.none { it.index == restoreRowIndex }) {
                    shelvesListState.scrollToItem(restoreRowIndex)
                }
                for (attempt in 0 until 6) {
                    withFrameNanos { }
                    if (runCatching { restoreFocusRequester.requestFocus() }.getOrDefault(false)) {
                        onRestoredCardFocus()
                        break
                    }
                }
            }
            CompositionLocalProvider(LocalBringIntoViewSpec provides bringIntoViewSpec) {
            LazyColumn(
                state = shelvesListState,
                contentPadding = PaddingValues(
                    top = 8.dp,
                    bottom = 28.dp + NavOverlayPadding,
                ),
                verticalArrangement = Arrangement.spacedBy(22.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(state.mdbLists, key = { "mdblist-${it.id}" }) { meta ->
                    LaunchedEffect(meta.id) {
                        onEnsureRowLoaded(meta.id, false)
                    }
                    val rowCards = state.mdbRowItems[meta.id]
                    val rowLoading = meta.id in state.mdbRowLoading
                    val rowError = state.mdbRowErrors[meta.id]

                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = horizontalPadding),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.5.dp)
                                    .height(20.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(tokens.colors.accent),
                            )
                            Icon(
                                imageVector = if (meta.mine) Icons.Rounded.Person else Icons.AutoMirrored.Rounded.FeaturedPlayList,
                                contentDescription = null,
                                tint = tokens.colors.accent,
                                modifier = Modifier.size(16.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = meta.name,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = tokens.colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val metaLine = buildString {
                                    if (meta.mine) append(stringResource(R.string.tmdb_explore_lists_my_list))
                                    if (meta.items > 0) {
                                        if (isNotEmpty()) append(" · ")
                                        append("${meta.items} titles")
                                    }
                                }
                                if (metaLine.isNotEmpty()) {
                                    Text(
                                        text = metaLine,
                                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                                        color = if (meta.mine) tokens.colors.accent else tokens.colors.textMuted,
                                        maxLines = 1,
                                    )
                                }
                            }
                            val showAllInteraction = rememberFocusInteraction()
                            Text(
                                text = stringResource(R.string.tmdb_explore_lists_show_all),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = tokens.colors.accent,
                                modifier = Modifier
                                    .adaptiveTextFocus(showAllInteraction, RoundedCornerShape(999.dp))
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable(
                                        interactionSource = showAllInteraction,
                                        indication = LocalIndication.current,
                                        onClick = { onOpenList(meta) },
                                    )
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }

                        when {
                            rowLoading && rowCards == null -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(170.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    CircularProgressIndicator(
                                        color = tokens.colors.accent,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                            }

                            rowError != null && rowCards.isNullOrEmpty() -> {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = horizontalPadding),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Text(
                                        text = rowError,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = tokens.colors.textMuted,
                                        modifier = Modifier.weight(1f),
                                    )
                                    val retryInteraction = rememberFocusInteraction()
                                    Text(
                                        text = stringResource(R.string.action_retry),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = tokens.colors.accent,
                                        modifier = Modifier
                                            .adaptiveTextFocus(retryInteraction, RoundedCornerShape(999.dp))
                                            .clip(RoundedCornerShape(999.dp))
                                            .clickable(
                                                interactionSource = retryInteraction,
                                                indication = LocalIndication.current,
                                                onClick = { onEnsureRowLoaded(meta.id, true) },
                                            )
                                            .padding(horizontal = 10.dp, vertical = 5.dp),
                                    )
                                }
                            }

                            rowCards.isNullOrEmpty() -> {
                                Text(
                                    text = stringResource(R.string.tmdb_explore_empty),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = tokens.colors.textMuted,
                                    modifier = Modifier.padding(horizontal = horizontalPadding),
                                )
                            }

                            else -> {
                                val firstMatchingRow = restoreRowIndex >= 0 &&
                                    state.mdbLists.getOrNull(restoreRowIndex)?.id == meta.id
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = horizontalPadding, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    items(rowCards, key = { "${meta.id}-${it.key}" }) { card ->
                                        WbPosterCard(
                                            card = card,
                                            subtitle = card.year,
                                            width = posterWidth,
                                            posterFocusRequester = if (firstMatchingRow && card.key == lastOpenedCardKey) {
                                                restoreFocusRequester
                                            } else {
                                                null
                                            },
                                            onClick = { onOpenAnime(card) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TmdbExploreResultsGrid(
    state: TmdbExploreUiState,
    posterMinWidth: Dp,
    horizontalPadding: Dp,
    lastOpenedCardKey: String?,
    onRestoredCardFocus: () -> Unit,
    onOpenAnime: (AnimeCard) -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
) {
    val tokens = MaterialTheme.wb
    val metrics = LocalLayoutMetrics.current
    val gridState = rememberLazyGridState()

    // Reset to top ONLY when the mode, anime tab, or applied filters actually change —
    // NOT when returning from Detail via Back navigation, which should keep both scroll
    // position and focus on the exact card the user opened.
    val queryKey = "${state.mode.name}|${state.animeTab}|${state.appliedFilters}"
    var lastQueryKey by rememberSaveable { mutableStateOf(queryKey) }
    LaunchedEffect(queryKey) {
        if (lastQueryKey != queryKey) {
            lastQueryKey = queryKey
            gridState.scrollToItem(0)
        }
    }

    // Restore focus onto the exact card opened in Detail when navigating back on TV.
    val restoreFocusRequester = remember { FocusRequester() }
    val restoreTargetIndex = remember(state.items, lastOpenedCardKey) {
        if (lastOpenedCardKey == null) -1 else state.items.indexOfFirst { it.key == lastOpenedCardKey }
    }
    LaunchedEffect(metrics.isFocusDriven, lastOpenedCardKey, restoreTargetIndex) {
        if (!metrics.isFocusDriven || lastOpenedCardKey == null || restoreTargetIndex < 0) {
            return@LaunchedEffect
        }
        val isVisible = gridState.layoutInfo.visibleItemsInfo.any { it.index == restoreTargetIndex }
        if (!isVisible) {
            gridState.scrollToItem(restoreTargetIndex)
        }
        for (attempt in 0 until 8) {
            withFrameNanos { }
            if (runCatching { restoreFocusRequester.requestFocus() }.getOrDefault(false)) {
                onRestoredCardFocus()
                break
            }
            delay(24L)
        }
    }

    // Infinite scroll trigger when within 6 items of the bottom.
    LaunchedEffect(gridState, state.items.size, state.isLoading, state.isLoadingMore, state.hasMore) {
        if (state.isLoading || state.isLoadingMore || !state.hasMore || state.items.isEmpty()) {
            return@LaunchedEffect
        }
        snapshotFlow {
            val info = gridState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            lastVisible >= (info.totalItemsCount - 7).coerceAtLeast(0)
        }
            .distinctUntilChanged()
            .filter { it }
            .collect { onLoadMore() }
    }

    when {
        state.isLoading -> {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(
                    color = tokens.colors.accent,
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.size(30.dp),
                )
            }
        }

        state.errorMessage != null && state.items.isEmpty() -> {
            WbEmptyState(
                title = stringResource(R.string.error_generic),
                body = state.errorMessage,
                actionLabel = stringResource(R.string.action_retry),
                onAction = onRetry,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = horizontalPadding),
            )
        }

        state.items.isEmpty() -> {
            WbEmptyState(
                title = stringResource(R.string.tmdb_explore_empty),
                body = "",
                actionLabel = stringResource(R.string.action_retry),
                onAction = onRetry,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = horizontalPadding),
            )
        }

        else -> {
            val bringIntoViewSpec = if (metrics.isFocusDriven) {
                TvStableBringIntoViewSpec
            } else {
                LocalBringIntoViewSpec.current
            }
            CompositionLocalProvider(LocalBringIntoViewSpec provides bringIntoViewSpec) {
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Adaptive(minSize = posterMinWidth),
                    contentPadding = PaddingValues(
                        start = horizontalPadding,
                        end = horizontalPadding,
                        top = 6.dp,
                        bottom = 28.dp + NavOverlayPadding,
                    ),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    gridItems(state.items, key = { it.key }) { card ->
                        WbPosterCard(
                            card = card,
                            subtitle = card.year,
                            posterFocusRequester = if (card.key == lastOpenedCardKey) restoreFocusRequester else null,
                            onClick = { onOpenAnime(card) },
                        )
                    }

                    if (state.isLoadingMore) {
                        item(
                            key = "explore-loading-more",
                            span = { GridItemSpan(maxLineSpan) },
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 16.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(
                                    color = tokens.colors.accent,
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(26.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Full TMDB Discover filter panel with pinned Apply / Reset bar above every TMDB v3 Discover
 * parameter (lists, type, sort, language, origin country, year, release/air date range, min/max
 * rating, min votes, genres + AND/OR mode, exclude genres, watch region, streaming platforms,
 * availability, runtime, US certification, release types, TV status/type/networks/theatrical,
 * plus keyword, actor/director, and production studio filters).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TmdbDiscoverFilterPanel(
    draft: TmdbDiscoverFilters,
    applied: TmdbDiscoverFilters,
    onUpdateDraft: ((TmdbDiscoverFilters) -> TmdbDiscoverFilters) -> Unit,
    onApply: () -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
    applyFocusRequester: FocusRequester = remember { FocusRequester() },
    onClose: (() -> Unit)? = null,
) {
    val tokens = MaterialTheme.wb
    val dirty = draft != applied
    val appliedCount = applied.activeCount()

    Column(modifier = modifier) {
        // Pinned header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.FilterList,
                contentDescription = null,
                tint = tokens.colors.accent,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = stringResource(R.string.tmdb_explore_filters_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = tokens.colors.textPrimary,
                modifier = Modifier.weight(1f),
            )
            if (appliedCount > 0) {
                Text(
                    text = "$appliedCount on",
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.colors.textMuted,
                )
            }
            if (onClose != null) {
                val closeInteraction = rememberFocusInteraction()
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .adaptiveFocus(closeInteraction, CircleShape, scale = false)
                        .clip(CircleShape)
                        .background(tokens.colors.surfaceContainerHigh)
                        .clickable(
                            interactionSource = closeInteraction,
                            indication = LocalIndication.current,
                            onClick = onClose,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = null,
                        tint = tokens.colors.textPrimary,
                        modifier = Modifier.size(17.dp),
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Pinned Apply + Reset row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val applyInteraction = rememberFocusInteraction()
            val btnShape = RoundedCornerShape(10.dp)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .focusRequester(applyFocusRequester)
                    .adaptiveFocus(applyInteraction, btnShape, scale = false)
                    .clip(btnShape)
                    .background(if (dirty) tokens.colors.accent else tokens.colors.surfaceContainerHigh)
                    .clickable(
                        interactionSource = applyInteraction,
                        indication = LocalIndication.current,
                        onClick = { if (dirty) onApply() },
                    )
                    .padding(horizontal = 12.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = if (dirty) tokens.colors.onAccent else tokens.colors.textMuted,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = stringResource(R.string.tmdb_explore_filters_apply),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = if (dirty) tokens.colors.onAccent else tokens.colors.textMuted,
                    maxLines = 1,
                )
            }

            val resetInteraction = rememberFocusInteraction()
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                modifier = Modifier
                    .height(40.dp)
                    .adaptiveFocus(resetInteraction, btnShape, scale = false)
                    .clip(btnShape)
                    .background(tokens.colors.surfaceContainerHigh)
                    .border(1.dp, tokens.colors.borderSubtle, btnShape)
                    .clickable(
                        interactionSource = resetInteraction,
                        indication = LocalIndication.current,
                        onClick = onReset,
                    )
                    .padding(horizontal = 12.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = null,
                    tint = tokens.colors.textPrimary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = stringResource(R.string.tmdb_explore_filters_reset),
                    style = MaterialTheme.typography.labelLarge,
                    color = tokens.colors.textPrimary,
                    maxLines = 1,
                )
            }
        }

        if (dirty) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.tmdb_explore_filters_dirty_hint),
                style = MaterialTheme.typography.labelSmall,
                color = tokens.colors.accent,
            )
        }

        Spacer(Modifier.height(10.dp))
        HorizontalDivider(color = tokens.colors.borderSubtle)

        // Scrollable complete TMDB Discover filters.
        // Pressing Right on the remote from any single-column filter or the right edge of a
        // chip row jumps straight to the pinned Apply Filters button.
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .focusProperties {
                    onExit = {
                        if (requestedFocusDirection == FocusDirection.Right) {
                            applyFocusRequester.requestFocus()
                        }
                    }
                }
                .verticalScroll(rememberScrollState())
                .padding(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FilterDropdownField(
                label = "List",
                options = TMDB_BROWSE_LISTS.map { it.label },
                selectedIndex = draft.listIndex,
                onSelect = { idx -> onUpdateDraft { it.copy(listIndex = idx) } },
            )
            Text(
                text = stringResource(R.string.tmdb_explore_filters_list_hint),
                style = MaterialTheme.typography.labelSmall,
                color = tokens.colors.textMuted,
            )

            HorizontalDivider(color = tokens.colors.borderSubtle.copy(alpha = 0.6f))

            FilterDropdownField(
                label = "Type",
                options = TMDB_FILTER_TYPES,
                selectedIndex = draft.typeIndex,
                onSelect = { idx -> onUpdateDraft { it.copy(typeIndex = idx) } },
            )
            FilterDropdownField(
                label = "Sort",
                options = TMDB_SORT_OPTIONS.map { it.first },
                selectedIndex = draft.sortIndex,
                onSelect = { idx -> onUpdateDraft { it.copy(sortIndex = idx) } },
            )
            FilterDropdownField(
                label = "Original language",
                options = TMDB_FILTER_LANGUAGES.map { it.first },
                selectedIndex = draft.languageIndex,
                onSelect = { idx -> onUpdateDraft { it.copy(languageIndex = idx) } },
            )
            FilterDropdownField(
                label = "Origin country",
                options = TMDB_ORIGIN_COUNTRIES.map { it.first },
                selectedIndex = draft.originCountryIndex,
                onSelect = { idx -> onUpdateDraft { it.copy(originCountryIndex = idx) } },
            )

            FilterTextField(
                label = "Year",
                value = draft.year,
                placeholder = stringResource(R.string.tmdb_explore_filters_year_placeholder),
                keyboardType = KeyboardType.Number,
                onValueChange = { raw ->
                    onUpdateDraft { it.copy(year = raw.filter { c -> c.isDigit() }.take(4)) }
                },
            )

            // Release / Air date range (YYYY or YYYY-MM-DD)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterTextField(
                    label = "Date from",
                    value = draft.dateFrom,
                    placeholder = "2020-01-01",
                    onValueChange = { raw -> onUpdateDraft { it.copy(dateFrom = raw.take(10)) } },
                    modifier = Modifier.weight(1f),
                )
                FilterTextField(
                    label = "Date to",
                    value = draft.dateTo,
                    placeholder = "2026-12-31",
                    onValueChange = { raw -> onUpdateDraft { it.copy(dateTo = raw.take(10)) } },
                    modifier = Modifier.weight(1f),
                )
            }

            // Ratings & Vote Count
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterDropdownField(
                    label = "Min rating",
                    options = TMDB_MIN_RATINGS.map { it.first },
                    selectedIndex = draft.minRatingIndex,
                    onSelect = { idx -> onUpdateDraft { it.copy(minRatingIndex = idx) } },
                    modifier = Modifier.weight(1f),
                )
                FilterDropdownField(
                    label = "Max rating",
                    options = TMDB_MAX_RATINGS.map { it.first },
                    selectedIndex = draft.maxRatingIndex,
                    onSelect = { idx -> onUpdateDraft { it.copy(maxRatingIndex = idx) } },
                    modifier = Modifier.weight(1f),
                )
            }
            FilterDropdownField(
                label = "Minimum votes",
                options = TMDB_MIN_VOTES.map { it.first },
                selectedIndex = draft.minVotesIndex,
                onSelect = { idx -> onUpdateDraft { it.copy(minVotesIndex = idx) } },
            )

            // Genres + Match Any toggle + Exclude Genres
            FilterMultiSelectSection(
                label = "Genres",
                options = TMDB_ALL_GENRES.map { it to it },
                selected = draft.genres,
                onToggle = { value ->
                    onUpdateDraft { cur ->
                        val next = if (value in cur.genres) cur.genres - value else cur.genres + value
                        cur.copy(genres = next)
                    }
                },
            )
            FilterToggleRow(
                label = "Match any selected genre (OR)",
                checked = draft.matchAnyGenre,
                onCheckedChange = { checked -> onUpdateDraft { it.copy(matchAnyGenre = checked) } },
            )
            FilterMultiSelectSection(
                label = "Exclude genres",
                options = TMDB_ALL_GENRES.map { it to it },
                selected = draft.excludeGenres,
                onToggle = { value ->
                    onUpdateDraft { cur ->
                        val next = if (value in cur.excludeGenres) cur.excludeGenres - value else cur.excludeGenres + value
                        cur.copy(excludeGenres = next)
                    }
                },
            )

            HorizontalDivider(color = tokens.colors.borderSubtle.copy(alpha = 0.6f))

            // Streaming / Watch availability
            FilterDropdownField(
                label = "Watch region",
                options = TMDB_FILTER_REGIONS.map { it.first },
                selectedIndex = draft.regionIndex,
                onSelect = { idx -> onUpdateDraft { it.copy(regionIndex = idx) } },
            )
            FilterMultiSelectSection(
                label = "Streaming platforms",
                options = TMDB_WATCH_PROVIDERS.map { it.name to it.id },
                selected = draft.providerIds,
                onToggle = { value ->
                    onUpdateDraft { cur ->
                        val next = if (value in cur.providerIds) cur.providerIds - value else cur.providerIds + value
                        cur.copy(providerIds = next)
                    }
                },
            )
            FilterMultiSelectSection(
                label = "Availability",
                options = TMDB_MONETIZATION_TYPES,
                selected = draft.monetizationTypes,
                onToggle = { value ->
                    onUpdateDraft { cur ->
                        val next = if (value in cur.monetizationTypes) {
                            cur.monetizationTypes - value
                        } else {
                            cur.monetizationTypes + value
                        }
                        cur.copy(monetizationTypes = next)
                    }
                },
            )

            HorizontalDivider(color = tokens.colors.borderSubtle.copy(alpha = 0.6f))

            // Runtime, Movie Certification, Movie Release Types
            FilterDropdownField(
                label = "Runtime",
                options = TMDB_RUNTIMES.map { it.label },
                selectedIndex = draft.runtimeIndex,
                onSelect = { idx -> onUpdateDraft { it.copy(runtimeIndex = idx) } },
            )
            FilterDropdownField(
                label = "US rating (movies)",
                options = TMDB_CERTIFICATIONS,
                selectedIndex = draft.certificationIndex,
                onSelect = { idx -> onUpdateDraft { it.copy(certificationIndex = idx) } },
            )
            FilterMultiSelectSection(
                label = "Release type (movies)",
                options = TMDB_RELEASE_TYPES,
                selected = draft.releaseTypes,
                onToggle = { value ->
                    onUpdateDraft { cur ->
                        val next = if (value in cur.releaseTypes) cur.releaseTypes - value else cur.releaseTypes + value
                        cur.copy(releaseTypes = next)
                    }
                },
            )

            HorizontalDivider(color = tokens.colors.borderSubtle.copy(alpha = 0.6f))

            // TV-specific filters
            FilterDropdownField(
                label = "Series status (TV)",
                options = TMDB_SERIES_STATUS,
                selectedIndex = draft.seriesStatusIndex,
                onSelect = { idx -> onUpdateDraft { it.copy(seriesStatusIndex = idx) } },
            )
            FilterDropdownField(
                label = "Series type (TV)",
                options = TMDB_SERIES_TYPES,
                selectedIndex = draft.seriesTypeIndex,
                onSelect = { idx -> onUpdateDraft { it.copy(seriesTypeIndex = idx) } },
            )
            FilterMultiSelectSection(
                label = "Networks (TV)",
                options = TMDB_NETWORKS.map { it.name to it.id },
                selected = draft.networkIds,
                onToggle = { value ->
                    onUpdateDraft { cur ->
                        val next = if (value in cur.networkIds) cur.networkIds - value else cur.networkIds + value
                        cur.copy(networkIds = next)
                    }
                },
            )
            FilterToggleRow(
                label = "Screened theatrically (TV)",
                checked = draft.screenedTheatrically,
                onCheckedChange = { checked -> onUpdateDraft { it.copy(screenedTheatrically = checked) } },
            )

            HorizontalDivider(color = tokens.colors.borderSubtle.copy(alpha = 0.6f))

            // Keyword, Actor/Director, Production Studio (resolved via TMDB search)
            FilterTextField(
                label = "Keyword",
                value = draft.keywordQuery,
                placeholder = "e.g. time travel, cyberpunk",
                onValueChange = { raw -> onUpdateDraft { it.copy(keywordQuery = raw) } },
            )
            FilterTextField(
                label = "Cast or Director (movies)",
                value = draft.personQuery,
                placeholder = "e.g. Christopher Nolan",
                onValueChange = { raw -> onUpdateDraft { it.copy(personQuery = raw) } },
            )
            FilterTextField(
                label = "Production Studio",
                value = draft.companyQuery,
                placeholder = "e.g. A24, Studio Ghibli",
                onValueChange = { raw -> onUpdateDraft { it.copy(companyQuery = raw) } },
            )

            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun FilterTextField(
    label: String,
    value: String,
    placeholder: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text,
) {
    val tokens = MaterialTheme.wb
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = tokens.colors.textSecondary,
        )
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            placeholder = {
                Text(
                    text = placeholder,
                    color = tokens.colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = tokens.colors.accent,
                unfocusedBorderColor = tokens.colors.borderSubtle,
                focusedTextColor = tokens.colors.textPrimary,
                unfocusedTextColor = tokens.colors.textPrimary,
                focusedContainerColor = tokens.colors.surfaceContainerHigh,
                unfocusedContainerColor = tokens.colors.surfaceContainerHigh,
            ),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun FilterToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val tokens = MaterialTheme.wb
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = tokens.colors.textPrimary,
            modifier = Modifier.weight(1f).padding(end = 8.dp),
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = tokens.colors.onAccent,
                checkedTrackColor = tokens.colors.accent,
            ),
        )
    }
}

@Composable
private fun FilterDropdownField(
    label: String,
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.wb
    var expanded by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    val interaction = rememberFocusInteraction()
    val currentText = options.getOrNull(selectedIndex) ?: options.firstOrNull().orEmpty()

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = tokens.colors.textSecondary,
        )
        Box(modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .adaptiveFocus(interaction, shape, scale = false)
                    .clip(shape)
                    .background(tokens.colors.surfaceContainerHigh)
                    .border(1.dp, tokens.colors.borderSubtle, shape)
                    .clickable(
                        interactionSource = interaction,
                        indication = LocalIndication.current,
                        onClick = { expanded = true },
                    )
                    .padding(horizontal = 12.dp, vertical = 11.dp),
            ) {
                Text(
                    text = currentText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = tokens.colors.textSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                containerColor = tokens.colors.surfaceCard,
            ) {
                options.forEachIndexed { idx, opt ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = opt,
                                color = if (idx == selectedIndex) tokens.colors.accent else tokens.colors.textPrimary,
                                fontWeight = if (idx == selectedIndex) FontWeight.SemiBold else FontWeight.Normal,
                            )
                        },
                        onClick = {
                            onSelect(idx)
                            expanded = false
                        },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterMultiSelectSection(
    label: String,
    options: List<Pair<String, String>>,
    selected: Set<String>,
    onToggle: (String) -> Unit,
) {
    val tokens = MaterialTheme.wb
    var expanded by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    val headerInteraction = rememberFocusInteraction()
    val heading = if (selected.isEmpty()) label else "$label (${selected.size})"

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(tokens.colors.surfaceContainerHigh.copy(alpha = 0.65f))
            .border(1.dp, tokens.colors.borderSubtle, shape),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .adaptiveFocus(headerInteraction, shape, scale = false)
                .clickable(
                    interactionSource = headerInteraction,
                    indication = LocalIndication.current,
                    onClick = { expanded = !expanded },
                )
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Text(
                text = heading,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected.isNotEmpty()) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected.isNotEmpty()) tokens.colors.accent else tokens.colors.textPrimary,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = null,
                tint = tokens.colors.textSecondary,
                modifier = Modifier.size(18.dp),
            )
        }

        if (expanded) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
            ) {
                options.forEach { (name, value) ->
                    val on = value in selected
                    val chipShape = RoundedCornerShape(999.dp)
                    val chipInteraction = rememberFocusInteraction()
                    Box(
                        modifier = Modifier
                            .adaptiveFocus(chipInteraction, chipShape, scale = false)
                            .clip(chipShape)
                            .background(if (on) tokens.colors.accent else tokens.colors.surface)
                            .border(
                                width = 1.dp,
                                color = if (on) tokens.colors.accent else tokens.colors.borderSubtle,
                                shape = chipShape,
                            )
                            .clickable(
                                interactionSource = chipInteraction,
                                indication = LocalIndication.current,
                                onClick = { onToggle(value) },
                            )
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = name,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (on) tokens.colors.onAccent else tokens.colors.textPrimary,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}
