package space.nicart.watchbox.ui.library

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.LocalIndication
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
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.SortByAlpha
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import space.nicart.watchbox.R
import space.nicart.watchbox.core.ui.LocalFoldableState
import space.nicart.watchbox.core.ui.LocalLayoutMetrics
import space.nicart.watchbox.core.ui.LocalPosterScale
import space.nicart.watchbox.core.ui.adaptiveFocus
import space.nicart.watchbox.core.ui.gridColumnsScaled
import space.nicart.watchbox.core.ui.rememberFocusInteraction
import space.nicart.watchbox.core.ui.tvInitialFocus
import space.nicart.watchbox.core.ui.wb
import space.nicart.watchbox.data.local.DownloadEntry
import space.nicart.watchbox.data.local.WatchHistoryEntry
import space.nicart.watchbox.data.local.WatchlistEntry
import space.nicart.watchbox.domain.AnimeCard
import space.nicart.watchbox.ui.components.NavOverlayPadding
import space.nicart.watchbox.ui.components.PosterMetrics
import space.nicart.watchbox.ui.components.WbAsyncImage
import space.nicart.watchbox.ui.components.WbProgressBar
import space.nicart.watchbox.ui.components.sectionHorizontalPadding
import space.nicart.watchbox.ui.download.DownloadDeleteDialog
import space.nicart.watchbox.ui.download.DownloadDeleteTarget
import space.nicart.watchbox.ui.download.EpisodeDownloadStatus
import space.nicart.watchbox.ui.download.formatBytes
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/** Top-level Library categories with icon and localized label. */
private enum class LibraryTab(
    val labelRes: Int,
    val icon: ImageVector,
) {
    MY_LIST(R.string.library_tab_my_list, Icons.Rounded.Bookmark),
    CONTINUE(R.string.library_tab_continue, Icons.Rounded.PlayCircle),
    HISTORY(R.string.library_tab_history, Icons.Rounded.History),
    DOWNLOADS(R.string.library_tab_downloads, Icons.Rounded.CloudDownload),
}

private enum class HistoryBucket(val labelRes: Int) {
    TODAY(R.string.library_history_today),
    YESTERDAY(R.string.library_history_yesterday),
    THIS_WEEK(R.string.library_history_this_week),
    EARLIER(R.string.library_history_earlier),
}

/**
 * Library: personal collection across saved titles, Continue Watching hero & queue,
 * chronological watch history timeline, and grouped offline downloads.
 */
