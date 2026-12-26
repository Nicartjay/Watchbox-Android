package space.nicart.watchbox.ui.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import kotlin.math.roundToInt
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import kotlinx.coroutines.delay
import space.nicart.watchbox.R
import space.nicart.watchbox.core.ui.LocalReduceMotion
import space.nicart.watchbox.core.ui.WbMotion
import space.nicart.watchbox.core.ui.cinemaSharedElement
import space.nicart.watchbox.core.ui.wb
import space.nicart.watchbox.core.ui.wbType
import space.nicart.watchbox.domain.AnimeCard
import space.nicart.watchbox.ui.components.WbAsyncImage
import space.nicart.watchbox.ui.components.WbPillButton
import space.nicart.watchbox.ui.components.WbSkeletonBlock
import kotlin.math.absoluteValue

/**
 * Full-bleed Hybrid Cinema home spotlight pager.
 *
 * Melts seamlessly into the obsidian background canvas (zero bottom clip), pairs centered
 * Apple TV / Disney+ mobile framing with wide Netflix left-weighted framing on unfolded foldables
 * and tablets, replaces boxed badges with clean dot-separated editorial metadata, and offers a
 * luminous white primary Play CTA beside a translucent Liquid Glass More Info pill.
 */
private const val HERO_AUTO_SCROLL_MS = 8_000L
private const val HERO_BACKGROUND_SCALE = 1.12f
private const val HERO_HORIZONTAL_PARALLAX = 0.055f
private const val HERO_CONTENT_PARALLAX = 0.16f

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
            height = (maxWidth.value * 0.46f).dp.coerceIn(440.dp, 540.dp),
            horizontalPadding = 56.dp,
            verticalPadding = 22.dp,
            bottomFadeHeight = 220.dp,
            logoWidthFraction = 0.48f,
            isWide = true,
        )

        maxWidth >= 840.dp -> HeroLayout(
            height = (maxHeight.value * 0.62f).dp.coerceIn(440.dp, 540.dp),
            horizontalPadding = 36.dp,
            verticalPadding = 20.dp,
            bottomFadeHeight = 210.dp,
            logoWidthFraction = 0.48f,
            isWide = true,
        )

        maxWidth >= 600.dp -> HeroLayout(
            height = (maxHeight.value * 0.64f).dp.coerceIn(460.dp, 580.dp),
            horizontalPadding = 28.dp,
            verticalPadding = 18.dp,
            bottomFadeHeight = 210.dp,
            logoWidthFraction = 0.48f,
            isWide = true,
        )

        else -> {
            val posterHeight = (maxWidth.value * 1.48f).dp
            val maxHeroHeight = (maxHeight.value * 0.78f).dp.coerceAtLeast(540.dp)
            HeroLayout(
                height = posterHeight.coerceIn(540.dp, maxHeroHeight),
                horizontalPadding = 20.dp,
                verticalPadding = 16.dp,
                bottomFadeHeight = 290.dp,
                logoWidthFraction = 0.72f,
                isWide = false,
            )
        }
    }
}

/**
 * Screen-scoped state for [HomeHeroSection] so scrolling the hero off-screen and back up
 * pauses and resumes the dwell timer right where it left off instead of resetting to 0.
 */
@Stable
class HeroCarouselState internal constructor(
    val pagerState: PagerState,
    val dwellProgress: Animatable<Float, AnimationVector1D>,
)

/** Remaining auto-advance duration (ms) for a slide currently at [progress] in `[0, 1]`. */
internal fun remainingHeroDwellMs(
    progress: Float,
    totalMs: Long = HERO_AUTO_SCROLL_MS,
): Long {
    val clamped = progress.coerceIn(0f, 1f)
    return ((1f - clamped) * totalMs).roundToInt().toLong().coerceAtLeast(16L)
}

@Composable
fun rememberHeroCarouselState(
    itemCount: Int,
    isVisible: Boolean = true,
): HeroCarouselState {
    val reduceMotion = LocalReduceMotion.current
    val pagerState = rememberPagerState(pageCount = { itemCount.coerceAtLeast(0) })
    val dwellProgress = remember { Animatable(0f) }
    var trackedPage by remember { mutableIntStateOf(pagerState.settledPage) }

    LaunchedEffect(pagerState.settledPage, itemCount, isVisible, reduceMotion) {
        if (itemCount <= 1) {
            dwellProgress.snapTo(0f)
            return@LaunchedEffect
        }
        val currentPage = pagerState.settledPage
        if (currentPage != trackedPage) {
            trackedPage = currentPage
            dwellProgress.snapTo(0f)
        }
        if (!isVisible) return@LaunchedEffect

        val remainingMs = remainingHeroDwellMs(dwellProgress.value)
        if (reduceMotion) {
            delay(remainingMs)
            val next = (currentPage + 1) % itemCount
            trackedPage = next
            dwellProgress.snapTo(0f)
            pagerState.scrollToPage(next)
        } else {
            dwellProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = remainingMs.toInt(),
                    easing = LinearEasing,
                ),
            )
            val next = (currentPage + 1) % itemCount
            trackedPage = next
            dwellProgress.snapTo(0f)
            pagerState.animateScrollToPage(next)
        }
    }

    return remember(pagerState, dwellProgress) {
        HeroCarouselState(pagerState = pagerState, dwellProgress = dwellProgress)
    }
}

