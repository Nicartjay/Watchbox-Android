package space.nicart.watchbox.ui.update

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay
import space.nicart.watchbox.BuildConfig
import space.nicart.watchbox.R
import space.nicart.watchbox.core.ui.LocalLayoutMetrics
import space.nicart.watchbox.core.ui.adaptiveFocus
import space.nicart.watchbox.core.ui.rememberFocusInteraction
import space.nicart.watchbox.core.ui.wb

/**
 * Cinema-grade launch update modal.
 *
 * Appears only when a genuine update exists and has not been skipped. Dismissing outside
 * leaves the version un-skipped for the next launch; Skip remembers the refusal.
 */
@Composable
fun UpdatePromptDialog(
    state: UpdatePromptState,
    onDownload: () -> Unit,
    onSkip: () -> Unit,
    onDismiss: () -> Unit,
) {
    if (state is UpdatePromptState.Hidden) return

    val tokens = MaterialTheme.wb
    val isFocusDriven = LocalLayoutMetrics.current.isFocusDriven

    // A download in progress must not be dismissed out from under itself.
    val dismissable = state is UpdatePromptState.Available || state is UpdatePromptState.Failed
    val isError = state is UpdatePromptState.Failed
    val tone = if (isError) tokens.colors.danger else tokens.colors.accent
    val dialogShape = RoundedCornerShape(18.dp)

    Dialog(
        onDismissRequest = { if (dismissable) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .padding(horizontal = 20.dp)
                .fillMaxWidth()
                .widthIn(max = DIALOG_MAX_WIDTH)
                .clip(dialogShape)
                .background(tokens.colors.surfaceDialog)
                .border(1.dp, tokens.colors.borderStrong, dialogShape),
        ) {
            // Subtle top ambient wash echoing the revamped hero & player surfaces.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(104.dp)
                    .background(
                        Brush.verticalGradient(
                            0f to tone.copy(alpha = 0.16f),
                            0.6f to tone.copy(alpha = 0.04f),
                            1f to Color.Transparent,
                        ),
                    ),
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
            ) {
                // Header: icon badge + eyebrow/title + optional close button.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(tone.copy(alpha = 0.16f))
                            .border(1.dp, tone.copy(alpha = 0.34f), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = when (state) {
                                is UpdatePromptState.Failed -> Icons.Rounded.ErrorOutline
                                is UpdatePromptState.Available -> Icons.Rounded.AutoAwesome
                                else -> Icons.Rounded.SystemUpdate
                            },
                            contentDescription = null,
                            tint = tone,
                            modifier = Modifier.size(22.dp),
                        )
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            text = when (state) {
                                is UpdatePromptState.Available -> "APP UPDATE"
                                is UpdatePromptState.Downloading -> "DOWNLOADING UPDATE"
                                UpdatePromptState.Launching -> "INSTALLING UPDATE"
                                is UpdatePromptState.Failed -> "UPDATE ERROR"
                                UpdatePromptState.Hidden -> ""
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                letterSpacing = 1.1.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = tone,
                            maxLines = 1,
                        )
                        Text(
                            text = when (state) {
                                is UpdatePromptState.Available ->
                                    stringResource(R.string.update_available, state.update.versionName)

                                is UpdatePromptState.Downloading ->
                                    stringResource(R.string.update_downloading, state.percent)

                                UpdatePromptState.Launching -> stringResource(R.string.update_launching)
                                is UpdatePromptState.Failed ->
                                    stringResource(R.string.update_failed, state.message)

                                UpdatePromptState.Hidden -> ""
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = tokens.colors.textPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    if (dismissable && !isFocusDriven) {
                        val closeInteraction = rememberFocusInteraction()
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .adaptiveFocus(closeInteraction, RoundedCornerShape(10.dp), scale = false)
                                .clip(RoundedCornerShape(10.dp))
                                .background(tokens.colors.surfaceCard)
                                .border(1.dp, tokens.colors.borderSubtle, RoundedCornerShape(10.dp))
                                .clickable(
                                    interactionSource = closeInteraction,
                                    indication = LocalIndication.current,
                                    onClick = onDismiss,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.extensions_failed_dismiss),
                                tint = tokens.colors.textSecondary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }

                when (state) {
                    is UpdatePromptState.Available -> {
                        Spacer(Modifier.height(14.dp))

                        // Version delta strip: current -> target.
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            VersionChip(
                                text = "v${BuildConfig.VERSION_NAME}",
                                highlighted = false,
                            )
                            Text(
                                text = "→",
                                style = MaterialTheme.typography.labelMedium,
                                color = tokens.colors.textMuted,
                            )
                            VersionChip(
                                text = state.update.versionName.let {
                                    if (it.startsWith("v", ignoreCase = true)) it else "v$it"
                                },
                                highlighted = true,
                            )
                        }

                        state.update.releaseNotes.takeIf { it.isNotBlank() }?.let { notes ->
                            Spacer(Modifier.height(14.dp))
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(tokens.colors.surfaceCard)
                                    .border(1.dp, tokens.colors.borderSubtle, RoundedCornerShape(12.dp))
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.update_notes).uppercase(),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        letterSpacing = 0.8.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    color = tokens.colors.textSecondary,
                                )
                                // Scrollable and capped: long changelogs never push buttons off-screen.
                                Text(
                                    text = notes.trim(),
                                    style = MaterialTheme.typography.bodySmall.copy(lineHeight = 19.sp),
                                    color = tokens.colors.textMuted,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = NOTES_MAX_HEIGHT)
                                        .verticalScroll(rememberScrollState()),
                                )
                            }
                        }

                        Spacer(Modifier.height(18.dp))

                        // Update is focused on entry, so a remote press acts on the primary
                        // choice rather than landing wherever focus happened to be.
                        val updateFocus = remember { FocusRequester() }
                        LaunchedEffect(Unit) {
                            if (!isFocusDriven) return@LaunchedEffect
                            repeat(PROMPT_FOCUS_ATTEMPTS) {
                                withFrameNanos { }
                                runCatching { updateFocus.requestFocus() }
                                delay(PROMPT_FOCUS_RETRY_MS)
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            PromptButton(
                                label = stringResource(R.string.update_skip),
                                primary = false,
                                onClick = onSkip,
                                modifier = Modifier.weight(1f),
                            )
                            PromptButton(
                                label = stringResource(R.string.update_download),
                                icon = Icons.Rounded.Download,
                                primary = true,
                                onClick = onDownload,
                                focusRequester = updateFocus,
                                modifier = Modifier.weight(1.25f),
                            )
                        }
                    }

                    is UpdatePromptState.Downloading -> {
                        val animatedProgress by animateFloatAsState(
                            targetValue = (state.percent / 100f).coerceIn(0f, 1f),
                            animationSpec = tween(220),
                            label = "updateDownloadProgress",
                        )
                        Spacer(Modifier.height(18.dp))
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(tokens.colors.surfaceCard)
                                .border(1.dp, tokens.colors.borderSubtle, RoundedCornerShape(12.dp))
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = stringResource(R.string.update_download),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = tokens.colors.textSecondary,
                                )
                                Text(
                                    text = "${state.percent.coerceIn(0, 100)}%",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = tokens.colors.accent,
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(tokens.colors.surfaceElevated),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(animatedProgress.coerceAtLeast(0.02f))
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(tokens.colors.accent),
                                )
                            }
                        }
                    }

                    UpdatePromptState.Launching -> {
                        Spacer(Modifier.height(18.dp))
                        LinearProgressIndicator(
                            color = tokens.colors.accent,
                            trackColor = tokens.colors.surfaceElevated,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(4.dp)),
                        )
                    }

                    is UpdatePromptState.Failed -> {
                        Spacer(Modifier.height(16.dp))
                        PromptButton(
                            label = stringResource(R.string.extensions_failed_dismiss),
                            primary = true,
                            onClick = onDismiss,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    UpdatePromptState.Hidden -> Unit
                }
            }
        }
    }
}

