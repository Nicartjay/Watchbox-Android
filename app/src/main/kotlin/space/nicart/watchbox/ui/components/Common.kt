package space.nicart.watchbox.ui.components

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Precision
import space.nicart.watchbox.core.ui.GlassVariant
import space.nicart.watchbox.core.ui.adaptiveFocus
import space.nicart.watchbox.core.ui.cinemaPressScale
import space.nicart.watchbox.core.ui.liquidGlass
import space.nicart.watchbox.core.ui.rememberFocusInteraction
import space.nicart.watchbox.core.ui.wb

/**
 * Shared Hybrid Cinema Glass building blocks: screen scaffolds, images, circular glass buttons,
 * luminous stadium pill CTAs, chips, and editorial empty/loading states.
 */

/** Bottom inset that clears the docked Cinevia bottom navigation bar. */
val NavOverlayPadding: Dp = 68.dp

/**
 * Vertically-scrolling screen scaffold with bottom inset clearing the floating dock.
 */
@Composable
fun WbScreen(
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    horizontalPadding: Dp = 16.dp,
    topPadding: Dp = 10.dp,
    bottomPadding: Dp = 18.dp,
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(12.dp),
    content: LazyListScope.() -> Unit,
) {
    LazyColumn(
        state = state,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = horizontalPadding,
            end = horizontalPadding,
            top = topPadding,
            bottom = bottomPadding + NavOverlayPadding,
        ),
        verticalArrangement = verticalArrangement,
        content = content,
    )
}

/** Large editorial page title. */
@Composable
fun WbScreenHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
) {
    val tokens = MaterialTheme.wb
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
            color = tokens.colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        subtitle?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.colors.textMuted,
            )
        }
    }
}

/**
 * Network image with a smooth cinema shimmer placeholder and a title-text fallback.
 */
@Composable
fun WbAsyncImage(
    url: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    fallbackLabel: String? = null,
    alignment: Alignment = Alignment.Center,
    transparentPlaceholder: Boolean = false,
    colorFilter: ColorFilter? = null,
    highQuality: Boolean = false,
) {
    val tokens = MaterialTheme.wb
    val placeholderColor = if (transparentPlaceholder) Color.Transparent else tokens.colors.surfaceContainerLow

    if (url.isNullOrBlank()) {
        Box(
            modifier = modifier.background(placeholderColor),
            contentAlignment = Alignment.Center,
        ) {
            fallbackLabel?.takeIf { it.isNotBlank() }?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.titleMedium,
                    color = tokens.colors.textMuted,
                    textAlign = TextAlign.Center,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(10.dp),
                )
            }
        }
        return
    }

    val context = LocalContext.current
    val request = remember(context, url, highQuality) {
        ImageRequest.Builder(context)
            .data(url)
            .memoryCacheKey(if (highQuality) "$url#hd" else url)
            .diskCacheKey(url)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .apply {
                if (highQuality) {
                    precision(Precision.EXACT)
                }
            }
            .crossfade(220)
            .build()
    }
    var loadState by remember(url) {
        mutableStateOf<AsyncImagePainter.State>(AsyncImagePainter.State.Empty)
    }

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        AsyncImage(
            model = request,
            contentDescription = contentDescription,
            contentScale = contentScale,
            alignment = alignment,
            colorFilter = colorFilter,
            filterQuality = if (highQuality) FilterQuality.High else FilterQuality.Low,
            onState = { loadState = it },
            modifier = Modifier.fillMaxSize(),
        )

        if (loadState is AsyncImagePainter.State.Loading && !transparentPlaceholder) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(rememberShimmerBrush()),
            )
        } else if (loadState is AsyncImagePainter.State.Error) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(placeholderColor),
                contentAlignment = Alignment.Center,
            ) {
                fallbackLabel?.takeIf { it.isNotBlank() }?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.titleMedium,
                        color = tokens.colors.textMuted,
                        textAlign = TextAlign.Center,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(10.dp),
                    )
                }
            }
        }
    }
}

/**
 * Diameter of circular Liquid Glass overlay buttons (48dp satisfies Android's touch target minimum).
 */
val WbOverlayButtonSize: Dp = 48.dp

/**
 * Circular Liquid Glass icon button for top bars, overlays, and modals.
 */
@Composable
fun WbGlassIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = WbOverlayButtonSize,
    iconSize: Dp = 22.dp,
    active: Boolean = false,
    enabled: Boolean = true,
    tint: Color? = null,
    @Suppress("UNUSED_PARAMETER") variant: GlassVariant = GlassVariant.Clear,
    frameless: Boolean = false,
) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()
    val effectiveTint = tint ?: if (active) tokens.colors.accent else tokens.colors.textPrimary

    Box(
        modifier = modifier
            .size(size)
            .adaptiveFocus(interaction, CircleShape, scale = false)
            .cinemaPressScale(interaction, enabled = enabled)
            .clip(CircleShape)
            .then(
                when {
                    frameless -> Modifier
                    active -> Modifier
                        .background(tokens.colors.accent.copy(alpha = 0.16f))
                        .border(1.dp, tokens.colors.accent.copy(alpha = 0.50f), CircleShape)
                    else -> Modifier
                        .background(
                            if (tokens.colors.isLight) tokens.colors.surface.copy(alpha = 0.88f)
                            else Color.Black.copy(alpha = 0.42f),
                        )
                        .border(1.dp, tokens.colors.borderDefault, CircleShape)
                },
            )
            .clickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (enabled) effectiveTint else effectiveTint.copy(alpha = 0.35f),
            modifier = Modifier.size(iconSize),
        )
    }
}

