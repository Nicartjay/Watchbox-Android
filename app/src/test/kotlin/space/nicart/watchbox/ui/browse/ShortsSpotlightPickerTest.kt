package space.nicart.watchbox.ui.browse

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import space.nicart.watchbox.domain.AnimeCard
import space.nicart.watchbox.domain.AnimeRow
import kotlin.random.Random

class ShortsSpotlightPickerTest {

    private fun card(sourceId: Long, slug: String, sourceName: String = "Src$sourceId") = AnimeCard(
        sourceId = sourceId,
        url = "/drama/$slug",
        title = "Title $slug",
        posterUrl = "https://cdn.example/$slug.jpg",
        sourceName = sourceName,
    )

    @Test
    fun `round-robin picker draws evenly across installed short drama sources`() {
        val rows = listOf(
            AnimeRow(1L, "DramaBox", "DramaBox", (1..6).map { card(1L, "a$it", "DramaBox") }),
            AnimeRow(2L, "ReelShort", "ReelShort", (1..6).map { card(2L, "b$it", "ReelShort") }),
            AnimeRow(3L, "ShortMax", "ShortMax", (1..6).map { card(3L, "c$it", "ShortMax") }),
        )
        val picks = pickShortsSpotlight(rows, limit = 12)
        assertEquals(12, picks.size)
        assertEquals(listOf(1L, 2L, 3L), picks.take(3).map { it.sourceId })
        assertEquals(4, picks.count { it.sourceId == 1L })
        assertEquals(4, picks.count { it.sourceId == 2L })
        assertEquals(4, picks.count { it.sourceId == 3L })
    }

    @Test
    fun `shuffle avoids previously displayed picks when fresh titles exist`() {
        val rows = listOf(
            AnimeRow(1L, "DramaBox", "DramaBox", (1..10).map { card(1L, "a$it", "DramaBox") }),
            AnimeRow(2L, "ReelShort", "ReelShort", (1..10).map { card(2L, "b$it", "ReelShort") }),
        )
        val initial = pickShortsSpotlight(rows, limit = 6)
        val exclude = initial.map { it.key }.toSet()
        val reshuffled = pickShortsSpotlight(rows, limit = 6, excludeKeys = exclude, random = Random(42))

        assertEquals(6, reshuffled.size)
        assertTrue(reshuffled.none { it.key in exclude })
    }

    @Test
    fun `tops up gracefully when total pool is smaller than spotlight limit`() {
        val rows = listOf(
            AnimeRow(1L, "DramaBox", "DramaBox", listOf(card(1L, "only1"), card(1L, "only2"))),
        )
        val picks = pickShortsSpotlight(rows, limit = 12, excludeKeys = setOf(rows[0].items[0].key))
        assertEquals(2, picks.size)
        assertEquals(2, picks.map { it.key }.distinct().size)
    }
}
