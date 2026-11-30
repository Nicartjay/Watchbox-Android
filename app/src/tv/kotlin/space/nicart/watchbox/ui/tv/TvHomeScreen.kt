package space.nicart.watchbox.ui.tv

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import space.nicart.watchbox.R
import space.nicart.watchbox.core.ui.LocalLayoutMetrics
import space.nicart.watchbox.core.ui.LocalPosterScale
import space.nicart.watchbox.core.ui.adaptiveFocus
import space.nicart.watchbox.core.ui.rememberFocusInteraction
import space.nicart.watchbox.core.ui.tvFocusable
import space.nicart.watchbox.core.ui.tvInitialFocus
import space.nicart.watchbox.core.ui.wb
import space.nicart.watchbox.data.local.WatchHistoryEntry
import space.nicart.watchbox.data.local.WatchlistEntry
import space.nicart.watchbox.domain.AnimeCard
import space.nicart.watchbox.ui.browse.SourceEntry
import space.nicart.watchbox.ui.components.WbAsyncImage
import space.nicart.watchbox.ui.components.WbEmptyState
import space.nicart.watchbox.ui.components.WbProgressBar
import space.nicart.watchbox.ui.extensions.ExtensionIconSlot
import kotlin.math.roundToInt

/**
 * TV & Tablet home: full-bleed cinematic spotlight over Continue Watching, My List,
 * Ranked Popular, and paging Latest catalogue grid.
 */
