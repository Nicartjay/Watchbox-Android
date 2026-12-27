package space.nicart.watchbox.download

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import space.nicart.watchbox.data.local.DownloadEntry
import space.nicart.watchbox.data.local.DownloadState
import space.nicart.watchbox.data.remote.SubtitleResult
import space.nicart.watchbox.domain.StreamOption
import space.nicart.watchbox.ui.download.formatEta
import space.nicart.watchbox.ui.download.formatSpeed
import space.nicart.watchbox.ui.download.rankBatchDownloadStreams
import space.nicart.watchbox.ui.library.buildDownloadGroups
import space.nicart.watchbox.ui.library.episodeDisplayName
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

class DownloadOverhaulTest {

    @Test
    fun `parses master playlist and selects matching resolution variant`() {
        val master = """
            #EXTM3U
            #EXT-X-STREAM-INF:BANDWIDTH=1500000,RESOLUTION=1280x720
            720p/index.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=4500000,RESOLUTION=1920x1080
            1080p/index.m3u8
        """.trimIndent()

        val parsed = parseHlsMasterPlaylist(master, "https://cdn.example.com/hls/master.m3u8")
        assertFalse(parsed.hasSeparateAudioTracks)
        assertEquals(2, parsed.variants.size)
        assertEquals("https://cdn.example.com/hls/1080p/index.m3u8", parsed.variants[1].uri)

        val picked720 = selectMasterVariant(parsed.variants, 720)
        assertEquals(720, picked720?.height)

        val pickedBest = selectMasterVariant(parsed.variants, 0)
        assertEquals(1080, pickedBest?.height)
    }

    @Test
    fun `detects separate HLS audio renditions for clean FFmpeg fallback`() {
        val master = """
            #EXTM3U
            #EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="aud",NAME="English",URI="audio/en.m3u8"
            #EXT-X-STREAM-INF:BANDWIDTH=3000000,RESOLUTION=1920x1080,AUDIO="aud"
            video.m3u8
        """.trimIndent()

        val parsed = parseHlsMasterPlaylist(master, "https://cdn.example.com/master.m3u8")
        assertTrue(parsed.hasSeparateAudioTracks)
    }

    @Test
    fun `parses VOD media playlist with AES-128 key, init map, and relative segment URIs`() {
        val media = """
            #EXTM3U
            #EXT-X-VERSION:7
            #EXT-X-MEDIA-SEQUENCE:10
            #EXT-X-MAP:URI="init.mp4"
            #EXT-X-KEY:METHOD=AES-128,URI="keys/enc.key",IV=0x0000000000000000000000000000000a
            #EXTINF:6.006,
            seg0.ts
            #EXT-X-DISCONTINUITY
            #EXTINF:4.500,
            https://other.cdn.example.com/seg1.ts
            #EXT-X-ENDLIST
        """.trimIndent()

        val res = parseHlsMediaPlaylist(media, "https://cdn.example.com/v/playlist.m3u8")
        assertTrue(res is HlsMediaParseResult.Supported)
        val playlist = (res as HlsMediaParseResult.Supported).playlist
        assertEquals(10L, playlist.mediaSequence)
        assertEquals("https://cdn.example.com/v/init.mp4", playlist.initMapUri)
        assertEquals(2, playlist.segments.size)
        assertEquals("https://cdn.example.com/v/seg0.ts", playlist.segments[0].uri)
        assertEquals("https://cdn.example.com/v/keys/enc.key", playlist.segments[0].keyUri)
        assertNotNull(playlist.segments[0].iv)
        assertEquals(10.toByte(), playlist.segments[0].iv?.last())
        assertTrue(playlist.segments[1].discontinuity)
        assertEquals("https://other.cdn.example.com/seg1.ts", playlist.segments[1].uri)
    }

