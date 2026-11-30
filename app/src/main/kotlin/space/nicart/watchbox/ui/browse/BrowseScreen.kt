package space.nicart.watchbox.ui.browse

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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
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
import androidx.compose.material.icons.rounded.Movie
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
import space.nicart.watchbox.core.ui.LocalFoldableState
import space.nicart.watchbox.core.ui.LocalLayoutMetrics
import space.nicart.watchbox.core.ui.LocalPosterScale
import space.nicart.watchbox.core.ui.adaptiveFocus
import space.nicart.watchbox.core.ui.gridColumnsScaled
import space.nicart.watchbox.core.ui.rememberFocusInteraction
import space.nicart.watchbox.core.ui.wb
import space.nicart.watchbox.domain.AnimeCard
import space.nicart.watchbox.extension.SourceCollection
import space.nicart.watchbox.extension.contentGroups
import space.nicart.watchbox.ui.components.NavOverlayPadding
import space.nicart.watchbox.ui.components.PosterMetrics
import space.nicart.watchbox.ui.components.ShortsReelsBadge
import space.nicart.watchbox.ui.components.WbAsyncImage
import space.nicart.watchbox.ui.components.WbBackButton
import space.nicart.watchbox.ui.components.WbLoading
import space.nicart.watchbox.ui.components.WbSearchField
import space.nicart.watchbox.ui.components.rememberShimmerBrush
import space.nicart.watchbox.ui.components.sectionHorizontalPadding
import space.nicart.watchbox.ui.extensions.ExtensionIconSlot
import space.nicart.watchbox.ui.webview.SourceErrorState
import space.nicart.watchbox.ui.webview.rememberSourceWebView

/**
 * Browse tab: installed sources grouped cleanly with language/search filtering and an
 * elevated Extensions banner carrying live update counts.
 */
