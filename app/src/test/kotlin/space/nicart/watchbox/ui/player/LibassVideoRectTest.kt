package space.nicart.watchbox.ui.player

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class LibassVideoRectTest {

    @Test
    fun `fit mode letterboxes widescreen video inside tall container`() {
        // 16:9 video inside a 1080x1920 portrait phone screen -> 1080x607.5 centered vertically.
        val rect = computeVideoDisplayRect(
            containerWidth = 1080f,
            containerHeight = 1920f,
            videoWidth = 1920,
            videoHeight = 1080,
            aspectMode = AspectMode.FIT,
        )
        assertEquals(0f, rect.left, 0.5f)
        assertEquals(1080f, rect.width, 0.5f)
        assertEquals(607.5f, rect.height, 0.5f)
        assertEquals((1920f - 607.5f) / 2f, rect.top, 0.5f)
    }

    @Test
    fun `fit mode pillarboxes 4x3 anime inside 16x9 TV screen`() {
        val rect = computeVideoDisplayRect(
            containerWidth = 1920f,
            containerHeight = 1080f,
            videoWidth = 1440,
            videoHeight = 1080,
            aspectMode = AspectMode.FIT,
        )
        assertEquals(240f, rect.left, 0.5f)
        assertEquals(0f, rect.top, 0.5f)
        assertEquals(1440f, rect.width, 0.5f)
        assertEquals(1080f, rect.height, 0.5f)
    }

    @Test
    fun `zoom mode fills wide phone screen and crops top and bottom symmetrically`() {
        // 16:9 video inside a 2400x1080 ultrawide phone -> width 2400, height 1350, top -135.
        val rect = computeVideoDisplayRect(
            containerWidth = 2400f,
            containerHeight = 1080f,
            videoWidth = 1920,
            videoHeight = 1080,
            aspectMode = AspectMode.ZOOM,
        )
        assertEquals(0f, rect.left, 0.5f)
        assertEquals(-135f, rect.top, 0.5f)
        assertEquals(2400f, rect.width, 0.5f)
        assertEquals(1350f, rect.height, 0.5f)
    }

    @Test
    fun `fill mode stretches to exact container dimensions`() {
        val rect = computeVideoDisplayRect(
            containerWidth = 2400f,
            containerHeight = 1080f,
            videoWidth = 1440,
            videoHeight = 1080,
            aspectMode = AspectMode.FILL,
        )
        assertEquals(VideoDisplayRect(0f, 0f, 2400f, 1080f), rect)
    }

    @Test
    fun `ass render size caps 4k displays to 1080p preserving aspect ratio`() {
        val (w, h) = computeAssRenderSize(displayWidth = 3840f, displayHeight = 2160f)
        assertEquals(1920, w)
        assertEquals(1080, h)
    }

    @Test
    fun `ass parser preserves raw script text for native libass rendering`() {
        val script = """
            [Script Info]
            PlayResX: 1920
            PlayResY: 1080

            [Events]
            Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
            Dialogue: 0,0:00:01.00,0:00:03.00,Sign,,0,0,0,,{\pos(500,300)\p1}m 0 0 l 200 0 200 60 0 60{\p0}
            Dialogue: 1,0:00:01.00,0:00:03.00,Sign,,0,0,0,,{\pos(500,300)}School Gate
        """.trimIndent()

        val parsed = SubtitleParser.parseWithFormat(script)
        assertEquals(SubtitleFormat.ASS, parsed.format)
        assertNotNull(parsed.rawAssText)
        assertEquals(script, parsed.rawAssText)
        // Fallback cue list still strips the vector drawing cleanly if libass is unavailable.
        assertEquals(listOf("School Gate"), parsed.cues.map { it.text })
    }

    @Test
    fun `matroska ssa sample unwraps duration and preserves utf8 and vector drawings`() {
        val raw = "Dialogue: 0:00:00:00,0:00:04:12,7,0,Sign,,0,0,0,,{\\pos(320,240)\\p1}m 0 0 l 120 0 120 40 0 40{\\p0}ID: グリード"
            .toByteArray(Charsets.UTF_8)

        val parsed = parseMatroskaSsaSample(raw)
        assertNotNull(parsed)
        assertEquals(4_120L, parsed.durationMs)
        assertEquals(
            "7,0,Sign,,0,0,0,,{\\pos(320,240)\\p1}m 0 0 l 120 0 120 40 0 40{\\p0}ID: グリード",
            String(parsed.chunkBytes, Charsets.UTF_8),
        )
    }

    @Test
    fun `embedded ass header uses codec private and guarantees events format`() {
        val formatLine = "Format: Start, End, ReadOrder, Layer, Style, Name, MarginL, MarginR, MarginV, Effect, Text"
            .toByteArray(Charsets.UTF_8)
        val codecPrivate = "[Script Info]\nPlayResX: 640\nPlayResY: 360\n[V4+ Styles]\nStyle: Default,Arial,20"
            .toByteArray(Charsets.UTF_8)

        val header = String(buildEmbeddedAssHeader(listOf(formatLine, codecPrivate)), Charsets.UTF_8)
        assertEquals(true, header.contains("PlayResX: 640"))
        assertEquals(true, header.contains("[Events]"))
        assertEquals(true, header.endsWith("\n"))
    }
}
