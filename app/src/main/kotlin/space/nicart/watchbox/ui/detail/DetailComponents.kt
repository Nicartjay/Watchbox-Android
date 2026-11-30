package space.nicart.watchbox.ui.detail

import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.CheckCircleOutline
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.util.UnstableApi
import space.nicart.watchbox.R
import space.nicart.watchbox.core.ui.adaptiveFocus
import space.nicart.watchbox.core.ui.rememberFocusInteraction
import space.nicart.watchbox.core.ui.wb
import space.nicart.watchbox.data.remote.ExternalRating
import space.nicart.watchbox.data.remote.TomatoState
import space.nicart.watchbox.data.remote.Trailer
import space.nicart.watchbox.domain.AnimeDetail
import space.nicart.watchbox.domain.Studio
import space.nicart.watchbox.ui.components.WbAsyncImage
import space.nicart.watchbox.ui.components.WbBackButton
import space.nicart.watchbox.ui.components.WbOverlayButtonSize
import space.nicart.watchbox.ui.components.openInBrowser
import space.nicart.watchbox.ui.extensions.ExtensionIcon

/**
 * Detail-screen building blocks — cinema-grade soft-rounded rectangle aesthetic.
 */

/**
 * Hero height: phones use portrait proportions (`width * 1.33`, clamped 420..760dp);
 * unfolded foldables (>= 600dp) and tablets switch to balanced wide backdrop proportions.
 */
fun detailHeroHeight(maxWidth: Dp, isTablet: Boolean): Dp = if (isTablet || maxWidth >= 600.dp) {
    (maxWidth.value * 0.48f).dp.coerceIn(340.dp, 460.dp)
} else {
    (maxWidth.value * 1.33f).dp.coerceIn(420.dp, 760.dp)
}

