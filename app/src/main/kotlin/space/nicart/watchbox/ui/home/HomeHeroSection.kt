package space.nicart.watchbox.ui.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import space.nicart.watchbox.R
import space.nicart.watchbox.core.ui.wb
import space.nicart.watchbox.domain.AnimeCard
import space.nicart.watchbox.ui.components.WbAsyncImage
import space.nicart.watchbox.ui.components.WbSkeletonBlock
import kotlin.math.absoluteValue

/**
 * Cinema-grade home spotlight pager.
 *
 * Full-bleed auto-advancing showcase with parallax depth, frosted spotlight source badge,
 * soft-rounded glass metadata tags, accent-driven primary CTA, and segmented dwell progress bars.
 */
private const val HERO_AUTO_SCROLL_MS = 8_000L
private const val HERO_BACKGROUND_SCALE = 1.14f
private const val HERO_HORIZONTAL_PARALLAX = 0.055f
private const val HERO_CONTENT_PARALLAX = 0.18f

/** Phone, unfolded foldable, and tablet hero metrics. */
data class HeroLayout(
    val height: Dp,
    val horizontalPadding: Dp,
    val verticalPadding: Dp,
    val bottomFadeHeight: Dp,
    val logoWidthFraction: Float,
    val isWide: Boolean = false,
)

@Composable
fun rememberHeroLayout(maxWidth: Dp, maxHeight: Dp): HeroLayout = remember(maxWidth, maxHeight) {
    when {
        maxWidth >= 1200.dp -> HeroLayout(
            height = (maxWidth.value * 0.42f).dp.coerceIn(380.dp, 460.dp),
            horizontalPadding = 56.dp,
            verticalPadding = 22.dp,
            bottomFadeHeight = 190.dp,
            logoWidthFraction = 0.48f,
            isWide = true,
        )

        maxWidth >= 840.dp -> HeroLayout(
            height = (maxHeight.value * 0.54f).dp.coerceIn(380.dp, 470.dp),
            horizontalPadding = 36.dp,
            verticalPadding = 20.dp,
            bottomFadeHeight = 190.dp,
            logoWidthFraction = 0.48f,
            isWide = true,
        )

        maxWidth >= 600.dp -> HeroLayout(
            // Unfolded foldable inner screen (600..839dp): wide cinema proportion that clears
            // the floating top bar cleanly without cropping or stretching portrait artwork.
            height = (maxHeight.value * 0.56f).dp.coerceIn(380.dp, 490.dp),
            horizontalPadding = 28.dp,
            verticalPadding = 18.dp,
            bottomFadeHeight = 190.dp,
            logoWidthFraction = 0.48f,
            isWide = true,
        )

        else -> HeroLayout(
            // Phone: tall full-bleed portrait showcase (84% of viewport height, clamped 520..780dp).
            height = (maxHeight.value * 0.84f).dp.coerceIn(520.dp, 780.dp),
            horizontalPadding = 20.dp,
            verticalPadding = 16.dp,
            bottomFadeHeight = 250.dp,
            logoWidthFraction = 0.66f,
            isWide = false,
        )
    }
}

