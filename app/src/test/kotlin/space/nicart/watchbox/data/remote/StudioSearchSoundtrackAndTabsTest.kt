package space.nicart.watchbox.data.remote

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import space.nicart.watchbox.domain.AnimeCard
import space.nicart.watchbox.domain.TmdbSearchBundle
import space.nicart.watchbox.ui.components.InlineMarkdownToken
import space.nicart.watchbox.ui.components.MarkdownBlock
import space.nicart.watchbox.ui.components.parseInlineMarkdownTokens
import space.nicart.watchbox.ui.components.parseMarkdownBlocks
import space.nicart.watchbox.ui.detail.DetailTab
import space.nicart.watchbox.ui.detail.availableDetailTabs
import space.nicart.watchbox.ui.detail.readableAccentOnWhite
import space.nicart.watchbox.ui.detail.resolveEffectiveDetailTab
import space.nicart.watchbox.ui.detail.sampleVibrantAccentFromPixels
import space.nicart.watchbox.ui.home.remainingHeroDwellMs
import space.nicart.watchbox.ui.search.TmdbSearchFilter
import space.nicart.watchbox.ui.search.resolveTmdbSearchFilter

class StudioSearchSoundtrackAndTabsTest {

    @Test
    fun `parseItunesSoundtrackResponse filters relevance upgrades artwork and caps at 8`() {
        val entries = (1..10).joinToString(",") { i ->
            """
            {
              "trackName": "Track $i",
              "artistName": "Hans Zimmer",
              "collectionName": "Interstellar (Original Motion Picture Soundtrack)",
              "artworkUrl100": "https://is1-ssl.mzstatic.com/image/thumb/art$i/100x100bb.jpg",
              "previewUrl": "https://audio-ssl.itunes.apple.com/preview$i.m4a",
              "trackViewUrl": "https://music.apple.com/track/$i"
            }
            """.trimIndent()
        }
        val noiseNoPreview = """
            {
              "trackName": "No Preview Song",
              "artistName": "Hans Zimmer",
              "collectionName": "Interstellar Soundtrack",
              "previewUrl": ""
            }
        """.trimIndent()
        val noiseUnrelated = """
            {
              "trackName": "Random Pop Hit",
              "artistName": "Unknown",
              "collectionName": "Summer Mix 2024",
              "previewUrl": "https://audio-ssl.itunes.apple.com/unrelated.m4a"
            }
        """.trimIndent()

        val body = """{"results":[$noiseNoPreview,$noiseUnrelated,$entries]}"""
        val tracks = parseItunesSoundtrackResponse(body, "Interstellar")

        assertEquals(8, tracks.size)
        assertEquals("Track 1", tracks.first().title)
        assertEquals("Hans Zimmer", tracks.first().artist)
        assertEquals(
            "https://is1-ssl.mzstatic.com/image/thumb/art1/300x300bb.jpg",
            tracks.first().artworkUrl,
        )
        assertEquals("https://audio-ssl.itunes.apple.com/preview1.m4a", tracks.first().previewUrl)
    }

    @Test
    fun `sortStudioCredits deduplicates and sorts newest to oldest`() {
        val input = listOf(
            TmdbPersonCredit(
                tmdbId = 10,
                title = "Older Film",
                posterUrl = "https://img/old.jpg",
                year = "2018",
                releaseDate = "2018-05-01",
                isMovie = true,
                popularity = 90.0,
            ),
            TmdbPersonCredit(
                tmdbId = 10,
                title = "Older Film Duplicate",
                posterUrl = "https://img/old.jpg",
                year = "2018",
                releaseDate = "2018-05-01",
                isMovie = true,
                popularity = 90.0,
            ),
            TmdbPersonCredit(
                tmdbId = 20,
                title = "Newest Series",
                posterUrl = "https://img/new.jpg",
                year = "2025",
                releaseDate = "2025-11-10",
                isMovie = false,
                popularity = 40.0,
            ),
            TmdbPersonCredit(
                tmdbId = 30,
                title = "No Poster Entry",
                posterUrl = null,
                year = "2026",
                releaseDate = "2026-01-01",
                isMovie = true,
                popularity = 10.0,
            ),
        )

        val sorted = sortStudioCredits(input)
        assertEquals(listOf("Newest Series", "Older Film", "No Poster Entry"), sorted.map { it.title })
    }

    @Test
    fun `parseTmdbMultiAndPeopleSearch separates movies tv and merges people`() {
        val multiJson = """
            {
              "results": [
                {
                  "id": 27205,
                  "media_type": "movie",
                  "title": "Inception",
                  "poster_path": "/inception.jpg",
                  "release_date": "2010-07-16",
                  "vote_average": 8.4
                },
                {
                  "id": 1396,
                  "media_type": "tv",
                  "name": "Breaking Bad",
                  "poster_path": "/bb.jpg",
                  "first_air_date": "2008-01-20",
                  "vote_average": 8.9
                },
                {
                  "id": 525,
                  "media_type": "person",
                  "name": "Christopher Nolan",
                  "known_for_department": "Directing",
                  "profile_path": "/nolan.jpg",
                  "popularity": 85.0,
                  "known_for": [{"title": "Inception"}, {"title": "Interstellar"}]
                }
              ]
            }
        """.trimIndent()
        val personJson = """
            {
              "results": [
                {
                  "id": 525,
                  "name": "Christopher Nolan",
                  "known_for_department": "Directing",
                  "profile_path": "/nolan.jpg",
                  "popularity": 85.0,
                  "known_for": [{"title": "Inception"}]
                },
                {
                  "id": 6193,
                  "name": "Leonardo DiCaprio",
                  "known_for_department": "Acting",
                  "profile_path": "/leo.jpg",
                  "popularity": 95.0,
                  "known_for": [{"title": "Inception"}]
                }
              ]
            }
        """.trimIndent()

        val result = parseTmdbMultiAndPeopleSearch(multiJson, personJson)
        assertEquals(listOf("Inception"), result.movies.map { it.title })
        assertEquals(listOf("Breaking Bad"), result.tv.map { it.title })
        assertEquals(listOf("Leonardo DiCaprio", "Christopher Nolan"), result.people.map { it.name })
        assertEquals(listOf("Inception", "Interstellar"), result.people[1].knownForTitles)
    }

