package space.nicart.watchbox.ui.tv

import space.nicart.watchbox.core.ui.GlassVariant
import space.nicart.watchbox.core.ui.LiquidGlassSurface
import space.nicart.watchbox.core.ui.WbTokens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import space.nicart.watchbox.R
import space.nicart.watchbox.core.ui.rememberFocusInteraction
import space.nicart.watchbox.core.ui.tvFocusOutline
import space.nicart.watchbox.core.ui.tvFocusable
import space.nicart.watchbox.core.ui.wb
import space.nicart.watchbox.ui.browse.SourceEntry
import space.nicart.watchbox.ui.extensions.ExtensionIconSlot

/**
 * Source button for the bottom of the navigation rail.
 *
 * Mirrors the rail's own items: a framed source icon while collapsed, icon plus active
 * source label and swap glyph once the rail expands.
 */
@Composable
fun TvRailSourceButton(
    source: SourceEntry?,
    expanded: Boolean,
    onClick: () -> Unit,
) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()
    if (source == null) return

    val cardShape = RoundedCornerShape(12.dp)
    val iconFrameShape = RoundedCornerShape(8.dp)

    Row(
        modifier = Modifier
            .then(if (expanded) Modifier.fillMaxWidth() else Modifier.size(48.dp))
            .tvFocusOutline(interaction, cardShape)
            .clip(cardShape)
            .background(tokens.colors.surfaceCard.copy(alpha = 0.92f))
            .border(1.dp, tokens.colors.borderSubtle, cardShape)
            // clickable only, and after the outline: a separate focusable() placed
            // before it swallows the D-pad centre key, so the button would highlight
            // but never open.
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(
                horizontal = if (expanded) 10.dp else 0.dp,
                vertical = if (expanded) 9.dp else 0.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (expanded) {
            Arrangement.spacedBy(10.dp)
        } else {
            Arrangement.Center
        },
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(iconFrameShape)
                .background(tokens.colors.surfaceElevated)
                .border(1.dp, tokens.colors.borderSubtle, iconFrameShape),
            contentAlignment = Alignment.Center,
        ) {
            ExtensionIconSlot(
                drawable = source.icon,
                iconUrl = null,
                modifier = Modifier.size(22.dp),
            )
        }

        if (expanded) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "SOURCE",
                    fontSize = 9.sp,
                    lineHeight = 11.sp,
                    letterSpacing = 0.8.sp,
                    fontWeight = FontWeight.Bold,
                    color = tokens.colors.textMuted,
                    maxLines = 1,
                )
                Text(
                    text = source.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = Icons.Rounded.SwapHoriz,
                contentDescription = null,
                tint = tokens.colors.textMuted,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/**
 * Source list, in the same right-edge drawer as the player and filter panels.
 *
 * Shown even for a single source, unlike the old home-screen picker: from the rail it is
 * a permanent control, and a button that opens nothing reads as broken.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun TvSourcePickerPanel(
    sources: List<SourceEntry>,
    selected: SourceEntry?,
    visible: Boolean,
    onSelect: (SourceEntry) -> Unit,
    onDismiss: () -> Unit,
) {
    val tokens = MaterialTheme.wb
    val panelFocus = remember { FocusRequester() }
    val listState = rememberLazyListState()
    val drawerShape = RoundedCornerShape(WbTokens.Radius.sheet)

    // Closes the drawer instead of leaving the app. The picker opens from the rail on
    // the root Tabs destination, where nothing is left to pop, so an unhandled Back
    // here exits WatchBox entirely. See the note in SourceFilterPanel for why this
    // cannot be a key handler.
    BackHandler(enabled = visible, onBack = onDismiss)

    // Pull focus in when the drawer opens, so the first D-pad press acts on a source
    // rather than the rail behind it, which is still laid out and focusable.
    LaunchedEffect(visible) {
        if (!visible) return@LaunchedEffect

        // Brings the current source into view. In a list long enough to scroll it is very
        // likely off-screen, and opening the picker on an arbitrary position gives no clue
        // which source is actually active.
        val current = sources.indexOfFirst { it.id == selected?.id }
        if (current > 0) runCatching { listState.scrollToItem(current) }

        // Retried because requestFocus reports success even when no focusable node is
        // attached yet: the drawer is still animating in on the first frames.
        repeat(20) {
            runCatching { panelFocus.requestFocus() }
            delay(25)
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(200)),
        exit = fadeOut(tween(160)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.55f))
                .clickable(onClick = onDismiss),
        )
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.CenterEnd) {
        AnimatedVisibility(
            visible = visible,
            enter = slideInHorizontally(tween(250)) { it },
            exit = slideOutHorizontally(tween(200)) { it },
        ) {
            LiquidGlassSurface(
                shape = drawerShape,
                variant = GlassVariant.Regular,
                contentAlignment = Alignment.TopStart,
                modifier = Modifier
                    .padding(top = 16.dp, bottom = 16.dp, end = 16.dp)
                    .width(420.dp)
                    .fillMaxHeight(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        // Keeps D-pad focus inside the drawer: the rail behind is still laid
                        // out and focusable, so without this Up and Down drive the hidden
                        // tabs and the picker can never be reached with a remote.
                        .focusRequester(panelFocus)
                        // Cancels focus exit outright: a remote has no pointer to dismiss
                        // with, so focus escaping the drawer leaves no way back into it.
                        // Back closes it instead.
                        .focusProperties { exit = { FocusRequester.Cancel } }
                        .focusGroup()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .padding(24.dp),
                ) {
                Text(
                    text = stringResource(R.string.tv_source_picker_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = tokens.colors.textPrimary,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "${sources.size} installed",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.colors.textMuted,
                )
                Spacer(Modifier.height(16.dp))

                // A LazyColumn, not a plain Column.
                //
                // The list was laid out unscrollably, so with more sources than fit the drawer
                // the rest were simply unreachable. A remote hid the fault: moving focus down
                // scrolls the focused item into view automatically, whatever the container.
                // A finger has nothing to focus with, so on the tablets this build is
                // recommended for, the overflow could not be reached at all.
                //
                // Weight rather than a height: the list takes whatever the title leaves, so it
                // scrolls at every drawer size instead of at one assumed one.
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(items = sources, key = { it.id }) { source ->
                        TvSourceRow(
                            source = source,
                            isSelected = source.id == selected?.id,
                            onClick = { onSelect(source) },
                        )
                    }
                }
            }
            }
        }
    }
}

@Composable
private fun TvSourceRow(
    source: SourceEntry,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()
    val rowShape = RoundedCornerShape(14.dp)
    val iconShape = RoundedCornerShape(10.dp)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            // Before clip: clipping first would cut the scaled edge and the outline.
            .tvFocusable(interaction, rowShape, focusedScale = 1.02f)
            .clip(rowShape)
            .background(
                if (isSelected) {
                    tokens.colors.accent.copy(alpha = 0.20f)
                } else {
                    tokens.colors.borderSubtle
                },
            )
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(iconShape)
                .background(tokens.colors.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            ExtensionIconSlot(
                drawable = source.icon,
                iconUrl = null,
                modifier = Modifier.size(26.dp),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = source.name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = tokens.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (source.lang.isNotBlank()) {
                Text(
                    text = source.lang.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isSelected) tokens.colors.accent else tokens.colors.textMuted,
                )
            }
        }
        if (isSelected) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(tokens.colors.accent),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = tokens.colors.onAccent,
                    modifier = Modifier.size(15.dp),
                )
            }
        }
    }
}
