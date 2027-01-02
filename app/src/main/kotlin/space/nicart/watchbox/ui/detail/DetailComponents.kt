package space.nicart.watchbox.ui.detail

import androidx.compose.foundation.layout.fillMaxSize

import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.CheckCircleOutline
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import androidx.media3.common.util.UnstableApi
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import space.nicart.watchbox.R
import space.nicart.watchbox.core.ui.LocalReduceMotion
import space.nicart.watchbox.core.ui.ScrollEdge
import space.nicart.watchbox.core.ui.WbMotion
import space.nicart.watchbox.core.ui.adaptiveFocus
import space.nicart.watchbox.core.ui.adaptiveTextFocus
import space.nicart.watchbox.core.ui.cinemaPressScale
import space.nicart.watchbox.core.ui.cinemaSharedElement
import space.nicart.watchbox.core.ui.liquidGlass
import space.nicart.watchbox.core.ui.rememberFocusInteraction
import space.nicart.watchbox.core.ui.scrollEdgeScrim
import space.nicart.watchbox.core.ui.wb
import space.nicart.watchbox.core.ui.wbType
import space.nicart.watchbox.data.remote.ExternalRating
import space.nicart.watchbox.data.remote.TmdbPerson
import space.nicart.watchbox.data.remote.TomatoState
import space.nicart.watchbox.data.remote.Trailer
import space.nicart.watchbox.domain.AnimeDetail
import space.nicart.watchbox.domain.Studio
import space.nicart.watchbox.ui.components.WbAsyncImage
import space.nicart.watchbox.ui.components.WbBackButton
import space.nicart.watchbox.ui.components.WbOverlayButtonSize
import space.nicart.watchbox.ui.components.WbPillButton
import space.nicart.watchbox.ui.components.openInBrowser
import space.nicart.watchbox.ui.extensions.ExtensionIcon

/**
 * Detail-screen building blocks in the Hybrid Cinema Glass language.
 */
fun detailHeroHeight(maxWidth: Dp, isTablet: Boolean): Dp = if (isTablet || maxWidth >= 600.dp) {
    (maxWidth.value * 0.48f).dp.coerceIn(340.dp, 460.dp)
} else {
    (maxWidth.value * 1.24f).dp.coerceIn(420.dp, 680.dp)
}

/**
 * Stacked cinema hero for phones and medium unfolded screens: full-bleed parallax artwork /
 * trailer, API 33+ anti-banding grain, scroll-morphing logo, and clean dot-separated eyebrow line.
 */
