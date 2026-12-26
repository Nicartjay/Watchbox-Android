package space.nicart.watchbox.ui.player

import space.nicart.watchbox.core.ui.GlassVariant
import space.nicart.watchbox.core.ui.LiquidGlassSurface
import space.nicart.watchbox.core.ui.WbTokens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import space.nicart.watchbox.core.ui.wb
import space.nicart.watchbox.core.ui.wbType
import space.nicart.watchbox.domain.formatTimecode
import kotlin.math.abs

/** Frosted soft-rounded HUD card for double-tap seek jumps. */
@Composable
fun SeekTapIndicator(
    accumulatedMs: Long,
    positionMs: Long,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.wb
    val type = MaterialTheme.wbType
    val cardShape = RoundedCornerShape(WbTokens.Radius.sheet)

    AnimatedVisibility(
        visible = accumulatedMs != 0L,
        enter = fadeIn(tween(90)),
        exit = fadeOut(tween(340)),
        modifier = modifier,
    ) {
        LiquidGlassSurface(
            shape = cardShape,
            variant = GlassVariant.Regular,
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = if (accumulatedMs < 0) {
                        Icons.Rounded.Replay10
                    } else {
                        Icons.Rounded.Forward10
                    },
                    contentDescription = null,
                    tint = tokens.colors.accent,
                    modifier = Modifier.size(30.dp),
                )

                Text(
                    text = buildString {
                        append(if (accumulatedMs < 0) '-' else '+')
                        append(abs(accumulatedMs) / 1000)
                        append('s')
                    },
                    style = type.titleSm,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                )

                Text(
                    text = formatTimecode(positionMs),
                    style = type.tabularSm,
                    color = tokens.colors.textSecondary,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

internal fun accumulateSeekTap(currentMs: Long, deltaMs: Long): Long {
    val sameDirection = currentMs == 0L || (currentMs < 0) == (deltaMs < 0)
    return if (sameDirection) currentMs + deltaMs else deltaMs
}
