package space.nicart.watchbox.ui.download

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import space.nicart.watchbox.R
import space.nicart.watchbox.core.ui.adaptiveFocus
import space.nicart.watchbox.core.ui.cinemaPressScale
import space.nicart.watchbox.core.ui.rememberFocusInteraction
import space.nicart.watchbox.core.ui.wb
import space.nicart.watchbox.data.local.DownloadState

/**
 * Outlined circular download control matching the Cinevia editorial design language.
 */
@Composable
fun EpisodeDownloadButton(
    status: EpisodeDownloadStatus?,
    onDownload: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()
    val buttonShape = CircleShape

    val target = status?.fraction ?: 0f
    val fraction by animateFloatAsState(
        targetValue = target,
        animationSpec = tween(PROGRESS_TWEEN_MS),
        label = "downloadProgress",
    )

    val state = status?.state
    val isActiveDownload = (state == DownloadState.QUEUED || state == DownloadState.DOWNLOADING) &&
        status?.unavailable != true
    val isDeterminate = state == DownloadState.DOWNLOADING && fraction > 0.005f && fraction < 1f
    val isCompleted = state == DownloadState.COMPLETED && status?.unavailable != true

    val icon = when {
        status == null -> Icons.Rounded.Download
        status.unavailable -> Icons.Rounded.CloudOff
        state == DownloadState.COMPLETED -> Icons.Rounded.DownloadDone
        state == DownloadState.FAILED -> Icons.Rounded.ErrorOutline
        state == DownloadState.PAUSED -> Icons.Rounded.Download
        !status.canPause -> Icons.Rounded.Close
        else -> Icons.Rounded.Pause
    }

    val description = stringResource(
        when {
            status == null -> R.string.download_action_start
            status.unavailable -> R.string.download_action_unavailable
            state == DownloadState.COMPLETED -> R.string.download_action_delete
            state == DownloadState.FAILED -> R.string.download_action_retry
            state == DownloadState.PAUSED -> R.string.download_action_resume
            !status.canPause -> R.string.download_action_cancel
            else -> R.string.download_action_pause
        },
    )

    val tint = when {
        status == null -> tokens.colors.textSecondary
        status.unavailable -> tokens.colors.textMuted
        isCompleted -> tokens.colors.accent
        state == DownloadState.FAILED -> tokens.colors.danger
        else -> tokens.colors.textPrimary
    }

    val containerColor = when {
        isCompleted -> tokens.colors.accent.copy(alpha = 0.14f)
        isActiveDownload -> tokens.colors.surfaceContainerLow
        else -> Color.Transparent
    }

    val borderColor = when {
        isCompleted || isActiveDownload -> tokens.colors.accent.copy(alpha = 0.72f)
        state == DownloadState.FAILED -> tokens.colors.danger.copy(alpha = 0.65f)
        else -> tokens.colors.borderDefault
    }

    Box(
        modifier = modifier
            .size(size)
            .adaptiveFocus(interaction, buttonShape, scale = false)
            .cinemaPressScale(interaction)
            .clip(buttonShape)
            .background(containerColor)
            .border(1.dp, borderColor, buttonShape)
            .combinedClickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onLongClick = onDelete.takeIf { status != null },
            ) {
                when {
                    status?.unavailable == true -> Unit
                    status == null -> onDownload()
                    state == DownloadState.COMPLETED -> onDelete()
                    state == DownloadState.FAILED -> onResume()
                    state == DownloadState.PAUSED -> onResume()
                    !status.canPause -> onDelete()
                    else -> onPause()
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = tint,
            modifier = Modifier.size(ICON_SIZE),
        )

        if (isActiveDownload) {
            if (isDeterminate) {
                CircularProgressIndicator(
                    progress = { fraction.coerceIn(0f, 1f) },
                    color = tokens.colors.accent,
                    trackColor = tokens.colors.borderSubtle,
                    strokeWidth = 2.dp,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(1.dp),
                )
            } else {
                CircularProgressIndicator(
                    color = tokens.colors.accent,
                    trackColor = tokens.colors.borderSubtle,
                    strokeWidth = 2.dp,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(1.dp),
                )
            }
        }
    }
}

private val ICON_SIZE = 18.dp
private const val PROGRESS_TWEEN_MS = 400

/**
 * Outlined circular batch-download trigger shown beside Play/Resume on multi-episode series.
 * Matches [EpisodeDownloadButton]'s exact visual footprint and shows an indeterminate progress
 * ring while the batch coordinator is actively queuing episodes.
 */
@Composable
fun BatchSeriesDownloadButton(
    isRunning: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()
    val buttonShape = CircleShape
    val borderColor = if (isRunning) tokens.colors.accent.copy(alpha = 0.72f) else tokens.colors.borderDefault
    val containerColor = if (isRunning) tokens.colors.surfaceContainerLow else Color.Transparent

    Box(
        modifier = modifier
            .size(size)
            .adaptiveFocus(interaction, buttonShape, scale = false)
            .cinemaPressScale(interaction)
            .clip(buttonShape)
            .background(containerColor)
            .border(1.dp, borderColor, buttonShape)
            .combinedClickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.Download,
            contentDescription = stringResource(R.string.download_batch_title),
            tint = if (isRunning) tokens.colors.accent else tokens.colors.textSecondary,
            modifier = Modifier.size(ICON_SIZE),
        )
        if (isRunning) {
            CircularProgressIndicator(
                color = tokens.colors.accent,
                trackColor = tokens.colors.borderSubtle,
                strokeWidth = 2.dp,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(1.dp),
            )
        }
    }
}
