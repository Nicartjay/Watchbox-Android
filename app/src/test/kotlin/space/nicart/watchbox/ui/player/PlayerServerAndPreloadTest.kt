package space.nicart.watchbox.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import space.nicart.watchbox.domain.EpisodeEntry
import space.nicart.watchbox.domain.StreamOption
import space.nicart.watchbox.ui.detail.episodeListTitle

class PlayerServerAndPreloadTest {

    private fun stream(label: String, url: String, resolution: Int = 0) = StreamOption(
        label = label,
        url = url,
        headers = emptyMap(),
        subtitles = emptyList(),
        audioTracks = emptyList(),
        resolution = resolution,
    )

    @Test
    fun `pickHighestOnServer selects highest resolution available on newly chosen server`() {
        val streams = listOf(
            stream("VidCloud · 720p · HLS", "https://a/720", resolution = 720),
            stream("VidCloud · 1080p · HLS", "https://a/1080", resolution = 1080),
            stream("MegaCloud · 480p · MP4", "https://b/480", resolution = 480),
            stream("MegaCloud · 2160p · HEVC", "https://b/2160", resolution = 2160),
            stream("MegaCloud · 1080p · MP4", "https://b/1080", resolution = 1080),
        )

        val picked = pickHighestOnServer(streams, server = "MegaCloud")
        assertEquals("https://b/2160", picked?.url)

        // Works even when StreamOption.resolution is 0 by falling back to parsed facet quality (4K -> 2160)
        val unparsedRes = listOf(
            stream("Hub · 720p · MP4", "https://h/720", resolution = 0),
            stream("Hub · 4K · HEVC", "https://h/4k", resolution = 0),
            stream("Hub · 1080p · MP4", "https://h/1080", resolution = 0),
        )
        assertEquals("https://h/4k", pickHighestOnServer(unparsedRes, server = "hub")?.url)
        assertNull(pickHighestOnServer(streams, server = "MissingServer"))
    }

    @Test
    fun `pickInitialStream keeps preferred server across episodes and falls back when absent`() {
        val ep2Streams = listOf(
            stream("ServerA · 1080p · HLS", "https://a/1080", resolution = 1080),
            stream("ServerB · 720p · HLS", "https://b/720", resolution = 720),
            stream("ServerB · 2160p · HLS", "https://b/2160", resolution = 2160),
        )

        // Sticky ServerB wins at its highest resolution (2160p) even if ServerA is listed first
        val sticky = pickInitialStream(
            streams = ep2Streams,
            preferredServer = "ServerB",
            preferredDub = null,
            preferredHeight = 1080,
        )
        assertEquals("https://b/2160", sticky?.url)

        // When preferred server isn't offered on episode 2, falls back cleanly to defaultStream
        val fallback = pickInitialStream(
            streams = ep2Streams,
            preferredServer = "ServerC",
            preferredDub = null,
            preferredHeight = 1080,
        )
        assertEquals("https://a/1080", fallback?.url)
    }

    @Test
    fun `shouldPreloadNextEpisode triggers within last 90 seconds or 85 percent`() {
        val dur24Min = 24L * 60_000L
        assertFalse(shouldPreloadNextEpisode(positionMs = 10L * 60_000L, durationMs = dur24Min))
        // 85% of 24 min = 20m24s -> triggers
        assertTrue(shouldPreloadNextEpisode(positionMs = 21L * 60_000L, durationMs = dur24Min))
        // 60 seconds left on a 60-minute episode (well before 85% mark) -> triggers via <= 90s rule
        val dur60Min = 60L * 60_000L
        assertFalse(shouldPreloadNextEpisode(positionMs = 45L * 60_000L, durationMs = dur60Min))
        assertTrue(shouldPreloadNextEpisode(positionMs = dur60Min - 85_000L, durationMs = dur60Min))
        // Short clips (< 60s) or unknown duration never preload
        assertFalse(shouldPreloadNextEpisode(positionMs = 30_000L, durationMs = 40_000L))
        assertFalse(shouldPreloadNextEpisode(positionMs = 10_000L, durationMs = 0L))
    }

    @Test
    fun `groupEpisodesBySeason groups episodes cleanly by season and episodeListTitle strips S1E1`() {
        val episodes = listOf(
            EpisodeEntry(url = "/s2e1", name = "S2E1 - New Dawn", number = 1f, dateUpload = 0L, scanlator = null, season = 2),
            EpisodeEntry(url = "/s1e1", name = "S1E1 - Pilot", number = 1f, dateUpload = 0L, scanlator = null, season = 1),
            EpisodeEntry(url = "/s1e2", name = "S1E2: Second Step", number = 2f, dateUpload = 0L, scanlator = null, season = 1),
        )
        val groups = groupEpisodesBySeason(episodes)
        assertEquals(2, groups.size)
        assertEquals(1, groups[0].season)
        assertEquals(2, groups[0].episodes.size)
        assertEquals("Pilot", groups[0].episodes[0].episodeListTitle())
        assertEquals("Second Step", groups[0].episodes[1].episodeListTitle())
        assertEquals(2, groups[1].season)
        assertEquals("New Dawn", groups[1].episodes[0].episodeListTitle())
    }
}
