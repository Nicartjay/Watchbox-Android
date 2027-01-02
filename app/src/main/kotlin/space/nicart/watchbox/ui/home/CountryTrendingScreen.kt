package space.nicart.watchbox.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import space.nicart.watchbox.R
import space.nicart.watchbox.core.ui.LocalLayoutMetrics
import space.nicart.watchbox.core.ui.adaptiveFocus
import space.nicart.watchbox.core.ui.adaptiveTextFocus
import space.nicart.watchbox.core.ui.cinemaPressScale
import space.nicart.watchbox.core.ui.rememberFocusInteraction
import space.nicart.watchbox.core.ui.tvInitialFocus
import space.nicart.watchbox.core.ui.wb
import space.nicart.watchbox.core.ui.wbType
import space.nicart.watchbox.data.remote.TmdbCountryOption
import space.nicart.watchbox.data.remote.TrendingWindow
import space.nicart.watchbox.data.remote.tmdbCountryOption
import space.nicart.watchbox.domain.AnimeCard
import space.nicart.watchbox.ui.components.WbAsyncImage
import space.nicart.watchbox.ui.components.WbBackButton
import space.nicart.watchbox.ui.components.WbEmptyState
import space.nicart.watchbox.ui.components.WbOverlayButtonSize
import java.util.Locale

/**
 * Two-step "All Countries" trending experience:
 *  1. **Top 20 Countries Flag Posters** grid — tap any country's flag poster to inspect it.
 *  2. **Country Trending Contents** — sleek editorial underline tabs for Daily / Weekly / Monthly
 *     over a ranked poster grid opening directly in Rentaro.
 */
@Composable
fun CountryTrendingScreen(
    viewModel: CountryTrendingViewModel,
    onBack: () -> Unit,
    onOpenAnime: (AnimeCard) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val tokens = MaterialTheme.wb
    val metrics = LocalLayoutMetrics.current
    val selectedCode = state.selectedCountryCode

    BackHandler(enabled = selectedCode != null) {
        viewModel.closeCountry()
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(tokens.colors.background),
    ) {
        val flagColumns = when {
            metrics.isTv -> 4
            maxWidth >= 840.dp -> 4
            maxWidth >= 600.dp -> 3
            else -> 2
        }
        val posterColumns = when {
            metrics.isTv -> 5
            maxWidth >= 840.dp -> 5
            maxWidth >= 600.dp -> 4
            else -> 3
        }
        val horizontalPadding = when {
            metrics.isTv -> metrics.screenPadding
            maxWidth >= 600.dp -> 24.dp
            else -> 16.dp
        }

        if (selectedCode == null) {
            // Step 1: Top 20 Countries Flag Design Posters Grid
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(start = 8.dp, end = horizontalPadding, top = 6.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    WbBackButton(
                        onClick = onBack,
                        size = WbOverlayButtonSize,
                        frameless = true,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.country_trending_title),
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = tokens.colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = stringResource(R.string.country_trending_top20_sub),
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.colors.textMuted,
                            maxLines = 1,
                        )
                    }
                }

                LazyVerticalGrid(
                    columns = GridCells.Fixed(flagColumns),
                    contentPadding = PaddingValues(
                        start = horizontalPadding,
                        end = horizontalPadding,
                        top = 4.dp,
                        bottom = 32.dp,
                    ),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding(),
                ) {
                    itemsIndexed(state.countries, key = { _, c -> c.code }) { index, country ->
                        CountryFlagPosterCard(
                            country = country,
                            isCurrentCountry = country.code == state.currentCountryCode,
                            onClick = { viewModel.openCountry(country.code) },
                            modifier = if (index == 0) Modifier.tvInitialFocus() else Modifier,
                        )
                    }
                }
            }
        } else {
            // Step 2: Selected Country Trending Contents (Daily · Weekly · Monthly)
            val activeCountry = remember(selectedCode) { tmdbCountryOption(selectedCode) }
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(start = 8.dp, end = horizontalPadding, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    WbBackButton(
                        onClick = viewModel::closeCountry,
                        size = WbOverlayButtonSize,
                        frameless = true,
                    )
                    CountryFlagCanvas(
                        countryCode = activeCountry.code,
                        modifier = Modifier
                            .size(width = 34.dp, height = 22.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .border(0.5.dp, tokens.colors.borderSubtle, RoundedCornerShape(4.dp)),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = activeCountry.name,
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = tokens.colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                // Editorial underline tabs matching Detail screen (Daily · Weekly · Monthly)
                TrendingWindowUnderlineTabs(
                    selected = state.selectedWindow,
                    onSelect = viewModel::selectWindow,
                    horizontalPadding = horizontalPadding,
                    modifier = Modifier.padding(top = 4.dp, bottom = 8.dp),
                )

                val items = state.activeItems
                when {
                    state.isLoading && items.isEmpty() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .navigationBarsPadding(),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(
                                color = tokens.colors.accent,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(30.dp),
                            )
                        }
                    }

                    items.isEmpty() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .navigationBarsPadding()
                                .padding(horizontal = horizontalPadding),
                            contentAlignment = Alignment.Center,
                        ) {
                            WbEmptyState(
                                title = activeCountry.name,
                                body = stringResource(R.string.country_trending_empty),
                                actionLabel = stringResource(R.string.action_retry),
                                onAction = viewModel::retry,
                            )
                        }
                    }

                    else -> {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(posterColumns),
                            contentPadding = PaddingValues(
                                start = horizontalPadding,
                                end = horizontalPadding,
                                top = 8.dp,
                                bottom = 32.dp,
                            ),
                            horizontalArrangement = Arrangement.spacedBy(11.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .navigationBarsPadding(),
                        ) {
                            itemsIndexed(items, key = { _, card -> card.key }) { index, card ->
                                CountryRankedPosterCard(
                                    card = card,
                                    rank = index + 1,
                                    onClick = { onOpenAnime(card) },
                                    modifier = if (index == 0) Modifier.tvInitialFocus() else Modifier,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Full-bleed national flag poster tile for the Top 20 Countries directory. */
@Composable
private fun CountryFlagPosterCard(
    country: TmdbCountryOption,
    isCurrentCountry: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()
    val cardShape = RoundedCornerShape(14.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(16f / 10.5f)
            .shadow(elevation = 6.dp, shape = cardShape, clip = false)
            .adaptiveFocus(interaction, cardShape)
            .cinemaPressScale(interaction)
            .clip(cardShape)
            .border(
                width = if (isCurrentCountry) 1.5.dp else 0.75.dp,
                color = if (isCurrentCountry) tokens.colors.accent else Color.White.copy(alpha = 0.14f),
                shape = cardShape,
            )
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            ),
    ) {
        CountryFlagCanvas(
            countryCode = country.code,
            modifier = Modifier.fillMaxSize(),
        )

        // Subtle cinematic sheen + readable dark lower vignette
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.00f to Color.Black.copy(alpha = 0.08f),
                        0.45f to Color.Black.copy(alpha = 0.16f),
                        0.78f to Color.Black.copy(alpha = 0.70f),
                        1.00f to Color.Black.copy(alpha = 0.88f),
                    ),
                ),
        )

        if (isCurrentCountry) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(tokens.colors.accent)
                    .padding(horizontal = 7.dp, vertical = 2.dp),
            ) {
                Text(
                    text = stringResource(R.string.country_trending_current_badge),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = tokens.colors.heroOnPrimaryCta,
                    maxLines = 1,
                )
            }
        }

        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = country.name,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.2).sp,
                ),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = country.code,
                style = MaterialTheme.wbType.tabularSm.copy(
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp,
                ),
                color = Color.White.copy(alpha = 0.72f),
                maxLines = 1,
            )
        }
    }
}