    @Test
    fun `availableDetailTabs hides empty tabs and resolveEffectiveDetailTab falls back cleanly`() {
        val onlyEpisodesAndSoundtrack = availableDetailTabs(
            hasEpisodes = true,
            hasSimilar = false,
            hasSoundtrack = true,
            hasDetails = false,
        )
        assertEquals(listOf(DetailTab.EPISODES, DetailTab.SOUNDTRACK), onlyEpisodesAndSoundtrack)
        assertEquals(
            DetailTab.EPISODES,
            resolveEffectiveDetailTab(DetailTab.DETAILS, onlyEpisodesAndSoundtrack),
        )
        assertEquals(
            DetailTab.SOUNDTRACK,
            resolveEffectiveDetailTab(DetailTab.SOUNDTRACK, onlyEpisodesAndSoundtrack),
        )

        val none = availableDetailTabs(
            hasEpisodes = false,
            hasSimilar = false,
            hasSoundtrack = false,
            hasDetails = false,
        )
        assertTrue(none.isEmpty())
        assertNull(resolveEffectiveDetailTab(DetailTab.DETAILS, none))
    }

    @Test
    fun `resolveTmdbSearchFilter keeps non-empty bucket and resets empty bucket to ALL`() {
        val movieCard = AnimeCard(1L, "/movie/1", "Dune", null, "Rentaro", isMovie = true)
        val person = TmdbSearchPerson(id = 7, name = "Denis Villeneuve")
        val bundle = TmdbSearchBundle(movies = listOf(movieCard), tv = emptyList(), people = listOf(person))

        assertEquals(TmdbSearchFilter.PEOPLE, resolveTmdbSearchFilter(TmdbSearchFilter.PEOPLE, bundle))
        assertEquals(TmdbSearchFilter.MOVIES, resolveTmdbSearchFilter(TmdbSearchFilter.MOVIES, bundle))
        assertEquals(TmdbSearchFilter.ALL, resolveTmdbSearchFilter(TmdbSearchFilter.TV, bundle))
    }

    @Test
    fun `markdown parser handles headings bullets quotes bold italic code and links`() {
        val md = """
            ## What's New
            - **Soundtrack tab** with *30-second* `iTunes` previews
            - See [release notes](https://example.com) for details
            > Tip: tap any studio icon
            ---
            Enjoy the update!
        """.trimIndent()

        val blocks = parseMarkdownBlocks(md)
        assertEquals(6, blocks.size)
        assertEquals(MarkdownBlock.Heading(2, "What's New"), blocks[0])
        assertTrue(blocks[1] is MarkdownBlock.Bullet)
        assertTrue(blocks[2] is MarkdownBlock.Bullet)
        assertEquals(MarkdownBlock.Quote("Tip: tap any studio icon"), blocks[3])
        assertEquals(MarkdownBlock.Divider, blocks[4])
        assertEquals(MarkdownBlock.Paragraph("Enjoy the update!"), blocks[5])

        val tokens = parseInlineMarkdownTokens("**Soundtrack tab** with *30-second* `iTunes` and [docs](https://a.b)")
        assertEquals(
            listOf(
                InlineMarkdownToken.Bold("Soundtrack tab"),
                InlineMarkdownToken.Plain(" with "),
                InlineMarkdownToken.Italic("30-second"),
                InlineMarkdownToken.Plain(" "),
                InlineMarkdownToken.Code("iTunes"),
                InlineMarkdownToken.Plain(" and "),
                InlineMarkdownToken.Link("docs", "https://a.b"),
            ),
            tokens,
        )
    }

    @Test
    fun `sampleVibrantAccentFromPixels extracts logo color ignoring transparency and white`() {
        val pixels = IntArray(40) { idx ->
            when {
                idx < 25 -> 0x00000000 // transparent padding
                idx < 30 -> 0xFFFFFFFF.toInt() // white text
                else -> 0xFFE50914.toInt() // vivid crimson accent
            }
        }
        val accent = sampleVibrantAccentFromPixels(pixels)
        assertNotNull(accent)
        assertTrue(accent!!.red > 0.7f && accent.green < 0.2f && accent.blue < 0.2f)

        val monochrome = IntArray(20) { 0xFFFFFFFF.toInt() }
        assertNull(sampleVibrantAccentFromPixels(monochrome))

        val yellowOnWhite = readableAccentOnWhite(Color(0xFFFFEE58))
        assertTrue(yellowOnWhite.red < 0.7f)
    }

    @Test
    fun `remainingHeroDwellMs resumes from saved progress without resetting`() {
        assertEquals(6_500L, remainingHeroDwellMs(0f, totalMs = 6_500L))
        assertEquals(3_250L, remainingHeroDwellMs(0.5f, totalMs = 6_500L))
        assertEquals(1_300L, remainingHeroDwellMs(0.8f, totalMs = 6_500L))
        assertEquals(16L, remainingHeroDwellMs(1f, totalMs = 6_500L))
    }
}