    @Test
    fun `rejects live playlists without ENDLIST and SAMPLE-AES for FFmpeg fallback`() {
        val live = """
            #EXTM3U
            #EXTINF:6.0,
            seg0.ts
        """.trimIndent()
        assertTrue(parseHlsMediaPlaylist(live, "https://cdn/live.m3u8") is HlsMediaParseResult.Unsupported)

        val sampleAes = """
            #EXTM3U
            #EXT-X-KEY:METHOD=SAMPLE-AES,URI="key"
            #EXTINF:6.0,
            seg0.ts
            #EXT-X-ENDLIST
        """.trimIndent()
        assertTrue(parseHlsMediaPlaylist(sampleAes, "https://cdn/drm.m3u8") is HlsMediaParseResult.Unsupported)
    }

    @Test
    fun `AES-128 CBC decryption round-trips with sequence-derived IV`() {
        val key = ByteArray(16) { (it + 1).toByte() }
        val iv = computeAes128Iv(42L)
        val plain = "WatchBox resumable HLS segment payload".toByteArray()

        val encCipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        encCipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
        val encrypted = encCipher.doFinal(plain)

        val decrypted = decryptAes128(encrypted, key, iv)
        assertArrayEquals(plain, decrypted)
    }

    @Test
    fun `parses FFmpeg Duration log line accurately without ffprobe`() {
        assertEquals(
            (1 * 3600L + 23 * 60L + 45L) * 1000.0 + 670.0,
            parseFfmpegDurationMs("  Duration: 01:23:45.67, start: 0.000000, bitrate: 3120 kb/s")!!,
            0.1,
        )
        assertNull(parseFfmpegDurationMs("  Duration: N/A, start: 0.000000"))
    }

    @Test
    fun `reconcileRemuxedEntry preserves queued and paused HLS items and marks corrupt non-pausable runs failed`() {
        val queued = DownloadEntry(
            sourceId = 1L,
            animeUrl = "/show",
            episodeUrl = "/ep1",
            title = "Show",
            isRemuxed = true,
            isPausable = true,
            state = DownloadState.QUEUED,
        )
        val reconciledQueued = reconcileRemuxedEntry(queued, remuxFileBytes = 0L, stagedBytes = 0L)
        assertEquals(DownloadState.QUEUED, reconciledQueued?.state)

        val interruptedHls = queued.copy(state = DownloadState.DOWNLOADING, isPausable = true)
        val reconciledHls = reconcileRemuxedEntry(interruptedHls, remuxFileBytes = 0L, stagedBytes = 12_500_000L)
        assertEquals(DownloadState.QUEUED, reconciledHls?.state)
        assertEquals(12_500_000L, reconciledHls?.sizeBytes)

        val interruptedFfmpeg = queued.copy(state = DownloadState.DOWNLOADING, isPausable = false)
        val reconciledFfmpeg = reconcileRemuxedEntry(interruptedFfmpeg, remuxFileBytes = 50_000_000L, stagedBytes = 0L)
        assertEquals(DownloadState.FAILED, reconciledFfmpeg?.state)
        assertEquals(0L, reconciledFfmpeg?.sizeBytes)

        val deletedComplete = queued.copy(state = DownloadState.COMPLETED)
        assertNull(reconcileRemuxedEntry(deletedComplete, remuxFileBytes = 0L, stagedBytes = 0L))
    }

    @Test
    fun `buildDownloadGroups separates active, paused, and failed counts accurately`() {
        val entries = listOf(
            DownloadEntry(sourceId = 1L, animeUrl = "/s", episodeUrl = "/1", title = "S", state = DownloadState.DOWNLOADING),
            DownloadEntry(sourceId = 1L, animeUrl = "/s", episodeUrl = "/2", title = "S", state = DownloadState.PAUSED),
            DownloadEntry(sourceId = 1L, animeUrl = "/s", episodeUrl = "/3", title = "S", state = DownloadState.FAILED),
            DownloadEntry(sourceId = 1L, animeUrl = "/s", episodeUrl = "/4", title = "S", state = DownloadState.COMPLETED),
        )
        val group = buildDownloadGroups(entries).single()
        assertEquals(1, group.activeCount)
        assertEquals(1, group.pausedCount)
        assertEquals(1, group.failedCount)
    }

