package space.nicart.watchbox.ui.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import space.nicart.watchbox.R
import space.nicart.watchbox.core.ui.wb
import space.nicart.watchbox.ui.download.BatchDownloadState

/**
 * Compact live status banner shown on DetailScreen while a series batch download is resolving
 * episodes and queuing them on the selected server & quality.
 */
@Composable
internal fun BatchDownloadProgressBar(
    state: BatchDownloadState,
    onStop: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!state.isVisible) return
    val tokens = MaterialTheme.wb
    val shape = RoundedCornerShape(16.dp)
    val serverMeta = listOfNotNull(
        state.serverLabel.takeIf { it.isNotBlank() },
        state.qualityLabel.takeIf { it.isNotBlank() },
    ).joinToString(" · ")

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 14.dp)
            .clip(shape)
            .background(tokens.colors.surfaceContainerLow)
            .border(1.dp, tokens.colors.borderSubtle, shape)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(tokens.colors.accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = null,
                    tint = tokens.colors.accent,
                    modifier = Modifier.size(18.dp),
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = when {
                        state.isRunning -> stringResource(
                            R.string.download_batch_preparing,
                            state.currentEpisodeLabel.ifBlank { "..." },
                            state.processed,
                            state.total,
                        )
                        state.failed > 0 -> stringResource(
                            R.string.download_batch_complete_with_failures,
                            state.queued,
                            state.failed,
                        )
                        else -> stringResource(
                            R.string.download_batch_complete,
                            state.queued,
                            state.total,
                        )
                    },
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = tokens.colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (serverMeta.isNotBlank()) {
                    Text(
                        text = serverMeta,
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.colors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (!state.lastError.isNullOrBlank()) {
                    Text(
                        text = state.lastError,
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.colors.danger,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            TextButton(onClick = if (state.isRunning) onStop else onDismiss) {
                Text(
                    text = stringResource(
                        if (state.isRunning) R.string.download_short_reels_stop_adding else R.string.download_batch_dismiss,
                    ),
                    color = if (state.isRunning) tokens.colors.danger else tokens.colors.accent,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }

        if (state.isRunning) {
            LinearProgressIndicator(
                progress = { if (state.total > 0) state.processed.toFloat() / state.total else 0f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(999.dp)),
                color = tokens.colors.accent,
                trackColor = tokens.colors.surfaceContainerHigh,
            )
        }
    }
}
