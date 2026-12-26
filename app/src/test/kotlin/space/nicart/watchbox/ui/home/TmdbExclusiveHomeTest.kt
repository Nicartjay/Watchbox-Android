package space.nicart.watchbox.ui.home

import eu.kanade.tachiyomi.animesource.AnimeCatalogueSource
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.animesource.model.AnimesPage
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.animesource.model.Video
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import space.nicart.watchbox.data.local.AppSettings
import space.nicart.watchbox.data.remote.TMDB_NETWORKS
import space.nicart.watchbox.data.remote.TMDB_POPULAR_GENRES
import space.nicart.watchbox.data.remote.TMDB_TRENDING_COUNTRIES
import space.nicart.watchbox.data.remote.TMDB_WATCH_PROVIDERS
import space.nicart.watchbox.data.remote.TmdbAnimeSeason
import space.nicart.watchbox.data.remote.TmdbCatalogueItem
import space.nicart.watchbox.data.remote.TmdbType
import space.nicart.watchbox.data.remote.TrendingWindow
import space.nicart.watchbox.data.remote.countryFlagEmoji
import space.nicart.watchbox.data.remote.interleaveCatalogue
import space.nicart.watchbox.data.remote.orderedTrendingCountries
import space.nicart.watchbox.data.remote.selectDailySpotlight
import space.nicart.watchbox.data.remote.tmdbCountryOption
import space.nicart.watchbox.extension.findRentaroSource
import space.nicart.watchbox.extension.isRentaroExtension
import space.nicart.watchbox.extension.isTmdbExclusiveHomeActive
import space.nicart.watchbox.extension.model.Extension

class TmdbExclusiveHomeTest {

    private class FakeCatalogueSource(
        override val id: Long,
        override val name: String,
    ) : AnimeCatalogueSource {
        override val lang: String = "en"
        override val supportsLatest: Boolean = true
        override suspend fun getPopularAnime(page: Int) = AnimesPage(emptyList(), false)
        override suspend fun getSearchAnime(page: Int, query: String, filters: AnimeFilterList) =
            AnimesPage(emptyList(), false)
        override suspend fun getLatestUpdates(page: Int) = AnimesPage(emptyList(), false)
        override fun getFilterList() = AnimeFilterList()
        override suspend fun getAnimeDetails(anime: SAnime) = anime
        override suspend fun getEpisodeList(anime: SAnime) = emptyList<SEpisode>()
        override suspend fun getVideoList(episode: SEpisode) = emptyList<Video>()
    }

    private fun fakeInstalled(pkgName: String, name: String, sourceId: Long, sourceName: String) =
        Extension.Installed(
            name = name,
            pkgName = pkgName,
            versionName = "1.0",
            versionCode = 1L,
            libVersion = 16.0,
            lang = "en",
            isNsfw = false,
            sources = listOf(FakeCatalogueSource(sourceId, sourceName)),
            icon = null,
        )

    @Test
    fun `tmdbExclusiveHome defaults to false`() {
        assertFalse(AppSettings().tmdbExclusiveHome)
    }

    @Test
    fun `rentaro detection gates tmdb exclusive home cleanly`() {
        val other = fakeInstalled("eu.kanade.tachiyomi.animeextension.en.other", "Other", 10L, "Other")
        val rentaro = fakeInstalled("eu.kanade.tachiyomi.animeextension.en.rentaro", "Rentaro", 42L, "Rentaro")

        assertFalse(isRentaroExtension(other))
        assertTrue(isRentaroExtension(rentaro))
        assertNull(findRentaroSource(listOf(other)))

        val found = findRentaroSource(listOf(other, rentaro))
        assertNotNull(found)
        assertEquals(42L, found?.sourceId)
        assertEquals("Rentaro", found?.sourceName)

        assertFalse(isTmdbExclusiveHomeActive(settingEnabled = false, installed = listOf(rentaro)))
        assertFalse(isTmdbExclusiveHomeActive(settingEnabled = true, installed = listOf(other)))
        assertTrue(isTmdbExclusiveHomeActive(settingEnabled = true, installed = listOf(other, rentaro)))
    }

