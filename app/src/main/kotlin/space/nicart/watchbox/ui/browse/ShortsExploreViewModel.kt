package space.nicart.watchbox.ui.browse

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import space.nicart.watchbox.data.local.WatchBoxStore
import space.nicart.watchbox.data.local.WatchHistoryEntry
import space.nicart.watchbox.data.local.WatchlistEntry
import space.nicart.watchbox.domain.AnimeCard
import space.nicart.watchbox.domain.AnimeRepository
import space.nicart.watchbox.domain.AnimeRow
import space.nicart.watchbox.extension.ExtensionManager
import space.nicart.watchbox.extension.SourceCollection
import kotlin.random.Random

data class ShortsExploreUiState(
    val isLoading: Boolean = true,
    val isShuffling: Boolean = false,
    val hasNoSources: Boolean = false,
    val errorMessage: String? = null,
    /** Up to 12 featured shorts powering the hero spotlight and tilted drifting wall. */
    val picks: List<AnimeCard> = emptyList(),
    val rows: List<AnimeRow> = emptyList(),
    val shuffleGeneration: Int = 0,
)

data class ShortsPersonalState(
    val continueWatching: List<WatchHistoryEntry> = emptyList(),
    val myList: List<WatchlistEntry> = emptyList(),
    val savedKeys: Set<String> = emptySet(),
    val resumeEpisodeByKey: Map<String, WatchHistoryEntry> = emptyMap(),
)

/**
 * ViewModel for the WatchBox Desktop-inspired Shorts Explore view:
 * aggregates every installed Short Reels extension into a 12-item spotlight hero + drifting wall,
 * per-source poster rails, and Short Reels Continue Watching / My List shelves.
 */
class ShortsExploreViewModel(
    private val repository: AnimeRepository,
    private val extensions: ExtensionManager,
    private val store: WatchBoxStore,
    private val prefetchImages: (List<String>) -> Unit = {},
) : ViewModel() {

    private val _uiState = MutableStateFlow(ShortsExploreUiState())
    val uiState: StateFlow<ShortsExploreUiState> = _uiState.asStateFlow()

    val installedShortSources: StateFlow<List<SourceEntry>> = extensions.installed
        .map { installed -> installed.sourceEntries(SourceCollection.SHORT_REELS) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    val personal: StateFlow<ShortsPersonalState> = combine(
        store.history,
        store.watchlist,
        extensions.installed,
    ) { history, watchlist, _ ->
        val shortHistory = history
            .filter { extensions.isShortReelsSource(it.sourceId, it.sourceName) }
            .filterNot { it.isFinished }
            .filter { it.progress > 0.005f }
            .sortedByDescending { it.updatedAt }
        val shortList = watchlist
            .filter { extensions.isShortReelsSource(it.sourceId, it.sourceName) }
            .sortedByDescending { it.addedAt }
        ShortsPersonalState(
            continueWatching = shortHistory,
            myList = shortList,
            savedKeys = shortList.mapTo(HashSet()) { it.key },
            resumeEpisodeByKey = shortHistory.associateBy { it.key },
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ShortsPersonalState(),
    )

    private var loadJob: Job? = null

    init {
        viewModelScope.launch {
            extensions.installed.collect { load() }
        }
    }

    fun load() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            if (!repository.hasSources(SourceCollection.SHORT_REELS)) {
                _uiState.value = ShortsExploreUiState(
                    isLoading = false,
                    hasNoSources = true,
                )
                return@launch
            }

            _uiState.value = _uiState.value.copy(
                isLoading = _uiState.value.rows.isEmpty(),
                hasNoSources = false,
                errorMessage = null,
            )

            repository.shortsFeed()
                .onSuccess { rows ->
                    val picks = pickShortsSpotlight(rows, limit = SPOTLIGHT_COUNT)
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        hasNoSources = false,
                        errorMessage = if (rows.isEmpty()) "No shorts returned from installed sources." else null,
                        picks = picks,
                        rows = rows,
                    )
                    prefetchImages(
                        (picks + rows.flatMap { it.items.take(8) })
                            .mapNotNull { it.displayPoster }
                            .distinct(),
                    )
                }
                .onFailure { err ->
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        errorMessage = err.message ?: "Could not load shorts.",
                    )
                }
        }
    }

    /** Deals a fresh randomized set of up to 12 hero picks with Desktop's shuffle speed-boost pulse. */
    fun shufflePicks() {
        val current = _uiState.value
        if (current.isShuffling || current.rows.isEmpty()) return
        viewModelScope.launch {
            _uiState.value = current.copy(isShuffling = true)
            delay(480L)
            val currentKeys = current.picks.mapTo(HashSet()) { it.key }
            val next = pickShortsSpotlight(
                rows = current.rows,
                limit = SPOTLIGHT_COUNT,
                excludeKeys = currentKeys,
                random = Random(System.currentTimeMillis()),
            )
            _uiState.value = _uiState.value.copy(
                isShuffling = false,
                picks = next.ifEmpty { current.picks },
                shuffleGeneration = _uiState.value.shuffleGeneration + 1,
            )
            prefetchImages(next.mapNotNull { it.displayPoster })
        }
    }

    fun toggleWatchlist(card: AnimeCard) {
        viewModelScope.launch {
            store.toggleWatchlist(
                WatchlistEntry(
                    sourceId = card.sourceId,
                    animeUrl = card.url,
                    title = card.title,
                    posterUrl = card.displayPoster,
                    sourceName = card.sourceName,
                ),
            )
        }
    }

    fun removeFromHistory(key: String) {
        viewModelScope.launch { store.removeHistory(key) }
    }

    companion object {
        const val SPOTLIGHT_COUNT = 12

        fun factory(
            repository: AnimeRepository,
            extensions: ExtensionManager,
            store: WatchBoxStore,
            prefetchImages: (List<String>) -> Unit = {},
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                ShortsExploreViewModel(
                    repository = repository,
                    extensions = extensions,
                    store = store,
                    prefetchImages = prefetchImages,
                ) as T
        }
    }
}

