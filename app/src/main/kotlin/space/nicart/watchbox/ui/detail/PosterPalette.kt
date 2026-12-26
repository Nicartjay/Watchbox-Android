package space.nicart.watchbox.ui.detail

import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import coil.Coil
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import space.nicart.watchbox.core.ui.WbThemeTokens
import kotlin.math.abs

private val BrandBlue = Color(0xFF0068FF)
private val BrandBlueVariant = Color(0xFF0052CC)
private val BrandOrange = Color(0xFFF8B432)
private val BrandInkDark = Color(0xFF121216)
private val BrandTextMuted = Color(0xFF8B9096)

/** Extracted palette summary from a title's artwork. */
internal data class PosterPaletteSample(
    val bottomColor: Color,
    val accentColor: Color?,
)

/**
 * Pure JVM-testable dynamic detail theme derived from a poster's bottom-region color and
 * vibrant dominant accent color.
 *
 * Light posters (`luminance >= 0.42f`) yield a bright airy poster-tinted canvas with `#121216`
 * ink; dark posters yield a deep poster-tinted obsidian canvas with `#F5F7FA` ink. When
 * [sampledAccent] is provided, it drives the primary CTA and active highlights (lifted/darkened
 * as needed for readability and WCAG `>= 4.5:1` ink contrast); otherwise falls back to Basic Blue.
 */
