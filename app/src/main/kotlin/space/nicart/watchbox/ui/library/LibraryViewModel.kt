package space.nicart.watchbox.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import space.nicart.watchbox.data.local.DownloadEntry
import space.nicart.watchbox.data.local.WatchBoxStore
import space.nicart.watchbox.data.local.WatchHistoryEntry
import space.nicart.watchbox.data.local.WatchlistEntry
import space.nicart.watchbox.domain.AnimeCard
import space.nicart.watchbox.domain.AnimeRepository
import space.nicart.watchbox.domain.ContinueBannerArtwork
import space.nicart.watchbox.download.DownloadController
import space.nicart.watchbox.download.DownloadProgress
import space.nicart.watchbox.download.DownloadStorage

data class LibraryUiState(
    val myList: List<WatchlistEntry> = emptyList(),
    val continueWatching: List<WatchHistoryEntry> = emptyList(),
    val topContinueArtwork: ContinueBannerArtwork? = null,
    val history: List<WatchHistoryEntry> = emptyList(),
    /**
     * Downloads, newest first, grouped by title in the UI rather than here.
     *
     * Per-episode where the other three lists are per-title, which is why the Downloads tab
     * renders rows instead of sharing the poster grid: a poster can carry one progress bar,
     * and a download needs a state, a size and a control.
     */
    val downloads: List<DownloadEntry> = emptyList(),
    /** Live byte progress, keyed by [DownloadEntry.key]. Empty for anything not running. */
    val downloadProgress: Map<String, DownloadProgress> = emptyMap(),
    /** Volumes currently mounted, so a download on a removed card can be marked. */
    val mountedVolumes: Set<String> = emptySet(),
)

@UnstableApi
class LibraryViewModel(
    private val store: WatchBoxStore,
    private val downloads: DownloadController,
    private val storage: DownloadStorage,
    private val repository: AnimeRepository? = null,
) : ViewModel() {

    private val _topContinueArtwork = MutableStateFlow<Pair<String, ContinueBannerArtwork?>?>(null)

    init {
        // Latches internally, so the repeated call from every screen that touches downloads
        // is harmless. Needed here as well as on the detail page: the Library is a legitimate
        // first stop after a restart, and without this the registry would be shown
        // unreconciled.
        downloads.start()

        if (repository != null) {
            viewModelScope.launch {
                store.history
                    .map { entries ->
                        entries
                            .filterNot { it.isFinished }
                            .filter { it.progress > 0.005f }
                            .maxByOrNull { it.updatedAt }
                    }
                    .distinctUntilChanged { a, b -> a?.key == b?.key }
                    .collect { top ->
                        if (top == null) {
                            _topContinueArtwork.value = null
                        } else {
                            val resolved = repository.continueBannerArtwork(
                                animeUrl = top.animeUrl,
                                title = top.title,
                                sourceId = top.sourceId,
                                sourceName = top.sourceName,
                            )
                            _topContinueArtwork.value = top.key to resolved
                        }
                    }
            }
        }
    }

    /** Active Library tab name, retained across navigation to Detail/Player and back. */
    private val _activeTabName = MutableStateFlow("MY_LIST")
    val activeTabName: StateFlow<String> = _activeTabName.asStateFlow()

    /** Local filter query applied across the current Library tab. */
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    /** False = most recent first; true = alphabetical A–Z. */
    private val _sortByTitle = MutableStateFlow(false)
    val sortByTitle: StateFlow<Boolean> = _sortByTitle.asStateFlow()

    /** Optional source name filter for My List. */
    private val _sourceFilter = MutableStateFlow<String?>(null)
    val sourceFilter: StateFlow<String?> = _sourceFilter.asStateFlow()

    fun selectTab(name: String) {
        _activeTabName.value = name
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun toggleSortOrder() {
        _sortByTitle.value = !_sortByTitle.value
    }

    fun selectSourceFilter(sourceName: String?) {
        _sourceFilter.value = sourceName
    }

    val uiState: StateFlow<LibraryUiState> = combine(
        store.watchlist,
        store.history,
        store.downloads,
        downloads.progress,
        _topContinueArtwork,
    ) { watchlist, history, downloadEntries, progress, bannerArt ->
        val continueList = history
            .filterNot { it.isFinished }
            .filter { it.progress > 0.005f }
            .sortedByDescending { it.updatedAt }
        val topKey = continueList.firstOrNull()?.key
        LibraryUiState(
            myList = watchlist.sortedByDescending { it.addedAt },
            continueWatching = continueList,
            topContinueArtwork = bannerArt?.takeIf { it.first == topKey }?.second,
            history = history.sortedByDescending { it.updatedAt },
            // Active first, then newest. Something still downloading is what the user came
            // to check on; a finished file is not going anywhere.
            downloads = downloadEntries.sortedWith(
                compareByDescending<DownloadEntry> { !it.isComplete }
                    .thenByDescending { it.createdAt },
            ),
            downloadProgress = progress,
            mountedVolumes = storage.volumes().map { it.id }.toSet(),
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = LibraryUiState(),
    )

    fun removeFromHistory(key: String) {
        viewModelScope.launch { store.removeHistory(key) }
    }

    fun removeFromWatchlist(key: String) {
        viewModelScope.launch {
            store.watchlist.first()
                .firstOrNull { it.key == key }
                ?.let { store.toggleWatchlist(it) }
        }
    }

    fun pauseDownload(key: String) = downloads.pause(key)

    fun resumeDownload(key: String) = downloads.resume(key)

    fun deleteDownload(key: String) = downloads.remove(key)

    fun deleteDownloads(keys: Collection<String>) = downloads.removeMany(keys)

    companion object {
        fun factory(
            store: WatchBoxStore,
            downloads: DownloadController,
            storage: DownloadStorage,
            repository: AnimeRepository? = null,
        ): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    LibraryViewModel(store, downloads, storage, repository) as T
            }
    }
}

// --------------------------------------------------------------- mappers

internal fun WatchlistEntry.toCard(): AnimeCard = AnimeCard(
    sourceId = sourceId,
    url = animeUrl,
    title = title,
    posterUrl = posterUrl,
    sourceName = sourceName,
)

internal fun WatchHistoryEntry.toCard(): AnimeCard = AnimeCard(
    sourceId = sourceId,
    url = animeUrl,
    title = title,
    posterUrl = posterUrl,
    sourceName = sourceName,
)

internal fun DownloadEntry.toCard(): AnimeCard = AnimeCard(
    sourceId = sourceId,
    url = animeUrl,
    title = title,
    posterUrl = posterUrl,
    sourceName = sourceName,
)
