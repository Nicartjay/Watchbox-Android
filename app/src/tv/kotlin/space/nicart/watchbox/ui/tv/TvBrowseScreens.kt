package space.nicart.watchbox.ui.tv

import space.nicart.watchbox.core.ui.WbTokens
import space.nicart.watchbox.core.ui.tvParallaxContent
import space.nicart.watchbox.core.ui.wbType

import android.graphics.drawable.Drawable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import space.nicart.watchbox.R
import space.nicart.watchbox.core.ui.LocalPosterScale
import space.nicart.watchbox.core.ui.adaptiveFocus
import space.nicart.watchbox.core.ui.rememberFocusInteraction
import space.nicart.watchbox.core.ui.tvFocusable
import space.nicart.watchbox.core.ui.wb
import space.nicart.watchbox.domain.AnimeCard
import space.nicart.watchbox.extension.SourceCollection
import space.nicart.watchbox.ui.browse.BrowseMode
import space.nicart.watchbox.ui.browse.BrowseUiState
import space.nicart.watchbox.ui.browse.BrowseViewModel
import space.nicart.watchbox.ui.browse.SourceEntry
import space.nicart.watchbox.ui.browse.SourceFilterPanel
import space.nicart.watchbox.ui.browse.SourceListViewModel
import space.nicart.watchbox.ui.browse.SourcePreviewPosterStrip
import space.nicart.watchbox.ui.browse.SourcePreviewState
import space.nicart.watchbox.ui.components.ShortsReelsBadge
import space.nicart.watchbox.ui.components.WbAsyncImage
import space.nicart.watchbox.ui.components.WbLoading
import space.nicart.watchbox.ui.components.WbSearchField
import space.nicart.watchbox.ui.extensions.ExtensionIconSlot
import space.nicart.watchbox.ui.webview.SourceErrorState
import space.nicart.watchbox.ui.webview.rememberSourceWebView
import java.util.Locale

/**
 * TV / tablet source list: elevated header with count & quick filter, accent Extensions
 * banner carrying update badges, language filter strip, and bordered icon-led source cards.
 */
