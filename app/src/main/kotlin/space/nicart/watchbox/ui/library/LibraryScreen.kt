package space.nicart.watchbox.ui.library

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.unit.sp
import space.nicart.watchbox.core.ui.WbTokens
import space.nicart.watchbox.core.ui.cinemaPressScale
import space.nicart.watchbox.core.ui.tvParallaxContent
import space.nicart.watchbox.core.ui.wbType
import space.nicart.watchbox.ui.components.WbBackButton
import space.nicart.watchbox.ui.components.WbGlassIconButton
import space.nicart.watchbox.ui.components.WbPosterCard
import space.nicart.watchbox.ui.components.WbShelfHeader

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items as staggeredItems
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
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.PlayArrow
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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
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
import space.nicart.watchbox.data.local.DownloadState
import space.nicart.watchbox.data.local.WatchHistoryEntry
import space.nicart.watchbox.data.local.WatchlistEntry
import coil.compose.SubcomposeAsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import space.nicart.watchbox.domain.AnimeCard
import space.nicart.watchbox.domain.ContinueBannerArtwork
import space.nicart.watchbox.ui.components.NavOverlayPadding
import space.nicart.watchbox.ui.components.PosterMetrics
import space.nicart.watchbox.ui.components.WbAsyncImage
import space.nicart.watchbox.ui.components.WbProgressBar
import space.nicart.watchbox.ui.components.sectionHorizontalPadding
import space.nicart.watchbox.ui.detail.TrimTransparentLogoTransformation
import space.nicart.watchbox.ui.detail.readableAccentOnWhite
import space.nicart.watchbox.ui.detail.rememberDynamicAccentColor
import space.nicart.watchbox.ui.download.DownloadDeleteDialog
import space.nicart.watchbox.ui.download.DownloadDeleteTarget
import space.nicart.watchbox.ui.download.EpisodeDownloadStatus
import space.nicart.watchbox.ui.download.formatBytes
import kotlin.math.roundToInt

/** Top-level My Space categories with icon and localized label. */
private enum class LibraryTab(
    val labelRes: Int,
    val icon: ImageVector,
) {
    MY_LIST(R.string.library_tab_my_list, Icons.Rounded.Bookmark),
    DOWNLOADS(R.string.library_tab_downloads, Icons.Rounded.CloudDownload),
}