internal fun deriveDynamicDetailTheme(
    sampledColor: Color,
    baseTokens: WbThemeTokens,
    sampledAccent: Color? = null,
): WbThemeTokens {
    val safeSample = sampledColor.copy(alpha = 1f)
    val isLight = safeSample.luminance() >= 0.42f

    var posterAccent = sampledAccent?.copy(alpha = 1f) ?: BrandBlue
    if (isLight && posterAccent.luminance() > 0.42f) {
        posterAccent = lerp(posterAccent, BrandInkDark, 0.34f)
    } else if (!isLight && posterAccent.luminance() < 0.14f) {
        posterAccent = lerp(posterAccent, Color.White, 0.30f)
    }
    var onAccent = if (contrastRatio(posterAccent, BrandInkDark) >= contrastRatio(posterAccent, Color.White)) {
        BrandInkDark
    } else {
        Color.White
    }
    if (contrastRatio(posterAccent, onAccent) < 4.5f) {
        val target = if (onAccent == Color.White) BrandInkDark else Color.White
        repeat(6) {
            if (contrastRatio(posterAccent, onAccent) < 4.5f) {
                posterAccent = lerp(posterAccent, target, 0.12f)
            }
        }
        onAccent = if (contrastRatio(posterAccent, BrandInkDark) >= contrastRatio(posterAccent, Color.White)) {
            BrandInkDark
        } else {
            Color.White
        }
    }
    val accentVariant = if (isLight) {
        lerp(posterAccent, Color.Black, 0.16f)
    } else {
        lerp(posterAccent, Color.White, 0.14f)
    }

    return if (isLight) {
        val bg = lerp(Color.White, safeSample, 0.14f)
        val surfaceLow = lerp(bg, BrandInkDark, 0.04f)
        val surfaceHigh = lerp(bg, BrandInkDark, 0.08f)
        baseTokens.copy(
            colors = baseTokens.colors.copy(
                isLight = true,
                background = bg,
                surface = bg,
                surfaceElevated = lerp(bg, Color.White, 0.60f),
                surfaceCard = lerp(bg, Color.White, 0.60f),
                surfaceContainerLow = surfaceLow,
                surfaceContainerHigh = surfaceHigh,
                surfaceSheet = lerp(bg, Color.White, 0.60f),
                surfaceDialog = lerp(bg, Color.White, 0.60f),
                surfacePopover = surfaceHigh,
                nativeChrome = bg,
                surfaceGlassRegular = bg.copy(alpha = 0.92f),
                surfaceGlassClear = bg.copy(alpha = 0.72f),
                glassRimTop = BrandInkDark.copy(alpha = 0.14f),
                glassRimBottom = BrandInkDark.copy(alpha = 0.06f),
                textPrimary = BrandInkDark,
                textSecondary = Color(0xFF5A606A),
                textMuted = BrandTextMuted,
                textDisabled = BrandTextMuted.copy(alpha = 0.38f),
                textInverse = Color.White,
                accent = posterAccent,
                accentStrong = accentVariant,
                onAccent = onAccent,
                heroPrimaryCta = posterAccent,
                heroOnPrimaryCta = onAccent,
                focusRing = posterAccent,
                focusBackground = lerp(bg, posterAccent, 0.14f),
                borderSubtle = BrandInkDark.copy(alpha = 0.10f),
                borderDefault = BrandInkDark.copy(alpha = 0.22f),
                borderStrong = BrandInkDark.copy(alpha = 0.36f),
                borderFocus = posterAccent,
                borderSelected = posterAccent.copy(alpha = 0.78f),
                warning = BrandOrange,
                overlayHover = BrandInkDark.copy(alpha = 0.05f),
                overlayPressed = BrandInkDark.copy(alpha = 0.10f),
                overlaySelected = posterAccent.copy(alpha = 0.12f),
                shimmer = BrandInkDark.copy(alpha = 0.06f),
                skeleton = surfaceHigh,
                playerTimelineTrack = BrandInkDark.copy(alpha = 0.14f),
                playerTimelineFill = posterAccent,
                playerBuffering = posterAccent,
            ),
        )
    } else {
        val rawBg = lerp(BrandInkDark, safeSample, 0.24f)
        val bg = if (rawBg.luminance() > 0.06f) {
            lerp(BrandInkDark, rawBg, 0.45f)
        } else {
            rawBg
        }
        val surfaceLow = lerp(bg, Color.White, 0.06f)
        val surfaceHigh = lerp(bg, Color.White, 0.11f)
        val textPrimary = Color(0xFFF5F7FA)
        val focusRing = lerp(posterAccent, Color.White, 0.28f)
        baseTokens.copy(
            colors = baseTokens.colors.copy(
                isLight = false,
                background = bg,
                surface = surfaceLow,
                surfaceElevated = surfaceLow,
                surfaceCard = surfaceHigh,
                surfaceContainerLow = surfaceLow,
                surfaceContainerHigh = surfaceHigh,
                surfaceSheet = surfaceLow,
                surfaceDialog = surfaceLow,
                surfacePopover = surfaceHigh,
                nativeChrome = bg,
                surfaceGlassRegular = surfaceLow.copy(alpha = 0.90f),
                surfaceGlassClear = bg.copy(alpha = 0.62f),
                glassRimTop = Color.White.copy(alpha = 0.16f),
                glassRimBottom = Color.White.copy(alpha = 0.06f),
                textPrimary = textPrimary,
                textSecondary = Color(0xFFB4B8C0),
                textMuted = BrandTextMuted,
                textDisabled = BrandTextMuted.copy(alpha = 0.38f),
                textInverse = bg,
                accent = posterAccent,
                accentStrong = if (sampledAccent == null) BrandBlueVariant else accentVariant,
                onAccent = onAccent,
                heroPrimaryCta = posterAccent,
                heroOnPrimaryCta = onAccent,
                focusRing = focusRing,
                focusBackground = lerp(bg, posterAccent, 0.24f),
                borderSubtle = Color.White.copy(alpha = 0.10f),
                borderDefault = Color.White.copy(alpha = 0.22f),
                borderStrong = Color.White.copy(alpha = 0.34f),
                borderFocus = focusRing,
                borderSelected = posterAccent.copy(alpha = 0.78f),
                warning = BrandOrange,
                overlayHover = Color.White.copy(alpha = 0.08f),
                overlayPressed = Color.White.copy(alpha = 0.14f),
                overlaySelected = Color.White.copy(alpha = 0.14f),
                shimmer = Color.White.copy(alpha = 0.08f),
                skeleton = surfaceLow,
                playerTimelineTrack = Color.White.copy(alpha = 0.26f),
                playerTimelineFill = posterAccent,
                playerBuffering = posterAccent,
            ),
        )
    }
}

