package space.nicart.watchbox.ui.person

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import space.nicart.watchbox.data.remote.TmdbExtras
import space.nicart.watchbox.data.remote.TmdbPerson
import space.nicart.watchbox.data.remote.TmdbPersonCredit
import space.nicart.watchbox.data.remote.WikipediaPersonApi
import space.nicart.watchbox.data.remote.mergePersonCredits
import space.nicart.watchbox.domain.AnimeDetail
import space.nicart.watchbox.domain.AnimeStatus
import space.nicart.watchbox.ui.detail.CAST_PREVIEW_LIMIT
import space.nicart.watchbox.ui.detail.resolveDetailCast

class PersonCreditsAndWikipediaTest {

    @Test
    fun `mergePersonCredits prioritizes directing credits for directors`() {
        val cameo = TmdbPersonCredit(
            tmdbId = 10,
            title = "Cameo Movie",
            role = "Self",
            posterUrl = "https://img/cameo.jpg",
            popularity = 90.0,
            voteCount = 500,
            isMovie = true,
        )
        val directed = TmdbPersonCredit(
            tmdbId = 20,
            title = "Oppenheimer",
            role = "Director",
            posterUrl = "https://img/opp.jpg",
            popularity = 80.0,
            voteCount = 8000,
            isMovie = true,
        )
        val producerOnly = TmdbPersonCredit(
            tmdbId = 30,
            title = "Produced Film",
            role = "Producer",
            posterUrl = "https://img/prod.jpg",
            popularity = 40.0,
            voteCount = 400,
            isMovie = true,
        )

        val merged = mergePersonCredits(
            cast = listOf(cameo),
            crew = listOf(producerOnly, directed),
            knownForDepartment = "Directing",
        )

        assertEquals(20, merged.first().tmdbId)
        assertEquals("Director", merged.first().role)
    }

    @Test
    fun `mergePersonCredits ranks scripted roles ahead of self appearances and deduplicates`() {
        val talkShow = TmdbPersonCredit(
            tmdbId = 1,
            title = "Late Night",
            role = "Self - Guest",
            posterUrl = "https://img/talk.jpg",
            popularity = 200.0,
            voteCount = 400,
            isMovie = false,
        )
        val leadRole = TmdbPersonCredit(
            tmdbId = 2,
            title = "Star Wars: The Last Jedi",
            role = "Rey",
            posterUrl = "https://img/sw.jpg",
            popularity = 55.0,
            voteCount = 15000,
            isMovie = true,
        )
        val duplicateBlankRole = TmdbPersonCredit(
            tmdbId = 2,
            title = "Star Wars: The Last Jedi",
            role = "",
            posterUrl = "https://img/sw.jpg",
            popularity = 55.0,
            voteCount = 15000,
            isMovie = true,
        )

        val merged = mergePersonCredits(
            cast = listOf(duplicateBlankRole, talkShow, leadRole),
            crew = emptyList(),
            knownForDepartment = "Acting",
        )

        assertEquals(2, merged.size)
        assertEquals(2, merged.first().tmdbId)
        assertEquals("Rey", merged.first().role)
    }

    @Test
    fun `mergePersonCredits sorts related movies and series newest to oldest by date`() {
        val olderHit = TmdbPersonCredit(
            tmdbId = 1,
            title = "Older Blockbuster",
            role = "Lead",
            posterUrl = "https://img/old.jpg",
            year = "2019",
            releaseDate = "2019-05-01",
            popularity = 180.0,
            voteCount = 12000,
        )
        val midYear = TmdbPersonCredit(
            tmdbId = 2,
            title = "Spring Release",
            role = "Lead",
            posterUrl = "https://img/spring.jpg",
            year = "2026",
            releaseDate = "2026-03-14",
            popularity = 30.0,
            voteCount = 120,
        )
        val newest = TmdbPersonCredit(
            tmdbId = 3,
            title = "Winter Release",
            role = "Lead",
            posterUrl = "https://img/winter.jpg",
            year = "2026",
            releaseDate = "2026-11-20",
            popularity = 20.0,
            voteCount = 80,
        )
        val undated = TmdbPersonCredit(
            tmdbId = 4,
            title = "Untitled Upcoming",
            role = "Lead",
            posterUrl = "https://img/tba.jpg",
            year = null,
            releaseDate = null,
            popularity = 90.0,
        )

        val merged = mergePersonCredits(
            cast = listOf(olderHit, undated, midYear, newest),
            crew = emptyList(),
            knownForDepartment = "Acting",
        )

        assertEquals(listOf(3, 2, 1, 4), merged.map { it.tmdbId })
    }

