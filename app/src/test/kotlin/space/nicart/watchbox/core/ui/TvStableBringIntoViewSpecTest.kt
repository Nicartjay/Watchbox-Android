package space.nicart.watchbox.core.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalFoundationApi::class)
class TvStableBringIntoViewSpecTest {

    @Test
    fun `returns zero scroll when focused item is already inside comfortable band`() {
        // 1000px viewport -> 12% cushion = 96px (clamped to [24, 96]).
        // Item at [200..460] is well inside [96..904], so Left/Right moves never jitter vertically.
        val delta = TvStableBringIntoViewSpec.calculateScrollDistance(
            offset = 200f,
            size = 260f,
            containerSize = 1000f,
        )
        assertEquals(0f, delta)
    }

    @Test
    fun `scrolls upward only when item encroaches on top cushion`() {
        val delta = TvStableBringIntoViewSpec.calculateScrollDistance(
            offset = 20f,
            size = 260f,
            containerSize = 1000f,
        )
        // Cushion is 96px -> needs -76px scroll to bring item comfortably inside.
        assertEquals(-76f, delta)
    }

    @Test
    fun `scrolls downward only when item encroaches on bottom cushion`() {
        val delta = TvStableBringIntoViewSpec.calculateScrollDistance(
            offset = 720f,
            size = 260f,
            containerSize = 1000f,
        )
        // itemEnd = 980, trailingLimit = 904 -> needs +76px scroll.
        assertEquals(76f, delta)
    }

    @Test
    fun `tall fullscreen hero returns zero when aligned with viewport`() {
        val delta = TvStableBringIntoViewSpec.calculateScrollDistance(
            offset = 0f,
            size = 1080f,
            containerSize = 1080f,
        )
        assertEquals(0f, delta)
    }

    @Test
    fun `zero-sized container is safe`() {
        val delta = TvStableBringIntoViewSpec.calculateScrollDistance(
            offset = 50f,
            size = 100f,
            containerSize = 0f,
        )
        assertTrue(delta == 0f)
    }
}
