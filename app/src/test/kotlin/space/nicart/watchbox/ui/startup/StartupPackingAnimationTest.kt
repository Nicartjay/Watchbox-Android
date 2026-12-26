package space.nicart.watchbox.ui.startup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StartupPackingAnimationTest {

    @Test
    fun `target progress stays low before homepage data is ready`() {
        val target = computeStartupTargetProgress(
            StartupLoadState(dataReady = false, loadedImages = 0, totalImages = 0, allImagesLoaded = false),
        )
        assertEquals(0.14f, target, 0.001f)
    }

    @Test
    fun `target progress fills linearly up to fill ceiling until all images finish`() {
        val start = computeStartupTargetProgress(
            StartupLoadState(dataReady = true, loadedImages = 0, totalImages = 20, allImagesLoaded = false),
        )
        val mid = computeStartupTargetProgress(
            StartupLoadState(dataReady = true, loadedImages = 10, totalImages = 20, allImagesLoaded = false),
        )
        val almostDone = computeStartupTargetProgress(
            StartupLoadState(dataReady = true, loadedImages = 20, totalImages = 20, allImagesLoaded = false),
        )
        val finished = computeStartupTargetProgress(
            StartupLoadState(dataReady = true, loadedImages = 20, totalImages = 20, allImagesLoaded = true),
        )

        assertTrue(start > 0.14f)
        assertTrue(mid > start && mid < PHASE_FILL_END)
        assertEquals(PHASE_FILL_END, almostDone, 0.001f)
        assertEquals(1f, finished, 0.001f)
    }

    @Test
    fun `box fills first then closes flaps then tapes to 100 percent`() {
        // Filling phase (box open, items dropping in)
        val filling = evaluateBoxPackingPhases(0.36f)
        assertEquals(0.5f, filling.fillFraction, 0.01f)
        assertEquals(0f, filling.flapCloseFraction, 0.001f)
        assertEquals(0f, filling.tapeFraction, 0.001f)
        assertEquals(0f, filling.emblemFraction, 0.001f)

        // Closing phase (box full, flaps swinging shut, tape not started)
        val closing = evaluateBoxPackingPhases(0.79f)
        assertEquals(1f, closing.fillFraction, 0.001f)
        assertEquals(0.5f, closing.flapCloseFraction, 0.01f)
        assertEquals(0f, closing.tapeFraction, 0.001f)

        // Taping phase (flaps shut, orange tape unspooling)
        val taping = evaluateBoxPackingPhases(0.93f)
        assertEquals(1f, taping.fillFraction, 0.001f)
        assertEquals(1f, taping.flapCloseFraction, 0.001f)
        assertEquals(0.5f, taping.tapeFraction, 0.01f)

        // Sealed at 100% (taped + play emblem visible)
        val sealed = evaluateBoxPackingPhases(1f)
        assertEquals(1f, sealed.fillFraction, 0.001f)
        assertEquals(1f, sealed.flapCloseFraction, 0.001f)
        assertEquals(1f, sealed.tapeFraction, 0.001f)
        assertEquals(1f, sealed.emblemFraction, 0.001f)
    }

    @Test
    fun `pre-data creep advances past 14 percent without exceeding fill phase`() {
        var progress = 0.04f
        repeat(25) {
            val next = stepPreDataProgress(progress)
            assertTrue(next >= progress)
            progress = next
        }
        assertTrue(progress > 0.25f)
        assertTrue(progress <= PRE_DATA_CREEP_CEILING)
        assertTrue(progress < PHASE_FILL_END)
    }

    @Test
    fun `phase evaluation clamps out of range progress safely`() {
        val below = evaluateBoxPackingPhases(-0.5f)
        assertEquals(0f, below.fillFraction, 0.001f)
        assertEquals(0f, below.flapCloseFraction, 0.001f)
        assertEquals(0f, below.tapeFraction, 0.001f)

        val above = evaluateBoxPackingPhases(1.8f)
        assertEquals(1f, above.fillFraction, 0.001f)
        assertEquals(1f, above.flapCloseFraction, 0.001f)
        assertEquals(1f, above.tapeFraction, 0.001f)
        assertEquals(1f, above.emblemFraction, 0.001f)
    }
}