@UnstableApi
@Composable
fun LibraryScreen(
    viewModel: LibraryViewModel,
    onOpenAnime: (AnimeCard) -> Unit,
    onResume: (WatchHistoryEntry) -> Unit,
    modifier: Modifier = Modifier,
    /** Opens a finished download. Null leaves its rows un-tappable. */
    onPlayDownload: ((DownloadEntry) -> Unit)? = null,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val activeTabName by viewModel.activeTabName.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val sortByTitle by viewModel.sortByTitle.collectAsStateWithLifecycle()
    val sourceFilter by viewModel.sourceFilter.collectAsStateWithLifecycle()

    val tab = remember(activeTabName) {
        LibraryTab.entries.firstOrNull { it.name == activeTabName } ?: LibraryTab.MY_LIST
    }

    var searchExpanded by remember { mutableStateOf(searchQuery.isNotEmpty()) }
    var manageMyList by remember { mutableStateOf(false) }

    // Held here rather than inside the row: a dialog owned by a list item is destroyed the
    // moment that item scrolls out of view, taking the confirmation with it.
    var pendingDelete by remember { mutableStateOf<DownloadDeleteTarget?>(null) }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedDownloadKeys by remember { mutableStateOf(emptySet<String>()) }

    // Drop keys for downloads that were deleted or finished removal externally, and leave
    // selection mode when the list becomes empty.
    LaunchedEffect(state.downloads) {
        val valid = state.downloads.mapTo(HashSet()) { it.key }
        val pruned = selectedDownloadKeys.intersect(valid)
        if (pruned != selectedDownloadKeys) selectedDownloadKeys = pruned
        if (valid.isEmpty()) selectionMode = false
    }

    LaunchedEffect(state.myList) {
        if (state.myList.isEmpty()) manageMyList = false
        if (sourceFilter != null && state.myList.none { it.sourceName == sourceFilter }) {
            viewModel.selectSourceFilter(null)
        }
    }

    val activeDownloadCount = remember(state.downloads) {
        state.downloads.count { !it.isComplete }
    }
    val downloadTitleCount = remember(state.downloads) {
        state.downloads.map { it.titleKey }.distinct().size
    }

    fun tabCount(entry: LibraryTab): Int = when (entry) {
        LibraryTab.MY_LIST -> state.myList.size
        LibraryTab.CONTINUE -> state.continueWatching.size
        LibraryTab.HISTORY -> state.history.size
        LibraryTab.DOWNLOADS -> downloadTitleCount
    }

    val tokens = MaterialTheme.wb
    val focusManager = LocalFocusManager.current
    val foldable = LocalFoldableState.current

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val padding = sectionHorizontalPadding(maxWidth)
        val isWide = maxWidth >= WIDE_BREAKPOINT
        val paneGap = if (isWide) foldable.hingeAwareGap(12.dp) else 12.dp
        val columns = LocalLayoutMetrics.current.gridColumnsScaled(LocalPosterScale.current)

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
            // Elevated Library Header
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
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = stringResource(R.string.title_library),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = tokens.colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )

                    if (activeDownloadCount > 0 && tab != LibraryTab.DOWNLOADS) {
                        ActiveDownloadsPill(
                            count = activeDownloadCount,
                            onClick = { viewModel.selectTab(LibraryTab.DOWNLOADS.name) },
                        )
                    }

                    if (tab != LibraryTab.DOWNLOADS) {
                        HeaderActionPill(
                            icon = if (sortByTitle) Icons.Rounded.SortByAlpha else Icons.AutoMirrored.Rounded.Sort,
                            label = if (isWide) {
                                stringResource(
                                    if (sortByTitle) R.string.library_sort_title else R.string.library_sort_recent,
                                )
                            } else {
                                null
                            },
                            contentDescription = stringResource(
                                if (sortByTitle) R.string.library_sort_title else R.string.library_sort_recent,
                            ),
                            active = sortByTitle,
                            onClick = viewModel::toggleSortOrder,
                        )
                    }

                    HeaderActionPill(
                        icon = if (searchExpanded) Icons.Rounded.Close else Icons.Rounded.Search,
                        label = if (isWide && !searchExpanded) stringResource(R.string.library_search_action) else null,
                        contentDescription = stringResource(R.string.library_search_action),
                        active = searchExpanded || searchQuery.isNotBlank(),
                        onClick = {
                            if (searchExpanded) {
                                viewModel.setSearchQuery("")
                                searchExpanded = false
                                focusManager.clearFocus()
                            } else {
                                searchExpanded = true
                            }
                        },
                    )
                }

                AnimatedVisibility(
                    visible = searchExpanded,
                    enter = fadeIn(tween(150)) + expandVertically(tween(180)),
                    exit = fadeOut(tween(120)) + shrinkVertically(tween(150)),
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = viewModel::setSearchQuery,
                        placeholder = {
                            Text(
                                text = stringResource(R.string.library_search_hint),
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
                                        .clickable { viewModel.setSearchQuery("") },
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
                            .padding(top = 12.dp),
                    )
                }

                Spacer(Modifier.height(14.dp))
            }

            // Sculpted Icon Category Tabs
            LazyRow(
                contentPadding = PaddingValues(horizontal = padding),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .tvInitialFocus(),
            ) {
                items(LibraryTab.entries, key = { it.name }) { entry ->
                    LibraryCategoryTab(
                        tab = entry,
                        count = tabCount(entry),
                        selected = entry == tab,
                        showActiveDot = entry == LibraryTab.DOWNLOADS && activeDownloadCount > 0,
                        onClick = {
                            viewModel.selectTab(entry.name)
                            if (entry != LibraryTab.DOWNLOADS) {
                                selectionMode = false
                                selectedDownloadKeys = emptySet()
                            }
                            if (entry != LibraryTab.MY_LIST) {
                                manageMyList = false
                            }
                        },
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // Smooth Tab Content
            AnimatedContent(
                targetState = tab,
                transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
                label = "library-tab-content",
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) { currentTab ->
                when (currentTab) {
                    LibraryTab.MY_LIST -> MyListTab(
                        entries = state.myList,
                        query = searchQuery,
                        sortByTitle = sortByTitle,
                        sourceFilter = sourceFilter,
                        manageMode = manageMyList,
                        columns = columns,
                        padding = padding,
                        onSelectSource = viewModel::selectSourceFilter,
                        onToggleManage = { manageMyList = !manageMyList },
                        onClearFilter = {
                            viewModel.setSearchQuery("")
                            viewModel.selectSourceFilter(null)
                        },
                        onOpen = onOpenAnime,
                        onRemove = viewModel::removeFromWatchlist,
                    )

                    LibraryTab.CONTINUE -> ContinueWatchingTab(
                        entries = state.continueWatching,
                        query = searchQuery,
                        sortByTitle = sortByTitle,
                        isWide = isWide,
                        columnGap = paneGap,
                        padding = padding,
                        onClearFilter = { viewModel.setSearchQuery("") },
                        onResume = onResume,
                        onOpenDetail = onOpenAnime,
                        onRemove = viewModel::removeFromHistory,
                    )

                    LibraryTab.HISTORY -> HistoryTimelineTab(
                        entries = state.history,
                        query = searchQuery,
                        sortByTitle = sortByTitle,
                        isWide = isWide,
                        columnGap = paneGap,
                        padding = padding,
                        onClearFilter = { viewModel.setSearchQuery("") },
                        onOpenDetail = onOpenAnime,
                        onResume = onResume,
                        onRemove = viewModel::removeFromHistory,
                    )

                    LibraryTab.DOWNLOADS -> DownloadsTab(
                        state = state,
                        query = searchQuery,
                        isWide = isWide,
                        columnGap = paneGap,
                        padding = padding,
                        selectionMode = selectionMode,
                        selectedKeys = selectedDownloadKeys,
                        onSelectionModeChange = { enabled ->
                            selectionMode = enabled
                            if (!enabled) selectedDownloadKeys = emptySet()
                        },
                        onSelectedKeysChange = { selectedDownloadKeys = it },
                        onClearFilter = { viewModel.setSearchQuery("") },
                        onOpenDetail = onOpenAnime,
                        onPlay = onPlayDownload,
                        onPause = viewModel::pauseDownload,
                        onResume = viewModel::resumeDownload,
                        onDelete = { target -> pendingDelete = target },
                    )
                }
            }
        }

        // Outside AnimatedContent so confirmation survives tab/list updates.
        DownloadDeleteDialog(
            target = pendingDelete,
            onConfirm = {
                pendingDelete?.let { target ->
                    if (target.keys.size > 1) {
                        viewModel.deleteDownloads(target.keys)
                    } else {
                        viewModel.deleteDownload(target.key)
                    }
                    val remaining = selectedDownloadKeys - target.keys.toSet()
                    selectedDownloadKeys = remaining
                    if (remaining.isEmpty()) selectionMode = false
                }
                pendingDelete = null
            },
            onDismiss = { pendingDelete = null },
        )
    }
}

// ------------------------------------------------------------ Header & Tabs

