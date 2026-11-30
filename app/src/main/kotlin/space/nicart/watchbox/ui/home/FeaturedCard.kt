package space.nicart.watchbox.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import space.nicart.watchbox.core.ui.wb
import space.nicart.watchbox.domain.AnimeCard
import space.nicart.watchbox.ui.components.WbAsyncImage

/**
 * Wide cinema spotlight card: full-bleed backdrop behind, framed poster and structured
 * metadata in front, with soft-rounded borders and tags.
 */
@Composable
fun FeaturedCard(
    card: AnimeCard,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = FEATURED_CARD_WIDTH,
) {
    val tokens = MaterialTheme.wb
    val cardShape = RoundedCornerShape(16.dp)
    val posterShape = RoundedCornerShape(10.dp)

    Box(
        modifier = modifier
            .width(width)
            .aspectRatio(FEATURED_ASPECT)
            .clip(cardShape)
            .background(tokens.colors.surfaceCard)
            .border(1.dp, tokens.colors.borderSubtle, cardShape)
            .clickable(onClick = onClick),
    ) {
        // Backdrop sets the mood without competing with foreground typography.
        card.backdropUrl?.let { backdrop ->
            WbAsyncImage(
                url = backdrop,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            0.0f to tokens.colors.background.copy(alpha = 0.94f),
                            0.55f to tokens.colors.background.copy(alpha = 0.78f),
                            1.0f to tokens.colors.background.copy(alpha = 0.42f),
                        ),
                    ),
            )
        }

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(13.dp),
        ) {
            WbAsyncImage(
                url = card.displayPoster,
                contentDescription = card.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxHeight()
                    .aspectRatio(POSTER_ASPECT)
                    .clip(posterShape)
                    .border(1.dp, Color.White.copy(alpha = 0.14f), posterShape),
            )

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    card.ratingPercent?.let { percent ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(tokens.colors.warning.copy(alpha = 0.16f))
                                .border(
                                    1.dp,
                                    tokens.colors.warning.copy(alpha = 0.35f),
                                    RoundedCornerShape(6.dp),
                                )
                                .padding(horizontal = 6.dp, vertical = 3.dp),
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
                                color = tokens.colors.warning,
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color.White.copy(alpha = 0.10f))
                            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = stringResource(
                                if (card.isMovie) R.string.hero_type_movie else R.string.hero_type_series,
                            ),
                            fontSize = 10.sp,
                            lineHeight = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = tokens.colors.textSecondary,
                        )
                    }
                }

                Spacer(Modifier.height(6.dp))

                Text(
                    text = card.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = tokens.colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                Spacer(Modifier.weight(1f, fill = false))

                if (card.overview.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = card.overview,
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.colors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                val meta = listOfNotNull(
                    card.year,
                    card.genres.firstOrNull(),
                    card.sourceName.takeIf { it.isNotBlank() },
                ).joinToString(" · ")

                if (meta.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.colors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** Card width: wide enough for a readable synopsis at body-small. */
val FEATURED_CARD_WIDTH: Dp = 324.dp

private const val FEATURED_ASPECT = 1.9f
private const val POSTER_ASPECT = 2f / 3f