@Composable
fun TvSourceListScreen(
    viewModel: SourceListViewModel,
    updateCount: Int,
    onOpenSource: (SourceEntry) -> Unit,
    onOpenExtensions: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val sources by viewModel.sources.collectAsStateWithLifecycle()
    val previews by viewModel.previews.collectAsStateWithLifecycle()
    val tokens = MaterialTheme.wb
    val shortReels = viewModel.collection == SourceCollection.SHORT_REELS
    val focusManager = LocalFocusManager.current

    var searchExpanded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedLang by remember { mutableStateOf<String?>(null) }

    val languages = remember(sources) {
        sources.mapNotNull { it.lang.trim().uppercase().takeIf { lang -> lang.isNotBlank() } }
            .distinct()
            .sorted()
    }

    LaunchedEffect(languages) {
        if (selectedLang != null && selectedLang !in languages) {
            selectedLang = null
        }
    }

    val filteredSources = remember(sources, searchQuery, selectedLang) {
        val needle = searchQuery.trim().lowercase()
        sources.filter { src ->
            (selectedLang == null || src.lang.equals(selectedLang, ignoreCase = true)) &&
                (needle.isEmpty() ||
                    src.name.lowercase().contains(needle) ||
                    src.lang.lowercase().contains(needle))
        }
    }

    val topPadding = tvTopContentPadding()

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val sourceColumns = if (maxWidth >= 820.dp) 2 else 1

        LazyVerticalGrid(
            columns = GridCells.Fixed(sourceColumns),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = TV_CONTENT_START, end = 48.dp, top = topPadding, bottom = 48.dp),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
        item(key = "header", span = { GridItemSpan(maxLineSpan) }) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = stringResource(
                                if (shortReels) R.string.nav_short_reels else R.string.title_browse,
                            ),
                            style = MaterialTheme.typography.displaySmall,
                            fontWeight = FontWeight.Bold,
                            color = tokens.colors.textPrimary,
                        )
                        if (shortReels) {
                            Text(
                                text = stringResource(R.string.short_reels_providers_body),
                                style = MaterialTheme.typography.bodyMedium,
                                color = tokens.colors.textMuted,
                            )
                        }
                    }

                    if (sources.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(tokens.colors.surfaceCard)
                                .border(1.dp, tokens.colors.borderSubtle, RoundedCornerShape(8.dp))
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = if (sources.size == 1) {
                                    stringResource(R.string.browse_sources_count_one)
                                } else {
                                    stringResource(R.string.browse_sources_count_many, sources.size)
                                },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium,
                                color = tokens.colors.textSecondary,
                            )
                        }

                        TvBrowsePillButton(
                            icon = if (searchExpanded) Icons.Rounded.Close else Icons.Rounded.Search,
                            label = if (!searchExpanded) stringResource(R.string.library_search_action) else null,
                            contentDescription = stringResource(R.string.browse_filter_sources_hint),
                            active = searchExpanded || searchQuery.isNotBlank(),
                            onClick = {
                                if (searchExpanded) {
                                    searchQuery = ""
                                    searchExpanded = false
                                    focusManager.clearFocus()
                                } else {
                                    searchExpanded = true
                                }
                            },
                        )
                    }
                }

                AnimatedVisibility(
                    visible = searchExpanded,
                    enter = fadeIn(tween(150)) + expandVertically(tween(180)),
                    exit = fadeOut(tween(120)) + shrinkVertically(tween(150)),
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = {
                            Text(
                                text = stringResource(R.string.browse_filter_sources_hint),
                                color = tokens.colors.textMuted,
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                tint = tokens.colors.textMuted,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        trailingIcon = if (searchQuery.isNotEmpty()) {
                            {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.downloads_cancel_selection),
                                    tint = tokens.colors.textMuted,
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clickable { searchQuery = "" },
                                )
                            }
                        } else {
                            null
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = tokens.colors.surfaceCard,
                            unfocusedContainerColor = tokens.colors.surfaceCard,
                            focusedBorderColor = tokens.colors.accent,
                            unfocusedBorderColor = tokens.colors.borderSubtle,
                            focusedTextColor = tokens.colors.textPrimary,
                            unfocusedTextColor = tokens.colors.textPrimary,
                            cursorColor = tokens.colors.accent,
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 14.dp),
                    )
                }
            }
        }

        item(key = "extensions", span = { GridItemSpan(maxLineSpan) }) {
            TvExtensionsEntry(updateCount = updateCount, onClick = onOpenExtensions)
        }

        if (languages.size > 1) {
            item(key = "lang-filters", span = { GridItemSpan(maxLineSpan) }) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    item(key = "lang-all") {
                        TvFilterPill(
                            label = stringResource(R.string.browse_filter_all_langs),
                            selected = selectedLang == null,
                            onClick = { selectedLang = null },
                        )
                    }
                    items(languages, key = { it }) { lang ->
                        TvFilterPill(
                            label = lang,
                            selected = selectedLang == lang,
                            onClick = { selectedLang = if (selectedLang == lang) null else lang },
                        )
                    }
                }
            }
        }

        if (sources.isEmpty()) {
            item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                TvBrowseEmptyCard(
                    icon = Icons.Rounded.Extension,
                    title = stringResource(
                        if (shortReels) R.string.empty_short_reels_title
                        else R.string.empty_no_sources_title,
                    ),
                    body = stringResource(
                        if (shortReels) R.string.empty_short_reels_body
                        else R.string.empty_no_sources_body,
                    ),
                    actionLabel = stringResource(R.string.action_browse_extensions),
                    onAction = onOpenExtensions,
                )
            }
        } else if (filteredSources.isEmpty()) {
            item(key = "empty-filter", span = { GridItemSpan(maxLineSpan) }) {
                TvBrowseEmptyCard(
                    icon = Icons.Rounded.SearchOff,
                    title = stringResource(R.string.browse_no_source_match_title),
                    body = stringResource(R.string.browse_no_source_match_body),
                    actionLabel = stringResource(R.string.downloads_clear_selection),
                    onAction = {
                        searchQuery = ""
                        selectedLang = null
                    },
                )
            }
        } else {
            item(key = "sources-label", span = { GridItemSpan(maxLineSpan) }) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 4.dp),
                ) {
                    Text(
                        text = stringResource(R.string.title_sources).uppercase(),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = tokens.colors.textMuted,
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(tokens.colors.surfaceCard)
                            .border(1.dp, tokens.colors.borderSubtle, RoundedCornerShape(8.dp))
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = "${filteredSources.size}",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.colors.textMuted,
                        )
                    }
                }
            }
            items(items = filteredSources, key = { it.id }) { source ->
                TvSourceTile(
                    source = source,
                    preview = previews[source.id] ?: SourcePreviewState.Loading,
                    onClick = { onOpenSource(source) },
                )
            }
        }
        }
    }
}

