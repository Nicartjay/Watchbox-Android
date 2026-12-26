package space.nicart.watchbox.ui.studio

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import space.nicart.watchbox.R
import space.nicart.watchbox.core.ui.LocalLayoutMetrics
import space.nicart.watchbox.core.ui.adaptiveFocus
import space.nicart.watchbox.core.ui.cinemaPressScale
import space.nicart.watchbox.core.ui.rememberFocusInteraction
import space.nicart.watchbox.core.ui.tvInitialFocus
import space.nicart.watchbox.core.ui.wb
import space.nicart.watchbox.core.ui.wbType
import space.nicart.watchbox.data.remote.TmdbPersonCredit
import space.nicart.watchbox.data.remote.TmdbStudioDetail
import space.nicart.watchbox.domain.AnimeCard
import space.nicart.watchbox.ui.components.WbAsyncImage
import space.nicart.watchbox.ui.components.WbBackButton
import space.nicart.watchbox.ui.components.WbOverlayButtonSize
import space.nicart.watchbox.ui.components.WbPillButton
import space.nicart.watchbox.ui.detail.TrimTransparentLogoTransformation
import space.nicart.watchbox.ui.home.DarkBackgroundLogoTransformation
import space.nicart.watchbox.ui.person.PersonCreditFilter
import space.nicart.watchbox.ui.person.creditKey
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudioDetailScreen(
    viewModel: StudioDetailViewModel,
    onBack: () -> Unit,
    onOpenAnime: (AnimeCard) -> Unit,
    onSearchTitle: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val tokens = MaterialTheme.wb
    val context = LocalContext.current
    val metrics = LocalLayoutMetrics.current
    val gridState = rememberLazyGridState()
    val showScrolledTitle by remember {
        derivedStateOf {
            gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > 140
        }
    }

    val openUrl: (String) -> Unit = remember(context) {
        { url ->
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            }.onFailure {
                Toast.makeText(
                    context,
                    context.getString(R.string.source_open_site_failed),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(tokens.colors.background),
    ) {
        val columns = when {
            metrics.isTv -> 5
            maxWidth >= 840.dp -> 5
            maxWidth >= 600.dp -> 4
            else -> 3
        }
        val horizontalPadding = when {
            metrics.isTv -> metrics.screenPadding
            maxWidth >= 600.dp -> 24.dp
            else -> 18.dp
        }

        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                WbBackButton(
                    onClick = onBack,
                    size = WbOverlayButtonSize,
                    frameless = true,
                )

                Text(
                    text = if (showScrolledTitle) state.detail?.name ?: state.name else "",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = tokens.colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )

                val externalUrl = state.detail?.homepage ?: state.detail?.wikipediaUrl
                if (!externalUrl.isNullOrBlank()) {
                    val interaction = rememberFocusInteraction()
                    Box(
                        modifier = Modifier
                            .size(WbOverlayButtonSize)
                            .adaptiveFocus(interaction, CircleShape, scale = false)
                            .cinemaPressScale(interaction)
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = interaction,
                                indication = LocalIndication.current,
                                onClick = { openUrl(externalUrl) },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = stringResource(R.string.studio_open_website),
                            tint = tokens.colors.textPrimary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            if (state.isLoading && state.detail == null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = horizontalPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                    ) {
                        StudioLogoCard(
                            name = state.name,
                            logoUrl = state.initialLogoUrl,
                            frameless = true,
                            modifier = Modifier.size(width = 240.dp, height = 116.dp),
                        )
                        Text(
                            text = state.name,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = tokens.colors.textPrimary,
                        )
                        CircularProgressIndicator(
                            color = tokens.colors.accent,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                }
            } else if (state.hasError && state.detail == null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = horizontalPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        StudioLogoCard(
                            name = state.name,
                            logoUrl = state.initialLogoUrl,
                            frameless = true,
                            modifier = Modifier.size(width = 240.dp, height = 116.dp),
                        )
                        Text(
                            text = stringResource(R.string.studio_error_empty, state.name),
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.colors.textSecondary,
                        )
                        WbPillButton(
                            label = stringResource(R.string.action_retry),
                            onClick = viewModel::retry,
                        )
                    }
                }
            } else {
                val detail = state.detail ?: TmdbStudioDetail(
                    name = state.name,
                    logoUrl = state.initialLogoUrl,
                )
                val visibleCredits = state.visibleCredits

                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Fixed(columns),
                    contentPadding = PaddingValues(
                        start = horizontalPadding,
                        end = horizontalPadding,
                        top = 6.dp,
                        bottom = 32.dp,
                    ),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding(),
                ) {
                    item(key = "header", span = { GridItemSpan(maxLineSpan) }) {
                        StudioProfileHeader(
                            detail = detail,
                            onOpenExternal = (detail.homepage ?: detail.wikipediaUrl)?.let { url ->
                                { openUrl(url) }
                            },
                        )
                    }

                    if (detail.description.isNotBlank()) {
                        item(key = "description", span = { GridItemSpan(maxLineSpan) }) {
                            StudioDescriptionSection(description = detail.description)
                        }
                    }

                    if (detail.credits.isNotEmpty()) {
                        item(key = "credits-header", span = { GridItemSpan(maxLineSpan) }) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = stringResource(R.string.studio_titles_heading),
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.Bold,
                                        ),
                                        color = tokens.colors.textPrimary,
                                    )
                                    Text(
                                        text = visibleCredits.size.toString(),
                                        style = MaterialTheme.wbType.tabularMd.copy(
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        ),
                                        color = tokens.colors.textMuted,
                                    )
                                }

                                if (state.hasMovies && state.hasTv) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        StudioFilterChip(
                                            label = stringResource(R.string.person_filter_all),
                                            selected = state.filter == PersonCreditFilter.ALL,
                                            onClick = { viewModel.selectFilter(PersonCreditFilter.ALL) },
                                        )
                                        StudioFilterChip(
                                            label = stringResource(R.string.person_filter_movies),
                                            selected = state.filter == PersonCreditFilter.MOVIES,
                                            onClick = { viewModel.selectFilter(PersonCreditFilter.MOVIES) },
                                        )
                                        StudioFilterChip(
                                            label = stringResource(R.string.person_filter_tv),
                                            selected = state.filter == PersonCreditFilter.TV,
                                            onClick = { viewModel.selectFilter(PersonCreditFilter.TV) },
                                        )
                                    }
                                }
                            }
                        }

                        items(
                            items = visibleCredits,
                            key = { it.creditKey() },
                        ) { credit ->
                            val isFirst = visibleCredits.firstOrNull()?.creditKey() == credit.creditKey()
                            StudioCreditCard(
                                credit = credit,
                                isResolving = state.resolvingCreditKey == credit.creditKey(),
                                onClick = {
                                    viewModel.openCredit(
                                        credit = credit,
                                        onOpenAnime = onOpenAnime,
                                        onFallbackSearch = onSearchTitle,
                                    )
                                },
                                modifier = if (isFirst) Modifier.tvInitialFocus() else Modifier,
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StudioProfileHeader(
    detail: TmdbStudioDetail,
    onOpenExternal: (() -> Unit)?,
) {
    val tokens = MaterialTheme.wb
    val countryName = remember(detail.originCountry) {
        detail.originCountry.takeIf { it.isNotBlank() }?.let { code ->
            Locale.Builder().setRegion(code).build().displayCountry.ifBlank { code }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            StudioLogoCard(
                name = detail.name,
                logoUrl = detail.logoUrl,
                modifier = Modifier.size(width = 116.dp, height = 84.dp),
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(top = 2.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = detail.name,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.3).sp,
                    ),
                    color = tokens.colors.textPrimary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(tokens.colors.accent.copy(alpha = 0.16f))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.studio_badge),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = tokens.colors.accent,
                            maxLines = 1,
                        )
                    }

                    if (detail.sourceLabel.isNotBlank()) {
                        val chipShape = RoundedCornerShape(6.dp)
                        Box(
                            modifier = Modifier
                                .clip(chipShape)
                                .border(1.dp, tokens.colors.borderDefault, chipShape)
                                .then(
                                    if (onOpenExternal != null) {
                                        Modifier.clickable(onClick = onOpenExternal)
                                    } else {
                                        Modifier
                                    },
                                )
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                        ) {
                            Text(
                                text = detail.sourceLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.colors.textSecondary,
                                maxLines = 1,
                            )
                        }
                    }
                }

                if (detail.headquarters.isNotBlank()) {
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LocationOn,
                            contentDescription = null,
                            tint = tokens.colors.textMuted,
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .size(14.dp),
                        )
                        Text(
                            text = detail.headquarters,
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.colors.textSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                if (!countryName.isNullOrBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Public,
                            contentDescription = null,
                            tint = tokens.colors.textMuted,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = countryName,
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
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
private fun StudioLogoCard(
    name: String,
    logoUrl: String?,
    modifier: Modifier = Modifier,
    frameless: Boolean = false,
) {
    val tokens = MaterialTheme.wb
    val context = LocalContext.current
    val shape = RoundedCornerShape(16.dp)

    val containerModifier = if (frameless) {
        modifier
    } else {
        modifier
            .shadow(elevation = 8.dp, shape = shape, clip = false)
            .clip(shape)
            .background(tokens.colors.surfaceContainerHigh)
            .border(1.dp, tokens.colors.borderSubtle, shape)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    }

    Box(
        modifier = containerModifier,
        contentAlignment = Alignment.Center,
    ) {
        if (!logoUrl.isNullOrBlank()) {
            val request = remember(context, logoUrl) {
                ImageRequest.Builder(context)
                    .data(logoUrl)
                    .memoryCacheKey("$logoUrl#studio-color-trim")
                    .diskCacheKey(logoUrl)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .allowHardware(false)
                    .transformations(
                        TrimTransparentLogoTransformation,
                        DarkBackgroundLogoTransformation,
                    )
                    .crossfade(200)
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = name,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text(
                text = name.take(2).uppercase(),
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = tokens.colors.textSecondary,
            )
        }
    }
}

@Composable
private fun StudioDescriptionSection(description: String) {
    val tokens = MaterialTheme.wb
    var expanded by remember(description) { mutableStateOf(false) }
    var hasOverflow by remember(description) { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.studio_about),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = tokens.colors.accent,
        )
        Text(
            text = description,
            style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp),
            color = tokens.colors.textSecondary,
            maxLines = if (expanded) Int.MAX_VALUE else 5,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { result ->
                if (!expanded) hasOverflow = result.hasVisualOverflow
            },
        )
        if (hasOverflow || expanded) {
            val interaction = rememberFocusInteraction()
            Text(
                text = stringResource(
                    if (expanded) R.string.person_show_less else R.string.person_read_more,
                ),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = tokens.colors.accent,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .adaptiveFocus(interaction, RoundedCornerShape(6.dp), scale = false)
                    .clickable(
                        interactionSource = interaction,
                        indication = LocalIndication.current,
                        onClick = { expanded = !expanded },
                    )
                    .padding(vertical = 2.dp),
            )
        }

        Spacer(Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.5.dp)
                .background(tokens.colors.borderSubtle),
        )
    }
}