/**
 * Samples the bottom 35% average color and vibrant dominant accent color of [imageUrl] on
 * [Dispatchers.Default], smoothly animating the resolved [WbThemeTokens].
 */
@Composable
internal fun rememberDynamicDetailTokens(
    imageUrl: String?,
    baseTokens: WbThemeTokens,
): WbThemeTokens {
    val context = LocalContext.current
    var sample by remember(imageUrl) { mutableStateOf<PosterPaletteSample?>(null) }

    LaunchedEffect(imageUrl) {
        if (imageUrl.isNullOrBlank()) {
            sample = null
            return@LaunchedEffect
        }
        sample = withContext(Dispatchers.Default) {
            runCatching {
                val request = ImageRequest.Builder(context)
                    .data(imageUrl)
                    .size(64)
                    .allowHardware(false)
                    .build()
                val result = Coil.imageLoader(context).execute(request) as? SuccessResult
                val drawable = result?.drawable as? BitmapDrawable
                val bitmap = drawable?.bitmap ?: return@runCatching null
                samplePosterPalette(bitmap)
            }.getOrNull()
        }
    }

    val target = remember(sample, baseTokens) {
        sample?.let {
            deriveDynamicDetailTheme(
                sampledColor = it.bottomColor,
                baseTokens = baseTokens,
                sampledAccent = it.accentColor,
            )
        } ?: baseTokens
    }

    val spec = tween<Color>(durationMillis = 360)
    val background by animateColorAsState(target.colors.background, spec, label = "detailBg")
    val surfaceLow by animateColorAsState(target.colors.surfaceContainerLow, spec, label = "detailLow")
    val surfaceHigh by animateColorAsState(target.colors.surfaceContainerHigh, spec, label = "detailHigh")
    val textPrimary by animateColorAsState(target.colors.textPrimary, spec, label = "detailInk")
    val textSecondary by animateColorAsState(target.colors.textSecondary, spec, label = "detailInk2")
    val accent by animateColorAsState(target.colors.accent, spec, label = "detailAccent")
    val onAccent by animateColorAsState(target.colors.onAccent, spec, label = "detailOnAccent")
    val borderSubtle by animateColorAsState(target.colors.borderSubtle, spec, label = "detailBorder1")
    val borderDefault by animateColorAsState(target.colors.borderDefault, spec, label = "detailBorder2")

    return remember(
        target,
        background,
        surfaceLow,
        surfaceHigh,
        textPrimary,
        textSecondary,
        accent,
        onAccent,
        borderSubtle,
        borderDefault,
    ) {
        target.copy(
            colors = target.colors.copy(
                background = background,
                surface = surfaceLow,
                surfaceElevated = surfaceLow,
                surfaceCard = surfaceHigh,
                surfaceContainerLow = surfaceLow,
                surfaceContainerHigh = surfaceHigh,
                surfaceSheet = surfaceLow,
                surfaceDialog = surfaceLow,
                surfacePopover = surfaceHigh,
                nativeChrome = background,
                textPrimary = textPrimary,
                textSecondary = textSecondary,
                accent = accent,
                onAccent = onAccent,
                heroPrimaryCta = accent,
                heroOnPrimaryCta = onAccent,
                borderSubtle = borderSubtle,
                borderDefault = borderDefault,
                borderSelected = accent.copy(alpha = 0.78f),
                playerTimelineFill = accent,
                playerBuffering = accent,
            ),
        )
    }
}

