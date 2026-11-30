package space.nicart.watchbox.ui.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import space.nicart.watchbox.R
import space.nicart.watchbox.core.ui.LocalPosterScale
import space.nicart.watchbox.core.ui.wb
import space.nicart.watchbox.domain.AnimeCard
import space.nicart.watchbox.ui.components.WbSearchField
import space.nicart.watchbox.ui.components.rememberShimmerBrush
import space.nicart.watchbox.ui.search.RecentSearchesCard
import space.nicart.watchbox.ui.search.SearchActionButton
import space.nicart.watchbox.ui.search.SearchIdleBannerCard
import space.nicart.watchbox.ui.search.SearchResultSummaryBar
import space.nicart.watchbox.ui.search.SearchScopeChip
import space.nicart.watchbox.ui.search.SearchSourceResultHeader
import space.nicart.watchbox.ui.search.SearchStatusCard
import space.nicart.watchbox.ui.search.SearchViewModel

/**
 * TV / tablet search: elevated header, source scope switcher, recent search chips,
 * shimmer loading skeleton, and grouped or full-grid results with D-pad safe input.
 */
@Composable
fun TvSearchScreen(
    viewModel: SearchViewModel,
    onOpenAnime: (AnimeCard) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val tokens = MaterialTheme.wb

    val fieldFocus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val columns = (TV_POSTER_GRID_COLUMNS / LocalPosterScale.current).toInt().coerceAtLeast(2)
    val topPadding = tvTopContentPadding()

    val iconBySourceId = remember(state.sources) {
        state.sources.associate { it.id to it.icon }
    }
    val selectedSource = remember(state.sources, state.selectedSourceId) {
        state.sources.firstOrNull { it.id == state.selectedSourceId }
    }
    val totalMatches = remember(state.results) {
        state.results.sumOf { it.items.size }
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = TV_CONTENT_START, end = 48.dp, top = topPadding, bottom = 48.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item(key = "header", span = { GridItemSpan(maxLineSpan) }) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = stringResource(R.string.title_search),
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Bold,
                        color = tokens.colors.textPrimary,
                        modifier = Modifier.weight(1f),
                    )

                    if (state.sources.isNotEmpty()) {
                        val scopeBadge = selectedSource?.name ?: if (state.sources.size == 1) {
                            state.sources.first().name
                        } else {
                            stringResource(R.string.search_all_sources)
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(tokens.colors.surfaceCard)
                                .border(1.dp, tokens.colors.borderSubtle, RoundedCornerShape(8.dp))
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = scopeBadge,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium,
                                color = tokens.colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    WbSearchField(
                        value = state.query,
                        onValueChange = viewModel::onQueryChange,
                        placeholder = stringResource(R.string.empty_search_hint),
                        onSubmit = {
                            viewModel.submit()
                            focusManager.clearFocus()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(fieldFocus)
                            // A TextField consumes the D-pad while focused, so Up and Back
                            // release it and Down moves into the results - otherwise focus
                            // enters the field and cannot leave.
                            .onPreviewKeyEvent { event ->
                                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false

                                when (event.key) {
                                    Key.DirectionUp, Key.Back, Key.Escape -> {
                                        focusManager.clearFocus()
                                        event.key != Key.Back
                                    }

                                    Key.DirectionDown -> {
                                        focusManager.moveFocus(FocusDirection.Down)
                                        true
                                    }

                                    else -> false
                                }
                            },
                    )

                    if (state.query.isNotBlank()) {
                        SearchActionButton(
                            label = stringResource(R.string.search_action_go),
                            icon = Icons.Rounded.Search,
                            primary = true,
                            onClick = {
                                viewModel.submit()
                                focusManager.clearFocus()
                            },
                        )
                    }
                }

                if (state.sources.size > 1) {
                    Spacer(Modifier.height(12.dp))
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
            }
        }

        when {
            state.isLoading -> {
                item(key = "loading-status", span = { GridItemSpan(maxLineSpan) }) {
                    val statusText = selectedSource?.let {
                        stringResource(R.string.search_loading_source, it.name)
                    } ?: if (state.sources.size == 1) {
                        stringResource(R.string.search_loading_source, state.sources.first().name)
                    } else {
                        stringResource(R.string.search_loading_all, state.sources.size)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(tokens.colors.surfaceCard)
                            .border(1.dp, tokens.colors.borderSubtle, RoundedCornerShape(12.dp))
                            .padding(horizontal = 16.dp, vertical = 12.dp),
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
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = tokens.colors.textSecondary,
                        )
                    }
                }

                items(columns * 2, key = { "skeleton-$it" }) {
                    val shimmer = rememberShimmerBrush()
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(TV_POSTER_ASPECT)
                                .clip(RoundedCornerShape(14.dp))
                                .background(shimmer),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.75f)
                                .height(13.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(shimmer),
                        )
                    }
                }
            }

            state.hasNoSources -> item(key = "no-sources", span = { GridItemSpan(maxLineSpan) }) {
                SearchStatusCard(
                    icon = Icons.Rounded.Extension,
                    title = stringResource(R.string.empty_no_sources_title),
                    body = stringResource(R.string.empty_no_sources_body),
                )
            }

            state.query.isBlank() -> {
                if (state.recentSearches.isNotEmpty()) {
                    item(key = "recent", span = { GridItemSpan(maxLineSpan) }) {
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

                item(key = "idle-guide", span = { GridItemSpan(maxLineSpan) }) {
                    val idleBody = selectedSource?.let {
                        stringResource(R.string.search_idle_body_single, it.name)
                    } ?: if (state.sources.size == 1) {
                        stringResource(R.string.search_idle_body_single, state.sources.first().name)
                    } else {
                        stringResource(R.string.search_idle_body_all, state.sources.size)
                    }
                    SearchIdleBannerCard(
                        title = stringResource(R.string.search_idle_title),
                        body = idleBody,
                    )
                }
            }

            state.hasSearched && state.results.isEmpty() && state.errorMessage != null -> {
                item(key = "error", span = { GridItemSpan(maxLineSpan) }) {
                    SearchStatusCard(
                        icon = Icons.Rounded.SearchOff,
                        title = stringResource(R.string.empty_search_title),
                        body = state.errorMessage.orEmpty(),
                        actionLabel = stringResource(R.string.action_retry),
                        actionIcon = Icons.Rounded.Refresh,
                        onAction = viewModel::retry,
                    )
                }
            }

            state.hasSearched && state.results.isEmpty() -> {
                item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                    val canWiden = state.selectedSourceId != null && state.sources.size > 1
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
                    )
                }
            }

            state.results.size == 1 -> {
                val row = state.results.single()
                val canWiden = state.selectedSourceId != null && state.sources.size > 1

                item(key = "source-header-${row.sourceId}", span = { GridItemSpan(maxLineSpan) }) {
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

                items(items = row.items, key = { it.key }) { card ->
                    TvPosterGridCard(
                        card = card,
                        onClick = { onOpenAnime(card) },
                    )
                }
            }

            else -> {
                item(key = "summary", span = { GridItemSpan(maxLineSpan) }) {
                    SearchResultSummaryBar(
                        totalResults = totalMatches,
                        sourceCount = state.results.size,
                    )
                }

                state.results.forEach { row ->
                    item(key = "group-header-${row.sourceId}", span = { GridItemSpan(maxLineSpan) }) {
                        SearchSourceResultHeader(
                            title = row.title,
                            count = row.items.size,
                            icon = iconBySourceId[row.sourceId],
                            actionLabel = stringResource(R.string.action_view_all),
                            onAction = { viewModel.onSelectSource(row.sourceId) },
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }

                    items(
                        items = row.items.distinctBy { it.key },
                        key = { "${row.sourceId}::${it.key}" },
                    ) { card ->
                        TvPosterGridCard(
                            card = card,
                            onClick = { onOpenAnime(card) },
                        )
                    }
                }
            }
        }
    }
}