/**
 * Stacked cinema hero for phones and unfolded medium screens: full-bleed parallax
 * artwork/trailer, top & bottom vignettes, logo/title, and frosted genre tags.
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
    trailer: Trailer? = null,
    trailerMuted: Boolean = true,
    onTrailerFirstFrame: () -> Unit = {},
    hideLogoImage: Boolean = false,
    onLogoPositioned: ((LayoutCoordinates) -> Unit)? = null,
) {
    val tokens = MaterialTheme.wb
    val background = MaterialTheme.colorScheme.background
    val horizontalPadding = if (isTablet) 32.dp else 18.dp

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(heroHeight)
            .clipToBounds(),
    ) {
        WbAsyncImage(
            url = detail.heroImage,
            contentDescription = detail.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = 1.08f
                    scaleY = 1.08f
                    translationY = scrollOffset * 0.5f
                },
        )

        HeroTrailerLayer(
            trailer = trailer,
            enabled = true,
            modifier = Modifier.fillMaxSize(),
            videoModifier = Modifier.graphicsLayer {
                scaleX = 1.08f
                scaleY = 1.08f
                translationY = scrollOffset * 0.5f
            },
            muted = trailerMuted,
            onFirstFrame = onTrailerFirstFrame,
        )

        // Subtle top vignette protects status bar + Back/Mute buttons.
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(110.dp)
                .background(
                    Brush.verticalGradient(
                        0.0f to background.copy(alpha = 0.68f),
                        0.6f to background.copy(alpha = 0.24f),
                        1.0f to Color.Transparent,
                    ),
                ),
        )

        // Deep 7-stop bottom fade scaled safely to heroHeight so foldables never clip/overflow.
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height((heroHeight * 0.78f).coerceAtMost(if (isTablet) 360.dp else 320.dp))
                .background(
                    Brush.verticalGradient(
                        0.00f to Color.Transparent,
                        0.16f to background.copy(alpha = 0.06f),
                        0.32f to background.copy(alpha = 0.18f),
                        0.50f to background.copy(alpha = 0.42f),
                        0.68f to background.copy(alpha = 0.70f),
                        0.85f to background.copy(alpha = 0.90f),
                        1.00f to background,
                    ),
                ),
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = horizontalPadding)
                .padding(bottom = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (detail.logoUrl != null) {
                val logoModifier = Modifier
                    .fillMaxWidth(if (isTablet) 0.56f else 0.68f)
                    .widthIn(max = contentMaxWidth)
                    .height(if (isTablet) 76.dp else 84.dp)
                    .onGloballyPositioned { onLogoPositioned?.invoke(it) }

                if (hideLogoImage) {
                    // Slot reserved for the shared morphing logo overlay so layout never shifts.
                    Box(modifier = logoModifier)
                } else {
                    WbAsyncImage(
                        url = detail.logoUrl,
                        contentDescription = detail.title,
                        contentScale = ContentScale.Fit,
                        transparentPlaceholder = true,
                        modifier = logoModifier,
                    )
                }
            } else {
                Text(
                    text = detail.title,
                    style = if (isTablet) {
                        MaterialTheme.typography.displaySmall
                    } else {
                        MaterialTheme.typography.headlineLarge
                    },
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-0.5).sp,
                    color = tokens.colors.textPrimary,
                    textAlign = TextAlign.Center,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = contentMaxWidth),
                )
            }

            if (detail.genres.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                val tagShape = RoundedCornerShape(7.dp)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    detail.genres.take(4).forEach { genre ->
                        Box(
                            modifier = Modifier
                                .clip(tagShape)
                                .background(Color.Black.copy(alpha = 0.52f))
                                .border(1.dp, Color.White.copy(alpha = 0.16f), tagShape)
                                .padding(horizontal = 9.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = genre,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = tokens.colors.textPrimary.copy(alpha = 0.90f),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Collapsed floating header that fades in smoothly with a vertical gradient fade once
 * the hero scrolls away.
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
    val animated by animateFloatAsState(
        targetValue = progress,
        animationSpec = tween(
            durationMillis = if (progress > 0f) 150 else 100,
            easing = LinearOutSlowInEasing,
        ),
        label = "headerProgress",
    )

    if (animated <= 0.01f) return

    Box(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                alpha = animated
                translationY = (1f - animated) * -16.dp.toPx()
            }
            .background(
                Brush.verticalGradient(
                    0.0f to tokens.colors.background.copy(alpha = 0.92f * animated),
                    0.65f to tokens.colors.background.copy(alpha = 0.62f * animated),
                    1.0f to Color.Transparent,
                ),
            )
            .statusBarsPadding()
            .padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 20.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            WbBackButton(
                onClick = onBack,
                size = WbOverlayButtonSize,
                background = Color.Black.copy(alpha = 0.52f),
            )

            if (detail.logoUrl != null) {
                if (hideLogoImage) {
                    Spacer(
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .padding(horizontal = 12.dp),
                    )
                } else {
                    WbAsyncImage(
                        url = detail.logoUrl,
                        contentDescription = detail.title,
                        contentScale = ContentScale.Fit,
                        transparentPlaceholder = true,
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .padding(horizontal = 12.dp),
                    )
                }
            } else {
                Text(
                    text = detail.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = tokens.colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 12.dp),
                )
            }

            DetailHeaderActionButton(
                icon = if (inWatchlist) Icons.Filled.Check else Icons.Filled.Add,
                active = inWatchlist,
                onClick = onToggleWatchlist,
            )
        }
    }
}

/**
 * Primary action bar: soft-rounded accent Play/Resume button paired with immediately
 * accessible My List, Watched, optional Download, and optional Open-in-Browser tiles.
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
    val buttonHeight = if (isTablet) 52.dp else 48.dp
    val buttonShape = RoundedCornerShape(12.dp)
    val playInteraction = rememberFocusInteraction()

    if (!enabled) {
        Box(
            modifier = modifier
                .widthIn(max = if (isTablet) 540.dp else 440.dp)
                .fillMaxWidth()
                .height(buttonHeight)
                .clip(buttonShape)
                .background(tokens.colors.surfaceCard)
                .border(1.dp, tokens.colors.borderSubtle, buttonShape),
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

    Row(
        modifier = modifier
            .then(
                if (compactButtons) {
                    Modifier.wrapContentWidth(Alignment.Start)
                } else {
                    Modifier
                        .widthIn(max = if (isTablet) 540.dp else 460.dp)
                        .fillMaxWidth()
                },
            )
            .height(buttonHeight),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Primary accent Play/Resume button
        Surface(
            modifier = Modifier
                .then(
                    if (compactButtons) {
                        Modifier.widthIn(min = 190.dp)
                    } else {
                        Modifier.weight(1f)
                    },
                )
                .height(buttonHeight)
                .adaptiveFocus(
                    playInteraction,
                    buttonShape,
                    scale = false,
                    borderColor = Color.White,
                ),
            shape = buttonShape,
            color = tokens.colors.accent,
            contentColor = tokens.colors.onAccent,
            interactionSource = playInteraction,
            onClick = onPlay,
        ) {
            Row(
                modifier = if (compactButtons) {
                    Modifier
                        .fillMaxHeight()
                        .padding(horizontal = 26.dp)
                } else {
                    Modifier.fillMaxSize()
                },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(if (isTablet) 24.dp else 22.dp),
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    text = playLabel,
                    style = if (isTablet) {
                        MaterialTheme.typography.titleMedium
                    } else {
                        MaterialTheme.typography.titleSmall
                    },
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            }
        }

        // My List toggle — always one tap away
        DetailIconActionTile(
            icon = if (inWatchlist) Icons.Filled.Check else Icons.Filled.Add,
            active = inWatchlist,
            size = buttonHeight,
            onClick = onToggleWatchlist,
        )

        // Watched toggle — always one tap away
        DetailIconActionTile(
            icon = if (watched) Icons.Rounded.CheckCircle else Icons.Outlined.CheckCircleOutline,
            active = watched,
            size = buttonHeight,
            onClick = onToggleWatched,
        )

        // Movie download button (when applicable)
        if (downloadSlot != null) {
            downloadSlot()
        }

        // Open on source website (when HTTP URL is available)
        if (onOpenInBrowser != null) {
            DetailIconActionTile(
                icon = Icons.Rounded.Language,
                active = false,
                size = buttonHeight,
                onClick = onOpenInBrowser,
            )
        }
    }
}

@Composable
private fun DetailIconActionTile(
    icon: ImageVector,
    active: Boolean,
    size: Dp,
    onClick: () -> Unit,
) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()
    val tileShape = RoundedCornerShape(12.dp)

    val bg by animateColorAsState(
        targetValue = if (active) {
            tokens.colors.accent.copy(alpha = 0.20f)
        } else {
            tokens.colors.surfaceCard.copy(alpha = 0.90f)
        },
        animationSpec = tween(160),
        label = "detailActionBg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (active) {
            tokens.colors.accent.copy(alpha = 0.48f)
        } else {
            tokens.colors.borderSubtle
        },
        animationSpec = tween(160),
        label = "detailActionBorder",
    )
    val tint by animateColorAsState(
        targetValue = if (active) tokens.colors.accent else tokens.colors.textPrimary,
        animationSpec = tween(160),
        label = "detailActionTint",
    )

    Box(
        modifier = Modifier
            .size(size)
            .adaptiveFocus(interaction, tileShape, scale = false)
            .clip(tileShape)
            .background(bg)
            .border(1.dp, borderColor, tileShape)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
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
) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = modifier
            .size(WbOverlayButtonSize)
            .adaptiveFocus(interaction, shape, scale = false)
            .clip(shape)
            .background(
                if (active) tokens.colors.accent else Color.Black.copy(alpha = 0.52f),
            )
            .border(
                width = 1.dp,
                color = if (active) tokens.colors.accent else Color.White.copy(alpha = 0.16f),
                shape = shape,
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
            contentDescription = null,
            tint = if (active) tokens.colors.onAccent else tokens.colors.textPrimary,
            modifier = Modifier.size(21.dp),
        )
    }
}

/**
 * Structured metadata strip, framed synopsis card, studio plates, 2-column fact tiles,
 * and database link chips.
 */
