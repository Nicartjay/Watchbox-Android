package space.nicart.watchbox.ui.browse

import android.graphics.drawable.Drawable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import eu.kanade.tachiyomi.animesource.AnimeCatalogueSource
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.network.interceptor.cloudflareRequest
import okhttp3.Request
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import space.nicart.watchbox.core.network.DAILY_CACHE_MILLIS
import space.nicart.watchbox.domain.AnimeCard
import space.nicart.watchbox.domain.AnimeRepository
import space.nicart.watchbox.domain.friendlyMessage
import space.nicart.watchbox.extension.ExtensionManager
import space.nicart.watchbox.extension.SourceCollection
import space.nicart.watchbox.extension.isShortReelsProvider
import space.nicart.watchbox.extension.model.Extension
import java.io.File

/** One installed, browsable source. */
data class SourceEntry(
    val id: Long,
    val name: String,
    val lang: String,
    val supportsLatest: Boolean,
    /**
     * The owning extension's icon.
     *
     * Carried on the entry because a source has no icon of its own - it belongs to
     * the extension that created it, and that association is only available while
     * walking the installed list.
     */
    val icon: Drawable? = null,
    val isShortReels: Boolean = isShortReelsProvider(name),
)

/** Keep the source/extension classification identical in Browse and the TV picker. */
fun List<Extension.Installed>.sourceEntries(
    collection: SourceCollection = SourceCollection.ALL,
): List<SourceEntry> = flatMap { extension ->
    extension.sources
        .filterIsInstance<AnimeCatalogueSource>()
        .map { source ->
            SourceEntry(
                id = source.id,
                name = source.name,
                lang = source.lang,
                supportsLatest = runCatching { source.supportsLatest }.getOrDefault(false),
                icon = extension.icon,
                isShortReels = isShortReelsProvider(source.name, extension.name),
            )
        }
}.filter { collection.includes(it.isShortReels) }
    .sortedBy { it.name.lowercase() }

/**
 * Which listing a source is being browsed by.
 *
 * SEARCH is a mode rather than a separate screen because a query and a filter set
 * are the same request to the source - `getSearchAnime` takes both - and pagination
 * has to work identically for all three.
 */
enum class BrowseMode { POPULAR, LATEST, SEARCH }

/** An explicitly submitted empty query returns to the source's normal listing. */
internal fun submittedBrowseMode(query: String): BrowseMode =
    if (query.isBlank()) BrowseMode.POPULAR else BrowseMode.SEARCH

data class BrowseUiState(
    val items: List<AnimeCard> = emptyList(),
    val mode: BrowseMode = BrowseMode.POPULAR,
    val page: Int = 1,
    val isLoading: Boolean = false,
    val isAppending: Boolean = false,
    val hasMore: Boolean = true,
    val errorMessage: String? = null,
    val query: String = "",
    /** Flattened for display; the live list stays in the ViewModel. */
    val filters: List<FilterEntry> = emptyList(),
    val filterPanelOpen: Boolean = false,
    val hasFilters: Boolean = false,
    val filtersActive: Boolean = false,
    /**
     * The source's site and its own request headers, when it has one.
     *
     * Held in state rather than resolved in the composable because it comes from
     * extension code, which must not be called during composition.
     */
    val siteRequest: Request? = null,
    /** The challenged portal may differ from this source's baseUrl. */
    val verificationRequest: Request? = null,
)

/** One poster shown in a source card's 6-poster popular preview strip. */
@Serializable
data class SourcePreviewItem(
    val title: String,
    val posterUrl: String? = null,
)

@Serializable
private data class CachedSourcePreview(
    val savedAtMs: Long,
    val items: List<SourcePreviewItem>,
)

/** Loading state of a source's 6-poster popular preview strip. */
sealed interface SourcePreviewState {
    data object Loading : SourcePreviewState
    data class Loaded(val items: List<SourcePreviewItem>) : SourcePreviewState
    data object Unavailable : SourcePreviewState
}

