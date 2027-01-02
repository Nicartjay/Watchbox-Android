package space.nicart.watchbox.ui.browse

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import space.nicart.watchbox.data.local.WatchBoxStore
import space.nicart.watchbox.data.remote.DesktopScheduleDay
import space.nicart.watchbox.data.remote.DesktopScheduleSlot
import space.nicart.watchbox.data.remote.MdbListMeta
import space.nicart.watchbox.data.remote.TmdbAnimeBrowseTab
import space.nicart.watchbox.data.remote.TmdbBrowseMode
import space.nicart.watchbox.data.remote.TmdbDiscoverFilters
import space.nicart.watchbox.domain.AnimeCard
import space.nicart.watchbox.domain.AnimeRepository
import space.nicart.watchbox.extension.SourceCollection

data class TmdbExploreUiState(
    /** Top-right sliding switch: Movie/TV (Desktop Browse) vs Shorts (Short Reels extensions). */
    val collection: SourceCollection = SourceCollection.STANDARD,
    val mode: TmdbBrowseMode = TmdbBrowseMode.POPULAR,
    val animeTab: TmdbAnimeBrowseTab = TmdbAnimeBrowseTab.Season(0),
    val draftFilters: TmdbDiscoverFilters = TmdbDiscoverFilters(),
    val appliedFilters: TmdbDiscoverFilters = TmdbDiscoverFilters(),
    val items: List<AnimeCard> = emptyList(),
    val page: Int = 0,
    val isLoading: Boolean = true,
    val isLoadingMore: Boolean = false,
    val hasMore: Boolean = true,
    val errorMessage: String? = null,
    // Anime Schedule view state (Simkl + Jikan fallback)
    val scheduleDays: List<DesktopScheduleDay> = emptyList(),
    val selectedScheduleDateIso: String? = null,
    val scheduleEntries: List<Pair<DesktopScheduleSlot, AnimeCard>> = emptyList(),
    val scheduleLoading: Boolean = false,
    // MDBList Lists view state (`Mode::Lists`)
    val mdblistApiKey: String = "",
    val mdbLists: List<MdbListMeta> = emptyList(),
    val mdbListsLoading: Boolean = false,
    val mdbListsError: String? = null,
    val mdbRowItems: Map<Long, List<AnimeCard>> = emptyMap(),
    val mdbRowLoading: Set<Long> = emptySet(),
    val mdbRowErrors: Map<Long, String> = emptyMap(),
    val openMdbList: MdbListMeta? = null,
    val openMdbListItems: List<AnimeCard> = emptyList(),
    val openMdbListLoading: Boolean = false,
    val openMdbListError: String? = null,
) {
    val activeFilterCount: Int get() = appliedFilters.activeCount()
    val hasUnappliedChanges: Boolean get() = draftFilters != appliedFilters
    val isScheduleView: Boolean
        get() = mode == TmdbBrowseMode.ANIME && animeTab == TmdbAnimeBrowseTab.Schedule
}

