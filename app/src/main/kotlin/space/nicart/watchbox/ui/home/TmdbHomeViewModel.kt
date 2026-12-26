package space.nicart.watchbox.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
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
import kotlinx.coroutines.withContext
import space.nicart.watchbox.data.local.ARTWORK_LANGUAGE_DEFAULT
import space.nicart.watchbox.data.local.CachedTmdbHome
import space.nicart.watchbox.data.local.HomeCacheFreshness
import space.nicart.watchbox.data.local.TmdbHomeCache
import space.nicart.watchbox.data.local.WatchBoxStore
import space.nicart.watchbox.data.local.collectHomePrefetchUrls
import space.nicart.watchbox.data.local.evaluateHomeCacheFreshness
import space.nicart.watchbox.data.local.toCached
import space.nicart.watchbox.data.remote.CountryResolver
import space.nicart.watchbox.data.remote.SA_DEFAULT_BRANDS
import space.nicart.watchbox.data.remote.SaBrandOption
import space.nicart.watchbox.data.remote.TMDB_NETWORKS
import space.nicart.watchbox.data.remote.TMDB_POPULAR_GENRES
import space.nicart.watchbox.data.remote.TMDB_WATCH_PROVIDERS
import space.nicart.watchbox.data.remote.TmdbAnimeSeason
import space.nicart.watchbox.data.remote.TmdbGenreTile
import space.nicart.watchbox.data.remote.TmdbMarkLogo
import space.nicart.watchbox.domain.AnimeCard
import space.nicart.watchbox.domain.AnimeRepository
import space.nicart.watchbox.extension.ExtensionManager
import space.nicart.watchbox.extension.SourceCollection
import space.nicart.watchbox.ui.startup.StartupLoadState
import java.util.concurrent.ConcurrentHashMap

data class TmdbHomeUiState(
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null,
    val spotlight: List<AnimeCard> = emptyList(),
    val top10: List<AnimeCard> = emptyList(),
    val countryCode: String = "US",
    val countryTrending: List<AnimeCard> = emptyList(),
    val onAir: List<AnimeCard> = emptyList(),
    val latest: List<AnimeCard> = emptyList(),
    val animeSeason: TmdbAnimeSeason = TmdbAnimeSeason.current(),
    val anime: List<AnimeCard> = emptyList(),
    val hasStreamingAvailabilityKey: Boolean = false,
    val saBrands: List<SaBrandOption> = SA_DEFAULT_BRANDS,
    val selectedSaBrandId: String = SA_DEFAULT_BRANDS.first().id,
    val saBrandRows: Map<String, List<AnimeCard>> = emptyMap(),
    val loadingSaBrandId: String? = null,
    val selectedServiceId: String = TMDB_WATCH_PROVIDERS.first().id,
    val serviceRows: Map<String, List<AnimeCard>> = emptyMap(),
    val loadingServiceId: String? = null,
    val selectedNetworkId: String = TMDB_NETWORKS.first().id,
    val networkRows: Map<String, List<AnimeCard>> = emptyMap(),
    val loadingNetworkId: String? = null,
    val topRated: List<AnimeCard> = emptyList(),
    val markLogos: Map<String, TmdbMarkLogo> = emptyMap(),
    val cardLogos: Map<String, String?> = emptyMap(),
    val activeGenre: TmdbGenreTile? = null,
    val genreItems: List<AnimeCard> = emptyList(),
    val genreLoading: Boolean = false,
    val genrePage: Int = 0,
    val genreCursor: String? = null,
    val genreLoadingMore: Boolean = false,
    val genreHasMore: Boolean = true,
) {
    val hasContent: Boolean
        get() = spotlight.isNotEmpty() ||
            top10.isNotEmpty() ||
            countryTrending.isNotEmpty() ||
            onAir.isNotEmpty() ||
            latest.isNotEmpty() ||
            topRated.isNotEmpty()
}

