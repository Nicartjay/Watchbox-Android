package space.nicart.watchbox.data.remote

import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TmdbBrowseFiltersTest {

    @Test
    fun `animes only forces animation genre and Japanese language`() {
        val filters = TmdbDiscoverFilters(
            typeIndex = TMDB_FILTER_TYPE_ANIMES,
            languageIndex = 1, // English - should be overridden by ja
            genres = setOf("Comedy"),
        )
        val params = filters.buildDiscoverParams(isMovie = false, today = "2026-12-25", page = 1)
        assertEquals("16,35", params["with_genres"])
        assertEquals("ja", params["with_original_language"])
    }

    @Test
    fun `media specific filters apply only to matching media type`() {
        val filters = TmdbDiscoverFilters(
            runtimeIndex = 2, // Under 90 min (applies to both movies & TV)
            certificationIndex = 3, // PG-13 (movies only)
            releaseTypes = setOf("3", "4"), // Theatrical | Digital (movies only)
            seriesStatusIndex = 1, // Returning -> 0 (TV only)
            networkIds = setOf("49"), // HBO (TV only)
            screenedTheatrically = true, // TV only
        )
        val movieParams = filters.buildDiscoverParams(
            isMovie = true,
            today = "2026-12-25",
            page = 2,
            resolvedKeywordId = 4379,
            resolvedPersonId = 525,
            resolvedCompanyId = 41077,
        )
        assertEquals("2", movieParams["page"])
        assertEquals("90", movieParams["with_runtime.lte"])
        assertEquals("PG-13", movieParams["certification"])
        assertEquals("US", movieParams["certification_country"])
        assertEquals("3|4", movieParams["with_release_type"])
        assertEquals("525", movieParams["with_people"])
        assertEquals("4379", movieParams["with_keywords"])
        assertEquals("41077", movieParams["with_companies"])
        assertNull(movieParams["with_status"])
        assertNull(movieParams["with_networks"])
        assertNull(movieParams["screened_theatrically"])

        val tvParams = filters.buildDiscoverParams(
            isMovie = false,
            today = "2026-12-25",
            page = 2,
            resolvedKeywordId = 4379,
            resolvedPersonId = 525,
            resolvedCompanyId = 41077,
        )
        assertEquals("0", tvParams["with_status"])
        assertEquals("49", tvParams["with_networks"])
        assertEquals("true", tvParams["screened_theatrically"])
        assertEquals("90", tvParams["with_runtime.lte"])
        assertEquals("4379", tvParams["with_keywords"])
        assertEquals("41077", tvParams["with_companies"])
        assertNull(tvParams["certification"])
        assertNull(tvParams["with_release_type"])
        assertNull(tvParams["with_people"])
    }

    @Test
    fun `date sorts cap at today and TV maps title and revenue sorts`() {
        val filters = TmdbDiscoverFilters(sortIndex = 6) // Newest
        val tvParams = filters.buildDiscoverParams(isMovie = false, today = "2026-12-25", page = 1)
        assertEquals("first_air_date.desc", tvParams["sort_by"])
        assertEquals("2026-12-25", tvParams["first_air_date.lte"])
        assertEquals(MIN_VOTES_FOR_RECENT_SORT, tvParams["vote_count.gte"])

        assertEquals("name.asc", tmdbSortValue(index = 10, isMovie = false))
        assertEquals("popularity.desc", tmdbSortValue(index = 8, isMovie = false))
    }

    @Test
    fun `date range, origin country, rating bounds, vote floor, and genre OR mode map cleanly`() {
        val filters = TmdbDiscoverFilters(
            originCountryIndex = 2, // JP
            dateFrom = "2022",
            dateTo = "2026-06-30",
            minRatingIndex = 3, // 7+
            maxRatingIndex = 1, // Up to 9
            minVotesIndex = 4, // 500+
            genres = setOf("Action", "Drama"),
            matchAnyGenre = true,
        )
        val params = filters.buildDiscoverParams(isMovie = true, today = "2026-12-25", page = 1)
        assertEquals("JP", params["with_origin_country"])
        assertEquals("2022-01-01", params["primary_release_date.gte"])
        assertEquals("2026-06-30", params["primary_release_date.lte"])
        assertEquals("7", params["vote_average.gte"])
        assertEquals("9", params["vote_average.lte"])
        assertEquals("500", params["vote_count.gte"])
        assertEquals("28|18", params["with_genres"])
    }

    @Test
    fun `availability filters attach selected watch region`() {
        val filters = TmdbDiscoverFilters(
            regionIndex = 1, // PH
            providerIds = setOf("8"), // Netflix
            monetizationTypes = setOf("flatrate"),
        )
        val params = filters.buildDiscoverParams(isMovie = true, today = "2026-12-25", page = 1)
        assertEquals("PH", params["watch_region"])
        assertEquals("8", params["with_watch_providers"])
        assertEquals("flatrate", params["with_watch_monetization_types"])
    }

    @Test
    fun `anime season previous steps cleanly backwards and includes Schedule tab`() {
        val winter2026 = TmdbAnimeSeason.of(2026, 2)
        assertEquals("Winter 2026", winter2026.label)
        assertEquals("Fall 2025", winter2026.previous().label)
        assertEquals("Summer 2025", winter2026.previous().previous().label)
        val allTabs = TmdbAnimeBrowseTab.all()
        assertEquals(TmdbAnimeBrowseTab.Schedule, allTabs.first())
        assertEquals(1 + 5 + 5, allTabs.size)
    }

    @Test
    fun `activeCount counts modified scalar and multi-select filters`() {
        assertEquals(0, TmdbDiscoverFilters().activeCount())
        val custom = TmdbDiscoverFilters(
            typeIndex = TMDB_FILTER_TYPE_MOVIES,
            year = "2025",
            genres = setOf("Action", "Thriller"),
            providerIds = setOf("8"),
            keywordQuery = "cyberpunk",
        )
        assertEquals(6, custom.activeCount())
    }

    @Test
    fun `simkl calendar grouping parses RFC3339 timestamps and extracts TMDB ids`() {
        val now = parseRfc3339Millis("2026-12-25T10:00:00Z")
        assertNotNull(now)
        val entries = listOf(
            SimklEntryDto(
                title = "Frieren",
                date = "2026-12-25T14:30:00Z",
                ids = SimklIdsDto(simklId = 101L, tmdb = JsonPrimitive("209867")),
                episode = SimklEpisodeDto(episode = 5),
                animeType = "series",
            ),
            SimklEntryDto(
                title = "Solo Leveling",
                date = "2026-12-26T15:00:00Z",
                ids = SimklIdsDto(simklId = 102L, tmdb = JsonPrimitive(127532)),
                episode = SimklEpisodeDto(episode = 2),
                animeType = "series",
            ),
        )
        val days = groupSimklAnimeEntriesByLocalDay(entries, nowMs = now!!)
        assertTrue(days.isNotEmpty())
        val frierenSlot = days.flatMap { it.slots }.first { it.title == "Frieren" }
        assertEquals(209867, frierenSlot.tmdbId)
        assertEquals(5, frierenSlot.episodeNumber)
    }

    @Test
    fun `parseMdbListItemsResponse merges split movies and shows sorted by rank`() {
        val body = """
            {
              "movies": [
                {"id": 603, "rank": 2, "title": "The Matrix", "release_year": 1999},
                {"id": 157336, "rank": 1, "title": "Interstellar", "release_year": 2014}
              ],
              "shows": [
                {"id": 1396, "rank": 1, "title": "Breaking Bad", "release_year": 2008}
              ]
            }
        """.trimIndent()
        val parsed = parseMdbListItemsResponse(body)
        assertEquals(3, parsed.size)
        // Rank 1 items come before rank 2
        assertEquals(1L, parsed[0].rank)
        assertEquals(1L, parsed[1].rank)
        assertEquals(2L, parsed[2].rank)
        assertEquals("movie", parsed.first { it.id == 157336L }.mediatype)
        assertEquals("show", parsed.first { it.id == 1396L }.mediatype)
    }

    @Test
    fun `parseMdbListItemsResponse supports flat array and rejects malformed json`() {
        val flat = """
            [
              {"id": 27205, "rank": 3, "mediatype": "movie", "title": "Inception"},
              {"id": 66732, "rank": 1, "mediatype": "show", "title": "Stranger Things"}
            ]
        """.trimIndent()
        val parsed = parseMdbListItemsResponse(flat)
        assertEquals(2, parsed.size)
        assertEquals(27205L, parsed[0].id)
        assertEquals("movie", parsed[0].mediatype)
        assertEquals("show", parsed[1].mediatype)

        assertTrue(parseMdbListItemsResponse("not valid json").isEmpty())
    }
}