@Composable
fun TvHomeScreen(
    viewModel: TvHomeViewModel,
    artworkViewModel: TvArtworkViewModel,
    onOpenAnime: (AnimeCard) -> Unit,
    onResume: (WatchHistoryEntry) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenShortReels: () -> Unit,
    onPlay: (TvPlayRequest.Ready) -> Unit = {},
    pickerOpen: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val continueWatching by viewModel.continueWatching.collectAsStateWithLifecycle()
    val myList by viewModel.myList.collectAsStateWithLifecycle()
    val focused by artworkViewModel.focused.collectAsStateWithLifecycle()
    val artwork by artworkViewModel.artwork.collectAsStateWithLifecycle()
    val lastOpened by artworkViewModel.lastOpened.collectAsStateWithLifecycle()
    val playRequest by viewModel.playRequest.collectAsStateWithLifecycle()

    LaunchedEffect(state.selected?.id) {
        artworkViewModel.onSourceChanged(state.selected?.id)
    }

    val gridState = rememberLazyGridState()

    val scrollProgress by remember {
        derivedStateOf {
            val info = gridState.layoutInfo
            val first = info.visibleItemsInfo.firstOrNull()
            when {
                first == null -> 0f
                gridState.firstVisibleItemIndex > 0 -> 1f
                else -> {
                    // Scale fade distance to the hero's actual pixel height so high-DPI tablets
                    // do not darken the hero after a tiny finger scroll.
                    val heroHeightPx = first.size.height.toFloat().coerceAtLeast(1f)
                    val startPx = heroHeightPx * HERO_FADE_START_FRACTION
                    val endPx = (heroHeightPx * HERO_FADE_END_FRACTION).coerceAtLeast(startPx + 1f)
                    val linear = ((gridState.firstVisibleItemScrollOffset - startPx) / (endPx - startPx))
                        .coerceIn(0f, 1f)
                    // Smoothstep curve: holds full artwork vibrancy at the start, then eases out cleanly.
                    linear * linear * (3f - 2f * linear)
                }
            }
        }
    }

    if (state.hasNoSources) {
        TvHomeEmpty(
            hasNoRepos = state.hasNoRepos,
            hasShortReels = state.hasShortReels,
            onOpenShortReels = onOpenShortReels,
            onOpenSettings = onOpenSettings,
            modifier = modifier,
        )
        return
    }

    val heroItems = remember(state.popular, state.latest, state.heroSeed) { state.heroItems() }

    val artworkLanguage by viewModel.artworkLanguage.collectAsStateWithLifecycle()
    LaunchedEffect(artworkLanguage) { artworkViewModel.onArtworkLanguageChanged() }

    val heroIndex by viewModel.heroIndex.collectAsStateWithLifecycle()
    LaunchedEffect(heroItems.size) { viewModel.clampHero(heroItems.size) }

    var heroFocused by remember { mutableStateOf(false) }

    val rawHero = heroItems.getOrNull(heroIndex)
    val enrichedHero = rawHero?.let { artwork[it.key] }

    var artworkGraceElapsed by remember(rawHero?.key) { mutableStateOf(false) }
    LaunchedEffect(rawHero?.key) {
        artworkGraceElapsed = false
        delay(HERO_ARTWORK_GRACE_MS)
        artworkGraceElapsed = true
    }

    val heroCard = enrichedHero ?: rawHero?.takeIf { artworkGraceElapsed }
    val heroIsResolving = state.isLoading || (rawHero != null && heroCard == null)

    var heroInteraction by remember { mutableIntStateOf(0) }

    LaunchedEffect(heroFocused) {
        if (!heroFocused) return@LaunchedEffect

        snapshotFlow { gridState.firstVisibleItemScrollOffset to gridState.firstVisibleItemIndex }
            .collect { (offset, index) ->
                if (index != 0 || offset != 0) gridState.scrollToItem(0)
            }
    }

    val heroDwell = remember { Animatable(0f) }

    LaunchedEffect(heroItems.size, playRequest, heroInteraction, pickerOpen) {
        if (heroItems.size <= 1 || pickerOpen) {
            heroDwell.snapTo(0f)
            return@LaunchedEffect
        }
        if (playRequest !is TvPlayRequest.Idle) {
            heroDwell.snapTo(0f)
            return@LaunchedEffect
        }

        while (true) {
            heroDwell.snapTo(0f)
            heroDwell.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = HERO_ROTATE_MS.toInt(),
                    easing = LinearEasing,
                ),
            )
            heroDwell.snapTo(0f)
            viewModel.advanceHero(heroItems.size)
        }
    }

    LaunchedEffect(heroItems) {
        if (heroItems.isNotEmpty()) artworkViewModel.onRowVisible("tv-hero", heroItems)
    }

    LaunchedEffect(playRequest) {
        when (val request = playRequest) {
            is TvPlayRequest.Ready -> {
                onPlay(request)
                viewModel.onPlayHandled()
            }
            is TvPlayRequest.Unavailable -> {
                onOpenAnime(request.card)
                viewModel.onPlayHandled()
            }
            else -> Unit
        }
    }

    val backdrop = focused ?: heroCard

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.wb.colors.background),
    ) {
        val viewportHeight = maxHeight

        // Unmount the full-bleed backdrop once scrolled completely past the hero so
        // no ghosted artwork bleeds through or overdraws behind the lower catalogue grid.
        if (scrollProgress < 1f) {
            TvBackdrop(card = backdrop, fade = scrollProgress)
        }

        TvHomeRows(
            state = state,
            continueWatching = continueWatching,
            myList = myList,
            artwork = artwork,
            gridState = gridState,
            onFocus = artworkViewModel::onFocus,
            onPrefetch = artworkViewModel::onRowVisible,
            onOpenAnime = { row, card ->
                artworkViewModel.onOpen(row, card)
                onOpenAnime(card)
            },
            onResume = onResume,
            onRemove = { viewModel.removeFromHistory(it.key) },
            onLoadMore = viewModel::loadMoreLatest,
            openedKey = lastOpened,
            onFocusRestored = artworkViewModel::onFocusRestored,
            heroHeight = viewportHeight,
            hero = {
                TvHeroPage(
                    selectedSource = state.selected,
                    card = heroCard,
                    isPlayResolving = (playRequest as? TvPlayRequest.Resolving)
                        ?.cardKey == heroCard?.key,
                    onPlay = { heroCard?.let(viewModel::play) },
                    onDetails = {
                        heroCard?.let {
                            artworkViewModel.onOpen(ROW_HERO, it)
                            onOpenAnime(it)
                        }
                    },
                    isOpened = heroCard != null &&
                        lastOpened == artworkViewModel.openedKey(ROW_HERO, heroCard),
                    onFocusRestored = artworkViewModel::onFocusRestored,
                    heroCount = heroItems.size,
                    heroIndex = heroIndex,
                    heroProgress = { heroDwell.value },
                    onFocusChanged = { heroFocused = it },
                    onInteraction = { heroInteraction++ },
                    isLoading = heroIsResolving,
                    onRetry = { state.selected?.let(viewModel::select) },
                )
            },
        )
    }
}

@Composable
private fun TvHomeEmpty(
    hasNoRepos: Boolean,
    hasShortReels: Boolean,
    onOpenShortReels: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(start = TV_CONTENT_START, end = 48.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (hasShortReels) {
            WbEmptyState(
                title = stringResource(R.string.home_short_reels_title),
                body = stringResource(R.string.home_short_reels_body),
                actionLabel = stringResource(R.string.nav_short_reels),
                onAction = onOpenShortReels,
            )
        } else if (hasNoRepos) {
            WbEmptyState(
                title = stringResource(R.string.empty_no_repos_title),
                body = stringResource(R.string.empty_no_repos_body),
                actionLabel = stringResource(R.string.action_add_repository),
                onAction = onOpenSettings,
            )
        } else {
            WbEmptyState(
                title = stringResource(R.string.empty_no_sources_title),
                body = stringResource(R.string.empty_no_sources_body),
                actionLabel = stringResource(R.string.action_browse_extensions),
                onAction = onOpenSettings,
            )
        }
    }
}