@Composable
private fun VersionChip(
    text: String,
    highlighted: Boolean,
) {
    val tokens = MaterialTheme.wb
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(
                if (highlighted) tokens.colors.accent.copy(alpha = 0.16f) else tokens.colors.surfaceCard,
            )
            .border(
                width = 1.dp,
                color = if (highlighted) tokens.colors.accent.copy(alpha = 0.36f) else tokens.colors.borderSubtle,
                shape = shape,
            )
            .padding(horizontal = 9.dp, vertical = 4.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (highlighted) FontWeight.Bold else FontWeight.Medium,
            color = if (highlighted) tokens.colors.accent else tokens.colors.textSecondary,
        )
    }
}

@Composable
private fun PromptButton(
    label: String,
    primary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    focusRequester: FocusRequester? = null,
) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()
    val shape = RoundedCornerShape(12.dp)

    Row(
        modifier = modifier
            .then(focusRequester?.let { Modifier.focusRequester(it) } ?: Modifier)
            .adaptiveFocus(interaction, shape, scale = false)
            .clip(shape)
            .background(if (primary) tokens.colors.accent else tokens.colors.surfaceCard)
            .border(
                width = 1.dp,
                color = if (primary) tokens.colors.accent else tokens.colors.borderSubtle,
                shape = shape,
            )
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (primary) tokens.colors.onAccent else tokens.colors.textSecondary,
                modifier = Modifier.size(16.dp),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = if (primary) tokens.colors.onAccent else tokens.colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private val DIALOG_MAX_WIDTH = 440.dp

/** Keeps long release notes from pushing the buttons off-screen. */
private val NOTES_MAX_HEIGHT = 220.dp

/** Matches the focus retry used elsewhere; requestFocus succeeds before a node exists. */
private const val PROMPT_FOCUS_ATTEMPTS = 12
private const val PROMPT_FOCUS_RETRY_MS = 60L
