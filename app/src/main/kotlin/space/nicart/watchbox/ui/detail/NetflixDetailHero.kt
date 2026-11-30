package space.nicart.watchbox.ui.detail

import android.graphics.drawable.Drawable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.util.UnstableApi
import space.nicart.watchbox.core.ui.wb
import space.nicart.watchbox.data.remote.Trailer
import space.nicart.watchbox.domain.AnimeDetail
import space.nicart.watchbox.ui.components.WbAsyncImage
import space.nicart.watchbox.ui.extensions.ExtensionIconSlot

/**
 * Wide cinema hero for tablets, unfolded landscape foldables, and TV: full-bleed backdrop
 * & autoplay trailer with frosted source badge, soft-rounded metadata & genre tags,
 * summary, and immediately accessible action tiles.
 */
@UnstableApi
@Composable
fun NetflixDetailHero(
    detail: AnimeDetail,
    extensionIcon: Drawable?,
    heroHeight: Dp,
    modifier: Modifier = Modifier,
    contentPadding: Dp = 48.dp,
    trailer: Trailer? = null,
    trailerMuted: Boolean = true,
    onTrailerFirstFrame: () -> Unit = {},
    chromeAlpha: Float = 1f,
    actions: (@Composable () -> Unit)? = null,
    hideLogoImage: Boolean = false,
    onLogoPositioned: ((LayoutCoordinates) -> Unit)? = null,
) {
    val tokens = MaterialTheme.wb

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(heroHeight),
    ) {
        WbAsyncImage(
            url = detail.heroImage,
            contentDescription = detail.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )

        HeroTrailerLayer(
            trailer = trailer,
            enabled = true,
            modifier = Modifier.fillMaxSize(),
            muted = trailerMuted,
            onFirstFrame = onTrailerFirstFrame,
        )

        // Left-weighted vignette protects copy while keeping the right artwork open.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .alpha(chromeAlpha)
                .background(
                    Brush.horizontalGradient(
                        0f to tokens.colors.background.copy(alpha = 0.94f),
                        0.48f to tokens.colors.background.copy(alpha = 0.68f),
                        0.86f to Color.Transparent,
                    ),
                ),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .alpha(chromeAlpha)
                .background(
                    Brush.verticalGradient(
                        0f to tokens.colors.background.copy(alpha = 0.56f),
                        0.28f to Color.Transparent,
                        0.58f to tokens.colors.background.copy(alpha = 0.48f),
                        0.82f to tokens.colors.background.copy(alpha = 0.90f),
                        1f to tokens.colors.background,
                    ),
                ),
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxHeight()
                .alpha(chromeAlpha)
                .width(TEXT_COLUMN_WIDTH)
                .padding(start = contentPadding, top = 24.dp, bottom = CONTENT_BOTTOM_INSET),
            verticalArrangement = Arrangement.Bottom,
        ) {
            SourceBadge(
                icon = extensionIcon,
                sourceName = detail.sourceName,
                isMovie = detail.isMovie,
            )

            Spacer(Modifier.height(14.dp))

            if (detail.logoUrl != null) {
                val logoModifier = Modifier
                    .fillMaxWidth(0.88f)
                    .height(LOGO_HEIGHT)
                    .onGloballyPositioned { onLogoPositioned?.invoke(it) }

                if (hideLogoImage) {
                    // Slot reserved for the shared morphing logo overlay.
                    Box(modifier = logoModifier)
                } else {
                    WbAsyncImage(
                        url = detail.logoUrl,
                        contentDescription = detail.title,
                        contentScale = ContentScale.Fit,
                        alignment = Alignment.CenterStart,
                        transparentPlaceholder = true,
                        modifier = logoModifier,
                    )
                }
            } else {
                Text(
                    text = detail.title,
                    style = MaterialTheme.typography.displayMedium,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-0.6).sp,
                    color = tokens.colors.textPrimary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 52.sp,
                )
            }

            Spacer(Modifier.height(14.dp))

            MetaRow(detail = detail)

            if (detail.genres.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                val genreShape = RoundedCornerShape(7.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    detail.genres.take(4).forEach { genre ->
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
                                color = tokens.colors.textPrimary.copy(alpha = 0.90f),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            detail.description.firstParagraph().takeIf { it.isNotBlank() }?.let { summary ->
                Spacer(Modifier.height(14.dp))
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodyLarge,
                    color = tokens.colors.textSecondary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (actions != null) {
                Spacer(Modifier.height(22.dp))
                actions()
            }
        }

        if (detail.studios.any { it.logoUrl != null }) {
            StudioLogoRow(
                studios = detail.studios,
                logoHeight = 32.dp,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .alpha(chromeAlpha)
                    .widthIn(max = 360.dp)
                    .padding(end = contentPadding, bottom = CONTENT_BOTTOM_INSET + 6.dp),
            )
        }
    }
}

@Composable
private fun SourceBadge(
    icon: Drawable?,
    sourceName: String,
    isMovie: Boolean,
) {
    val tokens = MaterialTheme.wb
    val badgeShape = RoundedCornerShape(10.dp)
    val typeShape = RoundedCornerShape(6.dp)

    Row(
        modifier = Modifier
            .clip(badgeShape)
            .background(Color.Black.copy(alpha = 0.54f))
            .border(1.dp, Color.White.copy(alpha = 0.16f), badgeShape)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        if (icon != null) {
            Box(
                modifier = Modifier
                    .size(BADGE_ICON_SIZE)
                    .clip(RoundedCornerShape(6.dp))
                    .background(tokens.colors.surfaceElevated),
                contentAlignment = Alignment.Center,
            ) {
                ExtensionIconSlot(
                    drawable = icon,
                    iconUrl = null,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        if (sourceName.isNotBlank()) {
            Text(
                text = sourceName,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = tokens.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Box(
            modifier = Modifier
                .clip(typeShape)
                .background(tokens.colors.accent.copy(alpha = 0.18f))
                .border(1.dp, tokens.colors.accent.copy(alpha = 0.38f), typeShape)
                .padding(horizontal = 7.dp, vertical = 2.dp),
        ) {
            Text(
                text = if (isMovie) "FILM" else "SERIES",
                fontSize = 10.sp,
                lineHeight = 12.sp,
                letterSpacing = 0.9.sp,
                fontWeight = FontWeight.Bold,
                color = tokens.colors.accent,
                maxLines = 1,
            )
        }
    }
}

/** Soft-rounded ratings, year, and episode count badges on one wrapping strip. */
@Composable
private fun MetaRow(detail: AnimeDetail) {
    val tokens = MaterialTheme.wb
    val tagShape = RoundedCornerShape(8.dp)

    val hasAny = detail.rating > 0.0 ||
        detail.extras.ratings.isNotEmpty() ||
        !detail.year.isNullOrBlank() ||
        !detail.isMovie
    if (!hasAny) return

    FlowRow(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        if (detail.rating > 0.0) {
            Row(
                modifier = Modifier
                    .clip(tagShape)
                    .background(tokens.colors.warning.copy(alpha = 0.15f))
                    .border(1.dp, tokens.colors.warning.copy(alpha = 0.38f), tagShape)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Star,
                    contentDescription = null,
                    tint = tokens.colors.warning,
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = "%.1f".format(detail.rating),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = tokens.colors.warning,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }

        detail.extras.ratings.forEach { rating ->
            Row(
                modifier = Modifier
                    .clip(tagShape)
                    .background(Color.Black.copy(alpha = 0.48f))
                    .border(1.dp, Color.White.copy(alpha = 0.16f), tagShape)
                    .padding(horizontal = 9.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Image(
                    painter = painterResource(rating.state.tomatoDrawable()),
                    contentDescription = rating.source.label,
                    modifier = Modifier.size(17.dp),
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

        detail.year?.takeIf { it.isNotBlank() }?.let { year ->
            Row(
                modifier = Modifier
                    .clip(tagShape)
                    .background(Color.Black.copy(alpha = 0.48f))
                    .border(1.dp, Color.White.copy(alpha = 0.16f), tagShape)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.CalendarMonth,
                    contentDescription = null,
                    tint = tokens.colors.textPrimary.copy(alpha = 0.85f),
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = year,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.colors.textPrimary.copy(alpha = 0.92f),
                    maxLines = 1,
                )
            }
        }

        if (!detail.isMovie && detail.episodes.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .clip(tagShape)
                    .background(Color.Black.copy(alpha = 0.48f))
                    .border(1.dp, Color.White.copy(alpha = 0.16f), tagShape)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Tv,
                    contentDescription = null,
                    tint = tokens.colors.textPrimary.copy(alpha = 0.85f),
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = "${detail.episodes.size} episodes",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.colors.textPrimary.copy(alpha = 0.92f),
                    maxLines = 1,
                )
            }
        }
    }
}

private fun String.firstParagraph(): String =
    split("\n\n", "\\n\\n")
        .firstOrNull { it.isNotBlank() && !it.trimStart().startsWith("*") }
        ?.replace("\\n", " ")
        ?.trim()
        .orEmpty()

private val TEXT_COLUMN_WIDTH = 620.dp
private val LOGO_HEIGHT = 112.dp
private val BADGE_ICON_SIZE = 24.dp
private val CONTENT_BOTTOM_INSET = 64.dp