@Composable
private fun TvBackdrop(card: AnimeCard?, fade: Float) {
    val tokens = MaterialTheme.wb

    Box(modifier = Modifier.fillMaxSize()) {
        Crossfade(
            targetState = card?.fullBleedImage,
            animationSpec = tween(durationMillis = BACKDROP_FADE_MS),
            label = "tv-hero-backdrop",
        ) { url ->
            WbAsyncImage(
                url = url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // Left scrim protects title stack; top & bottom vignettes frame the artwork cinematically.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0f to tokens.colors.background.copy(alpha = 0.94f),
                        0.48f to tokens.colors.background.copy(alpha = 0.50f),
                        1f to Color.Transparent,
                    ),
                ),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to tokens.colors.background.copy(alpha = 0.50f),
                        0.28f to Color.Transparent,
                        0.68f to tokens.colors.background.copy(alpha = 0.72f),
                        1f to tokens.colors.background,
                    ),
                ),
        )

        if (fade > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(tokens.colors.background.copy(alpha = fade.coerceIn(0f, 1f))),
            )
        }
    }
}

@Composable
private fun TvHeroPage(
    selectedSource: SourceEntry?,
    card: AnimeCard?,
    isPlayResolving: Boolean,
    onPlay: () -> Unit,
    onDetails: () -> Unit,
    isOpened: Boolean,
    onFocusRestored: () -> Unit,
    heroCount: Int,
    heroIndex: Int,
    heroProgress: () -> Float,
    onFocusChanged: (Boolean) -> Unit,
    onInteraction: () -> Unit,
    isLoading: Boolean,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (card == null) {
        TvHeroPlaceholder(
            isLoading = isLoading,
            onRetry = onRetry,
            onFocusChanged = onFocusChanged,
            modifier = modifier,
        )
        return
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onFocusChanged { onFocusChanged(it.hasFocus) },
    ) {
        // Top status-bar-safe context strip showing the active source icon and name.
        TvHeroTopBar(
            source = selectedSource,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(top = 18.dp),
        )

        Crossfade(
            targetState = card,
            animationSpec = tween(durationMillis = BACKDROP_FADE_MS),
            label = "tv-hero-title",
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(bottom = HERO_TITLE_BOTTOM, end = 48.dp),
        ) { shown ->
            TvHeroTitle(card = shown)
        }

        TvHeroActions(
            isPlayResolving = isPlayResolving,
            onPlay = onPlay,
            onDetails = onDetails,
            isOpened = isOpened,
            onFocusRestored = onFocusRestored,
            onInteraction = onInteraction,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(bottom = HERO_ACTIONS_BOTTOM),
        )

        TvHeroDots(
            count = heroCount,
            current = heroIndex,
            progress = heroProgress,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(bottom = HERO_DOTS_BOTTOM),
        )
    }
}

