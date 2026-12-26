package space.nicart.watchbox.ui.search

import androidx.compose.foundation.shape.CircleShape
import space.nicart.watchbox.core.ui.WbTokens
import space.nicart.watchbox.core.ui.cinemaPressScale
import space.nicart.watchbox.core.ui.tvParallaxContent
import space.nicart.watchbox.core.ui.wbType

import android.graphics.drawable.Drawable
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import space.nicart.watchbox.R
import space.nicart.watchbox.core.ui.LocalFoldableState
import space.nicart.watchbox.core.ui.LocalLayoutMetrics
import space.nicart.watchbox.core.ui.LocalPosterScale
import space.nicart.watchbox.core.ui.LocalReduceMotion
import space.nicart.watchbox.core.ui.WbMotion
import space.nicart.watchbox.core.ui.adaptiveFocus
import space.nicart.watchbox.core.ui.gridColumnsScaled
import space.nicart.watchbox.core.ui.rememberFocusInteraction
import space.nicart.watchbox.core.ui.wb
import space.nicart.watchbox.data.remote.TmdbPerson
import space.nicart.watchbox.data.remote.TmdbSearchPerson
import space.nicart.watchbox.domain.AnimeCard
import space.nicart.watchbox.domain.TmdbSearchBundle
import space.nicart.watchbox.extension.SourceCollection
import space.nicart.watchbox.ui.components.NavOverlayPadding
import space.nicart.watchbox.ui.components.PosterMetrics
import space.nicart.watchbox.ui.components.WbAsyncImage
import space.nicart.watchbox.ui.components.WbSearchField
import space.nicart.watchbox.ui.components.WbBackButton
import space.nicart.watchbox.ui.components.rememberShimmerBrush
import space.nicart.watchbox.ui.components.sectionHorizontalPadding
import space.nicart.watchbox.ui.extensions.ExtensionIconSlot
import java.util.Locale

/**
 * Search: elevated search bar with source scope selector, recent search chips with
 * individual removal, skeleton loading grid, and grouped/full-grid results.
 */
