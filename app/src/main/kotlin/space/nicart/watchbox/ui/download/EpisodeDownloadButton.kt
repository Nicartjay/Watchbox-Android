package space.nicart.watchbox.ui.download

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Pause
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
import space.nicart.watchbox.core.ui.rememberFocusInteraction
import space.nicart.watchbox.core.ui.wb
import space.nicart.watchbox.data.local.DownloadState

/**
 * Soft-rounded download control for one episode or film.
 *
 * Shows the current download state icon with a crisp bottom accent progress bar when active,
 * matching the soft-rounded rectangular design language across Detail, Library, and Downloads.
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
    val buttonShape = RoundedCornerShape(if (size >= 46.dp) 12.dp else 10.dp)

    val target = status?.fraction ?: 0f
    val fraction by animateFloatAsState(
        targetValue = target,
        animationSpec = tween(PROGRESS_TWEEN_MS),
        label = "downloadProgress",
    )

    val state = status?.state
    val isActiveDownload = fraction > 0f && fraction < 1f
    val isCompleted = state == DownloadState.COMPLETED && status?.unavailable != true

    val icon = when {
        status == null -> Icons.Rounded.Download
        status.unavailable -> Icons.Rounded.CloudOff
        state == DownloadState.COMPLETED -> Icons.Rounded.DownloadDone
        state == DownloadState.FAILED -> Icons.Rounded.ErrorOutline
        state == DownloadState.PAUSED -> Icons.Rounded.Download
        status.isRemuxed -> Icons.Rounded.Close
        else -> Icons.Rounded.Pause
    }

    val description = stringResource(
        when {
            status == null -> R.string.download_action_start
            status.unavailable -> R.string.download_action_unavailable
            state == DownloadState.COMPLETED -> R.string.download_action_delete
            state == DownloadState.FAILED -> R.string.download_action_retry
            state == DownloadState.PAUSED -> R.string.download_action_resume
            status.isRemuxed -> R.string.download_action_cancel
            else -> R.string.download_action_pause
        },
    )

    val tint = when {
        status == null -> tokens.colors.textPrimary
        status.unavailable -> tokens.colors.textMuted
        isCompleted -> tokens.colors.accent
        state == DownloadState.FAILED -> tokens.colors.danger
        else -> tokens.colors.textPrimary
    }

    val containerColor = when {
        isCompleted -> tokens.colors.accent.copy(alpha = 0.16f)
        isActiveDownload -> tokens.colors.surfaceCard.copy(alpha = 0.92f)
        else -> Color.Black.copy(alpha = 0.54f)
    }

    val borderColor = when {
        isCompleted || isActiveDownload -> tokens.colors.accent.copy(alpha = 0.45f)
        state == DownloadState.FAILED -> tokens.colors.danger.copy(alpha = 0.45f)
        else -> Color.White.copy(alpha = 0.16f)
    }

    Box(
        modifier = modifier
            .size(size)
            .adaptiveFocus(interaction, buttonShape, scale = false)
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
                    status.isRemuxed -> onDelete()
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
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(Color.White.copy(alpha = 0.18f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction.coerceIn(0f, 1f))
                        .height(3.dp)
                        .background(tokens.colors.accent),
                )
            }
        }
    }
}

private val ICON_SIZE = 20.dp
private const val PROGRESS_TWEEN_MS = 400