private fun samplePosterPalette(bitmap: Bitmap): PosterPaletteSample? {
    val width = bitmap.width
    val height = bitmap.height
    if (width <= 0 || height <= 0) return null

    val pixels = IntArray(width * height)
    bitmap.getPixels(pixels, 0, width, 0, 0, width, height)

    val bottomStartRow = (height * 0.65f).toInt().coerceIn(0, height - 1)
    var bottomR = 0L
    var bottomG = 0L
    var bottomB = 0L
    var bottomCount = 0L

    val bucketCount = 18
    val bucketWeight = FloatArray(bucketCount)
    val bucketR = FloatArray(bucketCount)
    val bucketG = FloatArray(bucketCount)
    val bucketB = FloatArray(bucketCount)

    for (y in 0 until height) {
        val rowOffset = y * width
        for (x in 0 until width) {
            val pixel = pixels[rowOffset + x]
            val alpha = (pixel ushr 24) and 0xFF
            if (alpha < 128) continue
            val r = (pixel ushr 16) and 0xFF
            val g = (pixel ushr 8) and 0xFF
            val b = pixel and 0xFF

            if (y >= bottomStartRow) {
                bottomR += r
                bottomG += g
                bottomB += b
                bottomCount++
            }

            val hsv = rgbToHsv(r / 255f, g / 255f, b / 255f)
            val hue = hsv[0]
            val sat = hsv[1]
            val value = hsv[2]
            if (sat < 0.22f || value < 0.18f || value > 0.96f) continue

            val score = sat * (1f - abs(value - 0.65f))
            val bucket = ((hue / 20f).toInt()).coerceIn(0, bucketCount - 1)
            bucketWeight[bucket] += score
            bucketR[bucket] += r * score
            bucketG[bucket] += g * score
            bucketB[bucket] += b * score
        }
    }

    if (bottomCount == 0L) return null

    val bottomColor = Color(
        red = (bottomR / bottomCount) / 255f,
        green = (bottomG / bottomCount) / 255f,
        blue = (bottomB / bottomCount) / 255f,
        alpha = 1f,
    )

    var bestBucket = -1
    var bestWeight = 0f
    for (i in 0 until bucketCount) {
        if (bucketWeight[i] > bestWeight) {
            bestWeight = bucketWeight[i]
            bestBucket = i
        }
    }

    val accentColor = if (bestBucket >= 0 && bestWeight > 0.5f) {
        val w = bucketWeight[bestBucket]
        Color(
            red = ((bucketR[bestBucket] / w) / 255f).coerceIn(0f, 1f),
            green = ((bucketG[bestBucket] / w) / 255f).coerceIn(0f, 1f),
            blue = ((bucketB[bestBucket] / w) / 255f).coerceIn(0f, 1f),
            alpha = 1f,
        )
    } else {
        null
    }

    return PosterPaletteSample(bottomColor = bottomColor, accentColor = accentColor)
}

/**
 * Extracts a vibrant accent color from [primaryUrl] (typically a transparent title logo PNG),
 * falling back to [fallbackUrl] (backdrop/poster) when the logo is monochrome/white, and
 * smoothly animating to [defaultColor] if neither yields a colorful swatch.
 */
@Composable
internal fun rememberDynamicAccentColor(
    primaryUrl: String?,
    fallbackUrl: String?,
    defaultColor: Color,
): Color {
    val context = LocalContext.current
    var sampled by remember(primaryUrl, fallbackUrl) { mutableStateOf<Color?>(null) }

    LaunchedEffect(primaryUrl, fallbackUrl) {
        sampled = withContext(Dispatchers.Default) {
            suspend fun loadAccent(url: String?): Color? {
                val clean = url?.trim()?.takeIf { it.isNotBlank() } ?: return null
                return runCatching {
                    val request = ImageRequest.Builder(context)
                        .data(clean)
                        .size(96)
                        .allowHardware(false)
                        .build()
                    val result = Coil.imageLoader(context).execute(request) as? SuccessResult
                    val drawable = result?.drawable as? BitmapDrawable
                    val bitmap = drawable?.bitmap ?: return@runCatching null
                    sampleVibrantAccentColor(bitmap)
                }.getOrNull()
            }
            loadAccent(primaryUrl) ?: loadAccent(fallbackUrl)
        }
    }

    val target = sampled ?: defaultColor
    val animated by animateColorAsState(
        targetValue = target,
        animationSpec = tween(durationMillis = 360),
        label = "dynamicBannerAccent",
    )
    return animated
}