@Composable
fun SearchScreen(
    viewModel: SearchViewModel,
    onOpenAnime: (AnimeCard) -> Unit,
    modifier: Modifier = Modifier,
    onOpenPerson: ((TmdbPerson, Long) -> Unit)? = null,
    onBack: (() -> Unit)? = null,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val tokens = MaterialTheme.wb
    val focusManager = LocalFocusManager.current

    val iconBySourceId = remember(state.sources) {
        state.sources.associate { it.id to it.icon }
    }
    val selectedSource = remember(state.sources, state.selectedSourceId) {
        state.sources.firstOrNull { it.id == state.selectedSourceId }
    }
    val totalMatches = remember(state.results) {
        state.results.sumOf { it.items.size }
    }

    val foldable = LocalFoldableState.current

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val padding = sectionHorizontalPadding(maxWidth)
        val isUnfolded = maxWidth >= 600.dp
        val paneGap = foldable.hingeAwareGap(14.dp)
        val columns = LocalLayoutMetrics.current
            .gridColumnsScaled(LocalPosterScale.current)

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
            // Elevated Search Header
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = padding)
                    .padding(top = 12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (onBack != null) {
                        WbBackButton(onClick = onBack, frameless = true)
                    }
                    Text(
                        text = stringResource(R.string.title_search),
                        style = MaterialTheme.typography.headlineMedium,
                        color = tokens.colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )

                    SearchCollectionSwitch(
                        active = state.activeCollection,
                        onSelect = viewModel::onSelectCollection,
                    )
                }

                Spacer(Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    WbSearchField(
                        value = state.query,
                        onValueChange = viewModel::onQueryChange,
                        placeholder = stringResource(
                            if (state.tmdbExclusiveMode) {
                                R.string.search_tmdb_hint
                            } else {
                                R.string.empty_search_hint
                            },
                        ),
                        onSubmit = {
                            viewModel.submit()
                            focusManager.clearFocus()
                        },
                        modifier = Modifier.weight(1f),
                    )

                    if (state.query.isNotBlank()) {
                        SearchActionButton(
                            label = null,
                            icon = Icons.Rounded.Search,
                            contentDescription = stringResource(R.string.search_action_go),
                            primary = true,
                            onClick = {
                                viewModel.submit()
                                focusManager.clearFocus()
                            },
                        )
                    }
                }

                // Category filter chips in TMDB-exclusive mode, or extension scope picker otherwise.
                if (state.tmdbExclusiveMode) {
                    if (state.hasSearched && !state.tmdbResults.isEmpty) {
                        Spacer(Modifier.height(10.dp))
                        TmdbSearchFilterRow(
                            bundle = state.tmdbResults,
                            selected = state.tmdbFilter,
                            onSelect = viewModel::onSelectTmdbFilter,
                        )
                    }
                } else if (state.sources.size > 1) {
                    Spacer(Modifier.height(10.dp))
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        item(key = "all") {
                            SearchScopeChip(
                                label = stringResource(R.string.search_all_sources),
                                selected = state.selectedSourceId == null,
                                leadingIcon = Icons.Rounded.TravelExplore,
                                onClick = { viewModel.onSelectSource(null) },
                            )
                        }
                        items(items = state.sources, key = { it.id }) { source ->
                            SearchScopeChip(
                                label = source.name,
                                selected = state.selectedSourceId == source.id,
                                sourceIcon = source.icon,
                                onClick = { viewModel.onSelectSource(source.id) },
                            )
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
            }

            // Content Area
            Box(modifier = Modifier.fillMaxSize()) {
                when {
                    state.isLoading -> SearchSkeletonGrid(
                        columns = columns,
                        padding = padding,
                        statusText = if (state.tmdbExclusiveMode) {
                            stringResource(R.string.search_tmdb_loading)
                        } else {
                            selectedSource?.let {
                                stringResource(R.string.search_loading_source, it.name)
                            } ?: if (state.sources.size == 1) {
                                stringResource(R.string.search_loading_source, state.sources.first().name)
                            } else {
                                stringResource(R.string.search_loading_all, state.sources.size)
                            }
                        },
                    )

                    state.hasNoSources -> SearchStatusCard(
                        icon = Icons.Rounded.Extension,
                        title = stringResource(R.string.empty_no_sources_title),
                        body = stringResource(R.string.empty_no_sources_body),
                        modifier = Modifier.padding(horizontal = padding),
                    )

                    state.query.isBlank() -> {
                        val idleBody = if (state.tmdbExclusiveMode) {
                            stringResource(R.string.search_tmdb_idle_body)
                        } else {
                            selectedSource?.let {
                                stringResource(R.string.search_idle_body_single, it.name)
                            } ?: if (state.sources.size == 1) {
                                stringResource(R.string.search_idle_body_single, state.sources.first().name)
                            } else {
                                stringResource(R.string.search_idle_body_all, state.sources.size)
                            }
                        }

                        LazyColumn(
                            contentPadding = PaddingValues(
                                start = padding,
                                end = padding,
                                bottom = 24.dp + NavOverlayPadding,
                            ),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            if (isUnfolded && state.recentSearches.isNotEmpty()) {
                                // Unfolded foldable / tablet: split recent searches and search guide
                                // across the hinge so neither card straddles the crease.
                                item(key = "idle-two-pane") {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(paneGap),
                                        verticalAlignment = Alignment.Top,
                                    ) {
                                        RecentSearchesCard(
                                            terms = state.recentSearches,
                                            onSelect = { term ->
                                                viewModel.submitTerm(term)
                                                focusManager.clearFocus()
                                            },
                                            onRemove = viewModel::removeRecent,
                                            onClear = viewModel::clearRecent,
                                            modifier = Modifier.weight(1f),
                                        )
                                        SearchIdleBannerCard(
                                            title = stringResource(R.string.search_idle_title),
                                            body = idleBody,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                            } else {
                                if (state.recentSearches.isNotEmpty()) {
                                    item(key = "recent") {
                                        RecentSearchesCard(
                                            terms = state.recentSearches,
                                            onSelect = { term ->
                                                viewModel.submitTerm(term)
                                                focusManager.clearFocus()
                                            },
                                            onRemove = viewModel::removeRecent,
                                            onClear = viewModel::clearRecent,
                                        )
                                    }
                                }

                                item(key = "idle-guide") {
                                    SearchIdleBannerCard(
                                        title = stringResource(R.string.search_idle_title),
                                        body = idleBody,
                                        modifier = if (isUnfolded) {
                                            Modifier.widthIn(max = 560.dp)
                                        } else {
                                            Modifier
                                        },
                                    )
                                }
                            }
                        }
                    }

                    state.hasSearched && !state.hasAnyResults && state.errorMessage != null -> {
                        SearchStatusCard(
                            icon = Icons.Rounded.SearchOff,
                            title = stringResource(R.string.empty_search_title),
                            body = state.errorMessage.orEmpty(),
                            actionLabel = stringResource(R.string.action_retry),
                            actionIcon = Icons.Rounded.Refresh,
                            onAction = viewModel::retry,
                            modifier = Modifier.padding(horizontal = padding),
                        )
                    }

                    state.hasSearched && !state.hasAnyResults -> {
                        val canWiden = !state.tmdbExclusiveMode &&
                            state.selectedSourceId != null &&
                            state.sources.size > 1
                        SearchStatusCard(
                            icon = Icons.Rounded.SearchOff,
                            title = stringResource(R.string.empty_search_title),
                            body = stringResource(R.string.search_empty_body),
                            actionLabel = if (canWiden) {
                                stringResource(R.string.search_action_all_sources)
                            } else {
                                null
                            },
                            actionIcon = if (canWiden) Icons.Rounded.TravelExplore else null,
                            onAction = if (canWiden) {
                                { viewModel.onSelectSource(null) }
                            } else {
                                null
                            },
                            modifier = Modifier.padding(horizontal = padding),
                        )
                    }

                    state.tmdbExclusiveMode -> TmdbExclusiveSearchResults(
                        bundle = state.tmdbResults,
                        filter = state.tmdbFilter,
                        columns = columns,
                        padding = padding,
                        onSelectFilter = viewModel::onSelectTmdbFilter,
                        onOpenAnime = onOpenAnime,
                        onOpenPerson = { person ->
                            onOpenPerson?.invoke(person.toPerson(), state.rentaroSourceId)
                        },
                    )

                    // Single source result set -> full poster grid with elevated source header.
                    state.results.size == 1 -> {
                        val row = state.results.single()
                        val canWiden = state.selectedSourceId != null && state.sources.size > 1
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(columns),
                            contentPadding = PaddingValues(
                                start = padding,
                                end = padding,
                                bottom = 24.dp + NavOverlayPadding,
                            ),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            item(key = "source-header-${row.sourceId}", span = {
                                GridItemSpan(maxLineSpan)
                            }) {
                                SearchSourceResultHeader(
                                    title = row.title,
                                    count = row.items.size,
                                    icon = iconBySourceId[row.sourceId],
                                    actionLabel = if (canWiden) {
                                        stringResource(R.string.search_action_all_sources)
                                    } else {
                                        null
                                    },
                                    onAction = if (canWiden) {
                                        { viewModel.onSelectSource(null) }
                                    } else {
                                        null
                                    },
                                )
                            }

                            gridItems(items = row.items, key = { it.key }) { card ->
                                SearchPosterCard(
                                    card = card,
                                    width = null,
                                    onClick = { onOpenAnime(card) },
                                )
                            }
                        }
                    }

                    // Multi-source results -> summary strip + elevated source sections with horizontal rails.
                    else -> LazyColumn(
                        contentPadding = PaddingValues(bottom = 24.dp + NavOverlayPadding),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        item(key = "summary") {
                            SearchResultSummaryBar(
                                totalResults = totalMatches,
                                sourceCount = state.results.size,
                                modifier = Modifier.padding(horizontal = padding),
                            )
                        }

                        items(items = state.results, key = { it.sourceId }) { row ->
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                SearchSourceResultHeader(
                                    title = row.title,
                                    count = row.items.size,
                                    icon = iconBySourceId[row.sourceId],
                                    actionLabel = stringResource(R.string.action_view_all),
                                    onAction = { viewModel.onSelectSource(row.sourceId) },
                                    modifier = Modifier.padding(horizontal = padding),
                                )
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = padding),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    items(items = row.items, key = { it.key }) { card ->
                                        SearchPosterCard(
                                            card = card,
                                            width = PosterMetrics.Width * LocalPosterScale.current,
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

// ------------------------------------------------------------ Shared Search Components

@Composable
internal fun SearchScopeChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    leadingIcon: ImageVector? = null,
    sourceIcon: Drawable? = null,
) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()
    val shape = RoundedCornerShape(WbTokens.Radius.glassCapsule)
    val bg = if (selected) tokens.colors.accent else Color.Transparent
    val content = if (selected) tokens.colors.onAccent else tokens.colors.textSecondary

    Row(
        modifier = Modifier
            .adaptiveFocus(interaction, shape, scale = false)
            .cinemaPressScale(interaction)
            .clip(shape)
            .background(bg)
            .then(
                if (selected) Modifier else Modifier.border(1.dp, tokens.colors.borderDefault, shape),
            )
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        when {
            sourceIcon != null -> ExtensionIconSlot(
                drawable = sourceIcon,
                iconUrl = null,
                modifier = Modifier
                    .size(18.dp)
                    .clip(RoundedCornerShape(5.dp)),
            )

            leadingIcon != null -> Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = content,
                modifier = Modifier.size(16.dp),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = content,
            maxLines = 1,
        )
    }
}

@Composable
internal fun SearchActionButton(
    label: String?,
    onClick: () -> Unit,
    icon: ImageVector? = null,
    contentDescription: String? = null,
    primary: Boolean = false,
) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()
    val shape = RoundedCornerShape(WbTokens.Radius.glassCapsule)
    val fill = if (primary) tokens.colors.heroPrimaryCta else tokens.colors.surfaceContainerHigh
    val tint = if (primary) tokens.colors.heroOnPrimaryCta else tokens.colors.textPrimary

    Row(
        modifier = Modifier
            .adaptiveFocus(interaction, shape, scale = false)
            .cinemaPressScale(interaction)
            .clip(shape)
            .background(fill)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(horizontal = if (label != null) 16.dp else 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(18.dp),
            )
        }
        if (label != null) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = tint,
                maxLines = 1,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RecentSearchesCard(
    terms: List<String>,
    onSelect: (String) -> Unit,
    onRemove: (String) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.wb
    val clearInteraction = rememberFocusInteraction()
    val cardShape = RoundedCornerShape(WbTokens.Radius.sheet)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(tokens.colors.surfaceContainerLow)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(tokens.colors.accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.History,
                    contentDescription = null,
                    tint = tokens.colors.accent,
                    modifier = Modifier.size(17.dp),
                )
            }
            Text(
                text = stringResource(R.string.search_recent_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = tokens.colors.textPrimary,
                modifier = Modifier.weight(1f),
            )
            val clearShape = RoundedCornerShape(WbTokens.Radius.glassCapsule)
            Box(
                modifier = Modifier
                    .adaptiveFocus(clearInteraction, clearShape, scale = false)
                    .clip(clearShape)
                    .background(tokens.colors.surfaceContainerHigh)
                    .clickable(
                        interactionSource = clearInteraction,
                        indication = LocalIndication.current,
                        onClick = onClear,
                    )
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text(
                    text = stringResource(R.string.search_recent_clear),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = tokens.colors.textSecondary,
                )
            }
        }

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            terms.forEach { term ->
                RecentTermChip(
                    term = term,
                    onSelect = { onSelect(term) },
                    onRemove = { onRemove(term) },
                )
            }
        }
    }
}

@Composable
private fun RecentTermChip(
    term: String,
    onSelect: () -> Unit,
    onRemove: () -> Unit,
) {
    val tokens = MaterialTheme.wb
    val selectInteraction = rememberFocusInteraction()
    val removeInteraction = rememberFocusInteraction()
    val shape = RoundedCornerShape(WbTokens.Radius.glassCapsule)

    Row(
        modifier = Modifier
            .clip(shape)
            .background(tokens.colors.surfaceContainerHigh),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .adaptiveFocus(selectInteraction, shape, scale = false)
                .clip(shape)
                .clickable(
                    interactionSource = selectInteraction,
                    indication = LocalIndication.current,
                    onClick = onSelect,
                )
                .padding(start = 10.dp, end = 6.dp, top = 7.dp, bottom = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = tokens.colors.textMuted,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = term,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = tokens.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Box(
            modifier = Modifier
                .adaptiveFocus(removeInteraction, RoundedCornerShape(8.dp), scale = false)
                .clip(RoundedCornerShape(8.dp))
                .clickable(
                    interactionSource = removeInteraction,
                    indication = LocalIndication.current,
                    onClick = onRemove,
                )
                .padding(horizontal = 7.dp, vertical = 7.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = stringResource(R.string.library_remove),
                tint = tokens.colors.textMuted,
                modifier = Modifier.size(13.dp),
            )
        }
    }
}

@Composable
internal fun SearchIdleBannerCard(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.wb
    val shape = RoundedCornerShape(WbTokens.Radius.sheet)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.horizontalGradient(
                    colors = listOf(
                        tokens.colors.accent.copy(alpha = 0.14f),
                        tokens.colors.surfaceContainerHigh,
                    ),
                ),
            )
            .padding(20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(tokens.colors.accent.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.TravelExplore,
                contentDescription = null,
                tint = tokens.colors.accent,
                modifier = Modifier.size(22.dp),
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = tokens.colors.textPrimary,
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = tokens.colors.textSecondary,
            )
        }
    }
}

@Composable
internal fun SearchResultSummaryBar(
    totalResults: Int,
    sourceCount: Int,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.wb
    val resultsLabel = if (totalResults == 1) {
        stringResource(R.string.search_results_summary_one)
    } else {
        stringResource(R.string.search_results_summary_many, totalResults)
    }
    val sourcesLabel = if (sourceCount == 1) {
        stringResource(R.string.search_results_sources_one)
    } else {
        stringResource(R.string.search_results_sources_many, sourceCount)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(WbTokens.Radius.glassCapsule))
            .background(tokens.colors.surfaceContainerLow)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.Search,
            contentDescription = null,
            tint = tokens.colors.accent,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = "$resultsLabel $sourcesLabel",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium,
            color = tokens.colors.textSecondary,
        )
    }
}