@Composable
private fun TvExtensionsEntry(updateCount: Int, onClick: () -> Unit) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()
    val shape = RoundedCornerShape(20.dp)
    val subtitle = when {
        updateCount == 1 -> stringResource(R.string.browse_extensions_updates_one)
        updateCount > 1 -> stringResource(R.string.browse_extensions_updates_many, updateCount)
        else -> stringResource(R.string.browse_extensions_subtitle)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .tvFocusable(interaction, shape, focusedScale = 1.015f)
            .clip(shape)
            .background(
                Brush.horizontalGradient(
                    colors = listOf(
                        tokens.colors.accent.copy(alpha = 0.16f),
                        tokens.colors.surfaceContainerHigh,
                    ),
                ),
            )
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(tokens.colors.accent),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Extension,
                contentDescription = null,
                tint = tokens.colors.onAccent,
                modifier = Modifier.size(24.dp),
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = stringResource(R.string.title_extensions),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = tokens.colors.textPrimary,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = if (updateCount > 0) FontWeight.Medium else FontWeight.Normal,
                color = if (updateCount > 0) tokens.colors.accent else tokens.colors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (updateCount > 0) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(tokens.colors.danger)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(
                    text = if (updateCount > 99) "99+" else updateCount.toString(),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
            }
        }

        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = tokens.colors.textMuted,
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
private fun TvSourceTile(
    source: SourceEntry,
    preview: SourcePreviewState,
    onClick: () -> Unit,
) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()
    val shape = RoundedCornerShape(WbTokens.Radius.hubTile)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .tvFocusable(interaction, shape, focusedScale = 1.015f)
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        tokens.colors.accent.copy(alpha = 0.08f),
                        tokens.colors.surfaceContainerHigh,
                    ),
                ),
            )
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = if (source.lang.isNotBlank()) 56.dp else 0.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(tokens.colors.surface),
                    contentAlignment = Alignment.Center,
                ) {
                    ExtensionIconSlot(
                        drawable = source.icon,
                        iconUrl = null,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp)),
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = source.name,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = tokens.colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(
                                if (source.supportsLatest) R.string.browse_source_cap_both
                                else R.string.browse_source_cap_popular,
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = tokens.colors.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (source.isShortReels) ShortsReelsBadge()
                    }
                }
            }

            SourcePreviewPosterStrip(preview = preview)
        }

        // Language tag anchored in the upper-right corner of the card.
        if (source.lang.isNotBlank()) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 14.dp, end = 14.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(tokens.colors.accent.copy(alpha = 0.14f))
                    .border(
                        width = 1.dp,
                        color = tokens.colors.accent.copy(alpha = 0.35f),
                        shape = RoundedCornerShape(8.dp),
                    )
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(
                    text = source.lang.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = tokens.colors.accent,
                )
            }
        }
    }
}

