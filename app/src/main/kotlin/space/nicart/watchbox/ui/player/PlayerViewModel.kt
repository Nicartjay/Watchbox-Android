package space.nicart.watchbox.ui.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import space.nicart.watchbox.data.local.WatchBoxStore
import space.nicart.watchbox.data.local.WatchHistoryEntry
import space.nicart.watchbox.domain.AnimeDetail
import space.nicart.watchbox.domain.AnimeRepository
import space.nicart.watchbox.domain.EpisodeEntry
import space.nicart.watchbox.domain.ServerVerification
import space.nicart.watchbox.data.remote.SubtitleQuery
import space.nicart.watchbox.data.remote.SubtitleResult
import space.nicart.watchbox.domain.StreamOption
import space.nicart.watchbox.domain.SubtitleOption
import space.nicart.watchbox.data.remote.SkipInterval
import space.nicart.watchbox.domain.SkipRepository
import space.nicart.watchbox.domain.SubtitleGroup
import space.nicart.watchbox.domain.SubtitleRepository
import androidx.media3.common.util.UnstableApi
import space.nicart.watchbox.download.DownloadEngine
import space.nicart.watchbox.data.local.DownloadEntry
import space.nicart.watchbox.data.local.DownloadedSubtitle
import space.nicart.watchbox.extension.isShortReelsProvider
import eu.kanade.tachiyomi.network.interceptor.cloudflareRequest
import okhttp3.Request

/**
 * The online subtitle search, as a state machine.
 *
 * Modelled explicitly because every state needs its own UI: a spinner, a list, an explanation
 * of why there is nothing, and a note that the title cannot be searched at all. Collapsing
 * these into a nullable list plus a boolean loses the difference between "found nothing" and
 * "never asked", which are not the same message.
 */
sealed interface SubtitleSearchState {
    data object Idle : SubtitleSearchState

    /**
     * A subtitle was downloaded and turned on.
     *
     * Distinct from [Idle] so the player can close the panel on success without also closing it
     * the moment it opens - the search starts from Idle, and "nothing has happened yet" and
     * "the thing you asked for worked" have to be different states to act on.
     */
    data object Applied : SubtitleSearchState
    data object Searching : SubtitleSearchState

    /**
     * What each provider found, kept apart rather than merged.
     *
     * The catalogues overlap heavily - the same file appears in several under different release
     * names - so a flat list fills with near-duplicates that have to be downloaded one at a time
     * to tell apart. Sections also show plainly which catalogue a row came from, which is the
     * only way to learn that one of them suits your releases.
     */
    data class Results(val groups: List<SubtitleGroup>) : SubtitleSearchState {
        /** Every result across every group, for anything that just needs to look one up. */
        val all: List<SubtitleResult> get() = groups.flatMap { it.results }
    }

    /**
     * Downloading a chosen result.
     *
     * Carries the list it was chosen from as well as the [id] of the chosen row, so the panel
     * can keep showing the results with a spinner on one of them. Without the list the panel
     * would have to blank itself mid-download and hide what the user had just picked.
     */
    data class Downloading(val id: String, val previous: List<SubtitleGroup>) : SubtitleSearchState
    data object Empty : SubtitleSearchState

    /** The title has no id either provider can search by, so there is nothing to try. */
    data object Unsupported : SubtitleSearchState
    data object Failed : SubtitleSearchState
}

/** Aspect-ratio modes, cycled by the player's aspect button. */
enum class AspectMode(val label: String) {
    FIT("Fit"),
    FILL("Fill"),
    ZOOM("Zoom"),
    ;

    fun next(): AspectMode = entries[(ordinal + 1) % entries.size]
}

data class PlayerUiState(
    /** Known before stream resolution, so Arvin playback never opens in landscape first. */
    val sourceIsShortReels: Boolean = false,
    val isResolving: Boolean = true,
    /**
     * True while more streams may still arrive for a stream set already being played.
     *
     * Distinct from [isResolving], which means "nothing is playable yet" and blanks the screen
     * behind a spinner. A source that reports its backends as it finds them is playable long
     * before it is finished, so this marks the picker as incomplete without hiding the video
     * that is already running.
     */
    val isLoadingMoreStreams: Boolean = false,
    /**
     * How long the current resolve has been running, in seconds.
     *
     * Drives the wording under the spinner. The source resolves every server
     * inside one opaque call - the extension API exposes no per-server progress -
     * so this cannot claim to know which server is being tried. What it can
     * honestly say is that the work is still going and roughly how long for,
     * which is what a bare spinner fails to convey.
     */
    val resolveSeconds: Int = 0,
    val detail: AnimeDetail? = null,
    val episode: EpisodeEntry? = null,
    val streams: List<StreamOption> = emptyList(),
    /** Servers blocked behind Cloudflare that can be opened in WebView for manual verification. */
    val verificationServers: List<ServerVerification> = emptyList(),
    /** Servers currently being re-resolved right after the user returned from WebView. */
    val verifyingServers: Set<String> = emptySet(),
    val selectedStream: StreamOption? = null,
    val selectedSubtitleIndex: Int = -1,
    val subtitlePreference: SubtitlePreference = SubtitlePreference(),
    val embeddedSubtitleTracks: List<EmbeddedSubtitleTrack> = emptyList(),
    val selectedEmbeddedSubtitleIndex: Int = -1,
    val resumeMs: Long = 0L,
    val speed: Float = 1f,
    val aspectMode: AspectMode = AspectMode.FIT,
    val locked: Boolean = false,
    val autoPlayNext: Boolean = true,
    /** Keep playing when the app is backgrounded; off by default. */
    val backgroundPlayback: Boolean = false,
    /** Audio loudness normalizer (dynamic range compression + limiter) for balanced dialogue. */
    val normalizeAudio: Boolean = false,
    val errorMessage: String? = null,
    val verificationRequest: Request? = null,
    /**
     * Subtitles fetched online, appended after the ones the source supplied.
     *
     * Held here rather than folded into [selectedStream] so switching quality does not discard
     * them: the stream is replaced wholesale on a quality change, and a subtitle the user went
     * looking for should outlive that.
     */
    val externalSubtitles: List<SubtitleOption> = emptyList(),
    /**
     * Cache key for a downloaded episode, or null when streaming.
     *
     * Handed to the media item so the cache can find bytes written under a URL that has since
     * expired. Null means the URL is live and the default URL keying is correct.
     */
    val offlineCacheKey: String? = null,
    val subtitleSearch: SubtitleSearchState = SubtitleSearchState.Idle,
    /**
     * Opening/ending intervals for this episode, empty when none are known.
     *
     * Only anime with a TMDB-to-MAL mapping has any, so empty is the ordinary case rather than
     * a failure - see [SkipRepository].
     */
    val skipIntervals: List<SkipInterval> = emptyList(),
    /**
     * Subtitle timing correction in milliseconds; positive delays the subtitles.
     *
     * Seeded from the persisted setting and adjustable mid-playback, because a desync is
     * only noticeable once something is being watched.
     */
    val subtitleOffsetMs: Long = 0L,
    /**
     * Preferred embedded-audio language as an ISO 639 code, or empty for no preference.
     *
     * Carries across episodes and files: a viewer who picks the English track of a dual-audio
     * release means it for the next episode too, and only a language survives that jump
     * because track order differs between releases.
     */
    val audioLanguage: String = "",
    /** In-progress two-tap sync measurement, idle when nothing has been marked. */
    val syncCalibration: SyncCalibration = SyncCalibration(),
    /**
     * Cues for the selected subtitle, loaded only to support a timing offset.
     *
     * Empty when no offset is set, when the format cannot be parsed, or when the track is
     * embedded in the stream - in all of which cases the player's own rendering is used.
     */
    val offsetCues: List<SubtitleCue> = emptyList(),
) {
    /** The saved detail also identifies downloads whose extension has been removed. */
    val isShortReels: Boolean
        get() = sourceIsShortReels || isShortReelsProvider(detail?.sourceName.orEmpty())

    /**
     * True when the selected subtitle cannot be shifted earlier, only later.
     *
     * A track with no URL is embedded in the stream, so there is no file to parse and the
     * only way to move it is to hold the decoder's own cues back. That serves a delay but
     * cannot surface a line before the decoder has emitted it, so a negative correction is
     * impossible for these - a real limit of the format rather than a missing feature.
     */
    val subtitleIsEmbedded: Boolean
        get() = selectedEmbeddedSubtitleIndex >= 0 ||
            (selectedSubtitleIndex >= 0 &&
                subtitles.getOrNull(selectedSubtitleIndex)?.url.isNullOrBlank())

    val title: String get() = detail?.title.orEmpty()

    val episodeLabel: String? get() = episode?.displayName

    /**
     * Every selectable subtitle: the source's own, then anything fetched online.
     *
     * Order matters and is relied on by [selectedSubtitleIndex] - appending keeps existing
     * indices valid, so adding a track cannot silently change which one is playing.
     */
    val subtitles: List<SubtitleOption>
        get() = selectedStream?.subtitles.orEmpty() + externalSubtitles

    val episodes: List<EpisodeEntry> get() = detail?.episodes.orEmpty()

    private val episodeIndex: Int
        get() = episodes.indexOfFirst { it.url == episode?.url }

    val hasNextEpisode: Boolean
        get() = episodeIndex >= 0 && episodeIndex < episodes.lastIndex

    val hasPreviousEpisode: Boolean get() = episodeIndex > 0

    val nextEpisode: EpisodeEntry?
        get() = episodes.getOrNull(episodeIndex + 1).takeIf { episodeIndex >= 0 }

    val previousEpisode: EpisodeEntry?
        get() = if (episodeIndex > 0) episodes[episodeIndex - 1] else null
}