@Composable
internal fun SearchSourceResultHeader(
    title: String,
    count: Int,
    icon: Drawable?,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (icon != null) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(tokens.colors.surfaceContainerHigh),
                    contentAlignment = Alignment.Center,
                ) {
                    ExtensionIconSlot(
                        drawable = icon,
                        iconUrl = null,
                        modifier = Modifier
                            .size(22.dp)
                            .clip(RoundedCornerShape(6.dp)),
                    )
                }
            }

            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = tokens.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(WbTokens.Radius.glassCapsule))
                    .background(tokens.colors.surfaceContainerHigh)
                    .padding(horizontal = 9.dp, vertical = 2.dp),
            ) {
                Text(
                    text = "$count",
                    style = MaterialTheme.wbType.tabularSm,
                    fontWeight = FontWeight.Medium,
                    color = tokens.colors.textMuted,
                )
            }
        }

        if (actionLabel != null && onAction != null) {
            val shape = RoundedCornerShape(WbTokens.Radius.glassCapsule)
            Row(
                modifier = Modifier
                    .adaptiveFocus(interaction, shape, scale = false)
                    .cinemaPressScale(interaction)
                    .clip(shape)
                    .background(tokens.colors.surfaceContainerHigh)
                    .clickable(
                        interactionSource = interaction,
                        indication = LocalIndication.current,
                        onClick = onAction,
                    )
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = tokens.colors.accent,
                    maxLines = 1,
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = tokens.colors.accent,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}

@Composable
internal fun SearchSkeletonGrid(
    columns: Int,
    padding: Dp,
    statusText: String,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.wb
    val shimmer = rememberShimmerBrush()
    val posterShape = RoundedCornerShape(WbTokens.Radius.poster)

    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        contentPadding = PaddingValues(
            start = padding,
            end = padding,
            bottom = 24.dp + NavOverlayPadding,
        ),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier.fillMaxSize(),
    ) {
        item(key = "loading-status", span = { GridItemSpan(maxLineSpan) }) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(WbTokens.Radius.glassCapsule))
                    .background(tokens.colors.surfaceContainerLow)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CircularProgressIndicator(
                    color = tokens.colors.accent,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = tokens.colors.textSecondary,
                )
            }
        }

        items(columns * 2) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(PosterMetrics.PORTRAIT_ASPECT)
                        .clip(posterShape)
                        .background(shimmer),
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.75f)
                        .height(12.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(shimmer),
                )
            }
        }
    }
}