    @Test
    fun `formatSpeed and formatEta produce clean readable labels`() {
        assertEquals("", formatSpeed(0L))
        assertEquals("500 KB/s", formatSpeed(500_000L))
        assertEquals("5.4 MB/s", formatSpeed(5_400_000L))
        assertEquals("", formatEta(-1L))
        assertEquals("45s left", formatEta(45L))
        assertEquals("2m 15s left", formatEta(135L))
        assertEquals("1h 5m left", formatEta(3900L))
    }

    @Test
    fun `pickHighestDownloadedSubtitle selects highest download count and prefers non-HI on ties`() {
        fun sub(id: String, downloads: Long, hi: Boolean = false) = SubtitleResult(
            id = id,
            name = id,
            language = "en",
            languageName = "English",
            downloadUrl = "https://subs/$id.srt",
            format = "srt",
            downloads = downloads,
            hearingImpaired = hi,
        )

        val picked = pickHighestDownloadedSubtitle(
            listOf(
                sub("low", 250L),
                sub("top-hi", 9_000L, hi = true),
                sub("top-normal", 9_000L, hi = false),
                sub("mid", 4_200L),
            ),
        )
        assertEquals("top-normal", picked?.id)

        // When providers report 0 counts (e.g. Wyzie/Wing), prefers first non-HI.
        val zeroCount = pickHighestDownloadedSubtitle(
            listOf(
                sub("hi-first", 0L, hi = true),
                sub("normal-second", 0L, hi = false),
            ),
        )
        assertEquals("normal-second", zeroCount?.id)
        assertNull(pickHighestDownloadedSubtitle(emptyList()))
    }

    @Test
    fun `rankBatchDownloadStreams orders failover servers preserving exact quality first`() {
        fun stream(label: String, url: String, res: Int) = StreamOption(
            label = label,
            url = url,
            headers = emptyMap(),
            subtitles = emptyList(),
            audioTracks = emptyList(),
            resolution = res,
        )

        val streams = listOf(
            stream("VidSrc · 1080p · HLS", "https://cdn/vidsrc-1080", 1080),
            stream("BackupA · 720p · HLS", "https://cdn/a-720", 720),
            stream("BackupB · 1080p · HLS", "https://cdn/b-1080", 1080),
            stream("BackupC · 1080p · MP4", "https://cdn/c-1080", 1080),
        )

        val allRanked = rankBatchDownloadStreams(
            streams = streams,
            preferredServer = "VidSrc",
            preferredQuality = "1080p",
            preferredResolution = 1080,
            preferredDub = null,
        )
        assertEquals(
            listOf(
                "https://cdn/vidsrc-1080",
                "https://cdn/b-1080",
                "https://cdn/c-1080",
                "https://cdn/a-720",
            ),
            allRanked.map { it.url },
        )

        // When VidSrc fails during download, excluding it yields BackupB (exact same 1080p) first.
        val failover = rankBatchDownloadStreams(
            streams = streams,
            preferredServer = "VidSrc",
            preferredQuality = "1080p",
            preferredResolution = 1080,
            preferredDub = null,
            excludedServers = setOf("vidsrc"),
        )
        assertEquals("https://cdn/b-1080", failover.first().url)
        assertEquals("https://cdn/c-1080", failover[1].url)
    }

    @Test
    fun `episodeDisplayName strips S1E1 prefixes cleanly`() {
        val withTitle = DownloadEntry(
            sourceId = 1L,
            animeUrl = "/s",
            episodeUrl = "/1",
            title = "Show",
            episodeName = "S1E1 - The Boy Who Lived",
            episodeNumber = 1f,
        )
        val bareCode = withTitle.copy(episodeName = "S01E02", episodeNumber = 2f)
        assertEquals("The Boy Who Lived", withTitle.episodeDisplayName())
        assertEquals("Episode 2", bareCode.episodeDisplayName())
    }
}
