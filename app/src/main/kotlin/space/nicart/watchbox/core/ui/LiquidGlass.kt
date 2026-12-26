package space.nicart.watchbox.core.ui

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp

/**
 * Functional-layer Liquid Glass materials and GPU cinema surface effects.
 *
 * Strictly adheres to the two-layer discipline:
 *  - **Content layer** (posters, stills, rows, text lists): borderless opaque/tonal surfaces, never glass.
 *  - **Functional layer** (floating nav capsule, expanding rail, floating headers, player HUD,
 *    Skip Intro pill, drawers, dialogs): translucent Liquid Glass with curved top-to-bottom specular rim.
 *
 * AGSL `RuntimeShader` passes are gated at `Build.VERSION.SDK_INT >= 33` (Android 13+) and only
 * applied to background backdrop layers — never wrapping foreground text or icons, keeping labels
 * 100% sharp on every device.
 */
enum class GlassVariant {
    /** Frosted dark surface for floating nav docks, expanded rails, drawers, and modals. */
    Regular,

    /** High-translucency glass with 35–42% dimming layer for controls floating directly over artwork/video. */
    Clear,

    /** Accent-tinted functional glass for single high-priority actions (max 1–2 per viewport). */
    Prominent,
}

enum class ScrollEdge {
    TOP,
    BOTTOM,
}

/**
 * Styles a **functional layer** container (dock, pill, drawer, modal) with Liquid Glass.
 */
@Composable
fun Modifier.liquidGlass(
    shape: Shape,
    variant: GlassVariant = GlassVariant.Regular,
    tintColor: Color? = null,
    borderAlphaMultiplier: Float = 1f,
): Modifier {
    val tokens = MaterialTheme.wb
    val isLight = tokens.colors.isLight

    val fillBrush = when (variant) {
        GlassVariant.Regular -> Brush.verticalGradient(
            colors = if (isLight) {
                listOf(
                    tokens.colors.surface.copy(alpha = 0.94f),
                    tokens.colors.surface.copy(alpha = 0.88f),
                )
            } else {
                listOf(
                    tokens.colors.surfaceGlassRegular.copy(alpha = 0.90f),
                    tokens.colors.surfaceElevated.copy(alpha = 0.94f),
                )
            },
        )

        GlassVariant.Clear -> Brush.verticalGradient(
            colors = if (isLight) {
                listOf(
                    tokens.colors.surface.copy(alpha = 0.86f),
                    tokens.colors.background.copy(alpha = 0.78f),
                )
            } else {
                listOf(
                    tokens.colors.surfaceGlassClear.copy(alpha = 0.62f),
                    Color.Black.copy(alpha = 0.44f),
                )
            },
        )

        GlassVariant.Prominent -> {
            val base = tintColor ?: tokens.colors.accent
            Brush.verticalGradient(
                colors = listOf(
                    base.copy(alpha = if (isLight) 0.16f else 0.30f),
                    base.copy(alpha = if (isLight) 0.10f else 0.16f),
                ),
            )
        }
    }

    val topRimAlpha = when (variant) {
        GlassVariant.Regular -> if (isLight) 0.14f else 0.22f
        GlassVariant.Clear -> if (isLight) 0.16f else 0.28f
        GlassVariant.Prominent -> if (isLight) 0.24f else 0.36f
    } * borderAlphaMultiplier

    val midRimAlpha = when (variant) {
        GlassVariant.Regular -> if (isLight) 0.08f else 0.08f
        GlassVariant.Clear -> if (isLight) 0.10f else 0.10f
        GlassVariant.Prominent -> if (isLight) 0.14f else 0.14f
    } * borderAlphaMultiplier

    val bottomRimAlpha = when (variant) {
        GlassVariant.Regular -> if (isLight) 0.05f else 0.05f
        GlassVariant.Clear -> if (isLight) 0.06f else 0.08f
        GlassVariant.Prominent -> if (isLight) 0.10f else 0.10f
    } * borderAlphaMultiplier

    val rimColor = if (isLight) Color(0xFF121216) else Color.White
    val rimBrush = Brush.verticalGradient(
        0.0f to rimColor.copy(alpha = topRimAlpha.coerceIn(0f, 1f)),
        0.45f to rimColor.copy(alpha = midRimAlpha.coerceIn(0f, 1f)),
        1.0f to rimColor.copy(alpha = bottomRimAlpha.coerceIn(0f, 1f)),
    )

    return this
        .clip(shape)
        .background(fillBrush)
        .border(width = 0.85.dp, brush = rimBrush, shape = shape)
}

/**
 * Container whose background layer carries an API 33+ AGSL optical sheen & micro-grain pass
 * beneath crisp un-shaded foreground content. Falls back cleanly to standard [liquidGlass] on API 24–32.
 */