@Composable
internal fun SearchStatusCard(
    icon: ImageVector,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    actionIcon: ImageVector? = null,
    onAction: (() -> Unit)? = null,
) {
    val tokens = MaterialTheme.wb
    val shape = RoundedCornerShape(WbTokens.Radius.sheet)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 18.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 440.dp)
                .fillMaxWidth()
                .clip(shape)
                .background(tokens.colors.surfaceContainerLow)
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(tokens.colors.accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tokens.colors.accent,
                    modifier = Modifier.size(26.dp),
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = tokens.colors.textPrimary,
                textAlign = TextAlign.Center,
            )
            if (body.isNotBlank()) {
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.colors.textMuted,
                    textAlign = TextAlign.Center,
                )
            }
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(4.dp))
                SearchActionButton(
                    label = actionLabel,
                    icon = actionIcon,
                    primary = true,
                    onClick = onAction,
                )
            }
        }
    }
}

@Composable
internal fun SearchPosterCard(
    card: AnimeCard,
    width: Dp?,
    onClick: () -> Unit,
) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()
    val shape = RoundedCornerShape(WbTokens.Radius.poster)

    Column(
        modifier = if (width != null) Modifier.width(width) else Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(PosterMetrics.PORTRAIT_ASPECT)
                .adaptiveFocus(interaction, shape)
                .cinemaPressScale(interaction)
                .clip(shape)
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
                fallbackLabel = card.title,
                modifier = Modifier
                    .fillMaxSize()
                    .tvParallaxContent(interaction),
            )

        }

        val meta = card.year?.takeIf { it.isNotBlank() } ?: card.sourceName.takeIf { it.isNotBlank() }
        Text(
            text = card.title,
            style = MaterialTheme.wbType.editorialCardTitle,
            color = tokens.colors.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
        if (card.rating > 0.0 || meta != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.padding(horizontal = 2.dp),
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
                        style = MaterialTheme.wbType.tabularSm.copy(
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = tokens.colors.warning,
                        maxLines = 1,
                    )
                }
                if (meta != null) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.colors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchCollectionSwitch(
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
        label = "searchSwitchSlide",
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
                SearchCollectionSegment(
                    icon = Icons.Rounded.Movie,
                    label = stringResource(R.string.search_mode_movies_tv),
                    selected = active != SourceCollection.SHORT_REELS,
                    onClick = { onSelect(SourceCollection.STANDARD) },
                )
                SearchCollectionSegment(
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
private fun SearchCollectionSegment(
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
        label = "searchCollectionTint",
    )

    Row(
        modifier = Modifier
            .defaultMinSize(minHeight = 32.dp)
            .adaptiveFocus(interaction, segmentShape, scale = false)
            .cinemaPressScale(interaction)
            .clip(segmentShape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentTint,
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = contentTint,
            maxLines = 1,
            softWrap = false,
        )
    }
}

// ------------------------------------------------------------ TMDB-Exclusive Search Results

private data class TmdbFilterTabItem(
    val filter: TmdbSearchFilter,
    val label: String,
    val icon: ImageVector,
)

@Composable
internal fun TmdbSearchFilterRow(
    bundle: TmdbSearchBundle,
    selected: TmdbSearchFilter,
    onSelect: (TmdbSearchFilter) -> Unit,
) {
    val tokens = MaterialTheme.wb
    val reduceMotion = LocalReduceMotion.current
    val allLabel = stringResource(R.string.search_tmdb_filter_all)
    val moviesLabel = stringResource(R.string.search_tmdb_filter_movies)
    val tvLabel = stringResource(R.string.search_tmdb_filter_tv)
    val peopleLabel = stringResource(R.string.search_tmdb_filter_people)

    val tabs = remember(bundle, allLabel, moviesLabel, tvLabel, peopleLabel) {
        buildList {
            add(TmdbFilterTabItem(TmdbSearchFilter.ALL, allLabel, Icons.Rounded.GridView))
            if (bundle.movies.isNotEmpty()) {
                add(TmdbFilterTabItem(TmdbSearchFilter.MOVIES, moviesLabel, Icons.Rounded.Movie))
            }
            if (bundle.tv.isNotEmpty()) {
                add(TmdbFilterTabItem(TmdbSearchFilter.TV, tvLabel, Icons.Rounded.Tv))
            }
            if (bundle.people.isNotEmpty()) {
                add(TmdbFilterTabItem(TmdbSearchFilter.PEOPLE, peopleLabel, Icons.Rounded.Person))
            }
        }
    }
    if (tabs.size <= 1) return

    val selectedIndex = tabs.indexOfFirst { it.filter == selected }.coerceAtLeast(0)
    val animatedIndex by animateFloatAsState(
        targetValue = selectedIndex.toFloat(),
        animationSpec = if (reduceMotion) {
            tween(durationMillis = 0)
        } else {
            spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMediumLow,
            )
        },
        label = "tmdbSearchTabSlide",
    )

    val pillShape = RoundedCornerShape(10.dp)
    val pillColor = if (tokens.colors.isLight) {
        tokens.colors.surfaceContainerHigh
    } else {
        Color.White.copy(alpha = 0.12f)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
    ) {
        Layout(
            content = {
                // Sliding rounded tonal highlight behind the active tab.
                Box(
                    modifier = Modifier
                        .clip(pillShape)
                        .background(pillColor),
                )

                tabs.forEach { tab ->
                    TmdbFilterTabButton(
                        label = tab.label,
                        icon = tab.icon,
                        selected = tab.filter == selected,
                        onClick = { onSelect(tab.filter) },
                    )
                }
            },
        ) { measurables, constraints ->
            val gapPx = 6.dp.roundToPx()
            val itemMeasurables = measurables.drop(1)
            val unconstrained = constraints.copy(minWidth = 0, minHeight = 0)
            val itemPlaceables = itemMeasurables.map { it.measure(unconstrained) }
            val height = itemPlaceables.maxOfOrNull { it.height } ?: 0

            val xOffsets = IntArray(itemPlaceables.size)
            var cursorX = 0
            itemPlaceables.forEachIndexed { index, placeable ->
                xOffsets[index] = cursorX
                cursorX += placeable.width + if (index < itemPlaceables.lastIndex) gapPx else 0
            }
            val totalWidth = cursorX.coerceIn(constraints.minWidth, constraints.maxWidth)

            val clampedIndex = animatedIndex.coerceIn(0f, (itemPlaceables.size - 1).coerceAtLeast(0).toFloat())
            val floorIdx = clampedIndex.toInt().coerceIn(0, itemPlaceables.lastIndex)
            val ceilIdx = (floorIdx + 1).coerceAtMost(itemPlaceables.lastIndex)
            val fraction = clampedIndex - floorIdx

            val indicatorX = (xOffsets[floorIdx] + (xOffsets[ceilIdx] - xOffsets[floorIdx]) * fraction).roundToInt()
            val indicatorW = (
                itemPlaceables[floorIdx].width +
                    (itemPlaceables[ceilIdx].width - itemPlaceables[floorIdx].width) * fraction
                ).roundToInt().coerceAtLeast(0)

            val indicatorPlaceable = measurables[0].measure(
                Constraints.fixed(width = indicatorW, height = height),
            )

            layout(totalWidth, height) {
                indicatorPlaceable.placeRelative(indicatorX, 0)
                itemPlaceables.forEachIndexed { index, placeable ->
                    placeable.placeRelative(xOffsets[index], (height - placeable.height) / 2)
                }
            }
        }
    }
}

@Composable
private fun TmdbFilterTabButton(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val tokens = MaterialTheme.wb
    val reduceMotion = LocalReduceMotion.current
    val interaction = rememberFocusInteraction()
    val tabShape = RoundedCornerShape(10.dp)

    val contentColor by animateColorAsState(
        targetValue = if (selected) tokens.colors.textPrimary else tokens.colors.textMuted,
        animationSpec = WbMotion.orSnap(reduceMotion, WbMotion.fastEffects()),
        label = "tmdbFilterTabTint",
    )

    Row(
        modifier = Modifier
            .defaultMinSize(minHeight = 38.dp)
            .adaptiveFocus(interaction, tabShape, scale = false)
            .cinemaPressScale(interaction)
            .clip(tabShape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = contentColor,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun TmdbExclusiveSearchResults(
    bundle: TmdbSearchBundle,
    filter: TmdbSearchFilter,
    columns: Int,
    padding: Dp,
    onSelectFilter: (TmdbSearchFilter) -> Unit,
    onOpenAnime: (AnimeCard) -> Unit,
    onOpenPerson: (TmdbSearchPerson) -> Unit,
) {
    if (filter == TmdbSearchFilter.PEOPLE) {
        LazyColumn(
            contentPadding = PaddingValues(
                start = padding,
                end = padding,
                bottom = 24.dp + NavOverlayPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "tmdb-people-header") {
                SearchSourceResultHeader(
                    title = stringResource(R.string.search_tmdb_people_heading),
                    count = bundle.people.size,
                    icon = null,
                )
            }
            items(items = bundle.people, key = { "person-${it.id}" }) { person ->
                SearchPersonRow(
                    person = person,
                    onClick = { onOpenPerson(person) },
                )
            }
        }
        return
    }

    val titles = when (filter) {
        TmdbSearchFilter.ALL -> bundle.allTitles
        TmdbSearchFilter.MOVIES -> bundle.movies
        TmdbSearchFilter.TV -> bundle.tv
        TmdbSearchFilter.PEOPLE -> emptyList()
    }
    val heading = when (filter) {
        TmdbSearchFilter.ALL -> stringResource(R.string.search_tmdb_titles_heading)
        TmdbSearchFilter.MOVIES -> stringResource(R.string.search_tmdb_filter_movies)
        TmdbSearchFilter.TV -> stringResource(R.string.search_tmdb_filter_tv)
        TmdbSearchFilter.PEOPLE -> stringResource(R.string.search_tmdb_people_heading)
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        contentPadding = PaddingValues(
            start = padding,
            end = padding,
            bottom = 24.dp + NavOverlayPadding,
        ),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        if (filter == TmdbSearchFilter.ALL && bundle.people.isNotEmpty()) {
            item(key = "tmdb-people-rail-header", span = { GridItemSpan(maxLineSpan) }) {
                SearchSourceResultHeader(
                    title = stringResource(R.string.search_tmdb_people_heading),
                    count = bundle.people.size,
                    icon = null,
                    actionLabel = if (bundle.people.size > 4) {
                        stringResource(R.string.action_view_all)
                    } else {
                        null
                    },
                    onAction = if (bundle.people.size > 4) {
                        { onSelectFilter(TmdbSearchFilter.PEOPLE) }
                    } else {
                        null
                    },
                )
            }
            item(key = "tmdb-people-rail", span = { GridItemSpan(maxLineSpan) }) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    items(items = bundle.people.take(12), key = { "rail-person-${it.id}" }) { person ->
                        SearchPersonPillCard(
                            person = person,
                            onClick = { onOpenPerson(person) },
                        )
                    }
                }
            }
        }

        if (titles.isNotEmpty()) {
            item(key = "tmdb-titles-header", span = { GridItemSpan(maxLineSpan) }) {
                SearchSourceResultHeader(
                    title = heading,
                    count = titles.size,
                    icon = null,
                )
            }
            gridItems(items = titles, key = { it.key }) { card ->
                SearchPosterCard(
                    card = card,
                    width = null,
                    onClick = { onOpenAnime(card) },
                )
            }
        }
    }
}

@Composable
internal fun SearchPersonPillCard(
    person: TmdbSearchPerson,
    onClick: () -> Unit,
) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()
    val cardShape = RoundedCornerShape(14.dp)

    Column(
        modifier = Modifier
            .width(92.dp)
            .adaptiveFocus(interaction, cardShape, scale = false)
            .cinemaPressScale(interaction)
            .clip(cardShape)
            .background(tokens.colors.surfaceContainerLow)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(tokens.colors.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            if (!person.profileUrl.isNullOrBlank()) {
                WbAsyncImage(
                    url = person.profileUrl,
                    contentDescription = person.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Text(
                    text = person.name.take(1).uppercase(),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = tokens.colors.textSecondary,
                )
            }
        }
        Text(
            text = person.name,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = tokens.colors.textPrimary,
            textAlign = TextAlign.Center,
            minLines = 2,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (person.knownForDepartment.isNotBlank()) {
            Text(
                text = person.knownForDepartment,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                color = tokens.colors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun SearchPersonRow(
    person: TmdbSearchPerson,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()
    val rowShape = RoundedCornerShape(14.dp)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .adaptiveFocus(interaction, rowShape, scale = false)
            .cinemaPressScale(interaction)
            .clip(rowShape)
            .background(tokens.colors.surfaceContainerLow)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(CircleShape)
                .background(tokens.colors.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            if (!person.profileUrl.isNullOrBlank()) {
                WbAsyncImage(
                    url = person.profileUrl,
                    contentDescription = person.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Text(
                    text = person.name.take(1).uppercase(),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = tokens.colors.textSecondary,
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = person.name,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = tokens.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val subtitle = buildList {
                if (person.knownForDepartment.isNotBlank()) add(person.knownForDepartment)
                if (person.knownForTitles.isNotEmpty()) {
                    add(person.knownForTitles.joinToString(", "))
                }
            }.joinToString(" · ")
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = tokens.colors.textMuted,
            modifier = Modifier.size(20.dp),
        )
    }
}