class TmdbHomeViewModel(
    private val repository: AnimeRepository,
    private val extensions: ExtensionManager,
    private val store: WatchBoxStore,
    private val countryResolver: CountryResolver,
    private val homeCache: TmdbHomeCache,
    private val prefetchImages: (List<String>) -> Unit = {},
    private val preloadImagesWithProgress: suspend (List<String>, (Int, Int) -> Unit) -> Unit = { _, onProgress ->
        onProgress(0, 0)
    },
    private val rentaroSourceId: Long,
    private val rentaroSourceName: String,
    private val collection: SourceCollection = SourceCollection.ALL,
) : ViewModel() {

    private val _uiState = MutableStateFlow(TmdbHomeUiState())
    val uiState: StateFlow<TmdbHomeUiState> = _uiState.asStateFlow()

    private val _startupState = MutableStateFlow(StartupLoadState())
    val startupState: StateFlow<StartupLoadState> = _startupState.asStateFlow()

    private val inFlightLogos = ConcurrentHashMap.newKeySet<String>()
    private var loadJob: Job? = null
    private var genreJob: Job? = null
    private var heroSavedAtMs: Long = 0L
    private var rowsSavedAtMs: Long = 0L
    private var currentArtworkLanguage: String = ARTWORK_LANGUAGE_DEFAULT
    private var startupPreloadDone: Boolean = false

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
        restoreAndRefreshIfNeeded()

        viewModelScope.launch {
            store.settings
                .map { it.artworkLanguage }
                .distinctUntilChanged()
                .drop(1)
                .collect { lang ->
                    currentArtworkLanguage = lang.ifBlank { ARTWORK_LANGUAGE_DEFAULT }
                    inFlightLogos.clear()
                    _uiState.value = _uiState.value.copy(cardLogos = emptyMap())
                    load(refresh = true)
                }
        }

        // Refresh homepage immediately when the optional Movie of the Night API key changes.
        viewModelScope.launch {
            store.settings
                .map { it.streamingAvailabilityApiKey.trim() }
                .distinctUntilChanged()
                .drop(1)
                .collect { key ->
                    val hasKey = key.isNotBlank()
                    _uiState.value = _uiState.value.copy(
                        hasStreamingAvailabilityKey = hasKey,
                        saBrands = SA_DEFAULT_BRANDS,
                        selectedSaBrandId = SA_DEFAULT_BRANDS.first().id,
                        saBrandRows = emptyMap(),
                        loadingSaBrandId = null,
                        serviceRows = emptyMap(),
                        networkRows = emptyMap(),
                    )
                    load(refresh = true)
                }
        }
    }

    /**
     * Cold-start fast path: paints the persisted homepage from disk immediately, then refreshes
     * ONLY the hero if >= 24h old, or the full weekly homepage if >= 7 days old.
     */
    private fun restoreAndRefreshIfNeeded() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val settings = store.currentSettings()
            val lang = settings.artworkLanguage.ifBlank { ARTWORK_LANGUAGE_DEFAULT }
            val hasSaKey = settings.streamingAvailabilityApiKey.isNotBlank()
            currentArtworkLanguage = lang
            _uiState.value = _uiState.value.copy(hasStreamingAvailabilityKey = hasSaKey)

            val cached = withContext(Dispatchers.IO) {
                homeCache.read(rentaroSourceId, lang)
            }

            if (cached != null &&
                cached.usesStreamingAvailability == hasSaKey &&
                (cached.spotlight.isNotEmpty() || cached.top10.isNotEmpty())
            ) {
                heroSavedAtMs = cached.heroSavedAtMs
                rowsSavedAtMs = cached.rowsSavedAtMs

                val spotlight = cached.spotlight.map { it.toDomain() }
                val top10 = cached.top10.map { it.toDomain() }
                val countryTrending = cached.countryTrending.map { it.toDomain() }
                val onAir = cached.onAir.map { it.toDomain() }
                val latest = cached.latest.map { it.toDomain() }
                val anime = cached.anime.map { it.toDomain() }
                val serviceRows = cached.serviceRows.mapValues { (_, list) -> list.map { it.toDomain() } }
                val networkRows = cached.networkRows.mapValues { (_, list) -> list.map { it.toDomain() } }
                val saBrands = cached.saBrands.map { it.toDomain() }.ifEmpty { SA_DEFAULT_BRANDS }
                val saBrandRows = cached.saBrandRows.mapValues { (_, list) -> list.map { it.toDomain() } }
                val topRated = cached.topRated.map { it.toDomain() }
                val markLogos = cached.markLogos.mapValues { (_, logo) -> logo.toDomain() }
                val cardLogos = cached.cardLogos

                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    isRefreshing = false,
                    errorMessage = null,
                    hasStreamingAvailabilityKey = hasSaKey,
                    saBrands = saBrands,
                    selectedSaBrandId = saBrands.first().id,
                    saBrandRows = saBrandRows,
                    loadingSaBrandId = null,
                    spotlight = spotlight,
                    top10 = top10,
                    countryCode = cached.countryCode.ifBlank { "US" },
                    countryTrending = countryTrending,
                    onAir = onAir,
                    latest = latest,
                    animeSeason = cached.toSeasonOrCurrent(),
                    anime = anime,
                    serviceRows = serviceRows,
                    loadingServiceId = null,
                    networkRows = networkRows,
                    loadingNetworkId = null,
                    topRated = topRated,
                    markLogos = markLogos,
                    cardLogos = cardLogos,
                )

                // Wait for every homepage image to be decoded/cached before closing & taping the startup box.
                runStartupImagePreloadIfNeeded(_uiState.value)

                val freshness = if (cached.toSeasonOrCurrent() != TmdbAnimeSeason.current()) {
                    HomeCacheFreshness.REFRESH_ALL
                } else {
                    evaluateHomeCacheFreshness(cached.heroSavedAtMs, cached.rowsSavedAtMs)
                }
                when (freshness) {
                    HomeCacheFreshness.FRESH -> return@launch
                    HomeCacheFreshness.REFRESH_HERO_ONLY -> refreshHeroSilently()
                    HomeCacheFreshness.REFRESH_ALL -> fetchFullSnapshot(showPullIndicator = false)
                }
            } else {
                fetchFullSnapshot(showPullIndicator = false)
            }
        }
    }

    /** Pull-to-refresh or explicit retry always fetches a fresh full snapshot. */
    fun load(refresh: Boolean = false) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            fetchFullSnapshot(showPullIndicator = refresh)
        }
    }

    private suspend fun refreshHeroSilently() {
        val freshSpotlight = runCatching {
            repository.tmdbHeroSpotlight(
                rentaroSourceId = rentaroSourceId,
                rentaroSourceName = rentaroSourceName,
                countryCode = _uiState.value.countryCode,
            )
        }.getOrNull().orEmpty()

        if (freshSpotlight.isEmpty()) return

        heroSavedAtMs = System.currentTimeMillis()
        val seededLogos = buildMap {
            putAll(_uiState.value.cardLogos)
            freshSpotlight.forEach { card -> card.logoUrl?.let { put(card.key, it) } }
        }
        val updated = _uiState.value.copy(
            spotlight = freshSpotlight,
            cardLogos = seededLogos,
        )
        _uiState.value = updated
        persistCurrentState()
        prefetchImages(
            freshSpotlight.flatMap { card ->
                listOfNotNull(card.portraitHeroImage, card.fullBleedImage, card.logoUrl)
            }.distinct(),
        )
    }

    private suspend fun fetchFullSnapshot(showPullIndicator: Boolean) {
        val current = _uiState.value
        val hasSaKey = store.currentSettings().streamingAvailabilityApiKey.isNotBlank()
        _uiState.value = current.copy(
            isLoading = !showPullIndicator && !current.hasContent,
            isRefreshing = showPullIndicator,
            errorMessage = null,
            hasStreamingAvailabilityKey = hasSaKey,
            saBrandRows = if (showPullIndicator) emptyMap() else current.saBrandRows,
        )

        val serviceId = current.selectedServiceId
        val saBrandId = current.selectedSaBrandId
        val networkId = current.selectedNetworkId

        runCatching {
            val countryCode = countryResolver.country()
            repository.tmdbHomeSnapshot(
                rentaroSourceId = rentaroSourceId,
                rentaroSourceName = rentaroSourceName,
                serviceId = serviceId,
                networkId = networkId,
                countryCode = countryCode,
                saBrandId = saBrandId,
            )
        }.onSuccess { snap ->
            val seededLogos = buildMap {
                putAll(_uiState.value.cardLogos)
                (
                    snap.spotlight +
                        snap.top10 +
                        snap.anime +
                        snap.serviceItems +
                        snap.networkItems +
                        snap.topRated
                    ).forEach { card ->
                    card.logoUrl?.let { put(card.key, it) }
                }
            }
            val empty = snap.spotlight.isEmpty() &&
                snap.top10.isEmpty() &&
                snap.countryTrending.isEmpty() &&
                snap.onAir.isEmpty() &&
                snap.latest.isEmpty() &&
                snap.topRated.isEmpty()

            if (!empty) {
                val now = System.currentTimeMillis()
                heroSavedAtMs = now
                rowsSavedAtMs = now
            }

            val resolvedSaBrands = if (snap.usesStreamingAvailability) {
                snap.saBrands.ifEmpty { SA_DEFAULT_BRANDS }
            } else {
                _uiState.value.saBrands
            }
            val resolvedActiveSaId = if (snap.usesStreamingAvailability) {
                snap.activeSaBrandId.ifBlank { resolvedSaBrands.first().id }
            } else {
                _uiState.value.selectedSaBrandId
            }

            val updated = _uiState.value.copy(
                isLoading = false,
                isRefreshing = false,
                errorMessage = if (empty && !_uiState.value.hasContent) {
                    if (snap.usesStreamingAvailability) {
                        "Could not load Movie of the Night catalogue. Check your API key in Settings."
                    } else {
                        "Could not load TMDB catalogue."
                    }
                } else {
                    null
                },
                hasStreamingAvailabilityKey = snap.usesStreamingAvailability,
                saBrands = resolvedSaBrands,
                selectedSaBrandId = resolvedActiveSaId,
                saBrandRows = if (snap.usesStreamingAvailability && snap.serviceItems.isNotEmpty()) {
                    _uiState.value.saBrandRows + (resolvedActiveSaId to snap.serviceItems)
                } else {
                    _uiState.value.saBrandRows
                },
                loadingSaBrandId = null,
                spotlight = snap.spotlight.ifEmpty { _uiState.value.spotlight },
                top10 = snap.top10.ifEmpty { _uiState.value.top10 },
                countryCode = snap.countryCode,
                countryTrending = snap.countryTrending.ifEmpty { _uiState.value.countryTrending },
                onAir = snap.onAir.ifEmpty { _uiState.value.onAir },
                latest = snap.latest.ifEmpty { _uiState.value.latest },
                animeSeason = snap.animeSeason,
                anime = snap.anime.ifEmpty { _uiState.value.anime },
                serviceRows = if (!snap.usesStreamingAvailability && snap.serviceItems.isNotEmpty()) {
                    _uiState.value.serviceRows + (serviceId to snap.serviceItems)
                } else {
                    _uiState.value.serviceRows
                },
                loadingServiceId = null,
                networkRows = if (!snap.usesStreamingAvailability && snap.networkItems.isNotEmpty()) {
                    _uiState.value.networkRows + (networkId to snap.networkItems)
                } else {
                    _uiState.value.networkRows
                },
                loadingNetworkId = null,
                topRated = snap.topRated.ifEmpty { _uiState.value.topRated },
                markLogos = snap.markLogos.ifEmpty { _uiState.value.markLogos },
                cardLogos = seededLogos,
            )
            _uiState.value = updated
            if (!empty) {
                persistCurrentState()
                if (!startupPreloadDone) {
                    runStartupImagePreloadIfNeeded(updated)
                } else {
                    warmImageCache(updated)
                }
            } else {
                finishStartupWithoutImages()
            }
        }.onFailure { err ->
            _uiState.value = _uiState.value.copy(
                isLoading = false,
                isRefreshing = false,
                errorMessage = if (_uiState.value.hasContent) {
                    null
                } else {
                    err.message ?: "Could not load TMDB catalogue."
                },
            )
            finishStartupWithoutImages()
        }
    }

    fun selectSaBrand(brandId: String) {
        val current = _uiState.value
        val brand = current.saBrands.firstOrNull { it.id == brandId } ?: return
        val cached = current.saBrandRows[brand.id]
        if (current.selectedSaBrandId == brand.id && cached != null) return
        _uiState.value = current.copy(
            selectedSaBrandId = brand.id,
            loadingSaBrandId = if (cached == null) brand.id else null,
        )
        if (cached != null) return

        viewModelScope.launch {
            val items = repository.saBrandRow(
                rentaroSourceId = rentaroSourceId,
                rentaroSourceName = rentaroSourceName,
                brand = brand,
            )
            val latest = _uiState.value
            val updated = latest.copy(
                saBrandRows = latest.saBrandRows + (brand.id to items),
                loadingSaBrandId = if (latest.loadingSaBrandId == brand.id) null else latest.loadingSaBrandId,
            )
            _uiState.value = updated
            persistCurrentState()
            prefetchImages(
                items.take(10).flatMap {
                    listOfNotNull(it.displayPoster, it.cardBackdropUrl ?: it.backdropUrl)
                },
            )
        }
    }

    fun selectService(providerId: String) {
        val current = _uiState.value
        if (current.selectedServiceId == providerId && providerId in current.serviceRows) return
        val cached = current.serviceRows[providerId]
        _uiState.value = current.copy(
            selectedServiceId = providerId,
            loadingServiceId = if (cached == null) providerId else null,
        )
        if (cached != null) return

        viewModelScope.launch {
            val items = repository.tmdbServiceRow(
                rentaroSourceId = rentaroSourceId,
                rentaroSourceName = rentaroSourceName,
                providerId = providerId,
                region = _uiState.value.countryCode,
            )
            val updated = _uiState.value.copy(
                serviceRows = _uiState.value.serviceRows + (providerId to items),
                loadingServiceId = if (_uiState.value.loadingServiceId == providerId) null else _uiState.value.loadingServiceId,
            )
            _uiState.value = updated
            persistCurrentState()
            prefetchImages(
                items.take(8).mapNotNull { it.cardBackdropUrl ?: it.backdropUrl ?: it.displayPoster },
            )
        }
    }

    fun selectNetwork(networkId: String) {
        val current = _uiState.value
        if (current.selectedNetworkId == networkId && networkId in current.networkRows) return
        val cached = current.networkRows[networkId]
        _uiState.value = current.copy(
            selectedNetworkId = networkId,
            loadingNetworkId = if (cached == null) networkId else null,
        )
        if (cached != null) return

        viewModelScope.launch {
            val items = repository.tmdbNetworkRow(
                rentaroSourceId = rentaroSourceId,
                rentaroSourceName = rentaroSourceName,
                networkId = networkId,
            )
            val updated = _uiState.value.copy(
                networkRows = _uiState.value.networkRows + (networkId to items),
                loadingNetworkId = if (_uiState.value.loadingNetworkId == networkId) null else _uiState.value.loadingNetworkId,
            )
            _uiState.value = updated
            persistCurrentState()
            prefetchImages(
                items.take(8).mapNotNull { it.cardBackdropUrl ?: it.backdropUrl ?: it.displayPoster },
            )
        }
    }

    fun openGenre(genre: TmdbGenreTile) {
        genreJob?.cancel()
        _uiState.value = _uiState.value.copy(
            activeGenre = genre,
            genreItems = emptyList(),
            genreLoading = true,
            genrePage = 0,
            genreCursor = null,
            genreLoadingMore = false,
            genreHasMore = true,
        )
        genreJob = viewModelScope.launch {
            val result = repository.tmdbGenreRowPage(
                rentaroSourceId = rentaroSourceId,
                rentaroSourceName = rentaroSourceName,
                genre = genre,
                page = 1,
                cursor = null,
                countryCode = _uiState.value.countryCode,
            )
            val items = result.items.distinctBy { it.key }
            if (_uiState.value.activeGenre?.name != genre.name) return@launch
            _uiState.value = _uiState.value.copy(
                genreItems = items,
                genreLoading = false,
                genrePage = 1,
                genreCursor = result.nextCursor,
                genreHasMore = result.hasMore && items.isNotEmpty(),
            )
            prefetchImages(items.mapNotNull { it.displayPoster })
        }
    }

    fun loadMoreGenre() {
        val current = _uiState.value
        val genre = current.activeGenre ?: return
        if (current.genreLoading || current.genreLoadingMore || !current.genreHasMore) return
        val nextPage = current.genrePage + 1
        if (nextPage > TMDB_MAX_DISCOVER_PAGE) {
            _uiState.value = current.copy(genreHasMore = false)
            return
        }

        _uiState.value = current.copy(genreLoadingMore = true)
        genreJob = viewModelScope.launch {
            val result = repository.tmdbGenreRowPage(
                rentaroSourceId = rentaroSourceId,
                rentaroSourceName = rentaroSourceName,
                genre = genre,
                page = nextPage,
                cursor = current.genreCursor,
                countryCode = _uiState.value.countryCode,
            )
            val latest = _uiState.value
            if (latest.activeGenre?.name != genre.name) return@launch

            val existingKeys = latest.genreItems.mapTo(HashSet()) { it.key }
            val fresh = result.items.filter { it.key !in existingKeys }
            _uiState.value = latest.copy(
                genreItems = latest.genreItems + fresh,
                genrePage = nextPage,
                genreCursor = result.nextCursor,
                genreLoadingMore = false,
                genreHasMore = result.hasMore && fresh.isNotEmpty() && nextPage < TMDB_MAX_DISCOVER_PAGE,
            )
            if (fresh.isNotEmpty()) {
                prefetchImages(fresh.mapNotNull { it.displayPoster })
            }
        }
    }

    fun dismissGenre() {
        genreJob?.cancel()
        _uiState.value = _uiState.value.copy(
            activeGenre = null,
            genreItems = emptyList(),
            genreLoading = false,
            genrePage = 0,
            genreCursor = null,
            genreLoadingMore = false,
            genreHasMore = true,
        )
    }

    /** Lazily fetches a transparent TMDB wordmark when a landscape card becomes visible. */
    fun requestCardLogo(card: AnimeCard) {
        val tmdbId = card.tmdbId ?: return
        val key = card.key
        if (key in _uiState.value.cardLogos) return
        if (!inFlightLogos.add(key)) return

        viewModelScope.launch {
            val logo = repository.tmdbCardLogo(tmdbId, card.isMovie)
            _uiState.value = _uiState.value.copy(
                cardLogos = _uiState.value.cardLogos + (key to logo),
            )
            if (!logo.isNullOrBlank()) {
                prefetchImages(listOf(logo))
            }
            persistCurrentState()
        }
    }

    fun removeFromHistory(key: String) {
        viewModelScope.launch { store.removeHistory(key) }
    }

    private suspend fun runStartupImagePreloadIfNeeded(state: TmdbHomeUiState) {
        if (startupPreloadDone) return
        val activeBrandItems = if (state.hasStreamingAvailabilityKey) {
            state.saBrandRows[state.selectedSaBrandId].orEmpty()
        } else {
            state.serviceRows[state.selectedServiceId].orEmpty()
        }
        val urls = buildList {
            addAll(
                collectHomePrefetchUrls(
                    spotlight = state.spotlight,
                    top10 = state.top10,
                    countryTrending = state.countryTrending,
                    onAir = state.onAir,
                    latest = state.latest,
                    anime = state.anime,
                    serviceItems = activeBrandItems,
                    networkItems = state.networkRows[state.selectedNetworkId].orEmpty(),
                    topRated = state.topRated,
                    markLogos = state.markLogos,
                    cardLogos = state.cardLogos,
                ),
            )
            TMDB_POPULAR_GENRES.take(8).forEach { add(it.backdropUrl) }
            // Also warm dark-lifted brand wordmarks & HD hero posters into Coil's exact memory keys.
            state.markLogos.values.forEach { mark ->
                if (mark.url.isNotBlank()) add("${mark.url}#dark-logo")
            }
            state.spotlight.forEach { card ->
                card.portraitHeroImage?.takeIf { it.isNotBlank() }?.let { add("$it#hd") }
                card.fullBleedImage?.takeIf { it.isNotBlank() }?.let { add("$it#hd") }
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

    private fun warmImageCache(state: TmdbHomeUiState) {
        val activeBrandItems = if (state.hasStreamingAvailabilityKey) {
            state.saBrandRows[state.selectedSaBrandId].orEmpty()
        } else {
            state.serviceRows[state.selectedServiceId].orEmpty()
        }
        val urls = collectHomePrefetchUrls(
            spotlight = state.spotlight,
            top10 = state.top10,
            countryTrending = state.countryTrending,
            onAir = state.onAir,
            latest = state.latest,
            anime = state.anime,
            serviceItems = activeBrandItems,
            networkItems = state.networkRows[state.selectedNetworkId].orEmpty(),
            topRated = state.topRated,
            markLogos = state.markLogos,
            cardLogos = state.cardLogos,
        )
        if (urls.isNotEmpty()) {
            prefetchImages(urls)
        }
    }

    private suspend fun persistCurrentState() {
        val s = _uiState.value
        if (!s.hasContent) return
        val now = System.currentTimeMillis()
        val payload = CachedTmdbHome(
            heroSavedAtMs = if (heroSavedAtMs > 0L) heroSavedAtMs else now,
            rowsSavedAtMs = if (rowsSavedAtMs > 0L) rowsSavedAtMs else now,
            countryCode = s.countryCode,
            spotlight = s.spotlight.map { it.toCached() },
            top10 = s.top10.map { it.toCached() },
            countryTrending = s.countryTrending.map { it.toCached() },
            onAir = s.onAir.map { it.toCached() },
            latest = s.latest.map { it.toCached() },
            animeSeasonName = s.animeSeason.name,
            animeSeasonYear = s.animeSeason.year,
            animeSeasonFirstDay = s.animeSeason.firstDay,
            animeSeasonLastDay = s.animeSeason.lastDay,
            anime = s.anime.map { it.toCached() },
            serviceRows = s.serviceRows.mapValues { (_, list) -> list.map { it.toCached() } },
            networkRows = s.networkRows.mapValues { (_, list) -> list.map { it.toCached() } },
            topRated = s.topRated.map { it.toCached() },
            markLogos = s.markLogos.mapValues { (_, logo) -> logo.toCached() },
            cardLogos = s.cardLogos,
            usesStreamingAvailability = s.hasStreamingAvailabilityKey,
            saBrands = s.saBrands.map { it.toCached() },
            saBrandRows = s.saBrandRows.mapValues { (_, list) -> list.map { it.toCached() } },
        )
        withContext(Dispatchers.IO) {
            homeCache.write(rentaroSourceId, currentArtworkLanguage, payload)
        }
    }

    companion object {
        private const val TMDB_MAX_DISCOVER_PAGE = 500

        fun factory(
            repository: AnimeRepository,
            extensions: ExtensionManager,
            store: WatchBoxStore,
            countryResolver: CountryResolver,
            homeCache: TmdbHomeCache,
            prefetchImages: (List<String>) -> Unit = {},
            preloadImagesWithProgress: suspend (List<String>, (Int, Int) -> Unit) -> Unit = { _, onProgress ->
                onProgress(0, 0)
            },
            rentaroSourceId: Long,
            rentaroSourceName: String,
            collection: SourceCollection = SourceCollection.ALL,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                TmdbHomeViewModel(
                    repository = repository,
                    extensions = extensions,
                    store = store,
                    countryResolver = countryResolver,
                    homeCache = homeCache,
                    prefetchImages = prefetchImages,
                    preloadImagesWithProgress = preloadImagesWithProgress,
                    rentaroSourceId = rentaroSourceId,
                    rentaroSourceName = rentaroSourceName,
                    collection = collection,
                ) as T
        }
    }
}
