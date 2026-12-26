package space.nicart.watchbox.ui.search

import android.graphics.drawable.Drawable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import eu.kanade.tachiyomi.animesource.AnimeCatalogueSource
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import space.nicart.watchbox.data.local.WatchBoxStore
import space.nicart.watchbox.domain.AnimeRepository
import space.nicart.watchbox.domain.AnimeRow
import space.nicart.watchbox.domain.TmdbSearchBundle
import space.nicart.watchbox.domain.friendlyMessage
import space.nicart.watchbox.extension.ExtensionManager
import space.nicart.watchbox.extension.RentaroSourceRef
import space.nicart.watchbox.extension.SourceCollection
import space.nicart.watchbox.extension.findRentaroSource
import space.nicart.watchbox.extension.model.Extension

enum class TmdbSearchFilter {
    ALL,
    MOVIES,
    TV,
    PEOPLE,
}

data class SearchUiState(
    val query: String = "",
    /** Results grouped per source; relevance is not comparable across sources. */
    val results: List<AnimeRow> = emptyList(),
    /** Combined Movies, TV Shows, and People when [tmdbExclusiveMode] is active. */
    val tmdbResults: TmdbSearchBundle = TmdbSearchBundle(),
    val tmdbFilter: TmdbSearchFilter = TmdbSearchFilter.ALL,
    /**
     * True when TMDB Exclusive mode is enabled, Rentaro is installed, and Movie/TV search
     * is active: hides extension chrome and searches TMDB (Movies, TV, People) directly.
     */
    val tmdbExclusiveMode: Boolean = false,
    /** Rentaro source id used to open Detail / Person credit pages in TMDB-exclusive mode. */
    val rentaroSourceId: Long = 0L,
    val recentSearches: List<String> = emptyList(),
    val isLoading: Boolean = false,
    val hasSearched: Boolean = false,
    val hasNoSources: Boolean = false,
    val errorMessage: String? = null,
    /** Active collection being searched (Movie/TV vs Shorts). */
    val activeCollection: SourceCollection = SourceCollection.STANDARD,
    /** Whether at least one Movie/TV source is installed. */
    val hasStandardSources: Boolean = false,
    /** Whether at least one Shorts/Reels source is installed. */
    val hasShortReelsSources: Boolean = false,
    /** Installed sources in [activeCollection], for the scope picker. */
    val sources: List<SearchSource> = emptyList(),
    /** Null means search every source in [activeCollection]. */
    val selectedSourceId: Long? = null,
) {
    val hasAnyResults: Boolean
        get() = if (tmdbExclusiveMode) !tmdbResults.isEmpty else results.isNotEmpty()
}

/** One source the search can be narrowed to. */
data class SearchSource(
    val id: Long,
    val name: String,
    val icon: Drawable? = null,
)

/**
 * The source a search should actually query directly.
 *
 * A single installed source is not a multi-source search just because the "All" scope is
 * represented by null. Treating it as one sent the phone through [AnimeRepository.searchAll],
 * while TV explicitly selected the source and used [AnimeRepository.search]. Besides doing
 * unnecessary fan-out bookkeeping, the all-source path has a per-source timeout intended to
 * protect a group from one slow extension. With only one source that timeout merely
 * turned a slow response into an empty result, which is why the same extension worked on TV but
 * appeared not to search on a phone.
 */
internal fun SearchUiState.effectiveSourceId(): Long? =
    selectedSourceId ?: sources.singleOrNull()?.id