/**
 * Clean minimal underline tab strip matching the Detail page's `Episodes / You May Also Like / Details`
 * editorial style (transparent background, crisp active accent underline on a subtle hairline).
 */
@Composable
private fun TrendingWindowUnderlineTabs(
    selected: TrendingWindow,
    onSelect: (TrendingWindow) -> Unit,
    horizontalPadding: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.wb
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPadding),
            horizontalArrangement = Arrangement.spacedBy(26.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TrendingWindow.entries.forEach { window ->
                val active = window == selected
                val label = when (window) {
                    TrendingWindow.DAILY -> stringResource(R.string.country_trending_daily)
                    TrendingWindow.WEEKLY -> stringResource(R.string.country_trending_weekly)
                    TrendingWindow.MONTHLY -> stringResource(R.string.country_trending_monthly)
                }
                val interaction = rememberFocusInteraction()
                val textColor by animateColorAsState(
                    targetValue = if (active) tokens.colors.textPrimary else tokens.colors.textMuted,
                    label = "underlineTabText",
                )
                val barColor by animateColorAsState(
                    targetValue = if (active) tokens.colors.accent else Color.Transparent,
                    label = "underlineTabBar",
                )

                Column(
                    modifier = Modifier
                        .adaptiveTextFocus(interaction, RoundedCornerShape(999.dp))
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(
                            interactionSource = interaction,
                            indication = LocalIndication.current,
                            onClick = { onSelect(window) },
                        )
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontSize = 15.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        ),
                        color = textColor,
                        maxLines = 1,
                    )
                    Spacer(Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .width(28.dp)
                            .height(2.5.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(barColor),
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.5.dp)
                .background(tokens.colors.borderSubtle),
        )
    }
}

@Composable
private fun CountryRankedPosterCard(
    card: AnimeCard,
    rank: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()
    val posterShape = RoundedCornerShape(12.dp)
    val typeLabel = stringResource(if (card.isMovie) R.string.hero_type_movie else R.string.hero_type_series)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .adaptiveFocus(interaction, RoundedCornerShape(14.dp))
            .cinemaPressScale(interaction)
            .clip(RoundedCornerShape(14.dp))
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            ),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(posterShape)
                .background(tokens.colors.surfaceContainerHigh),
        ) {
            WbAsyncImage(
                url = card.displayPoster,
                contentDescription = card.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(tokens.colors.accent)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            ) {
                Text(
                    text = "#$rank",
                    style = MaterialTheme.wbType.tabularMd.copy(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                    ),
                    color = tokens.colors.heroOnPrimaryCta,
                    maxLines = 1,
                )
            }
        }

        Column(
            modifier = Modifier.padding(horizontal = 2.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = card.title,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = tokens.colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (card.rating > 0.0) {
                    Icon(
                        imageVector = Icons.Rounded.Star,
                        contentDescription = null,
                        tint = tokens.colors.warning,
                        modifier = Modifier.size(12.dp),
                    )
                    Text(
                        text = String.format(Locale.US, "%.1f", card.rating),
                        style = MaterialTheme.wbType.tabularMd.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = tokens.colors.warning,
                        maxLines = 1,
                    )
                }
                val tail = listOfNotNull(
                    card.year?.takeIf { it.isNotBlank() },
                    typeLabel,
                ).joinToString(" · ")
                if (tail.isNotBlank()) {
                    Text(
                        text = if (card.rating > 0.0) "· $tail" else tail,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                        color = tokens.colors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