@UnstableApi
@Composable
fun DetailHero(
    detail: AnimeDetail,
    heroHeight: Dp,
    scrollOffset: Float,
    isTablet: Boolean,
    contentMaxWidth: Dp,
    modifier: Modifier = Modifier,
    artworkUrl: String? = detail.portraitHeroImage,
    trailer: Trailer? = null,
    trailerMuted: Boolean = true,
    cinemaMode: Boolean = false,
    onExitCinemaMode: () -> Unit = {},
    onTrailerFirstFrame: () -> Unit = {},
    onTrailerPlaybackError: (String) -> Unit = {},
    inWatchlist: Boolean = false,
    onToggleWatchlist: (() -> Unit)? = null,
    bottomContent: (@Composable () -> Unit)? = null,
    hideLogoImage: Boolean = false,
    onLogoPositioned: ((LayoutCoordinates) -> Unit)? = null,
) {
    val tokens = MaterialTheme.wb
    val reduceMotion = LocalReduceMotion.current
    val background = tokens.colors.background
    val horizontalPadding = if (isTablet) 32.dp else 20.dp

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(heroHeight)
            .clipToBounds(),
    ) {
        WbAsyncImage(
            url = artworkUrl,
            contentDescription = detail.title,
            contentScale = ContentScale.Crop,
            highQuality = true,
            modifier = Modifier
                .fillMaxSize()
                .cinemaSharedElement("poster-${detail.key}")
                .graphicsLayer {
                    if (!reduceMotion) {
                        scaleX = 1.04f
                        scaleY = 1.04f
                        translationY = scrollOffset * 0.40f
                    }
                },
        )

        val density = LocalDensity.current
        val clampedScrollPx = scrollOffset.coerceAtLeast(0f)
        val scrollOffsetDp = with(density) { clampedScrollPx.toDp() }
        val minTrailerHeight = 220.dp.coerceAtMost(heroHeight)
        val trailerHeight = (heroHeight - scrollOffsetDp).coerceAtLeast(minTrailerHeight)
        val maxTrailerOffsetPx = with(density) { (heroHeight - minTrailerHeight).toPx() }.coerceAtLeast(0f)
        val trailerOffsetPx = clampedScrollPx.coerceAtMost(maxTrailerOffsetPx)
        val remainingHeroDp = (heroHeight - scrollOffsetDp).coerceAtLeast(0.dp)

        val cinemaChromeAlpha by animateFloatAsState(
            targetValue = if (cinemaMode) 0f else 1f,
            animationSpec = tween(durationMillis = if (reduceMotion) 0 else 320),
            label = "detailHeroCinemaChrome",
        )

        HeroTrailerLayer(
            trailer = trailer,
            enabled = true,
            active = remainingHeroDp > 24.dp,
            fitInside = cinemaMode,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset { IntOffset(0, trailerOffsetPx.roundToInt()) }
                .fillMaxWidth()
                .height(trailerHeight),
            muted = trailerMuted,
            onFirstFrame = onTrailerFirstFrame,
            onPlaybackError = onTrailerPlaybackError,
        )

        // Subtle dark top vignette so white back/open-in-new/mute icons stay legible over any poster.
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(116.dp)
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = 0.56f),
                        0.6f to Color.Black.copy(alpha = 0.22f),
                        1.0f to Color.Transparent,
                    ),
                ),
        )

        // Lush bottom vertical fade dissolving the full-screen poster seamlessly into dynamic background.
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(heroHeight * 0.64f)
                .graphicsLayer { alpha = cinemaChromeAlpha }
                .background(
                    Brush.verticalGradient(
                        0.00f to Color.Transparent,
                        0.28f to background.copy(alpha = 0.28f),
                        0.56f to background.copy(alpha = 0.74f),
                        0.80f to background.copy(alpha = 0.95f),
                        1.00f to background,
                    ),
                ),
        )

        // NO play button in the center of the poster — Play/Resume lives inside the Ratings row below.
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .graphicsLayer { alpha = cinemaChromeAlpha }
                .navigationBarsPadding()
                .padding(horizontal = horizontalPadding)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.Start,
                ) {
                    if (!detail.logoUrl.isNullOrBlank()) {
                        DetailTitleLogo(
                            url = detail.logoUrl,
                            contentDescription = detail.title,
                            maxWidth = if (isTablet) 360.dp else 280.dp,
                            wideMaxHeight = if (isTablet) 108.dp else 88.dp,
                            tallMaxHeight = if (isTablet) 168.dp else 144.dp,
                            alignment = Alignment.BottomStart,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        Text(
                            text = detail.title,
                            style = MaterialTheme.typography.displaySmall.copy(
                                fontSize = if (isTablet) 40.sp else 34.sp,
                                lineHeight = if (isTablet) 44.sp else 38.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.5).sp,
                            ),
                            color = tokens.colors.textPrimary,
                            textAlign = TextAlign.Start,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = contentMaxWidth),
                        )
                    }

                    val movieLabel = stringResource(R.string.hero_type_movie)
                    val heroMeta = remember(detail, movieLabel) {
                        buildDetailHeroMeta(detail, movieLabel = movieLabel)
                    }

                    if (heroMeta.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = heroMeta,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Normal,
                            ),
                            color = tokens.colors.textMuted,
                            textAlign = TextAlign.Start,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    if (detail.genres.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            detail.genres.take(4).forEach { genre ->
                                DetailGenreTag(label = genre)
                            }
                        }
                    }
                }

                if (onToggleWatchlist != null) {
                    val interaction = rememberFocusInteraction()
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .adaptiveFocus(interaction, RoundedCornerShape(10.dp), scale = false)
                            .cinemaPressScale(interaction)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (inWatchlist) tokens.colors.accent.copy(alpha = 0.16f)
                                else Color.Transparent,
                            )
                            .clickable(
                                interactionSource = interaction,
                                indication = LocalIndication.current,
                                onClick = onToggleWatchlist,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (inWatchlist) Icons.Rounded.BookmarkAdded else Icons.Outlined.BookmarkAdd,
                            contentDescription = stringResource(R.string.section_my_list),
                            tint = if (inWatchlist) tokens.colors.accent else tokens.colors.textPrimary,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }
            }

            bottomContent?.invoke()
        }

        // While in unmuted cinema mode, tapping anywhere on the hero exits back to Detail UI
        // (also preventing accidental clicks on the faded-out controls beneath).
        if (cinemaMode) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onExitCinemaMode,
                    ),
            )
        }
    }
}

/**
 * Formats the dot-separated metadata line beneath the Detail hero logo
 * (certification, release year, runtime in `2h 32m`/`48m`, type or episode count, status, source).
 */
internal fun buildDetailHeroMeta(
    detail: AnimeDetail,
    movieLabel: String = "Movie",
): String = buildList {
    detail.extras.certification.takeIf { it.isNotBlank() }?.let { add(it) }
    detail.year?.takeIf { it.isNotBlank() }?.let { add(it) }
    detail.episodes.firstOrNull()?.runtimeMinutes?.takeIf { it > 0 }?.let { mins ->
        val formatted = if (mins >= 60) {
            val h = mins / 60
            val m = mins % 60
            if (m > 0) "${h}h ${m}m" else "${h}h"
        } else {
            "${mins}m"
        }
        add(formatted)
    }
    if (!detail.isMovie && detail.episodes.isNotEmpty()) {
        add("${detail.episodes.size} eps")
        if (detail.status != space.nicart.watchbox.domain.AnimeStatus.UNKNOWN) {
            add(detail.status.label)
        }
    } else if (detail.isMovie) {
        add(movieLabel)
    }
    detail.sourceName.takeIf { it.isNotBlank() }?.let { add(it) }
}.joinToString("  ·  ")