/**
 * TV browse for one source: a paged poster grid with elevated header, search, sculpted
 * Popular/Latest tabs, WebView shortcut, and source filters.
 */
@Composable
fun TvSourceBrowseScreen(
    sourceName: String,
    viewModel: BrowseViewModel,
    artworkViewModel: TvArtworkViewModel,
    onBack: () -> Unit,
    onOpenAnime: (AnimeCard) -> Unit,
    supportsLatest: Boolean,
    modifier: Modifier = Modifier,
    sourceIcon: Drawable? = null,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val artwork by artworkViewModel.artwork.collectAsStateWithLifecycle()
    val searchInput = remember(viewModel, state.query) {
        TvBrowseSearchInput(state.query, viewModel::submitQuery)
    }

    LaunchedEffect(state.items.size) {
        artworkViewModel.onRowVisible("browse-$sourceName-${state.page}", state.items)
    }
    val gridState = rememberLazyGridState()
    val tokens = MaterialTheme.wb

    val shouldAppend by remember {
        derivedStateOf {
            val last = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            state.shouldAppendTvBrowse(last, gridState.layoutInfo.totalItemsCount)
        }
    }
    LaunchedEffect(shouldAppend) {
        if (shouldAppend) viewModel.loadMore()
    }

    val topPadding = tvTopContentPadding()

    Box(modifier = modifier.fillMaxSize()) {
        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Fixed(
                (TV_POSTER_GRID_COLUMNS / LocalPosterScale.current).toInt()
                    .coerceAtLeast(2),
            ),
            contentPadding = PaddingValues(
                start = TV_CONTENT_START,
                end = 48.dp,
                top = topPadding,
                bottom = 48.dp,
            ),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "header", span = { GridItemSpan(maxLineSpan) }) {
                TvBrowseHeader(
                    sourceName = sourceName,
                    sourceIcon = sourceIcon,
                    state = state,
                    query = searchInput.query,
                    supportsLatest = supportsLatest,
                    onQueryChange = searchInput::edit,
                    onSubmitQuery = searchInput::submit,
                    onSetMode = viewModel::setMode,
                    onOpenFilters = { viewModel.setFilterPanelOpen(true) },
                    onResetFilters = viewModel::resetFilters,
                    onReturnFromWebView = viewModel::retry,
                )
            }

            when {
                state.isLoading -> item(key = "loading", span = { GridItemSpan(maxLineSpan) }) {
                    Box(modifier = Modifier.fillMaxWidth().height(240.dp)) { WbLoading() }
                }

                state.items.isEmpty() -> item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                    SourceErrorState(
                        title = state.errorMessage ?: stringResource(R.string.empty_search_title),
                        onRetry = viewModel::retry,
                        verificationRequest = state.verificationRequest
                            ?: state.siteRequest?.takeIf { state.errorMessage != null },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                else -> {
                    items(items = state.items, key = { it.key }) { card ->
                        TvPosterGridCard(
                            card = artwork[card.key] ?: card,
                            onClick = { onOpenAnime(card) },
                        )
                    }

                    if (state.isAppending) {
                        item(key = "appending", span = { GridItemSpan(maxLineSpan) }) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(tokens.colors.surfaceCard)
                                        .border(1.dp, tokens.colors.borderSubtle, RoundedCornerShape(8.dp))
                                        .padding(horizontal = 16.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    CircularProgressIndicator(
                                        color = tokens.colors.accent,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(15.dp),
                                    )
                                    Text(
                                        text = stringResource(R.string.browse_loading_more),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = tokens.colors.textSecondary,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        SourceFilterPanel(
            entries = state.filters,
            visible = state.filterPanelOpen,
            onChange = viewModel::onFilterChange,
            onApply = viewModel::applyFilters,
            onReset = viewModel::resetFilters,
            onDismiss = { viewModel.setFilterPanelOpen(false) },
            focusApplyOnRight = true,
            applyHint = stringResource(R.string.tv_filters_apply_hint),
        )
    }
}

@Composable
private fun TvBrowseHeader(
    sourceName: String,
    sourceIcon: Drawable?,
    state: BrowseUiState,
    query: String,
    supportsLatest: Boolean,
    onQueryChange: (String) -> Unit,
    onSubmitQuery: () -> Unit,
    onSetMode: (BrowseMode) -> Unit,
    onOpenFilters: () -> Unit,
    onResetFilters: () -> Unit,
    onReturnFromWebView: () -> Unit,
) {
    val tokens = MaterialTheme.wb
    val openWebView = rememberSourceWebView(onReturn = onReturnFromWebView)

    Column(modifier = Modifier.padding(bottom = 8.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (sourceIcon != null) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(tokens.colors.surfaceCard)
                        .border(1.dp, tokens.colors.borderSubtle, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    ExtensionIconSlot(
                        drawable = sourceIcon,
                        iconUrl = null,
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(8.dp)),
                    )
                }
            }
            Text(
                text = sourceName,
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
                color = tokens.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )

            state.siteRequest?.let { request ->
                TvBrowsePillButton(
                    icon = Icons.Rounded.Language,
                    label = stringResource(R.string.source_open_webview),
                    contentDescription = stringResource(R.string.source_open_webview),
                    active = false,
                    onClick = { openWebView(state.verificationRequest ?: request) },
                )
            }

            if (state.hasFilters) {
                TvBrowsePillButton(
                    icon = Icons.Rounded.FilterList,
                    label = stringResource(R.string.source_filters),
                    contentDescription = stringResource(R.string.source_filters),
                    active = state.filtersActive,
                    onClick = onOpenFilters,
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        WbSearchField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = stringResource(R.string.source_search_hint),
            onSubmit = onSubmitQuery,
        )

        val showModes = supportsLatest && state.mode != BrowseMode.SEARCH
        if (showModes || state.filtersActive) {
            Spacer(Modifier.height(14.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (showModes) {
                    TvModePill(
                        label = stringResource(R.string.source_popular),
                        icon = Icons.Rounded.LocalFireDepartment,
                        selected = state.mode == BrowseMode.POPULAR,
                        onClick = { onSetMode(BrowseMode.POPULAR) },
                    )
                    TvModePill(
                        label = stringResource(R.string.source_latest),
                        icon = Icons.Rounded.NewReleases,
                        selected = state.mode == BrowseMode.LATEST,
                        onClick = { onSetMode(BrowseMode.LATEST) },
                    )
                }
                if (state.filtersActive) {
                    TvBrowsePillButton(
                        icon = Icons.Rounded.Close,
                        label = stringResource(R.string.browse_filters_active),
                        contentDescription = stringResource(R.string.source_filters_reset),
                        active = true,
                        onClick = onResetFilters,
                    )
                }
            }
        }
    }
}

@Composable
private fun TvBrowsePillButton(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean,
    onClick: () -> Unit,
    label: String? = null,
) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()
    val shape = RoundedCornerShape(WbTokens.Radius.glassCapsule)
    val bg = if (active) tokens.colors.accent.copy(alpha = 0.22f) else tokens.colors.surfaceContainerHigh
    val tint = if (active) tokens.colors.accent else tokens.colors.textSecondary

    Row(
        modifier = Modifier
            .adaptiveFocus(interaction, shape, scale = false)
            .clip(shape)
            .background(bg)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(horizontal = if (label != null) 16.dp else 11.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(18.dp),
        )
        if (label != null) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Medium,
                color = tint,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun TvModePill(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()
    val shape = RoundedCornerShape(WbTokens.Radius.glassCapsule)

    Row(
        modifier = Modifier
            .adaptiveFocus(interaction, shape, scale = false)
            .clip(shape)
            .background(if (selected) tokens.colors.accent else Color.Transparent)
            .border(
                width = 1.dp,
                color = if (selected) tokens.colors.accent else tokens.colors.borderDefault,
                shape = shape,
            )
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) tokens.colors.onAccent else tokens.colors.textSecondary,
            modifier = Modifier.size(17.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) tokens.colors.onAccent else tokens.colors.textSecondary,
            maxLines = 1,
        )
    }
}

@Composable
private fun TvFilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()
    val shape = RoundedCornerShape(WbTokens.Radius.glassCapsule)

    Box(
        modifier = Modifier
            .adaptiveFocus(interaction, shape, scale = false)
            .clip(shape)
            .background(if (selected) tokens.colors.accent else Color.Transparent)
            .border(
                width = 1.dp,
                color = if (selected) tokens.colors.accent else tokens.colors.borderDefault,
                shape = shape,
            )
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(horizontal = 15.dp, vertical = 7.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) tokens.colors.onAccent else tokens.colors.textSecondary,
            maxLines = 1,
        )
    }
}

@Composable
private fun TvBrowseEmptyCard(
    icon: ImageVector,
    title: String,
    body: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()
    val shape = RoundedCornerShape(WbTokens.Radius.sheet)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 18.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .clip(shape)
                .background(tokens.colors.surfaceContainerLow)
                .padding(horizontal = 28.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(tokens.colors.accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tokens.colors.accent,
                    modifier = Modifier.size(28.dp),
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = tokens.colors.textPrimary,
                textAlign = TextAlign.Center,
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.colors.textMuted,
                textAlign = TextAlign.Center,
            )
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(6.dp))
                val btnShape = RoundedCornerShape(WbTokens.Radius.glassCapsule)
                Box(
                    modifier = Modifier
                        .adaptiveFocus(interaction, btnShape, scale = false)
                        .clip(btnShape)
                        .background(tokens.colors.heroPrimaryCta)
                        .clickable(
                            interactionSource = interaction,
                            indication = LocalIndication.current,
                            onClick = onAction,
                        )
                        .padding(horizontal = 22.dp, vertical = 10.dp),
                ) {
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = tokens.colors.heroOnPrimaryCta,
                    )
                }
            }
        }
    }
}

