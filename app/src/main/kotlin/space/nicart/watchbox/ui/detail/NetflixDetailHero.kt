package space.nicart.watchbox.ui.detail

import android.graphics.drawable.Drawable
import androidx.compose.foundation.Image
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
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
import space.nicart.watchbox.core.ui.LocalReduceMotion
import space.nicart.watchbox.core.ui.wb
import space.nicart.watchbox.core.ui.LocalReduceMotion
import space.nicart.watchbox.core.ui.wbType
import space.nicart.watchbox.data.remote.Trailer
import space.nicart.watchbox.domain.AnimeDetail
import space.nicart.watchbox.domain.Studio
import space.nicart.watchbox.ui.components.WbAsyncImage
import space.nicart.watchbox.ui.extensions.ExtensionIconSlot

/**
 * Wide cinema hero for tablets, unfolded landscape foldables, and Android TV.
 *
 * Full-bleed backdrop & autoplay trailer with subtle API 33+ film grain, frameless source
 * eyebrow, scroll-morphing title logo, single dot-separated editorial metadata line,
 * concise synopsis, and immediate luminous action controls.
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
    trailerActive: Boolean = true,
    cinemaMode: Boolean = false,
    onExitCinemaMode: () -> Unit = {},
    onTrailerFirstFrame: () -> Unit = {},
    onTrailerPlaybackError: (String) -> Unit = {},
    onStudioClick: ((Studio) -> Unit)? = null,
    chromeAlpha: Float = 1f,
    actions: (@Composable () -> Unit)? = null,
    hideLogoImage: Boolean = false,
    onLogoPositioned: ((LayoutCoordinates) -> Unit)? = null,
) {
    val tokens = MaterialTheme.wb
    val reduceMotion = LocalReduceMotion.current
    val cinemaChromeAlpha by animateFloatAsState(
        targetValue = if (cinemaMode) 0f else 1f,
        animationSpec = tween(durationMillis = if (reduceMotion) 0 else 320),
        label = "netflixHeroCinemaChrome",
    )
    val effectiveChromeAlpha = chromeAlpha * cinemaChromeAlpha

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(heroHeight)
            .clipToBounds()
            .background(tokens.colors.background),
    ) {
        WbAsyncImage(
            url = detail.fullBleedHeroImage,
            contentDescription = detail.title,
            contentScale = ContentScale.Crop,
            highQuality = true,
            modifier = Modifier.fillMaxSize(),
        )

        HeroTrailerLayer(
            trailer = trailer,
            enabled = true,
            active = trailerActive,
            fitInside = cinemaMode,
            modifier = Modifier.fillMaxSize(),
            muted = trailerMuted,
            onFirstFrame = onTrailerFirstFrame,
            onPlaybackError = onTrailerPlaybackError,
        )

        // Left-weighted directional vignette keeps copy crisp while opening the right artwork.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .alpha(effectiveChromeAlpha)
                .background(
                    Brush.horizontalGradient(
                        0f to tokens.colors.background.copy(alpha = 0.94f),
                        0.46f to tokens.colors.background.copy(alpha = 0.64f),
                        0.86f to Color.Transparent,
                    ),
                ),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .alpha(effectiveChromeAlpha)
                .background(
                    Brush.verticalGradient(
                        0f to tokens.colors.background.copy(alpha = 0.56f),
                        0.26f to Color.Transparent,
                        0.60f to tokens.colors.background.copy(alpha = 0.48f),
                        0.84f to tokens.colors.background.copy(alpha = 0.90f),
                        1f to tokens.colors.background,
                    ),
                ),
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxHeight()
                .alpha(effectiveChromeAlpha)
                .width(TEXT_COLUMN_WIDTH)
                .padding(start = contentPadding, top = 24.dp, bottom = CONTENT_BOTTOM_INSET),
            verticalArrangement = Arrangement.Bottom,
        ) {
            if (!detail.logoUrl.isNullOrBlank()) {
                DetailTitleLogo(
                    url = detail.logoUrl,
                    contentDescription = detail.title,
                    maxWidth = 420.dp,
                    wideMaxHeight = 112.dp,
                    tallMaxHeight = 168.dp,
                    alignment = Alignment.CenterStart,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                Text(
                    text = detail.title,
                    style = MaterialTheme.typography.displayMedium.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.4).sp,
                    ),
                    color = tokens.colors.textPrimary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 48.sp,
                )
            }

            Spacer(Modifier.height(12.dp))

            SourceEyebrow(
                icon = extensionIcon,
                sourceName = detail.sourceName,
                isMovie = detail.isMovie,
            )

            Spacer(Modifier.height(8.dp))

            EditorialMetaLine(detail = detail)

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

            detail.description.firstParagraph().takeIf { it.isNotBlank() }?.let { summary ->
                Spacer(Modifier.height(12.dp))
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodyLarge,
                    color = tokens.colors.textSecondary.copy(alpha = 0.90f),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (actions != null) {
                Spacer(Modifier.height(22.dp))
                actions()
            }
        }

        if (detail.studios.any { !it.logoUrl.isNullOrBlank() }) {
            StudioLogoRow(
                studios = detail.studios,
                logoHeight = 30.dp,
                maxItems = 2,
                singleLine = true,
                onStudioClick = onStudioClick,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .alpha(effectiveChromeAlpha)
                    .widthIn(max = 380.dp)
                    .padding(end = contentPadding, bottom = CONTENT_BOTTOM_INSET + 6.dp),
            )
        }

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

@Composable
private fun SourceEyebrow(
    icon: Drawable?,
    sourceName: String,
    isMovie: Boolean,
) {
    val tokens = MaterialTheme.wb

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (icon != null) {
            ExtensionIconSlot(
                drawable = icon,
                iconUrl = null,
                modifier = Modifier
                    .size(20.dp)
                    .clip(RoundedCornerShape(5.dp)),
            )
        }

        if (sourceName.isNotBlank()) {
            Text(
                text = sourceName.uppercase(),
                fontSize = 11.sp,
                lineHeight = 14.sp,
                letterSpacing = 1.4.sp,
                fontWeight = FontWeight.Bold,
                color = tokens.colors.textPrimary.copy(alpha = 0.86f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "·",
                style = MaterialTheme.typography.labelMedium,
                color = tokens.colors.textMuted,
            )
        }

        Text(
            text = if (isMovie) "FILM" else "SERIES",
            fontSize = 11.sp,
            lineHeight = 14.sp,
            letterSpacing = 1.4.sp,
            fontWeight = FontWeight.Bold,
            color = tokens.colors.accent,
            maxLines = 1,
        )
    }
}

/**
 * Clean dot-separated ratings, year, episode count, and top genres on one quiet editorial strip.
 */
