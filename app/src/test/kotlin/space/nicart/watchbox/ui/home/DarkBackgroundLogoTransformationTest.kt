package space.nicart.watchbox.ui.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DarkBackgroundLogoTransformationTest {

    private fun argb(a: Int, r: Int, g: Int, b: Int): Int =
        ((a and 0xFF) shl 24) or ((r and 0xFF) shl 16) or ((g and 0xFF) shl 8) or (b and 0xFF)

    @Test
    fun `pure black brand wordmark lifts to crisp white while preserving alpha`() {
        val pixels = intArrayOf(
            0x00000000, 0x00000000, // transparent background
            argb(255, 0, 0, 0),     // solid black letter (e.g. HBO / Apple TV)
            argb(120, 12, 12, 12),  // anti-aliased dark edge
        )
        assertTrue(liftDarkLogoPixels(pixels))
        assertEquals(0x00000000, pixels[0])
        assertEquals(argb(255, 255, 255, 255), pixels[2])
        assertEquals(argb(120, 255, 255, 255), pixels[3])
    }

    @Test
    fun `mixed black and vivid color logo lifts only black pixels and keeps colors intact`() {
        val netflixRed = argb(255, 229, 9, 20)
        val huluGreen = argb(255, 28, 231, 131)
        val primeBlue = argb(255, 0, 168, 225)
        val blackInk = argb(255, 10, 10, 10)
        val pixels = intArrayOf(
            0x00000000, 0x00000000, 0x00000000, 0x00000000,
            blackInk, netflixRed, huluGreen, primeBlue,
        )

        assertTrue(liftDarkLogoPixels(pixels))
        assertEquals(argb(255, 255, 255, 255), pixels[4])
        assertEquals(netflixRed, pixels[5])
        assertEquals(huluGreen, pixels[6])
        assertEquals(primeBlue, pixels[7])
    }

    @Test
    fun `uniformly dim brand like dark teal Disney Plus lifts entirely to white`() {
        val darkTeal = argb(255, 17, 60, 207) // dark navy/blue-teal luma ~0.08
        val pixels = intArrayOf(
            0x00000000, 0x00000000,
            darkTeal, darkTeal,
        )
        assertTrue(liftDarkLogoPixels(pixels))
        assertEquals(argb(255, 255, 255, 255), pixels[2])
        assertEquals(argb(255, 255, 255, 255), pixels[3])
    }

    @Test
    fun `solid opaque square icon badge is left completely untouched`() {
        val darkBg = argb(255, 10, 10, 10)
        val pixels = IntArray(100) { darkBg }
        assertFalse(liftDarkLogoPixels(pixels))
        assertEquals(darkBg, pixels[0])
    }
}
