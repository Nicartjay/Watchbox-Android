package space.nicart.watchbox.ui.detail

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Size
import coil.transform.Transformation
import kotlin.math.max
import kotlin.math.min

/** Tight non-transparent pixel bounding box inside an ARGB bitmap (`right`/`bottom` inclusive). */
internal data class LogoTrimBounds(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
) {
    val width: Int get() = right - left + 1
    val height: Int get() = bottom - top + 1
}

/**
 * Trims invisible transparent padding around TMDB title logos so tall/stacked logos or loosely
 * padded PNGs fill their allotted hero height instead of shrinking inside empty transparent space.
 */
object TrimTransparentLogoTransformation : Transformation {

    override val cacheKey: String = "watchbox-trim-logo-v1"

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val width = input.width
        val height = input.height
        if (width <= 8 || height <= 8) return input

        // Convert safely to software ARGB_8888 (handles hardware bitmaps from Coil).
        val software = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        Canvas(software).drawBitmap(input, 0f, 0f, null)

        val pixels = IntArray(width * height)
        software.getPixels(pixels, 0, width, 0, 0, width, height)
        val bounds = computeOpaqueLogoBounds(pixels, width, height) ?: return software

        val cropped = Bitmap.createBitmap(software, bounds.left, bounds.top, bounds.width, bounds.height)
        if (cropped !== software) {
            software.recycle()
        }
        return cropped
    }
}

private const val TRIM_ALPHA_THRESHOLD = 12
private const val TRIM_MARGIN_PX = 2
private const val TRIM_MIN_SAVINGS_PX = 4

/**
 * Scans an ARGB pixel buffer for its tight non-transparent bounding box (plus a small 2px edge
 * margin so anti-aliased strokes/glows never clip). Returns `null` if the image is fully
 * transparent or already tightly framed.
 */
internal fun computeOpaqueLogoBounds(
    pixels: IntArray,
    width: Int,
    height: Int,
    alphaThreshold: Int = TRIM_ALPHA_THRESHOLD,
): LogoTrimBounds? {
    if (width <= 0 || height <= 0 || pixels.size < width * height) return null

    var minX = width
    var minY = height
    var maxX = -1
    var maxY = -1

    for (y in 0 until height) {
        val rowOffset = y * width
        for (x in 0 until width) {
            val alpha = (pixels[rowOffset + x] ushr 24) and 0xFF
            if (alpha > alphaThreshold) {
                if (x < minX) minX = x
                if (x > maxX) maxX = x
                if (y < minY) minY = y
                if (y > maxY) maxY = y
            }
        }
    }

    if (maxX < minX || maxY < minY) return null

    val left = max(0, minX - TRIM_MARGIN_PX)
    val top = max(0, minY - TRIM_MARGIN_PX)
    val right = min(width - 1, maxX + TRIM_MARGIN_PX)
    val bottom = min(height - 1, maxY + TRIM_MARGIN_PX)

    val trimmedWidth = right - left + 1
    val trimmedHeight = bottom - top + 1
    val savedX = width - trimmedWidth
    val savedY = height - trimmedHeight
    if (savedX < TRIM_MIN_SAVINGS_PX && savedY < TRIM_MIN_SAVINGS_PX) return null

    return LogoTrimBounds(left = left, top = top, right = right, bottom = bottom)
}

/**
 * Computes aspect-ratio-aware rendered `(widthDp, heightDp)` for a detail title logo.
 *
 * Wide single-line wordmarks (`aspect >= 3.2`) cap near [wideMaxHeightDp] so they span
 * [maxWidthDp] cleanly without vertical bloat, while tall / stacked / square logos
 * (`aspect <= 1.6`) expand smoothly up to [tallMaxHeightDp] so they carry balanced visual weight
 * instead of shrinking down into a tiny corner badge.
 */
internal fun detailLogoBoundsForAspect(
    aspectRatio: Float,
    maxWidthDp: Float,
    wideMaxHeightDp: Float,
    tallMaxHeightDp: Float,
): Pair<Float, Float> {
    if (!aspectRatio.isFinite() || aspectRatio <= 0f || maxWidthDp <= 0f) {
        return maxWidthDp.coerceAtLeast(0f) to wideMaxHeightDp.coerceAtLeast(0f)
    }
    val tallRatio = 1.6f
    val wideRatio = 3.2f
    val t = ((aspectRatio - tallRatio) / (wideRatio - tallRatio)).coerceIn(0f, 1f)
    val maxHeightDp = tallMaxHeightDp + (wideMaxHeightDp - tallMaxHeightDp) * t

    // Fit tightly inside (maxWidthDp x maxHeightDp) preserving the trimmed logo's aspect ratio.
    val heightAtMaxWidth = maxWidthDp / aspectRatio
    return if (heightAtMaxWidth <= maxHeightDp) {
        maxWidthDp to heightAtMaxWidth
    } else {
        (maxHeightDp * aspectRatio) to maxHeightDp
    }
}

/**
 * Detail-screen TMDB title logo with transparent-padding trimming and aspect-ratio-aware sizing
 * so tall, stacked, and square logos appear bold and balanced alongside wide wordmarks.
 */
@Composable
fun DetailTitleLogo(
    url: String,
    contentDescription: String,
    maxWidth: Dp,
    wideMaxHeight: Dp,
    tallMaxHeight: Dp,
    modifier: Modifier = Modifier,
    alignment: Alignment = Alignment.BottomStart,
) {
    val context = LocalContext.current
    val request = remember(context, url) {
        ImageRequest.Builder(context)
            .data(url)
            .memoryCacheKey("$url#detail-logo-trim")
            .diskCacheKey(url)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .precision(Precision.EXACT)
            .transformations(TrimTransparentLogoTransformation)
            .crossfade(220)
            .build()
    }
    var intrinsicAspect by remember(url) { mutableStateOf<Float?>(null) }

    BoxWithConstraints(
        modifier = modifier,
        contentAlignment = alignment,
    ) {
        val availableWidth = if (this.maxWidth.value.isFinite() && this.maxWidth > 0.dp) {
            minOf(maxWidth, this.maxWidth)
        } else {
            maxWidth
        }

        val imageModifier = intrinsicAspect?.let { aspect ->
            val (w, h) = detailLogoBoundsForAspect(
                aspectRatio = aspect,
                maxWidthDp = availableWidth.value,
                wideMaxHeightDp = wideMaxHeight.value,
                tallMaxHeightDp = tallMaxHeight.value,
            )
            Modifier.size(width = w.dp, height = h.dp)
        } ?: Modifier
            .widthIn(max = availableWidth)
            .size(width = availableWidth, height = wideMaxHeight)

        AsyncImage(
            model = request,
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            alignment = alignment,
            filterQuality = FilterQuality.High,
            onState = { state ->
                if (state is AsyncImagePainter.State.Success) {
                    val s = state.painter.intrinsicSize
                    if (s.width.isFinite() && s.height.isFinite() && s.width > 0f && s.height > 0f) {
                        intrinsicAspect = s.width / s.height
                    }
                }
            },
            modifier = imageModifier,
        )
    }
}
