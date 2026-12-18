package space.nicart.watchbox.data.remote

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import space.nicart.watchbox.data.remote.YouTubeTrailerApi.Companion.parsePlayer
import space.nicart.watchbox.data.remote.YouTubeTrailerApi.Companion.parseVisitorData
import space.nicart.watchbox.data.remote.YouTubeTrailerApi.Companion.pickTrailerKeys

/**
 * Tests for resolving TMDB's YouTube keys through YouTube's player API, and for
 * choosing which TMDB video to play on the hero.
 *
 * Payload shapes are taken from live VISIONOS responses captured on 18 December
 * 2026. As with the other trailer providers, the property under test throughout is
 * tolerance: an unexpected answer must yield null so the hero shows its backdrop,
 * never an exception.
 */
class YouTubeTrailerTest {

    // ------------------------------------------------------------ trailer choice

    private fun video(
        key: String,
        name: String = "Official Trailer",
        type: String = "Trailer",
        official: Boolean = true,
        publishedAt: String = "2023-05-08T00:00:00.000Z",
    ) = TmdbVideo(key = key, name = name, type = type, official = official, publishedAt = publishedAt)

    /**
     * Oppenheimer's newest official Trailer is a review, and would otherwise be
     * picked ahead of the actual trailer.
     */
    @Test
    fun `skips a review typed as a trailer and picks the real trailer`() {
        val keys = pickTrailerKeys(
            listOf(
                video(
                    key = "qiuSBWVdgLI",
                    name = "Review",
                    publishedAt = "2024-01-09T16:51:46.000Z",
                ),
                video(
                    key = "bK6ldnjE3Y0",
                    name = "Official Trailer",
                    publishedAt = "2023-05-08T00:00:00.000Z",
                ),
                video(
                    key = "uYPbbksJxIg",
                    name = "New Trailer",
                    publishedAt = "2023-12-19T00:00:00.000Z",
                ),
            ),
        )
        assertEquals(listOf("uYPbbksJxIg", "bK6ldnjE3Y0"), keys)
    }

    @Test
    fun `official trailer beats an unofficial one and a teaser`() {
        val keys = pickTrailerKeys(
            listOf(
                video(key = "fanrepost01", official = false),
                video(key = "teaser00001", name = "Official Teaser", type = "Teaser"),
                video(key = "officialtr1", name = "Official Trailer"),
            ),
        )
        assertEquals("officialtr1", keys.first())
        assertEquals("fanrepost01", keys.last())
    }

    @Test
    fun `falls back to a teaser when no trailer exists`() {
        val keys = pickTrailerKeys(
            listOf(video(key = "teaser00001", name = "Teaser", type = "Teaser")),
        )
        assertEquals(listOf("teaser00001"), keys)
    }

    @Test
    fun `drops blank keys and duplicates`() {
        val keys = pickTrailerKeys(
            listOf(
                video(key = "   "),
                video(key = "abc12345678"),
                video(key = "abc12345678"),
            ),
        )
        assertEquals(listOf("abc12345678"), keys)
    }

    // --------------------------------------------------------------- visitor

    @Test
    fun `reads the visitor token out of the sw js data payload`() {
        val token = "Cg" + "a".repeat(450) + "%3D%3D"
        val body = ")]}'\n\n" + """["yt.sw.adr",[["en-GB","SG",null,"::1",null,"$token",null]]]"""
        assertEquals(token, parseVisitorData(body))
    }

    @Test
    fun `no visitor token is null, not an error`() {
        assertNull(parseVisitorData(""))
        assertNull(parseVisitorData("not json"))
        assertNull(parseVisitorData("""[["yt.sw.adr"]]"""))
    }

    // ---------------------------------------------------------------- player

    private val okWithHls = """
        {
          "playabilityStatus": {"status": "OK"},
          "streamingData": {
            "expiresInSeconds": "21600",
            "hlsManifestUrl": "https://manifest.googlevideo.com/api/manifest/hls_variant/abc",
            "adaptiveFormats": [
              {"itag": 137, "url": "https://rr1.googlevideo.com/videoplayback?itag=137",
               "mimeType": "video/mp4; codecs=\"avc1.640028\"", "height": 1080, "qualityLabel": "1080p"},
              {"itag": 140, "url": "https://rr1.googlevideo.com/videoplayback?itag=140",
               "mimeType": "audio/mp4; codecs=\"mp4a.40.2\""}
            ]
          }
        }
    """.trimIndent()

    @Test
    fun `prefers the hls manifest because it carries audio too`() {
        val outcome = parsePlayer(okWithHls)
        assertEquals("OK", outcome?.status)
        val trailer = assertNotNull(outcome?.trailer)
        assertEquals("https://manifest.googlevideo.com/api/manifest/hls_variant/abc", trailer.url)
        assertEquals("application/x-mpegURL", trailer.mimeType)
    }

    @Test
    fun `falls back to the best h264 mp4 when there is no manifest`() {
        val body = """
            {
              "playabilityStatus": {"status": "OK"},
              "streamingData": {
                "adaptiveFormats": [
                  {"itag": 399, "url": "https://x/v.webm", "mimeType": "video/webm; codecs=\"vp9\"", "height": 1080},
                  {"itag": 398, "url": "https://x/av01.mp4", "mimeType": "video/mp4; codecs=\"av01.0.05M.08\"", "height": 1080},
                  {"itag": 137, "url": "https://x/1080.mp4", "mimeType": "video/mp4; codecs=\"avc1.640028\"", "height": 1080},
                  {"itag": 136, "url": "https://x/720.mp4", "mimeType": "video/mp4; codecs=\"avc1.4D401F\"", "height": 720},
                  {"itag": 299, "url": "https://x/2160.mp4", "mimeType": "video/mp4; codecs=\"avc1.640033\"", "height": 2160}
                ]
              }
            }
        """.trimIndent()
        val trailer = assertNotNull(parsePlayer(body)?.trailer)
        assertEquals("https://x/1080.mp4", trailer.url)
        assertEquals("video/mp4", trailer.mimeType)
    }

    @Test
    fun `ignores formats that only carry a signature cipher`() {
        val body = """
            {
              "playabilityStatus": {"status": "OK"},
              "streamingData": {
                "adaptiveFormats": [
                  {"itag": 137, "signatureCipher": "s=abc&url=https%3A%2F%2Fx%2F1080.mp4",
                   "mimeType": "video/mp4; codecs=\"avc1.640028\"", "height": 1080}
                ]
              }
            }
        """.trimIndent()
        assertNull(parsePlayer(body)?.trailer)
    }

    @Test
    fun `unplayable responses carry their status and no trailer`() {
        val outcome = parsePlayer(
            """{"playabilityStatus":{"status":"LOGIN_REQUIRED","reason":"Sign in to confirm you're not a bot"}}""",
        )
        assertEquals("LOGIN_REQUIRED", outcome?.status)
        assertNull(outcome?.trailer)

        val error = parsePlayer(
            """{"playabilityStatus":{"status":"ERROR","reason":"This video is unavailable"}}""",
        )
        assertEquals("ERROR", error?.status)
        assertNull(error?.trailer)
    }

    @Test
    fun `survives malformed responses`() {
        assertNull(parsePlayer(""))
        assertNull(parsePlayer("<html>blocked</html>"))
        assertNull(parsePlayer("[]"))
    }
}