class SearchViewModel(
    private val repository: AnimeRepository,
    private val store: WatchBoxStore,
    private val extensions: ExtensionManager,
    private val collection: SourceCollection = SourceCollection.ALL,
    private val initialQuery: String = "",
) : ViewModel() {

    private val allowCollectionSwitch = collection == SourceCollection.ALL
    private var userChoseCollection = false
    private var initialQueryConsumed = false

    private val _activeCollection = MutableStateFlow(
        if (allowCollectionSwitch) SourceCollection.STANDARD else collection,
    )

    private val _uiState = MutableStateFlow(
        SearchUiState(activeCollection = _activeCollection.value),
    )
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    private var searchJob: Job? = null
    private var currentRentaro: RentaroSourceRef? = null
    private var currentTmdbExclusiveSetting: Boolean = false

    init {
        viewModelScope.launch {
            store.recentSearches.collect { terms ->
                _uiState.value = _uiState.value.copy(recentSearches = terms)
            }
        }
        _uiState.value = _uiState.value.copy(
            hasNoSources = !repository.hasSources(_activeCollection.value),
        )

        // Rebuilt when extensions, active collection, or TMDB-exclusive setting change so
        // switching Movie/TV <-> Shorts or toggling TMDB Exclusive updates immediately.
        viewModelScope.launch {
            combine(extensions.installed, _activeCollection, store.settings) { installed, target, settings ->
                Triple(installed, target, settings.tmdbExclusiveHome)
            }.collect { (installed, target, tmdbExclusiveEnabled) ->
                val rentaro = findRentaroSource(installed)
                currentRentaro = rentaro
                currentTmdbExclusiveSetting = tmdbExclusiveEnabled

                val standardSources = buildSourcesFor(installed, SourceCollection.STANDARD)
                val shortReelsSources = buildSourcesFor(installed, SourceCollection.SHORT_REELS)

                if (allowCollectionSwitch &&
                    !userChoseCollection &&
                    target == SourceCollection.STANDARD &&
                    standardSources.isEmpty() &&
                    shortReelsSources.isNotEmpty()
                ) {
                    _activeCollection.value = SourceCollection.SHORT_REELS
                    return@collect
                }

                val isTmdbExclusive = tmdbExclusiveEnabled &&
                    rentaro != null &&
                    target == SourceCollection.STANDARD

                val sources = when {
                    isTmdbExclusive -> emptyList()
                    target == SourceCollection.STANDARD -> standardSources
                    target == SourceCollection.SHORT_REELS -> shortReelsSources
                    else -> buildSourcesFor(installed, SourceCollection.ALL)
                }

                val previousExclusive = _uiState.value.tmdbExclusiveMode
                _uiState.value = _uiState.value.copy(
                    activeCollection = target,
                    tmdbExclusiveMode = isTmdbExclusive,
                    rentaroSourceId = rentaro?.sourceId ?: 0L,
                    hasStandardSources = standardSources.isNotEmpty(),
                    hasShortReelsSources = shortReelsSources.isNotEmpty(),
                    sources = sources,
                    hasNoSources = if (isTmdbExclusive) false else sources.isEmpty(),
                    // Drop a selection whose source has been uninstalled or belongs to the
                    // other collection, so the screen cannot be stuck searching it.
                    selectedSourceId = if (isTmdbExclusive) {
                        null
                    } else {
                        _uiState.value.selectedSourceId
                            ?.takeIf { id -> sources.any { it.id == id } }
                    },
                )

                if (!initialQueryConsumed && initialQuery.isNotBlank()) {
                    initialQueryConsumed = true
                    submitTerm(initialQuery)
                } else if (previousExclusive != isTmdbExclusive && _uiState.value.query.isNotBlank()) {
                    searchJob?.cancel()
                    searchJob = viewModelScope.launch { runSearch(_uiState.value.query) }
                }
            }
        }
    }

    private fun buildSourcesFor(
        installed: List<Extension.Installed>,
        target: SourceCollection,
    ): List<SearchSource> {
        val iconsBySourceId = buildMap {
            installed.forEach { ext ->
                ext.sources.filterIsInstance<AnimeCatalogueSource>().forEach { src ->
                    put(src.id, ext.icon)
                }
            }
        }
        return extensions.catalogueSources(target)
            .map { source ->
                SearchSource(
                    id = source.id,
                    name = source.name,
                    icon = iconsBySourceId[source.id],
                )
            }
    }

    /**
     * Switches between Movie/TV ([SourceCollection.STANDARD]) and Shorts
     * ([SourceCollection.SHORT_REELS]) search collections.
     */
    fun onSelectCollection(target: SourceCollection) {
        if (!allowCollectionSwitch || target == SourceCollection.ALL) return
        if (target == _activeCollection.value) return

        userChoseCollection = true
        searchJob?.cancel()
        _activeCollection.value = target

        val isTmdbExclusive = currentTmdbExclusiveSetting &&
            currentRentaro != null &&
            target == SourceCollection.STANDARD
        val newSources = if (isTmdbExclusive) {
            emptyList()
        } else {
            buildSourcesFor(extensions.installed.value, target)
        }
        _uiState.value = _uiState.value.copy(
            activeCollection = target,
            tmdbExclusiveMode = isTmdbExclusive,
            sources = newSources,
            selectedSourceId = null,
            hasNoSources = if (isTmdbExclusive) false else newSources.isEmpty(),
            results = emptyList(),
            tmdbResults = TmdbSearchBundle(),
            tmdbFilter = TmdbSearchFilter.ALL,
            hasSearched = false,
            isLoading = false,
            errorMessage = null,
        )

        val query = _uiState.value.query
        if (query.isNotBlank() && (isTmdbExclusive || newSources.isNotEmpty())) {
            searchJob = viewModelScope.launch { runSearch(query) }
        }
    }

    fun onSelectTmdbFilter(filter: TmdbSearchFilter) {
        if (filter == _uiState.value.tmdbFilter) return
        _uiState.value = _uiState.value.copy(tmdbFilter = filter)
    }

    /**
     * Narrows the search to one source, or widens it to all when null.
     *
     * Re-runs immediately with the existing query rather than waiting for another
     * keystroke, since changing scope is itself the request.
     */
    fun onSelectSource(sourceId: Long?) {
        val activeCollection = _uiState.value.activeCollection
        if (sourceId != null &&
            !activeCollection.includes(extensions.isShortReelsSource(sourceId))
        ) return
        if (sourceId == _uiState.value.selectedSourceId) return
        _uiState.value = _uiState.value.copy(selectedSourceId = sourceId)

        val query = _uiState.value.query
        if (query.isBlank()) return

        searchJob?.cancel()
        searchJob = viewModelScope.launch { runSearch(query) }
    }

    /**
     * Debounced live search.
     *
     * The delay is longer than a typical single-API search because every
     * keystroke fans out to every installed source, and each one is a separate
     * scrape.
     */
    fun onQueryChange(query: String) {
        _uiState.value = _uiState.value.copy(query = query)
        searchJob?.cancel()

        if (query.isBlank()) {
            _uiState.value = _uiState.value.copy(
                results = emptyList(),
                tmdbResults = TmdbSearchBundle(),
                tmdbFilter = TmdbSearchFilter.ALL,
                isLoading = false,
                hasSearched = false,
                errorMessage = null,
            )
            return
        }

        val debounceMs = if (_uiState.value.tmdbExclusiveMode) {
            TMDB_SEARCH_DEBOUNCE_MS
        } else {
            SEARCH_DEBOUNCE_MS
        }
        searchJob = viewModelScope.launch {
            delay(debounceMs)
            runSearch(query)
        }
    }

    fun submit() {
        val query = _uiState.value.query
        if (query.isBlank()) return

        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            store.addRecentSearch(query)
            runSearch(query)
        }
    }

    private suspend fun runSearch(query: String) {
        val activeCollection = _uiState.value.activeCollection
        val isTmdbExclusive = _uiState.value.tmdbExclusiveMode
        val rentaro = currentRentaro

        if (isTmdbExclusive && rentaro != null) {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            val bundle = repository.tmdbSearch(
                query = query,
                rentaroSourceId = rentaro.sourceId,
                rentaroSourceName = rentaro.sourceName,
            )
            val current = _uiState.value
            if (current.query != query ||
                current.activeCollection != activeCollection ||
                !current.tmdbExclusiveMode
            ) return

            val nextFilter = resolveTmdbSearchFilter(current.tmdbFilter, bundle)
            _uiState.value = _uiState.value.copy(
                results = emptyList(),
                tmdbResults = bundle,
                tmdbFilter = nextFilter,
                isLoading = false,
                hasSearched = true,
                errorMessage = null,
            )
            return
        }

        val sourceId = _uiState.value.effectiveSourceId()
        _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)

        var errorMessage: String? = null
        val rows = if (sourceId == null) {
            repository.searchAll(query, activeCollection)
        } else {
            // Wrapped in the same row shape so the results list renders
            // identically whether one source or all were queried.
            repository.search(sourceId, query).fold(
                onSuccess = { items ->
                    if (items.isEmpty()) return@fold emptyList()
                    val name = _uiState.value.sources
                        .firstOrNull { it.id == sourceId }?.name ?: ""
                    listOf(
                        AnimeRow(
                            sourceId = sourceId,
                            sourceName = name,
                            title = name,
                            items = items,
                        ),
                    )
                },
                onFailure = { error ->
                    errorMessage = error.friendlyMessage()
                    emptyList()
                },
            )
        }

        // Extension calls are blocking and some compatibility wrappers catch cancellation.
        // A result can therefore arrive after the query, source, or collection changed. Never
        // let that stale response replace the newer request's screen.
        val current = _uiState.value
        if (
            current.query != query ||
            current.activeCollection != activeCollection ||
            current.effectiveSourceId() != sourceId
        ) return

        _uiState.value = _uiState.value.copy(
            results = rows,
            isLoading = false,
            hasSearched = true,
            errorMessage = errorMessage,
        )
    }

    fun retry() {
        val query = _uiState.value.query
        if (query.isBlank()) return

        searchJob?.cancel()
        searchJob = viewModelScope.launch { runSearch(query) }
    }

    fun submitTerm(term: String) {
        val clean = term.trim()
        if (clean.isEmpty()) return
        _uiState.value = _uiState.value.copy(query = clean)
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            store.addRecentSearch(clean)
            runSearch(clean)
        }
    }

    fun removeRecent(term: String) {
        viewModelScope.launch { store.removeRecentSearch(term) }
    }

    fun clearRecent() {
        viewModelScope.launch { store.clearRecentSearches() }
    }

    companion object {
        fun factory(
            repository: AnimeRepository,
            store: WatchBoxStore,
            extensions: ExtensionManager,
            collection: SourceCollection = SourceCollection.ALL,
            initialQuery: String = "",
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                SearchViewModel(repository, store, extensions, collection, initialQuery) as T
        }
    }
}

