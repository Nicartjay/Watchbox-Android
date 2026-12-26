package space.nicart.watchbox.ui.detail

import kotlin.test.Test
import kotlin.test.assertEquals

class RatingCountFormatTest {

    @Test
    fun `formats vote counts with commas and compacts millions`() {
        assertEquals("42", formatRatingCount(42))
        assertEquals("999", formatRatingCount(999))
        assertEquals("1,000", formatRatingCount(1_000))
        assertEquals("235,985", formatRatingCount(235_985))
        assertEquals("1.2M", formatRatingCount(1_240_000))
        assertEquals("2M", formatRatingCount(2_000_000))
    }
}