/**
 * Player state holder.
 *
 * Owns stream resolution, track selection, episode navigation and the throttled
 * history writes; the Compose layer only renders state and forwards intents.
 *
 * Resolution is deliberately per-episode rather than cached: the URLs extensions
 * return are usually signed and short-lived, so reusing an old one across an
 * episode change tends to 403.
 */
@UnstableApi
class PlayerViewModel(
    private val repository: AnimeRepository,
    private val subtitles: SubtitleRepository,
    private val skips: SkipRepository,
    private val store: WatchBoxStore,
    private val downloadEngine: DownloadEngine,
    private val sourceId: Long,
    private val animeUrl: String,
    private val initialEpisodeUrl: String,
    initialResumeMs: Long,
    savedSourceName: String = "",
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        PlayerUiState(
            resumeMs = initialResumeMs,
            sourceIsShortReels = repository.isShortReelsSource(sourceId, savedSourceName),
        ),
    )
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    private var resolveJob: Job? = null
    private var preferredServerWaitJob: Job? = null
    private val verifyJobs = mutableMapOf<String, Job>()
    private val verifiedServerStreams = mutableMapOf<String, List<StreamOption>>()
    private var episodeJob: Job? = null
    private var autoNextJob: Job? = null

    /** Sticky server & dub carried across episode switches during a playback session. */
    private var preferredServer: String? = null
    private var preferredDub: String? = null

    /** Background next-episode stream preload state triggered near the end of an episode. */
    private data class PreloadedEpisode(
        val episodeUrl: String,
        val streams: List<StreamOption>,
        val verificationServers: List<ServerVerification>,
        val isComplete: Boolean,
    )

    private var preloadJob: Job? = null
    private var preloadedForUrl: String? = null
    @Volatile
    private var preloadedEpisode: PreloadedEpisode? = null

    /** Elapsed-time ticker for the resolve, cancelled with it. */
    private var resolveTicker: Job? = null
    private var cuesJob: Job? = null

    /**
     * The subtitle URL whose cues are loaded or loading.
     *
     * Guards against refetching: the cue list depends on which subtitle is selected, not on
     * the offset value, so adjusting the offset must not restart the load.
     */
    private var cuesLoadedFor: String? = null
    private var subtitleJob: Job? = null
    private var downloadJob: Job? = null
    private var skipJob: Job? = null
    private var lastHistoryWrite = 0L

    /**
     * The user's preferred subtitle language, cached from settings.
     *
     * Kept as a field because the search runs from a click and cannot suspend to read the
     * store first. Refreshed whenever a selection writes it back, so it stays current without
     * observing the whole settings flow.
     */
    private var subtitleLanguage: String = DEFAULT_SUBTITLE_LANGUAGE

    init {
        viewModelScope.launch {
            val settings = store.currentSettings()

            // Repaired on read, not just on write.
            //
            // Earlier builds stored a source's own track label here - "English",
            // "Portuguese (Brazil)" - and that value is what every online search was built
            // from, so a device carrying one would stay broken however the write path is
            // fixed. Reducing it to a code here heals it in place; "off" is passed through
            // because it is a state rather than a language.
            val stored = settings.subtitleLanguage
            subtitleLanguage = when {
                stored.equals("off", ignoreCase = true) -> stored
                else -> SubtitleQuery.normaliseLanguage(stored)
            }

            // Written back only when it actually changed, so this costs nothing on a device
            // that was never affected.
            if (subtitleLanguage != stored) {
                store.setSubtitleLanguage(subtitleLanguage)
            }
            _uiState.value = _uiState.value.copy(
                autoPlayNext = settings.autoPlayNext,
                backgroundPlayback = settings.backgroundPlayback,
                normalizeAudio = settings.normalizeAudio,
                subtitleOffsetMs = settings.subtitleOffsetMs,
                audioLanguage = settings.audioLanguage,
                subtitlePreference = SubtitlePreference(
                    enabled = !stored.equals("off", ignoreCase = true),
                    language = subtitleLanguage.takeUnless { it.equals("off", true) }.orEmpty(),
                ),
            )
            loadDetail()
        }
    }

    private suspend fun loadDetail() {
        // The downloaded copy first, before anything reaches the network.
        //
        // A download is meant to be watchable with the aeroplane on, and this is the point
        // where that either works or does not: loading the detail is a network call, so
        // resolving it first meant an offline episode failed before its own file was ever
        // considered. It also means an online viewer with a download plays it from disk rather
        // than paying for the stream a second time.
        val offline = offlineEntry()
        if (offline != null) {
            playOffline(offline)

            // The page saved when this was downloaded, before any network call. Without it the
            // title came from a detail that only ever arrived online, so an offline episode
            // played as "Untitled" - the name was on disk the whole time.
            store.offlineDetail(sourceId, animeUrl)?.toDetail()?.let { cached ->
                _uiState.value = _uiState.value.copy(
                    detail = cached,
                    episode = cached.episodes.firstOrNull { it.url == initialEpisodeUrl }
                        ?: _uiState.value.episode,
                )
            }

            // Still fetched, because episode navigation and the skip markers want the live
            // list - but it is no longer the only source of a title, so failing is survivable.
            repository.detail(sourceId, animeUrl).onSuccess { detail ->
                // The user may already have swiped to another downloaded episode
                // while the online refresh was running.
                val currentEpisodeUrl = _uiState.value.episode?.url ?: initialEpisodeUrl
                _uiState.value = _uiState.value.copy(
                    detail = detail,
                    episode = detail.episodes.firstOrNull { it.url == currentEpisodeUrl }
                        ?: _uiState.value.episode,
                )
            }
            return
        }

        repository.detail(sourceId, animeUrl)
            .onSuccess { detail ->
                val episode = detail.episodes.firstOrNull { it.url == initialEpisodeUrl }
                    ?: detail.episodes.firstOrNull()

                _uiState.value = _uiState.value.copy(detail = detail, episode = episode)

                if (episode == null) {
                    _uiState.value = _uiState.value.copy(
                        isResolving = false,
                        errorMessage = "This title has no episodes.",
                    )
                } else {
                    resolve(episode)
                }
            }
            .onFailure { error ->
                // A cached page still lets an episode be named and navigated, which matters for
                // a title whose other episodes are downloaded even when this one is not.
                val cached = store.offlineDetail(sourceId, animeUrl)?.toDetail()
                val episode = cached?.episodes?.firstOrNull { it.url == initialEpisodeUrl }
                    ?: cached?.episodes?.firstOrNull()

                if (cached != null && episode != null) {
                    _uiState.value = _uiState.value.copy(detail = cached, episode = episode)
                    resolve(episode)
                    return@onFailure
                }

                _uiState.value = _uiState.value.copy(
                    isResolving = false,
                    errorMessage = error.message ?: "Could not load this title.",
                    verificationRequest = error.cloudflareRequest(),
                )
            }
    }

    /** The completed download for the episode being opened, or null. */
    private suspend fun offlineEntry(): DownloadEntry? = offlineEntryFor(initialEpisodeUrl)

    /** The completed, present-on-disk download for [episodeUrl], or null. */
    private suspend fun offlineEntryFor(episodeUrl: String): DownloadEntry? {
        val entry = store.downloadFor(sourceId, animeUrl, episodeUrl) ?: return null
        if (!entry.isComplete) return null

        // The registry can outlive the bytes - a cleared cache, a pulled card, a file deleted by
        // hand - so what actually holds the download is checked too. Believing the registry alone
        // would offer something that is not there and fail with no way back to streaming.
        val present = if (entry.isRemuxed) {
            runCatching {
                java.io.File(java.net.URI(entry.downloadUri)).length() > 0
            }.getOrDefault(false)
        } else {
            downloadEngine.isDownloaded(entry.key)
        }
        if (!present) return null
        return entry
    }

    /**
     * Plays a downloaded episode from disk.
     *
     * No extension call and no resolve. The stream it builds carries the download's cache key
     * rather than a live URL, which is what lets the cache match bytes written under a URL that
     * has long since expired; the URI is only a placeholder for the cache to key against and is
     * never fetched while the download is complete.
     */
    private fun playOffline(entry: DownloadEntry) {
        val episode = EpisodeEntry(
            url = entry.episodeUrl,
            name = entry.episodeName,
            number = entry.episodeNumber,
            dateUpload = 0L,
            scanlator = null,
        )

        val stream = StreamOption(
            label = entry.streamLabel.ifBlank { OFFLINE_STREAM_LABEL },
            // The manifest URI for an adaptive stream, because that is what its cache entry is
            // keyed by and what names the segments inside it. Its signature expired long ago,
            // but it is never fetched: the request is served from the cache. A progressive
            // download is found by its key instead, so any URI would do and the episode URL is
            // used to keep isHls and isDash false for it.
            url = when {
                // A remuxed download is a plain file. Played from its own path, with no cache
                // and no manifest, which is the simplest of the three cases.
                entry.isRemuxed -> entry.downloadUri
                entry.isAdaptive -> entry.downloadUri
                else -> entry.episodeUrl
            },
            headers = emptyMap(),
            // Named by what it was downloaded as, which is the only thing that identifies it to
            // the viewer. The "Downloaded" note goes underneath as a secondary line rather than
            // into the name, so a release name is not competing with a badge for the same row.
            subtitles = entry.allSubtitles.map { track ->
                SubtitleOption(
                    label = offlineSubtitleLabel(track),
                    url = track.url,
                    language = track.language,
                    isExternal = true,
                    isDownloaded = true,
                )
            },
            audioTracks = emptyList(),
            resolution = 0,
            // Played from disk, so seeking works whatever the original host allowed.
            isLocal = true,
        )

        _uiState.value = _uiState.value.copy(
            sourceIsShortReels = _uiState.value.isShortReels ||
                repository.isShortReelsSource(entry.sourceId, entry.sourceName),
            isResolving = false,
            episode = _uiState.value.episode ?: episode,
            streams = listOf(stream),
            selectedStream = stream,
            externalSubtitles = emptyList(),
            embeddedSubtitleTracks = emptyList(),
            // Progressive only. An adaptive stream is matched through its manifest URI, and
            // handing a custom key to a media item Media3 treats as adaptive would put the
            // cache lookup back on a key nothing was written under.
            // Neither an adaptive stream nor a remuxed file wants a cache key: the first is
            // matched through its manifest URI, the second is read straight off disk.
            offlineCacheKey = entry.key.takeUnless { entry.isAdaptive || entry.isRemuxed },
            errorMessage = null,
        ).withSubtitleSelection()
        refreshOffsetCues()
    }

    private fun resolve(episode: EpisodeEntry) {
        resolveJob?.cancel()
        preferredServerWaitJob?.cancel()
        resolveTicker?.cancel()
        verifyJobs.values.forEach(Job::cancel)
        verifyJobs.clear()
        verifiedServerStreams.clear()

        _uiState.value = _uiState.value.copy(
            isResolving = true,
            isLoadingMoreStreams = false,
            resolveSeconds = 0,
            errorMessage = null,
            verificationRequest = null,
            streams = emptyList(),
            verificationServers = emptyList(),
            verifyingServers = emptySet(),
            selectedStream = null,
            selectedSubtitleIndex = -1,
            selectedEmbeddedSubtitleIndex = -1,
            embeddedSubtitleTracks = emptyList(),
        )

        // Counts while the single resolve call runs. Separate job so it can be
        // cancelled with the resolve rather than racing it.
        resolveTicker = viewModelScope.launch {
            var elapsed = 0
            while (true) {
                delay(1_000)
                elapsed++
                _uiState.value = _uiState.value.copy(resolveSeconds = elapsed)
            }
        }

        resolveJob = viewModelScope.launch {
            val preferredHeight = store.currentSettings()
                .preferredQuality
                .filter(Char::isDigit)
                .toIntOrNull()

            val offlineSubtitles = loadOfflineSubtitles(episode.url)

            val wantedServer = preferredServer
            val wantedDub = preferredDub
            var playing = false
            var latestMergedStreams: List<StreamOption> = emptyList()
            var latestPendingVerifications: List<ServerVerification> = emptyList()

            fun startPlaybackWith(
                chosen: StreamOption?,
                streams: List<StreamOption>,
                verifications: List<ServerVerification>,
                stillLoadingMore: Boolean,
            ) {
                if (playing) return
                playing = true
                preferredServerWaitJob?.cancel()
                resolveTicker?.cancel()
                if (chosen != null) {
                    preferredServer = chosen.facets.server
                    preferredDub = chosen.facets.dub
                }
                _uiState.value = _uiState.value.copy(
                    isResolving = false,
                    isLoadingMoreStreams = stillLoadingMore,
                    streams = streams,
                    verificationServers = verifications,
                    selectedStream = chosen,
                    externalSubtitles = offlineSubtitles,
                    errorMessage = if (chosen == null) NO_STREAM else null,
                ).withSubtitleSelection()
                refreshOffsetCues()
            }

            repository.streamBatchesFlow(sourceId, episode.url).collect { result ->
                currentCoroutineContext().ensureActive()
                if (_uiState.value.episode?.url != episode.url) return@collect
                result
                    .onSuccess { batch ->
                        val verified = verifiedServerStreams.values.flatten()
                        val mergedStreams = if (verified.isEmpty()) {
                            batch.streams
                        } else {
                            (batch.streams + verified).distinctBy { it.url }
                        }
                        val pendingVerifications = batch.verificationServers.filterNot {
                            it.server in verifiedServerStreams
                        }
                        latestMergedStreams = mergedStreams
                        latestPendingVerifications = pendingVerifications

                        if (playing) {
                            _uiState.value = _uiState.value.copy(
                                streams = mergedStreams,
                                verificationServers = pendingVerifications,
                            )
                            return@onSuccess
                        }

                        // If the viewer had a server selected on the previous episode, try to
                        // keep that same server (at its highest resolution). When batch 1 doesn't
                        // carry that server yet, give remaining servers a short grace window
                        // before falling back to the best available stream.
                        if (!wantedServer.isNullOrBlank()) {
                            val onPreferred = pickHighestOnServer(mergedStreams, wantedServer, wantedDub)
                            if (onPreferred != null) {
                                startPlaybackWith(
                                    chosen = onPreferred,
                                    streams = mergedStreams,
                                    verifications = pendingVerifications,
                                    stillLoadingMore = true,
                                )
                            } else if (mergedStreams.isNotEmpty() && preferredServerWaitJob == null) {
                                preferredServerWaitJob = viewModelScope.launch {
                                    delay(PREFERRED_SERVER_WAIT_MS)
                                    if (!playing && _uiState.value.episode?.url == episode.url &&
                                        latestMergedStreams.isNotEmpty()
                                    ) {
                                        val fallback = pickInitialStream(
                                            streams = latestMergedStreams,
                                            preferredServer = wantedServer,
                                            preferredDub = wantedDub,
                                            preferredHeight = preferredHeight,
                                        )
                                        startPlaybackWith(
                                            chosen = fallback,
                                            streams = latestMergedStreams,
                                            verifications = latestPendingVerifications,
                                            stillLoadingMore = true,
                                        )
                                    }
                                }
                            }
                            return@onSuccess
                        }

                        val chosen = defaultStream(mergedStreams, preferredHeight)
                        startPlaybackWith(
                            chosen = chosen,
                            streams = mergedStreams,
                            verifications = pendingVerifications,
                            stillLoadingMore = true,
                        )
                    }
                    .onFailure { error ->
                        preferredServerWaitJob?.cancel()
                        resolveTicker?.cancel()
                        _uiState.value = _uiState.value.copy(
                            isResolving = false,
                            isLoadingMoreStreams = false,
                            errorMessage = error.message ?: NO_STREAM,
                            verificationRequest = error.cloudflareRequest(),
                        )
                    }
            }

            // Flow finished: if we were waiting on a preferred server that never appeared,
            // immediately start playback with the best available stream from what arrived.
            preferredServerWaitJob?.cancel()
            if (!playing && latestMergedStreams.isNotEmpty() && _uiState.value.episode?.url == episode.url) {
                val chosen = pickInitialStream(
                    streams = latestMergedStreams,
                    preferredServer = wantedServer,
                    preferredDub = wantedDub,
                    preferredHeight = preferredHeight,
                )
                startPlaybackWith(
                    chosen = chosen,
                    streams = latestMergedStreams,
                    verifications = latestPendingVerifications,
                    stillLoadingMore = false,
                )
            }

            resolveTicker?.cancel()
            _uiState.value = _uiState.value.copy(
                isResolving = false,
                isLoadingMoreStreams = false,
            )
        }
    }

    private suspend fun loadOfflineSubtitles(episodeUrl: String): List<SubtitleOption> = store
        .downloadFor(sourceId, animeUrl, episodeUrl)
        ?.allSubtitles
        .orEmpty()
        .map { track ->
            SubtitleOption(
                label = offlineSubtitleLabel(track),
                url = track.url,
                language = track.language,
                isExternal = true,
                isDownloaded = true,
            )
        }

    fun toggleNormalizeAudio() {
        val next = !_uiState.value.normalizeAudio
        _uiState.value = _uiState.value.copy(normalizeAudio = next)
        viewModelScope.launch { store.setNormalizeAudio(next) }
    }

    /**
     * Remembers [language] as the preferred embedded-audio language.
     *
     * Blank clears the preference, returning the choice to Media3's own default. Stored
     * unconditionally, unlike the subtitle equivalent: an audio track's language comes from
     * the container rather than a scraped label, so there is no bad value to guard against.
     */
    fun setAudioLanguage(language: String) {
        val code = language.trim()
        if (code == _uiState.value.audioLanguage) return

        _uiState.value = _uiState.value.copy(audioLanguage = code)
        viewModelScope.launch { store.setAudioLanguage(code) }
    }

    /** Re-queries a single server after the user completes manual Cloudflare verification in WebView. */
    fun retryVerifiedServer(server: String) {
        val episode = _uiState.value.episode ?: return
        verifyJobs.remove(server)?.cancel()
        _uiState.value = _uiState.value.copy(
            verifyingServers = _uiState.value.verifyingServers + server,
        )

        verifyJobs[server] = viewModelScope.launch {
            val result = repository.streamsForServer(sourceId, episode.url, server)
            currentCoroutineContext().ensureActive()
            if (_uiState.value.episode?.url != episode.url) return@launch

            result
                .onSuccess { newStreams ->
                    verifiedServerStreams[server] = newStreams
                    val current = _uiState.value
                    val merged = if (newStreams.isEmpty()) {
                        current.streams
                    } else {
                        (current.streams + newStreams).distinctBy { it.url }
                    }
                    val remainingVerifications = current.verificationServers.filterNot {
                        it.server.equals(server, ignoreCase = true)
                    }
                    _uiState.value = current.copy(
                        streams = merged,
                        verificationServers = remainingVerifications,
                        verifyingServers = current.verifyingServers - server,
                    )
                    if (newStreams.isNotEmpty()) {
                        val currentFacets = current.selectedStream?.facets
                        val chosen = pickHighestOnServer(
                            streams = merged,
                            server = newStreams.first().facets.server,
                            dub = currentFacets?.dub,
                        ) ?: newStreams.first()
                        selectStream(chosen)
                    }
                }
                .onFailure { error ->
                    val current = _uiState.value
                    val updatedRequest = error.cloudflareRequest()
                    val updatedVerifications = if (updatedRequest != null) {
                        val existing = current.verificationServers.any {
                            it.server.equals(server, ignoreCase = true)
                        }
                        if (existing) {
                            current.verificationServers.map {
                                if (it.server.equals(server, ignoreCase = true)) {
                                    it.copy(request = updatedRequest)
                                } else {
                                    it
                                }
                            }
                        } else {
                            current.verificationServers + ServerVerification(server, updatedRequest)
                        }
                    } else {
                        current.verificationServers
                    }
                    _uiState.value = current.copy(
                        verificationServers = updatedVerifications,
                        verifyingServers = current.verifyingServers - server,
                    )
                }
        }
    }

    // ---------------------------------------------------------- selections

    fun selectStream(stream: StreamOption) {
        val facets = stream.facets
        preferredServer = facets.server
        preferredDub = facets.dub
        _uiState.value = _uiState.value.copy(
            selectedStream = stream,
            embeddedSubtitleTracks = emptyList(),
        ).withSubtitleSelection()
        refreshOffsetCues()
        viewModelScope.launch {
            store.setPreferredQuality(
                stream.resolution.takeIf { it > 0 }?.toString() ?: "auto",
            )
        }
    }

    fun selectSubtitle(index: Int) {
        val state = _uiState.value
        val changed = index != state.selectedSubtitleIndex || state.selectedEmbeddedSubtitleIndex >= 0
        val preference = state.subtitles.getOrNull(index)?.let(::sourceSubtitlePreference)
            ?: SubtitlePreference()
        _uiState.value = state.copy(subtitlePreference = preference).withSubtitleSelection()
        // A correction was measured against one file's timing; another file needs its own.
        if (changed) resetSubtitleTiming()

        // Normalised before it is stored, because this comes from the source's own track label
        // and those are written for people: "English", "Portuguese (Brazil)". Stored verbatim,
        // that value became the preferred language for every later online search, which then
        // asked the catalogue for a language named rather than coded - so picking an embedded
        // track silently broke subtitle search from then on.
        //
        // An unrecognised label leaves the stored preference alone rather than overwriting it
        // with something unusable: the track still plays, and a language that cannot be coded
        // is no basis for a search.
        rememberSubtitlePreference(preference)
        refreshOffsetCues()
    }

    /** Container tracks follow the same persistent language/Off preference as source tracks. */
    fun selectEmbeddedSubtitle(index: Int) {
        val state = _uiState.value
        val track = state.embeddedSubtitleTracks.getOrNull(index) ?: return
        val preference = SubtitlePreference(
            enabled = true,
            language = subtitleLanguageCode(track.language, track.label),
            label = track.label,
            preferEmbedded = true,
            embeddedIndex = index,
            embeddedMedia = state.episode?.url to state.selectedStream?.url,
        )
        val changed = index != state.selectedEmbeddedSubtitleIndex || state.selectedSubtitleIndex >= 0
        _uiState.value = state.copy(subtitlePreference = preference).withSubtitleSelection()
        if (changed) resetSubtitleTiming()
        rememberSubtitlePreference(preference)
        refreshOffsetCues()
    }

    fun setEmbeddedSubtitleTracks(
        episodeUrl: String?,
        streamUrl: String?,
        tracks: List<EmbeddedSubtitleTrack>,
    ) {
        val state = _uiState.value
        if (state.episode?.url != episodeUrl || state.selectedStream?.url != streamUrl ||
            state.embeddedSubtitleTracks == tracks
        ) return
        _uiState.value = state.copy(embeddedSubtitleTracks = tracks).withSubtitleSelection()
        refreshOffsetCues()
    }

    private fun rememberSubtitlePreference(preference: SubtitlePreference) {
        val code = preference.language
        if (code.isNotBlank()) subtitleLanguage = code
        // Kept in state immediately: a quick episode swipe must not race a DataStore write.
        val stored = if (!preference.enabled) "off" else code.takeIf { it.isNotBlank() }
        if (stored != null) viewModelScope.launch { store.setSubtitleLanguage(stored) }
    }

    /**
     * Loads the selected subtitle's cues, or clears them.
     *
     * Only fetched while an offset is actually set: at zero the player's own rendering is
     * used, and downloading and parsing a file nobody asked to shift would be waste.
     * Cleared when the offset returns to zero so the parsed copy cannot go stale against a
     * changed track.
     */
    private fun refreshOffsetCues() {
        val state = _uiState.value
        val url = state.subtitles.getOrNull(state.selectedSubtitleIndex)?.url

        if (state.subtitleOffsetMs == 0L || url == null) {
            // Logged, because this is the one path that fails in complete silence. An
            // offset with no URL to shift against does nothing at all, and from the screen
            // that is indistinguishable from the offset being wrong: the panel shows the
            // correction, the subtitles do not move, and nothing reports a problem.
            //
            // No URL means the track is embedded in the stream rather than sideloaded -
            // common for HLS - so there is no file to parse and the timing belongs to the
            // decoder.
            if (state.subtitleOffsetMs != 0L) {
                android.util.Log.w(
                    TAG,
                    "offset=${state.subtitleOffsetMs}ms but the selected subtitle has no " +
                        "URL (index=${state.selectedSubtitleIndex}, " +
                        "tracks=${state.subtitles.size}) - embedded track, cannot shift",
                )
            }
            cuesJob?.cancel()
            cuesLoadedFor = null
            if (state.offsetCues.isNotEmpty()) {
                _uiState.value = _uiState.value.copy(offsetCues = emptyList())
            }
            return
        }

        // Already have them, or already fetching them, for this exact subtitle.
        //
        // This is what made the offset appear to do nothing. Every call used to cancel the
        // job in flight and start again, and the callers fire repeatedly - the stepper on
        // each press, and the sync buttons on each mark - so on device the fetch was killed
        // and restarted several times a second and never once completed. The log was a wall
        // of `cue parse failed: CancellationException`, and offsetCues stayed empty, so the
        // renderer kept falling back to the player's own unshifted timing.
        //
        // The cue list depends only on which subtitle is selected, never on the offset
        // value, so changing the offset must not refetch at all.
        if (cuesLoadedFor == url) return

        cuesJob?.cancel()
        cuesLoadedFor = url

        cuesJob = viewModelScope.launch {
            val cues = subtitles.cues(url)
            // Guarded against a race: the selection may have moved on while this loaded.
            if (_uiState.value.subtitles.getOrNull(
                    _uiState.value.selectedSubtitleIndex,
                )?.url != url
            ) {
                return@launch
            }
            // Cleared on failure so a later attempt is not blocked by a load that produced
            // nothing - a transient network error should not disable the feature for the
            // rest of the episode.
            if (cues.isEmpty()) cuesLoadedFor = null
            _uiState.value = _uiState.value.copy(offsetCues = cues)
        }
    }

    /**
     * Searches online for subtitles matching the episode being played.
     *
     * Only ever user-initiated. An automatic search on every playback start would spend a
     * request per episode to replace tracks the source already supplied correctly, and an
     * online release is matched to a specific encode - it is as likely to be out of sync as
     * it is to be an improvement.
     */
    fun searchSubtitles() {
        subtitleJob?.cancel()

        val state = _uiState.value
        val detail = state.detail
        val episode = state.episode

        // Use only the extension's own/embedded tracks for short dramas, never movie/TV ids
        // left in an older saved detail.
        if (state.isShortReels) {
            _uiState.value = state.copy(subtitleSearch = SubtitleSearchState.Unsupported)
            return
        }

        // Built through the shared helper, so the download flow's own search cannot drift from
        // this one. `subtitleLanguage` is the already-repaired field rather than the raw
        // setting; normalising again is harmless and keeps the two paths identical.
        val query = SubtitleQuery.forEpisode(
            imdbId = detail?.imdbId,
            tmdbId = detail?.tmdbId,
            title = state.title,
            // Absent detail is treated as a series: season and episode are then null anyway,
            // and a film wrongly sent them would filter every result away.
            isMovie = detail?.isMovie ?: false,
            season = episode?.season,
            episodeNumber = episode?.number,
            storedLanguage = subtitleLanguage,
        )

        if (query == null) {
            _uiState.value = state.copy(subtitleSearch = SubtitleSearchState.Unsupported)
            return
        }

        _uiState.value = state.copy(subtitleSearch = SubtitleSearchState.Searching)

        subtitleJob = viewModelScope.launch {
            // Each provider's section appears as soon as it answers, with a spinner on the ones
            // still working, rather than the panel waiting for the slowest source.
            var latest: List<SubtitleGroup> = emptyList()
            subtitles.searchStreaming(query).collect { groups ->
                latest = groups
                val current = _uiState.value.subtitleSearch
                // A download started mid-search keeps its own state; its list just refreshes.
                val next = when {
                    current is SubtitleSearchState.Downloading ->
                        current.copy(previous = groups.visibleSections())
                    groups.any { it.loading } || groups.any { it.results.isNotEmpty() } ->
                        SubtitleSearchState.Results(groups.visibleSections())
                    else -> SubtitleSearchState.Searching
                }
                if (current !is SubtitleSearchState.Applied && current !is SubtitleSearchState.Failed) {
                    _uiState.value = _uiState.value.copy(subtitleSearch = next)
                }
            }
            if (latest.none { it.results.isNotEmpty() } &&
                _uiState.value.subtitleSearch is SubtitleSearchState.Results
            ) {
                _uiState.value = _uiState.value.copy(subtitleSearch = SubtitleSearchState.Empty)
            }
        }
    }

    /** Sections worth drawing: those with results, plus those still loading. */
    private fun List<SubtitleGroup>.visibleSections(): List<SubtitleGroup> =
        filter { it.loading || it.results.isNotEmpty() }

    /**
     * Downloads a chosen result and selects it immediately.
     *
     * Selecting it is the point: a user who picked a subtitle from a list wants to see it, not
     * to then find it in a second list and turn it on.
     */
    fun applySubtitle(result: SubtitleResult) {
        // Its own job: sharing the search's would cancel sections that are still loading.
        downloadJob?.cancel()

        downloadJob = viewModelScope.launch {
            val episodeUrl = _uiState.value.episode?.url
            val shown = (_uiState.value.subtitleSearch as? SubtitleSearchState.Results)
                ?.groups
                .orEmpty()

            _uiState.value = _uiState.value.copy(
                subtitleSearch = SubtitleSearchState.Downloading(result.id, shown),
            )

            val option = subtitles.download(result)
            currentCoroutineContext().ensureActive()
            if (_uiState.value.episode?.url != episodeUrl) return@launch
            subtitleJob?.cancel()
            if (option == null) {
                _uiState.value = _uiState.value.copy(
                    subtitleSearch = SubtitleSearchState.Failed,
                )
                return@launch
            }

            val current = _uiState.value
            // Replaces any earlier download rather than accumulating: each is an attempt at
            // the same thing, and a panel filling up with near-identical release names makes
            // the working one harder to find.
            val external = current.externalSubtitles.filterNot { it.url == option.url } + option
            val preference = sourceSubtitlePreference(option)
            _uiState.value = current.copy(
                externalSubtitles = external,
                subtitlePreference = preference,
                subtitleSearch = SubtitleSearchState.Applied,
            ).withSubtitleSelection()
            rememberSubtitlePreference(preference)
            // A freshly downloaded file starts from its own timing, not the last one's fix.
            resetSubtitleTiming()

            // Loads the cues for the track just applied.
            //
            // Without this an offset already set did nothing to a subtitle downloaded
            // afterwards: this path changes the selection directly rather than going through
            // selectSubtitle, so nothing refetched, and offsetCues stayed empty or held the
            // previous track's list. The panel kept showing the correction while the renderer
            // fell back to the player's own unshifted timing.
            //
            // Order-dependent, which is what made it look intermittent: setting the offset
            // after applying worked, because setSubtitleOffset does refresh.
            refreshOffsetCues()
        }
    }

    /**
     * Loads skip intervals once the runtime is known.
     *
     * Called from the player after preparation rather than on episode selection, because AniSkip
     * checks the episode length against the interval it holds - a length of zero returns nothing.
     *
     * Cleared first, so a stale interval from the previous episode cannot leave a button on
     * screen that jumps to the wrong place.
     */
    fun loadSkipTimes(episodeLengthMs: Long) {
        skipJob?.cancel()

        if (episodeLengthMs <= 0) return

        val state = _uiState.value
        if (state.isShortReels) {
            _uiState.value = state.copy(skipIntervals = emptyList())
            return
        }
        skipJob = viewModelScope.launch {
            val intervals = skips.skipTimes(
                detail = state.detail,
                episode = state.episode,
                episodeLengthMs = episodeLengthMs,
            )

            // Discarded if the episode moved on while the two lookups were in flight.
            if (_uiState.value.episode?.url == state.episode?.url) {
                _uiState.value = _uiState.value.copy(skipIntervals = intervals)
            }
        }
    }

    /** Acknowledges the Applied state so a later search does not re-close its own panel. */
    fun onSubtitleApplied() {
        if (_uiState.value.subtitleSearch is SubtitleSearchState.Applied) {
            _uiState.value = _uiState.value.copy(subtitleSearch = SubtitleSearchState.Idle)
        }
    }

    /** Closes the search, discarding results but keeping anything already downloaded. */
    fun dismissSubtitleSearch() {
        subtitleJob?.cancel()
        downloadJob?.cancel()
        _uiState.value = _uiState.value.copy(subtitleSearch = SubtitleSearchState.Idle)
    }

    fun setSpeed(speed: Float) {
        _uiState.value = _uiState.value.copy(speed = speed)
    }

    /**
     * Applies a subtitle timing correction and remembers it.
     *
     * Persisted as well as applied: a release's desync is a property of that release, so
     * the same correction usually holds for the next episode.
     */
    /**
     * Clears the timing correction, and any half-done measurement, when the subtitle changes.
     * An offset measured for one release is wrong for the next, and carrying it over made a
     * correctly timed file look out of sync.
     */
    fun resetSubtitleTiming() {
        if (_uiState.value.subtitleOffsetMs == 0L && !_uiState.value.syncCalibration.isArmed) return
        setSubtitleOffset(0L)
    }

    fun setSubtitleOffset(offsetMs: Long) {
        val clamped = clampSubtitleOffset(offsetMs)
        _uiState.value = _uiState.value.copy(
            subtitleOffsetMs = clamped,
            // A completed measurement clears the arming state; leaving it armed would
            // disable one button with nothing pending.
            syncCalibration = SyncCalibration(),
        )
        viewModelScope.launch { store.setSubtitleOffsetMs(clamped) }
        refreshOffsetCues()
    }

    /** Nudges the correction by one step, for the manual stepper. */
    fun nudgeSubtitleOffset(deltaMs: Long) {
        setSubtitleOffset(_uiState.value.subtitleOffsetMs + deltaMs)
    }

    /**
     * Records one half of a two-tap sync measurement at [positionMs].
     *
     * The second tap resolves the offset; the first only arms. Tapping the button that is
     * already armed is ignored rather than treated as a new first mark, so a stray press
     * cannot silently discard a measurement in progress.
     */
    fun markSync(mark: SyncMark, positionMs: Long) {
        val current = _uiState.value.syncCalibration

        val resolved = current.resolve(mark, positionMs)
        if (resolved != null) {
            // Added to the current offset, because the marks are taken against subtitles
            // that are already shifted by it: the measurement is the error that remains,
            // not the total.
            //
            // That only holds while the shift is actually being applied. When it is not -
            // an embedded track with no cue list - the subtitle stays where it was, so a
            // second measurement re-measures the same error and the offset doubles. Which
            // is exactly what a report of "5.57 then 11.11 for the same line" describes.
            //
            // So it replaces rather than accumulates when nothing is being shifted, and the
            // value stays the honest measurement instead of compounding.
            // A positive offset is served from the player's own buffered cues even without
            // a parsed list, so that counts as live too - otherwise an embedded track would
            // replace on every measurement and never converge.
            val st = _uiState.value
            val shiftIsLive = st.offsetCues.isNotEmpty() || st.subtitleOffsetMs > 0L
            setSubtitleOffset(
                if (shiftIsLive) st.subtitleOffsetMs + resolved else resolved,
            )
            return
        }

        if (current.isArmed) return

        _uiState.value = _uiState.value.copy(
            syncCalibration = SyncCalibration(firstMark = mark, firstPositionMs = positionMs),
        )
    }

    /** Abandons a measurement in progress, for a mistimed first tap. */
    fun cancelSync() {
        _uiState.value = _uiState.value.copy(syncCalibration = SyncCalibration())
    }

    /**
     * Remembers the cast relay choice.
     *
     * Persisted here rather than in CastManager so the cast layer keeps no reference to the
     * store: it is told the value at startup and when it changes, and never reads settings
     * itself.
     */
    fun setCastForceProxy(enabled: Boolean) {
        viewModelScope.launch { store.setCastForceProxy(enabled) }
    }

    fun cycleAspect() {
        _uiState.value = _uiState.value.copy(aspectMode = _uiState.value.aspectMode.next())
    }

    fun setLocked(locked: Boolean) {
        _uiState.value = _uiState.value.copy(locked = locked)
    }

    // ------------------------------------------------------- episode nav

    fun goToEpisode(episode: EpisodeEntry) {
        if (episode.url == _uiState.value.episode?.url) return

        // Preserve the currently playing server & dub so the next episode automatically lands
        // on the same server (at its highest resolution).
        _uiState.value.selectedStream?.facets?.let { currentFacets ->
            preferredServer = currentFacets.server
            preferredDub = currentFacets.dub
        }

        episodeJob?.cancel()
        autoNextJob?.cancel()
        resolveJob?.cancel()
        preferredServerWaitJob?.cancel()
        resolveTicker?.cancel()
        cuesJob?.cancel()
        subtitleJob?.cancel()
        downloadJob?.cancel()
        skipJob?.cancel()
        subtitles.clearCache()

        // Consume a matching next-episode preload if one is ready; cancel unrelated preloads.
        val cachedPreload = preloadedEpisode?.takeIf {
            it.episodeUrl == episode.url && it.streams.isNotEmpty()
        }
        val keepPreloadRunning = cachedPreload != null && !cachedPreload.isComplete
        if (!keepPreloadRunning) {
            preloadJob?.cancel()
            preloadJob = null
            preloadedForUrl = null
        }
        preloadedEpisode = null

        _uiState.value = _uiState.value.copy(
            episode = episode,
            isResolving = cachedPreload == null,
            isLoadingMoreStreams = keepPreloadRunning,
            resolveSeconds = 0,
            selectedStream = null,
            streams = emptyList(),
            offlineCacheKey = null,
            errorMessage = null,
            resumeMs = 0L,
            externalSubtitles = emptyList(),
            selectedSubtitleIndex = -1,
            selectedEmbeddedSubtitleIndex = -1,
            embeddedSubtitleTracks = emptyList(),
            subtitleSearch = SubtitleSearchState.Idle,
            skipIntervals = emptyList(),
            offsetCues = emptyList(),
        )
        cuesLoadedFor = null
        lastHistoryWrite = 0L

        episodeJob = viewModelScope.launch {
            val offline = offlineEntryFor(episode.url)
            currentCoroutineContext().ensureActive()
            if (_uiState.value.episode?.url != episode.url) return@launch
            if (offline != null) {
                preloadJob?.cancel()
                preloadJob = null
                preloadedForUrl = null
                playOffline(offline)
                refreshOffsetCues()
            } else if (cachedPreload != null) {
                val preferredHeight = store.currentSettings()
                    .preferredQuality
                    .filter(Char::isDigit)
                    .toIntOrNull()
                val offlineSubtitles = loadOfflineSubtitles(episode.url)
                val chosen = pickInitialStream(
                    streams = cachedPreload.streams,
                    preferredServer = preferredServer,
                    preferredDub = preferredDub,
                    preferredHeight = preferredHeight,
                )
                if (chosen != null) {
                    preferredServer = chosen.facets.server
                    preferredDub = chosen.facets.dub
                }
                _uiState.value = _uiState.value.copy(
                    isResolving = false,
                    isLoadingMoreStreams = !cachedPreload.isComplete,
                    streams = cachedPreload.streams,
                    verificationServers = cachedPreload.verificationServers,
                    selectedStream = chosen,
                    externalSubtitles = offlineSubtitles,
                    errorMessage = if (chosen == null) NO_STREAM else null,
                ).withSubtitleSelection()
                refreshOffsetCues()
            } else {
                resolve(episode)
            }
        }
    }

    /**
     * Silently resolves the next episode's streams when the current episode is near its end
     * (<= 90 s remaining or >= 85% watched) and warms the matching server's connection so
     * transitioning to Next Episode starts near-instantly.
     */
    private fun maybePreloadNextEpisode(positionMs: Long, durationMs: Long) {
        if (!shouldPreloadNextEpisode(positionMs, durationMs)) return
        val next = _uiState.value.nextEpisode ?: return
        if (preloadedForUrl == next.url) return
        preloadedForUrl = next.url
        preloadJob?.cancel()

        val wantedServer = _uiState.value.selectedStream?.facets?.server ?: preferredServer
        val wantedDub = _uiState.value.selectedStream?.facets?.dub ?: preferredDub

        preloadJob = viewModelScope.launch {
            // Downloaded episodes already play instantaneously from disk.
            if (offlineEntryFor(next.url) != null) return@launch

            var warmed = false
            repository.streamBatchesFlow(sourceId, next.url).collect { result ->
                currentCoroutineContext().ensureActive()
                result.onSuccess { batch ->
                    val merged = batch.streams
                    val snapshot = PreloadedEpisode(
                        episodeUrl = next.url,
                        streams = merged,
                        verificationServers = batch.verificationServers,
                        isComplete = false,
                    )
                    // If the user already transitioned to this preloaded episode while more
                    // batches were still arriving, widen the live picker seamlessly.
                    if (_uiState.value.episode?.url == next.url) {
                        _uiState.value = _uiState.value.copy(
                            streams = (merged + _uiState.value.streams).distinctBy { it.url },
                            verificationServers = batch.verificationServers,
                        )
                    } else {
                        preloadedEpisode = snapshot
                    }

                    if (!warmed && merged.isNotEmpty()) {
                        val candidate = if (!wantedServer.isNullOrBlank()) {
                            pickHighestOnServer(merged, wantedServer, wantedDub)
                        } else {
                            merged.firstOrNull()
                        }
                        if (candidate != null) {
                            warmed = true
                            launch { warmStreamConnection(candidate) }
                        }
                    }
                }
            }

            if (_uiState.value.episode?.url == next.url) {
                _uiState.value = _uiState.value.copy(isLoadingMoreStreams = false)
            } else {
                preloadedEpisode = preloadedEpisode?.copy(isComplete = true)
            }
        }
    }

    /** Lightweight DNS/TLS/CDN warmup for the preloaded next-episode stream (best-effort). */
    private suspend fun warmStreamConnection(stream: StreamOption) {
        if (stream.isLocal || stream.url.isBlank()) return
        withContext(Dispatchers.IO) {
            withTimeoutOrNull(3_000L) {
                runCatching {
                    val req = Request.Builder()
                        .url(stream.url)
                        .apply {
                            stream.headers.forEach { (k, v) -> header(k, v) }
                            if (!stream.isHls && !stream.isDash) {
                                header("Range", "bytes=0-65535")
                            }
                        }
                        .get()
                        .build()
                    PlayerFactory.sharedHttp.newCall(req).execute().use { resp ->
                        resp.body?.source()?.readByteArray(minOf(16_384L, resp.body?.contentLength()?.coerceAtLeast(0L) ?: 16_384L))
                    }
                }
            }
        }
    }

    fun nextEpisode() {
        _uiState.value.nextEpisode?.let(::goToEpisode)
    }

    fun previousEpisode() {
        _uiState.value.previousEpisode?.let(::goToEpisode)
    }

    fun retry() {
        val episode = _uiState.value.episode
        if (episode != null) {
            resolve(episode)
        } else {
            viewModelScope.launch {
                _uiState.value = _uiState.value.copy(
                    isResolving = true, errorMessage = null, verificationRequest = null,
                )
                loadDetail()
            }
        }
    }

    // ------------------------------------------------------------ history

    /** Throttled to one write per 10s; [flushProgress] covers pause and exit. */
    fun onProgress(positionMs: Long, durationMs: Long) {
        if (durationMs <= 0L) return
        maybePreloadNextEpisode(positionMs, durationMs)
        val now = System.currentTimeMillis()
        if (now - lastHistoryWrite < 10_000L) return
        lastHistoryWrite = now
        writeHistory(positionMs, durationMs)
    }

    /**
     * Moves a finished "no seek" temp file into Downloads, so it need not be fetched again.
     * Returns false when there is no detail or episode to file it under, or the move failed.
     */
    suspend fun keepTempDownload(
        file: java.io.File,
        downloads: space.nicart.watchbox.download.DownloadController,
    ): Boolean {
        val state = _uiState.value
        val detail = state.detail ?: return false
        val episode = state.episode ?: return false
        val stream = state.selectedStream ?: return false
        return downloads.adoptTempFile(
            tempFile = file,
            sourceId = detail.sourceId,
            animeUrl = detail.url,
            title = detail.title,
            posterUrl = detail.posterUrl,
            sourceName = detail.sourceName,
            episode = episode,
            stream = stream,
            detail = detail,
        )
    }

    fun flushProgress(positionMs: Long, durationMs: Long) {
        if (durationMs <= 0L) return
        lastHistoryWrite = System.currentTimeMillis()
        writeHistory(positionMs, durationMs)
    }

    private fun writeHistory(positionMs: Long, durationMs: Long) {
        val detail = _uiState.value.detail ?: return
        val episode = _uiState.value.episode ?: return

        viewModelScope.launch {
            store.saveHistory(
                WatchHistoryEntry(
                    sourceId = detail.sourceId,
                    animeUrl = detail.url,
                    title = detail.title,
                    posterUrl = detail.posterUrl,
                    sourceName = detail.sourceName,
                    episodeUrl = episode.url,
                    episodeName = episode.displayName,
                    episodeNumber = episode.number,
                    positionMs = positionMs,
                    durationMs = durationMs,
                    progress = (positionMs.toFloat() / durationMs).coerceIn(0f, 1f),
                    updatedAt = System.currentTimeMillis(),
                ),
            )
        }
    }

    fun onPlaybackEnded(positionMs: Long, durationMs: Long) {
        flushProgress(durationMs.takeIf { it > 0 } ?: positionMs, durationMs)

        autoNextJob?.cancel()
        val endedEpisodeUrl = _uiState.value.episode?.url
        if (_uiState.value.autoPlayNext && _uiState.value.hasNextEpisode) {
            autoNextJob = viewModelScope.launch {
                delay(600)
                if (_uiState.value.episode?.url == endedEpisodeUrl) nextEpisode()
            }
        }
    }

    companion object {
        private const val NO_STREAM = "No playable stream found."

        /** Fallback when the stored preference is absent or is the "off" sentinel. */
        private const val DEFAULT_SUBTITLE_LANGUAGE = "en"

        fun factory(
            repository: AnimeRepository,
            subtitles: SubtitleRepository,
            skips: SkipRepository,
            store: WatchBoxStore,
            downloadEngine: DownloadEngine,
            sourceId: Long,
            animeUrl: String,
            episodeUrl: String,
            resumeMs: Long,
            savedSourceName: String = "",
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = PlayerViewModel(
                repository = repository,
                subtitles = subtitles,
                skips = skips,
                store = store,
                downloadEngine = downloadEngine,
                sourceId = sourceId,
                animeUrl = animeUrl,
                initialEpisodeUrl = episodeUrl,
                initialResumeMs = resumeMs,
                savedSourceName = savedSourceName,
            ) as T
        }
    }
}