/**
 * My Space: personal collection across saved titles and grouped offline downloads.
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
    /** Optional Settings shortcut shown in the My Space top bar on phones. */
    onOpenSettings: (() -> Unit)? = null,
    /** Optional History shortcut triggered by tapping the Watched stat column. */
    onOpenHistory: (() -> Unit)? = null,
    /** Increments when the user taps a download notification to jump straight into Downloads. */
    openDownloadsSignal: Long = 0L,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val activeTabName by viewModel.activeTabName.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val sortByTitle by viewModel.sortByTitle.collectAsStateWithLifecycle()
    val sourceFilter by viewModel.sourceFilter.collectAsStateWithLifecycle()

    val tab = remember(activeTabName) {
        LibraryTab.entries.firstOrNull { it.name == activeTabName } ?: LibraryTab.MY_LIST
    }

    var showSubView by rememberSaveable { mutableStateOf(false) }
    var searchExpanded by remember { mutableStateOf(searchQuery.isNotEmpty()) }
    var manageMyList by remember { mutableStateOf(false) }

    // Held here rather than inside the row: a dialog owned by a list item is destroyed the
    // moment that item scrolls out of view, taking the confirmation with it.
    var pendingDelete by remember { mutableStateOf<DownloadDeleteTarget?>(null) }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedDownloadKeys by remember { mutableStateOf(emptySet<String>()) }
    var initialExpandedDownloadTitleKey by remember { mutableStateOf<String?>(null) }

    BackHandler(enabled = showSubView) {
        showSubView = false
        searchExpanded = false
        manageMyList = false
        selectionMode = false
        initialExpandedDownloadTitleKey = null
    }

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

    LaunchedEffect(openDownloadsSignal) {
        if (openDownloadsSignal > 0L) {
            viewModel.selectTab(LibraryTab.DOWNLOADS.name)
            showSubView = true
        }
    }

    val activeDownloadCount = remember(state.downloads) {
        state.downloads.count { it.isActive }
    }
    val downloadTitleCount = remember(state.downloads) {
        state.downloads.map { it.titleKey }.distinct().size
    }

    fun tabCount(entry: LibraryTab): Int = when (entry) {
        LibraryTab.MY_LIST -> state.myList.size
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

        // Subtle top atmospheric wash matching Cinevia
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
                .background(
                    Brush.verticalGradient(
                        0f to tokens.colors.accent.copy(alpha = 0.06f),
                        1f to Color.Transparent,
                    ),
                ),
        )

        if (!showSubView) {
            MySpaceOverview(
                state = state,
                padding = padding,
                onOpenSettings = onOpenSettings,
                onOpenHistory = onOpenHistory,
                onOpenSearch = {
                    initialExpandedDownloadTitleKey = null
                    showSubView = true
                    searchExpanded = true
                },
                onOpenTab = { target ->
                    initialExpandedDownloadTitleKey = null
                    viewModel.selectTab(target.name)
                    showSubView = true
                },
                onOpenAnime = onOpenAnime,
                onResume = onResume,
                onOpenDownloadGroup = { group ->
                    val single = group.entries.singleOrNull()
                    if (single != null && single.isComplete && onPlayDownload != null) {
                        onPlayDownload(single)
                    } else {
                        initialExpandedDownloadTitleKey = group.titleKey
                        viewModel.selectTab(LibraryTab.DOWNLOADS.name)
                        showSubView = true
                    }
                },
                onDeleteDownloadGroup = { group, deleteLabel ->
                    pendingDelete = DownloadDeleteTarget(
                        key = group.entries.first().key,
                        label = deleteLabel,
                        sizeBytes = group.totalSizeBytes,
                        unfinished = group.entries.all { !it.isComplete },
                        keys = group.entries.map { it.key },
                    )
                },
            )
        } else {
        Column(modifier = Modifier.fillMaxSize()) {
            // Sub-view Header with Back arrow to My Space overview
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = padding)
                    .padding(top = 10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    WbBackButton(
                        onClick = {
                            showSubView = false
                            searchExpanded = false
                            manageMyList = false
                            selectionMode = false
                            initialExpandedDownloadTitleKey = null
                        },
                        frameless = true,
                    )
                    Text(
                        text = stringResource(tab.labelRes),
                        style = MaterialTheme.typography.headlineMedium,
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

                    LibraryTab.DOWNLOADS -> DownloadsTab(
                        state = state,
                        query = searchQuery,
                        isWide = isWide,
                        columnGap = paneGap,
                        padding = padding,
                        initialExpandedTitleKey = initialExpandedDownloadTitleKey,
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
                        onPauseAll = viewModel::pauseAllDownloads,
                        onResumeAll = viewModel::resumeAllDownloads,
                        onRetryFailed = viewModel::retryFailedDownloads,
                        onPrioritize = viewModel::prioritizeDownload,
                        onDelete = { target -> pendingDelete = target },
                    )
                }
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
    val shape = RoundedCornerShape(WbTokens.Radius.glassCapsule)

    Row(
        modifier = Modifier
            .adaptiveFocus(interaction, shape, scale = false)
            .cinemaPressScale(interaction)
            .clip(shape)
            .background(tokens.colors.accent.copy(alpha = 0.18f))
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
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
internal fun HeaderActionPill(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean,
    onClick: () -> Unit,
    label: String? = null,
) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()
    val shape = RoundedCornerShape(WbTokens.Radius.glassCapsule)
    val bg = if (active) tokens.colors.accent.copy(alpha = 0.20f) else tokens.colors.surfaceContainerHigh
    val tint = if (active) tokens.colors.accent else tokens.colors.textSecondary

    Row(
        modifier = Modifier
            .defaultMinSize(minWidth = 42.dp, minHeight = 40.dp)
            .adaptiveFocus(interaction, shape, scale = false)
            .cinemaPressScale(interaction)
            .clip(shape)
            .background(bg)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(horizontal = if (label != null) 14.dp else 11.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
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
    val shape = RoundedCornerShape(WbTokens.Radius.glassCapsule)
    val bg = if (selected) tokens.colors.accent else Color.Transparent
    val content = if (selected) tokens.colors.onAccent else tokens.colors.textSecondary
    val badgeBg = if (selected) {
        tokens.colors.onAccent.copy(alpha = 0.14f)
    } else {
        tokens.colors.surfaceContainerHigh
    }
    val badgeText = if (selected) tokens.colors.onAccent else tokens.colors.textMuted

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
            .padding(horizontal = 16.dp, vertical = 9.dp),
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
                    .clip(CircleShape)
                    .background(badgeBg)
                    .padding(horizontal = 7.dp, vertical = 1.dp),
            ) {
                Text(
                    text = "$count",
                    style = MaterialTheme.wbType.tabularSm,
                    fontWeight = FontWeight.SemiBold,
                    color = badgeText,
                )
            }
        }
        if (showActiveDot) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (selected) tokens.colors.accent else tokens.colors.accent),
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
    val shape = RoundedCornerShape(WbTokens.Radius.glassCapsule)

    Box(
        modifier = Modifier
            .adaptiveFocus(interaction, shape, scale = false)
            .cinemaPressScale(interaction)
            .clip(shape)
            .background(
                if (selected) tokens.colors.accent.copy(alpha = 0.20f) else tokens.colors.surfaceContainerHigh,
            )
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 7.dp),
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
    val shape = RoundedCornerShape(WbTokens.Radius.poster)

    Column(
        modifier = Modifier.fillMaxWidth(),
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
                .then(
                    if (manageMode) Modifier.border(1.5.dp, tokens.colors.danger.copy(alpha = 0.72f), shape)
                    else Modifier,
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
                modifier = Modifier
                    .fillMaxSize()
                    .tvParallaxContent(interaction),
            )

            if (manageMode) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(7.dp)
                        .size(28.dp)
                        .clip(CircleShape)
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
            style = MaterialTheme.wbType.editorialCardTitle,
            color = tokens.colors.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp),
        )

        if (card.rating > 0.0 || card.sourceName.isNotBlank()) {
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
                        text = String.format(java.util.Locale.US, "%.1f", card.rating),
                        style = MaterialTheme.wbType.tabularSm.copy(
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = tokens.colors.warning,
                        maxLines = 1,
                    )
                }
                if (card.sourceName.isNotBlank()) {
                    Text(
                        text = card.sourceName,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                        color = tokens.colors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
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
    initialExpandedTitleKey: String? = null,
    selectionMode: Boolean,
    selectedKeys: Set<String>,
    onSelectionModeChange: (Boolean) -> Unit,
    onSelectedKeysChange: (Set<String>) -> Unit,
    onClearFilter: () -> Unit,
    onOpenDetail: (AnimeCard) -> Unit,
    onPlay: ((DownloadEntry) -> Unit)?,
    onPause: (String) -> Unit,
    onResume: (String) -> Unit,
    onPauseAll: () -> Unit,
    onResumeAll: () -> Unit,
    onRetryFailed: () -> Unit,
    onPrioritize: (String) -> Unit,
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

    var expandedGroups by remember(initialExpandedTitleKey) {
        mutableStateOf(setOfNotNull(initialExpandedTitleKey))
    }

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
            isPausable = entry.isPausable,
            bytesPerSecond = live?.bytesPerSecond ?: 0L,
            etaSeconds = live?.etaSeconds ?: -1L,
            errorMessage = entry.errorMessage,
            pauseReason = entry.pauseReason,
        )
    }

    val allGroups = remember(state.downloads, state.downloadProgress) {
        buildDownloadGroups(state.downloads, state.downloadProgress)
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
    val activeTotal = remember(state.downloads) { state.downloads.count { it.isActive } }
    val pausableActiveTotal = remember(state.downloads) {
        state.downloads.count { it.isActive && (it.state == DownloadState.QUEUED || it.canPause) }
    }
    val pausedTotal = remember(state.downloads) { state.downloads.count { it.state == DownloadState.PAUSED } }
    val failedTotal = remember(state.downloads) { state.downloads.count { it.state == DownloadState.FAILED } }
    val queuedTotal = remember(state.downloads) { state.downloads.count { it.state == DownloadState.QUEUED } }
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
            pausedCount = pausedTotal,
            failedCount = failedTotal,
            pausableActiveCount = pausableActiveTotal,
            totalSizeBytes = totalSizeBytes,
            selectionMode = selectionMode,
            selectedCount = selectedEntries.size,
            selectedSizeBytes = selectedSizeBytes,
            allSelected = selectedEntries.size == totalEpisodes && totalEpisodes > 0,
            onEnterSelection = { onSelectionModeChange(true) },
            onExitSelection = { onSelectionModeChange(false) },
            onPauseAll = onPauseAll,
            onResumeAll = onResumeAll,
            onRetryFailed = onRetryFailed,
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

        LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Fixed(downloadColumns),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = padding,
                end = padding,
                bottom = 24.dp + NavOverlayPadding,
            ),
            horizontalArrangement = Arrangement.spacedBy(columnGap),
            verticalItemSpacing = 12.dp,
        ) {
            staggeredItems(items = groups, key = { it.titleKey }) { group ->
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
                    expanded = group.titleKey in expandedGroups,
                    selectionMode = selectionMode,
                    selectedKeys = selectedKeys,
                    statusFor = ::statusFor,
                    onToggleExpand = {
                        expandedGroups = if (group.titleKey in expandedGroups) {
                            expandedGroups - group.titleKey
                        } else {
                            expandedGroups + group.titleKey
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
                    onPrioritize = onPrioritize,
                    hasMultipleQueued = queuedTotal > 1,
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
    pausedCount: Int,
    failedCount: Int,
    pausableActiveCount: Int,
    totalSizeBytes: Long,
    selectionMode: Boolean,
    selectedCount: Int,
    selectedSizeBytes: Long,
    allSelected: Boolean,
    onEnterSelection: () -> Unit,
    onExitSelection: () -> Unit,
    onPauseAll: () -> Unit,
    onResumeAll: () -> Unit,
    onRetryFailed: () -> Unit,
    onToggleSelectAll: () -> Unit,
    onDeleteSelected: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.wb
    val shape = RoundedCornerShape(WbTokens.Radius.sheet)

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

        Column(
            modifier = modifier
                .clip(shape)
                .background(tokens.colors.surfaceContainerLow)
                .padding(horizontal = 16.dp, vertical = 11.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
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
                    val queueStatusParts = buildList {
                        if (activeCount > 0) add(stringResource(R.string.downloads_active_count, activeCount))
                        if (pausedCount > 0) add(stringResource(R.string.downloads_paused_count, pausedCount))
                        if (failedCount > 0) add(stringResource(R.string.downloads_failed_count, failedCount))
                    }
                    if (queueStatusParts.isNotEmpty()) {
                        Text(
                            text = queueStatusParts.joinToString(" · "),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = when {
                                activeCount > 0 -> tokens.colors.accent
                                failedCount > 0 -> tokens.colors.danger
                                else -> tokens.colors.textSecondary
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                ToolbarPillButton(
                    label = stringResource(R.string.downloads_select),
                    icon = Icons.Rounded.Checklist,
                    onClick = onEnterSelection,
                )
            }

            if (pausableActiveCount > 0 || pausedCount > 0 || failedCount > 0) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (pausableActiveCount > 0) {
                        item(key = "pause-all") {
                            ToolbarPillButton(
                                label = stringResource(R.string.downloads_pause_all),
                                onClick = onPauseAll,
                            )
                        }
                    }
                    if (pausedCount > 0) {
                        item(key = "resume-all") {
                            ToolbarPillButton(
                                label = stringResource(R.string.downloads_resume_all),
                                fill = tokens.colors.accent,
                                contentColor = tokens.colors.onAccent,
                                onClick = onResumeAll,
                            )
                        }
                    }
                    if (failedCount > 0) {
                        item(key = "retry-failed") {
                            ToolbarPillButton(
                                label = stringResource(R.string.downloads_retry_failed),
                                onClick = onRetryFailed,
                            )
                        }
                    }
                }
            }
        }
    } else {
        val selectedSummary = listOfNotNull(
            stringResource(R.string.downloads_selected_count, selectedCount),
            selectedSizeBytes.takeIf { it > 0L }?.let(::formatBytes),
        ).joinToString(" · ")

        Row(
            modifier = modifier
                .clip(shape)
                .background(tokens.colors.surfaceContainerHigh)
                .padding(horizontal = 16.dp, vertical = 10.dp),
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
internal fun LibraryEmptyCard(
    icon: ImageVector,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val tokens = MaterialTheme.wb
    val shape = RoundedCornerShape(WbTokens.Radius.sheet)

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
                .background(tokens.colors.surfaceContainerLow)
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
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
                    fill = tokens.colors.heroPrimaryCta,
                    contentColor = tokens.colors.heroOnPrimaryCta,
                    onClick = onAction,
                )
            }
        }
    }
}

@Composable
internal fun ToolbarPillButton(
    onClick: () -> Unit,
    label: String? = null,
    icon: ImageVector? = null,
    contentDescription: String? = null,
    fill: Color = MaterialTheme.wb.colors.surfaceContainerHigh,
    contentColor: Color = MaterialTheme.wb.colors.textPrimary,
) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()
    val shape = RoundedCornerShape(WbTokens.Radius.glassCapsule)
    val isAccentFill = fill != tokens.colors.surfaceContainerHigh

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
            .padding(horizontal = if (label != null) 14.dp else 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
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

// ------------------------------------------------------------ Cinevia My Space Overview

@Composable
private fun MySpaceOverview(
    state: LibraryUiState,
    padding: Dp,
    onOpenSettings: (() -> Unit)?,
    onOpenHistory: (() -> Unit)?,
    onOpenSearch: () -> Unit,
    onOpenTab: (LibraryTab) -> Unit,
    onOpenAnime: (AnimeCard) -> Unit,
    onResume: (WatchHistoryEntry) -> Unit,
    onOpenDownloadGroup: (DownloadGroup) -> Unit,
    onDeleteDownloadGroup: (DownloadGroup, String) -> Unit,
) {
    val tokens = MaterialTheme.wb
    val topContinue = state.continueWatching.firstOrNull()
    val downloadGroups = remember(state.downloads, state.downloadProgress) {
        buildDownloadGroups(state.downloads, state.downloadProgress)
    }
    val previewGroups = remember(downloadGroups) { downloadGroups.take(6) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = 12.dp,
            bottom = 28.dp + NavOverlayPadding,
        ),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        // Editorial Serif header matching Screen 3
        item(key = "myspace-header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = padding),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = stringResource(R.string.title_library),
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontSize = 32.sp,
                            lineHeight = 36.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = tokens.colors.textPrimary,
                    )
                    Text(
                        text = stringResource(R.string.my_space_subtitle),
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                        color = tokens.colors.textMuted,
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    WbGlassIconButton(
                        icon = Icons.Rounded.Search,
                        contentDescription = stringResource(R.string.library_search_action),
                        frameless = true,
                        onClick = onOpenSearch,
                    )
                    if (onOpenSettings != null) {
                        WbGlassIconButton(
                            icon = Icons.Rounded.Settings,
                            contentDescription = stringResource(R.string.nav_settings),
                            frameless = true,
                            onClick = onOpenSettings,
                        )
                    }
                }
            }
        }

        // 3-column live stats card
        item(key = "myspace-stats") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = padding)
                    .clip(RoundedCornerShape(16.dp))
                    .background(tokens.colors.surfaceContainerLow)
                    .padding(vertical = 16.dp, horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MySpaceStatColumn(
                    value = state.myList.size.toString(),
                    label = stringResource(R.string.my_space_stat_watchlist),
                    onClick = { onOpenTab(LibraryTab.MY_LIST) },
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier = Modifier
                        .width(0.5.dp)
                        .height(28.dp)
                        .background(tokens.colors.borderSubtle),
                )
                MySpaceStatColumn(
                    value = state.history.size.toString(),
                    label = stringResource(R.string.my_space_stat_watched),
                    onClick = onOpenHistory,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier = Modifier
                        .width(0.5.dp)
                        .height(28.dp)
                        .background(tokens.colors.borderSubtle),
                )
                MySpaceStatColumn(
                    value = downloadGroups.size.toString(),
                    label = stringResource(R.string.my_space_stat_downloads),
                    onClick = { onOpenTab(LibraryTab.DOWNLOADS) },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // Continue Watching spotlight banner in Screen 3's warm atmospheric banner slot
        if (topContinue != null) {
            item(key = "myspace-continue-banner") {
                MySpaceContinueBanner(
                    entry = topContinue,
                    artwork = state.topContinueArtwork,
                    onResume = { onResume(topContinue) },
                    onOpenDetail = {
                        onOpenAnime(
                            AnimeCard(
                                sourceId = topContinue.sourceId,
                                url = topContinue.animeUrl,
                                title = topContinue.title,
                                posterUrl = topContinue.posterUrl,
                                sourceName = topContinue.sourceName,
                            ),
                        )
                    },
                    modifier = Modifier.padding(horizontal = padding),
                )
            }
        }

        // My Watchlist horizontal serif poster rail
        item(key = "myspace-watchlist") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                WbShelfHeader(
                    title = stringResource(R.string.my_space_watchlist_heading),
                    onViewAll = { onOpenTab(LibraryTab.MY_LIST) },
                    modifier = Modifier.padding(horizontal = padding),
                )
                if (state.myList.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = padding)
                            .clip(RoundedCornerShape(14.dp))
                            .background(tokens.colors.surfaceContainerLow)
                            .padding(horizontal = 16.dp, vertical = 18.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.library_empty_mylist_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.colors.textMuted,
                        )
                    }
                } else {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = padding),
                        horizontalArrangement = Arrangement.spacedBy(PosterMetrics.ItemSpacing),
                    ) {
                        items(state.myList.take(15), key = { it.key }) { entry ->
                            val card = AnimeCard(
                                sourceId = entry.sourceId,
                                url = entry.animeUrl,
                                title = entry.title,
                                posterUrl = entry.posterUrl,
                                sourceName = entry.sourceName,
                            )
                            WbPosterCard(
                                card = card,
                                width = 110.dp,
                                subtitle = entry.sourceName,
                                sharedElementKey = "poster-${entry.key}",
                                onClick = { onOpenAnime(card) },
                            )
                        }
                    }
                }
            }
        }

        // Downloads compact vertical list matching Screen 3
        item(key = "myspace-downloads") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                WbShelfHeader(
                    title = stringResource(R.string.my_space_downloads_heading),
                    onViewAll = { onOpenTab(LibraryTab.DOWNLOADS) },
                    modifier = Modifier.padding(horizontal = padding),
                )
                if (previewGroups.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = padding)
                            .clip(RoundedCornerShape(14.dp))
                            .background(tokens.colors.surfaceContainerLow)
                            .padding(horizontal = 16.dp, vertical = 18.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.empty_downloads_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.colors.textMuted,
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = padding),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        previewGroups.forEach { group ->
                            MySpaceDownloadGroupRow(
                                group = group,
                                onOpen = { onOpenDownloadGroup(group) },
                                onDelete = { label -> onDeleteDownloadGroup(group, label) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MySpaceStatColumn(
    value: String,
    label: String,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interaction,
                        indication = LocalIndication.current,
                        onClick = onClick,
                    )
                } else {
                    Modifier
                },
            )
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = value,
            style = MaterialTheme.wbType.tabularMd.copy(
                fontSize = 20.sp,
                lineHeight = 24.sp,
                fontWeight = FontWeight.Medium,
            ),
            color = tokens.colors.textPrimary,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
            color = tokens.colors.textMuted,
            maxLines = 1,
        )
    }
}