/**
 * Scans all opaque pixels in [bitmap] (friendly to transparent PNG logos) and returns the
 * strongest colorful HSV hue bucket, or null when the artwork is monochrome/grayscale.
 */
internal fun sampleVibrantAccentColor(bitmap: Bitmap): Color? {
    val width = bitmap.width
    val height = bitmap.height
    if (width <= 0 || height <= 0) return null

    val pixels = IntArray(width * height)
    bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
    return sampleVibrantAccentFromPixels(pixels)
}

internal fun sampleVibrantAccentFromPixels(pixels: IntArray): Color? {
    if (pixels.isEmpty()) return null
    val bucketCount = 18
    val bucketWeight = FloatArray(bucketCount)
    val bucketR = FloatArray(bucketCount)
    val bucketG = FloatArray(bucketCount)
    val bucketB = FloatArray(bucketCount)

    for (pixel in pixels) {
        val alpha = (pixel ushr 24) and 0xFF
        if (alpha < 128) continue
        val r = (pixel ushr 16) and 0xFF
        val g = (pixel ushr 8) and 0xFF
        val b = pixel and 0xFF

        val hsv = rgbToHsv(r / 255f, g / 255f, b / 255f)
        val hue = hsv[0]
        val sat = hsv[1]
        val value = hsv[2]
        if (sat < 0.18f || value < 0.16f || value > 0.99f) continue

        val score = sat * (1f - abs(value - 0.68f) * 0.7f)
        val bucket = ((hue / 20f).toInt()).coerceIn(0, bucketCount - 1)
        bucketWeight[bucket] += score
        bucketR[bucket] += r * score
        bucketG[bucket] += g * score
        bucketB[bucket] += b * score
    }

    var bestBucket = -1
    var bestWeight = 0f
    for (i in 0 until bucketCount) {
        if (bucketWeight[i] > bestWeight) {
            bestWeight = bucketWeight[i]
            bestBucket = i
        }
    }
    if (bestBucket < 0 || bestWeight <= 0.35f) return null

    val w = bucketWeight[bestBucket]
    return Color(
        red = ((bucketR[bestBucket] / w) / 255f).coerceIn(0f, 1f),
        green = ((bucketG[bestBucket] / w) / 255f).coerceIn(0f, 1f),
        blue = ((bucketB[bestBucket] / w) / 255f).coerceIn(0f, 1f),
        alpha = 1f,
    )
}

/** Darkens overly bright accents so text on a crisp white pill button keeps >= 4.5:1 contrast. */
internal fun readableAccentOnWhite(accent: Color): Color {
    var candidate = accent.copy(alpha = 1f)
    repeat(8) {
        if (contrastRatio(candidate, Color.White) >= 4.5f) return candidate
        candidate = lerp(candidate, BrandInkDark, 0.18f)
    }
    return candidate
}

private fun contrastRatio(a: Color, b: Color): Float {
    val l1 = maxOf(a.luminance(), b.luminance())
    val l2 = minOf(a.luminance(), b.luminance())
    return (l1 + 0.05f) / (l2 + 0.05f)
}

/** Pure-Kotlin RGB (0..1) -> HSV (`[0..360, 0..1, 0..1]`). */
private fun rgbToHsv(r: Float, g: Float, b: Float): FloatArray {
    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    val delta = max - min
    val hue = when {
        delta == 0f -> 0f
        max == r -> 60f * (((g - b) / delta) % 6f)
        max == g -> 60f * (((b - r) / delta) + 2f)
        else -> 60f * (((r - g) / delta) + 4f)
    }.let { if (it < 0f) it + 360f else it }
    val sat = if (max == 0f) 0f else delta / max
    return floatArrayOf(hue, sat, max)
}