@Composable
private fun TvHeroTopBar(
    source: SourceEntry?,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.wb
    val chipShape = RoundedCornerShape(10.dp)

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start,
    ) {
        if (source != null) {
            Row(
                modifier = Modifier
                    .clip(chipShape)
                    .background(Color.Black.copy(alpha = 0.56f))
                    .border(1.dp, Color.White.copy(alpha = 0.16f), chipShape)
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(tokens.colors.surfaceElevated),
                    contentAlignment = Alignment.Center,
                ) {
                    ExtensionIconSlot(
                        drawable = source.icon,
                        iconUrl = null,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Text(
                    text = source.name,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = tokens.colors.textPrimary,
                    maxLines = 1,
                )
                if (source.lang.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(tokens.colors.accent.copy(alpha = 0.18f))
                            .border(
                                1.dp,
                                tokens.colors.accent.copy(alpha = 0.36f),
                                RoundedCornerShape(5.dp),
                            )
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = source.lang.uppercase(),
                            fontSize = 10.sp,
                            lineHeight = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = tokens.colors.accent,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TvHeroPlaceholder(
    isLoading: Boolean,
    onRetry: () -> Unit,
    onFocusChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.wb
    val retryInteraction = rememberFocusInteraction()

    Box(
        modifier = modifier
            .fillMaxSize()
            .onFocusChanged { onFocusChanged(it.hasFocus) },
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxWidth(0.55f),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            if (isLoading) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    CircularProgressIndicator(
                        color = tokens.colors.accent,
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(28.dp),
                    )
                    Text(
                        text = stringResource(R.string.tv_hero_loading),
                        style = MaterialTheme.typography.titleMedium,
                        color = tokens.colors.textMuted,
                    )
                }
                return@Column
            }

            Text(
                text = stringResource(R.string.tv_hero_empty_title),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = tokens.colors.textPrimary,
            )
            Text(
                text = stringResource(R.string.tv_hero_empty_body),
                style = MaterialTheme.typography.titleMedium,
                color = tokens.colors.textMuted,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )

            Row(
                modifier = Modifier
                    .height(HERO_BUTTON_HEIGHT)
                    .adaptiveFocus(
                        retryInteraction,
                        HERO_BUTTON_SHAPE,
                        borderColor = Color.White,
                    )
                    .clip(HERO_BUTTON_SHAPE)
                    .background(tokens.colors.accent)
                    .tvInitialFocus()
                    .clickable(
                        interactionSource = retryInteraction,
                        indication = null,
                        onClick = onRetry,
                    )
                    .padding(horizontal = 26.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.action_retry),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = tokens.colors.onAccent,
                )
            }
        }
    }
}

@Composable
private fun TvHeroTitle(card: AnimeCard, modifier: Modifier = Modifier) {
    val tokens = MaterialTheme.wb

    Column(modifier = modifier.fillMaxWidth(0.54f)) {
        if (card.logoUrl != null) {
            WbAsyncImage(
                url = card.logoUrl,
                contentDescription = card.title,
                contentScale = ContentScale.Fit,
                alignment = Alignment.CenterStart,
                transparentPlaceholder = true,
                modifier = Modifier
                    .fillMaxWidth(0.88f)
                    .height(HERO_LOGO_HEIGHT),
            )
        } else {
            Text(
                text = card.title,
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Black,
                letterSpacing = (-0.5).sp,
                color = tokens.colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(Modifier.height(12.dp))

        TvHeroFacts(card = card)

        if (card.genres.isNotEmpty()) {
            Spacer(Modifier.height(9.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                val genreShape = RoundedCornerShape(7.dp)
                card.genres.take(MAX_TV_HERO_GENRES).forEach { genre ->
                    Box(
                        modifier = Modifier
                            .clip(genreShape)
                            .background(Color.White.copy(alpha = 0.10f))
                            .border(1.dp, Color.White.copy(alpha = 0.14f), genreShape)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = genre,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                            color = tokens.colors.textPrimary.copy(alpha = 0.88f),
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        if (card.overview.isNotBlank()) {
            Spacer(Modifier.height(12.dp))
            Text(
                text = card.overview,
                style = MaterialTheme.typography.titleMedium,
                color = tokens.colors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Soft-rounded score / year / type tags for the TV spotlight. */
@Composable
private fun TvHeroFacts(card: AnimeCard) {
    val tokens = MaterialTheme.wb

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        card.ratingPercent?.let { percent ->
            TvHeroTag(
                label = "$percent%",
                icon = Icons.Rounded.Star,
                tint = tokens.colors.warning,
                borderColor = tokens.colors.warning.copy(alpha = 0.38f),
                backgroundColor = tokens.colors.warning.copy(alpha = 0.15f),
            )
        }

        card.year?.takeIf { it.isNotBlank() }?.let { year ->
            TvHeroTag(label = year, icon = Icons.Rounded.CalendarMonth)
        }

        TvHeroTag(
            label = if (card.isMovie) {
                stringResource(R.string.hero_type_movie)
            } else {
                stringResource(R.string.hero_type_series)
            },
            icon = Icons.Rounded.Tv,
        )
    }
}

@Composable
private fun TvHeroTag(
    label: String,
    icon: ImageVector,
    tint: Color? = null,
    borderColor: Color = Color.White.copy(alpha = 0.16f),
    backgroundColor: Color = Color.Black.copy(alpha = 0.48f),
) {
    val tokens = MaterialTheme.wb
    val tagShape = RoundedCornerShape(8.dp)

    Row(
        modifier = Modifier
            .clip(tagShape)
            .background(backgroundColor)
            .border(1.dp, borderColor, tagShape)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint ?: tokens.colors.textPrimary.copy(alpha = 0.9f),
            modifier = Modifier.size(15.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = tint ?: tokens.colors.textPrimary.copy(alpha = 0.92f),
            maxLines = 1,
        )
    }
}

@Composable
private fun TvHeroActions(
    isPlayResolving: Boolean,
    onPlay: () -> Unit,
    onDetails: () -> Unit,
    isOpened: Boolean,
    onFocusRestored: () -> Unit,
    onInteraction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.wb
    val playInteraction = rememberFocusInteraction()
    val detailsInteraction = rememberFocusInteraction()

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .height(HERO_BUTTON_HEIGHT)
                .onFocusChanged { if (it.isFocused) onInteraction() }
                .adaptiveFocus(detailsInteraction, HERO_BUTTON_SHAPE)
                .clip(HERO_BUTTON_SHAPE)
                .background(Color.Black.copy(alpha = 0.50f))
                .border(1.dp, Color.White.copy(alpha = 0.26f), HERO_BUTTON_SHAPE)
                .clickable(
                    interactionSource = detailsInteraction,
                    indication = null,
                    onClick = onDetails,
                )
                .padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Info,
                contentDescription = null,
                tint = tokens.colors.textPrimary,
                modifier = Modifier.size(HERO_BUTTON_ICON),
            )
            Text(
                text = stringResource(R.string.tv_hero_details),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = tokens.colors.textPrimary,
            )
        }

        Row(
            modifier = Modifier
                .height(HERO_BUTTON_HEIGHT)
                .onFocusChanged { if (it.isFocused) onInteraction() }
                .adaptiveFocus(
                    playInteraction,
                    HERO_BUTTON_SHAPE,
                    borderColor = Color.White,
                )
                .clip(HERO_BUTTON_SHAPE)
                .background(tokens.colors.accent)
                .restoreFocusIfOpened(isOpened, onFocusRestored)
                .clickable(
                    interactionSource = playInteraction,
                    indication = null,
                    onClick = onPlay,
                )
                .padding(horizontal = 26.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (isPlayResolving) {
                CircularProgressIndicator(
                    color = tokens.colors.onAccent,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(HERO_BUTTON_ICON),
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = tokens.colors.onAccent,
                    modifier = Modifier.size(HERO_BUTTON_ICON + 2.dp),
                )
            }
            Text(
                text = stringResource(R.string.action_play),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = tokens.colors.onAccent,
            )
        }
    }
}

/** Segmented soft-rounded progress bars for the TV spotlight carousel. */
@Composable
private fun TvHeroDots(
    count: Int,
    current: Int,
    progress: () -> Float,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.wb
    if (count <= 1) return

    val fillColor = tokens.colors.accent
    val trackBase = tokens.colors.textPrimary
    val barShape = RoundedCornerShape(3.dp)

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(count) { index ->
            val isCurrent = index == current

            val width by animateDpAsState(
                targetValue = if (isCurrent) HERO_DOT_BAR_ACTIVE else HERO_DOT_BAR,
                animationSpec = tween(durationMillis = 220),
                label = "tv-hero-dot-width",
            )

            Box(
                modifier = Modifier
                    .height(HERO_DOT_HEIGHT)
                    .width(width)
                    .clip(barShape)
                    .background(
                        trackBase.copy(
                            alpha = if (isCurrent) HERO_DOT_TRACK_ALPHA else HERO_DOT_ALPHA,
                        ),
                    )
                    .drawWithContent {
                        drawContent()
                        if (!isCurrent) return@drawWithContent
                        drawRect(
                            color = fillColor,
                            size = size.copy(
                                width = size.width * progress().coerceIn(0f, 1f),
                            ),
                        )
                    },
            )
        }
    }
}

@Composable
private fun TvHomeRows(
    state: TvHomeState,
    continueWatching: List<WatchHistoryEntry>,
    myList: List<WatchlistEntry>,
    artwork: Map<String, AnimeCard>,
    gridState: LazyGridState,
    onFocus: (AnimeCard) -> Unit,
    onPrefetch: (String, List<AnimeCard>) -> Unit,
    onOpenAnime: (String, AnimeCard) -> Unit,
    onResume: (WatchHistoryEntry) -> Unit,
    onRemove: (WatchHistoryEntry) -> Unit,
    onLoadMore: () -> Unit,
    openedKey: String?,
    onFocusRestored: () -> Unit,
    heroHeight: Dp,
    hero: @Composable () -> Unit,
) {
    val tokens = MaterialTheme.wb

    val shouldAppend by remember {
        derivedStateOf {
            val last = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            val total = gridState.layoutInfo.totalItemsCount
            total > 0 && last >= total - LATEST_COLUMNS * 2
        }
    }
    LaunchedEffect(shouldAppend) {
        if (shouldAppend) onLoadMore()
    }

    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Fixed(LATEST_COLUMNS),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = TV_CONTENT_START,
            end = 48.dp,
            bottom = 48.dp,
        ),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        item(key = "hero", span = { GridItemSpan(maxLineSpan) }) {
            Box(modifier = Modifier.height(heroHeight)) { hero() }
        }

        if (continueWatching.isNotEmpty()) {
            item(key = "continue-row", span = { GridItemSpan(maxLineSpan) }) {
                LaunchedEffect(continueWatching.size) {
                    onPrefetch(
                        "tv-continue-${continueWatching.size}",
                        continueWatching.map { it.toCard() },
                    )
                }

                TvContinueRow(
                    entries = continueWatching,
                    artwork = artwork,
                    onResume = onResume,
                    onRemove = onRemove,
                )
            }
        }

        if (state.popular.isNotEmpty()) {
            item(key = "popular-row", span = { GridItemSpan(maxLineSpan) }) {
                LaunchedEffect(state.selected?.id) {
                    onPrefetch("tv-popular-${state.selected?.id}", state.popular)
                }

                TvPortraitRow(
                    title = stringResource(R.string.tv_row_popular),
                    items = state.popular,
                    artwork = artwork,
                    onFocus = onFocus,
                    onClick = { onOpenAnime(ROW_POPULAR, it) },
                    rowKey = ROW_POPULAR,
                    openedKey = openedKey,
                    onFocusRestored = onFocusRestored,
                    showRank = true,
                )
            }
        }

        if (myList.isNotEmpty()) {
            item(key = "mylist-row", span = { GridItemSpan(maxLineSpan) }) {
                val myListCards = remember(myList) { myList.map { it.toCard() } }
                LaunchedEffect(myList.size) {
                    onPrefetch("tv-mylist-${myList.size}", myListCards)
                }

                TvPortraitRow(
                    title = stringResource(R.string.section_my_list),
                    items = myListCards,
                    artwork = artwork,
                    onFocus = onFocus,
                    onClick = { onOpenAnime(ROW_MY_LIST, it) },
                    rowKey = ROW_MY_LIST,
                    openedKey = openedKey,
                    onFocusRestored = onFocusRestored,
                )
            }
        }

        if (state.latest.isNotEmpty()) {
            item(key = "latest-label", span = { GridItemSpan(maxLineSpan) }) {
                LaunchedEffect(state.latest.size) {
                    onPrefetch("tv-latest-${state.latest.size}", state.latest)
                }

                TvSectionHeader(
                    title = stringResource(R.string.tv_row_latest),
                    badge = "${state.latest.size}",
                    source = state.selected,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }

            items(items = state.latest, key = { it.key }) { card ->
                TvGridPortraitCard(
                    card = artwork[card.key] ?: card,
                    onClick = { onOpenAnime(ROW_LATEST, card) },
                    isOpened = openedKey == "$ROW_LATEST::${card.key}",
                    onFocusRestored = onFocusRestored,
                )
            }
        }

        if (state.isAppending) {
            item(key = "appending", span = { GridItemSpan(maxLineSpan) }) {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        color = tokens.colors.accent,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(26.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun TvSectionHeader(
    title: String,
    badge: String? = null,
    source: SourceEntry? = null,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.wb
    val tagShape = RoundedCornerShape(6.dp)

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .width(3.5.dp)
                .height(20.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(tokens.colors.accent),
        )

        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.2).sp,
            color = tokens.colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        badge?.takeIf { it.isNotBlank() }?.let { countText ->
            Box(
                modifier = Modifier
                    .clip(tagShape)
                    .background(tokens.colors.surfaceCard)
                    .border(1.dp, tokens.colors.borderSubtle, tagShape)
                    .padding(horizontal = 7.dp, vertical = 2.dp),
            ) {
                Text(
                    text = countText,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.colors.textMuted,
                )
            }
        }

        if (source != null) {
            Spacer(Modifier.weight(1f))
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(tokens.colors.surfaceCard)
                    .border(1.dp, tokens.colors.borderSubtle, RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ExtensionIconSlot(
                    drawable = source.icon,
                    iconUrl = null,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = source.name,
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.colors.textSecondary,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun Modifier.restoreFocusIfOpened(
    isOpened: Boolean,
    onRestored: () -> Unit,
): Modifier {
    if (!LocalLayoutMetrics.current.isFocusDriven || !isOpened) return this

    val requester = remember { FocusRequester() }
    var hasFocus by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        repeat(RESTORE_FOCUS_ATTEMPTS) {
            withFrameNanos { }
            runCatching { requester.requestFocus() }
            if (hasFocus) {
                onRestored()
                return@LaunchedEffect
            }
            delay(RESTORE_FOCUS_RETRY_MS)
        }
        onRestored()
    }

    return this
        .focusRequester(requester)
        .onFocusChanged { hasFocus = it.isFocused }
}

@Composable
private fun TvGridPortraitCard(
    card: AnimeCard,
    onClick: () -> Unit,
    isOpened: Boolean = false,
    onFocusRestored: () -> Unit = {},
) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()
    val cardShape = RoundedCornerShape(12.dp)

    Column(
        modifier = Modifier.padding(start = 0.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(POSTER_ASPECT)
                // Before clip: clipping first would cut the scaled edge and the outline.
                .tvFocusable(interaction, cardShape)
                .clip(cardShape)
                .background(tokens.colors.surfaceCard)
                .border(1.dp, tokens.colors.borderSubtle.copy(alpha = 0.72f), cardShape)
                .restoreFocusIfOpened(isOpened, onFocusRestored)
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    onClick = onClick,
                ),
        ) {
            WbAsyncImage(
                url = card.tmdbPosterUrl ?: card.posterUrl,
                contentDescription = card.title,
                contentScale = ContentScale.Crop,
                fallbackLabel = card.title,
                modifier = Modifier.fillMaxSize(),
            )

            card.ratingPercent?.let { percent ->
                TvPosterRatingBadge(
                    percent = percent,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp),
                )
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

/** A row of bordered portrait posters with optional Top-N ranking badges. */
@Composable
fun TvPortraitRow(
    title: String,
    items: List<AnimeCard>,
    onClick: (AnimeCard) -> Unit,
    artwork: Map<String, AnimeCard> = emptyMap(),
    onFocus: (AnimeCard) -> Unit = {},
    rowKey: String = "",
    openedKey: String? = null,
    onFocusRestored: () -> Unit = {},
    showRank: Boolean = false,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        TvSectionHeader(
            title = title,
            badge = "${items.size}",
        )

        LazyRow(
            modifier = Modifier.focusBleed(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(
                horizontal = FOCUS_BLEED,
                vertical = FOCUS_BLEED,
            ),
        ) {
            itemsIndexed(items = items, key = { _, item -> item.key }) { index, card ->
                TvPortraitCard(
                    card = artwork[card.key] ?: card,
                    rank = if (showRank && index < 10) index + 1 else null,
                    onFocus = { onFocus(card) },
                    onClick = { onClick(card) },
                    isOpened = openedKey == "$rowKey::${card.key}",
                    onFocusRestored = onFocusRestored,
                )
            }
        }
    }
}

@Composable
private fun TvPortraitCard(
    card: AnimeCard,
    onFocus: () -> Unit,
    onClick: () -> Unit,
    rank: Int? = null,
    isOpened: Boolean = false,
    onFocusRestored: () -> Unit = {},
) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()
    val width = POSTER_WIDTH * LocalPosterScale.current
    val cardShape = RoundedCornerShape(12.dp)

    Column(
        modifier = Modifier.width(width),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(POSTER_ASPECT)
                // Before clip: clipping first would cut the scaled edge and the outline.
                .tvFocusable(interaction, cardShape)
                .clip(cardShape)
                .background(tokens.colors.surfaceCard)
                .border(1.dp, tokens.colors.borderSubtle.copy(alpha = 0.72f), cardShape)
                .restoreFocusIfOpened(isOpened, onFocusRestored)
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    onClick = onClick,
                ),
        ) {
            WbAsyncImage(
                url = card.tmdbPosterUrl ?: card.posterUrl,
                contentDescription = card.title,
                contentScale = ContentScale.Crop,
                fallbackLabel = card.title,
                modifier = Modifier.fillMaxSize(),
            )

            card.ratingPercent?.let { percent ->
                TvPosterRatingBadge(
                    percent = percent,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp),
                )
            }

            if (rank != null) {
                val topThree = rank <= 3
                val rankShape = RoundedCornerShape(6.dp)
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .clip(rankShape)
                        .background(
                            if (topThree) tokens.colors.accent else Color.Black.copy(alpha = 0.74f),
                        )
                        .border(
                            1.dp,
                            if (topThree) Color.White.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.16f),
                            rankShape,
                        )
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = "#$rank",
                        fontSize = 10.sp,
                        lineHeight = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (topThree) tokens.colors.onAccent else Color.White,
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

    TvFocusReporter(interaction = interaction, onFocused = onFocus)
}

@Composable
private fun TvPosterRatingBadge(
    percent: Int,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.wb
    val shape = RoundedCornerShape(6.dp)
    Row(
        modifier = modifier
            .clip(shape)
            .background(Color.Black.copy(alpha = 0.74f))
            .border(1.dp, Color.White.copy(alpha = 0.14f), shape)
            .padding(horizontal = 5.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.Star,
            contentDescription = null,
            tint = tokens.colors.warning,
            modifier = Modifier.size(11.dp),
        )
        Text(
            text = "$percent%",
            fontSize = 10.sp,
            lineHeight = 12.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
        )
    }
}

@Composable
private fun TvFocusReporter(
    interaction: MutableInteractionSource,
    onFocused: () -> Unit,
) {
    val isFocused by interaction.collectIsFocusedAsState()

    LaunchedEffect(isFocused) {
        if (isFocused) onFocused()
    }
}

@Composable
private fun TvContinueRow(
    entries: List<WatchHistoryEntry>,
    artwork: Map<String, AnimeCard>,
    onResume: (WatchHistoryEntry) -> Unit,
    onRemove: (WatchHistoryEntry) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        TvSectionHeader(
            title = stringResource(R.string.section_continue_watching),
            badge = "${entries.size}",
        )

        LazyRow(
            modifier = Modifier.focusBleed(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(
                horizontal = FOCUS_BLEED,
                vertical = FOCUS_BLEED,
            ),
        ) {
            items(items = entries, key = { it.key }) { entry ->
                TvContinueCard(
                    entry = entry,
                    artwork = artwork[entry.key],
                    onClick = { onResume(entry) },
                    onLongClick = { onRemove(entry) },
                )
            }
        }
    }
}

@Composable
private fun TvContinueCard(
    entry: WatchHistoryEntry,
    artwork: AnimeCard?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()
    val width = CONTINUE_CARD_WIDTH * LocalPosterScale.current
    val cardShape = RoundedCornerShape(12.dp)
    val badgeShape = RoundedCornerShape(6.dp)
    val percent = (entry.progress * 100f).roundToInt().coerceIn(1, 99)

    Column(
        modifier = Modifier.width(width),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(CONTINUE_CARD_ASPECT)
                // Before clip: clipping first would cut the scaled edge and the outline.
                .tvFocusable(interaction, cardShape)
                .clip(cardShape)
                .background(tokens.colors.surfaceCard)
                .border(1.dp, tokens.colors.borderSubtle, cardShape)
                .combinedClickable(
                    interactionSource = interaction,
                    indication = null,
                    onClick = onClick,
                    onLongClick = onLongClick,
                ),
        ) {
            WbAsyncImage(
                url = artwork?.cardBackdropUrl ?: artwork?.backdropUrl ?: entry.posterUrl,
                contentDescription = entry.title,
                contentScale = ContentScale.Crop,
                fallbackLabel = entry.title,
                modifier = Modifier.fillMaxSize(),
            )

            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .fillMaxHeight(0.56f)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.88f)),
                        ),
                    ),
            )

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
                )
            }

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
                        color = Color.White.copy(alpha = 0.84f),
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

private fun WatchHistoryEntry.toCard(): AnimeCard = AnimeCard(
    sourceId = sourceId,
    url = animeUrl,
    title = title,
    posterUrl = posterUrl,
    sourceName = sourceName,
)

private fun WatchlistEntry.toCard(): AnimeCard = AnimeCard(
    sourceId = sourceId,
    url = animeUrl,
    title = title,
    posterUrl = posterUrl,
    sourceName = sourceName,
)

private val FOCUS_BLEED = 12.dp
private val CONTINUE_CARD_WIDTH = 240.dp
private const val CONTINUE_CARD_ASPECT = 1.777f
private val POSTER_WIDTH = 150.dp
private const val POSTER_ASPECT = 0.667f
private val HERO_LOGO_HEIGHT = 96.dp

private fun Modifier.focusBleed(): Modifier = layout { measurable, constraints ->
    val bleed = FOCUS_BLEED.roundToPx() * 2
    val placeable = measurable.measure(
        constraints.copy(maxWidth = constraints.maxWidth + bleed),
    )
    layout(constraints.maxWidth, placeable.height) {
        placeable.place(-FOCUS_BLEED.roundToPx(), 0)
    }
}

private const val LATEST_COLUMNS = 6
private const val HERO_FADE_START_FRACTION = 0.14f
private const val HERO_FADE_END_FRACTION = 0.92f
private const val RESTORE_FOCUS_ATTEMPTS = 20
private const val RESTORE_FOCUS_RETRY_MS = 40L

private const val ROW_POPULAR = "popular"
private const val ROW_MY_LIST = "mylist"
private const val ROW_LATEST = "latest"
private const val ROW_HERO = "hero"

private const val HERO_ROTATE_MS = 9_000L
private const val HERO_ARTWORK_GRACE_MS = 900L

private val HERO_BUTTON_HEIGHT = 48.dp
private val HERO_BUTTON_ICON = 20.dp
private val HERO_BUTTON_SHAPE = RoundedCornerShape(12.dp)

private const val MAX_TV_HERO_GENRES = 3

private val HERO_ACTIONS_BOTTOM = 68.dp
private val HERO_DOT_HEIGHT = 5.dp
private val HERO_DOT_BAR = 12.dp
private val HERO_DOT_BAR_ACTIVE = 42.dp
private const val HERO_DOT_ALPHA = 0.35f
private const val HERO_DOT_TRACK_ALPHA = 0.26f

private val HERO_DOTS_BOTTOM = HERO_ACTIONS_BOTTOM + (HERO_BUTTON_HEIGHT / 2) - (HERO_DOT_HEIGHT / 2)
private val HERO_TITLE_BOTTOM = HERO_DOTS_BOTTOM + HERO_DOT_HEIGHT + 22.dp
private const val BACKDROP_FADE_MS = 450