/** Outlined uppercase 4dp-radius genre tag matching the detail page reference. */
@Composable
internal fun DetailGenreTag(label: String) {
    val tokens = MaterialTheme.wb
    val tagShape = RoundedCornerShape(4.dp)
    Box(
        modifier = Modifier
            .clip(tagShape)
            .border(1.dp, tokens.colors.borderDefault, tagShape)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label.uppercase(),
            fontSize = 10.sp,
            lineHeight = 12.sp,
            letterSpacing = 0.8.sp,
            fontWeight = FontWeight.SemiBold,
            color = tokens.colors.textSecondary,
            maxLines = 1,
        )
    }
}

/**
 * Reference Ratings + Basic Blue `Play`/`Resume` row (replacing the mockup's "Rate this" pill).
 */
@Composable
fun DetailRatingsAndPlayRow(
    detail: AnimeDetail,
    playLabel: String,
    enabled: Boolean,
    watched: Boolean,
    onPlay: () -> Unit,
    onToggleWatched: () -> Unit,
    downloadSlot: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.wb
    val type = MaterialTheme.wbType
    val firstExternal = detail.extras.ratings.firstOrNull()
    val effectiveRatingCount = detail.ratingCount.takeIf { it > 0 }
        ?: detail.extras.voteCount.takeIf { it > 0 }
        ?: firstExternal?.voteCount?.takeIf { it > 0 }
        ?: 0

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.5.dp)
                .background(tokens.colors.borderSubtle),
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                if (effectiveRatingCount > 0) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = formatRatingCount(effectiveRatingCount),
                            style = type.tabularMd.copy(
                                fontSize = 18.sp,
                                lineHeight = 22.sp,
                                fontWeight = FontWeight.Medium,
                                letterSpacing = (-0.2).sp,
                            ),
                            color = tokens.colors.textPrimary,
                            maxLines = 1,
                            softWrap = false,
                        )
                        Text(
                            text = stringResource(R.string.detail_ratings_count_label),
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Normal,
                            ),
                            color = tokens.colors.textMuted,
                            maxLines = 1,
                        )
                    }
                } else if (firstExternal != null) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = firstExternal.display,
                            style = type.tabularMd.copy(
                                fontSize = 18.sp,
                                lineHeight = 22.sp,
                                fontWeight = FontWeight.Medium,
                                letterSpacing = (-0.2).sp,
                            ),
                            color = tokens.colors.textPrimary,
                            maxLines = 1,
                            softWrap = false,
                        )
                        Text(
                            text = firstExternal.source.label,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Normal,
                            ),
                            color = tokens.colors.textMuted,
                            maxLines = 1,
                        )
                    }
                }

                if (detail.rating > 0.0) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Star,
                                contentDescription = null,
                                tint = tokens.colors.warning,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = String.format(java.util.Locale.US, "%.1f", detail.rating),
                                style = type.tabularMd.copy(
                                    fontSize = 18.sp,
                                    lineHeight = 22.sp,
                                    fontWeight = FontWeight.Medium,
                                    letterSpacing = (-0.2).sp,
                                ),
                                color = tokens.colors.warning,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                        Text(
                            text = stringResource(R.string.detail_rating_label),
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Normal,
                            ),
                            color = tokens.colors.textMuted,
                            maxLines = 1,
                        )
                    }
                }

                if (firstExternal == null && effectiveRatingCount <= 0 && detail.rating <= 0.0) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = detail.year?.takeIf { it.isNotBlank() } ?: "–",
                            style = type.tabularMd.copy(
                                fontSize = 18.sp,
                                lineHeight = 22.sp,
                                fontWeight = FontWeight.Medium,
                                letterSpacing = (-0.2).sp,
                            ),
                            color = tokens.colors.textPrimary,
                            maxLines = 1,
                        )
                        Text(
                            text = detail.sourceName.ifBlank { stringResource(R.string.detail_rating_label) },
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Normal,
                            ),
                            color = tokens.colors.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (enabled) {
                    DetailIconActionTile(
                        icon = if (watched) Icons.Rounded.CheckCircle else Icons.Outlined.CheckCircleOutline,
                        contentDescription = stringResource(R.string.library_watched),
                        active = watched,
                        size = 40.dp,
                        onClick = onToggleWatched,
                    )
                    downloadSlot?.invoke()
                    WbPillButton(
                        label = playLabel,
                        onClick = onPlay,
                        shadowElevation = 12.dp,
                        horizontalPadding = 16.dp,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = tokens.colors.heroOnPrimaryCta,
                                modifier = Modifier.size(19.dp),
                            )
                        },
                        modifier = Modifier.height(42.dp),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .height(42.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(tokens.colors.surfaceContainerHigh)
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "No episodes",
                            style = MaterialTheme.typography.labelLarge,
                            color = tokens.colors.textMuted,
                        )
                    }
                }
            }
        }
    }
}

/** Formats a rating vote count with comma separators (`235,985`) and `M` for millions. */
internal fun formatRatingCount(count: Int): String = when {
    count >= 1_000_000 -> {
        val m = count / 1_000_000.0
        val formatted = String.format(java.util.Locale.US, "%.1f", m).removeSuffix(".0")
        "${formatted}M"
    }
    else -> String.format(java.util.Locale.US, "%,d", count)
}