/**
 * How long typing has to stop before a search runs.
 *
 * Long, and deliberately so: this fans out to every installed source at once, so each
 * keystroke that slips through is one request per extension. At the previous 450ms a
 * normal typing speed fired several rounds of that before the query was finished, and the
 * earlier rounds were all thrown away.
 *
 * Submitting from the keyboard bypasses this entirely, so anyone who wants results sooner
 * is one key away from them.
 */
private const val SEARCH_DEBOUNCE_MS = 1_500L
private const val TMDB_SEARCH_DEBOUNCE_MS = 400L

/** Keeps the user's selected TMDB filter if it has hits; otherwise falls back to [TmdbSearchFilter.ALL]. */
internal fun resolveTmdbSearchFilter(
    selected: TmdbSearchFilter,
    bundle: TmdbSearchBundle,
): TmdbSearchFilter = when (selected) {
    TmdbSearchFilter.ALL -> TmdbSearchFilter.ALL
    TmdbSearchFilter.MOVIES -> if (bundle.movies.isNotEmpty()) selected else TmdbSearchFilter.ALL
    TmdbSearchFilter.TV -> if (bundle.tv.isNotEmpty()) selected else TmdbSearchFilter.ALL
    TmdbSearchFilter.PEOPLE -> if (bundle.people.isNotEmpty()) selected else TmdbSearchFilter.ALL
}