@Composable
private fun ActiveDownloadsPill(
    count: Int,
    onClick: () -> Unit,
) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()
    val shape = RoundedCornerShape(10.dp)

    Row(
        modifier = Modifier
            .adaptiveFocus(interaction, shape, scale = false)
            .clip(shape)
            .background(tokens.colors.accent.copy(alpha = 0.16f))
            .border(1.dp, tokens.colors.accent.copy(alpha = 0.4f), shape)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(tokens.colors.accent),
        )
        Text(
            text = stringResource(R.string.downloads_active_count, count),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = tokens.colors.accent,
            maxLines = 1,
        )
    }
}

@Composable
private fun HeaderActionPill(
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
private fun LibraryCategoryTab(
    tab: LibraryTab,
    count: Int,
    selected: Boolean,
    showActiveDot: Boolean,
    onClick: () -> Unit,
) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()
    val shape = RoundedCornerShape(10.dp)
    val bg = if (selected) tokens.colors.accent else tokens.colors.surfaceCard
    val content = if (selected) tokens.colors.onAccent else tokens.colors.textSecondary
    val badgeBg = if (selected) {
        tokens.colors.onAccent.copy(alpha = 0.20f)
    } else {
        tokens.colors.surfaceElevated
    }
    val badgeText = if (selected) tokens.colors.onAccent else tokens.colors.textMuted

    Row(
        modifier = Modifier
            .adaptiveFocus(interaction, shape, scale = false)
            .clip(shape)
            .background(bg)
            .then(
                if (selected) Modifier else Modifier.border(1.dp, tokens.colors.borderSubtle, shape),
            )
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Icon(
            imageVector = tab.icon,
            contentDescription = null,
            tint = content,
            modifier = Modifier.size(17.dp),
        )
        Text(
            text = stringResource(tab.labelRes),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = content,
            maxLines = 1,
        )
        if (count > 0) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(badgeBg)
                    .padding(horizontal = 7.dp, vertical = 1.dp),
            ) {
                Text(
                    text = "$count",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = badgeText,
                )
            }
        }
        if (showActiveDot) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(if (selected) tokens.colors.onAccent else tokens.colors.accent),
            )
        }
    }
}

// ------------------------------------------------------------ My List Tab

@Composable
private fun MyListTab(
    entries: List<WatchlistEntry>,
    query: String,
    sortByTitle: Boolean,
    sourceFilter: String?,
    manageMode: Boolean,
    columns: Int,
    padding: Dp,
    onSelectSource: (String?) -> Unit,
    onToggleManage: () -> Unit,
    onClearFilter: () -> Unit,
    onOpen: (AnimeCard) -> Unit,
    onRemove: (String) -> Unit,
) {
    val tokens = MaterialTheme.wb
    val sources = remember(entries) {
        entries.mapNotNull { it.sourceName.takeIf { name -> name.isNotBlank() } }.distinct().sorted()
    }
    val filtered = remember(entries, query, sortByTitle, sourceFilter) {
        val needle = query.trim().lowercase()
        entries
            .filter { entry ->
                (sourceFilter == null || entry.sourceName == sourceFilter) &&
                    (needle.isEmpty() ||
                        entry.title.lowercase().contains(needle) ||
                        entry.sourceName.lowercase().contains(needle))
            }
            .let { list ->
                if (sortByTitle) list.sortedBy { it.title.lowercase() } else list
            }
    }

    if (entries.isEmpty()) {
        LibraryEmptyCard(
            icon = Icons.Rounded.BookmarkBorder,
            title = stringResource(R.string.library_empty_mylist_title),
            body = stringResource(R.string.library_empty_mylist_body),
            modifier = Modifier.padding(horizontal = padding),
        )
        return
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Sub-toolbar: count + Edit toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = padding)
                .padding(bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = if (filtered.size == 1) {
                    stringResource(R.string.library_saved_count_one)
                } else {
                    stringResource(R.string.library_saved_count_many, filtered.size)
                },
                style = MaterialTheme.typography.labelMedium,
                color = tokens.colors.textMuted,
            )
            ToolbarPillButton(
                label = stringResource(if (manageMode) R.string.library_done else R.string.library_manage),
                icon = if (manageMode) Icons.Rounded.Check else Icons.Rounded.Edit,
                fill = if (manageMode) tokens.colors.accent else tokens.colors.surfaceCard,
                contentColor = if (manageMode) tokens.colors.onAccent else tokens.colors.textPrimary,
                onClick = onToggleManage,
            )
        }

        // Source filter strip when titles span multiple extensions
        if (sources.size > 1) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = padding),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
            ) {
                item(key = "src-all") {
                    SourceFilterPill(
                        label = stringResource(R.string.library_all_sources),
                        selected = sourceFilter == null,
                        onClick = { onSelectSource(null) },
                    )
                }
                items(sources, key = { it }) { src ->
                    SourceFilterPill(
                        label = src,
                        selected = sourceFilter == src,
                        onClick = { onSelectSource(if (sourceFilter == src) null else src) },
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            LibraryEmptyCard(
                icon = Icons.Rounded.SearchOff,
                title = stringResource(R.string.library_empty_search_title),
                body = stringResource(R.string.library_empty_search_body),
                actionLabel = stringResource(R.string.downloads_clear_selection),
                onAction = onClearFilter,
                modifier = Modifier.padding(horizontal = padding),
            )
            return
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
            items(items = filtered, key = { it.key }) { entry ->
                val card = remember(entry) { entry.toCard() }
                LibraryPosterCard(
                    card = card,
                    manageMode = manageMode,
                    onClick = {
                        if (manageMode) onRemove(entry.key) else onOpen(card)
                    },
                    onLongClick = { onRemove(entry.key) },
                )
            }
        }
    }
}