@Composable
fun HomeHeroSection(
    items: List<AnimeCard>,
    onOpen: (AnimeCard) -> Unit,
    modifier: Modifier = Modifier,
    onMoreInfo: ((AnimeCard) -> Unit)? = null,
    viewportHeight: Dp = Dp.Unspecified,
    carouselState: HeroCarouselState? = null,
) {
    if (items.isEmpty()) return

    val resolvedState = carouselState ?: rememberHeroCarouselState(itemCount = items.size)
    val pagerState = resolvedState.pagerState
    val dwellProgress = resolvedState.dwellProgress

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val effectiveHeight = if (viewportHeight != Dp.Unspecified) viewportHeight else maxHeight
        val layout = rememberHeroLayout(maxWidth, effectiveHeight)
        val heroIsPortrait = !layout.isWide && layout.height > maxWidth

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(layout.height),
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
                    hasIndicators = items.size > 1,
                )
            }

            if (items.size > 1) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(
                            end = layout.horizontalPadding,
                            bottom = layout.verticalPadding,
                        ),
                ) {
                    HeroPageIndicators(
                        pagerState = pagerState,
                        count = items.size,
                        progress = { dwellProgress.value },
                    )
                }
            }
        }
    }
}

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
    hasIndicators: Boolean = false,
) {
    val tokens = MaterialTheme.wb
    val reduceMotion = LocalReduceMotion.current
    val background = tokens.colors.background
    val fade = (1f - pageOffset.absoluteValue).coerceIn(0f, 1f)
    val heroInteraction = remember { MutableInteractionSource() }
    val movieLabel = stringResource(R.string.hero_type_movie)
    val seriesLabel = stringResource(R.string.hero_type_series)
    val metaParts = remember(item, movieLabel, seriesLabel) {
        buildHomeHeroMetaParts(item, movieLabel = movieLabel, seriesLabel = seriesLabel)
    }
    val genreSubtext = remember(item) {
        item.genres.take(3).joinToString(" · ")
            .ifBlank {
                if (metaParts.isEmpty() && item.rating <= 0.0) {
                    item.sourceName.ifBlank { "FEATURED" }
                } else {
                    ""
                }
            }
            .uppercase()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds()
            .then(
                if (onMoreInfo != null) {
                    Modifier.clickable(
                        interactionSource = heroInteraction,
                        indication = null,
                        onClick = onMoreInfo,
                    )
                } else {
                    Modifier
                },
            ),
    ) {
        WbAsyncImage(
            url = if (isPortrait) item.portraitHeroImage else item.fullBleedImage,
            contentDescription = item.title,
            contentScale = ContentScale.Crop,
            highQuality = true,
            modifier = Modifier
                .fillMaxSize()
                .cinemaSharedElement("hero-${item.key}")
                .graphicsLayer {
                    if (!reduceMotion) {
                        scaleX = HERO_BACKGROUND_SCALE
                        scaleY = HERO_BACKGROUND_SCALE
                        translationX = -pageOffset * size.width * HERO_HORIZONTAL_PARALLAX
                    }
                    alpha = 0.35f + 0.65f * fade
                },
        )

        // Editorial dark-pine top, left, and bottom scrims melting seamlessly into the canvas.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.00f to background.copy(alpha = 0.72f),
                        0.20f to background.copy(alpha = 0.14f),
                        0.50f to background.copy(alpha = 0.22f),
                        0.78f to background.copy(alpha = 0.78f),
                        1.00f to background,
                    ),
                ),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0.00f to background.copy(alpha = if (layout.isWide) 0.92f else 0.78f),
                        0.52f to background.copy(alpha = if (layout.isWide) 0.42f else 0.24f),
                        1.00f to Color.Transparent,
                    ),
                ),
        )

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(layout.bottomFadeHeight)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, background.copy(alpha = 0.80f), background),
                    ),
                ),
        )

        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(
                    horizontal = layout.horizontalPadding,
                    vertical = layout.verticalPadding,
                )
                .graphicsLayer {
                    if (!reduceMotion) {
                        translationX = -pageOffset * size.width * HERO_CONTENT_PARALLAX
                    }
                    alpha = fade
                },
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.Start,
            ) {
                if (!item.logoUrl.isNullOrBlank()) {
                    WbAsyncImage(
                        url = item.logoUrl,
                        contentDescription = item.title,
                        contentScale = ContentScale.Fit,
                        alignment = Alignment.BottomStart,
                        transparentPlaceholder = true,
                        modifier = Modifier
                            .widthIn(max = if (layout.isWide) 340.dp else 210.dp)
                            .heightIn(max = if (layout.isWide) 100.dp else 76.dp),
                    )
                } else {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.displayLarge.copy(
                            fontSize = if (layout.isWide) 40.sp else 30.sp,
                            lineHeight = if (layout.isWide) 44.sp else 34.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.4).sp,
                        ),
                        color = tokens.colors.textPrimary,
                        textAlign = TextAlign.Start,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (item.rating > 0.0 || metaParts.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        if (item.rating > 0.0) {
                            Icon(
                                imageVector = Icons.Rounded.Star,
                                contentDescription = null,
                                tint = tokens.colors.warning,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = String.format(java.util.Locale.US, "%.1f", item.rating),
                                style = MaterialTheme.wbType.tabularMd.copy(
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = tokens.colors.warning,
                                maxLines = 1,
                            )
                        }
                        if (metaParts.isNotEmpty()) {
                            val prefix = if (item.rating > 0.0) "·  " else ""
                            Text(
                                text = prefix + metaParts.joinToString("  ·  "),
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium,
                                ),
                                color = tokens.colors.textPrimary.copy(alpha = 0.88f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                if (genreSubtext.isNotBlank()) {
                    Spacer(Modifier.height(if (item.rating > 0.0 || metaParts.isNotEmpty()) 5.dp else 10.dp))
                    Text(
                        text = genreSubtext,
                        style = MaterialTheme.wbType.eyebrow,
                        color = tokens.colors.textSecondary.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            WbPillButton(
                label = stringResource(R.string.home_watch_now),
                onClick = onOpen,
                modifier = Modifier
                    .padding(bottom = if (hasIndicators) 16.dp else 0.dp)
                    .height(44.dp),
            )
        }
    }
}

private const val INACTIVE_DOT_ALPHA = 0.28f
private const val SELECTED_TRACK_ALPHA = 0.26f

@Composable
private fun HeroPageIndicators(
    pagerState: PagerState,
    count: Int,
    progress: () -> Float,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.wb
    val reduceMotion = LocalReduceMotion.current
    val fillColor = tokens.colors.heroPrimaryCta
    val barShape = RoundedCornerShape(999.dp)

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
                targetValue = 5f + 19f * active,
                animationSpec = WbMotion.orSnap(reduceMotion, WbMotion.fastSpatial()),
                label = "dotWidth",
            )
            val trackAlpha = lerp(INACTIVE_DOT_ALPHA, SELECTED_TRACK_ALPHA, active)
            val showsFill = active > 0.5f && !pagerState.isScrollInProgress && !reduceMotion

            Box(
                modifier = Modifier
                    .height(3.dp)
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
                .height(layout.height),
            contentAlignment = if (layout.isWide) Alignment.BottomStart else Alignment.BottomCenter,
        ) {
            WbSkeletonBlock(modifier = Modifier.fillMaxSize(), cornerRadius = 0.dp)
            Column(
                modifier = Modifier
                    .then(if (layout.isWide) Modifier.widthIn(max = 520.dp) else Modifier.fillMaxWidth())
                    .padding(horizontal = layout.horizontalPadding, vertical = 34.dp),
                horizontalAlignment = if (layout.isWide) Alignment.Start else Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                WbSkeletonBlock(
                    modifier = Modifier
                        .fillMaxWidth(if (layout.isWide) 0.72f else layout.logoWidthFraction)
                        .height(54.dp),
                    cornerRadius = 10.dp,
                )
                WbSkeletonBlock(
                    modifier = Modifier.width(200.dp).height(16.dp),
                    cornerRadius = 8.dp,
                )
                Row(
                    modifier = if (layout.isWide) Modifier else Modifier.fillMaxWidth().widthIn(max = 380.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    WbSkeletonBlock(
                        modifier = Modifier
                            .then(if (layout.isWide) Modifier.width(156.dp) else Modifier.weight(1.15f))
                            .height(48.dp),
                        cornerRadius = 999.dp,
                    )
                    WbSkeletonBlock(
                        modifier = Modifier
                            .then(if (layout.isWide) Modifier.width(142.dp) else Modifier.weight(1f))
                            .height(48.dp),
                        cornerRadius = 999.dp,
                    )
                }
            }
        }
    }
}

/**
 * Builds the compact dot-separated metadata list shown below the Home hero logo
 * (e.g. `2024 · Movie · Source`).
 */
internal fun buildHomeHeroMetaParts(
    item: AnimeCard,
    movieLabel: String = "Movie",
    seriesLabel: String = "TV",
): List<String> = buildList {
    item.year?.takeIf { it.isNotBlank() }?.let { add(it) }
    if (item.tmdbId != null || !item.year.isNullOrBlank()) {
        add(if (item.isMovie) movieLabel else seriesLabel)
    }
    if (isEmpty() && item.genres.isNotEmpty() && item.sourceName.isNotBlank()) {
        add(item.sourceName)
    } else if (item.sourceName.isNotBlank() && size < 2) {
        add(item.sourceName)
    }
}
