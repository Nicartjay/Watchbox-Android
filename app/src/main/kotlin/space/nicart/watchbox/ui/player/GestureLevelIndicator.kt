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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeMute
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import space.nicart.watchbox.core.ui.wb
import space.nicart.watchbox.core.ui.wbType
import kotlin.math.roundToInt

/** Frosted soft-rounded HUD card shown while dragging brightness or volume. */
@Composable
fun GestureLevelIndicator(
    gesture: VerticalGesture,
    level: Float,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.wb
    val type = MaterialTheme.wbType
    var lastGesture by remember { mutableStateOf(VerticalGesture.NONE) }
    val displayedGesture = retainedLevelGesture(lastGesture, gesture)
    SideEffect { lastGesture = displayedGesture }

    val cardShape = RoundedCornerShape(WbTokens.Radius.sheet)
    val barShape = RoundedCornerShape(WbTokens.Radius.glassCapsule)

    AnimatedVisibility(
        visible = gesture != VerticalGesture.NONE,
        enter = fadeIn(tween(120)),
        exit = fadeOut(tween(240)),
        modifier = modifier,
    ) {
        LiquidGlassSurface(
            shape = cardShape,
            variant = GlassVariant.Regular,
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 22.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = when {
                        displayedGesture == VerticalGesture.BRIGHTNESS -> Icons.Rounded.Brightness6
                        level <= 0.01f -> Icons.AutoMirrored.Rounded.VolumeMute
                        else -> Icons.AutoMirrored.Rounded.VolumeUp
                    },
                    contentDescription = null,
                    tint = tokens.colors.accent,
                    modifier = Modifier.size(26.dp),
                )

                Text(
                    text = "${(level.coerceIn(0f, 1f) * 100).roundToInt()}%",
                    style = type.tabularMd,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )

                Box(
                    modifier = Modifier
                        .width(5.dp)
                        .height(68.dp)
                        .clip(barShape)
                        .background(Color.White.copy(alpha = 0.22f)),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .fillMaxHeight(level.coerceIn(0f, 1f))
                            .clip(barShape)
                            .background(tokens.colors.accent),
                    )
                }
            }
        }
    }
}