@Composable
private fun SourceFilterPill(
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
private fun LibraryPosterCard(
    card: AnimeCard,
    manageMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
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
                .border(
                    width = 1.dp,
                    color = if (manageMode) tokens.colors.danger.copy(alpha = 0.45f) else tokens.colors.borderSubtle,
                    shape = shape,
                )
                .combinedClickable(
                    interactionSource = interaction,
                    indication = LocalIndication.current,
                    onClick = onClick,
                    onLongClick = onLongClick,
                ),
        ) {
            WbAsyncImage(
                url = card.displayPoster,
                contentDescription = card.title,
                contentScale = ContentScale.Crop,
                fallbackLabel = card.title,
                modifier = Modifier.fillMaxSize(),
            )

            // Bottom scrim for source badge legibility
            if (card.sourceName.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f)),
                            ),
                        ),
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(7.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.Black.copy(alpha = 0.58f))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = card.sourceName,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.92f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (manageMode) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(7.dp)
                        .size(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(tokens.colors.danger),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.library_remove),
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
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

// ------------------------------------------------------------ Continue Watching Tab

@Composable
private fun ContinueWatchingTab(
    entries: List<WatchHistoryEntry>,
    query: String,
    sortByTitle: Boolean,
    isWide: Boolean,
    columnGap: Dp,
    padding: Dp,
    onClearFilter: () -> Unit,
    onResume: (WatchHistoryEntry) -> Unit,
    onOpenDetail: (AnimeCard) -> Unit,
    onRemove: (String) -> Unit,
) {
    val filtered = remember(entries, query, sortByTitle) {
        val needle = query.trim().lowercase()
        entries
            .filter { entry ->
                needle.isEmpty() ||
                    entry.title.lowercase().contains(needle) ||
                    entry.sourceName.lowercase().contains(needle) ||
                    entry.episodeLabel.lowercase().contains(needle)
            }
            .let { list ->
                if (sortByTitle) list.sortedBy { it.title.lowercase() } else list
            }
    }

    if (entries.isEmpty()) {
        LibraryEmptyCard(
            icon = Icons.Rounded.PlayCircle,
            title = stringResource(R.string.library_empty_continue_title),
            body = stringResource(R.string.library_empty_continue_body),
            modifier = Modifier.padding(horizontal = padding),
        )
        return
    }

    if (filtered.isEmpty()) {
        LibraryEmptyCard(
            icon = Icons.Rounded.SearchOff,
            title = stringResource(R.string.library_empty_search_title),
            body = stringResource(R.string.library_empty_search_body),
            actionLabel = stringResource(R.string.downloads_clear_selection),
            onAction = onClearFilter,
            modifier = Modifier.padding(horizontal = padding),
        )
        return
    }

    val hero = filtered.first()
    val rest = filtered.drop(1)
    val columns = if (isWide) 2 else 1

    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        contentPadding = PaddingValues(
            start = padding,
            end = padding,
            bottom = 24.dp + NavOverlayPadding,
        ),
        horizontalArrangement = Arrangement.spacedBy(columnGap),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(key = "continue-hero-${hero.key}", span = { GridItemSpan(maxLineSpan) }) {
            ContinueHeroCard(
                entry = hero,
                isWide = isWide,
                onResume = { onResume(hero) },
                onOpenDetail = { onOpenDetail(hero.toCard()) },
                onRemove = { onRemove(hero.key) },
            )
        }

        items(items = rest, key = { it.key }) { entry ->
            ContinueCompactCard(
                entry = entry,
                onResume = { onResume(entry) },
                onOpenDetail = { onOpenDetail(entry.toCard()) },
                onRemove = { onRemove(entry.key) },
            )
        }
    }
}

