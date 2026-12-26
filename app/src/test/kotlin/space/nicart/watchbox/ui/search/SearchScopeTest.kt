package space.nicart.watchbox.ui.search

import space.nicart.watchbox.extension.SourceCollection
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SearchScopeTest {

    @Test
    fun `default active collection is Movie and TV and switches cleanly to Shorts`() {
        val defaultState = SearchUiState()
        assertEquals(SourceCollection.STANDARD, defaultState.activeCollection)

        val shortsState = defaultState.copy(
            activeCollection = SourceCollection.SHORT_REELS,
            sources = listOf(SearchSource(id = 77L, name = "Shorts Source")),
            selectedSourceId = null,
        )
        assertEquals(SourceCollection.SHORT_REELS, shortsState.activeCollection)
        assertEquals(77L, shortsState.effectiveSourceId())
    }

    @Test
    fun `a sole installed source is queried directly`() {
        val state = SearchUiState(
            sources = listOf(SearchSource(id = 42L, name = "Regular")),
        )

        assertEquals(42L, state.effectiveSourceId())
    }

    @Test
    fun `multiple sources keep the all-source search when none is selected`() {
        val state = SearchUiState(
            sources = listOf(
                SearchSource(id = 1L, name = "One"),
                SearchSource(id = 2L, name = "Two"),
            ),
        )

        assertNull(state.effectiveSourceId())
    }

    @Test
    fun `an explicit source selection wins`() {
        val state = SearchUiState(
            sources = listOf(
                SearchSource(id = 1L, name = "One"),
                SearchSource(id = 2L, name = "Two"),
            ),
            selectedSourceId = 2L,
        )

        assertEquals(2L, state.effectiveSourceId())
    }
}
