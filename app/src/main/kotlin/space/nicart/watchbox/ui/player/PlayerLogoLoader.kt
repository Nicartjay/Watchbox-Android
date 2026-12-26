package space.nicart.watchbox.ui.player

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import space.nicart.watchbox.core.ui.LocalReduceMotion
import space.nicart.watchbox.core.ui.wb
import space.nicart.watchbox.ui.components.WbAsyncImage
import space.nicart.watchbox.ui.detail.DetailTitleLogo

/**
 * Cinematic title-logo loading overlay for stream resolution, server switching, and initial
 * playback buffering.
 *
 * Displays the content's trimmed TMDB title logo with a gentle breathing pulse and a luminous
 * sweeping progress bar over a softly dimmed hero backdrop; cleanly falls back to editorial
 * title typography when a title has no TMDB logo.
 */
@Composable
fun PlayerLogoLoadingOverlay(
    logoUrl: String?,
    backdropUrl: String?,
    title: String,
    statusLabel: String,
    modifier: Modifier = Modifier,
    episodeLabel: String? = null,
    secondaryLabel: String? = null,
) {
    val tokens = MaterialTheme.wb
    val reduceMotion = LocalReduceMotion.current

    val transition = rememberInfiniteTransition(label = "playerLogoLoading")
    val breathScale by transition.animateFloat(
        initialValue = 0.985f,
        targetValue = 1.02f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1650, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "logoBreathScale",
    )
    val breathAlpha by transition.animateFloat(
        initialValue = 0.78f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1650, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "logoBreathAlpha",
    )
    val sweepProgress by transition.animateFloat(
        initialValue = -0.35f,
        targetValue = 1.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1350, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "barSweep",
    )

    val effectiveScale = if (reduceMotion) 1f else breathScale
    val effectiveAlpha = if (reduceMotion) 1f else breathAlpha
    val effectiveSweep = if (reduceMotion) 0.5f else sweepProgress

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF050609)),
        contentAlignment = Alignment.Center,
    ) {
        // Softly dimmed hero artwork backdrop
        if (!backdropUrl.isNullOrBlank()) {
            WbAsyncImage(
                url = backdropUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                transparentPlaceholder = true,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(0.20f),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                Color(0xFF050609).copy(alpha = 0.45f),
                                Color(0xFF050609).copy(alpha = 0.88f),
                                Color(0xFF050609),
                            ),
                        ),
                    ),
            )
        }

        // Subtle ambient accent halo behind the logo
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            tokens.colors.accent.copy(alpha = 0.14f * effectiveAlpha),
                            Color.Transparent,
                        ),
                        radius = 650f,
                    ),
                ),
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 36.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                modifier = Modifier.graphicsLayer {
                    scaleX = effectiveScale
                    scaleY = effectiveScale
                    alpha = effectiveAlpha
                },
                contentAlignment = Alignment.Center,
            ) {
                if (!logoUrl.isNullOrBlank()) {
                    DetailTitleLogo(
                        url = logoUrl,
                        contentDescription = title,
                        maxWidth = 300.dp,
                        wideMaxHeight = 88.dp,
                        tallMaxHeight = 132.dp,
                        alignment = Alignment.Center,
                    )
                } else if (title.isNotBlank()) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.4).sp,
                        ),
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (!episodeLabel.isNullOrBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = episodeLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White.copy(alpha = 0.72f),
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(Modifier.height(22.dp))

            // Sleek luminous sweeping loading bar
            Box(
                modifier = Modifier
                    .width(176.dp)
                    .height(3.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color.White.copy(alpha = 0.14f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                colorStops = arrayOf(
                                    (effectiveSweep - 0.30f).coerceIn(0f, 1f) to Color.Transparent,
                                    effectiveSweep.coerceIn(0f, 1f) to tokens.colors.accent,
                                    (effectiveSweep + 0.30f).coerceIn(0f, 1f) to Color.Transparent,
                                ),
                                start = Offset.Zero,
                                end = Offset(520f, 0f),
                            ),
                        ),
                )
            }

            Spacer(Modifier.height(14.dp))

            Text(
                text = statusLabel,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Medium,
                color = Color.White.copy(alpha = 0.86f),
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            if (!secondaryLabel.isNullOrBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = secondaryLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.56f),
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
