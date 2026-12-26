package space.nicart.watchbox.ui.library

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import space.nicart.watchbox.R
import space.nicart.watchbox.core.ui.LocalFoldableState
import space.nicart.watchbox.core.ui.WbTokens
import space.nicart.watchbox.core.ui.adaptiveFocus
import space.nicart.watchbox.core.ui.rememberFocusInteraction
import space.nicart.watchbox.core.ui.tvInitialFocus
import space.nicart.watchbox.core.ui.wb
import space.nicart.watchbox.data.local.WatchHistoryEntry
import space.nicart.watchbox.domain.AnimeCard
import space.nicart.watchbox.ui.components.NavOverlayPadding
import space.nicart.watchbox.ui.components.WbAsyncImage
import space.nicart.watchbox.ui.components.WbProgressBar
import space.nicart.watchbox.ui.components.sectionHorizontalPadding
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private enum class HistoryBucket(val labelRes: Int) {
    TODAY(R.string.library_history_today),
    YESTERDAY(R.string.library_history_yesterday),
    THIS_WEEK(R.string.library_history_this_week),
    EARLIER(R.string.library_history_earlier),
}

/**
 * Dedicated History page displaying chronological watch history grouped into Today, Yesterday,
 * This Week, and Earlier buckets with independent search and sort state.
 */
@UnstableApi
@Composable
fun HistoryScreen(
    viewModel: LibraryViewModel,
    onOpenAnime: (AnimeCard) -> Unit,
    onResume: (WatchHistoryEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var searchExpanded by rememberSaveable { mutableStateOf(false) }
    var sortByTitle by rememberSaveable { mutableStateOf(false) }

    val tokens = MaterialTheme.wb
    val focusManager = LocalFocusManager.current
    val foldable = LocalFoldableState.current

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val padding = sectionHorizontalPadding(maxWidth)
        val isWide = maxWidth >= HISTORY_WIDE_BREAKPOINT
        val paneGap = if (isWide) foldable.hingeAwareGap(12.dp) else 12.dp

        // Subtle top atmospheric wash matching My Space and the Movies In Theaters palette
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

        Column(modifier = Modifier.fillMaxSize()) {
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
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.nav_history),
                            style = MaterialTheme.typography.displaySmall.copy(
                                fontSize = 32.sp,
                                lineHeight = 36.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = tokens.colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (state.history.isNotEmpty()) {
                            Text(
                                text = "${state.history.size} ${stringResource(R.string.my_space_stat_watched).lowercase()}",
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                                color = tokens.colors.textMuted,
                                maxLines = 1,
                            )
                        }
                    }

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
                        onClick = { sortByTitle = !sortByTitle },
                    )

                    HeaderActionPill(
                        icon = if (searchExpanded) Icons.Rounded.Close else Icons.Rounded.Search,
                        label = if (isWide && !searchExpanded) stringResource(R.string.library_search_action) else null,
                        contentDescription = stringResource(R.string.library_search_action),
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
                            .padding(top = 12.dp),
                    )
                }

                Spacer(Modifier.height(14.dp))
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                HistoryTimelineTab(
                    entries = state.history,
                    query = searchQuery,
                    sortByTitle = sortByTitle,
                    isWide = isWide,
                    columnGap = paneGap,
                    padding = padding,
                    onClearFilter = { searchQuery = "" },
                    onOpenDetail = onOpenAnime,
                    onResume = onResume,
                    onRemove = viewModel::removeFromHistory,
                )
            }
        }
    }
}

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
        modifier = Modifier
            .fillMaxSize()
            .tvInitialFocus(),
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
    val shape = RoundedCornerShape(WbTokens.Radius.hubTile)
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
            .background(tokens.colors.surfaceContainerLow)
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

private val HISTORY_WIDE_BREAKPOINT = 600.dp
private const val DAY_MS = 86_400_000L