/** Wireframe "Storyline" section showing the full cleaned description without truncation. */
@Composable
fun DetailStorylineSection(
    description: String,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.wb
    val cleaned = remember(description) {
        val inlineImage = Regex("""!\[[^]]*]\([^)]*\)""")
        val trailingBackdrop = Regex("""\s*!backdrop\b.*$""", RegexOption.IGNORE_CASE)
        val artworkOnlyLine = Regex(
            """^!?\s*(?:backdrop|banner|poster|cover(?:\s+art)?|thumbnail|fanart|artwork)\s*:?\s*$""",
            RegexOption.IGNORE_CASE,
        )
        description
            .replace(inlineImage, "")
            .lines()
            .map { it.replace(trailingBackdrop, "").trim() }
            .filterNot { artworkOnlyLine.matches(it) }
            .joinToString("\n")
            .replace(Regex("""\n{3,}"""), "\n\n")
            .trim()
    }
    if (cleaned.isBlank()) return

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = stringResource(R.string.detail_storyline),
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.Bold,
            ),
            color = tokens.colors.accent,
        )
        Text(
            text = cleaned,
            style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 23.sp),
            color = tokens.colors.textSecondary,
        )
        Spacer(Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.5.dp)
                .background(tokens.colors.borderSubtle),
        )
    }
}

/** Resolves credited directors/creators from TMDB credits or extension author/artist fields. */
internal fun resolveDetailDirectors(detail: AnimeDetail): List<TmdbPerson> =
    if (detail.extras.directors.isNotEmpty()) {
        detail.extras.directors.take(4)
    } else {
        buildList {
            detail.author?.takeIf { it.isNotBlank() }?.let {
                add(TmdbPerson(name = it.trim(), role = "Director"))
            }
            detail.artist?.takeIf { it.isNotBlank() && it.trim() != detail.author?.trim() }?.let {
                add(TmdbPerson(name = it.trim(), role = "Artist"))
            }
        }.take(4)
    }

/** Wireframe "Directed by" section populated from TMDB credits / created_by. */
@Composable
fun DetailCreditsSection(
    detail: AnimeDetail,
    onPersonClick: (TmdbPerson) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.wb
    val directors = remember(detail.extras.directors, detail.author, detail.artist) {
        resolveDetailDirectors(detail)
    }
    if (directors.isEmpty()) return

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = stringResource(R.string.detail_directed_by),
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.Bold,
            ),
            color = tokens.colors.textPrimary,
        )

        directors.chunked(2).forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                pair.forEach { person ->
                    PersonCreditTile(
                        person = person,
                        onClick = { onPersonClick(person) },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }

        Spacer(Modifier.height(2.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.5.dp)
                .background(tokens.colors.borderSubtle),
        )
    }
}

/**
 * Resolves the full cast list for a title (preferring TMDB credits, falling back to
 * extension info fields) so the preview cap and the `>` overflow chevron share one source.
 */
internal fun resolveDetailCast(detail: AnimeDetail): List<TmdbPerson> =
    if (detail.extras.cast.isNotEmpty()) {
        detail.extras.cast
    } else {
        detail.infoFields
            .firstOrNull { (label, _) ->
                label.contains("cast", ignoreCase = true) ||
                    label.contains("actor", ignoreCase = true)
            }
            ?.second
            ?.split(",", "•", "\n")
            ?.map { it.trim() }
            ?.filter { it.isNotBlank() }
            ?.distinctBy { it.lowercase() }
            ?.map { TmdbPerson(name = it) }
            .orEmpty()
    }

internal const val CAST_PREVIEW_LIMIT = 8