@Composable
fun HomeHeroSection(
    items: List<AnimeCard>,
    onOpen: (AnimeCard) -> Unit,
    modifier: Modifier = Modifier,
    onMoreInfo: ((AnimeCard) -> Unit)? = null,
    viewportHeight: Dp = Dp.Unspecified,
) {
    if (items.isEmpty()) return

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val effectiveHeight = if (viewportHeight != Dp.Unspecified) viewportHeight else maxHeight
        val layout = rememberHeroLayout(maxWidth, effectiveHeight)
        val pagerState = rememberPagerState(pageCount = { items.size })
        val heroIsPortrait = !layout.isWide && layout.height > maxWidth
        val dwellProgress = remember { Animatable(0f) }

        LaunchedEffect(pagerState.settledPage, items.size) {
            if (items.size <= 1) return@LaunchedEffect
            dwellProgress.snapTo(0f)
            dwellProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = HERO_AUTO_SCROLL_MS.toInt(),
                    easing = LinearEasing,
                ),
            )
            dwellProgress.snapTo(0f)
            val next = (pagerState.settledPage + 1) % items.size
            pagerState.animateScrollToPage(next)
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(layout.height)
                .clip(RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp)),
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                HeroPage(
                    item = items[page],
                    layout = layout,
                    pageOffset = pagerState.pageOffsetFor(page),
                    onOpen = { onOpen(items[page]) },
                    onMoreInfo = onMoreInfo?.let { handler -> { handler(items[page]) } },
                    isPortrait = heroIsPortrait,
                )
            }

            if (items.size > 1) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(
                            start = layout.horizontalPadding,
                            end = layout.horizontalPadding,
                            bottom = layout.verticalPadding,
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    HeroPageIndicators(
                        pagerState = pagerState,
                        count = items.size,
                        progress = { dwellProgress.value },
                    )

                    val tokens = MaterialTheme.wb
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color.Black.copy(alpha = 0.55f))
                            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = "${pagerState.currentPage + 1} / ${items.size}",
                            fontSize = 10.sp,
                            lineHeight = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = tokens.colors.textSecondary,
                        )
                    }
                }
            }
        }
    }
}

/** Signed distance of [page] from the current scroll position. */
private fun PagerState.pageOffsetFor(page: Int): Float =
    (currentPage - page) + currentPageOffsetFraction