/** Circular editorial back button (`48.dp` hit target), frameless by default over dark bars. */
@Composable
fun WbBackButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = WbOverlayButtonSize,
    background: Color? = null,
    frameless: Boolean = false,
    tint: Color? = null,
) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()

    Box(
        modifier = modifier
            .size(size)
            .adaptiveFocus(interaction, CircleShape, scale = false)
            .cinemaPressScale(interaction)
            .clip(CircleShape)
            .then(
                if (frameless) {
                    Modifier
                } else {
                    Modifier
                        .background(background ?: tokens.colors.surfaceContainerLow.copy(alpha = 0.88f))
                        .border(1.dp, tokens.colors.borderDefault, CircleShape)
                },
            )
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = "Back",
            tint = tint ?: tokens.colors.textPrimary,
            modifier = Modifier.size(22.dp),
        )
    }
}

/** Centred spinner. */
@Composable
fun WbLoading(modifier: Modifier = Modifier, size: Dp = 34.dp) {
    val tokens = MaterialTheme.wb
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(
            color = tokens.colors.accent,
            strokeWidth = 3.dp,
            modifier = Modifier.size(size),
        )
    }
}

/** Spinner with status readout for stream resolution. */
@Composable
fun WbLoadingStatus(
    label: String,
    seconds: Int,
    modifier: Modifier = Modifier,
    slowLabel: String? = null,
    slowAfterSeconds: Int = 5,
) {
    val tokens = MaterialTheme.wb
    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator(
            color = tokens.colors.accent,
            strokeWidth = 3.dp,
            modifier = Modifier.size(34.dp),
        )
        Spacer(Modifier.height(14.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            color = tokens.colors.textPrimary,
            textAlign = TextAlign.Center,
        )
        if (slowLabel != null && seconds >= slowAfterSeconds) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = slowLabel,
                style = MaterialTheme.typography.bodySmall,
                color = tokens.colors.textMuted,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** Editorial empty / error state with an optional stadium pill CTA. */
@Composable
fun WbEmptyState(
    title: String,
    modifier: Modifier = Modifier,
    body: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val tokens = MaterialTheme.wb
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = tokens.colors.textPrimary,
            textAlign = TextAlign.Center,
        )
        body?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.colors.textMuted,
                textAlign = TextAlign.Center,
            )
        }
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(4.dp))
            WbPillButton(label = actionLabel, onClick = onAction)
        }
    }
}

/**
 * Luminous cinema primary stadium pill CTA (`#F8F9FA` fill, `#08090C` dark ink, 48dp height).
 */
@Composable
fun WbPillButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable () -> Unit)? = null,
    shadowElevation: Dp = 0.dp,
    horizontalPadding: Dp = 24.dp,
    verticalPadding: Dp = 10.dp,
    minHeight: Dp = 46.dp,
    enabled: Boolean = true,
) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()
    val pillShape = RoundedCornerShape(999.dp)

    Box(
        modifier = modifier
            .defaultMinSize(minHeight = minHeight)
            .then(
                if (shadowElevation > 0.dp && enabled) {
                    Modifier.shadow(
                        elevation = shadowElevation,
                        shape = pillShape,
                        ambientColor = tokens.colors.heroPrimaryCta.copy(alpha = 0.55f),
                        spotColor = tokens.colors.heroPrimaryCta.copy(alpha = 0.75f),
                    )
                } else {
                    Modifier
                },
            )
            .adaptiveFocus(interaction, pillShape, scale = false, borderColor = tokens.colors.textPrimary)
            .cinemaPressScale(interaction, enabled = enabled)
            .clip(pillShape)
            .background(
                if (enabled) tokens.colors.heroPrimaryCta
                else tokens.colors.heroPrimaryCta.copy(alpha = 0.38f),
            )
            .clickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(horizontal = horizontalPadding, vertical = verticalPadding),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        ) {
            leadingIcon?.invoke()
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall.copy(
                    platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
                ),
                fontWeight = FontWeight.SemiBold,
                color = if (enabled) tokens.colors.heroOnPrimaryCta else tokens.colors.heroOnPrimaryCta.copy(alpha = 0.6f),
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

/**
 * Outlined dark editorial secondary stadium pill CTA matching Cinevia controls.
 */
@Composable
fun WbGlassButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable () -> Unit)? = null,
    @Suppress("UNUSED_PARAMETER") variant: GlassVariant = GlassVariant.Clear,
) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()
    val pillShape = RoundedCornerShape(999.dp)

    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 46.dp)
            .adaptiveFocus(interaction, pillShape, scale = false)
            .cinemaPressScale(interaction)
            .clip(pillShape)
            .background(tokens.colors.surfaceContainerLow.copy(alpha = 0.88f))
            .border(1.dp, tokens.colors.borderDefault, pillShape)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(horizontal = 22.dp, vertical = 11.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            leadingIcon?.invoke()
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Medium,
                color = tokens.colors.textPrimary,
            )
        }
    }
}

/** Outlined Cinevia stadium chip used for filters, moods, and pickers. */
@Composable
fun WbChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.wb
    val interaction = remember { MutableInteractionSource() }
    val chipShape = RoundedCornerShape(999.dp)

    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 38.dp)
            .adaptiveFocus(interaction, chipShape, scale = false)
            .cinemaPressScale(interaction)
            .clip(chipShape)
            .background(if (selected) tokens.colors.accent else Color.Transparent)
            .then(
                if (selected) {
                    Modifier
                } else {
                    Modifier.border(1.dp, tokens.colors.borderDefault, chipShape)
                },
            )
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) tokens.colors.onAccent else tokens.colors.textSecondary,
        )
    }
}

/** Status-bar spacer for full-bleed screens. */
@Composable
fun WbStatusBarSpacer(modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxWidth().statusBarsPadding())
}

/** Navigation-bar spacer. */
@Composable
fun WbNavBarSpacer(modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxWidth().navigationBarsPadding())
}