@Composable
internal fun TvPosterGridCard(card: AnimeCard, onClick: () -> Unit) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()
    val shape = RoundedCornerShape(WbTokens.Radius.poster)

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(TV_POSTER_ASPECT)
                .tvFocusable(interaction, shape)
                .clip(shape)
                .background(tokens.colors.surfaceContainerHigh)
                .focusable(interactionSource = interaction)
                .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        ) {
            WbAsyncImage(
                url = card.tmdbPosterUrl ?: card.posterUrl,
                contentDescription = card.title,
                contentScale = ContentScale.Crop,
                fallbackLabel = card.title,
                modifier = Modifier
                    .fillMaxSize()
                    .tvParallaxContent(interaction),
            )

        }
        val caption = card.genres.firstOrNull()?.takeIf { it.isNotBlank() } ?: card.year
        Text(
            text = card.title,
            style = MaterialTheme.wbType.editorialCardTitle,
            color = tokens.colors.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
        if (card.rating > 0.0 || !caption.isNullOrBlank()) {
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
                        style = MaterialTheme.wbType.tabularSm.copy(fontWeight = FontWeight.Bold),
                        color = tokens.colors.warning,
                        maxLines = 1,
                    )
                }
                if (!caption.isNullOrBlank()) {
                    Text(
                        text = caption,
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

/**
 * Top padding for TV/tablet scrollable screens that clears the tablet status bar & cutout
 * while preserving the standard 40 dp overscan margin on Android TV (where status bar inset is 0).
 */
@Composable
internal fun tvTopContentPadding() = maxOf(
    WindowInsets.statusBars.union(WindowInsets.displayCutout).asPaddingValues().calculateTopPadding() + 24.dp,
    40.dp,
)

/** Portrait posters, so the same count as the home screen's Latest grid. */
internal const val TV_POSTER_GRID_COLUMNS = 6

/** 2:3, matching the portrait posters on the home screen. */
internal const val TV_POSTER_ASPECT = 0.667f