@Composable
private fun HeroPage(
    item: AnimeCard,
    layout: HeroLayout,
    pageOffset: Float,
    onOpen: () -> Unit,
    onMoreInfo: (() -> Unit)? = null,
    isPortrait: Boolean = true,
) {
    val tokens = MaterialTheme.wb
    val background = MaterialTheme.colorScheme.background
    val fade = (1f - pageOffset.absoluteValue).coerceIn(0f, 1f)
    val buttonShape = RoundedCornerShape(12.dp)

    Box(modifier = Modifier.fillMaxSize()) {
        WbAsyncImage(
            url = if (isPortrait) item.portraitHeroImage else item.heroImage,
            contentDescription = item.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = HERO_BACKGROUND_SCALE
                    scaleY = HERO_BACKGROUND_SCALE
                    translationX = -pageOffset * size.width * HERO_HORIZONTAL_PARALLAX
                    alpha = 0.35f + 0.65f * fade
                },
        )

        // Full-height cinematic vignette: subtle top protection for status bar + floating brand bar,
        // rich lower darkening for crisp text contrast.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to background.copy(alpha = 0.58f),
                        0.22f to background.copy(alpha = 0.08f),
                        0.55f to background.copy(alpha = 0.28f),
                        0.82f to background.copy(alpha = 0.78f),
                        1.0f to background.copy(alpha = 0.96f),
                    ),
                ),
        )

        // Left-weighted vignette on unfolded foldables and tablets keeps copy crisp while
        // showcasing the wide backdrop on the right half.
        if (layout.isWide) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            0.0f to background.copy(alpha = 0.88f),
                            0.52f to background.copy(alpha = 0.42f),
                            1.0f to Color.Transparent,
                        ),
                    ),
            )
        }

        // Deep bottom blend into the true-black canvas so shelves feel continuous.
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(layout.bottomFadeHeight)
                .background(
                    Brush.verticalGradient(
                        listOf(background.copy(alpha = 0f), background),
                    ),
                ),
        )

        // Foreground spotlight stack (left-constrained on unfolded foldables so text and CTAs
        // sit cleanly on one side instead of stretching across the center hinge).
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .then(if (layout.isWide) Modifier.widthIn(max = 500.dp) else Modifier.fillMaxWidth())
                .padding(
                    horizontal = layout.horizontalPadding,
                    vertical = layout.verticalPadding,
                )
                .padding(bottom = 26.dp)
                .graphicsLayer {
                    translationX = -pageOffset * size.width * HERO_CONTENT_PARALLAX
                    alpha = fade
                },
            horizontalAlignment = Alignment.Start,
        ) {
            if (item.logoUrl != null) {
                WbAsyncImage(
                    url = item.logoUrl,
                    contentDescription = item.title,
                    contentScale = ContentScale.Fit,
                    alignment = Alignment.CenterStart,
                    transparentPlaceholder = true,
                    modifier = Modifier
                        .fillMaxWidth(if (layout.isWide) 0.76f else layout.logoWidthFraction)
                        .heightIn(max = if (layout.isWide) 82.dp else 116.dp)
                        .aspectRatio(2.6f),
                )
            } else {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-0.6).sp,
                    color = tokens.colors.textPrimary,
                    textAlign = TextAlign.Start,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(Modifier.height(10.dp))

            HeroFactRow(card = item)

            if (item.genres.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                HeroGenreRow(genres = item.genres)
            }

            if (item.overview.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = item.overview,
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.colors.textPrimary.copy(alpha = 0.84f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(Modifier.height(16.dp))

            Row(
                modifier = if (layout.isWide) Modifier else Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Primary accent CTA
                Row(
                    modifier = Modifier
                        .then(if (layout.isWide) Modifier else Modifier.weight(1f))
                        .clip(buttonShape)
                        .background(tokens.colors.accent)
                        .clickable(onClick = onOpen)
                        .padding(
                            horizontal = if (layout.isWide) 24.dp else 18.dp,
                            vertical = 13.dp,
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = tokens.colors.onAccent,
                        modifier = Modifier.size(21.dp),
                    )
                    Text(
                        text = stringResource(R.string.hero_watch_now),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = tokens.colors.onAccent,
                        maxLines = 1,
                    )
                }

                // Secondary frosted glass CTA
                onMoreInfo?.let { moreInfo ->
                    Row(
                        modifier = Modifier
                            .then(if (layout.isWide) Modifier else Modifier.weight(1f))
                            .clip(buttonShape)
                            .background(Color.Black.copy(alpha = 0.50f))
                            .border(1.dp, Color.White.copy(alpha = 0.24f), buttonShape)
                            .clickable(onClick = moreInfo)
                            .padding(
                                horizontal = if (layout.isWide) 22.dp else 16.dp,
                                vertical = 13.dp,
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = tokens.colors.textPrimary,
                            modifier = Modifier.size(19.dp),
                        )
                        Text(
                            text = stringResource(R.string.hero_more_info),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = tokens.colors.textPrimary,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroFactRow(card: AnimeCard) {
    val tokens = MaterialTheme.wb
    val facts = buildList {
        card.ratingPercent?.let { add(HeroFact.Score(it)) }
        card.year?.let { add(HeroFact.Plain(it, Icons.Rounded.CalendarMonth)) }
        add(
            HeroFact.Plain(
                label = if (card.isMovie) {
                    stringResource(R.string.hero_type_movie)
                } else {
                    stringResource(R.string.hero_type_series)
                },
                icon = Icons.Rounded.Tv,
            ),
        )
    }

    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        facts.forEach { fact ->
            when (fact) {
                is HeroFact.Score -> HeroTag(
                    label = "${fact.percent}%",
                    icon = Icons.Rounded.Star,
                    tint = tokens.colors.warning,
                    borderColor = tokens.colors.warning.copy(alpha = 0.36f),
                    backgroundColor = tokens.colors.warning.copy(alpha = 0.14f),
                )

                is HeroFact.Plain -> HeroTag(label = fact.label, icon = fact.icon)
            }
        }
    }
}

private sealed interface HeroFact {
    data class Score(val percent: Int) : HeroFact
    data class Plain(val label: String, val icon: ImageVector) : HeroFact
}

@Composable
private fun HeroTag(
    label: String,
    icon: ImageVector,
    tint: Color? = null,
    borderColor: Color = Color.White.copy(alpha = 0.16f),
    backgroundColor: Color = Color.Black.copy(alpha = 0.45f),
) {
    val tokens = MaterialTheme.wb
    val shape = RoundedCornerShape(8.dp)

    Row(
        modifier = Modifier
            .clip(shape)
            .background(backgroundColor)
            .border(1.dp, borderColor, shape)
            .padding(horizontal = 9.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint ?: tokens.colors.textPrimary.copy(alpha = 0.9f),
            modifier = Modifier.size(13.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = tint ?: tokens.colors.textPrimary.copy(alpha = 0.92f),
            maxLines = 1,
        )
    }
}

/** Up to three genre tags; compact soft-rounded rectangles. */
@Composable
private fun HeroGenreRow(genres: List<String>) {
    val tokens = MaterialTheme.wb
    val chipShape = RoundedCornerShape(7.dp)

    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        genres.take(MAX_HERO_GENRES).forEach { genre ->
            Box(
                modifier = Modifier
                    .clip(chipShape)
                    .background(Color.White.copy(alpha = 0.09f))
                    .border(1.dp, Color.White.copy(alpha = 0.13f), chipShape)
                    .padding(horizontal = 9.dp, vertical = 4.dp),
            ) {
                Text(
                    text = genre,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = tokens.colors.textPrimary.copy(alpha = 0.88f),
                    maxLines = 1,
                )
            }
        }
    }
}

private const val MAX_HERO_GENRES = 3
private const val INACTIVE_DOT_ALPHA = 0.35f
private const val SELECTED_TRACK_ALPHA = 0.26f

/**
 * Soft-rounded segmented progress bars that stretch 10dp -> 34dp for the active slide
 * and fill with the theme accent as the dwell time elapses.
 */
@Composable
private fun HeroPageIndicators(
    pagerState: PagerState,
    count: Int,
    progress: () -> Float,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.wb
    val fillColor = tokens.colors.accent
    val barShape = RoundedCornerShape(3.dp)

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(count) { index ->
            val active = (1f - (pagerState.currentPage - index +
                pagerState.currentPageOffsetFraction).absoluteValue)
                .coerceIn(0f, 1f)
            val width by animateFloatAsState(
                targetValue = 10f + 24f * active,
                animationSpec = tween(220),
                label = "dotWidth",
            )
            val trackAlpha = lerp(INACTIVE_DOT_ALPHA, SELECTED_TRACK_ALPHA, active)
            val showsFill = active > 0.5f && !pagerState.isScrollInProgress

            Box(
                modifier = Modifier
                    .height(5.dp)
                    .width(width.dp)
                    .clip(barShape)
                    .background(tokens.colors.textPrimary.copy(alpha = trackAlpha))
                    .drawWithContent {
                        drawContent()
                        if (!showsFill) return@drawWithContent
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

/** Hero-shaped shimmer used while the feed loads. */
@Composable
fun HomeHeroSkeleton(
    modifier: Modifier = Modifier,
    viewportHeight: Dp = Dp.Unspecified,
) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val effectiveHeight = if (viewportHeight != Dp.Unspecified) viewportHeight else maxHeight
        val layout = rememberHeroLayout(maxWidth, effectiveHeight)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(layout.height)
                .clip(RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp)),
            contentAlignment = Alignment.BottomStart,
        ) {
            WbSkeletonBlock(modifier = Modifier.fillMaxSize(), cornerRadius = 0.dp)
            Column(
                modifier = Modifier
                    .then(if (layout.isWide) Modifier.widthIn(max = 500.dp) else Modifier.fillMaxWidth())
                    .padding(horizontal = layout.horizontalPadding, vertical = 32.dp),
                horizontalAlignment = Alignment.Start,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                WbSkeletonBlock(
                    modifier = Modifier
                        .fillMaxWidth(if (layout.isWide) 0.72f else layout.logoWidthFraction)
                        .height(56.dp),
                    cornerRadius = 10.dp,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(58.dp, 68.dp, 64.dp).forEach {
                        WbSkeletonBlock(
                            modifier = Modifier.width(it).height(24.dp),
                            cornerRadius = 8.dp,
                        )
                    }
                }
                Row(
                    modifier = if (layout.isWide) Modifier else Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    WbSkeletonBlock(
                        modifier = Modifier
                            .then(if (layout.isWide) Modifier.width(156.dp) else Modifier.weight(1f))
                            .height(46.dp),
                        cornerRadius = 12.dp,
                    )
                    WbSkeletonBlock(
                        modifier = Modifier
                            .then(if (layout.isWide) Modifier.width(142.dp) else Modifier.weight(1f))
                            .height(46.dp),
                        cornerRadius = 12.dp,
                    )
                }
            }
        }
    }
}