/** Wireframe 2-column circular-avatar "Cast" grid populated from TMDB credits. */
@Composable
fun DetailCastGridSection(
    detail: AnimeDetail,
    onPersonClick: (TmdbPerson) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.wb
    val allCast = remember(detail.extras.cast, detail.infoFields) {
        resolveDetailCast(detail)
    }
    if (allCast.isEmpty()) return

    val visibleCast = remember(allCast) { allCast.take(CAST_PREVIEW_LIMIT) }
    val hasMoreCast = allCast.size > CAST_PREVIEW_LIMIT
    var showFullCast by remember(detail.key) { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.detail_cast),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                ),
                color = tokens.colors.textPrimary,
            )

            if (hasMoreCast) {
                val chevronInteraction = rememberFocusInteraction()
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .adaptiveFocus(chevronInteraction, CircleShape, scale = false)
                        .cinemaPressScale(chevronInteraction)
                        .clip(CircleShape)
                        .border(1.dp, tokens.colors.borderDefault, CircleShape)
                        .clickable(
                            interactionSource = chevronInteraction,
                            indication = LocalIndication.current,
                            onClick = { showFullCast = true },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = stringResource(R.string.detail_see_all_cast),
                        tint = tokens.colors.textSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        visibleCast.chunked(2).forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                pair.forEach { person ->
                    PersonCreditTile(
                        person = person,
                        onClick = { onPersonClick(person) },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }

        Spacer(Modifier.height(2.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.5.dp)
                .background(tokens.colors.borderSubtle),
        )
    }

    if (showFullCast) {
        FullCastBottomSheet(
            cast = allCast,
            onDismiss = { showFullCast = false },
            onSelectPerson = { person ->
                showFullCast = false
                onPersonClick(person)
            },
        )
    }
}

@Composable
private fun PersonCreditTile(
    person: TmdbPerson,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()
    val tileShape = RoundedCornerShape(12.dp)
    Row(
        modifier = modifier
            .adaptiveFocus(interaction, tileShape, scale = false)
            .cinemaPressScale(interaction)
            .clip(tileShape)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        PersonAvatar(
            name = person.name,
            profileUrl = person.profileUrl,
            size = 44.dp,
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Text(
                text = person.name,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                color = tokens.colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (person.role.isNotBlank()) {
                Text(
                    text = person.role,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                    color = tokens.colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FullCastBottomSheet(
    cast: List<TmdbPerson>,
    onDismiss: () -> Unit,
    onSelectPerson: (TmdbPerson) -> Unit,
) {
    val tokens = MaterialTheme.wb
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = tokens.colors.surface,
        contentColor = tokens.colors.textPrimary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.detail_full_cast_title, cast.size),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = tokens.colors.textPrimary,
                )
                val closeInteraction = rememberFocusInteraction()
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .adaptiveFocus(closeInteraction, CircleShape, scale = false)
                        .clip(CircleShape)
                        .background(tokens.colors.surfaceContainerHigh)
                        .clickable(
                            interactionSource = closeInteraction,
                            indication = LocalIndication.current,
                            onClick = onDismiss,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = null,
                        tint = tokens.colors.textPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 156.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp),
            ) {
                gridItems(
                    items = cast,
                    key = { person ->
                        if (person.id > 0) "id:${person.id}" else "name:${person.name}:${person.role}"
                    },
                ) { person ->
                    PersonCreditTile(
                        person = person,
                        onClick = { onSelectPerson(person) },
                    )
                }
            }
        }
    }
}

@Composable
private fun PersonAvatar(
    name: String,
    profileUrl: String?,
    size: Dp,
) {
    val tokens = MaterialTheme.wb
    if (!profileUrl.isNullOrBlank()) {
        WbAsyncImage(
            url = profileUrl,
            contentDescription = name,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(tokens.colors.surfaceContainerHigh),
        )
    } else {
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(tokens.colors.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = name.take(1).uppercase(),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = tokens.colors.textPrimary,
            )
        }
    }
}

/**
 * Floating Liquid Glass header that melts in smoothly as the hero logo docks into the top bar.
 */
@Composable
fun DetailFloatingHeader(
    detail: AnimeDetail,
    progress: Float,
    inWatchlist: Boolean,
    onBack: () -> Unit,
    onToggleWatchlist: () -> Unit,
    modifier: Modifier = Modifier,
    hideLogoImage: Boolean = false,
) {
    val tokens = MaterialTheme.wb
    val reduceMotion = LocalReduceMotion.current
    val animated by animateFloatAsState(
        targetValue = progress,
        animationSpec = WbMotion.orSnap(reduceMotion, WbMotion.fastEffects()),
        label = "headerProgress",
    )

    if (animated <= 0.01f) return

    Column(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                alpha = animated
                if (!reduceMotion) {
                    translationY = (1f - animated) * -12.dp.toPx()
                }
            }
            .background(tokens.colors.background.copy(alpha = 0.96f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(start = 10.dp, end = 10.dp, top = 6.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            WbBackButton(
                onClick = onBack,
                size = WbOverlayButtonSize,
                frameless = true,
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (!detail.logoUrl.isNullOrBlank()) {
                    DetailTitleLogo(
                        url = detail.logoUrl,
                        contentDescription = detail.title,
                        maxWidth = 200.dp,
                        wideMaxHeight = 30.dp,
                        tallMaxHeight = 38.dp,
                        alignment = Alignment.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    Text(
                        text = detail.title,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = tokens.colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            DetailHeaderActionButton(
                icon = if (inWatchlist) Icons.Rounded.BookmarkAdded else Icons.Outlined.BookmarkAdd,
                active = inWatchlist,
                onClick = onToggleWatchlist,
                frameless = true,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.5.dp)
                .background(tokens.colors.borderSubtle),
        )
    }
}

/**
 * Netflix / Apple TV Detail Action Bar:
 *  - On phones (`!compactButtons`): full-width luminous white Play/Resume stadium pill
 *    above a balanced horizontal row of circular `48.dp` Liquid Glass secondary controls.
 *  - On wide/TV (`compactButtons`): inline horizontal Play pill + circular `48.dp` glass controls.
 */
@Composable
fun DetailActionButtons(
    playLabel: String,
    enabled: Boolean,
    watched: Boolean,
    inWatchlist: Boolean,
    onPlay: () -> Unit,
    onToggleWatched: () -> Unit,
    onToggleWatchlist: () -> Unit,
    onOpenInBrowser: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    isTablet: Boolean = false,
    compactButtons: Boolean = false,
    downloadSlot: (@Composable () -> Unit)? = null,
) {
    val tokens = MaterialTheme.wb
    val tileSize = if (isTablet) 52.dp else 48.dp
    val pillShape = RoundedCornerShape(999.dp)

    if (!enabled) {
        Box(
            modifier = modifier
                .widthIn(max = if (isTablet) 540.dp else 440.dp)
                .fillMaxWidth()
                .height(50.dp)
                .clip(pillShape)
                .background(tokens.colors.surfaceContainerLow),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "No episodes",
                style = MaterialTheme.typography.titleSmall,
                color = tokens.colors.textSecondary,
            )
        }
        return
    }

    if (compactButtons) {
        Row(
            modifier = modifier.wrapContentWidth(Alignment.Start),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WbPillButton(
                label = playLabel,
                onClick = onPlay,
                shadowElevation = 12.dp,
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = tokens.colors.heroOnPrimaryCta,
                        modifier = Modifier.size(24.dp),
                    )
                },
                modifier = Modifier.widthIn(min = 188.dp),
            )

            downloadSlot?.invoke()

            DetailIconActionTile(
                icon = if (watched) Icons.Rounded.CheckCircle else Icons.Outlined.CheckCircleOutline,
                contentDescription = stringResource(R.string.library_watched),
                active = watched,
                size = tileSize,
                onClick = onToggleWatched,
            )

            DetailIconActionTile(
                icon = if (inWatchlist) Icons.Rounded.BookmarkAdded else Icons.Outlined.BookmarkAdd,
                contentDescription = stringResource(R.string.section_my_list),
                active = inWatchlist,
                size = tileSize,
                onClick = onToggleWatchlist,
            )

            onOpenInBrowser?.let { openSite ->
                DetailIconActionTile(
                    icon = Icons.Rounded.Language,
                    contentDescription = stringResource(R.string.source_open_webview),
                    active = false,
                    size = tileSize,
                    onClick = openSite,
                )
            }
        }
    } else {
        Row(
            modifier = modifier
                .widthIn(max = 480.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            WbPillButton(
                label = playLabel,
                onClick = onPlay,
                shadowElevation = 12.dp,
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = tokens.colors.heroOnPrimaryCta,
                        modifier = Modifier.size(22.dp),
                    )
                },
                modifier = Modifier.weight(1f).height(50.dp),
            )

            DetailIconActionTile(
                icon = if (inWatchlist) Icons.Rounded.BookmarkAdded else Icons.Outlined.BookmarkAdd,
                contentDescription = stringResource(R.string.section_my_list),
                active = inWatchlist,
                size = tileSize,
                onClick = onToggleWatchlist,
            )

            DetailIconActionTile(
                icon = if (watched) Icons.Rounded.CheckCircle else Icons.Outlined.CheckCircleOutline,
                contentDescription = stringResource(R.string.library_watched),
                active = watched,
                size = tileSize,
                onClick = onToggleWatched,
            )

            downloadSlot?.invoke()

            onOpenInBrowser?.let { openSite ->
                DetailIconActionTile(
                    icon = Icons.Rounded.Language,
                    contentDescription = stringResource(R.string.source_open_webview),
                    active = false,
                    size = tileSize,
                    onClick = openSite,
                )
            }
        }
    }
}

@Composable
private fun DetailIconActionTile(
    icon: ImageVector,
    contentDescription: String?,
    active: Boolean,
    size: Dp,
    onClick: () -> Unit,
) {
    val tokens = MaterialTheme.wb
    val reduceMotion = LocalReduceMotion.current
    val interaction = rememberFocusInteraction()

    val tint by animateColorAsState(
        targetValue = if (active) tokens.colors.accent else tokens.colors.textPrimary,
        animationSpec = WbMotion.orSnap(reduceMotion, WbMotion.fastEffects()),
        label = "detailActionTint",
    )

    Box(
        modifier = Modifier
            .size(size)
            .adaptiveFocus(interaction, CircleShape, scale = false)
            .cinemaPressScale(interaction)
            .clip(CircleShape)
            .background(
                if (active) tokens.colors.accent.copy(alpha = 0.14f)
                else tokens.colors.surfaceContainerLow.copy(alpha = 0.78f),
            )
            .border(
                width = 1.dp,
                color = if (active) tokens.colors.accent.copy(alpha = 0.65f)
                else tokens.colors.borderDefault,
                shape = CircleShape,
            )
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(21.dp),
        )
    }
}

@Composable
private fun DetailHeaderActionButton(
    icon: ImageVector,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    frameless: Boolean = false,
) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()

    Box(
        modifier = modifier
            .size(WbOverlayButtonSize)
            .adaptiveFocus(interaction, CircleShape, scale = false)
            .cinemaPressScale(interaction)
            .clip(CircleShape)
            .then(
                if (frameless) {
                    Modifier
                } else {
                    Modifier
                        .background(
                            if (active) tokens.colors.accent.copy(alpha = 0.14f)
                            else tokens.colors.surfaceContainerLow.copy(alpha = 0.78f),
                        )
                        .border(
                            width = 1.dp,
                            color = if (active) tokens.colors.accent.copy(alpha = 0.65f)
                            else tokens.colors.borderDefault,
                            shape = CircleShape,
                        )
                },
            )
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = stringResource(R.string.section_my_list),
            tint = if (active) tokens.colors.accent else tokens.colors.textPrimary,
            modifier = Modifier.size(22.dp),
        )
    }
}