@Composable
fun DetailMetaInfo(
    detail: AnimeDetail,
    modifier: Modifier = Modifier,
    sourceIcon: android.graphics.drawable.Drawable? = null,
) {
    val tokens = MaterialTheme.wb
    var expanded by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Quick-scan badge strip: source, TMDB rating, external ratings, year, episodes/type
        FlowRow(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            if (detail.sourceName.isNotBlank()) {
                val shape = RoundedCornerShape(8.dp)
                Row(
                    modifier = Modifier
                        .clip(shape)
                        .background(tokens.colors.surfaceCard)
                        .border(1.dp, tokens.colors.borderSubtle, shape)
                        .padding(horizontal = 9.dp, vertical = 5.dp),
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
                        fontWeight = FontWeight.SemiBold,
                        color = tokens.colors.textPrimary,
                    )
                }
            }

            detail.rating.takeIf { it > 0.0 }?.let { rating ->
                val shape = RoundedCornerShape(8.dp)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier
                        .width(IntrinsicSize.Max)
                        .clip(shape)
                        .background(tokens.colors.warning.copy(alpha = 0.14f))
                        .border(1.dp, tokens.colors.warning.copy(alpha = 0.36f), shape)
                        .padding(horizontal = 9.dp, vertical = 5.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Star,
                        contentDescription = null,
                        tint = tokens.colors.warning,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = "%.1f".format(rating),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = tokens.colors.warning,
                        maxLines = 1,
                        softWrap = false,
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
                ExternalRatingChip(rating)
            }

            detail.year?.takeIf { it.isNotBlank() }?.let { year ->
                DetailMetaFactTag(
                    label = year,
                    icon = Icons.Rounded.CalendarMonth,
                )
            }

            DetailMetaFactTag(
                label = if (detail.isMovie) {
                    stringResource(R.string.hero_type_movie)
                } else {
                    "${detail.episodes.size} eps"
                },
                icon = Icons.Rounded.Tv,
            )

            detail.metaLine
                .split("·", "•")
                .map { it.trim() }
                .filter { part ->
                    part.isNotBlank() &&
                        part != detail.year &&
                        !part.contains("episode", ignoreCase = true)
                }
                .take(2)
                .forEach { part ->
                    DetailMetaFactTag(label = part)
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

        // Framed Synopsis Card
        if (detail.description.isNotBlank()) {
            val cardShape = RoundedCornerShape(14.dp)
            var overflows by remember(detail.description) { mutableStateOf(false) }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(cardShape)
                    .background(tokens.colors.surfaceCard)
                    .border(1.dp, tokens.colors.borderSubtle, cardShape)
                    .padding(14.dp)
                    .animateContentSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "SYNOPSIS",
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                    letterSpacing = 0.9.sp,
                    fontWeight = FontWeight.Bold,
                    color = tokens.colors.textMuted,
                )
                Text(
                    text = detail.description,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        lineHeight = 22.sp,
                    ),
                    color = tokens.colors.textSecondary,
                    maxLines = if (expanded) Int.MAX_VALUE else 4,
                    overflow = TextOverflow.Ellipsis,
                    onTextLayout = { layout ->
                        if (!expanded) overflows = layout.hasVisualOverflow
                    },
                )
                if (overflows || expanded) {
                    Text(
                        text = if (expanded) "Show less" else "Read more",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = tokens.colors.accent,
                        modifier = Modifier.clickable { expanded = !expanded },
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
private fun DetailMetaFactTag(
    label: String,
    icon: ImageVector? = null,
) {
    val tokens = MaterialTheme.wb
    val shape = RoundedCornerShape(8.dp)
    Row(
        modifier = Modifier
            .clip(shape)
            .background(tokens.colors.surfaceCard)
            .border(1.dp, tokens.colors.borderSubtle, shape)
            .padding(horizontal = 9.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tokens.colors.textMuted,
                modifier = Modifier.size(13.dp),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = tokens.colors.textSecondary,
            maxLines = 1,
        )
    }
}

/**
 * Clean containerless studio credits strip for Mobile detail pages: subtle "STUDIOS"
 * eyebrow label above naturally-proportioned monochrome logos separated by thin hairlines.
 */
@Composable
private fun MobileStudioCredits(
    studios: List<Studio>,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.wb
    val validStudios = remember(studios) {
        studios.filter { !it.logoUrl.isNullOrBlank() }.take(MAX_STUDIO_LOGOS)
    }
    if (validStudios.isEmpty()) return

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = "STUDIOS",
            fontSize = 10.sp,
            lineHeight = 12.sp,
            letterSpacing = 0.9.sp,
            fontWeight = FontWeight.Bold,
            color = tokens.colors.textMuted,
        )

        StudioLogoRow(
            studios = validStudios,
            logoHeight = STUDIO_LOGO_HEIGHT,
            showDividers = true,
        )
    }
}

@Composable
internal fun StudioLogoRow(
    studios: List<Studio>,
    modifier: Modifier = Modifier,
    logoHeight: Dp = STUDIO_LOGO_HEIGHT,
    showDividers: Boolean = false,
) {
    val tokens = MaterialTheme.wb
    val context = LocalContext.current
    val tint = remember(tokens.colors.textPrimary) {
        ColorFilter.tint(tokens.colors.textPrimary.copy(alpha = 0.88f))
    }
    val validStudios = remember(studios) {
        studios.filter { !it.logoUrl.isNullOrBlank() }.take(MAX_STUDIO_LOGOS)
    }
    if (validStudios.isEmpty()) return

    Row(
        horizontalArrangement = Arrangement.spacedBy(if (showDividers) 14.dp else 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.horizontalScroll(rememberScrollState()),
    ) {
        validStudios.forEachIndexed { index, studio ->
            if (showDividers && index > 0) {
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(logoHeight * 0.58f)
                        .background(tokens.colors.borderSubtle),
                )
            }
            val url = studio.logoUrl.orEmpty()
            val request = remember(context, url) {
                ImageRequest.Builder(context)
                    .data(url)
                    .memoryCacheKey(url)
                    .diskCacheKey(url)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .crossfade(200)
                    .build()
            }
            // Rendered directly with ContentScale.Fit (no fillMaxSize Box wrapper) so each
            // studio logo takes its true intrinsic aspect ratio with zero awkward gaps.
            AsyncImage(
                model = request,
                contentDescription = studio.name,
                contentScale = ContentScale.Fit,
                colorFilter = tint,
                modifier = Modifier
                    .height(logoHeight)
                    .widthIn(max = if (showDividers) 104.dp else 132.dp),
            )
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
    val tileShape = RoundedCornerShape(10.dp)

    Column(
        modifier = modifier
            .clip(tileShape)
            .background(tokens.colors.surfaceCard)
            .border(1.dp, tokens.colors.borderSubtle, tileShape)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label.uppercase(),
            fontSize = 9.5.sp,
            lineHeight = 12.sp,
            letterSpacing = 0.7.sp,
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
    val chipShape = RoundedCornerShape(9.dp)

    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.horizontalScroll(rememberScrollState()),
    ) {
        links.take(MAX_INFO_LINKS).forEach { (label, url) ->
            Row(
                modifier = Modifier
                    .clip(chipShape)
                    .background(tokens.colors.surfaceCard)
                    .border(1.dp, tokens.colors.borderSubtle, chipShape)
                    .clickable {
                        if (!context.openInBrowser(url)) {
                            Toast.makeText(
                                context,
                                context.getString(R.string.source_open_site_failed),
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    }
                    .padding(horizontal = 11.dp, vertical = 7.dp),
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
private val STUDIO_LOGO_HEIGHT = 24.dp
private const val MAX_STUDIO_LOGOS = 5
private const val MAX_INFO_FIELDS = 6
private val TMDB_BLUE = Color(0xFF01B4E4)

@Composable
private fun ExternalRatingChip(rating: ExternalRating) {
    val tokens = MaterialTheme.wb
    val shape = RoundedCornerShape(8.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier
            .width(IntrinsicSize.Max)
            .clip(shape)
            .background(tokens.colors.surfaceCard)
            .border(1.dp, tokens.colors.borderSubtle, shape)
            .padding(horizontal = 8.dp, vertical = 5.dp),
    ) {
        Image(
            painter = painterResource(rating.state.tomatoDrawable()),
            contentDescription = rating.source.label,
            modifier = Modifier.size(RATING_ICON_SIZE),
        )
        Text(
            text = rating.display,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = tokens.colors.warning,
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

/** Section title with leading accent bar matching every revamped screen. */
@Composable
fun DetailSectionTitle(
    title: String,
    modifier: Modifier = Modifier,
    isTablet: Boolean = false,
    badge: String? = null,
) {
    val tokens = MaterialTheme.wb
    val badgeShape = RoundedCornerShape(6.dp)

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .width(3.5.dp)
                .height(if (isTablet) 20.dp else 18.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(tokens.colors.accent),
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge.copy(
                fontSize = if (isTablet) 22.sp else 19.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.2).sp,
            ),
            color = tokens.colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        badge?.takeIf { it.isNotBlank() }?.let { countText ->
            Box(
                modifier = Modifier
                    .clip(badgeShape)
                    .background(tokens.colors.surfaceCard)
                    .border(1.dp, tokens.colors.borderSubtle, badgeShape)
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
    }
}