@Composable
private fun EditorialMetaLine(detail: AnimeDetail) {
    val tokens = MaterialTheme.wb
    val type = MaterialTheme.wbType

    val textParts = buildList {
        detail.year?.takeIf { it.isNotBlank() }?.let { add(it) }
        if (!detail.isMovie && detail.episodes.isNotEmpty()) {
            add("${detail.episodes.size} Episodes")
        }
    }

    val hasAny = detail.rating > 0.0 ||
        detail.extras.ratings.isNotEmpty() ||
        textParts.isNotEmpty()
    if (!hasAny) return

    FlowRow(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        var needsDot = false

        if (detail.rating > 0.0) {
            Row(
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
                    style = type.tabularMd,
                    fontWeight = FontWeight.Bold,
                    color = tokens.colors.textPrimary,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            needsDot = true
        }

        detail.extras.ratings.forEach { rating ->
            if (needsDot) MetaDot()
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Image(
                    painter = painterResource(rating.state.tomatoDrawable()),
                    contentDescription = rating.source.label,
                    modifier = Modifier.size(16.dp),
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
            needsDot = true
        }

        if (textParts.isNotEmpty()) {
            if (needsDot) MetaDot()
            Text(
                text = textParts.joinToString("  ·  "),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = tokens.colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun MetaDot() {
    Text(
        text = "·",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.wb.colors.textMuted,
    )
}

private fun String.firstParagraph(): String =
    split("\n\n", "\\n\\n")
        .firstOrNull { it.isNotBlank() && !it.trimStart().startsWith("*") }
        ?.replace("\\n", " ")
        ?.trim()
        .orEmpty()

private val TEXT_COLUMN_WIDTH = 620.dp
private val LOGO_HEIGHT = 112.dp
private val CONTENT_BOTTOM_INSET = 64.dp
