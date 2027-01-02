package space.nicart.watchbox.ui.browse

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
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
import space.nicart.watchbox.core.ui.LocalReduceMotion
import space.nicart.watchbox.core.ui.WbTokens
import space.nicart.watchbox.core.ui.adaptiveFocus
import space.nicart.watchbox.core.ui.adaptiveTextFocus
import space.nicart.watchbox.core.ui.cinemaPressScale
import space.nicart.watchbox.core.ui.rememberFocusInteraction
import space.nicart.watchbox.core.ui.tvInitialFocus
import space.nicart.watchbox.core.ui.wb
import space.nicart.watchbox.core.ui.wbType
import space.nicart.watchbox.data.local.WatchHistoryEntry
import space.nicart.watchbox.data.local.WatchlistEntry
import space.nicart.watchbox.domain.AnimeCard
import space.nicart.watchbox.ui.components.NavOverlayPadding
import space.nicart.watchbox.ui.components.PosterMetrics
import space.nicart.watchbox.ui.components.WbAsyncImage
import space.nicart.watchbox.ui.components.WbContinueCard
import space.nicart.watchbox.ui.components.WbEmptyState
import space.nicart.watchbox.ui.components.WbPosterCard
import space.nicart.watchbox.ui.components.sectionHorizontalPadding
import space.nicart.watchbox.ui.home.HomeHeroSection
import space.nicart.watchbox.ui.home.remainingHeroDwellMs
import space.nicart.watchbox.ui.home.rememberHeroCarouselState

/**
 * Shorts Explore screen featuring the same full-bleed edge-to-edge [HomeHeroSection] spotlight
 * carousel as the Homepage, followed by Continue Watching, My List, quick Short Drama source
 * pills, and per-source vertical poster shelves.
 */