private const val TAG = "WbPlayer"
private const val PREFERRED_SERVER_WAIT_MS = 2_500L

/**
 * Names a subtitle stored with a download, as `English (Downloaded)`.
 *
 * The language leads because that is what is being chosen between - several downloaded tracks
 * all reading "Downloaded" were unpickable - and the suffix says where the file came from, which
 * matters when a source track and a downloaded one are both in the list.
 *
 * The language name is spelled out where it is known. A panel row reading "EN" asks the viewer
 * to decode it, and the codes stored here come from a source's own labels, so several are not
 * obvious even to someone who knows the language.
 */
/**
 * Names a downloaded subtitle by what it was saved as.
 *
 * Prefers the label the viewer chose it under - a release name, or the source's own track name.
 * Falls back to the language, then to a generic word, because an entry written before names
 * were stored has only what its filename gave up.
 *
 * The "Downloaded" note is deliberately not part of this. It goes on a second line under the
 * row, so a release name is not competing with a badge for the same space, and a row is never
 * reduced to the badge alone - which is how a track came to read "OFF (Downloaded)" when the
 * stored subtitle preference was used as its language.
 */
internal fun offlineSubtitleLabel(track: DownloadedSubtitle): String {
    track.label.takeIf { it.isNotBlank() }?.let { return it }

    val language = track.language.takeIf { it.isNotBlank() } ?: return GENERIC_SUBTITLE_LABEL
    return LANGUAGE_NAMES[language.lowercase()] ?: language.uppercase()
}