/**
 * Clean editorial metadata strip, containerless synopsis, studio plates, tonal 2-column info grid,
 * and database link chips.
 */
@Composable
fun DetailMetaInfo(
    detail: AnimeDetail,
    modifier: Modifier = Modifier,
    sourceIcon: android.graphics.drawable.Drawable? = null,
) {
    val tokens = MaterialTheme.wb
    val type = MaterialTheme.wbType
    var expanded by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = WbMotion.defaultSpatial()),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Inline editorial metadata & ratings (no boxed card clutter)
        FlowRow(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            if (detail.sourceName.isNotBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (sourceIcon != null) {
                        ExtensionIcon(
                            drawable = sourceIcon,
                            iconUrl = null,
                            modifier = Modifier
                                .size(SOURCE_ICON_SIZE)
                                .clip(RoundedCornerShape(5.dp)),
                        )
                    }
                    Text(
                        text = detail.sourceName,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = tokens.colors.textPrimary,
                    )
                }
            }

            detail.rating.takeIf { it > 0.0 }?.let { rating ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Star,
                        contentDescription = null,
                        tint = tokens.colors.warning,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = "%.1f".format(rating),
                        style = type.tabularSm,
                        fontWeight = FontWeight.Bold,
                        color = tokens.colors.textPrimary,
                    )
                    Text(
                        text = "TMDB",
                        fontSize = 10.sp,
                        lineHeight = 12.sp,
                        color = TMDB_BLUE,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            detail.extras.ratings.forEach { rating ->
                ExternalRatingInline(rating)
            }

            val extraParts = detail.metaLine
                .split("·", "•")
                .map { it.trim() }
                .filter { part ->
                    part.isNotBlank() &&
                        part != detail.year &&
                        !part.contains("episode", ignoreCase = true)
                }
                .take(2)
            if (extraParts.isNotEmpty()) {
                Text(
                    text = extraParts.joinToString(" · "),
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.colors.textSecondary,
                )
            }
        }

        if (detail.sourceStarRating.isNotBlank()) {
            Text(
                text = detail.sourceStarRating,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = tokens.colors.warning,
                maxLines = 1,
            )
        }

        // Airy containerless editorial synopsis
        if (detail.description.isNotBlank()) {
            var overflows by remember(detail.description) { mutableStateOf(false) }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(animationSpec = WbMotion.defaultSpatial()),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = detail.description,
                    style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp),
                    color = tokens.colors.textSecondary,
                    maxLines = if (expanded) Int.MAX_VALUE else 4,
                    overflow = TextOverflow.Ellipsis,
                    onTextLayout = { layout ->
                        if (!expanded) overflows = layout.hasVisualOverflow
                    },
                )
                if (overflows || expanded) {
                    Text(
                        text = if (expanded) "Show less" else "More",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = tokens.colors.textPrimary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { expanded = !expanded }
                            .padding(vertical = 4.dp),
                    )
                }
            }
        }

        if (detail.studios.any { it.logoUrl != null }) {
            MobileStudioCredits(studios = detail.studios)
        }

        if (detail.infoFields.isNotEmpty()) {
            InfoFieldGrid(fields = detail.infoFields.take(MAX_INFO_FIELDS))
        }

        if (detail.infoLinks.isNotEmpty()) {
            InfoLinkRow(links = detail.infoLinks)
        }
    }
}

