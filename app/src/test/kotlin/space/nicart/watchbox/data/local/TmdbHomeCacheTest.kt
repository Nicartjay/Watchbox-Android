package space.nicart.watchbox.data.local

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import space.nicart.watchbox.core.network.DAILY_CACHE_MILLIS
import space.nicart.watchbox.core.network.WEEKLY_CACHE_MILLIS
import space.nicart.watchbox.data.remote.TmdbMarkLogo
import space.nicart.watchbox.domain.AnimeCard

class TmdbHomeCacheTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `evaluateHomeCacheFreshness separates daily hero from weekly rows`() {
        val now = 1_800_000_000_000L

        // Both under their windows -> FRESH (zero network on cold start)
        assertEquals(
            HomeCacheFreshness.FRESH,
            evaluateHomeCacheFreshness(
                heroSavedAtMs = now - DAILY_CACHE_MILLIS + 60_000L,
                rowsSavedAtMs = now - WEEKLY_CACHE_MILLIS + 60_000L,
                nowMs = now,
            ),
        )

        // Hero older than 24h, rows still under 7 days -> REFRESH_HERO_ONLY
        assertEquals(
            HomeCacheFreshness.REFRESH_HERO_ONLY,
            evaluateHomeCacheFreshness(
                heroSavedAtMs = now - DAILY_CACHE_MILLIS - 1_000L,
                rowsSavedAtMs = now - DAILY_CACHE_MILLIS * 3,
                nowMs = now,
            ),
        )

        // Rows older than 7 days -> REFRESH_ALL
        assertEquals(
            HomeCacheFreshness.REFRESH_ALL,
            evaluateHomeCacheFreshness(
                heroSavedAtMs = now - 1_000L,
                rowsSavedAtMs = now - WEEKLY_CACHE_MILLIS - 1_000L,
                nowMs = now,
            ),
        )
    }

    @Test
    fun `TmdbHomeCache persists and restores full homepage state across restarts`() {
        val cache = TmdbHomeCache(tempFolder.newFolder("artwork"))
        val card = AnimeCard(
            sourceId = 42L,
            url = "/movie/693134",
            title = "Dune: Part Two",
            posterUrl = "https://image.tmdb.org/t/p/w500/poster.jpg",
            sourceName = "Rentaro",
            backdropUrl = "https://image.tmdb.org/t/p/w1280/backdrop.jpg",
            heroBackdropUrl = "https://image.tmdb.org/t/p/original/backdrop.jpg",
            cardBackdropUrl = "https://image.tmdb.org/t/p/w780/backdrop.jpg",
            logoUrl = "https://image.tmdb.org/t/p/w500/logo.png",
            tmdbPosterUrl = "https://image.tmdb.org/t/p/w500/poster.jpg",
            heroPosterUrl = "https://image.tmdb.org/t/p/original/poster.jpg",
            tmdbId = 693134,
            year = "2024",
            genres = listOf("Science Fiction", "Adventure"),
            rating = 8.4,
            overview = "Follow the mythic journey of Paul Atreides.",
            isMovie = true,
        )

        val payload = CachedTmdbHome(
            heroSavedAtMs = 1_000_000L,
            rowsSavedAtMs = 900_000L,
            countryCode = "PH",
            spotlight = listOf(card.toCached()),
            top10 = listOf(card.toCached()),
            countryTrending = listOf(card.toCached()),
            serviceRows = mapOf("8" to listOf(card.toCached())),
            networkRows = mapOf("213" to listOf(card.toCached())),
            markLogos = mapOf("service:8" to TmdbMarkLogo("https://image.tmdb.org/t/p/w185/netflix.png", false).toCached()),
            cardLogos = mapOf(card.key to "https://image.tmdb.org/t/p/w300/logo.png"),
        )

        cache.write(sourceId = 42L, artworkLanguage = "en", payload = payload)

        val restored = cache.read(sourceId = 42L, artworkLanguage = "en")
        assertNotNull(restored)
        assertEquals(CURRENT_HOME_CACHE_VERSION, restored?.cacheVersion)
        assertEquals(1_000_000L, restored?.heroSavedAtMs)
        assertEquals(900_000L, restored?.rowsSavedAtMs)
        assertEquals("PH", restored?.countryCode)
        assertEquals("Dune: Part Two", restored?.spotlight?.first()?.toDomain()?.title)
        assertEquals("https://image.tmdb.org/t/p/w185/netflix.png", restored?.markLogos?.get("service:8")?.url)

        cache.clear()
        assertNull(cache.read(sourceId = 42L, artworkLanguage = "en"))
    }

    @Test
    fun `TmdbHomeCache invalidates legacy v1 cache files without schema version`() {
        val dir = tempFolder.newFolder("legacy-cache")
        val legacyFile = java.io.File(dir, "tmdb_home_42_en.json")
        legacyFile.writeText(
            """{"heroSavedAtMs":1000000,"rowsSavedAtMs":900000,"countryCode":"US"}""",
        )
        val cache = TmdbHomeCache(dir)
        assertNull(cache.read(sourceId = 42L, artworkLanguage = "en"))
    }

    @Test
    fun `collectHomePrefetchUrls includes HD hero artwork, mark logos, and card backdrops without duplicates`() {
        val card = AnimeCard(
            sourceId = 42L,
            url = "/movie/1",
            title = "Sample",
            posterUrl = "https://image.tmdb.org/t/p/w500/p.jpg",
            backdropUrl = "https://image.tmdb.org/t/p/w1280/b.jpg",
            heroBackdropUrl = "https://image.tmdb.org/t/p/original/b.jpg",
            cardBackdropUrl = "https://image.tmdb.org/t/p/w780/b.jpg",
            logoUrl = "https://image.tmdb.org/t/p/w500/l.png",
            heroPosterUrl = "https://image.tmdb.org/t/p/original/p.jpg",
        )
        val urls = collectHomePrefetchUrls(
            spotlight = listOf(card),
            top10 = listOf(card),
            countryTrending = listOf(card),
            onAir = listOf(card),
            latest = listOf(card),
            anime = listOf(card),
            serviceItems = emptyList(),
            networkItems = emptyList(),
            topRated = emptyList(),
            markLogos = mapOf("service:8" to TmdbMarkLogo("https://image.tmdb.org/t/p/w185/n.png", false)),
            cardLogos = mapOf(card.key to "https://image.tmdb.org/t/p/w300/l.png"),
        )

        assertTrue("https://image.tmdb.org/t/p/original/p.jpg" in urls)
        assertTrue("https://image.tmdb.org/t/p/original/b.jpg" in urls)
        assertTrue("https://image.tmdb.org/t/p/w500/p.jpg" in urls)
        assertTrue("https://image.tmdb.org/t/p/w500/l.png" in urls)
        assertTrue("https://image.tmdb.org/t/p/w185/n.png" in urls)
        assertTrue("https://image.tmdb.org/t/p/w780/b.jpg" in urls)
        assertEquals(urls.size, urls.distinct().size)
    }
}
