package space.nicart.watchbox.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import space.nicart.watchbox.R
import space.nicart.watchbox.core.ui.wb
import space.nicart.watchbox.domain.AnimeCard
import space.nicart.watchbox.ui.browse.SourceEntry
import space.nicart.watchbox.ui.components.WbPosterCard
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
    val iconShape = RoundedCornerShape(9.dp)
    val actionShape = RoundedCornerShape(10.dp)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(iconShape)
                    .background(tokens.colors.accent.copy(alpha = 0.16f))
                    .border(1.dp, tokens.colors.accent.copy(alpha = 0.35f), iconShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.SmartDisplay,
                    contentDescription = null,
                    tint = tokens.colors.accent,
                    modifier = Modifier.size(18.dp),
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.section_short_reels),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.2).sp,
                    color = tokens.colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(
                modifier = Modifier
                    .clip(actionShape)
                    .background(tokens.colors.surfaceCard)
                    .border(1.dp, tokens.colors.borderSubtle, actionShape)
                    .clickable(onClick = onManageExtensions)
                    .padding(start = 10.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = stringResource(
                        if (hasRepositories) R.string.title_extensions else R.string.action_add_repository,
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.colors.accent,
                    maxLines = 1,
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = tokens.colors.accent,
                    modifier = Modifier.size(16.dp),
                )
            }
        }

        if (sources.isEmpty()) {
            val emptyShape = RoundedCornerShape(14.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = horizontalPadding)
                    .clip(emptyShape)
                    .background(tokens.colors.surfaceCard)
                    .border(1.dp, tokens.colors.borderSubtle, emptyShape)
                    .padding(14.dp),
            ) {
                Text(
                    text = stringResource(R.string.empty_short_reels_body),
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
                    val chipShape = RoundedCornerShape(10.dp)
                    Row(
                        modifier = Modifier
                            .clip(chipShape)
                            .background(tokens.colors.surfaceCard)
                            .border(1.dp, tokens.colors.borderSubtle, chipShape)
                            .clickable { onBrowseSource(source.id, source.name) }
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        ExtensionIconSlot(
                            drawable = source.icon,
                            iconUrl = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = source.name,
                            style = MaterialTheme.typography.labelLarge,
                            color = tokens.colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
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
                        onClick = { onOpenAnime(card) },
                    )
                }
            }
        }
    }
}