@Composable
private fun ContinueHeroCard(
    entry: WatchHistoryEntry,
    isWide: Boolean,
    onResume: () -> Unit,
    onOpenDetail: () -> Unit,
    onRemove: () -> Unit,
) {
    val tokens = MaterialTheme.wb
    val shape = RoundedCornerShape(22.dp)
    val remaining = remember(entry.durationMs, entry.positionMs) {
        formatRemainingDuration(entry.durationMs, entry.positionMs)
    }
    val pct = (entry.progress * 100f).roundToInt().coerceIn(1, 99)
    val metaLine = listOfNotNull(
        entry.episodeLabel.takeIf { it.isNotBlank() },
        remaining?.let { stringResource(R.string.library_time_left, it) },
        "$pct%",
    ).joinToString(" · ")

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.horizontalGradient(
                    colors = listOf(
                        tokens.colors.accent.copy(alpha = 0.18f),
                        tokens.colors.surfaceCard,
                    ),
                ),
            )
            .border(1.dp, tokens.colors.accent.copy(alpha = 0.30f), shape)
            .padding(if (isWide) 18.dp else 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (isWide) 18.dp else 14.dp),
    ) {
        Box(
            modifier = Modifier
                .width(if (isWide) 96.dp else 82.dp)
                .height(if (isWide) 142.dp else 120.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(tokens.colors.surface)
                .border(1.dp, tokens.colors.borderSubtle, RoundedCornerShape(14.dp)),
        ) {
            WbAsyncImage(
                url = entry.posterUrl,
                contentDescription = entry.title,
                contentScale = ContentScale.Crop,
                fallbackLabel = entry.title,
                modifier = Modifier.fillMaxSize(),
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(tokens.colors.accent.copy(alpha = 0.20f))
                        .padding(horizontal = 9.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = stringResource(R.string.library_up_next).uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = tokens.colors.accent,
                    )
                }
                if (entry.sourceName.isNotBlank()) {
                    Text(
                        text = entry.sourceName,
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.colors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Text(
                text = entry.title,
                style = if (isWide) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = tokens.colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            if (metaLine.isNotBlank()) {
                Text(
                    text = metaLine,
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            WbProgressBar(
                progress = entry.progress,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(8.dp)),
            )

            Spacer(Modifier.height(2.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ToolbarPillButton(
                    label = stringResource(R.string.library_resume),
                    icon = Icons.Rounded.PlayArrow,
                    fill = tokens.colors.accent,
                    contentColor = tokens.colors.onAccent,
                    onClick = onResume,
                )
                ToolbarPillButton(
                    label = stringResource(R.string.library_details),
                    icon = Icons.Rounded.Info,
                    onClick = onOpenDetail,
                )
                Spacer(Modifier.weight(1f))
                ToolbarPillButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.library_remove),
                    onClick = onRemove,
                )
            }
        }
    }
}

@Composable
private fun ContinueCompactCard(
    entry: WatchHistoryEntry,
    onResume: () -> Unit,
    onOpenDetail: () -> Unit,
    onRemove: () -> Unit,
) {
    val tokens = MaterialTheme.wb
    val shape = RoundedCornerShape(18.dp)
    val remaining = remember(entry.durationMs, entry.positionMs) {
        formatRemainingDuration(entry.durationMs, entry.positionMs)
    }
    val pct = (entry.progress * 100f).roundToInt().coerceIn(1, 99)
    val subLine = listOfNotNull(
        entry.episodeLabel.takeIf { it.isNotBlank() },
        remaining?.let { stringResource(R.string.library_time_left, it) } ?: "$pct%",
    ).joinToString(" · ")

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(tokens.colors.surfaceCard)
            .border(1.dp, tokens.colors.borderSubtle, shape)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .width(66.dp)
                .height(96.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(tokens.colors.surface),
        ) {
            WbAsyncImage(
                url = entry.posterUrl,
                contentDescription = entry.title,
                contentScale = ContentScale.Crop,
                fallbackLabel = entry.title,
                modifier = Modifier.fillMaxSize(),
            )
            WbProgressBar(
                progress = entry.progress,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(),
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = entry.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = tokens.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subLine.isNotBlank()) {
                Text(
                    text = subLine,
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (entry.sourceName.isNotBlank()) {
                Text(
                    text = entry.sourceName,
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(4.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ToolbarPillButton(
                    label = stringResource(R.string.library_resume),
                    icon = Icons.Rounded.PlayArrow,
                    fill = tokens.colors.accent,
                    contentColor = tokens.colors.onAccent,
                    onClick = onResume,
                )
                ToolbarPillButton(
                    icon = Icons.Rounded.Info,
                    contentDescription = stringResource(R.string.library_details),
                    onClick = onOpenDetail,
                )
                ToolbarPillButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.library_remove),
                    onClick = onRemove,
                )
            }
        }
    }
}

// ------------------------------------------------------------ History Timeline Tab

@Composable
private fun HistoryTimelineTab(
    entries: List<WatchHistoryEntry>,
    query: String,
    sortByTitle: Boolean,
    isWide: Boolean,
    columnGap: Dp,
    padding: Dp,
    onClearFilter: () -> Unit,
    onOpenDetail: (AnimeCard) -> Unit,
    onResume: (WatchHistoryEntry) -> Unit,
    onRemove: (String) -> Unit,
) {
    val filtered = remember(entries, query, sortByTitle) {
        val needle = query.trim().lowercase()
        entries
            .filter { entry ->
                needle.isEmpty() ||
                    entry.title.lowercase().contains(needle) ||
                    entry.sourceName.lowercase().contains(needle) ||
                    entry.episodeLabel.lowercase().contains(needle)
            }
            .let { list ->
                if (sortByTitle) list.sortedBy { it.title.lowercase() } else list
            }
    }

    if (entries.isEmpty()) {
        LibraryEmptyCard(
            icon = Icons.Rounded.History,
            title = stringResource(R.string.library_empty_history_title),
            body = stringResource(R.string.library_empty_history_body),
            modifier = Modifier.padding(horizontal = padding),
        )
        return
    }

    if (filtered.isEmpty()) {
        LibraryEmptyCard(
            icon = Icons.Rounded.SearchOff,
            title = stringResource(R.string.library_empty_search_title),
            body = stringResource(R.string.library_empty_search_body),
            actionLabel = stringResource(R.string.downloads_clear_selection),
            onAction = onClearFilter,
            modifier = Modifier.padding(horizontal = padding),
        )
        return
    }

    val columns = if (isWide) 2 else 1
    val grouped = remember(filtered, sortByTitle) {
        if (sortByTitle) {
            emptyList()
        } else {
            val now = System.currentTimeMillis()
            HistoryBucket.entries.mapNotNull { bucket ->
                val bucketItems = filtered.filter { bucketFor(it.updatedAt, now) == bucket }
                bucketItems.takeIf { it.isNotEmpty() }?.let { bucket to it }
            }
        }
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        contentPadding = PaddingValues(
            start = padding,
            end = padding,
            bottom = 24.dp + NavOverlayPadding,
        ),
        horizontalArrangement = Arrangement.spacedBy(columnGap),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        if (sortByTitle) {
            items(items = filtered, key = { it.key }) { entry ->
                HistoryTimelineCard(
                    entry = entry,
                    onOpenDetail = { onOpenDetail(entry.toCard()) },
                    onResume = entry.episodeUrl.takeIf { it.isNotBlank() }?.let { { onResume(entry) } },
                    onRemove = { onRemove(entry.key) },
                )
            }
        } else {
            grouped.forEach { (bucket, bucketEntries) ->
                item(key = "bucket-${bucket.name}", span = { GridItemSpan(maxLineSpan) }) {
                    HistoryBucketHeader(
                        label = stringResource(bucket.labelRes),
                        count = bucketEntries.size,
                    )
                }
                items(items = bucketEntries, key = { it.key }) { entry ->
                    HistoryTimelineCard(
                        entry = entry,
                        onOpenDetail = { onOpenDetail(entry.toCard()) },
                        onResume = entry.episodeUrl.takeIf { it.isNotBlank() }?.let { { onResume(entry) } },
                        onRemove = { onRemove(entry.key) },
                    )
                }
            }
        }
    }
}

@Composable
private fun HistoryBucketHeader(
    label: String,
    count: Int,
) {
    val tokens = MaterialTheme.wb
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = label.uppercase(),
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

@Composable
private fun HistoryTimelineCard(
    entry: WatchHistoryEntry,
    onOpenDetail: () -> Unit,
    onResume: (() -> Unit)?,
    onRemove: () -> Unit,
) {
    val tokens = MaterialTheme.wb
    val cardInteraction = rememberFocusInteraction()
    val shape = RoundedCornerShape(16.dp)
    val watched = entry.isFinished
    val pct = (entry.progress * 100f).roundToInt().coerceIn(0, 100)
    val whenLabel = remember(entry.updatedAt) { formatRelativeDate(entry.updatedAt) }
    val detailMeta = listOfNotNull(
        entry.sourceName.takeIf { it.isNotBlank() },
        whenLabel.takeIf { it.isNotBlank() },
    ).joinToString(" · ")

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(tokens.colors.surfaceCard)
            .border(1.dp, tokens.colors.borderSubtle, shape)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .adaptiveFocus(cardInteraction, RoundedCornerShape(12.dp), scale = false)
                .clip(RoundedCornerShape(12.dp))
                .clickable(
                    interactionSource = cardInteraction,
                    indication = LocalIndication.current,
                    onClick = onOpenDetail,
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .width(58.dp)
                    .height(84.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(tokens.colors.surface),
            ) {
                WbAsyncImage(
                    url = entry.posterUrl,
                    contentDescription = entry.title,
                    contentScale = ContentScale.Crop,
                    fallbackLabel = entry.title,
                    modifier = Modifier.fillMaxSize(),
                )
                if (watched) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(4.dp)
                            .size(18.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(tokens.colors.success),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = stringResource(R.string.library_watched),
                            tint = Color.White,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                } else if (entry.progress > 0.01f) {
                    WbProgressBar(
                        progress = entry.progress,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth(),
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (entry.episodeLabel.isNotBlank()) {
                        Text(
                            text = entry.episodeLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                    val statusColor = if (watched) tokens.colors.success else tokens.colors.accent
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(statusColor.copy(alpha = 0.14f))
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = if (watched) stringResource(R.string.library_watched) else "$pct%",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = statusColor,
                        )
                    }
                }
                if (detailMeta.isNotBlank()) {
                    Text(
                        text = detailMeta,
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.colors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (onResume != null) {
                ToolbarPillButton(
                    icon = Icons.Rounded.PlayArrow,
                    contentDescription = stringResource(R.string.library_resume),
                    fill = tokens.colors.accent.copy(alpha = 0.16f),
                    contentColor = tokens.colors.accent,
                    onClick = onResume,
                )
            }
            ToolbarPillButton(
                icon = Icons.Rounded.Close,
                contentDescription = stringResource(R.string.library_remove),
                onClick = onRemove,
            )
        }
    }
}

// ------------------------------------------------------------ Downloads Tab

/**
 * The Downloads tab, grouped by show with expand/collapse, View detail navigation, and
 * multi-select batch deletion.
 */
@Composable
private fun DownloadsTab(
    state: LibraryUiState,
    query: String,
    isWide: Boolean,
    columnGap: Dp,
    padding: Dp,
    selectionMode: Boolean,
    selectedKeys: Set<String>,
    onSelectionModeChange: (Boolean) -> Unit,
    onSelectedKeysChange: (Set<String>) -> Unit,
    onClearFilter: () -> Unit,
    onOpenDetail: (AnimeCard) -> Unit,
    onPlay: ((DownloadEntry) -> Unit)?,
    onPause: (String) -> Unit,
    onResume: (String) -> Unit,
    onDelete: (DownloadDeleteTarget) -> Unit,
) {
    if (state.downloads.isEmpty()) {
        LibraryEmptyCard(
            icon = Icons.Rounded.CloudDownload,
            title = stringResource(R.string.empty_downloads_title),
            body = stringResource(R.string.empty_downloads_body),
            modifier = Modifier.padding(horizontal = padding),
        )
        return
    }

    var collapsedGroups by remember { mutableStateOf(emptySet<String>()) }

    fun liveBytes(entry: DownloadEntry): Long =
        state.downloadProgress[entry.key]?.bytesDownloaded?.takeIf { it > 0 } ?: entry.sizeBytes

    fun statusFor(entry: DownloadEntry): EpisodeDownloadStatus {
        val live = state.downloadProgress[entry.key]
        return EpisodeDownloadStatus(
            state = entry.state,
            fraction = ((live?.percent ?: 0f) / 100f).coerceIn(0f, 1f),
            sizeBytes = liveBytes(entry),
            totalBytes = live?.totalBytes ?: 0L,
            unavailable = entry.volumeId.isNotBlank() && entry.volumeId !in state.mountedVolumes,
            isRemuxed = entry.isRemuxed,
        )
    }

    val allGroups = remember(state.downloads, state.downloadProgress) {
        state.downloads
            .groupBy { it.titleKey }
            .map { (titleKey, rawEntries) ->
                val sortedEpisodes = rawEntries.sortedWith(
                    compareBy<DownloadEntry> { it.episodeNumber < 0f }
                        .thenBy { it.episodeNumber }
                        .thenBy { it.createdAt },
                )
                val representative = rawEntries.first()
                val active = rawEntries.filterNot { it.isComplete }
                // Count completed episodes as 1.0 alongside active episodes so finishing
                // one episode advances overall progress instead of resetting the bar to 0%.
                val overallFraction = rawEntries.map { entry ->
                    if (entry.isComplete) {
                        1f
                    } else {
                        ((state.downloadProgress[entry.key]?.percent ?: 0f) / 100f).coerceIn(0f, 1f)
                    }
                }.average().toFloat().coerceIn(0f, 1f)
                DownloadGroup(
                    titleKey = titleKey,
                    card = representative.toCard(),
                    entries = sortedEpisodes,
                    totalSizeBytes = rawEntries.sumOf(::liveBytes),
                    activeCount = active.size,
                    aggregateFraction = overallFraction,
                )
            }
            .sortedWith(
                compareByDescending<DownloadGroup> { it.activeCount > 0 }
                    .thenByDescending { group -> group.entries.maxOf { it.createdAt } },
            )
    }

    val groups = remember(allGroups, query) {
        val needle = query.trim().lowercase()
        if (needle.isEmpty()) {
            allGroups
        } else {
            allGroups.filter { group ->
                group.card.title.lowercase().contains(needle) ||
                    group.card.sourceName.lowercase().contains(needle)
            }
        }
    }

    val totalEpisodes = state.downloads.size
    val totalSizeBytes = remember(allGroups) { allGroups.sumOf { it.totalSizeBytes } }
    val activeTotal = remember(state.downloads) { state.downloads.count { !it.isComplete } }
    val selectedEntries = remember(state.downloads, selectedKeys) {
        state.downloads.filter { it.key in selectedKeys }
    }
    val selectedSizeBytes = remember(selectedEntries, state.downloadProgress) {
        selectedEntries.sumOf(::liveBytes)
    }
    val batchDeleteLabel = if (selectedEntries.size == 1) {
        selectedEntries.first().episodeDisplayName()
    } else {
        stringResource(R.string.downloads_delete_batch_label, selectedEntries.size)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        DownloadsToolbar(
            groupCount = allGroups.size,
            episodeCount = totalEpisodes,
            activeCount = activeTotal,
            totalSizeBytes = totalSizeBytes,
            selectionMode = selectionMode,
            selectedCount = selectedEntries.size,
            selectedSizeBytes = selectedSizeBytes,
            allSelected = selectedEntries.size == totalEpisodes && totalEpisodes > 0,
            onEnterSelection = { onSelectionModeChange(true) },
            onExitSelection = { onSelectionModeChange(false) },
            onToggleSelectAll = {
                if (selectedEntries.size == totalEpisodes) {
                    onSelectedKeysChange(emptySet())
                } else {
                    onSelectedKeysChange(state.downloads.mapTo(LinkedHashSet()) { it.key })
                }
            },
            onDeleteSelected = {
                if (selectedEntries.isNotEmpty()) {
                    onDelete(
                        DownloadDeleteTarget(
                            key = selectedEntries.first().key,
                            label = batchDeleteLabel,
                            sizeBytes = selectedSizeBytes,
                            unfinished = selectedEntries.all { !it.isComplete },
                            keys = selectedEntries.map { it.key },
                        ),
                    )
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = padding)
                .padding(bottom = 12.dp),
        )

        if (groups.isEmpty()) {
            LibraryEmptyCard(
                icon = Icons.Rounded.SearchOff,
                title = stringResource(R.string.library_empty_search_title),
                body = stringResource(R.string.library_empty_search_body),
                actionLabel = stringResource(R.string.downloads_clear_selection),
                onAction = onClearFilter,
                modifier = Modifier.padding(horizontal = padding),
            )
            return
        }

        val downloadColumns = if (isWide && groups.size > 1) 2 else 1

        LazyVerticalGrid(
            columns = GridCells.Fixed(downloadColumns),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = padding,
                end = padding,
                bottom = 24.dp + NavOverlayPadding,
            ),
            horizontalArrangement = Arrangement.spacedBy(columnGap),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(items = groups, key = { it.titleKey }) { group ->
                val groupDeleteLabel = if (group.entries.size == 1) {
                    group.entries.first().episodeDisplayName()
                } else {
                    stringResource(
                        R.string.downloads_delete_group_label,
                        group.entries.size,
                        group.card.title,
                    )
                }

                DownloadGroupCard(
                    group = group,
                    expanded = group.titleKey !in collapsedGroups,
                    selectionMode = selectionMode,
                    selectedKeys = selectedKeys,
                    statusFor = ::statusFor,
                    onToggleExpand = {
                        collapsedGroups = if (group.titleKey in collapsedGroups) {
                            collapsedGroups - group.titleKey
                        } else {
                            collapsedGroups + group.titleKey
                        }
                    },
                    onToggleGroupSelect = {
                        val groupKeys = group.entries.mapTo(HashSet()) { it.key }
                        val allInGroupSelected = groupKeys.all { it in selectedKeys }
                        onSelectedKeysChange(
                            if (allInGroupSelected) selectedKeys - groupKeys else selectedKeys + groupKeys,
                        )
                    },
                    onToggleEpisodeSelect = { key ->
                        onSelectedKeysChange(
                            if (key in selectedKeys) selectedKeys - key else selectedKeys + key,
                        )
                    },
                    onEnterSelectionWith = { key ->
                        onSelectionModeChange(true)
                        onSelectedKeysChange(selectedKeys + key)
                    },
                    onOpenDetail = { onOpenDetail(group.card) },
                    onDeleteGroup = {
                        onDelete(
                            DownloadDeleteTarget(
                                key = group.entries.first().key,
                                label = groupDeleteLabel,
                                sizeBytes = group.totalSizeBytes,
                                unfinished = group.entries.all { !it.isComplete },
                                keys = group.entries.map { it.key },
                            ),
                        )
                    },
                    onPlay = { entry -> onPlay?.invoke(entry) },
                    onPause = onPause,
                    onResume = onResume,
                    onDeleteEpisode = { entry ->
                        onDelete(
                            DownloadDeleteTarget(
                                key = entry.key,
                                label = entry.episodeDisplayName(),
                                sizeBytes = liveBytes(entry),
                                unfinished = !entry.isComplete,
                            ),
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun DownloadsToolbar(
    groupCount: Int,
    episodeCount: Int,
    activeCount: Int,
    totalSizeBytes: Long,
    selectionMode: Boolean,
    selectedCount: Int,
    selectedSizeBytes: Long,
    allSelected: Boolean,
    onEnterSelection: () -> Unit,
    onExitSelection: () -> Unit,
    onToggleSelectAll: () -> Unit,
    onDeleteSelected: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.wb
    val shape = RoundedCornerShape(16.dp)

    if (!selectionMode) {
        val showLabel = if (groupCount == 1) {
            stringResource(R.string.downloads_show_count_one)
        } else {
            stringResource(R.string.downloads_show_count_many, groupCount)
        }
        val epLabel = if (episodeCount == 1) {
            stringResource(R.string.downloads_episode_count_one)
        } else {
            stringResource(R.string.downloads_episode_count_many, episodeCount)
        }
        val summary = listOfNotNull(
            showLabel,
            epLabel,
            totalSizeBytes.takeIf { it > 0L }?.let(::formatBytes),
        ).joinToString(" · ")

        Row(
            modifier = modifier
                .clip(shape)
                .background(tokens.colors.surfaceCard)
                .border(1.dp, tokens.colors.borderSubtle, shape)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = tokens.colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (activeCount > 0) {
                    Text(
                        text = stringResource(R.string.downloads_active_count, activeCount),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = tokens.colors.accent,
                    )
                }
            }
            ToolbarPillButton(
                label = stringResource(R.string.downloads_select),
                icon = Icons.Rounded.Checklist,
                onClick = onEnterSelection,
            )
        }
    } else {
        val selectedSummary = listOfNotNull(
            stringResource(R.string.downloads_selected_count, selectedCount),
            selectedSizeBytes.takeIf { it > 0L }?.let(::formatBytes),
        ).joinToString(" · ")

        Row(
            modifier = modifier
                .clip(shape)
                .background(tokens.colors.surfaceElevated)
                .border(1.dp, tokens.colors.accent.copy(alpha = 0.35f), shape)
                .padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = selectedSummary,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = tokens.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            ToolbarPillButton(
                label = stringResource(
                    if (allSelected) R.string.downloads_clear_selection else R.string.downloads_select_all,
                ),
                onClick = onToggleSelectAll,
            )
            if (selectedCount > 0) {
                ToolbarPillButton(
                    label = stringResource(R.string.downloads_delete_selected, selectedCount),
                    icon = Icons.Rounded.DeleteOutline,
                    fill = tokens.colors.danger,
                    contentColor = Color.White,
                    onClick = onDeleteSelected,
                )
            }
            ToolbarPillButton(
                icon = Icons.Rounded.Close,
                contentDescription = stringResource(R.string.downloads_cancel_selection),
                onClick = onExitSelection,
            )
        }
    }
}

// ------------------------------------------------------------ Shared UI Primitives

@Composable
private fun LibraryEmptyCard(
    icon: ImageVector,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val tokens = MaterialTheme.wb
    val shape = RoundedCornerShape(16.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 24.dp),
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
                ToolbarPillButton(
                    label = actionLabel,
                    fill = tokens.colors.accent,
                    contentColor = tokens.colors.onAccent,
                    onClick = onAction,
                )
            }
        }
    }
}

@Composable
private fun ToolbarPillButton(
    onClick: () -> Unit,
    label: String? = null,
    icon: ImageVector? = null,
    contentDescription: String? = null,
    fill: Color = MaterialTheme.wb.colors.surfaceCard,
    contentColor: Color = MaterialTheme.wb.colors.textPrimary,
) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()
    val shape = RoundedCornerShape(10.dp)
    val isAccentFill = fill != tokens.colors.surfaceCard

    Row(
        modifier = Modifier
            .adaptiveFocus(interaction, shape, scale = false)
            .clip(shape)
            .background(fill)
            .then(
                if (isAccentFill) Modifier else Modifier.border(1.dp, tokens.colors.borderDefault, shape),
            )
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(horizontal = if (label != null) 12.dp else 8.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = contentColor,
                modifier = Modifier.size(15.dp),
            )
        }
        if (label != null) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (isAccentFill) FontWeight.SemiBold else FontWeight.Medium,
                color = contentColor,
                maxLines = 1,
            )
        }
    }
}

// ------------------------------------------------------------ Formatting Helpers

private fun formatRemainingDuration(durationMs: Long, positionMs: Long): String? {
    if (durationMs <= 0L || positionMs <= 0L) return null
    val remainingSec = ((durationMs - positionMs).coerceAtLeast(0L)) / 1_000L
    if (remainingSec < 60L) return "<1m"
    val totalMin = remainingSec / 60L
    val hours = totalMin / 60L
    val mins = totalMin % 60L
    return when {
        hours > 0L && mins > 0L -> "${hours}h ${mins}m"
        hours > 0L -> "${hours}h"
        else -> "${mins}m"
    }
}

private fun bucketFor(timestampMs: Long, nowMs: Long): HistoryBucket {
    if (timestampMs <= 0L) return HistoryBucket.EARLIER
    val startOfToday = Calendar.getInstance().apply {
        timeInMillis = nowMs
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    return when {
        timestampMs >= startOfToday -> HistoryBucket.TODAY
        timestampMs >= startOfToday - DAY_MS -> HistoryBucket.YESTERDAY
        timestampMs >= startOfToday - 7L * DAY_MS -> HistoryBucket.THIS_WEEK
        else -> HistoryBucket.EARLIER
    }
}

private fun formatRelativeDate(timestampMs: Long): String {
    if (timestampMs <= 0L) return ""
    val diffMs = (System.currentTimeMillis() - timestampMs).coerceAtLeast(0L)
    val mins = diffMs / 60_000L
    val hours = mins / 60L
    return when {
        mins < 1L -> "Just now"
        mins < 60L -> "${mins}m ago"
        hours < 24L -> "${hours}h ago"
        hours < 48L -> "Yesterday"
        else -> SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(timestampMs))
    }
}

private val WIDE_BREAKPOINT = 600.dp
private const val DAY_MS = 86_400_000L