/** Shown when neither a name nor a language survived. */
internal const val GENERIC_SUBTITLE_LABEL = "Subtitle"

private const val OFFLINE_SUBTITLE_SUFFIX = "Downloaded"

/**
 * Codes to English names, for the languages the subtitle providers index.
 *
 * Mirrors the set the subtitle API maps, so anything that can be searched for can be named.
 */
internal val LANGUAGE_NAMES = mapOf(
    "en" to "English", "es" to "Spanish", "fr" to "French", "de" to "German",
    "it" to "Italian", "pt" to "Portuguese", "ru" to "Russian", "ja" to "Japanese",
    "ko" to "Korean", "zh" to "Chinese", "ar" to "Arabic", "hi" to "Hindi",
    "id" to "Indonesian", "th" to "Thai", "vi" to "Vietnamese", "tr" to "Turkish",
    "pl" to "Polish", "nl" to "Dutch", "sv" to "Swedish", "da" to "Danish",
    "fi" to "Finnish", "no" to "Norwegian", "cs" to "Czech", "el" to "Greek",
    "he" to "Hebrew", "hu" to "Hungarian", "ro" to "Romanian", "uk" to "Ukrainian",
    "fa" to "Persian", "ms" to "Malay",
)

/** Shown in the quality panel for a stream being played from disk. */
private const val OFFLINE_STREAM_LABEL = "Downloaded"
