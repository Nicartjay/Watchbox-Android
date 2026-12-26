package space.nicart.watchbox.ui.home

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import space.nicart.watchbox.R
import space.nicart.watchbox.core.ui.WbTokens
import space.nicart.watchbox.core.ui.adaptiveFocus
import space.nicart.watchbox.core.ui.cinemaPressScale
import space.nicart.watchbox.core.ui.cinemaSharedElement
import space.nicart.watchbox.core.ui.wb
import space.nicart.watchbox.core.ui.wbType
import space.nicart.watchbox.domain.AnimeCard
import space.nicart.watchbox.ui.components.WbAsyncImage

/**
 * Borderless Apple TV+ / Hulu widescreen editorial spotlight card.
 *
 * Replaces nested bordered poster-in-card framing with full-bleed 16:9 artwork, rich
 * bottom vignette, crisp editorial eyebrow, bold title, and single clean metadata line.
 */
@Composable
fun FeaturedCard(
    card: AnimeCard,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = FEATURED_CARD_WIDTH,
) {
    val tokens = MaterialTheme.wb
    val type = MaterialTheme.wbType
    val interaction = remember { MutableInteractionSource() }
    val cardShape = RoundedCornerShape(WbTokens.Radius.landscapeCard)

    Box(
        modifier = modifier
            .width(width)
            .aspectRatio(FEATURED_ASPECT)
            .adaptiveFocus(interaction, cardShape)
            .cinemaPressScale(interaction)
            .shadow(
                elevation = 10.dp,
                shape = cardShape,
                ambientColor = Color.Black.copy(alpha = 0.7f),
                spotColor = Color.Black.copy(alpha = 0.8f),
            )
            .cinemaSharedElement("featured-${card.key}", clipShape = cardShape)
            .clip(cardShape)
            .background(tokens.colors.surfaceContainerLow)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            ),
    ) {
        WbAsyncImage(
            url = card.cardBackdropUrl ?: card.heroImage,
            contentDescription = card.title,
            contentScale = ContentScale.Crop,
            fallbackLabel = card.title,
            modifier = Modifier.fillMaxSize(),
        )

        // Subtle top inner specular highlight
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(1.dp)
                .background(
                    Brush.horizontalGradient(
                        0.0f to Color.Transparent,
                        0.25f to Color.White.copy(alpha = 0.16f),
                        0.75f to Color.White.copy(alpha = 0.16f),
                        1.0f to Color.Transparent,
                    ),
                ),
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.00f to Color.Transparent,
                        0.38f to Color.Black.copy(alpha = 0.18f),
                        0.72f to Color.Black.copy(alpha = 0.78f),
                        1.00f to Color.Black.copy(alpha = 0.94f),
                    ),
                ),
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = stringResource(
                        if (card.isMovie) R.string.hero_type_movie else R.string.hero_type_series,
                    ).uppercase(),
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                    letterSpacing = 0.9.sp,
                    fontWeight = FontWeight.Bold,
                    color = tokens.colors.accent,
                )

                card.ratingPercent?.let { percent ->
                    Text(
                        text = "·",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.55f),
                    )
                    Icon(
                        imageVector = Icons.Rounded.Star,
                        contentDescription = null,
                        tint = tokens.colors.warning,
                        modifier = Modifier.size(12.dp),
                    )
                    Text(
                        text = "$percent%",
                        style = type.tabularSm,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White.copy(alpha = 0.92f),
                    )
                }

                val trailing = listOfNotNull(
                    card.year,
                    card.genres.firstOrNull(),
                ).joinToString(" · ")
                if (trailing.isNotBlank()) {
                    Text(
                        text = "·  $trailing",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.74f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Text(
                text = card.title,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                    lineHeight = 24.sp,
                ),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            if (card.overview.isNotBlank()) {
                Spacer(Modifier.height(1.dp))
                Text(
                    text = card.overview,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Widescreen Apple TV editorial spotlight width. */
val FEATURED_CARD_WIDTH: Dp = 312.dp

private const val FEATURED_ASPECT = 1.777f