    @Test
    fun `wikipedia summary parser handles valid bio and rejects disambiguation pages`() {
        val validJson = """
            {
              "type": "standard",
              "title": "Daisy Ridley",
              "description": "English actress",
              "extract": "Daisy Jazz Isobel Ridley is an English actress.",
              "thumbnail": { "source": "https://upload.wikimedia.org/thumb.jpg" },
              "originalimage": { "source": "https://upload.wikimedia.org/orig.jpg" },
              "content_urls": {
                "mobile": { "page": "https://en.m.wikipedia.org/wiki/Daisy_Ridley" }
              }
            }
        """.trimIndent()

        val parsed = WikipediaPersonApi.parseSummary(validJson)
        assertEquals("Daisy Ridley", parsed?.title)
        assertEquals("Daisy Jazz Isobel Ridley is an English actress.", parsed?.extract)
        assertEquals("English actress", parsed?.description)
        assertEquals("https://upload.wikimedia.org/orig.jpg", parsed?.thumbnailUrl)
        assertEquals("https://en.m.wikipedia.org/wiki/Daisy_Ridley", parsed?.pageUrl)

        val disambigJson = """
            {
              "type": "disambiguation",
              "title": "Chris Evans",
              "extract": "Chris Evans may refer to..."
            }
        """.trimIndent()
        assertNull(WikipediaPersonApi.parseSummary(disambigJson))
    }

    @Test
    fun `wikipedia search parser returns top matching title`() {
        val searchJson = """
            {
              "query": {
                "search": [
                  { "title": "Chris Evans (actor)" },
                  { "title": "Chris Evans (presenter)" }
                ]
              }
            }
        """.trimIndent()

        assertEquals("Chris Evans (actor)", WikipediaPersonApi.parseSearchTitle(searchJson))
    }

    @Test
    fun `resolveDetailCast preserves full list above 8 for overflow chevron`() {
        val twelveCast = (1..12).map { index ->
            TmdbPerson(id = index, name = "Actor $index", role = "Role $index")
        }
        val detail = AnimeDetail(
            sourceId = 1L,
            sourceName = "Test",
            url = "/movie/1",
            title = "Sample",
            posterUrl = null,
            backdropUrl = null,
            logoUrl = null,
            description = "",
            genres = emptyList(),
            status = AnimeStatus.COMPLETED,
            author = null,
            artist = null,
            year = "2024",
            rating = 8.5,
            episodes = emptyList(),
            extras = TmdbExtras(cast = twelveCast),
        )

        val resolved = resolveDetailCast(detail)
        assertEquals(12, resolved.size)
        assertTrue(resolved.size > CAST_PREVIEW_LIMIT)
    }

    @Test
    fun `formatPersonLifespan formats living and deceased spans accurately`() {
        assertEquals(
            "Apr 10, 1992 (age 34)",
            formatPersonLifespan(
                birthday = "1992-04-10",
                deathday = null,
                todayYear = 2026,
                todayMonthDay = 1225,
            ),
        )
        assertEquals(
            "Dec 30, 1992 (age 33)",
            formatPersonLifespan(
                birthday = "1992-12-30",
                deathday = null,
                todayYear = 2026,
                todayMonthDay = 1225,
            ),
        )
        assertEquals(
            "Oct 21, 1956 – Dec 27, 2016 (aged 60)",
            formatPersonLifespan(
                birthday = "1956-10-21",
                deathday = "2016-12-27",
            ),
        )
        assertNull(formatPersonLifespan(birthday = null, deathday = null))
        assertNull(formatPersonLifespan(birthday = "invalid", deathday = null))
    }
}
