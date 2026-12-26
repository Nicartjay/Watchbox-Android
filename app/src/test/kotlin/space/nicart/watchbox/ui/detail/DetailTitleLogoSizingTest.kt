package space.nicart.watchbox.ui.detail

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DetailTitleLogoSizingTest {

    @Test
    fun `computeOpaqueLogoBounds crops generous transparent padding with 2px safety margin`() {
        val width = 100
        val height = 80
        val pixels = IntArray(width * height) // all transparent (0x00000000)

        // Draw opaque artwork inside x=[20..79], y=[15..54]
        for (y in 15..54) {
            for (x in 20..79) {
                pixels[y * width + x] = 0xFFFFFFFF.toInt()
            }
        }

        val bounds = computeOpaqueLogoBounds(pixels, width, height)
        assertNotNull(bounds)
        assertEquals(18, bounds!!.left)
        assertEquals(13, bounds.top)
        assertEquals(81, bounds.right)
        assertEquals(56, bounds.bottom)
        assertEquals(64, bounds.width)
        assertEquals(44, bounds.height)
    }

    @Test
    fun `computeOpaqueLogoBounds returns null for fully transparent or already tight images`() {
        assertNull(computeOpaqueLogoBounds(IntArray(40 * 40), 40, 40))

        // Already opaque edge-to-edge -> no meaningful savings
        val tight = IntArray(40 * 20) { 0xFFFFFFFF.toInt() }
        assertNull(computeOpaqueLogoBounds(tight, 40, 20))
    }

    @Test
    fun `detailLogoBoundsForAspect gives tall and square logos generous height while keeping wide logos sleek`() {
        val maxW = 280f
        val wideH = 88f
        val tallH = 144f

        // Wide single-line logo (4:1) fills width cleanly at 70dp tall
        val (wideLogoW, wideLogoH) = detailLogoBoundsForAspect(4.0f, maxW, wideH, tallH)
        assertEquals(280f, wideLogoW, 0.5f)
        assertEquals(70f, wideLogoH, 0.5f)

        // Stacked 2-line logo (2.0:1) gets ~130dp height instead of shrinking to 76dp
        val (stackedW, stackedH) = detailLogoBoundsForAspect(2.0f, maxW, wideH, tallH)
        assertTrue("Expected stacked logo height > 120dp, got $stackedH", stackedH > 120f)
        assertEquals(stackedW / stackedH, 2.0f, 0.05f)

        // Square logo (1:1) expands up to tallMaxHeightDp (144x144 instead of 76x76)
        val (squareW, squareH) = detailLogoBoundsForAspect(1.0f, maxW, wideH, tallH)
        assertEquals(144f, squareW, 0.5f)
        assertEquals(144f, squareH, 0.5f)

        // Tall vertical crest (0.7:1) gets full tallMaxHeightDp without overflowing width
        val (crestW, crestH) = detailLogoBoundsForAspect(0.7f, maxW, wideH, tallH)
        assertEquals(144f, crestH, 0.5f)
        assertEquals(100.8f, crestW, 0.5f)
    }
}
