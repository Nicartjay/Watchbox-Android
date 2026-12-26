package space.nicart.watchbox.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import space.nicart.watchbox.R
import space.nicart.watchbox.core.ui.wb
import space.nicart.watchbox.domain.AnimeCard
import space.nicart.watchbox.ui.browse.SourceEntry
import space.nicart.watchbox.ui.components.WbPosterCard
import space.nicart.watchbox.ui.components.WbShelfHeader
import space.nicart.watchbox.ui.components.WbSourceHubTile
import space.nicart.watchbox.ui.extensions.ExtensionIconSlot

/** Always discoverable on phone Home, including before a short-form extension is installed. */
@Composable
internal fun PhoneShortReelsSection(
    sources: List<SourceEntry>,
    titles: List<AnimeCard>,
    horizontalPadding: Dp,
    hasRepositories: Boolean,
    onManageExtensions: () -> Unit,
    onBrowseSource: (Long, String) -> Unit,
    onOpenAnime: (AnimeCard) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.wb

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        WbShelfHeader(
            title = stringResource(R.string.section_short_reels),
            leadingContent = {
                Icon(
                    imageVector = Icons.Rounded.SmartDisplay,
                    contentDescription = null,
                    tint = tokens.colors.accent,
                    modifier = Modifier.size(22.dp),
                )
            },
            onViewAll = onManageExtensions,
            modifier = Modifier.padding(horizontal = horizontalPadding),
        )

        if (sources.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = horizontalPadding)
                    .clip(RoundedCornerShape(14.dp))
                    .background(tokens.colors.surfaceContainerLow)
                    .padding(14.dp),
            ) {
                Text(
                    text = stringResource(
                        if (hasRepositories) R.string.empty_short_reels_body
                        else R.string.empty_no_repos_body,
                    ),
                    color = tokens.colors.textSecondary,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        } else {
            LazyRow(
                contentPadding = PaddingValues(horizontal = horizontalPadding),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(sources, key = { it.id }) { source ->
                    WbSourceHubTile(
                        label = source.name,
                        selected = false,
                        onClick = { onBrowseSource(source.id, source.name) },
                        leading = {
                            ExtensionIconSlot(
                                drawable = source.icon,
                                iconUrl = null,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                    )
                }
            }
        }

        if (titles.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = horizontalPadding),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(titles, key = { it.key }) { card ->
                    WbPosterCard(
                        card = card,
                        subtitle = card.sourceName,
                        aspectRatio = 9f / 16f,
                        sharedElementKey = "poster-${card.key}",
                        onClick = { onOpenAnime(card) },
                    )
                }
            }
        }
    }
}
