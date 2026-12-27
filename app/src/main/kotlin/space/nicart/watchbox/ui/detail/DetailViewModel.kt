package space.nicart.watchbox.ui.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import space.nicart.watchbox.data.local.WatchBoxStore
import space.nicart.watchbox.data.local.WatchHistoryEntry
import space.nicart.watchbox.data.local.WatchlistEntry
import space.nicart.watchbox.domain.AnimeCard
import space.nicart.watchbox.domain.AnimeDetail
import space.nicart.watchbox.data.remote.CountryResolver
import space.nicart.watchbox.data.remote.OstTrack
import space.nicart.watchbox.data.remote.Trailer
import space.nicart.watchbox.domain.AnimeRepository
import space.nicart.watchbox.domain.EpisodeEntry
import space.nicart.watchbox.domain.ServerVerification
import space.nicart.watchbox.domain.friendlyMessage
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.map
import space.nicart.watchbox.domain.StreamOption
import space.nicart.watchbox.download.DownloadController
import space.nicart.watchbox.download.DownloadStorage
import space.nicart.watchbox.download.ShortReelsDownloadState
import space.nicart.watchbox.data.local.DownloadState
import space.nicart.watchbox.ui.download.BatchDownloadCoordinator
import space.nicart.watchbox.ui.download.BatchDownloadState
import space.nicart.watchbox.ui.download.DownloadPickerState
import space.nicart.watchbox.ui.download.EpisodeDownloadStatus
import space.nicart.watchbox.ui.download.buildStatusMap
import androidx.media3.common.util.UnstableApi
import space.nicart.watchbox.domain.AnimeStatus
import space.nicart.watchbox.data.remote.SubtitleQuery
import space.nicart.watchbox.data.remote.SubtitleResult
import space.nicart.watchbox.domain.SubtitleRepository
import space.nicart.watchbox.extension.isShortReelsProvider
import eu.kanade.tachiyomi.network.interceptor.cloudflareRequest
import okhttp3.Request

data class DetailUiState(
    val sourceIsShortReels: Boolean = false,
    val isLoading: Boolean = true,
    val detail: AnimeDetail? = null,
    val inWatchlist: Boolean = false,
    val suggestions: List<AnimeCard> = emptyList(),
    val suggestionsLoading: Boolean = false,
    val soundtrack: List<OstTrack> = emptyList(),
    val history: WatchHistoryEntry? = null,
    val errorMessage: String? = null,
    val verificationRequest: Request? = null,
    /** This title's page on the source's site, when it has one. */
    val webUrl: String? = null,
    /**
     * Hero trailer, once resolved and only when the setting allows it.
     *
     * Null covers every reason there is no video - setting off, no TMDB match,
     * nothing published, service unreachable - because the hero does the same thing
     * in all of them: shows its backdrop.
     */
    val trailer: Trailer? = null,
    /**
     * Whether the hero offers a mute toggle over the trailer.
     *
     * Read alongside the trailer rather than collected, for the same reason: the hero is
     * built when the page opens, and a control appearing mid-visit because a setting
     * changed elsewhere would be a surprise. Only ever true when [trailer] is non-null,
     * so the hero needs no second condition of its own.
     */
    val trailerMuteButton: Boolean = false,
) {
    /** Includes saved downloads whose extension is no longer installed. */
    val isShortReels: Boolean
        get() = sourceIsShortReels || isShortReelsProvider(detail?.sourceName.orEmpty())

    /** The episode the play button should open, and where to resume from. */
    val resumeTarget: Pair<EpisodeEntry, Long>?
        get() {
            val entry = history?.takeIf { !it.isFinished && it.positionMs > 5_000L }
                ?: return null
            val episode = detail?.episodes?.firstOrNull { it.url == entry.episodeUrl }
                ?: return null
            return episode to entry.positionMs
        }

    /** First unwatched episode, or the first episode when nothing is watched. */
    val startTarget: EpisodeEntry?
        get() = resumeTarget?.first
            ?: detail?.episodes?.firstOrNull()

    val isResume: Boolean get() = resumeTarget != null

    /** Episode URLs already finished, for the watched tick. */
    val watchedEpisodeUrls: Set<String>
        get() {
            val entry = history ?: return emptySet()
            val episodes = detail?.episodes ?: return emptySet()
            val index = episodes.indexOfFirst { it.url == entry.episodeUrl }
            if (index < 0) return emptySet()
            // Everything before the current episode counts as watched, plus the
            // current one when it was finished.
            val watched = episodes.take(index).map { it.url }.toMutableSet()
            if (entry.isFinished) watched += entry.episodeUrl
            return watched
        }
}