@Composable
private fun MySpaceContinueBanner(
    entry: WatchHistoryEntry,
    artwork: ContinueBannerArtwork?,
    onResume: () -> Unit,
    onOpenDetail: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.wb
    val context = LocalContext.current
    val shape = RoundedCornerShape(18.dp)
    val remaining = remember(entry.durationMs, entry.positionMs) {
        formatRemainingDuration(entry.durationMs, entry.positionMs)
    }
    val pct = (entry.progress * 100f).roundToInt().coerceIn(1, 99)
    val metaLine = listOfNotNull(
        entry.episodeLabel.takeIf { it.isNotBlank() },
        remaining?.let { stringResource(R.string.library_time_left, it) } ?: "$pct%",
    ).joinToString(" · ")

    val bgImageUrl = artwork?.backdropUrl?.takeIf { it.isNotBlank() } ?: entry.posterUrl
    val logoUrl = artwork?.logoUrl?.takeIf { it.isNotBlank() }
    val bannerAccent = rememberDynamicAccentColor(
        primaryUrl = logoUrl,
        fallbackUrl = bgImageUrl,
        defaultColor = tokens.colors.accent,
    )
    val resumeInk = remember(bannerAccent) { readableAccentOnWhite(bannerAccent) }
    val gradientStart = remember(bannerAccent) {
        lerp(bannerAccent, Color(0xFF0E0E13), 0.24f)
    }
    val gradientMid = remember(bannerAccent) {
        lerp(Color(0xFF101015), bannerAccent, 0.28f)
    }
    val gradientEnd = remember(bannerAccent) {
        lerp(Color(0xFF101015), bannerAccent, 0.14f)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(156.dp)
            .clip(shape)
            .background(gradientMid)
            .border(1.dp, bannerAccent.copy(alpha = 0.28f), shape)
            .clickable(onClick = onOpenDetail),
    ) {
        WbAsyncImage(
            url = bgImageUrl,
            contentDescription = entry.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0.00f to gradientStart.copy(alpha = 0.92f),
                        0.56f to gradientMid.copy(alpha = 0.78f),
                        1.00f to gradientEnd.copy(alpha = 0.84f),
                    ),
                ),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.72f to Color.Black.copy(alpha = 0.22f),
                        1.0f to Color.Black.copy(alpha = 0.52f),
                    ),
                ),
        )

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.library_up_next).uppercase(),
                    style = MaterialTheme.wbType.eyebrow,
                    color = Color.White.copy(alpha = 0.86f),
                )

                if (logoUrl != null) {
                    val logoRequest = remember(context, logoUrl) {
                        ImageRequest.Builder(context)
                            .data(logoUrl)
                            .memoryCacheKey("$logoUrl#banner-trim")
                            .diskCacheKey(logoUrl)
                            .memoryCachePolicy(CachePolicy.ENABLED)
                            .diskCachePolicy(CachePolicy.ENABLED)
                            .transformations(TrimTransparentLogoTransformation)
                            .crossfade(200)
                            .build()
                    }
                    SubcomposeAsyncImage(
                        model = logoRequest,
                        contentDescription = entry.title,
                        contentScale = ContentScale.Fit,
                        alignment = Alignment.CenterStart,
                        modifier = Modifier
                            .heightIn(min = 32.dp, max = 56.dp)
                            .widthIn(max = 210.dp),
                        loading = {
                            Text(
                                text = entry.title,
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontSize = 21.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = Color.White,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        error = {
                            Text(
                                text = entry.title,
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontSize = 21.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = Color.White,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                    )
                } else {
                    Text(
                        text = entry.title,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = 21.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (metaLine.isNotBlank()) {
                    Text(
                        text = metaLine,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        color = Color.White.copy(alpha = 0.84f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Row(
                modifier = Modifier
                    .defaultMinSize(minHeight = 40.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color.White)
                    .clickable(onClick = onResume)
                    .padding(horizontal = 16.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = resumeInk,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = stringResource(R.string.library_resume),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Bold,
                    ),
                    color = resumeInk,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun MySpaceDownloadGroupRow(
    group: DownloadGroup,
    onOpen: () -> Unit,
    onDelete: (String) -> Unit,
) {
    val tokens = MaterialTheme.wb
    val thumbShape = RoundedCornerShape(10.dp)
    val episodeCount = group.entries.size
    val episodeLabel = if (episodeCount == 1) {
        stringResource(R.string.downloads_episode_count_one)
    } else {
        stringResource(R.string.downloads_episode_count_many, episodeCount)
    }
    val activeLabel = if (group.activeCount > 0) {
        val percent = (group.aggregateFraction * 100f).roundToInt().coerceIn(0, 100)
        "${stringResource(R.string.downloads_active_count, group.activeCount)} · $percent%"
    } else {
        null
    }
    val deleteLabel = if (episodeCount == 1) {
        group.entries.first().episodeDisplayName()
    } else {
        stringResource(R.string.downloads_delete_group_label, episodeCount, group.card.title)
    }
    val meta = listOfNotNull(
        group.totalSizeBytes.takeIf { it > 0L }?.let(::formatBytes),
        episodeLabel,
        activeLabel,
    ).joinToString(" · ")

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onOpen)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .width(92.dp)
                .height(54.dp)
                .clip(thumbShape)
                .background(tokens.colors.surfaceContainerLow),
        ) {
            WbAsyncImage(
                url = group.card.posterUrl,
                contentDescription = group.card.title,
                contentScale = ContentScale.Crop,
                fallbackLabel = group.card.title,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.56f))
                    .border(0.75.dp, Color.White.copy(alpha = 0.28f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(15.dp),
                )
            }
            if (episodeCount > 1) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(
                            end = 5.dp,
                            bottom = if (group.activeCount > 0) 6.dp else 5.dp,
                        )
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color.Black.copy(alpha = 0.72f))
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "$episodeCount",
                        style = MaterialTheme.wbType.tabularSm.copy(
                            fontSize = 10.sp,
                            lineHeight = 12.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = Color.White,
                        maxLines = 1,
                    )
                }
            }
            if (group.activeCount > 0) {
                WbProgressBar(
                    progress = group.aggregateFraction,
                    height = 2.5.dp,
                    flush = true,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth(),
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = group.card.title,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                ),
                color = tokens.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (meta.isNotBlank()) {
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    color = if (group.activeCount > 0) tokens.colors.accent else tokens.colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .clickable { onDelete(deleteLabel) },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.MoreVert,
                contentDescription = stringResource(R.string.downloads_delete_group),
                tint = tokens.colors.textSecondary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

private val WIDE_BREAKPOINT = 600.dp
