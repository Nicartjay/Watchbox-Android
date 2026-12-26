package space.nicart.watchbox.ui.detail

import space.nicart.watchbox.domain.EpisodeEntry
import kotlin.test.Test
import kotlin.test.assertEquals

class EpisodeListTitleTest {

    private fun episode(
        name: String,
        number: Float = 1f,
        season: Int? = 1,
        tmdbName: String? = null,
    ) = EpisodeEntry(
        url = "/ep/$number",
        name = name,
        number = number,
        season = season,
        dateUpload = 0L,
        scanlator = null,
        tmdbName = tmdbName,
    )

    @Test
    fun `strips S1E1 prefixes in episode list while leaving displayName intact for player`() {
        val ep1 = episode(name = "S1E1 - Welcome to Camp", number = 1f)
        assertEquals("S1E1 - Welcome to Camp", ep1.displayName)
        assertEquals("Welcome to Camp", ep1.episodeListTitle())

        val ep2 = episode(name = "S01 E02: The Lake", number = 2f)
        assertEquals("S01 E02: The Lake", ep2.displayName)
        assertEquals("The Lake", ep2.episodeListTitle())

        val ep3 = episode(name = "Season 1 Episode 3 · Nightfall", number = 3f)
        assertEquals("Nightfall", ep3.episodeListTitle())

        val ep4 = episode(name = "S1E4", number = 4f, tmdbName = "After Dark")
        assertEquals("S1E4", ep4.displayName)
        assertEquals("After Dark", ep4.episodeListTitle())

        val ep5 = episode(name = "S1E5", number = 5f, tmdbName = null)
        assertEquals("Episode 5", ep5.episodeListTitle())

        val ep6 = episode(name = "Pilot", number = 1f)
        assertEquals("Pilot", ep6.episodeListTitle())
    }

    @Test
    fun `extracts trailing Airs and Releases notes into a separate schedule tag`() {
        val airs = episode(name = "Episode 3 · Airs 3 Jan 2027", number = 3f)
        assertEquals(
            EpisodeListHeading(title = "Episode 3", airTag = "Airs 3 Jan 2027"),
            airs.episodeListHeading(),
        )
        assertEquals("Episode 3 · Airs 3 Jan 2027", airs.displayName)

        val prefixedAirs = episode(name = "S1E4 - The Chamber · Airs 10 Jan 2027", number = 4f)
        assertEquals(
            EpisodeListHeading(title = "The Chamber", airTag = "Airs 10 Jan 2027"),
            prefixedAirs.episodeListHeading(),
        )

        val releases = episode(name = "Movie · Releases 18 Dec 2026", number = 1f)
        assertEquals(
            EpisodeListHeading(title = "Movie", airTag = "Releases 18 Dec 2026"),
            releases.episodeListHeading(),
        )

        val aired = episode(name = "The Boy Who Lived", number = 1f)
        assertEquals(
            EpisodeListHeading(title = "The Boy Who Lived", airTag = null),
            aired.episodeListHeading(),
        )
    }
}
