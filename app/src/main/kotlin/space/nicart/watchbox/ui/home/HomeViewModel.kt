package space.nicart.watchbox.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import space.nicart.watchbox.data.local.WatchBoxStore
import space.nicart.watchbox.data.local.WatchHistoryEntry
import space.nicart.watchbox.data.local.WatchlistEntry
import space.nicart.watchbox.domain.AnimeRepository
import space.nicart.watchbox.domain.friendlyMessage
import space.nicart.watchbox.domain.HomeFeed
import space.nicart.watchbox.extension.ExtensionManager
import space.nicart.watchbox.extension.SourceCollection
import space.nicart.watchbox.ui.browse.SourceEntry
import space.nicart.watchbox.ui.browse.sourceEntries
import space.nicart.watchbox.ui.startup.StartupLoadState

data class HomeUiState(
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val feed: HomeFeed? = null,
    val errorMessage: String? = null,
    /** True when nothing is installed yet, which needs an onboarding prompt. */
    val hasNoSources: Boolean = false,
    /**
     * True when not even a repository is configured.
     *
     * Distinct from [hasNoSources]: with no repository the extension list is empty, so
     * sending the user there is a dead end. They need to add a repository first.
     */
    val hasNoRepos: Boolean = false,
    /** Installed short-form providers live in their own tab on tablets/TV. */
    val hasOnlyShortReels: Boolean = false,
)

/** Continue Watching + My List, derived from persisted state. */
data class HomePersonalState(
    val continueWatching: List<WatchHistoryEntry> = emptyList(),
    val myList: List<WatchlistEntry> = emptyList(),
)