/** Backs the source list on the Browse tab, including cached 6-poster popular previews. */
class SourceListViewModel(
    extensions: ExtensionManager,
    private val repository: AnimeRepository? = null,
    val collection: SourceCollection = SourceCollection.ALL,
    private val previewCacheDir: File? = null,
) : ViewModel() {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    /**
     * Built by walking the installed extensions rather than [ExtensionManager.catalogueSources],
     * which flattens them and loses the source-to-extension link - and with it the
     * only place an icon can come from.
     */
    val sources: StateFlow<List<SourceEntry>> = extensions.installed
        .map { installed -> installed.sourceEntries(collection) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    private val _previews = MutableStateFlow<Map<Long, SourcePreviewState>>(emptyMap())

    /** First 6 popular posters per source id, cached daily on disk. */
    val previews: StateFlow<Map<Long, SourcePreviewState>> = _previews.asStateFlow()

    private val requestedIds = mutableSetOf<Long>()
    private val previewPermits = Semaphore(MAX_CONCURRENT_PREVIEWS)

    init {
        viewModelScope.launch {
            sources.collect { list ->
                list.forEach { source ->
                    if (requestedIds.add(source.id)) {
                        loadPreview(source.id)
                    }
                }
            }
        }
    }

    private fun loadPreview(sourceId: Long) {
        val repo = repository ?: return
        viewModelScope.launch {
            val cached = withContext(Dispatchers.IO) { readDiskPreview(sourceId) }
            if (cached != null && cached.second && cached.first.isNotEmpty()) {
                _previews.value = _previews.value + (sourceId to SourcePreviewState.Loaded(cached.first))
                return@launch
            }

            if (cached != null && cached.first.isNotEmpty()) {
                // Show yesterday's cached posters immediately while refreshing in the background.
                _previews.value = _previews.value + (sourceId to SourcePreviewState.Loaded(cached.first))
            } else {
                _previews.value = _previews.value + (sourceId to SourcePreviewState.Loading)
            }

            val fresh = previewPermits.withPermit {
                withTimeoutOrNull(PREVIEW_TIMEOUT_MS) {
                    repo.popular(sourceId, page = 1).getOrNull()
                }
            }
                ?.take(PREVIEW_POSTER_COUNT)
                ?.map { card -> SourcePreviewItem(title = card.title, posterUrl = card.displayPoster) }
                .orEmpty()

            if (fresh.isNotEmpty()) {
                _previews.value = _previews.value + (sourceId to SourcePreviewState.Loaded(fresh))
                withContext(Dispatchers.IO) { writeDiskPreview(sourceId, fresh) }
            } else if (cached == null || cached.first.isEmpty()) {
                _previews.value = _previews.value + (sourceId to SourcePreviewState.Unavailable)
            }
        }
    }

    private fun previewFile(sourceId: Long): File? =
        previewCacheDir?.let { File(it, "$sourceId.json") }

    private fun readDiskPreview(sourceId: Long): Pair<List<SourcePreviewItem>, Boolean>? {
        val file = previewFile(sourceId)?.takeIf { it.isFile } ?: return null
        return runCatching {
            val cached = json.decodeFromString<CachedSourcePreview>(file.readText())
            val fresh = System.currentTimeMillis() - cached.savedAtMs < DAILY_CACHE_MILLIS
            cached.items to fresh
        }.getOrNull()
    }

    private fun writeDiskPreview(sourceId: Long, items: List<SourcePreviewItem>) {
        val file = previewFile(sourceId) ?: return
        runCatching {
            file.parentFile?.mkdirs()
            file.writeText(
                json.encodeToString(
                    CachedSourcePreview(savedAtMs = System.currentTimeMillis(), items = items),
                ),
            )
        }
    }

    companion object {
        const val PREVIEW_POSTER_COUNT = 6
        private const val MAX_CONCURRENT_PREVIEWS = 3
        private const val PREVIEW_TIMEOUT_MS = 10_000L

        fun factory(
            extensions: ExtensionManager,
            repository: AnimeRepository? = null,
            collection: SourceCollection = SourceCollection.ALL,
            previewCacheDir: File? = null,
        ): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    SourceListViewModel(extensions, repository, collection, previewCacheDir) as T
            }
    }
}

/**
 * Paged browse for one source.
 *
 * Pages are appended rather than replaced, and [hasMore] is inferred from an
 * empty page: the ABI's `AnimesPage.hasNextPage` is unreliable across sources, so
 * running dry is the only dependable signal.
 */
