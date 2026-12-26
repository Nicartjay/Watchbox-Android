package space.nicart.watchbox.ui.home

import android.graphics.Bitmap
import android.graphics.Canvas
import coil.size.Size
import coil.transform.Transformation
import kotlin.math.pow

/**
 * Port of WatchBox Desktop's `images::for_dark_background`: makes brand wordmarks readable on
 * very dark gray tiles by lifting black and very dark ink to crisp white while preserving vivid
 * brand colours (e.g., Netflix red, Prime Video blue, Hulu green, Crunchyroll orange, HBO Max's
 * purple "max", Peacock's rainbow feathers, Fuji TV's red dot, TV Tokyo's red "T").
 *
 * - Logos that are dim all over (e.g. Disney+'s dark teal) lift to white completely.
 * - Logos baked onto their own solid opaque square/rectangle (icon badges) are left untouched.
 */
object DarkBackgroundLogoTransformation : Transformation {

    override val cacheKey: String = "watchbox-dark-logo-v1"

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val width = input.width
        val height = input.height
        if (width <= 0 || height <= 0) return input

        val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        Canvas(out).drawBitmap(input, 0f, 0f, null)

        val pixels = IntArray(width * height)
        out.getPixels(pixels, 0, width, 0, 0, width, height)
        if (liftDarkLogoPixels(pixels)) {
            out.setPixels(pixels, 0, width, 0, 0, width, height)
        }
        return out
    }
}

private const val DARK_LUMA_THRESHOLD = 0.10f
private const val DIM_LUMA_THRESHOLD = 0.15f

private val SRGB_TO_LINEAR = FloatArray(256) { i ->
    val c = i / 255f
    if (c <= 0.04045f) c / 12.92f else ((c + 0.055f) / 1.055f).pow(2.4f)
}

/**
 * In-place ARGB pixel transform mirroring WatchBox Desktop's `for_dark_background`.
 * Returns `true` when at least one pixel was lifted to white.
 */
internal fun liftDarkLogoPixels(pixels: IntArray): Boolean {
    val total = pixels.size
    if (total == 0) return false

    var opaque = 0
    for (p in pixels) {
        if ((p ushr 24) > 200) opaque++
    }
    // Solid opaque card/icon (no transparent background): keep its original artwork untouched.
    if (opaque.toLong() * 100L >= total.toLong() * 85L) return false

    var inked = 0
    var dim = 0
    for (p in pixels) {
        val a = p ushr 24
        if (a >= 128) {
            inked++
            if (relativeLuminance(p) < DIM_LUMA_THRESHOLD) dim++
        }
    }
    val allDim = inked > 0 && dim.toLong() * 100L >= inked.toLong() * 95L

    var changed = false
    for (i in pixels.indices) {
        val p = pixels[i]
        val a = p ushr 24
        if (a == 0) continue
        if (allDim || relativeLuminance(p) < DARK_LUMA_THRESHOLD) {
            pixels[i] = (a shl 24) or 0x00FFFFFF
            changed = true
        }
    }
    return changed
}

private fun relativeLuminance(argb: Int): Float {
    val r = (argb ushr 16) and 0xFF
    val g = (argb ushr 8) and 0xFF
    val b = argb and 0xFF
    return 0.2126f * SRGB_TO_LINEAR[r] +
        0.7152f * SRGB_TO_LINEAR[g] +
        0.0722f * SRGB_TO_LINEAR[b]
}
