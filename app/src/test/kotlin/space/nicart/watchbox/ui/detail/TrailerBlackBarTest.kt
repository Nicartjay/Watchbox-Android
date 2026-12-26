package space.nicart.watchbox.ui.detail

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrailerBlackBarTest {

    private fun frame(
        width: Int = 64,
        height: Int = 36,
        topBar: Int = 0,
        bottomBar: Int = 0,
        leftBar: Int = 0,
        rightBar: Int = 0,
        contentArgb: Int = 0xFF8899AA.toInt(),
        barArgb: Int = 0xFF000000.toInt(),
    ): IntArray {
        val pixels = IntArray(width * height)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val inBar = y < topBar || y >= height - bottomBar || x < leftBar || x >= width - rightBar
                pixels[y * width + x] = if (inBar) barArgb else contentArgb
            }
        }
        return pixels
    }

    @Test
    fun `clean 16 by 9 frame reports zero bars`() {
        val bars = detectBlackBars(frame(), width = 64, height = 36)
        assertNotNull(bars)
        assertFalse(bars!!.hasBars)
        assertEquals(0f, bars.verticalBarFraction, 0.001f)
        assertEquals(0f, bars.horizontalBarFraction, 0.001f)
    }

    @Test
    fun `letterboxed 2_39 by 1 frame detects symmetric vertical bars`() {
        // 5px top + 5px bottom on 36px frame => ~13.9% per edge
        val bars = detectBlackBars(frame(topBar = 5, bottomBar = 5), width = 64, height = 36)
        assertNotNull(bars)
        assertEquals(5f / 36f, bars!!.verticalBarFraction, 0.005f)
        assertEquals(0f, bars.horizontalBarFraction, 0.001f)
    }

    @Test
    fun `pillarboxed frame detects symmetric horizontal bars`() {
        // 9px left + 9px right on 64px frame => ~14.1% per edge
        val bars = detectBlackBars(frame(leftBar = 9, rightBar = 9), width = 64, height = 36)
        assertNotNull(bars)
        assertEquals(0f, bars!!.verticalBarFraction, 0.001f)
        assertEquals(9f / 64f, bars.horizontalBarFraction, 0.005f)
    }

    @Test
    fun `one-sided dark sky is rejected instead of falsely zooming`() {
        // Dark top (night sky) with bright bottom is NOT a letterbox bar
        val bars = detectBlackBars(frame(topBar = 8, bottomBar = 0), width = 64, height = 36)
        assertNotNull(bars)
        assertFalse(bars!!.hasBars)
    }

    @Test
    fun `all black frame returns null`() {
        val black = IntArray(64 * 36) { 0xFF000000.toInt() }
        assertNull(detectBlackBars(black, width = 64, height = 36))
    }

    @Test
    fun `confirmBlackBars requires two frames and takes minimum thickness`() {
        // Single sample never triggers zoom
        val single = confirmBlackBars(listOf(BlackBarBounds(verticalBarFraction = 0.14f)))
        assertFalse(single.hasBars)

        // Two confirmed letterbox frames keep the tighter (minimum) bar thickness
        val confirmed = confirmBlackBars(
            listOf(
                BlackBarBounds(verticalBarFraction = 0.16f),
                BlackBarBounds(verticalBarFraction = 0.125f),
            ),
        )
        assertEquals(0.125f, confirmed.verticalBarFraction, 0.001f)

        // One dark frame followed by a clean frame collapses back to zero bars
        val cancelled = confirmBlackBars(
            listOf(
                BlackBarBounds(verticalBarFraction = 0.14f),
                BlackBarBounds(verticalBarFraction = 0f),
            ),
        )
        assertFalse(cancelled.hasBars)
    }

    @Test
    fun `portrait hero with 16 by 9 trailer and pillarbox bars applies zero extra zoom`() {
        // Portrait hero already crops ~27.5% off each horizontal side, so 12.5% side bars are off-screen
        val noBar = computeTrailerMatrixParams(
            viewWidth = 1080,
            viewHeight = 1350,
            videoWidth = 1920,
            videoHeight = 1080,
        )!!
        val withHiddenSideBars = computeTrailerMatrixParams(
            viewWidth = 1080,
            viewHeight = 1350,
            videoWidth = 1920,
            videoHeight = 1080,
            horizontalBarFraction = 0.125f,
        )!!
        assertEquals(noBar.scaleX, withHiddenSideBars.scaleX, 0.001f)
        assertEquals(noBar.scaleY, withHiddenSideBars.scaleY, 0.001f)
    }

    @Test
    fun `portrait hero with visible letterbox bars zooms just enough to hide them`() {
        val base = computeTrailerMatrixParams(
            viewWidth = 1080,
            viewHeight = 1350,
            videoWidth = 1920,
            videoHeight = 1080,
        )!!
        val letterboxed = computeTrailerMatrixParams(
            viewWidth = 1080,
            viewHeight = 1350,
            videoWidth = 1920,
            videoHeight = 1080,
            verticalBarFraction = 0.125f,
        )!!
        // 1 / (1 - 0.25) * 1.02 = 1.36x
        assertEquals(1.36f, letterboxed.scaleY / base.scaleY, 0.02f)
        assertEquals(1.36f, letterboxed.scaleX / base.scaleX, 0.02f)
    }

    @Test
    fun `wide container that already hides letterbox bars applies zero extra zoom`() {
        // Container is 2.40:1 while video is 16:9 -> base center-crop already trims 13% top & bottom
        val base = computeTrailerMatrixParams(
            viewWidth = 1200,
            viewHeight = 500,
            videoWidth = 1920,
            videoHeight = 1080,
        )!!
        val withAlreadyHiddenBars = computeTrailerMatrixParams(
            viewWidth = 1200,
            viewHeight = 500,
            videoWidth = 1920,
            videoHeight = 1080,
            verticalBarFraction = 0.125f,
        )!!
        assertEquals(base.scaleX, withAlreadyHiddenBars.scaleX, 0.001f)
        assertEquals(base.scaleY, withAlreadyHiddenBars.scaleY, 0.001f)
    }

    @Test
    fun `cinema fit mode shows full uncropped widescreen frame inside portrait hero`() {
        // 16:9 trailer in a portrait hero (1080x1920): fitInsideFraction = 1f keeps full width
        // (scaleX = 1) and scales height down to true 16:9 ratio (~0.316 of portrait height).
        val fit = computeTrailerMatrixParams(
            viewWidth = 1080,
            viewHeight = 1920,
            videoWidth = 1920,
            videoHeight = 1080,
            fitInsideFraction = 1f,
        )!!
        assertEquals(1f, fit.scaleX, 0.01f)
        val expectedScaleY = (1080f / 1920f) / (1920f / 1080f)
        assertEquals(expectedScaleY, fit.scaleY, 0.01f)
    }

    @Test
    fun `zero view or video dimensions return null matrix params`() {
        assertNull(computeTrailerMatrixParams(0, 608, 1920, 1080))
        assertNull(computeTrailerMatrixParams(1080, 0, 1920, 1080))
        assertNull(computeTrailerMatrixParams(1080, 608, 0, 1080))
        assertNull(computeTrailerMatrixParams(1080, 608, 1920, 0))
    }
}