@Composable
fun ShortsExploreScreen(
    viewModel: ShortsExploreViewModel,
    onOpenAnime: (AnimeCard) -> Unit,
    onPlayAnime: (AnimeCard) -> Unit,
    onResume: (WatchHistoryEntry) -> Unit,
    onOpenSaved: (WatchlistEntry) -> Unit,
    onOpenSource: (sourceId: Long, sourceName: String) -> Unit,
    onOpenExtensions: () -> Unit,
    modifier: Modifier = Modifier,
    /** Set false when embedded inside TmdbExploreScreen, which floats the Explore + switch header over the hero. */
    showHeader: Boolean = false,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val personal by viewModel.personal.collectAsStateWithLifecycle()
    val installedSources by viewModel.installedShortSources.collectAsStateWithLifecycle()
    val tokens = MaterialTheme.wb
    val posterScale = LocalPosterScale.current

    val metrics = LocalLayoutMetrics.current
    val reduceMotion = LocalReduceMotion.current

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val horizontalPadding = sectionHorizontalPadding(maxWidth)
        val viewportHeight = maxHeight
        val useTvPortraitHero = metrics.isTv || maxWidth >= 840.dp
        val posterWidth = PosterMetrics.Width * posterScale
        val heroPicks = remember(state.picks) { state.picks.take(6) }
        val listState = rememberLazyListState()
        val isHeroVisible by remember {
            derivedStateOf { listState.firstVisibleItemIndex == 0 }
        }
        val heroCarouselState = rememberHeroCarouselState(
            itemCount = heroPicks.size,
            isVisible = isHeroVisible && !useTvPortraitHero,
        )

        var tvHeroIndex by rememberSaveable { mutableIntStateOf(0) }
        val tvHeroDwell = remember { Animatable(0f) }
        var trackedTvHeroIndex by remember { mutableIntStateOf(tvHeroIndex) }
        var tvHeroInteraction by remember { mutableIntStateOf(0) }

        val heroCount = heroPicks.size
        val safeTvHeroIndex = if (heroCount > 0) tvHeroIndex.coerceIn(0, heroCount - 1) else 0
        LaunchedEffect(heroCount) {
            if (heroCount > 0 && tvHeroIndex >= heroCount) {
                tvHeroIndex = 0
                trackedTvHeroIndex = 0
                tvHeroDwell.snapTo(0f)
            }
        }
        LaunchedEffect(useTvPortraitHero, heroCount, isHeroVisible, tvHeroInteraction, reduceMotion) {
            if (!useTvPortraitHero || heroCount <= 1) {
                tvHeroDwell.snapTo(0f)
                return@LaunchedEffect
            }
            if (tvHeroIndex != trackedTvHeroIndex) {
                trackedTvHeroIndex = tvHeroIndex
                tvHeroDwell.snapTo(0f)
            }
            if (!isHeroVisible) return@LaunchedEffect

            while (true) {
                val remainingMs = remainingHeroDwellMs(tvHeroDwell.value, totalMs = SHORTS_TV_HERO_ROTATE_MS)
                if (reduceMotion) {
                    delay(remainingMs)
                } else {
                    tvHeroDwell.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(
                            durationMillis = remainingMs.toInt(),
                            easing = LinearEasing,
                        ),
                    )
                }
                val next = (tvHeroIndex + 1) % heroCount
                trackedTvHeroIndex = next
                tvHeroDwell.snapTo(0f)
                tvHeroIndex = next
            }
        }

        when {
            state.hasNoSources -> {
                WbEmptyState(
                    title = stringResource(R.string.shorts_empty_title),
                    body = stringResource(R.string.shorts_empty_body),
                    actionLabel = stringResource(R.string.title_extensions),
                    onAction = onOpenExtensions,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = horizontalPadding),
                )
            }

            state.isLoading && state.rows.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        color = tokens.colors.accent,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(30.dp),
                    )
                }
            }

            state.rows.isEmpty() && state.errorMessage != null -> {
                WbEmptyState(
                    title = stringResource(R.string.error_generic),
                    body = state.errorMessage!!,
                    actionLabel = stringResource(R.string.action_retry),
                    onAction = viewModel::load,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = horizontalPadding),
                )
            }

            else -> {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 28.dp + NavOverlayPadding),
                    verticalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    // 1. Portrait-native showcase hero on TV/tablet; full-bleed carousel on phone
                    if (heroPicks.isNotEmpty()) {
                        item(key = "shorts-home-hero") {
                            if (useTvPortraitHero) {
                                ShortsTvPortraitHero(
                                    items = heroPicks,
                                    currentIndex = safeTvHeroIndex,
                                    progress = { tvHeroDwell.value },
                                    heroHeight = (viewportHeight * 0.76f).coerceIn(440.dp, 620.dp),
                                    startPadding = horizontalPadding,
                                    endPadding = 48.dp,
                                    onSelectIndex = { idx ->
                                        tvHeroIndex = idx
                                        tvHeroInteraction++
                                    },
                                    onPlay = { card ->
                                        val resume = personal.resumeEpisodeByKey[card.key]
                                        if (resume != null) onResume(resume) else onPlayAnime(card)
                                    },
                                    onMoreInfo = onOpenAnime,
                                    onInteraction = { tvHeroInteraction++ },
                                )
                            } else {
                                HomeHeroSection(
                                    items = heroPicks,
                                    onOpen = { card ->
                                        val resume = personal.resumeEpisodeByKey[card.key]
                                        if (resume != null) onResume(resume) else onPlayAnime(card)
                                    },
                                    onMoreInfo = onOpenAnime,
                                    viewportHeight = viewportHeight,
                                    carouselState = heroCarouselState,
                                )
                            }
                        }
                    }

                    // 2. Continue Watching (Short Reels)
                    if (personal.continueWatching.isNotEmpty()) {
                        item(key = "shorts-continue") {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                ShortsSectionHeader(
                                    title = stringResource(R.string.section_continue_watching),
                                    subtitle = stringResource(R.string.tmdb_home_continue_sub),
                                    horizontalPadding = horizontalPadding,
                                )
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = horizontalPadding),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    items(personal.continueWatching, key = { it.key }) { entry ->
                                        WbContinueCard(
                                            entry = entry,
                                            onClick = { onResume(entry) },
                                            onLongClick = { viewModel.removeFromHistory(entry.key) },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 3. My List (Short Reels)
                    if (personal.myList.isNotEmpty()) {
                        item(key = "shorts-my-list") {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                ShortsSectionHeader(
                                    title = stringResource(R.string.section_my_list),
                                    subtitle = stringResource(R.string.tmdb_home_my_list_sub),
                                    horizontalPadding = horizontalPadding,
                                )
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = horizontalPadding),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    items(personal.myList, key = { it.key }) { entry ->
                                        WbPosterCard(
                                            card = AnimeCard(
                                                sourceId = entry.sourceId,
                                                url = entry.animeUrl,
                                                title = entry.title,
                                                posterUrl = entry.posterUrl,
                                                sourceName = entry.sourceName,
                                            ),
                                            subtitle = entry.sourceName,
                                            width = posterWidth,
                                            onClick = { onOpenSaved(entry) },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 4. Quick Source Pills (all installed Short Reels extensions)
                    if (installedSources.size > 1) {
                        item(key = "shorts-source-strip") {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                ShortsSectionHeader(
                                    title = stringResource(R.string.shorts_sources_heading),
                                    horizontalPadding = horizontalPadding,
                                )
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = horizontalPadding),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    items(installedSources, key = { it.id }) { source ->
                                        val interaction = rememberFocusInteraction()
                                        val pillShape = RoundedCornerShape(12.dp)
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                                            modifier = Modifier
                                                .adaptiveFocus(interaction, pillShape, scale = false)
                                                .cinemaPressScale(interaction)
                                                .clip(pillShape)
                                                .background(tokens.colors.surfaceCard)
                                                .border(1.dp, tokens.colors.borderSubtle, pillShape)
                                                .clickable(
                                                    interactionSource = interaction,
                                                    indication = LocalIndication.current,
                                                    onClick = { onOpenSource(source.id, source.name) },
                                                )
                                                .padding(horizontal = 13.dp, vertical = 9.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.SmartDisplay,
                                                contentDescription = null,
                                                tint = tokens.colors.accent,
                                                modifier = Modifier.size(15.dp),
                                            )
                                            Text(
                                                text = source.name,
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.SemiBold,
                                                color = tokens.colors.textPrimary,
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 5. Per-Source Vertical Poster Shelves
                    items(state.rows.size, key = { idx -> "shorts-row-${state.rows[idx].sourceId}" }) { idx ->
                        val row = state.rows[idx]
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            ShortsSectionHeader(
                                title = stringResource(R.string.shorts_row_latest_on, row.sourceName),
                                subtitle = stringResource(R.string.shorts_row_sub),
                                horizontalPadding = horizontalPadding,
                                actionLabel = stringResource(R.string.home_see_all),
                                onAction = { onOpenSource(row.sourceId, row.sourceName) },
                            )
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = horizontalPadding),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(row.items, key = { it.key }) { card ->
                                    WbPosterCard(
                                        card = card,
                                        subtitle = card.sourceName,
                                        width = posterWidth,
                                        onClick = { onOpenAnime(card) },
                                    )
                                }
                            }
                        }
                    }
                }

                // Floating standalone title over hero on tablet/TV dedicated Shorts tab
                if (showHeader) {
                    Text(
                        text = stringResource(R.string.nav_short_reels),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = tokens.colors.textPrimary,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .statusBarsPadding()
                            .padding(start = horizontalPadding, end = horizontalPadding, top = 12.dp),
                    )
                }
            }
        }
    }
}

/**
 * Portrait-native TV & landscape tablet Shorts spotlight hero.
 *
 * Short dramas only carry vertical portrait posters, so stretching them across a wide 16:9 TV
 * viewport zooms in heavily and crops faces. Instead, this paints a softly blurred ambient
 * backdrop behind a clean split layout: editorial title, Play + Details pills, and progress dots
 * on the left; an uncropped framed 2:3 portrait poster (plus subtle next-slide peek) on the right.
 */
@Composable
private fun ShortsTvPortraitHero(
    items: List<AnimeCard>,
    currentIndex: Int,
    progress: () -> Float,
    heroHeight: Dp,
    startPadding: Dp,
    endPadding: Dp,
    onSelectIndex: (Int) -> Unit,
    onPlay: (AnimeCard) -> Unit,
    onMoreInfo: (AnimeCard) -> Unit,
    onInteraction: () -> Unit,
) {
    val tokens = MaterialTheme.wb
    val card = items.getOrNull(currentIndex) ?: return
    val nextPair = if (items.size > 1) {
        val idx = (currentIndex + 1) % items.size
        items.getOrNull(idx)?.let { idx to it }
    } else {
        null
    }
    val posterShape = RoundedCornerShape(18.dp)
    val buttonShape = RoundedCornerShape(WbTokens.Radius.glassCapsule)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(heroHeight)
            .clipToBounds()
            .background(tokens.colors.background),
    ) {
        // Ambient blurred backdrop sampled from the active vertical poster
        Crossfade(
            targetState = card.displayPoster,
            animationSpec = tween(durationMillis = 420),
            label = "shorts-tv-ambient-bg",
        ) { url ->
            WbAsyncImage(
                url = url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(36.dp)
                    .alpha(0.55f),
            )
        }

        // Smooth directional & bottom vignettes melting into the obsidian canvas
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0.00f to tokens.colors.background.copy(alpha = 0.96f),
                        0.52f to tokens.colors.background.copy(alpha = 0.72f),
                        1.00f to tokens.colors.background.copy(alpha = 0.34f),
                    ),
                ),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.00f to tokens.colors.background.copy(alpha = 0.56f),
                        0.28f to Color.Transparent,
                        0.72f to tokens.colors.background.copy(alpha = 0.76f),
                        1.00f to tokens.colors.background,
                    ),
                ),
        )

        Row(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(
                    start = startPadding,
                    end = endPadding,
                    top = 74.dp,
                    bottom = 30.dp,
                ),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(36.dp),
        ) {
            // Left editorial stack
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.Bottom,
            ) {
                Crossfade(
                    targetState = card,
                    animationSpec = tween(durationMillis = 360),
                    label = "shorts-tv-title-stack",
                ) { shown ->
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SmartDisplay,
                                contentDescription = null,
                                tint = tokens.colors.accent,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = shown.sourceName.ifBlank { "SHORTS" }.uppercase(),
                                style = MaterialTheme.wbType.eyebrow,
                                color = tokens.colors.textSecondary.copy(alpha = 0.90f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        Text(
                            text = shown.title,
                            style = MaterialTheme.typography.displaySmall.copy(
                                fontSize = 36.sp,
                                lineHeight = 42.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.4).sp,
                            ),
                            color = tokens.colors.textPrimary,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )

                        if (shown.overview.isNotBlank()) {
                            Text(
                                text = shown.overview,
                                style = MaterialTheme.typography.bodyLarge,
                                color = tokens.colors.textSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(22.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val playInteraction = rememberFocusInteraction()
                    Row(
                        modifier = Modifier
                            .height(46.dp)
                            .onFocusChanged { if (it.isFocused) onInteraction() }
                            .adaptiveFocus(playInteraction, buttonShape, borderColor = Color.White)
                            .cinemaPressScale(playInteraction)
                            .clip(buttonShape)
                            .background(tokens.colors.heroPrimaryCta)
                            .tvInitialFocus()
                            .clickable(
                                interactionSource = playInteraction,
                                indication = null,
                                onClick = { onPlay(card) },
                            )
                            .padding(horizontal = 26.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = tokens.colors.heroOnPrimaryCta,
                            modifier = Modifier.size(22.dp),
                        )
                        Text(
                            text = stringResource(R.string.home_watch_now),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = tokens.colors.heroOnPrimaryCta,
                        )
                    }

                    val infoInteraction = rememberFocusInteraction()
                    Row(
                        modifier = Modifier
                            .height(46.dp)
                            .onFocusChanged { if (it.isFocused) onInteraction() }
                            .adaptiveFocus(infoInteraction, buttonShape)
                            .cinemaPressScale(infoInteraction)
                            .clip(buttonShape)
                            .background(Color.Black.copy(alpha = 0.44f))
                            .border(1.dp, tokens.colors.borderDefault, buttonShape)
                            .clickable(
                                interactionSource = infoInteraction,
                                indication = null,
                                onClick = { onMoreInfo(card) },
                            )
                            .padding(horizontal = 22.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = null,
                            tint = tokens.colors.textPrimary,
                            modifier = Modifier.size(19.dp),
                        )
                        Text(
                            text = stringResource(R.string.tv_hero_details),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Medium,
                            color = tokens.colors.textPrimary,
                        )
                    }
                }

                if (items.size > 1) {
                    Spacer(Modifier.height(20.dp))
                    ShortsTvHeroDots(
                        count = items.size,
                        current = currentIndex,
                        progress = progress,
                        onSelect = onSelectIndex,
                    )
                }
            }

            // Right side: crisp uncropped portrait poster showcase + subtle next-card peek
            Row(
                modifier = Modifier.fillMaxHeight(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                val posterInteraction = rememberFocusInteraction()
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .aspectRatio(2f / 3f)
                        .shadow(elevation = 20.dp, shape = posterShape, clip = false)
                        .adaptiveFocus(posterInteraction, posterShape)
                        .cinemaPressScale(posterInteraction)
                        .clip(posterShape)
                        .border(1.dp, Color.White.copy(alpha = 0.18f), posterShape)
                        .background(tokens.colors.surfaceContainerHigh)
                        .clickable(
                            interactionSource = posterInteraction,
                            indication = LocalIndication.current,
                            onClick = { onMoreInfo(card) },
                        ),
                ) {
                    Crossfade(
                        targetState = card.displayPoster,
                        animationSpec = tween(durationMillis = 360),
                        label = "shorts-tv-portrait-card",
                    ) { url ->
                        WbAsyncImage(
                            url = url,
                            contentDescription = card.title,
                            contentScale = ContentScale.Crop,
                            highQuality = true,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }

                if (nextPair != null) {
                    val (nextIndex, nextCard) = nextPair
                    val peekShape = RoundedCornerShape(14.dp)
                    val peekInteraction = rememberFocusInteraction()
                    Box(
                        modifier = Modifier
                            .fillMaxHeight(0.80f)
                            .aspectRatio(2f / 3f)
                            .alpha(0.55f)
                            .adaptiveFocus(peekInteraction, peekShape)
                            .cinemaPressScale(peekInteraction)
                            .clip(peekShape)
                            .border(1.dp, Color.White.copy(alpha = 0.12f), peekShape)
                            .background(tokens.colors.surfaceContainerHigh)
                            .clickable(
                                interactionSource = peekInteraction,
                                indication = LocalIndication.current,
                                onClick = { onSelectIndex(nextIndex) },
                            ),
                    ) {
                        WbAsyncImage(
                            url = nextCard.displayPoster,
                            contentDescription = nextCard.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ShortsTvHeroDots(
    count: Int,
    current: Int,
    progress: () -> Float,
    onSelect: (Int) -> Unit,
) {
    val tokens = MaterialTheme.wb
    val fillColor = tokens.colors.accent
    val trackBase = tokens.colors.textPrimary
    val barShape = RoundedCornerShape(3.dp)

    Row(
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(count) { index ->
            val isCurrent = index == current
            val width by animateDpAsState(
                targetValue = if (isCurrent) 40.dp else 12.dp,
                animationSpec = tween(durationMillis = 220),
                label = "shorts-tv-dot-width",
            )
            Box(
                modifier = Modifier
                    .height(5.dp)
                    .width(width)
                    .clip(barShape)
                    .background(trackBase.copy(alpha = if (isCurrent) 0.26f else 0.35f))
                    .clickable(onClick = { onSelect(index) })
                    .drawWithContent {
                        drawContent()
                        if (!isCurrent) return@drawWithContent
                        drawRect(
                            color = fillColor,
                            size = size.copy(width = size.width * progress().coerceIn(0f, 1f)),
                        )
                    },
            )
        }
    }
}

private const val SHORTS_TV_HERO_ROTATE_MS = 8_000L

@Composable
private fun ShortsSectionHeader(
    title: String,
    subtitle: String? = null,
    horizontalPadding: Dp,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val tokens = MaterialTheme.wb
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .height(if (subtitle.isNullOrBlank()) 20.dp else 34.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(tokens.colors.accent),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                ),
                color = tokens.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    color = tokens.colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (!actionLabel.isNullOrBlank() && onAction != null) {
            val interaction = rememberFocusInteraction()
            Text(
                text = actionLabel,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = tokens.colors.accent,
                modifier = Modifier
                    .adaptiveTextFocus(interaction, RoundedCornerShape(999.dp))
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(
                        interactionSource = interaction,
                        indication = LocalIndication.current,
                        onClick = onAction,
                    )
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            )
        }
    }
}