    @Test
    fun `desktop catalogue tables match WatchBox Desktop counts and genre ids`() {
        assertEquals(17, TMDB_WATCH_PROVIDERS.size)
        assertEquals("8", TMDB_WATCH_PROVIDERS.first().id)
        assertEquals(16, TMDB_NETWORKS.size)
        assertEquals("213", TMDB_NETWORKS.first().id)
        assertEquals(25, TMDB_POPULAR_GENRES.size)
        assertTrue(TMDB_POPULAR_GENRES.all { it.movieGenreId != null || it.tvGenreId != null })
        assertTrue(TMDB_POPULAR_GENRES.all { it.backdropPath.startsWith("/") })
    }

    @Test
    fun `anime season windows map quarters accurately`() {
        val winter = TmdbAnimeSeason.of(2026, 2)
        assertEquals("Winter", winter.name)
        assertEquals("2026-01-01", winter.firstDay)
        assertEquals("2026-03-31", winter.lastDay)

        val fall = TmdbAnimeSeason.of(2026, 12)
        assertEquals("Fall", fall.name)
        assertEquals("2026-10-01", fall.firstDay)
        assertEquals("2026-12-31", fall.lastDay)
    }

    @Test
    fun `selectDailySpotlight anchors top item, deduplicates, and caps at 6`() {
        fun item(id: Int, type: TmdbType = TmdbType.MOVIE) = TmdbCatalogueItem(
            tmdbId = id,
            type = type,
            title = "Title $id",
            posterPath = "/p$id.jpg",
            backdropPath = "/b$id.jpg",
            overview = "Overview $id",
            rating = 8.0,
            voteCount = 100,
            year = "2026",
            genreIds = listOf(28),
        )

        val popular = (1..10).map { item(it) }
        val latest = listOf(item(1), item(11, TmdbType.TV), item(12, TmdbType.TV))
        val picks = selectDailySpotlight(popular, latest, daySeed = 100L, limit = 6)

        assertEquals(6, picks.size)
        assertEquals(1, picks.first().tmdbId)
        assertEquals(6, picks.distinctBy { it.tmdbId to it.type }.size)
        assertEquals("/movie/1", picks.first().rentaroUrl)
    }

    @Test
    fun `interleaveCatalogue alternates lists and removes duplicates`() {
        fun item(id: Int, type: TmdbType) = TmdbCatalogueItem(
            tmdbId = id,
            type = type,
            title = "Item $id",
            posterPath = null,
            backdropPath = null,
            overview = "",
            rating = 7.5,
            voteCount = 50,
            year = "2025",
            genreIds = emptyList(),
        )

        val movies = listOf(item(1, TmdbType.MOVIE), item(2, TmdbType.MOVIE))
        val tv = listOf(item(10, TmdbType.TV), item(1, TmdbType.MOVIE))
        val merged = interleaveCatalogue(movies, tv)

        assertEquals(
            listOf(1 to TmdbType.MOVIE, 10 to TmdbType.TV, 2 to TmdbType.MOVIE),
            merged.map { it.tmdbId to it.type },
        )
    }

    @Test
    fun `country trending metadata resolves flags, dynamic locales, and current-first order`() {
        assertEquals("🇵🇭", countryFlagEmoji("ph"))
        assertEquals("🇯🇵", countryFlagEmoji("JP"))
        assertEquals("🌐", countryFlagEmoji("bad"))

        val ph = tmdbCountryOption("ph")
        assertEquals("PH", ph.code)
        assertEquals("Philippines", ph.name)
        assertEquals("🇵🇭", ph.flag)

        val nz = tmdbCountryOption("NZ")
        assertEquals("NZ", nz.code)
        assertEquals("New Zealand", nz.name)
        assertEquals("🇳🇿", nz.flag)

        assertEquals(20, TMDB_TRENDING_COUNTRIES.size)
        val ordered = orderedTrendingCountries("JP")
        assertEquals("JP", ordered.first().code)
        assertEquals(20, ordered.size)
        assertEquals(ordered.size, ordered.distinctBy { it.code }.size)

        val orderedDynamic = orderedTrendingCountries("NZ")
        assertEquals("NZ", orderedDynamic.first().code)
        assertEquals(20, orderedDynamic.size)
        assertEquals(20, orderedDynamic.distinctBy { it.code }.size)

        assertEquals(
            listOf(TrendingWindow.DAILY, TrendingWindow.WEEKLY, TrendingWindow.MONTHLY),
            TrendingWindow.entries,
        )
    }
}
