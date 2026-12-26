package space.nicart.watchbox.ui.library

import org.junit.Assert.assertEquals
import org.junit.Test
import space.nicart.watchbox.data.local.DownloadEntry
import space.nicart.watchbox.data.local.DownloadState
import space.nicart.watchbox.download.DownloadProgress

class DownloadGroupingTest {

    private fun entry(
        sourceId: Long = 1L,
        animeUrl: String = "/show-a",
        episodeUrl: String,
        title: String = "Show A",
        episodeNumber: Float = -1f,
        posterUrl: String? = "https://example.com/poster.jpg",
        state: DownloadState = DownloadState.COMPLETED,
        sizeBytes: Long = 100L,
        createdAt: Long = 1000L,
    ) = DownloadEntry(
        sourceId = sourceId,
        animeUrl = animeUrl,
        episodeUrl = episodeUrl,
        title = title,
        episodeNumber = episodeNumber,
        posterUrl = posterUrl,
        sourceName = "Source",
        state = state,
        sizeBytes = sizeBytes,
        createdAt = createdAt,
    )

    @Test
    fun `compiles episodes of same show sorted by number and sums live and stored sizes`() {
        val ep2 = entry(episodeUrl = "/ep2", episodeNumber = 2f, sizeBytes = 200L, createdAt = 2000L)
        val ep1 = entry(episodeUrl = "/ep1", episodeNumber = 1f, sizeBytes = 150L, createdAt = 1000L)
        val unnumbered = entry(episodeUrl = "/ova", episodeNumber = -1f, sizeBytes = 50L, createdAt = 3000L)
        val otherShow = entry(
            animeUrl = "/show-b",
            episodeUrl = "/ep1",
            title = "Show B",
            episodeNumber = 1f,
            sizeBytes = 300L,
            createdAt = 500L,
        )

        val progress = mapOf(
            ep2.key to DownloadProgress(percent = 100f, bytesDownloaded = 250L),
        )

        val groups = buildDownloadGroups(listOf(ep2, otherShow, unnumbered, ep1), progress)

        assertEquals(2, groups.size)
        assertEquals("1::/show-a", groups[0].titleKey)
        assertEquals(listOf("/ep1", "/ep2", "/ova"), groups[0].entries.map { it.episodeUrl })
        assertEquals(450L, groups[0].totalSizeBytes)
        assertEquals(0, groups[0].activeCount)
        assertEquals(1f, groups[0].aggregateFraction, 0.001f)

        assertEquals("1::/show-b", groups[1].titleKey)
        assertEquals(1, groups[1].entries.size)
        assertEquals(300L, groups[1].totalSizeBytes)
    }

    @Test
    fun `sorts active downloading shows first and computes aggregate progress`() {
        val newerDone = entry(
            animeUrl = "/show-done",
            episodeUrl = "/ep1",
            title = "Done Show",
            state = DownloadState.COMPLETED,
            sizeBytes = 500L,
            createdAt = 9000L,
        )
        val activeEp1 = entry(
            animeUrl = "/show-active",
            episodeUrl = "/ep1",
            title = "Active Show",
            episodeNumber = 1f,
            state = DownloadState.COMPLETED,
            sizeBytes = 400L,
            createdAt = 1000L,
        )
        val activeEp2 = entry(
            animeUrl = "/show-active",
            episodeUrl = "/ep2",
            title = "Active Show",
            episodeNumber = 2f,
            state = DownloadState.DOWNLOADING,
            sizeBytes = 0L,
            createdAt = 2000L,
        )
        val progress = mapOf(
            activeEp2.key to DownloadProgress(percent = 50f, bytesDownloaded = 200L),
        )

        val groups = buildDownloadGroups(listOf(newerDone, activeEp1, activeEp2), progress)

        assertEquals(2, groups.size)
        assertEquals("1::/show-active", groups[0].titleKey)
        assertEquals(1, groups[0].activeCount)
        assertEquals(600L, groups[0].totalSizeBytes)
        assertEquals(0.75f, groups[0].aggregateFraction, 0.001f)
        assertEquals("1::/show-done", groups[1].titleKey)
    }

    @Test
    fun `picks non-blank poster from group when first episode lacks one`() {
        val ep1 = entry(episodeUrl = "/ep1", episodeNumber = 1f, posterUrl = null)
        val ep2 = entry(episodeUrl = "/ep2", episodeNumber = 2f, posterUrl = "https://example.com/ep2.jpg")

        val groups = buildDownloadGroups(listOf(ep1, ep2))

        assertEquals("https://example.com/ep2.jpg", groups.single().card.posterUrl)
    }
}