class TmdbExploreViewModel(
    private val repository: AnimeRepository,
    private val store: WatchBoxStore,
    private val prefetchImages: (List<String>) -> Unit = {},
    private val rentaroSourceId: Long,
    private val rentaroSourceName: String,
) : ViewModel() {

    private val _uiState = MutableStateFlow(TmdbExploreUiState())
    val uiState: StateFlow<TmdbExploreUiState> = _uiState.asStateFlow()

    private var fetchJob: Job? = null
    private var mdbListsJob: Job? = null
    private var openMdbListJob: Job? = null
    private val mdbRowJobs = HashMap<Long, Job>()

    /**
     * Exact card key opened in Detail, kept outside [uiState] so recording it on click
     * does not trigger a recomposition/focus-restore before navigation leaves Explore.
     * Read once on re-entry when returning from Detail via Back.
     */
    @Volatile
    var lastOpenedCardKey: String? = null
        private set

    init {
        viewModelScope.launch {
            store.settings
                .map { it.mdblistApiKey.trim() }
                .distinctUntilChanged()
                .collect { key ->
                    val prev = _uiState.value.mdblistApiKey
                    _uiState.value = _uiState.value.copy(mdblistApiKey = key)
                    if (key != prev) {
                        clearMdbListCacheState()
                        if (_uiState.value.mode == TmdbBrowseMode.LISTS && key.isNotEmpty()) {
                            loadMdbLists(force = true)
                        }
                    }
                }
        }
        loadActiveView()
    }

    fun rememberOpenedCard(cardKey: String) {
        lastOpenedCardKey = cardKey
    }

    fun clearOpenedCard() {
        lastOpenedCardKey = null
    }

    fun selectCollection(collection: SourceCollection) {
        val target = if (collection == SourceCollection.SHORT_REELS) {
            SourceCollection.SHORT_REELS
        } else {
            SourceCollection.STANDARD
        }
        if (_uiState.value.collection == target) return
        _uiState.value = _uiState.value.copy(collection = target)
    }

    fun selectMode(mode: TmdbBrowseMode) {
        if (_uiState.value.mode == mode) return
        lastOpenedCardKey = null
        _uiState.value = _uiState.value.copy(mode = mode)
        loadActiveView()
    }

    fun selectAnimeTab(tab: TmdbAnimeBrowseTab) {
        if (_uiState.value.animeTab == tab) return
        lastOpenedCardKey = null
        _uiState.value = _uiState.value.copy(animeTab = tab)
        if (_uiState.value.mode == TmdbBrowseMode.ANIME) {
            loadActiveView()
        }
    }

    fun selectScheduleDay(dateIso: String) {
        val current = _uiState.value
        if (current.selectedScheduleDateIso == dateIso) return
        val day = current.scheduleDays.firstOrNull { it.dateIso == dateIso } ?: return
        resolveScheduleDay(day)
    }

    fun updateDraftFilters(transform: (TmdbDiscoverFilters) -> TmdbDiscoverFilters) {
        _uiState.value = _uiState.value.copy(
            draftFilters = transform(_uiState.value.draftFilters),
        )
    }

    fun applyFilters() {
        val current = _uiState.value
        val changed = current.draftFilters != current.appliedFilters
        _uiState.value = current.copy(
            mode = TmdbBrowseMode.DISCOVER,
            appliedFilters = current.draftFilters,
        )
        if (changed || current.mode != TmdbBrowseMode.DISCOVER) {
            loadFirstPage()
        }
    }

    fun resetFilters() {
        val defaults = TmdbDiscoverFilters()
        val hadApplied = _uiState.value.appliedFilters != defaults
        _uiState.value = _uiState.value.copy(
            draftFilters = defaults,
            appliedFilters = defaults,
        )
        if (hadApplied && _uiState.value.mode == TmdbBrowseMode.DISCOVER) {
            loadFirstPage()
        }
    }

    fun saveMdblistApiKey(rawKey: String) {
        val clean = rawKey.trim()
        viewModelScope.launch {
            store.setMdblistApiKey(clean)
            if (clean.isNotEmpty() && _uiState.value.mode == TmdbBrowseMode.LISTS) {
                loadMdbLists(force = true)
            }
        }
    }

    fun retryMdbLists() = loadMdbLists(force = true)

    fun ensureMdbRowLoaded(listId: Long, force: Boolean = false) {
        val current = _uiState.value
        val key = current.mdblistApiKey.trim()
        if (key.isEmpty()) return
        if (!force && (listId in current.mdbRowItems || listId in current.mdbRowLoading)) return

        mdbRowJobs[listId]?.cancel()
        _uiState.value = current.copy(
            mdbRowLoading = current.mdbRowLoading + listId,
            mdbRowErrors = current.mdbRowErrors - listId,
        )
        mdbRowJobs[listId] = viewModelScope.launch {
            repository.mdbListItems(
                rentaroSourceId = rentaroSourceId,
                rentaroSourceName = rentaroSourceName,
                listId = listId,
                apiKey = key,
                limit = 14,
            ).onSuccess { cards ->
                val latest = _uiState.value
                _uiState.value = latest.copy(
                    mdbRowItems = latest.mdbRowItems + (listId to cards),
                    mdbRowLoading = latest.mdbRowLoading - listId,
                    mdbRowErrors = latest.mdbRowErrors - listId,
                )
                prefetchImages(cards.take(8).mapNotNull { it.displayPoster })
            }.onFailure { err ->
                val latest = _uiState.value
                _uiState.value = latest.copy(
                    mdbRowLoading = latest.mdbRowLoading - listId,
                    mdbRowErrors = latest.mdbRowErrors + (listId to (err.message ?: "Could not load list.")),
                )
            }
        }
    }

    fun openMdbList(meta: MdbListMeta) {
        val key = _uiState.value.mdblistApiKey.trim()
        if (key.isEmpty()) return
        openMdbListJob?.cancel()
        _uiState.value = _uiState.value.copy(
            openMdbList = meta,
            openMdbListItems = _uiState.value.mdbRowItems[meta.id].orEmpty(),
            openMdbListLoading = true,
            openMdbListError = null,
        )
        openMdbListJob = viewModelScope.launch {
            repository.mdbListItems(
                rentaroSourceId = rentaroSourceId,
                rentaroSourceName = rentaroSourceName,
                listId = meta.id,
                apiKey = key,
                limit = 48,
            ).onSuccess { cards ->
                if (_uiState.value.openMdbList?.id != meta.id) return@launch
                _uiState.value = _uiState.value.copy(
                    openMdbListItems = cards,
                    openMdbListLoading = false,
                    openMdbListError = null,
                )
                prefetchImages(cards.take(16).mapNotNull { it.displayPoster })
            }.onFailure { err ->
                if (_uiState.value.openMdbList?.id != meta.id) return@launch
                _uiState.value = _uiState.value.copy(
                    openMdbListLoading = false,
                    openMdbListError = err.message ?: "Could not load list.",
                )
            }
        }
    }

    fun closeOpenMdbList() {
        openMdbListJob?.cancel()
        _uiState.value = _uiState.value.copy(
            openMdbList = null,
            openMdbListItems = emptyList(),
            openMdbListLoading = false,
            openMdbListError = null,
        )
    }

    fun retry() = loadActiveView()

    private fun loadActiveView() {
        when {
            _uiState.value.mode == TmdbBrowseMode.LISTS -> loadMdbLists(force = false)
            _uiState.value.isScheduleView -> loadAnimeSchedule()
            else -> loadFirstPage()
        }
    }

    private fun clearMdbListCacheState() {
        mdbListsJob?.cancel()
        openMdbListJob?.cancel()
        mdbRowJobs.values.forEach { it.cancel() }
        mdbRowJobs.clear()
        _uiState.value = _uiState.value.copy(
            mdbLists = emptyList(),
            mdbListsLoading = false,
            mdbListsError = null,
            mdbRowItems = emptyMap(),
            mdbRowLoading = emptySet(),
            mdbRowErrors = emptyMap(),
            openMdbList = null,
            openMdbListItems = emptyList(),
            openMdbListLoading = false,
            openMdbListError = null,
        )
    }

    private fun loadMdbLists(force: Boolean) {
        val current = _uiState.value
        val key = current.mdblistApiKey.trim()
        if (key.isEmpty()) return
        if (!force && (current.mdbLists.isNotEmpty() || current.mdbListsLoading)) return

        mdbListsJob?.cancel()
        _uiState.value = current.copy(
            mdbListsLoading = true,
            mdbListsError = null,
        )
        mdbListsJob = viewModelScope.launch {
            repository.mdbLists(key)
                .onSuccess { lists ->
                    _uiState.value = _uiState.value.copy(
                        mdbLists = lists,
                        mdbListsLoading = false,
                        mdbListsError = null,
                    )
                    // Pre-warm the first 3 shelves immediately just like Desktop browse.rs.
                    lists.take(3).forEach { ensureMdbRowLoaded(it.id) }
                }
                .onFailure { err ->
                    _uiState.value = _uiState.value.copy(
                        mdbListsLoading = false,
                        mdbListsError = err.message ?: "Could not load MDBList lists.",
                    )
                }
        }
    }

    private fun loadAnimeSchedule() {
        fetchJob?.cancel()
        _uiState.value = _uiState.value.copy(
            scheduleDays = emptyList(),
            selectedScheduleDateIso = null,
            scheduleEntries = emptyList(),
            scheduleLoading = true,
            errorMessage = null,
        )
        fetchJob = viewModelScope.launch {
            runCatching {
                repository.animeScheduleDays()
            }.onSuccess { days ->
                val initial = days.firstOrNull()
                if (initial == null) {
                    _uiState.value = _uiState.value.copy(
                        scheduleDays = emptyList(),
                        scheduleEntries = emptyList(),
                        scheduleLoading = false,
                        errorMessage = null,
                    )
                    return@onSuccess
                }
                _uiState.value = _uiState.value.copy(
                    scheduleDays = days,
                    selectedScheduleDateIso = initial.dateIso,
                    scheduleLoading = true,
                )
                val entries = repository.tmdbScheduleDayCards(
                    rentaroSourceId = rentaroSourceId,
                    rentaroSourceName = rentaroSourceName,
                    slots = initial.slots,
                )
                _uiState.value = _uiState.value.copy(
                    scheduleEntries = entries,
                    scheduleLoading = false,
                )
                prefetchImages(entries.mapNotNull { it.second.displayPoster })
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    scheduleLoading = false,
                    errorMessage = err.message ?: "Could not load airing schedule.",
                )
            }
        }
    }

    private fun resolveScheduleDay(day: DesktopScheduleDay) {
        fetchJob?.cancel()
        _uiState.value = _uiState.value.copy(
            selectedScheduleDateIso = day.dateIso,
            scheduleEntries = emptyList(),
            scheduleLoading = true,
            errorMessage = null,
        )
        fetchJob = viewModelScope.launch {
            runCatching {
                repository.tmdbScheduleDayCards(
                    rentaroSourceId = rentaroSourceId,
                    rentaroSourceName = rentaroSourceName,
                    slots = day.slots,
                )
            }.onSuccess { entries ->
                _uiState.value = _uiState.value.copy(
                    scheduleEntries = entries,
                    scheduleLoading = false,
                )
                prefetchImages(entries.mapNotNull { it.second.displayPoster })
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    scheduleLoading = false,
                    errorMessage = err.message ?: "Could not load airing schedule.",
                )
            }
        }
    }

    private fun loadFirstPage() {
        fetchJob?.cancel()
        val s = _uiState.value
        _uiState.value = s.copy(
            items = emptyList(),
            page = 0,
            isLoading = true,
            isLoadingMore = false,
            hasMore = true,
            errorMessage = null,
        )
        fetchJob = viewModelScope.launch {
            runCatching {
                repository.tmdbBrowsePage(
                    rentaroSourceId = rentaroSourceId,
                    rentaroSourceName = rentaroSourceName,
                    mode = s.mode,
                    animeTab = s.animeTab,
                    filters = s.appliedFilters,
                    page = 1,
                ).distinctBy { it.key }
            }.onSuccess { items ->
                _uiState.value = _uiState.value.copy(
                    items = items,
                    page = 1,
                    isLoading = false,
                    isLoadingMore = false,
                    hasMore = items.isNotEmpty(),
                    errorMessage = null,
                )
                prefetchImages(items.mapNotNull { it.displayPoster })
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    isLoadingMore = false,
                    hasMore = false,
                    errorMessage = err.message ?: "Could not load titles.",
                )
            }
        }
    }

    fun loadNextPage() {
        val current = _uiState.value
        if (current.isScheduleView || current.mode == TmdbBrowseMode.LISTS || current.isLoading || current.isLoadingMore || !current.hasMore) return
        val nextPage = current.page + 1
        if (nextPage > MAX_TMDB_PAGE) {
            _uiState.value = current.copy(hasMore = false)
            return
        }

        _uiState.value = current.copy(isLoadingMore = true)
        fetchJob = viewModelScope.launch {
            runCatching {
                repository.tmdbBrowsePage(
                    rentaroSourceId = rentaroSourceId,
                    rentaroSourceName = rentaroSourceName,
                    mode = current.mode,
                    animeTab = current.animeTab,
                    filters = current.appliedFilters,
                    page = nextPage,
                )
            }.onSuccess { incoming ->
                val latest = _uiState.value
                val seen = latest.items.mapTo(HashSet()) { it.key }
                val fresh = incoming.filter { it.key !in seen }
                _uiState.value = latest.copy(
                    items = latest.items + fresh,
                    page = nextPage,
                    isLoadingMore = false,
                    hasMore = fresh.isNotEmpty() && nextPage < MAX_TMDB_PAGE,
                )
                if (fresh.isNotEmpty()) {
                    prefetchImages(fresh.mapNotNull { it.displayPoster })
                }
            }.onFailure {
                _uiState.value = _uiState.value.copy(
                    isLoadingMore = false,
                )
            }
        }
    }

    companion object {
        private const val MAX_TMDB_PAGE = 500

        fun factory(
            repository: AnimeRepository,
            store: WatchBoxStore,
            prefetchImages: (List<String>) -> Unit = {},
            rentaroSourceId: Long,
            rentaroSourceName: String,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                TmdbExploreViewModel(
                    repository = repository,
                    store = store,
                    prefetchImages = prefetchImages,
                    rentaroSourceId = rentaroSourceId,
                    rentaroSourceName = rentaroSourceName,
                ) as T
        }
    }
}