@Composable
internal fun MobileStudioCredits(
    studios: List<Studio>,
    onStudioClick: ((Studio) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val logoStudios = remember(studios) {
        studios.filter { !it.logoUrl.isNullOrBlank() }.take(MAX_STUDIO_LOGOS)
    }
    if (logoStudios.isEmpty()) return

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        DetailSectionTitle(title = "Studios")

        StudioLogoRow(
            studios = logoStudios,
            logoHeight = STUDIO_LOGO_HEIGHT,
            onStudioClick = onStudioClick,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
internal fun StudioLogoRow(
    studios: List<Studio>,
    modifier: Modifier = Modifier,
    logoHeight: Dp = STUDIO_LOGO_HEIGHT,
    maxItems: Int = MAX_STUDIO_LOGOS,
    singleLine: Boolean = false,
    onStudioClick: ((Studio) -> Unit)? = null,
) {
    val tokens = MaterialTheme.wb
    val context = LocalContext.current
    val tint = remember(tokens.colors.textPrimary) {
        ColorFilter.tint(tokens.colors.textPrimary.copy(alpha = 0.88f))
    }
    val validStudios = remember(studios, maxItems) {
        studios.filter { !it.logoUrl.isNullOrBlank() }.take(maxItems)
    }
    if (validStudios.isEmpty()) return

    val itemShape = RoundedCornerShape(10.dp)
    val studioItem: @Composable (Studio) -> Unit = { studio ->
        val url = studio.logoUrl.orEmpty()
        val request = remember(context, url) {
            ImageRequest.Builder(context)
                .data(url)
                .memoryCacheKey("$url#studio-trim")
                .diskCacheKey(url)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .transformations(TrimTransparentLogoTransformation)
                .crossfade(200)
                .build()
        }
        val itemModifier = if (onStudioClick != null) {
            val interaction = rememberFocusInteraction()
            Modifier
                .adaptiveTextFocus(interaction, itemShape)
                .cinemaPressScale(interaction)
                .clip(itemShape)
                .clickable(
                    interactionSource = interaction,
                    indication = LocalIndication.current,
                    onClick = { onStudioClick(studio) },
                )
                .padding(horizontal = 8.dp, vertical = 6.dp)
        } else {
            Modifier
        }
        Box(
            modifier = itemModifier,
            contentAlignment = Alignment.Center,
        ) {
            AsyncImage(
                model = request,
                contentDescription = studio.name,
                contentScale = ContentScale.Fit,
                colorFilter = tint,
                modifier = Modifier
                    .height(logoHeight)
                    .widthIn(max = if (singleLine) 144.dp else 152.dp),
            )
        }
    }

    if (singleLine) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = modifier,
        ) {
            validStudios.forEach { studioItem(it) }
        }
    } else {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
            modifier = modifier,
        ) {
            validStudios.forEach { studioItem(it) }
        }
    }
}