@Composable
private fun StudioFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()
    val shape = RoundedCornerShape(999.dp)
    Box(
        modifier = Modifier
            .adaptiveFocus(interaction, shape, scale = false)
            .cinemaPressScale(interaction)
            .clip(shape)
            .background(
                if (selected) tokens.colors.accent else tokens.colors.surfaceContainerHigh,
            )
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = if (selected) tokens.colors.heroOnPrimaryCta else tokens.colors.textSecondary,
            maxLines = 1,
        )
    }
}

@Composable
private fun StudioCreditCard(
    credit: TmdbPersonCredit,
    isResolving: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()
    val posterShape = RoundedCornerShape(12.dp)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .adaptiveFocus(interaction, posterShape, scale = false)
            .cinemaPressScale(interaction)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                enabled = !isResolving,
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
            contentAlignment = Alignment.Center,
        ) {
            if (!credit.posterUrl.isNullOrBlank()) {
                WbAsyncImage(
                    url = credit.posterUrl,
                    contentDescription = credit.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Movie,
                    contentDescription = null,
                    tint = tokens.colors.textMuted,
                    modifier = Modifier.size(28.dp),
                )
            }

            if (credit.rating > 0.0) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(alpha = 0.72f))
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Star,
                        contentDescription = null,
                        tint = tokens.colors.accent,
                        modifier = Modifier.size(10.dp),
                    )
                    Text(
                        text = String.format(Locale.US, "%.1f", credit.rating),
                        style = MaterialTheme.wbType.tabularSm.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = Color.White,
                    )
                }
            }

            if (isResolving) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.56f)),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        color = tokens.colors.accent,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }

        Text(
            text = credit.title,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
            color = tokens.colors.textPrimary,
            minLines = 2,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )

        val meta = buildList {
            credit.year?.takeIf { it.isNotBlank() }?.let { add(it) }
            add(if (credit.isMovie) "Movie" else "TV")
        }.joinToString(" · ")
        if (meta.isNotBlank()) {
            Text(
                text = meta,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                color = tokens.colors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
