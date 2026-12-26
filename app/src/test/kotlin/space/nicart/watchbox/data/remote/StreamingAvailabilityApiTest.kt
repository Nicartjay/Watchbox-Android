package space.nicart.watchbox.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamingAvailabilityApiTest {

    @Test
    fun `parseStreamingAvailabilityTopShows maps shows tmdbId images and 10-scale rating`() {
        val body = """
            [
              {
                "id": "123",
                "showType": "series",
                "tmdbId": "tv/1399",
                "title": "Game of Thrones",
                "overview": "Seven noble families fight.",
                "firstAirYear": 2011,
                "rating": 93,
                "genres": [
                  {"id": "drama", "name": "Drama"},
                  {"id": "fantasy", "name": "Fantasy"}
                ],
                "imageSet": {
                  "verticalPoster": {
                    "w240": "https://cdn.example/v240.jpg",
                    "w480": "https://cdn.example/v480.jpg"
                  },
                  "horizontalBackdrop": {
                    "w720": "https://cdn.example/h720.jpg",
                    "w1080": "https://cdn.example/h1080.jpg"
                  }
                }
              },
              {
                "id": "456",
                "showType": "movie",
                "tmdbId": "movie/157336",
                "title": "Interstellar",
                "overview": "Across the stars.",
                "releaseYear": 2014,
                "rating": 87,
                "genres": [{"id": "scifi", "name": "Science Fiction"}],
                "imageSet": {
                  "verticalPoster": {"480": "https://cdn.example/inter480.jpg"},
                  "horizontalBackdrop": {"1080": "https://cdn.example/inter1080.jpg"}
                }
              }
            ]
        """.trimIndent()

        val items = parseStreamingAvailabilityTopShows(body)
        assertEquals(2, items.size)

        val got = items[0]
        assertEquals(1399, got.tmdbId)
        assertEquals(TmdbType.TV, got.type)
        assertEquals("/tv/1399", got.rentaroUrl)
        assertEquals("2011", got.year)
        assertEquals(9.3, got.rating, 0.001)
        assertEquals("https://cdn.example/v480.jpg", got.posterUrl)
        assertEquals("https://cdn.example/h1080.jpg", got.backdropUrl)
        assertEquals(listOf(18, 14), got.genreIds)

        val interstellar = items[1]
        assertEquals(157336, interstellar.tmdbId)
        assertEquals(TmdbType.MOVIE, interstellar.type)
        assertEquals("/movie/157336", interstellar.rentaroUrl)
        assertEquals("2014", interstellar.year)
        assertEquals(8.7, interstellar.rating, 0.001)
        assertEquals("https://cdn.example/inter480.jpg", interstellar.posterUrl)
        assertEquals("https://cdn.example/inter1080.jpg", interstellar.backdropUrl)
    }

    @Test
    fun `parseStreamingAvailabilitySearchResponse handles filters wrapper and deduplicates`() {
        val body = """
            {
              "shows": [
                {"showType": "movie", "tmdbId": "movie/603", "title": "The Matrix", "releaseYear": 1999, "rating": 87},
                {"showType": "movie", "tmdbId": "movie/603", "title": "The Matrix Dup", "releaseYear": 1999, "rating": 87},
                {"showType": "movie", "tmdbId": "", "title": "Missing TMDB ID", "releaseYear": 2020, "rating": 70}
              ],
              "hasMore": true
            }
        """.trimIndent()

        val items = parseStreamingAvailabilitySearchResponse(body)
        assertEquals(1, items.size)
        assertEquals("The Matrix", items.first().title)
        assertEquals(603, items.first().tmdbId)
    }

    @Test
    fun `provider and genre mappers cover WatchBox services and genres`() {
        assertEquals("https://developers.movieofthenight.com/", StreamingAvailabilityApi.DEVELOPER_PORTAL_URL)
        assertEquals("netflix", tmdbProviderToStreamingAvailabilityService("8"))
        assertEquals("disney", tmdbProviderToStreamingAvailabilityService("337"))
        assertEquals("prime", tmdbProviderToStreamingAvailabilityService("9"))
        assertEquals("apple", tmdbProviderToStreamingAvailabilityService("350"))
        assertEquals("hulu", tmdbProviderToStreamingAvailabilityService("15"))
        assertEquals("hbo", tmdbProviderToStreamingAvailabilityService("1899"))
        assertEquals("paramount", tmdbProviderToStreamingAvailabilityService("2303"))
        assertEquals("peacock", tmdbProviderToStreamingAvailabilityService("386"))
        assertEquals("crunchyroll", tmdbProviderToStreamingAvailabilityService("283"))
        assertEquals("starz", tmdbProviderToStreamingAvailabilityService("43"))
        assertNull(tmdbProviderToStreamingAvailabilityService("999999"))

        assertEquals("scifi", tmdbGenreToStreamingAvailabilityId("Science Fiction"))
        assertEquals("action", tmdbGenreToStreamingAvailabilityId("Action & Adventure"))
        assertEquals("animation", tmdbGenreToStreamingAvailabilityId("Animation"))
        assertEquals("family", tmdbGenreToStreamingAvailabilityId("Kids"))
        assertNull(tmdbGenreToStreamingAvailabilityId("Unknown Genre"))
    }

    @Test
    fun `parseStreamingAvailabilityCountries and catalog prioritize user country services then global brands`() {
        val body = """
            {
              "ph": {
                "countryCode": "ph",
                "name": "Philippines",
                "services": [
                  {"id": "netflix", "name": "Netflix", "themeColorCode": "#e50914"},
                  {"id": "disney", "name": "Disney+", "themeColorCode": "#0063e5"}
                ]
              },
              "us": {
                "countryCode": "us",
                "name": "United States",
                "services": [
                  {"id": "netflix", "name": "Netflix", "themeColorCode": "#e50914"},
                  {"id": "hulu", "name": "Hulu", "themeColorCode": "#1ce783"},
                  {"id": "peacock", "name": "Peacock", "themeColorCode": "#f4b400"}
                ]
              },
              "gb": {
                "countryCode": "gb",
                "name": "United Kingdom",
                "services": [
                  {"id": "iplayer", "name": "BBC iPlayer", "themeColorCode": "#ff4c98"}
                ]
              }
            }
        """.trimIndent()

        val raw = parseStreamingAvailabilityCountries(body)
        val catalog = buildSaCountriesCatalog(raw, userCountryCode = "PH")

        assertEquals(3, catalog.countries.size)
        assertEquals(listOf("netflix", "disney", "hulu", "peacock", "iplayer"), catalog.brands.map { it.id })
        assertEquals("ph", catalog.brands.first { it.id == "netflix" }.countryCode)
        assertEquals("us", catalog.brands.first { it.id == "hulu" }.countryCode)
        assertEquals("gb", catalog.brands.first { it.id == "iplayer" }.countryCode)
    }

    @Test
    fun `parseStreamingAvailabilityChangesResponse preserves change order and deduplicates`() {
        val body = """
            {
              "changes": [
                {"showId": "s2"},
                {"showId": "s1"},
                {"showId": "s2"}
              ],
              "shows": {
                "s1": {"id": "s1", "showType": "movie", "tmdbId": "movie/101", "title": "First Added", "releaseYear": 2026, "rating": 81},
                "s2": {"id": "s2", "showType": "series", "tmdbId": "tv/202", "title": "Newest Drop", "firstAirYear": 2026, "rating": 88}
              }
            }
        """.trimIndent()

        val items = parseStreamingAvailabilityChangesResponse(body)
        assertEquals(2, items.size)
        assertEquals("Newest Drop", items[0].title)
        assertEquals("First Added", items[1].title)
    }

    @Test
    fun `parseStreamingAvailabilitySearchPage extracts cursor pagination`() {
        val body = """
            {
              "shows": [
                {"showType": "movie", "tmdbId": "movie/603", "title": "The Matrix", "releaseYear": 1999, "rating": 87}
              ],
              "hasMore": true,
              "nextCursor": "abc:123"
            }
        """.trimIndent()

        val page = parseStreamingAvailabilitySearchPage(body)
        assertEquals(1, page.items.size)
        assertTrue(page.hasMore)
        assertEquals("abc:123", page.nextCursor)

        val endPage = parseStreamingAvailabilitySearchPage("""{"shows":[],"hasMore":false}""")
        assertFalse(endPage.hasMore)
        assertNull(endPage.nextCursor)
    }

    @Test
    fun `buildSupportedTop20Countries excludes unsupported countries and pins current country first`() {
        val supported = setOf(
            "PH", "US", "JP", "KR", "GB", "CA", "AU", "IN", "ID", "TH",
            "SG", "FR", "DE", "ES", "IT", "BR", "MX", "TR", "SE", "HK", "MY", "NL",
        )
        val top20 = buildSupportedTop20Countries(supported, currentCountryCode = "JP")
        assertEquals(20, top20.size)
        assertEquals("JP", top20.first().code)
        assertFalse(top20.any { it.code == "TW" })
        assertTrue(top20.any { it.code == "HK" })
    }

    @Test
    fun `filterRecentReleaseItems drops older catalog re-additions like 1985 films`() {
        val sample = listOf(
            TmdbCatalogueItem(1, TmdbType.MOVIE, "Classic 1985", null, null, "", 8.5, 0, "1985", emptyList()),
            TmdbCatalogueItem(2, TmdbType.MOVIE, "Recent 2026", null, null, "", 7.8, 0, "2026", emptyList()),
            TmdbCatalogueItem(3, TmdbType.TV, "Recent 2025", null, null, "", 8.1, 0, "2025", emptyList()),
            TmdbCatalogueItem(4, TmdbType.MOVIE, "Missing Year", null, null, "", 7.0, 0, null, emptyList()),
        )
        val filtered = filterRecentReleaseItems(sample, minYear = 2025, maxYear = 2026)
        assertEquals(listOf("Recent 2026", "Recent 2025"), filtered.map { it.title })
    }
}