class HomeViewModel(
    private val repository: AnimeRepository,
    private val extensions: ExtensionManager,
    private val store: WatchBoxStore,
    private val collection: SourceCollection = SourceCollection.ALL,
    private val preloadImagesWithProgress: suspend (List<String>, (Int, Int) -> Unit) -> Unit = { _, onProgress ->
        onProgress(0, 0)
    },
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private val _startupState = MutableStateFlow(StartupLoadState())
    val startupState: StateFlow<StartupLoadState> = _startupState.asStateFlow()

    private var startupPreloadDone: Boolean = false

    /** Optional source filter chip selection on Home; null shows every source row. */
    private val _selectedSourceId = MutableStateFlow<Long?>(null)
    val selectedSourceId: StateFlow<Long?> = _selectedSourceId.asStateFlow()

    /** Installed sources in this Home collection, used for row icons and quick filters. */
    val installedSources: StateFlow<List<SourceEntry>> = extensions.installed
        .map { installed -> installed.sourceEntries(collection) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    fun selectSourceFilter(sourceId: Long?) {
        _selectedSourceId.value = if (_selectedSourceId.value == sourceId) null else sourceId
    }

    /** Available immediately, even when a provider's home feed is slow or unavailable. */
    val shortReelsSources: StateFlow<List<SourceEntry>> = extensions.installed
        .map { installed ->
            if (collection == SourceCollection.ALL) {
                installed.sourceEntries(SourceCollection.SHORT_REELS)
            } else {
                emptyList()
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    /**
     * Finished titles are dropped from Continue Watching — a completed episode
     * sitting at 100% is noise, not a resume candidate.
     */
    val personal: StateFlow<HomePersonalState> = combine(
        store.history,
        store.watchlist,
        extensions.installed,
    ) { history, watchlist, _ ->
        HomePersonalState(
            continueWatching = history
                .filter { entry ->
                    collection.includes(extensions.isShortReelsSource(entry.sourceId, entry.sourceName))
                }
                .filterNot { it.isFinished }
                .filter { it.progress > 0.005f }
                .sortedByDescending { it.updatedAt },
            myList = watchlist
                .filter { entry ->
                    collection.includes(extensions.isShortReelsSource(entry.sourceId, entry.sourceName))
                }
                .sortedByDescending { it.addedAt },
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomePersonalState(),
    )

    init {
        // The feed depends on which extensions are loaded, so rebuild whenever
        // that set changes rather than only on first composition.
        viewModelScope.launch {
            extensions.installed.collect { load() }
        }

        // Repositories are watched separately, because adding one changes neither the
        // installed set nor the feed - only which dead end the empty state should describe.
        //
        // Without this the screen kept saying "add a repository" after one had been added:
        // `hasRepos` was read once inside load(), and nothing re-ran it, so the prompt still
        // pointed at Settings instead of the extension list.
        viewModelScope.launch {
            store.settings
                .map { it.repos.isNotEmpty() }
                .distinctUntilChanged()
                .collect { hasRepos ->
                    _uiState.value = _uiState.value.copy(hasNoRepos = !hasRepos)
                }
        }

        // The artwork language rebuilds the feed, not just the artwork client's cache.
        //
        // Clearing that cache is necessary but not sufficient: the cards already in state
        // hold the poster and logo URLs resolved under the previous language, and nothing
        // re-resolves them. So the setting appeared to do nothing until the feed happened to
        // reload for some other reason.
        //
        // `drop(1)` skips the value present at startup, which the initial load already used.
        viewModelScope.launch {
            store.settings
                .map { it.artworkLanguage }
                .distinctUntilChanged()
                .drop(1)
                .collect { load(refresh = true) }
        }
    }

    fun load(refresh: Boolean = false) {
        viewModelScope.launch {
            val hasRepos = store.currentSettings().repos.isNotEmpty()

            if (!repository.hasSources(collection)) {
                val onlyShortReels = collection == SourceCollection.STANDARD &&
                    repository.hasSources(SourceCollection.SHORT_REELS)
                _uiState.value = HomeUiState(
                    isLoading = false,
                    hasNoSources = !onlyShortReels,
                    hasNoRepos = !hasRepos,
                    hasOnlyShortReels = onlyShortReels,
                    feed = null,
                )
                finishStartupWithoutImages()
                return@launch
            }

            _uiState.value = _uiState.value.copy(
                isLoading = !refresh && _uiState.value.feed == null,
                isRefreshing = refresh,
                errorMessage = null,
                hasNoSources = false,
                hasNoRepos = !hasRepos,
                hasOnlyShortReels = false,
            )

            repository.homeFeed(collection)
                .onSuccess { feed ->
                    _uiState.value = HomeUiState(
                        isLoading = false,
                        isRefreshing = false,
                        feed = feed,
                        hasNoRepos = !hasRepos,
                    )
                    runStartupImagePreloadIfNeeded(feed)
                }
                .onFailure { error ->
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        isRefreshing = false,
                        errorMessage = error.friendlyMessage(),
                    )
                    finishStartupWithoutImages()
                }
        }
    }

    private suspend fun runStartupImagePreloadIfNeeded(feed: HomeFeed) {
        if (startupPreloadDone) return
        val urls = buildList {
            feed.hero.forEach { card ->
                card.portraitHeroImage?.let(::add)
                card.fullBleedImage?.let(::add)
                card.logoUrl?.let(::add)
            }
            feed.featured.take(6).forEach { card ->
                (card.backdropUrl ?: card.displayPoster)?.let(::add)
            }
            feed.rows.forEach { row ->
                row.items.take(6).forEach { card ->
                    card.displayPoster?.let(::add)
                }
            }
        }.filter { it.isNotBlank() }.distinct()

        if (urls.isEmpty()) {
            finishStartupWithoutImages()
            return
        }

        _startupState.value = StartupLoadState(
            dataReady = true,
            loadedImages = 0,
            totalImages = urls.size,
            allImagesLoaded = false,
        )
        preloadImagesWithProgress(urls) { loaded, total ->
            _startupState.value = StartupLoadState(
                dataReady = true,
                loadedImages = loaded,
                totalImages = total,
                allImagesLoaded = false,
            )
        }
        startupPreloadDone = true
        _startupState.value = StartupLoadState(
            dataReady = true,
            loadedImages = urls.size,
            totalImages = urls.size,
            allImagesLoaded = true,
        )
    }

    private fun finishStartupWithoutImages() {
        if (startupPreloadDone) return
        startupPreloadDone = true
        _startupState.value = StartupLoadState(
            dataReady = true,
            loadedImages = 0,
            totalImages = 0,
            allImagesLoaded = true,
        )
    }

    fun removeFromHistory(key: String) {
        viewModelScope.launch { store.removeHistory(key) }
    }

    fun removeFromWatchlist(entry: WatchlistEntry) {
        viewModelScope.launch { store.toggleWatchlist(entry) }
    }

    companion object {
        fun factory(
            repository: AnimeRepository,
            extensions: ExtensionManager,
            store: WatchBoxStore,
            collection: SourceCollection = SourceCollection.ALL,
            preloadImagesWithProgress: suspend (List<String>, (Int, Int) -> Unit) -> Unit = { _, onProgress ->
                onProgress(0, 0)
            },
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                HomeViewModel(
                    repository = repository,
                    extensions = extensions,
                    store = store,
                    collection = collection,
                    preloadImagesWithProgress = preloadImagesWithProgress,
                ) as T
        }
    }
}