@Composable
fun SourceListScreen(
    viewModel: SourceListViewModel,
    onOpenSource: (SourceEntry) -> Unit,
    onOpenExtensions: () -> Unit,
    modifier: Modifier = Modifier,
    /** Extensions with a newer build available; shown as a badge. */
    updateCount: Int = 0,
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

    val groups = remember(filteredSources, viewModel.collection) {
        contentGroups(filteredSources, viewModel.collection) { it.isShortReels }
    }

    val foldable = LocalFoldableState.current

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val padding = sectionHorizontalPadding(maxWidth)
        // Switch to 2 columns at >= 600dp so unfolded foldables display sources cleanly on
        // each side of the crease instead of stretching one card across the hinge.
        val sourceColumns = if (maxWidth >= 600.dp) 2 else 1
        val columnGap = if (sourceColumns == 2) foldable.hingeAwareGap(14.dp) else 14.dp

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

        LazyVerticalGrid(
            columns = GridCells.Fixed(sourceColumns),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = padding,
                end = padding,
                bottom = 24.dp + NavOverlayPadding,
            ),
            horizontalArrangement = Arrangement.spacedBy(columnGap),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "header", span = { GridItemSpan(maxLineSpan) }) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(top = 12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = stringResource(
                                if (shortReels) R.string.nav_short_reels else R.string.title_browse,
                            ),
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = tokens.colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )

                        if (sources.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(tokens.colors.surfaceCard)
                                    .border(1.dp, tokens.colors.borderSubtle, RoundedCornerShape(8.dp))
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                            ) {
                                Text(
                                    text = if (sources.size == 1) {
                                        stringResource(R.string.browse_sources_count_one)
                                    } else {
                                        stringResource(R.string.browse_sources_count_many, sources.size)
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = tokens.colors.textSecondary,
                                )
                            }

                            BrowseIconPill(
                                icon = if (searchExpanded) Icons.Rounded.Close else Icons.Rounded.Search,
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

                    if (shortReels) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.short_reels_providers_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.colors.textMuted,
                        )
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
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = tokens.colors.surfaceElevated,
                                unfocusedContainerColor = tokens.colors.surfaceCard,
                                focusedBorderColor = tokens.colors.accent.copy(alpha = 0.72f),
                                unfocusedBorderColor = tokens.colors.borderSubtle,
                                focusedTextColor = tokens.colors.textPrimary,
                                unfocusedTextColor = tokens.colors.textPrimary,
                                cursorColor = tokens.colors.accent,
                            ),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp),
                        )
                    }
                }
            }

            item(key = "extensions-entry", span = { GridItemSpan(maxLineSpan) }) {
                ExtensionsBannerCard(
                    updateCount = updateCount,
                    onClick = onOpenExtensions,
                )
            }

            if (languages.size > 1) {
                item(key = "lang-filters", span = { GridItemSpan(maxLineSpan) }) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        item(key = "lang-all") {
                            BrowseFilterChip(
                                label = stringResource(R.string.browse_filter_all_langs),
                                selected = selectedLang == null,
                                onClick = { selectedLang = null },
                            )
                        }
                        items(languages, key = { it }) { lang ->
                            BrowseFilterChip(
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
                    BrowseEmptyCard(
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
                    BrowseEmptyCard(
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
                groups.forEach { group ->
                    item(key = "sources-${group.collection}", span = { GridItemSpan(maxLineSpan) }) {
                        BrowseSectionHeader(
                            title = stringResource(
                                if (viewModel.collection != SourceCollection.ALL) R.string.title_sources
                                else if (group.collection == SourceCollection.SHORT_REELS) R.string.extensions_short_reels
                                else R.string.extensions_standard,
                            ),
                            count = group.items.size,
                        )
                    }
                    items(items = group.items, key = { it.id }) { source ->
                        SourceTile(
                            source = source,
                            preview = previews[source.id] ?: SourcePreviewState.Loading,
                            onClick = { onOpenSource(source) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ExtensionsBannerCard(
    updateCount: Int,
    onClick: () -> Unit,
) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()
    val shape = RoundedCornerShape(16.dp)
    val subtitle = when {
        updateCount == 1 -> stringResource(R.string.browse_extensions_updates_one)
        updateCount > 1 -> stringResource(R.string.browse_extensions_updates_many, updateCount)
        else -> stringResource(R.string.browse_extensions_subtitle)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .adaptiveFocus(interaction, shape, scale = false)
            .clip(shape)
            .background(
                Brush.horizontalGradient(
                    colors = listOf(
                        tokens.colors.accent.copy(alpha = 0.16f),
                        tokens.colors.surfaceCard,
                    ),
                ),
            )
            .border(1.dp, tokens.colors.accent.copy(alpha = 0.28f), shape)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(tokens.colors.accent),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Extension,
                contentDescription = null,
                tint = tokens.colors.onAccent,
                modifier = Modifier.size(22.dp),
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = stringResource(R.string.title_extensions),
                style = MaterialTheme.typography.titleMedium,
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
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            ) {
                Text(
                    text = if (updateCount > 99) "99+" else updateCount.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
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

@Composable
private fun BrowseSectionHeader(
    title: String,
    count: Int,
) {
    val tokens = MaterialTheme.wb
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = tokens.colors.textMuted,
        )
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(tokens.colors.surfaceCard)
                .border(1.dp, tokens.colors.borderSubtle, RoundedCornerShape(8.dp))
                .padding(horizontal = 8.dp, vertical = 1.dp),
        ) {
            Text(
                text = "$count",
                style = MaterialTheme.typography.labelSmall,
                color = tokens.colors.textMuted,
            )
        }
    }
}

/**
 * Showcase source card: icon, name, upper-right language tag, and the first 6 posters
 * from that source's Popular list.
 */
@Composable
private fun SourceTile(
    source: SourceEntry,
    preview: SourcePreviewState,
    onClick: () -> Unit,
) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()
    val shape = RoundedCornerShape(16.dp)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .adaptiveFocus(interaction, shape, scale = false)
            .clip(shape)
            .background(tokens.colors.surfaceCard)
            .border(1.dp, tokens.colors.borderSubtle, shape)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = if (source.lang.isNotBlank()) 52.dp else 0.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(tokens.colors.surface)
                        .border(1.dp, tokens.colors.borderSubtle, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    ExtensionIconSlot(
                        drawable = source.icon,
                        iconUrl = null,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(9.dp)),
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = source.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = tokens.colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = stringResource(
                                if (source.supportsLatest) R.string.browse_source_cap_both
                                else R.string.browse_source_cap_popular,
                            ),
                            style = MaterialTheme.typography.labelSmall,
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
                    .padding(top = 12.dp, end = 12.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(tokens.colors.accent.copy(alpha = 0.14f))
                    .border(
                        width = 1.dp,
                        color = tokens.colors.accent.copy(alpha = 0.35f),
                        shape = RoundedCornerShape(8.dp),
                    )
                    .padding(horizontal = 9.dp, vertical = 3.dp),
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

@Composable
internal fun SourcePreviewPosterStrip(
    preview: SourcePreviewState,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.wb
    val posterShape = RoundedCornerShape(9.dp)

    when (preview) {
        SourcePreviewState.Loading -> {
            val shimmer = rememberShimmerBrush()
            Row(
                modifier = modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                repeat(SourceListViewModel.PREVIEW_POSTER_COUNT) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(PosterMetrics.PORTRAIT_ASPECT)
                            .clip(posterShape)
                            .background(shimmer),
                    )
                }
            }
        }

        is SourcePreviewState.Loaded -> {
            Row(
                modifier = modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                for (index in 0 until SourceListViewModel.PREVIEW_POSTER_COUNT) {
                    val item = preview.items.getOrNull(index)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(PosterMetrics.PORTRAIT_ASPECT)
                            .clip(posterShape)
                            .background(tokens.colors.surface)
                            .border(1.dp, tokens.colors.borderSubtle, posterShape),
                    ) {
                        if (item != null) {
                            WbAsyncImage(
                                url = item.posterUrl,
                                contentDescription = item.title,
                                contentScale = ContentScale.Crop,
                                fallbackLabel = item.title,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            }
        }

        SourcePreviewState.Unavailable -> {
            Row(
                modifier = modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(tokens.colors.surface)
                    .border(1.dp, tokens.colors.borderSubtle, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Movie,
                    contentDescription = null,
                    tint = tokens.colors.textMuted,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = stringResource(R.string.browse_preview_unavailable),
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Paged catalogue grid for one source, with search, sculpted Popular/Latest tabs, WebView,
 * and source filters.
 */
@Composable
fun BrowseScreen(
    sourceName: String,
    viewModel: BrowseViewModel,
    onBack: () -> Unit,
    onOpenAnime: (AnimeCard) -> Unit,
    supportsLatest: Boolean,
    modifier: Modifier = Modifier,
    sourceIcon: Drawable? = null,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val gridState = rememberLazyGridState()
    val tokens = MaterialTheme.wb
    val openWebView = rememberSourceWebView(onReturn = viewModel::retry)

    val shouldAppend by remember {
        derivedStateOf {
            val last = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            val total = gridState.layoutInfo.totalItemsCount
            total > 0 && last >= total - 6
        }
    }
    LaunchedEffect(shouldAppend) {
        if (shouldAppend) viewModel.loadMore()
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val padding = sectionHorizontalPadding(maxWidth)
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
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = padding)
                    .padding(top = 10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    WbBackButton(onClick = onBack)
                    if (sourceIcon != null) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(tokens.colors.surfaceCard)
                                .border(1.dp, tokens.colors.borderSubtle, RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            ExtensionIconSlot(
                                drawable = sourceIcon,
                                iconUrl = null,
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(RoundedCornerShape(7.dp)),
                            )
                        }
                    }
                    Text(
                        text = sourceName,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = tokens.colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )

                    state.siteRequest?.let { siteRequest ->
                        BrowseIconPill(
                            icon = Icons.Rounded.Language,
                            contentDescription = stringResource(R.string.source_open_webview),
                            active = false,
                            onClick = { openWebView(state.verificationRequest ?: siteRequest) },
                        )
                    }

                    if (state.hasFilters) {
                        BrowseIconPill(
                            icon = Icons.Rounded.FilterList,
                            label = stringResource(R.string.source_filters),
                            contentDescription = stringResource(R.string.source_filters),
                            active = state.filtersActive,
                            onClick = { viewModel.setFilterPanelOpen(true) },
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                WbSearchField(
                    value = state.query,
                    onValueChange = viewModel::onQueryChange,
                    placeholder = stringResource(R.string.source_search_hint),
                    onSubmit = viewModel::submitQuery,
                )

                val showModes = supportsLatest && state.mode != BrowseMode.SEARCH
                if (showModes || state.filtersActive) {
                    Spacer(Modifier.height(12.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (showModes) {
                            BrowseModePill(
                                label = stringResource(R.string.source_popular),
                                icon = Icons.Rounded.LocalFireDepartment,
                                selected = state.mode == BrowseMode.POPULAR,
                                onClick = { viewModel.setMode(BrowseMode.POPULAR) },
                            )
                            BrowseModePill(
                                label = stringResource(R.string.source_latest),
                                icon = Icons.Rounded.NewReleases,
                                selected = state.mode == BrowseMode.LATEST,
                                onClick = { viewModel.setMode(BrowseMode.LATEST) },
                            )
                        }
                        if (state.filtersActive) {
                            BrowseIconPill(
                                icon = Icons.Rounded.Close,
                                label = stringResource(R.string.browse_filters_active),
                                contentDescription = stringResource(R.string.source_filters_reset),
                                active = true,
                                onClick = viewModel::resetFilters,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
            }

            Box(modifier = Modifier.fillMaxSize()) {
                when {
                    state.isLoading -> WbLoading()

                    state.items.isEmpty() -> SourceErrorState(
                        title = state.errorMessage ?: stringResource(R.string.empty_search_title),
                        onRetry = viewModel::retry,
                        verificationRequest = state.verificationRequest
                            ?: state.siteRequest?.takeIf { state.errorMessage != null },
                        modifier = Modifier.align(Alignment.TopCenter),
                    )

                    else -> LazyVerticalGrid(
                        state = gridState,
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
                        items(items = state.items, key = { it.key }) { card ->
                            BrowsePosterCard(
                                card = card,
                                onClick = { onOpenAnime(card) },
                            )
                        }

                        if (state.isAppending) {
                            item(key = "appending", span = { GridItemSpan(maxLineSpan) }) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 10.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(tokens.colors.surfaceCard)
                                            .border(1.dp, tokens.colors.borderSubtle, RoundedCornerShape(8.dp))
                                            .padding(horizontal = 14.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        CircularProgressIndicator(
                                            color = tokens.colors.accent,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(14.dp),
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
        }

        SourceFilterPanel(
            entries = state.filters,
            visible = state.filterPanelOpen,
            onChange = viewModel::onFilterChange,
            onApply = viewModel::applyFilters,
            onReset = viewModel::resetFilters,
            onDismiss = { viewModel.setFilterPanelOpen(false) },
        )
    }
}

@Composable
private fun BrowsePosterCard(
    card: AnimeCard,
    onClick: () -> Unit,
) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()
    val shape = RoundedCornerShape(14.dp)

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(PosterMetrics.PORTRAIT_ASPECT)
                .adaptiveFocus(interaction, shape)
                .clip(shape)
                .background(tokens.colors.surfaceCard)
                .border(1.dp, tokens.colors.borderSubtle, shape)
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
                modifier = Modifier.fillMaxSize(),
            )

            if (card.rating > 0.0) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.Black.copy(alpha = 0.65f))
                        .padding(horizontal = 7.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Star,
                        contentDescription = null,
                        tint = tokens.colors.accent,
                        modifier = Modifier.size(11.dp),
                    )
                    Text(
                        text = String.format(java.util.Locale.US, "%.1f", card.rating),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                    )
                }
            }
        }

        Text(
            text = card.title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = tokens.colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun BrowseIconPill(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean,
    onClick: () -> Unit,
    label: String? = null,
) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()
    val shape = RoundedCornerShape(10.dp)
    val bg = if (active) tokens.colors.accent.copy(alpha = 0.16f) else tokens.colors.surfaceCard
    val borderColor = if (active) tokens.colors.accent.copy(alpha = 0.45f) else tokens.colors.borderSubtle
    val tint = if (active) tokens.colors.accent else tokens.colors.textSecondary

    Row(
        modifier = Modifier
            .adaptiveFocus(interaction, shape, scale = false)
            .clip(shape)
            .background(bg)
            .border(1.dp, borderColor, shape)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(horizontal = if (label != null) 12.dp else 9.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(17.dp),
        )
        if (label != null) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = tint,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun BrowseModePill(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()
    val shape = RoundedCornerShape(10.dp)

    Row(
        modifier = Modifier
            .adaptiveFocus(interaction, shape, scale = false)
            .clip(shape)
            .background(if (selected) tokens.colors.accent else tokens.colors.surfaceCard)
            .then(
                if (selected) Modifier else Modifier.border(1.dp, tokens.colors.borderSubtle, shape),
            )
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) tokens.colors.onAccent else tokens.colors.textSecondary,
            modifier = Modifier.size(16.dp),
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
private fun BrowseFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()
    val shape = RoundedCornerShape(10.dp)

    Box(
        modifier = Modifier
            .adaptiveFocus(interaction, shape, scale = false)
            .clip(shape)
            .background(
                if (selected) tokens.colors.accent.copy(alpha = 0.16f) else tokens.colors.surfaceCard,
            )
            .border(
                width = 1.dp,
                color = if (selected) tokens.colors.accent.copy(alpha = 0.45f) else tokens.colors.borderSubtle,
                shape = shape,
            )
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) tokens.colors.accent else tokens.colors.textSecondary,
            maxLines = 1,
        )
    }
}

@Composable
private fun BrowseEmptyCard(
    icon: ImageVector,
    title: String,
    body: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()
    val shape = RoundedCornerShape(16.dp)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 18.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .clip(shape)
                .background(tokens.colors.surfaceCard)
                .border(1.dp, tokens.colors.borderSubtle, shape)
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(tokens.colors.accent.copy(alpha = 0.14f))
                    .border(1.dp, tokens.colors.accent.copy(alpha = 0.30f), RoundedCornerShape(14.dp)),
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
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = tokens.colors.textMuted,
                textAlign = TextAlign.Center,
            )
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(4.dp))
                val btnShape = RoundedCornerShape(10.dp)
                Box(
                    modifier = Modifier
                        .adaptiveFocus(interaction, btnShape, scale = false)
                        .clip(btnShape)
                        .background(tokens.colors.accent)
                        .clickable(
                            interactionSource = interaction,
                            indication = LocalIndication.current,
                            onClick = onAction,
                        )
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                ) {
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = tokens.colors.onAccent,
                    )
                }
            }
        }
    }
}