@Composable
fun LiquidGlassSurface(
    shape: Shape,
    modifier: Modifier = Modifier,
    variant: GlassVariant = GlassVariant.Regular,
    tintColor: Color? = null,
    borderAlphaMultiplier: Float = 1f,
    contentAlignment: Alignment = Alignment.Center,
    content: @Composable BoxScope.() -> Unit,
) {
    val reduceMotion = LocalReduceMotion.current

    Box(
        modifier = modifier.clip(shape),
        contentAlignment = contentAlignment,
    ) {
        val bgModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !reduceMotion) {
            Modifier
                .matchParentSize()
                .liquidGlass(shape, variant, tintColor, borderAlphaMultiplier)
                .agslGlassOptics()
        } else {
            Modifier
                .matchParentSize()
                .liquidGlass(shape, variant, tintColor, borderAlphaMultiplier)
        }
        Spacer(modifier = bgModifier)
        content()
    }
}

/**
 * Soft scroll-edge scrim that melts scrolling content under floating bars/docks instead of
 * drawing a hard opaque boundary.
 */
fun Modifier.scrollEdgeScrim(
    edge: ScrollEdge,
    color: Color,
    intensity: Float = 1f,
): Modifier {
    val a = intensity.coerceIn(0f, 1f)
    val brush = when (edge) {
        ScrollEdge.TOP -> Brush.verticalGradient(
            0.00f to color.copy(alpha = 0.88f * a),
            0.55f to color.copy(alpha = 0.44f * a),
            1.00f to Color.Transparent,
        )

        ScrollEdge.BOTTOM -> Brush.verticalGradient(
            0.00f to Color.Transparent,
            0.45f to color.copy(alpha = 0.56f * a),
            1.00f to color.copy(alpha = 0.94f * a),
        )
    }
    return this.background(brush)
}

/**
 * Subtle dithering film grain applied to full-bleed hero scrims on Android 13+ (API 33+) to
 * eliminate 8-bit dark gradient banding on OLED screens. Pure no-op on API < 33 or Reduce Motion.
 */
@Composable
fun CinemaHeroGrainOverlay(
    modifier: Modifier = Modifier,
    intensity: Float = 0.028f,
) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    if (LocalReduceMotion.current) return

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .agslFilmGrain(intensity = intensity),
    )
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun Modifier.agslGlassOptics(): Modifier {
    val shader = remember { RuntimeShader(GLASS_OPTICS_AGSL) }
    return this
        .onSizeChanged { size ->
            shader.setFloatUniform(
                "resolution",
                size.width.toFloat().coerceAtLeast(1f),
                size.height.toFloat().coerceAtLeast(1f),
            )
        }
        .graphicsLayer {
            renderEffect = RenderEffect
                .createRuntimeShaderEffect(shader, "image")
                .asComposeRenderEffect()
        }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun Modifier.agslFilmGrain(intensity: Float): Modifier {
    val shader = remember { RuntimeShader(FILM_GRAIN_AGSL) }
    return this.graphicsLayer {
        shader.setFloatUniform("intensity", intensity)
        renderEffect = RenderEffect
            .createRuntimeShaderEffect(shader, "image")
            .asComposeRenderEffect()
    }
}

// Single-pass specular refraction sheen + micro-dither for Liquid Glass backgrounds.
private const val GLASS_OPTICS_AGSL = """
uniform float2 resolution;
uniform shader image;

float hash12(float2 p) {
    float3 p3 = fract(float3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

half4 main(float2 fragCoord) {
    half4 base = image.eval(fragCoord);
    float2 uv = fragCoord / max(resolution, float2(1.0, 1.0));
    float topSheen = smoothstep(0.28, 0.0, uv.y) * 0.045;
    float edgeHighlight = smoothstep(0.42, 0.5, max(abs(uv.x - 0.5), abs(uv.y - 0.5))) * 0.03;
    float grain = (hash12(fragCoord) - 0.5) * 0.015;
    half3 col = clamp(base.rgb + half3(topSheen + edgeHighlight + grain), 0.0, 1.0);
    return half4(col, base.a);
}
"""

// Lightweight static spatial dither to eliminate OLED dark gradient banding without jitter.
private const val FILM_GRAIN_AGSL = """
uniform float intensity;
uniform shader image;

float hash12(float2 p) {
    float3 p3 = fract(float3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

half4 main(float2 fragCoord) {
    half4 base = image.eval(fragCoord);
    float n = (hash12(fragCoord) - 0.5) * intensity;
    return half4(clamp(base.rgb + half3(n), 0.0, 1.0), base.a);
}
"""