/**
 * Round-robin spotlight picker mirroring WatchBox Desktop's `shorts.rs`:
 * draws across every responding Short Reels source so the hero & tilted wall showcase variety,
 * avoiding currently shown picks when reshuffling when enough titles exist.
 */
internal fun pickShortsSpotlight(
    rows: List<AnimeRow>,
    limit: Int = ShortsExploreViewModel.SPOTLIGHT_COUNT,
    excludeKeys: Set<String> = emptySet(),
    random: Random? = null,
): List<AnimeCard> {
    if (rows.isEmpty() || limit <= 0) return emptyList()
    val queues = rows.map { row ->
        val fresh = row.items.filter { it.key !in excludeKeys }
        val pool = if (fresh.isNotEmpty()) fresh else row.items
        val ordered = if (random != null) pool.shuffled(random) else pool
        ArrayDeque(ordered)
    }
    val picked = ArrayList<AnimeCard>(limit)
    val seen = HashSet<String>()
    var progressed = true
    while (picked.size < limit && progressed) {
        progressed = false
        for (q in queues) {
            while (q.isNotEmpty()) {
                val candidate = q.removeFirst()
                if (seen.add(candidate.key)) {
                    picked.add(candidate)
                    progressed = true
                    break
                }
            }
            if (picked.size >= limit) break
        }
    }
    // If exclusion left fewer than `limit` picks, top up from the full pool.
    if (picked.size < limit && excludeKeys.isNotEmpty()) {
        val all = rows.flatMap { it.items }
        val pool = if (random != null) all.shuffled(random) else all
        for (card in pool) {
            if (seen.add(card.key)) {
                picked.add(card)
                if (picked.size >= limit) break
            }
        }
    }
    return picked
}