class BrowseViewModel(
    private val repository: AnimeRepository,
    private val sourceId: Long,
) : ViewModel() {

    private val _uiState = MutableStateFlow(BrowseUiState())
    val uiState: StateFlow<BrowseUiState> = _uiState.asStateFlow()

    private var loadJob: Job? = null
    private var searchDebounce: Job? = null

    /**
     * The live filter list handed over by the source.
     *
     * Mutated in place by the UI - the ABI requires the very same objects to be
     * passed back to `getSearchAnime`, so this cannot be a snapshot.
     */
    private var filters: AnimeFilterList = AnimeFilterList()

    init {
        loadFilters()
        _uiState.value = _uiState.value.copy(
            siteRequest = repository.siteRequest(sourceId),
        )
        load(BrowseMode.POPULAR, reset = true)
    }

    private fun loadFilters() {
        filters = repository.filterList(sourceId)
        _uiState.value = _uiState.value.copy(
            filters = filters.flattenForDisplay(),
            hasFilters = filters.isNotEmpty(),
        )
    }

    fun setMode(mode: BrowseMode) {
        if (mode == _uiState.value.mode) return
        load(mode, reset = true)
    }

    /**
     * Debounced per-source search.
     *
     * Clearing the box returns to the popular listing rather than showing an empty
     * result, so the screen is never left blank by deleting a query.
     */
    fun onQueryChange(query: String) {
        _uiState.value = _uiState.value.copy(query = query)
        searchDebounce?.cancel()

        if (query.isBlank()) {
            load(BrowseMode.POPULAR, reset = true)
            return
        }

        searchDebounce = viewModelScope.launch {
            delay(SEARCH_DEBOUNCE_MS)
            load(BrowseMode.SEARCH, reset = true)
        }
    }

    fun submitQuery() {
        searchDebounce?.cancel()
        if (_uiState.value.query.isBlank()) return
        load(BrowseMode.SEARCH, reset = true)
    }

    /**
     * Commits an explicit search from a UI that keeps its typing draft locally.
     * The TV caller uses this; the mobile caller retains debounced onQueryChange.
     */
    fun submitQuery(query: String) {
        searchDebounce?.cancel()
        _uiState.value = _uiState.value.copy(query = query)
        load(submittedBrowseMode(query), reset = true)
    }

    fun setFilterPanelOpen(open: Boolean) {
        _uiState.value = _uiState.value.copy(filterPanelOpen = open)
    }

    /** Writes a filter value through to the source's own filter object. */
    fun onFilterChange(path: List<Int>, value: Any?) {
        filters.applyFilterChange(path, value)
        // Re-flatten so the UI observes the mutation; identity is unchanged.
        _uiState.value = _uiState.value.copy(
            filters = filters.flattenForDisplay(),
            filtersActive = filters.hasActiveFilters(repository.filterList(sourceId)),
        )
    }

    /** Applies the current filter set, which is always a search request. */
    fun applyFilters() {
        _uiState.value = _uiState.value.copy(filterPanelOpen = false)
        load(BrowseMode.SEARCH, reset = true)
    }

    fun resetFilters() {
        // A fresh list from the source is the only reliable way back to defaults;
        // the previous objects have been mutated and cannot be restored.
        loadFilters()
        _uiState.value = _uiState.value.copy(filtersActive = false)
        load(
            if (_uiState.value.query.isBlank()) BrowseMode.POPULAR else BrowseMode.SEARCH,
            reset = true,
        )
    }

    fun loadMore() {
        val state = _uiState.value
        if (state.isLoading || state.isAppending || !state.hasMore) return
        load(state.mode, reset = false)
    }

    fun retry() = load(_uiState.value.mode, reset = true)

    private fun load(mode: BrowseMode, reset: Boolean) {
        loadJob?.cancel()

        val nextPage = if (reset) 1 else _uiState.value.page + 1

        _uiState.value = _uiState.value.copy(
            mode = mode,
            isLoading = reset,
            isAppending = !reset,
            errorMessage = null,
            verificationRequest = null,
            items = if (reset) emptyList() else _uiState.value.items,
        )

        loadJob = viewModelScope.launch {
            val result = when (mode) {
                BrowseMode.POPULAR -> repository.popular(sourceId, nextPage)
                BrowseMode.LATEST -> repository.latest(sourceId, nextPage)
                BrowseMode.SEARCH -> repository.search(
                    sourceId = sourceId,
                    query = _uiState.value.query,
                    page = nextPage,
                    filters = filters,
                )
            }

            result
                .onSuccess { page ->
                    // Deduplicated on append, not just trusted. Paginated catalogues
                    // routinely repeat a title across page boundaries - the ordering
                    // shifts as the site updates - and the grid is keyed on
                    // `sourceId::url`, so a repeat is a hard crash rather than a
                    // cosmetic double-up.
                    //
                    // `hasMore` is judged on the raw page: a page that was entirely
                    // duplicates is still a page the source served, and treating it as
                    // the end of the catalogue would truncate browsing early.
                    val merged = if (reset) {
                        page.distinctBy { it.key }
                    } else {
                        (_uiState.value.items + page).distinctBy { it.key }
                    }

                    _uiState.value = _uiState.value.copy(
                        items = merged,
                        page = nextPage,
                        isLoading = false,
                        isAppending = false,
                        hasMore = page.isNotEmpty(),
                    )
                }
                .onFailure { error ->
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        isAppending = false,
                        // Keep whatever is already on screen; only report the failure.
                        errorMessage = error.friendlyMessage(),
                        verificationRequest = error.cloudflareRequest(),
                        hasMore = false,
                    )
                }
        }
    }

    companion object {
        fun factory(
            repository: AnimeRepository,
            sourceId: Long,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                BrowseViewModel(repository, sourceId) as T
        }
    }
}

/**
 * Debounce before a per-source search fires.
 *
 * Shorter than the global search's 450ms because only one source is queried here,
 * so a wasted request costs far less.
 */
/**
 * How long typing has to stop before a per-source search runs.
 *
 * Matches the cross-source search so the two feel the same, even though this one costs a
 * single request rather than one per extension. Submitting from the keyboard skips it.
 */
private const val SEARCH_DEBOUNCE_MS = 1_500L
