package space.nicart.watchbox.ui.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import space.nicart.watchbox.domain.EpisodeEntry
import space.nicart.watchbox.domain.StreamOption
import java.util.Calendar

class BatchDownloadMatchingTest {

    private fun stream(label: String, url: String = "https://cdn/$label", res: Int = 0) =
        StreamOption(
            label = label,
            url = url,
            headers = emptyMap(),
            subtitles = emptyList(),
            audioTracks = emptyList(),
            resolution = res,
        )

    @Test
    fun `prefers exact same server and quality across batch episodes`() {
        val streams = listOf(
            stream("VidSrc · 720p · MP4", "https://cdn/v720", 720),
            stream("VidSrc · 1080p · MP4", "https://cdn/v1080", 1080),
            stream("Yoru · 1080p · HLS", "https://cdn/y1080", 1080),
        )

        val picked = pickBatchDownloadStream(
            streams = streams,
            preferredServer = "VidSrc",
            preferredQuality = "1080p",
            preferredResolution = 1080,
            preferredDub = null,
        )

        assertEquals("https://cdn/v1080", picked?.url)
        assertTrue(isExactBatchStreamMatch(picked!!, "VidSrc", "1080p", 1080, null))
    }

    @Test
    fun `when preferred server is unavailable auto-selects next server with exact same quality`() {
        val streams = listOf(
            stream("BackupA · 2160p · MKV", "https://cdn/a2160", 2160),
            stream("BackupA · 720p · MP4", "https://cdn/a720", 720),
            stream("BackupB · 1080p · HLS", "https://cdn/b1080", 1080),
            stream("BackupC · 1080p · MP4", "https://cdn/c1080", 1080),
        )

        val picked = pickBatchDownloadStream(
            streams = streams,
            preferredServer = "VidSrc",
            preferredQuality = "1080p",
            preferredResolution = 1080,
            preferredDub = null,
        )

        assertEquals("https://cdn/b1080", picked?.url)
        assertFalse(isExactBatchStreamMatch(picked!!, "VidSrc", "1080p", 1080, null))
    }

    @Test
    fun `when preferred server has no exact quality falls back to closest lower on same server`() {
        val streams = listOf(
            stream("VidSrc · 720p · MP4", "https://cdn/v720", 720),
            stream("VidSrc · 480p · MP4", "https://cdn/v480", 480),
            stream("Other · 1080p · HLS", "https://cdn/o1080", 1080),
        )

        val picked = pickBatchDownloadStream(
            streams = streams,
            preferredServer = "VidSrc",
            preferredQuality = "1080p",
            preferredResolution = 1080,
            preferredDub = null,
        )

        assertEquals("https://cdn/v720", picked?.url)
    }

    @Test
    fun `preserves dub preference when falling back to another server of same quality`() {
        val streams = listOf(
            stream("OtherA · 1080p · Original audio · HLS", "https://cdn/orig1080", 1080),
            stream("OtherB · 1080p · English dub · HLS", "https://cdn/dub1080", 1080),
        )

        val picked = pickBatchDownloadStream(
            streams = streams,
            preferredServer = "MissingServer",
            preferredQuality = "1080p",
            preferredResolution = 1080,
            preferredDub = "English dub",
        )

        assertEquals("https://cdn/dub1080", picked?.url)
    }

    @Test
    fun `falls back to closest resolution when neither server nor exact quality exists`() {
        val streams = listOf(
            stream("OtherA · 480p · MP4", "https://cdn/480", 480),
            stream("OtherB · 720p · MP4", "https://cdn/720", 720),
            stream("OtherC · 2160p · MKV", "https://cdn/2160", 2160),
        )

        val picked = pickBatchDownloadStream(
            streams = streams,
            preferredServer = "MissingServer",
            preferredQuality = "1080p",
            preferredResolution = 1080,
            preferredDub = null,
        )

        assertEquals("https://cdn/720", picked?.url)
        assertNull(pickBatchDownloadStream(emptyList(), "VidSrc", "1080p", 1080, null))
    }

    @Test
    fun `isNotYetAired detects future airDate, future dateUpload, and Airs tag while allowing aired episodes`() {
        val nowMs = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 26, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val aired = EpisodeEntry(
            url = "/ep/1",
            name = "The Boy Who Lived",
            number = 1f,
            dateUpload = nowMs - 86_400_000L,
            scanlator = null,
            airDate = "2026-12-25",
        )
        val airedToday = aired.copy(url = "/ep/2", airDate = "2026-12-26")
        val futureAirDate = aired.copy(url = "/ep/3", airDate = "2027-01-03")
        val futureUploadOnly = EpisodeEntry(
            url = "/ep/4",
            name = "Episode 4",
            number = 4f,
            dateUpload = nowMs + 7L * 86_400_000L,
            scanlator = null,
            airDate = null,
        )
        val airsTagOnly = EpisodeEntry(
            url = "/ep/5",
            name = "Episode 5 · Airs 17 Jan 2027",
            number = 5f,
            dateUpload = 0L,
            scanlator = null,
            airDate = null,
        )

        assertFalse(aired.isNotYetAired(nowMs))
        assertFalse(airedToday.isNotYetAired(nowMs))
        assertTrue(futureAirDate.isNotYetAired(nowMs))
        assertTrue(futureUploadOnly.isNotYetAired(nowMs))
        assertTrue(airsTagOnly.isNotYetAired(nowMs))
    }
}