/**
 * Marked because the download controller it holds is built on Media3's offline API, which is
 * annotated unstable in its entirety.
 */
@UnstableApi
class DetailViewModel(
    private val repository: AnimeRepository,
    private val store: WatchBoxStore,
    private val countryResolver: CountryResolver,
    private val downloads: DownloadController,
    private val downloadStorage: DownloadStorage,
    private val subtitleRepository: SubtitleRepository,
    private val sourceId: Long,
    private val animeUrl: String,
    private val batchDownloads: BatchDownloadCoordinator? = null,
) : ViewModel() {

    private var suggestionsJob: Job? = null
    private var extrasJob: Job? = null
    private var trailerJob: Job? = null
    private var soundtrackJob: Job? = null
    private var downloadResolveJob: Job? = null
    private val downloadVerifyJobs = mutableMapOf<String, Job>()
    private val verifiedDownloadStreams = mutableMapOf<String, List<StreamOption>>()
    private var autoPlayConsumed = false

    /**
     * Claims the route's one-shot auto-play handoff.
     *
     * Stored on the ViewModel so it survives `DetailScreen` leaving composition while
     * `PlayerScreen` is on top of the back stack.
     */
    fun consumeAutoPlay(): Boolean {
        if (autoPlayConsumed) return false
        autoPlayConsumed = true
        return true
    }

    private val _uiState = MutableStateFlow(
        DetailUiState(sourceIsShortReels = repository.isShortReelsSource(sourceId)),
    )
    val uiState: StateFlow<DetailUiState> = _uiState.asStateFlow()

    private val _picker = MutableStateFlow<DownloadPickerState>(DownloadPickerState.Hidden)

    /** The download quality prompt, shown when an episode's download button is pressed. */
    val picker: StateFlow<DownloadPickerState> = _picker.asStateFlow()

    val automaticDownload: StateFlow<ShortReelsDownloadState> = downloads.shortReelsDownloads
        .map { it["$sourceId::$animeUrl"] ?: ShortReelsDownloadState() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ShortReelsDownloadState())

    val batchDownload: StateFlow<BatchDownloadState> = (
        batchDownloads?.states?.map { it["$sourceId::$animeUrl"] ?: BatchDownloadState() }
            ?: MutableStateFlow(BatchDownloadState())
        ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BatchDownloadState())

    /** Cached mounted volume IDs — refreshed when downloads change rather than on every progress tick. */
    private val mountedVolumesFlow: StateFlow<Set<String>> = store.downloads
        .map { downloadStorage.volumes().map { v -> v.id }.toSet() }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = downloadStorage.volumes().map { it.id }.toSet(),
        )

    /**
     * Per-episode download status, keyed by episode URL.
     *
     * Combines the registry with the engine's live progress, because neither alone can say
     * what an episode's button should look like: one knows whether a download exists, the
     * other how far it has got.
     */
    val downloadStatus: StateFlow<Map<String, EpisodeDownloadStatus>> = combine(
        store.downloads,
        downloads.progress,
        mountedVolumesFlow,
    ) { entries, progress, mounted ->
        buildStatusMap(
            entries = entries,
            progress = progress,
            sourceId = sourceId,
            animeUrl = animeUrl,
            mountedVolumes = mounted,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyMap(),
    )

    init {
        load()
        observeStoredState()
        // Safe to call repeatedly; it latches internally. Done here rather than at app
        // startup so the download database is only opened once downloads are actually in
        // view, which most sessions never do.
        downloads.start()
    }

    private fun load() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isLoading = true, errorMessage = null, verificationRequest = null,
            )

            // The page saved when something was downloaded, shown before the network is tried.
            //
            // Offline this used to be reached only after the request had failed, so opening a
            // downloaded show from the Library meant waiting out a timeout in front of a
            // spinner. Painting it first means the page is there immediately and the network
            // result, when it comes, upgrades it.
            store.offlineDetail(sourceId, animeUrl)?.toDetail()?.let { cached ->
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    detail = cached,
                    errorMessage = null,
                )
            }

            repository.detail(sourceId, animeUrl)
                .onSuccess { detail ->
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        detail = detail,
                        errorMessage = null,
                        // Resolved once here rather than per recomposition: it calls into
                        // extension code, which must not run during composition.
                        webUrl = repository.titleWebUrl(sourceId, animeUrl),
                    )
                    // Fetched after the detail is on screen: tier 2 is a second
                    // network round-trip, and the episode list should not wait on
                    // a section the user may never scroll to.
                    loadSuggestions(detail)
                    loadExtras(detail)
                    loadTrailer(detail)
                    loadSoundtrack(detail)
                }
                .onFailure { error ->
                    // Falls back to what has been downloaded before reporting a failure.
                    //
                    // Fetching the detail needs the network, so with none the page showed an
                    // error and an empty episode list even where every episode on it was
                    // already on disk. Rebuilt from the registry instead, which is enough to
                    // list and play them - it holds the title, the poster and one entry per
                    // downloaded episode.
                    val offline = offlineDetail()
                    if (offline != null) {
                        _uiState.value = _uiState.value.copy(
                            isLoading = false,
                            detail = offline,
                            errorMessage = null,
                        )
                        return@onFailure
                    }

                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        errorMessage = error.friendlyMessage(),
                        verificationRequest = error.cloudflareRequest(),
                    )
                }
        }
    }

    /**
     * The page to show when the source cannot be reached.
     *
     * Prefers the copy saved when a download started, which is the real page: description,
     * genres, artwork and every episode, not just the downloaded ones. Falls back to
     * reconstructing one from the download registry, which is all that was available for
     * anything downloaded before pages were cached.
     *
     * Returns null when neither exists, so the real error is reported rather than an empty page.
     */
    private suspend fun offlineDetail(): AnimeDetail? =
        store.offlineDetail(sourceId, animeUrl)?.toDetail() ?: registryDetail()

    /**
     * A detail assembled from downloaded episodes, for when no page was cached.
     *
     * Deliberately sparse. There is no overview, no artwork beyond the poster already stored
     * and no season structure, because none of that was kept - only what a download needs to be
     * listed and opened. Returns null when nothing has been downloaded for this title, so the
     * real error is reported rather than an empty page.
     */
    private suspend fun registryDetail(): AnimeDetail? {
        val entries = store.currentDownloads()
            .filter { it.sourceId == sourceId && it.animeUrl == animeUrl && it.isComplete }
            .sortedBy { it.episodeNumber }
        if (entries.isEmpty()) return null

        val first = entries.first()
        return AnimeDetail(
            sourceId = sourceId,
            url = animeUrl,
            title = first.title,
            posterUrl = first.posterUrl,
            sourceName = first.sourceName,
            description = "",
            author = null,
            artist = null,
            genres = emptyList(),
            // Unknown rather than guessed: nothing about a download says whether the show
            // has finished airing.
            status = AnimeStatus.UNKNOWN,
            episodes = entries.map { entry ->
                EpisodeEntry(
                    url = entry.episodeUrl,
                    name = entry.episodeName,
                    number = entry.episodeNumber,
                    dateUpload = 0L,
                    scanlator = null,
                )
            },
        )
    }

    /** Keeps the action row honest as the user watches or saves elsewhere. */
    private fun observeStoredState() {
        val key = "$sourceId::$animeUrl"

        viewModelScope.launch {
            store.watchlist.collect { list ->
                _uiState.value = _uiState.value.copy(
                    inWatchlist = list.any { it.key == key },
                )
            }
        }
        viewModelScope.launch {
            store.history.collect { entries ->
                _uiState.value = _uiState.value.copy(
                    history = entries.firstOrNull { it.key == key },
                )
            }
        }
    }

    fun toggleWatchlist() {
        val detail = _uiState.value.detail ?: return
        viewModelScope.launch {
            store.toggleWatchlist(
                WatchlistEntry(
                    sourceId = detail.sourceId,
                    animeUrl = detail.url,
                    title = detail.title,
                    posterUrl = detail.posterUrl,
                    sourceName = detail.sourceName,
                    addedAt = System.currentTimeMillis(),
                ),
            )
        }
    }

    /** Marks the whole title watched, or clears its history entirely. */
    fun toggleWatched() {
        val detail = _uiState.value.detail ?: return
        val existing = _uiState.value.history

        viewModelScope.launch {
            if (existing != null && existing.isFinished) {
                store.removeHistory(existing.key)
                return@launch
            }

            val last = detail.episodes.lastOrNull() ?: return@launch
            store.saveHistory(
                WatchHistoryEntry(
                    sourceId = detail.sourceId,
                    animeUrl = detail.url,
                    title = detail.title,
                    posterUrl = detail.posterUrl,
                    sourceName = detail.sourceName,
                    episodeUrl = last.url,
                    episodeName = last.displayName,
                    episodeNumber = last.number,
                    progress = 1f,
                    updatedAt = System.currentTimeMillis(),
                ),
            )
        }
    }

    /**
     * Trailers, availability, reviews and tags.
     *
     * After the page rather than with it: the episode list is what the user opened this for,
     * and it should not wait on a trailer list. The sections appear as the data arrives.
     *
     * The country is resolved from the network, not the device locale: a locale reflects the
     * language the user picked, so an English-language phone in Manila reports US and would
     * show the wrong catalogue. TMDB carries 129 countries and they differ substantially -
     * one PH provider against seven for US on the same title.
     */
    private fun loadExtras(detail: AnimeDetail) {
        extrasJob?.cancel()
        if (repository.isShortReelsSource(detail.sourceId, detail.sourceName)) return
        if (detail.tmdbId == null) return

        extrasJob = viewModelScope.launch {
            val extras = repository.extras(
                detail = detail,
                country = countryResolver.country(),
            )
            // Guarded: the user may have navigated on, or a reload may have replaced the
            // detail with a different title, while this was in flight.
            if (_uiState.value.detail?.key != detail.key) return@launch
            _uiState.value = _uiState.value.copy(
                detail = _uiState.value.detail?.copy(extras = extras),
            )

            // Second pass, on the same job so navigating away cancels it. External
            // scores come from a different service than everything above, and most
            // titles have none, so the sections that did arrive are shown first
            // rather than made to wait on a lookup that often adds nothing.
            val withRatings = repository.withRatings(
                detail = detail,
                extras = extras,
            )
            if (withRatings.ratings.isEmpty()) return@launch
            if (_uiState.value.detail?.key != detail.key) return@launch
            _uiState.value = _uiState.value.copy(
                detail = _uiState.value.detail?.copy(extras = withRatings),
            )
        }
    }

    /**
     * Resolves the hero trailer, when the setting allows one.
     *
     * Read once here rather than collected: the hero is built when the page opens,
     * and a trailer appearing because a setting changed in another screen mid-visit
     * would be a surprise rather than a feature.
     *
     * Its own job so it cancels with navigation, and separate from [loadExtras]
     * because it is a different service - a slow trailer lookup must not delay the
     * provider list, and a slow extras call must not delay the hero.
     */
    private val failedTrailerUrls = LinkedHashSet<String>()

    private fun loadTrailer(detail: AnimeDetail) {
        trailerJob?.cancel()
        failedTrailerUrls.clear()
        if (repository.isShortReelsSource(detail.sourceId, detail.sourceName)) return
        if (detail.tmdbId == null) return

        trailerJob = viewModelScope.launch {
            // Both read from the same snapshot, so the button flag cannot disagree with
            // the trailer it belongs to.
            val settings = store.currentSettings()
            if (!settings.autoplayTrailers) return@launch

            val trailer = repository.trailer(detail)
                ?: return@launch

            // Guarded like the others: the user may have navigated on, or a reload
            // replaced the detail with a different title, while this was in flight.
            if (_uiState.value.detail?.key != detail.key) return@launch
            _uiState.value = _uiState.value.copy(
                trailer = trailer,
                trailerMuteButton = settings.trailerMuteButton,
            )
        }
    }

    /**
     * Called when ExoPlayer fails to play the resolved trailer URL (e.g. expired signed link
     * or CDN timeout): excludes the failed URL and asks [FallbackTrailers] for the next provider
     * (e.g. failing over from WeCollege MP4 to YouTube HLS).
     */
    fun onTrailerPlaybackError(failedUrl: String) {
        val detail = _uiState.value.detail ?: return
        if (failedUrl.isBlank()) return
        if (!failedTrailerUrls.add(failedUrl)) return
        if (failedTrailerUrls.size > MAX_TRAILER_FAILOVERS) {
            _uiState.value = _uiState.value.copy(trailer = null)
            return
        }

        val excludedSnapshot = failedTrailerUrls.toSet()
        _uiState.value = _uiState.value.copy(trailer = null)
        trailerJob?.cancel()
        trailerJob = viewModelScope.launch {
            val fallback = repository.trailer(detail, excludedUrls = excludedSnapshot)
            if (_uiState.value.detail?.key != detail.key) return@launch
            _uiState.value = _uiState.value.copy(trailer = fallback)
        }
    }

    private fun loadSoundtrack(detail: AnimeDetail) {
        soundtrackJob?.cancel()
        if (repository.isShortReelsSource(detail.sourceId, detail.sourceName)) return
        val title = detail.title.trim()
        if (title.isEmpty()) return

        soundtrackJob = viewModelScope.launch {
            val tracks = repository.soundtrack(title)
            if (_uiState.value.detail?.key != detail.key) return@launch
            _uiState.value = _uiState.value.copy(soundtrack = tracks)
        }
    }

    private fun loadSuggestions(detail: AnimeDetail) {
        suggestionsJob?.cancel()
        _uiState.value = _uiState.value.copy(suggestionsLoading = true)

        suggestionsJob = viewModelScope.launch {
            val found = repository.suggestions(
                sourceId = detail.sourceId,
                animeUrl = detail.url,
                title = detail.title,
            )
            _uiState.value = _uiState.value.copy(
                suggestions = found,
                suggestionsLoading = false,
            )
        }
    }

    fun retry() = load()

    // ------------------------------------------------------------ downloads

    /**
     * Resolves the streams for [episode] and opens the quality prompt.
     *
     * The same call the player makes, and just as slow - the source resolves every server
     * inside one opaque request - so the prompt opens on a spinner rather than after one.
     */
    fun requestDownload(episode: EpisodeEntry) {
        if (_uiState.value.isShortReels) {
            val detail = _uiState.value.detail ?: return
            downloads.enqueueShortReels(detail, listOf(episode))
            return
        }
        resolveStreamsForPicker(episode = episode, batchEpisodeUrls = emptyList())
    }

    /**
     * Opens the episode-checkbox selection step for multi-episode series downloads (triggered
     * from the download button beside Play/Resume), pre-selecting episodes not yet downloaded.
     */
    fun requestBatchDownload() {
        val detail = _uiState.value.detail ?: return
        if (detail.episodes.isEmpty()) return
        if (detail.isMovie || detail.episodes.size <= 1) {
            requestDownload(detail.episodes.first())
            return
        }
        downloadResolveJob?.cancel()
        downloadVerifyJobs.values.forEach(Job::cancel)
        downloadVerifyJobs.clear()
        verifiedDownloadStreams.clear()

        val status = downloadStatus.value
        val nowMs = System.currentTimeMillis()
        val defaultSelected = detail.episodes
            .filter { ep ->
                val state = status[ep.url]?.state
                val undownloaded = state == null || state == DownloadState.FAILED
                undownloaded && !ep.isNotYetAired(nowMs)
            }
            .map { it.url }
            .toSet()

        _picker.value = DownloadPickerState.SelectEpisodes(
            episodes = detail.episodes,
            selectedUrls = defaultSelected,
            isShortReels = _uiState.value.isShortReels,
        )
    }

    fun toggleBatchEpisode(episodeUrl: String) {
        val current = _picker.value as? DownloadPickerState.SelectEpisodes ?: return
        val next = if (episodeUrl in current.selectedUrls) {
            current.selectedUrls - episodeUrl
        } else {
            current.selectedUrls + episodeUrl
        }
        _picker.value = current.copy(selectedUrls = next)
    }

    fun setBatchEpisodeSelection(urls: Set<String>) {
        val current = _picker.value as? DownloadPickerState.SelectEpisodes ?: return
        _picker.value = current.copy(selectedUrls = urls)
    }

    fun proceedBatchSelection() {
        val current = _picker.value as? DownloadPickerState.SelectEpisodes ?: return
        val detail = _uiState.value.detail ?: return
        val selected = detail.episodes.filter { it.url in current.selectedUrls }
        if (selected.isEmpty()) return

        if (current.isShortReels) {
            downloads.enqueueShortReels(detail, selected)
            _picker.value = DownloadPickerState.Hidden
            return
        }

        if (selected.size == 1) {
            resolveStreamsForPicker(episode = selected.first(), batchEpisodeUrls = emptyList())
            return
        }

        resolveStreamsForPicker(
            episode = selected.first(),
            batchEpisodeUrls = selected.map { it.url },
        )
    }

    private fun resolveStreamsForPicker(
        episode: EpisodeEntry,
        batchEpisodeUrls: List<String>,
    ) {
        downloadResolveJob?.cancel()
        downloadVerifyJobs.values.forEach(Job::cancel)
        downloadVerifyJobs.clear()
        verifiedDownloadStreams.clear()
        _picker.value = DownloadPickerState.Resolving(
            episodeUrl = episode.url,
            batchEpisodeUrls = batchEpisodeUrls,
        )

        downloadResolveJob = viewModelScope.launch {
            repository.streamBatchesFlow(sourceId, episode.url).collect { result ->
                result
                    .onSuccess { batch ->
                        val pending = _picker.value
                        val episodeUrl = when (pending) {
                            is DownloadPickerState.Resolving -> pending.episodeUrl
                            is DownloadPickerState.Ready -> pending.episodeUrl
                            else -> null
                        }
                        if (episodeUrl != episode.url) return@onSuccess

                        val verified = verifiedDownloadStreams.values.flatten()
                        val mergedStreams = if (verified.isEmpty()) {
                            batch.streams
                        } else {
                            (batch.streams + verified).distinctBy { it.url }
                        }
                        val pendingVerifications = batch.verificationServers.filterNot {
                            it.server in verifiedDownloadStreams
                        }
                        val verifyingNow = (pending as? DownloadPickerState.Ready)
                            ?.verifyingServers
                            .orEmpty()

                        _picker.value = if (mergedStreams.isEmpty() && pendingVerifications.isEmpty()) {
                            DownloadPickerState.Failed(
                                message = NO_STREAMS,
                                episodeUrl = episode.url,
                                batchEpisodeUrls = batchEpisodeUrls,
                            )
                        } else {
                            DownloadPickerState.Ready(
                                episodeUrl = episode.url,
                                episodeLabel = episode.displayName,
                                streams = mergedStreams,
                                offerWatchlist = !_uiState.value.inWatchlist,
                                addToWatchlist = (pending as? DownloadPickerState.Ready)
                                    ?.addToWatchlist
                                    ?: !_uiState.value.inWatchlist,
                                isLoadingMore = true,
                                verificationServers = pendingVerifications,
                                verifyingServers = verifyingNow,
                                batchEpisodeUrls = batchEpisodeUrls,
                            )
                        }
                    }
                    .onFailure { error ->
                        if (_picker.value !is DownloadPickerState.Ready) {
                            _picker.value = DownloadPickerState.Failed(
                                message = error.friendlyMessage(),
                                episodeUrl = episode.url,
                                verificationRequest = error.cloudflareRequest(),
                                batchEpisodeUrls = batchEpisodeUrls,
                            )
                        }
                    }
            }

            (_picker.value as? DownloadPickerState.Ready)
                ?.takeIf { it.episodeUrl == episode.url }
                ?.let { _picker.value = it.copy(isLoadingMore = false) }
        }
    }

    /** Re-queries a single server after the user completes Cloudflare verification in WebView. */
    fun retryDownloadServerVerification(server: String) {
        val current = _picker.value as? DownloadPickerState.Ready ?: return
        val episodeUrl = current.episodeUrl
        downloadVerifyJobs.remove(server)?.cancel()
        _picker.value = current.copy(verifyingServers = current.verifyingServers + server)

        downloadVerifyJobs[server] = viewModelScope.launch {
            val result = repository.streamsForServer(sourceId, episodeUrl, server)
            val latest = _picker.value as? DownloadPickerState.Ready ?: return@launch
            if (latest.episodeUrl != episodeUrl) return@launch

            result
                .onSuccess { newStreams ->
                    verifiedDownloadStreams[server] = newStreams
                    val merged = if (newStreams.isEmpty()) {
                        latest.streams
                    } else {
                        (latest.streams + newStreams).distinctBy { it.url }
                    }
                    val remaining = latest.verificationServers.filterNot {
                        it.server.equals(server, ignoreCase = true)
                    }
                    _picker.value = latest.copy(
                        streams = merged,
                        verificationServers = remaining,
                        verifyingServers = latest.verifyingServers - server,
                    )
                }
                .onFailure { error ->
                    val updatedRequest = error.cloudflareRequest()
                    val updated = if (updatedRequest != null) {
                        val exists = latest.verificationServers.any {
                            it.server.equals(server, ignoreCase = true)
                        }
                        if (exists) {
                            latest.verificationServers.map {
                                if (it.server.equals(server, ignoreCase = true)) {
                                    it.copy(request = updatedRequest)
                                } else {
                                    it
                                }
                            }
                        } else {
                            latest.verificationServers + ServerVerification(server, updatedRequest)
                        }
                    } else {
                        latest.verificationServers
                    }
                    _picker.value = latest.copy(
                        verificationServers = updated,
                        verifyingServers = latest.verifyingServers - server,
                    )
                }
        }
    }

    /** Re-runs stream resolution after manual verification on a Failed download modal. */
    fun retryFailedDownload() {
        val failed = _picker.value as? DownloadPickerState.Failed ?: return
        val episode = _uiState.value.detail?.episodes
            ?.firstOrNull { it.url == failed.episodeUrl }
            ?: return
        resolveStreamsForPicker(episode = episode, batchEpisodeUrls = failed.batchEpisodeUrls)
    }

    fun cancelBatchDownload() {
        batchDownloads?.cancel("$sourceId::$animeUrl")
    }

    fun dismissBatchDownloadStatus() {
        batchDownloads?.dismissStatus("$sourceId::$animeUrl")
    }

    fun requestSeriesDownload() {
        if (!_uiState.value.isShortReels) return
        val detail = _uiState.value.detail ?: return
        downloads.enqueueShortReels(detail, detail.episodes)
    }

    fun cancelAutomaticDownloads() = downloads.cancelShortReelsQueue("$sourceId::$animeUrl")

    /** Records the opt-out without disturbing the step the picker is on. */
    fun setDownloadWatchlist(add: Boolean) {
        _picker.value = when (val current = _picker.value) {
            is DownloadPickerState.Ready -> current.copy(addToWatchlist = add)
            is DownloadPickerState.FindingSubtitles -> current.copy(addToWatchlist = add)
            is DownloadPickerState.SubtitleChoice -> current.copy(addToWatchlist = add)
            else -> return
        }
    }

    /**
     * Handles a chosen server.
     *
     * Always moves on to the subtitle step, even when the stream carries its own tracks. Those
     * are saved either way, but skipping the step meant a stream supplying a single subtitle in
     * a language the viewer does not read downloaded silently with no way to add one - which
     * read as the picker offering nothing at all. The step now lists what is already included
     * and offers to add to it.
     */
    fun confirmDownload(stream: StreamOption) {
        val pending = _picker.value as? DownloadPickerState.Ready ?: return

        if (pending.isBatch) {
            val detail = _uiState.value.detail ?: return
            val selectedSet = pending.batchEpisodeUrls.toSet()
            val selectedEpisodes = detail.episodes.filter { it.url in selectedSet }
            if (selectedEpisodes.isEmpty()) {
                _picker.value = DownloadPickerState.Hidden
                return
            }

            downloadResolveJob?.cancel()
            downloadVerifyJobs.values.forEach(Job::cancel)
            downloadVerifyJobs.clear()

            if (pending.addToWatchlist && !_uiState.value.inWatchlist) {
                viewModelScope.launch {
                    store.toggleWatchlist(
                        WatchlistEntry(
                            sourceId = detail.sourceId,
                            animeUrl = detail.url,
                            title = detail.title,
                            posterUrl = detail.posterUrl,
                            sourceName = detail.sourceName,
                            addedAt = System.currentTimeMillis(),
                        ),
                    )
                }
            }

            val coordinator = batchDownloads
            if (coordinator != null) {
                coordinator.enqueueBatch(
                    detail = detail,
                    episodes = selectedEpisodes,
                    anchorEpisodeUrl = pending.episodeUrl,
                    chosenStream = stream,
                )
            } else {
                startDownload(pending.episodeUrl, stream, null, false)
            }
            _picker.value = DownloadPickerState.Hidden
            return
        }

        _picker.value = DownloadPickerState.FindingSubtitles(
            episodeUrl = pending.episodeUrl,
            stream = stream,
            addToWatchlist = pending.addToWatchlist,
        )

        downloadResolveJob?.cancel()
        downloadResolveJob = viewModelScope.launch {
            val results = findSubtitles(pending.episodeUrl)

            // Dropped if the prompt moved on while the search was in flight, so a late result
            // cannot reopen a step the user has already left.
            val current = _picker.value
            if (current !is DownloadPickerState.FindingSubtitles ||
                current.episodeUrl != pending.episodeUrl
            ) {
                return@launch
            }

            _picker.value = DownloadPickerState.SubtitleChoice(
                episodeUrl = pending.episodeUrl,
                stream = stream,
                results = results,
                addToWatchlist = current.addToWatchlist,
            )
        }
    }

    /** Downloads the video with the chosen subtitle alongside it. */
    fun confirmDownloadWithSubtitle(result: SubtitleResult) {
        val pending = _picker.value as? DownloadPickerState.SubtitleChoice ?: return
        startDownload(pending.episodeUrl, pending.stream, result, pending.addToWatchlist)
    }

    /** Downloads the video on its own. */
    fun confirmDownloadWithoutSubtitle() {
        val pending = _picker.value as? DownloadPickerState.SubtitleChoice ?: return
        startDownload(pending.episodeUrl, pending.stream, null, pending.addToWatchlist)
    }

    private fun startDownload(
        episodeUrl: String,
        stream: StreamOption,
        subtitle: SubtitleResult?,
        addToWatchlist: Boolean = false,
    ) {
        val detail = _uiState.value.detail ?: return
        val episode = detail.episodes.firstOrNull { it.url == episodeUrl } ?: return

        downloads.enqueue(
            sourceId = sourceId,
            animeUrl = animeUrl,
            title = detail.title,
            posterUrl = detail.posterUrl,
            sourceName = detail.sourceName,
            episode = episode,
            stream = stream,
            subtitle = subtitle,
            // Cached so the show can still be opened with the network off. Without it a
            // downloaded episode played but its own page failed to load, which made the
            // library look broken in exactly the situation downloads exist for.
            detail = detail,
        )

        // Checked against the store rather than trusting the flag alone: the list can have
        // changed since the prompt opened, and toggle would then remove what is already there.
        if (addToWatchlist && !_uiState.value.inWatchlist) {
            viewModelScope.launch {
                store.toggleWatchlist(
                    WatchlistEntry(
                        sourceId = detail.sourceId,
                        animeUrl = detail.url,
                        title = detail.title,
                        posterUrl = detail.posterUrl,
                        sourceName = detail.sourceName,
                        addedAt = System.currentTimeMillis(),
                    ),
                )
            }
        }

        _picker.value = DownloadPickerState.Hidden
    }

    /**
     * Searches for subtitles for one episode.
     *
     * Empty for anything that cannot be searched - no IMDb or TMDB match, a provider that is
     * down - which the prompt reports as "none found" and still offers the download.
     */
    private suspend fun findSubtitles(episodeUrl: String): List<SubtitleResult> {
        val detail = _uiState.value.detail ?: return emptyList()
        val episode = detail.episodes.firstOrNull { it.url == episodeUrl } ?: return emptyList()

        // Built through the shared helper so this cannot drift from the player's own search
        // again. It used to read the stored language raw, which returned nothing whenever the
        // preference held a track label rather than a code - the player normalised it and
        // found results for the very same episode.
        if (repository.isShortReelsSource(detail.sourceId, detail.sourceName)) return emptyList()
        val query = SubtitleQuery.forEpisode(
            imdbId = detail.imdbId,
            tmdbId = detail.tmdbId,
            title = detail.title,
            isMovie = detail.isMovie,
            season = episode.season,
            episodeNumber = episode.number,
            storedLanguage = store.currentSettings().subtitleLanguage,
        ) ?: return emptyList()

        return runCatching { subtitleRepository.search(query) }.getOrDefault(emptyList())
    }

    fun dismissDownloadPicker() {
        downloadResolveJob?.cancel()
        downloadVerifyJobs.values.forEach(Job::cancel)
        downloadVerifyJobs.clear()
        verifiedDownloadStreams.clear()
        _picker.value = DownloadPickerState.Hidden
    }

    fun pauseDownload(episodeUrl: String) =
        downloads.pause(downloadKey(episodeUrl))

    fun resumeDownload(episodeUrl: String) =
        downloads.resume(downloadKey(episodeUrl))

    fun deleteDownload(episodeUrl: String) =
        downloads.remove(downloadKey(episodeUrl))

    private fun downloadKey(episodeUrl: String) = "$sourceId::$animeUrl::$episodeUrl"

    companion object {
        fun factory(
            repository: AnimeRepository,
            store: WatchBoxStore,
            countryResolver: CountryResolver,
            downloads: DownloadController,
            downloadStorage: DownloadStorage,
            subtitleRepository: SubtitleRepository,
            sourceId: Long,
            animeUrl: String,
            batchDownloads: BatchDownloadCoordinator? = null,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                DetailViewModel(
                    repository,
                    store,
                    countryResolver,
                    downloads,
                    downloadStorage,
                    subtitleRepository,
                    sourceId,
                    animeUrl,
                    batchDownloads,
                ) as T
        }
    }
}

/** Shown when a source resolves but offers nothing downloadable. */
private const val NO_STREAMS = "This source returned no downloadable streams."

/** Maximum automatic ExoPlayer playback-error failovers per Detail screen visit. */
private const val MAX_TRAILER_FAILOVERS = 3