@Composable
private fun InfoFieldGrid(fields: List<Pair<String, String>>) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        fields.chunked(2).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                row.forEach { (label, value) ->
                    InfoFieldRow(
                        label = label,
                        value = value,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun InfoFieldRow(label: String, value: String, modifier: Modifier = Modifier) {
    val tokens = MaterialTheme.wb
    val tileShape = RoundedCornerShape(12.dp)

    Column(
        modifier = modifier
            .clip(tileShape)
            .background(tokens.colors.surfaceContainerLow)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(
            text = label.uppercase(),
            fontSize = 9.5.sp,
            lineHeight = 12.sp,
            letterSpacing = 0.8.sp,
            fontWeight = FontWeight.Bold,
            color = tokens.colors.textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            color = tokens.colors.textPrimary,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun InfoLinkRow(links: List<Pair<String, String>>) {
    val tokens = MaterialTheme.wb
    val context = LocalContext.current
    val chipShape = RoundedCornerShape(999.dp)

    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.horizontalScroll(rememberScrollState()),
    ) {
        links.take(MAX_INFO_LINKS).forEach { (label, url) ->
            Row(
                modifier = Modifier
                    .clip(chipShape)
                    .background(tokens.colors.surfaceContainerHigh)
                    .clickable {
                        if (!context.openInBrowser(url)) {
                            Toast.makeText(
                                context,
                                context.getString(R.string.source_open_site_failed),
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    }
                    .padding(horizontal = 13.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Link,
                    contentDescription = null,
                    tint = tokens.colors.accent,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium,
                    color = tokens.colors.textPrimary,
                    maxLines = 1,
                )
            }
        }
    }
}

private const val MAX_INFO_LINKS = 6
private val SOURCE_ICON_SIZE = 18.dp
private val STUDIO_LOGO_HEIGHT = 38.dp
private const val MAX_STUDIO_LOGOS = 12
private const val MAX_INFO_FIELDS = 6
private val TMDB_BLUE = Color(0xFF01B4E4)

@Composable
private fun ExternalRatingInline(rating: ExternalRating) {
    val tokens = MaterialTheme.wb
    val type = MaterialTheme.wbType
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Image(
            painter = painterResource(rating.state.tomatoDrawable()),
            contentDescription = rating.source.label,
            modifier = Modifier.size(RATING_ICON_SIZE),
        )
        Text(
            text = rating.display,
            style = type.tabularSm,
            fontWeight = FontWeight.Bold,
            color = tokens.colors.textPrimary,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@DrawableRes
internal fun TomatoState.tomatoDrawable(): Int = when (this) {
    TomatoState.FRESH -> R.drawable.rt_fresh
    TomatoState.ROTTEN -> R.drawable.rt_rotten
    TomatoState.CERTIFIED_FRESH -> R.drawable.rt_certified_fresh
    TomatoState.AUDIENCE_FRESH -> R.drawable.rt_audience_fresh
    TomatoState.AUDIENCE_SPILLED -> R.drawable.rt_audience_spilled
    TomatoState.NONE -> R.drawable.rt_none
}

private val RATING_ICON_SIZE = 15.dp

/** Clean editorial section title without vertical accent bars or boxed count pills. */
@Composable
fun DetailSectionTitle(
    title: String,
    modifier: Modifier = Modifier,
    isTablet: Boolean = false,
    badge: String? = null,
) {
    val tokens = MaterialTheme.wb

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge.copy(
                fontSize = if (isTablet) 22.sp else 20.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.3).sp,
            ),
            color = tokens.colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        badge?.takeIf { it.isNotBlank() }?.let { countText ->
            Text(
                text = countText,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = tokens.colors.textMuted,
            )
        }
    }
}
