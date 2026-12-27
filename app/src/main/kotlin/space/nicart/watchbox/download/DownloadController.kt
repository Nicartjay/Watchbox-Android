package space.nicart.watchbox.download

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import androidx.media3.exoplayer.scheduler.Requirements
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import space.nicart.watchbox.R
import space.nicart.watchbox.data.local.DOWNLOAD_CONCURRENCY_MAX
import space.nicart.watchbox.data.local.DOWNLOAD_CONCURRENCY_MIN
import space.nicart.watchbox.data.local.DownloadEntry
import space.nicart.watchbox.data.local.DownloadState
import space.nicart.watchbox.data.local.DownloadedSubtitle
import space.nicart.watchbox.data.local.OfflineDetail
import space.nicart.watchbox.data.local.WatchBoxStore
import space.nicart.watchbox.data.remote.SubtitleQuery
import space.nicart.watchbox.data.remote.SubtitleResult
import space.nicart.watchbox.domain.AnimeDetail
import space.nicart.watchbox.domain.AnimeRepository
import space.nicart.watchbox.domain.EpisodeEntry
import space.nicart.watchbox.domain.StreamOption
import space.nicart.watchbox.domain.SubtitleOption
import space.nicart.watchbox.domain.SubtitleRepository
import space.nicart.watchbox.ui.download.isExactBatchStreamMatch
import space.nicart.watchbox.ui.download.pickBatchDownloadStream
import space.nicart.watchbox.ui.download.rankBatchDownloadStreams
import space.nicart.watchbox.ui.player.facets
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * The app's single handle on downloading.
 *
 * Coordinates both engines behind one unified FIFO/priority scheduler and concurrency cap:
 *  * Resumable HLS segment downloads ([HlsSegmentDownloader]) with pause/resume across sessions,
 *    mid-transfer URL refresh, live Wi-Fi monitoring, and fast local remuxing.
 *  * Fallback direct FFmpeg remuxing ([FfmpegDownloader]) for DASH, extension-hosted localhost
 *    proxies, and exotic HLS manifests.
 *  * Media3 [DownloadManager] for progressive direct files.
 */
@UnstableApi
class DownloadController(
    private val context: Context,
    private val engine: DownloadEngine,
    private val ffmpeg: FfmpegDownloader,
    private val store: WatchBoxStore,
    private val storage: DownloadStorage,
    private val resolver: DownloadStreamResolver,
    private val repository: AnimeRepository,
    private val subtitleRepository: SubtitleRepository? = null,
    private val hlsDownloader: HlsSegmentDownloader = HlsSegmentDownloader(ffmpeg),
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val ready = CompletableDeferred<Unit>()
    private val queueMutex = Mutex()
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val pendingStreams = ConcurrentHashMap<String, PendingStreamContext>()
    private val pausedKeys = ConcurrentHashMap.newKeySet<String>()
    private val wifiPausedKeys = ConcurrentHashMap.newKeySet<String>()
    private val retryingKeys = ConcurrentHashMap.newKeySet<String>()
    private val failedServersByKey = ConcurrentHashMap<String, MutableSet<String>>()
    private val progressLastEmitMs = ConcurrentHashMap<String, Long>()
    private val media3SpeedEstimators = ConcurrentHashMap<String, ProgressiveSpeedTracker>()

    private val maxConcurrent = AtomicInteger(1)
    private val wifiOnlyFlag = AtomicBoolean(true)
    private val networkCallbackRegistered = AtomicBoolean(false)

    /** Hooks wired by AppContainer so deleting shows/clearing all also stops batch coordinators. */
    var onCancelTitleBatch: ((String) -> Unit)? = null
    var onCancelAllBatches: (() -> Unit)? = null

    private data class PendingStreamContext(
        val stream: StreamOption,
        val subtitle: SubtitleResult?,
        val queuedAtNanos: Long,
    )

    private val shortReelsQueue: ShortReelsDownloadQueue by lazy {
        ShortReelsDownloadQueue(
            scope = scope,
            existingDownloads = {
                ready.await()
                store.currentDownloads()
            },
            onStart = { detail ->
                val settings = store.currentSettings()
                check(!settings.downloadWifiOnly || !isMetered()) {
                    context.getString(R.string.download_short_reels_wifi_required)
                }
                withContext(Dispatchers.Main) { FfmpegDownloadService.start(context, detail.title) }
                cacheDetail(detail)
            },
            prepare = { detail, episode ->
                val streams = withTimeout(45_000L) {
                    repository.streamsFlow(detail.sourceId, episode.url).first().getOrThrow()
                }
                currentCoroutineContext().ensureActive()
                val preferred = store.currentSettings().preferredQuality.filter(Char::isDigit).toIntOrNull()
                val stream = automaticDownloadStream(streams, preferred)
                    ?: error(context.getString(R.string.download_short_reels_no_stream))
                check(
                    store.currentDownloads().let { entries ->
                        entries.size < DownloadEntry.MAX_ENTRIES ||
                            entries.any { it.key == "${detail.key}::${episode.url}" }
                    },
                ) { "Download limit reached. Remove older downloads first." }
                val registration = enqueue(
                    sourceId = detail.sourceId,
                    animeUrl = detail.url,
                    title = detail.title,
                    posterUrl = detail.posterUrl,
                    sourceName = detail.sourceName,
                    episode = episode,
                    stream = stream,
                )
                withContext(NonCancellable) { registration.await() }
            },
            onIdle = { stopFfmpegServiceIfIdle() },
        )
    }

    val shortReelsDownloads: StateFlow<Map<String, ShortReelsDownloadState>>
        get() = shortReelsQueue.states

    fun enqueueShortReels(detail: AnimeDetail, episodes: List<EpisodeEntry>) {
        if (!repository.isShortReelsSource(detail.sourceId, detail.sourceName)) return
        start()
        shortReelsQueue.enqueue(detail, episodes)
    }

    fun cancelShortReelsQueue(titleKey: String) = shortReelsQueue.cancel(titleKey)

    private val _progress = MutableStateFlow<Map<String, DownloadProgress>>(emptyMap())

    /** Live progress by [DownloadEntry.key]. Empty for anything not currently running. */
    val progress: StateFlow<Map<String, DownloadProgress>> = _progress.asStateFlow()

    @Volatile
    private var started = false
    private var media3Keys: Set<String> = emptySet()

    /**
     * Starts listening to the engine, reconciles disk state, installs the Wi-Fi network monitor,
     * and pumps any queued downloads.
     */
    @Synchronized
    fun start() {
        if (started) return
        started = true

        scope.launch {
            try {
                val settings = store.currentSettings()
                maxConcurrent.set(
                    settings.downloadConcurrency.coerceIn(
                        DOWNLOAD_CONCURRENCY_MIN,
                        DOWNLOAD_CONCURRENCY_MAX,
                    ),
                )
                wifiOnlyFlag.set(settings.downloadWifiOnly)
                engine.useVolume(settings.downloadVolume)
                engine.useConcurrency(maxConcurrent.get())
                engine.addListener(listener)
                engine.manager()
                applyRequirements(settings.downloadWifiOnly)
                registerNetworkMonitor()
                reconcile()
                ready.complete(Unit)
                pumpQueue()
                pollProgress()
            } catch (error: Exception) {
                ready.completeExceptionally(error)
                android.util.Log.e(TAG, "Could not initialize downloads", error)
            }
        }
    }

    /**
     * Ensures volume, concurrency, listener, and resolver state are initialized synchronously
     * when Android starts [MediaDownloadService] cold in the background via PlatformScheduler.
     */
    fun ensureInitializedSync() {
        start()
        runBlocking {
            withTimeoutOrNull(5_000L) { ready.await() }
        }
    }

    private suspend fun awaitReady() {
        start()
        runCatching { ready.await() }
    }

    private suspend fun pollProgress() {
        while (true) {
            val manager = engine.currentManagerOrNull()
            val active = manager?.currentDownloads.orEmpty()

            val media3 = active.associate { download ->
                val key = download.request.id
                val tracker = media3SpeedEstimators.getOrPut(key) { ProgressiveSpeedTracker() }
                val total = download.contentLength.takeIf { it > 0 } ?: 0L
                val (bps, eta) = tracker.sample(download.bytesDownloaded, total)
                key to DownloadProgress(
                    percent = download.percentDownloaded.takeIf { it >= 0f } ?: 0f,
                    bytesDownloaded = download.bytesDownloaded,
                    totalBytes = total,
                    bytesPerSecond = bps,
                    etaSeconds = eta,
                )
            }

            // Clean up trackers for finished Media3 downloads
            val staleTrackers = media3SpeedEstimators.keys - media3.keys
            staleTrackers.forEach { media3SpeedEstimators.remove(it) }

            val previousMedia3Keys = media3Keys
            media3Keys = media3.keys

            _progress.update { current ->
                current
                    .filterKeys { it !in previousMedia3Keys || it in media3 }
                    .plus(media3)
            }

            // Refresh foreground notification for in-process downloads while active.
            if (activeJobs.isNotEmpty()) {
                refreshInProcessNotification()
            }

            val hasAnyActive = media3.isNotEmpty() || activeJobs.isNotEmpty()
            delay(if (hasAnyActive) ACTIVE_POLL_MS else IDLE_POLL_MS)
        }
    }

    /**
     * Queues [episode] for download at the quality [stream] names.
     */
    fun enqueue(
        sourceId: Long,
        animeUrl: String,
        title: String,
        posterUrl: String?,
        sourceName: String,
        episode: EpisodeEntry,
        stream: StreamOption,
        subtitle: SubtitleResult? = null,
        detail: AnimeDetail? = null,
    ): Deferred<Unit> {
        start()
        detail?.let { scope.launch { cacheDetail(it) } }

        return scope.async {
            awaitReady()
            if (stream.isLocalProxy || stream.isHls || stream.isDash) {
                enqueueInProcess(
                    sourceId = sourceId,
                    animeUrl = animeUrl,
                    title = title,
                    posterUrl = posterUrl,
                    sourceName = sourceName,
                    episode = episode,
                    stream = stream,
                    subtitle = subtitle,
                )
            } else {
                enqueueMedia3(
                    sourceId = sourceId,
                    animeUrl = animeUrl,
                    title = title,
                    posterUrl = posterUrl,
                    sourceName = sourceName,
                    episode = episode,
                    stream = stream,
                    subtitle = subtitle,
                )
            }
        }
    }

    /**
     * Registers a multi-episode batch immediately with lazy per-episode stream resolution.
     *
     * The anchor episode uses [chosenStream] immediately; remaining episodes are queued as
     * [DownloadState.QUEUED] carrying server/quality/dub preferences and resolve fresh URLs
     * only when they enter an active download slot — eliminating double-resolution and URL
     * expiry while waiting in queue.
     */
    suspend fun enqueueBatchLazy(
        detail: AnimeDetail,
        episodes: List<EpisodeEntry>,
        anchorEpisodeUrl: String,
        chosenStream: StreamOption,
    ): BatchEnqueueResult {
        awaitReady()
        val uniqueEpisodes = episodes.distinctBy { it.url }
        if (uniqueEpisodes.isEmpty()) return BatchEnqueueResult(0, 0, null)

        val settings = store.currentSettings()
        val volumeId = settings.downloadVolume ?: VOLUME_INTERNAL
        val facets = chosenStream.facets
        val preferredServer = facets.server
        val preferredQuality = facets.quality.orEmpty()
        val preferredResolution = chosenStream.resolution
        val preferredDub = facets.dub.orEmpty()

        // Cache offline detail artwork ONCE per batch rather than N times.
        scope.launch { cacheDetail(detail) }

        val now = System.currentTimeMillis()
        var queued = 0
        var skipped = 0
        var error: String? = null
        val media3ToStart = mutableListOf<Pair<DownloadEntry, StreamOption>>()

        val existingList = store.currentDownloads()
        val existingByKey = existingList.associateBy { it.key }
        val newCount = uniqueEpisodes.count { ep ->
            val key = "${detail.sourceId}::${detail.url}::${ep.url}"
            key !in existingByKey
        }
        if (existingList.size + newCount > DownloadEntry.MAX_ENTRIES) {
            return BatchEnqueueResult(
                queued = 0,
                skipped = 0,
                error = "Download limit (${DownloadEntry.MAX_ENTRIES}) reached. Remove older downloads first.",
            )
        }

        val entriesToAdd = mutableListOf<DownloadEntry>()
        val isShortReels = repository.isShortReelsSource(detail.sourceId, detail.sourceName)
        uniqueEpisodes.forEachIndexed { index, episode ->
            val key = "${detail.sourceId}::${detail.url}::${episode.url}"
            val existing = existingByKey[key]
            if (existing != null && existing.state != DownloadState.FAILED) {
                skipped++
                return@forEachIndexed
            }

            val isAnchor = episode.url == anchorEpisodeUrl
            val useMedia3ForAnchor = isAnchor &&
                !chosenStream.isLocalProxy && !chosenStream.isHls && !chosenStream.isDash

            val entry = DownloadEntry(
                sourceId = detail.sourceId,
                animeUrl = detail.url,
                episodeUrl = episode.url,
                title = detail.title,
                episodeName = episode.name,
                episodeNumber = episode.number,
                posterUrl = detail.posterUrl,
                sourceName = detail.sourceName,
                streamLabel = chosenStream.label,
                isAdaptive = false,
                isRemuxed = !useMedia3ForAnchor,
                isPausable = if (useMedia3ForAnchor) true else !chosenStream.isLocalProxy && !chosenStream.isDash,
                preferredServer = preferredServer,
                preferredQuality = preferredQuality,
                preferredResolution = preferredResolution,
                preferredDub = preferredDub,
                downloadUri = if (useMedia3ForAnchor) chosenStream.url else "",
                volumeId = volumeId,
                state = DownloadState.QUEUED,
                season = episode.season ?: -1,
                imdbId = detail.imdbId,
                tmdbId = detail.tmdbId,
                isMovie = detail.isMovie,
                autoFetchSubtitle = !isShortReels,
                createdAt = now + index,
            )

            if (useMedia3ForAnchor) {
                media3ToStart += entry to chosenStream
            } else if (isAnchor) {
                pendingStreams[key] = PendingStreamContext(
                    stream = chosenStream,
                    subtitle = null,
                    queuedAtNanos = System.nanoTime(),
                )
            }
            entriesToAdd += entry
            queued++
        }

        if (entriesToAdd.isNotEmpty()) {
            val addedKeys = entriesToAdd.mapTo(HashSet()) { it.key }
            store.updateDownloads { current ->
                buildList {
                    addAll(entriesToAdd)
                    addAll(current.filterNot { it.key in addedKeys })
                }
            }
        }

        // Start any progressive anchor through Media3 immediately.
        media3ToStart.forEach { (entry, stream) ->
            dispatchMedia3Request(entry, stream, subtitle = null)
        }

        pumpQueue()
        return BatchEnqueueResult(queued = queued, skipped = skipped, error = error)
    }

    data class BatchEnqueueResult(
        val queued: Int,
        val skipped: Int,
        val error: String?,
    )

    private suspend fun enqueueMedia3(
        sourceId: Long,
        animeUrl: String,
        title: String,
        posterUrl: String?,
        sourceName: String,
        episode: EpisodeEntry,
        stream: StreamOption,
        subtitle: SubtitleResult?,
    ) {
        val settings = store.currentSettings()
        engine.useVolume(settings.downloadVolume)

        val entry = DownloadEntry(
            sourceId = sourceId,
            animeUrl = animeUrl,
            episodeUrl = episode.url,
            title = title,
            episodeName = episode.name,
            episodeNumber = episode.number,
            posterUrl = posterUrl,
            sourceName = sourceName,
            streamLabel = stream.label,
            isAdaptive = stream.isHls || stream.isDash,
            isRemuxed = false,
            isPausable = true,
            downloadUri = stream.url,
            volumeId = settings.downloadVolume ?: VOLUME_INTERNAL,
            state = DownloadState.QUEUED,
            createdAt = System.currentTimeMillis(),
        )
        store.saveDownload(entry)
        dispatchMedia3Request(entry, stream, subtitle)
    }

    private suspend fun dispatchMedia3Request(
        entry: DownloadEntry,
        stream: StreamOption,
        subtitle: SubtitleResult?,
    ) {
        val shortReels = repository.isShortReelsSource(entry.sourceId, entry.sourceName)
        if (shortReels) fetchSubtitles(entry, stream.subtitles, null, stream.headers)

        resolver.setActive(
            key = entry.key,
            sourceId = entry.sourceId,
            episodeUrl = entry.episodeUrl,
            streamLabel = stream.label,
            knownHeaders = stream.headers,
        )

        val request = DownloadRequest.Builder(entry.key, android.net.Uri.parse(stream.url))
            .setMimeType(
                when {
                    stream.isHls -> MimeTypes.APPLICATION_M3U8
                    stream.isDash -> MimeTypes.APPLICATION_MPD
                    else -> null
                },
            )
            .apply {
                if (!stream.isHls && !stream.isDash) setCustomCacheKey(entry.key)
            }
            .build()

        withContext(Dispatchers.Main) {
            DownloadService.sendAddDownload(
                context,
                MediaDownloadService::class.java,
                request,
                /* foreground = */ false,
            )
        }

        if (!shortReels) fetchSubtitles(entry, stream.subtitles, subtitle, stream.headers)
    }

    private suspend fun enqueueInProcess(
        sourceId: Long,
        animeUrl: String,
        title: String,
        posterUrl: String?,
        sourceName: String,
        episode: EpisodeEntry,
        stream: StreamOption,
        subtitle: SubtitleResult?,
    ) {
        val settings = store.currentSettings()
        val volumeId = settings.downloadVolume ?: VOLUME_INTERNAL
        val key = "$sourceId::$animeUrl::${episode.url}"
        if (activeJobs[key]?.isActive == true) return

        val pausable = stream.isHls && !stream.isLocalProxy && stream.audioTracks.isEmpty()
        val facets = stream.facets
        val entry = DownloadEntry(
            sourceId = sourceId,
            animeUrl = animeUrl,
            episodeUrl = episode.url,
            title = title,
            episodeName = episode.name,
            episodeNumber = episode.number,
            posterUrl = posterUrl,
            sourceName = sourceName,
            streamLabel = stream.label,
            isRemuxed = true,
            isPausable = pausable,
            preferredServer = facets.server,
            preferredQuality = facets.quality.orEmpty(),
            preferredResolution = stream.resolution,
            preferredDub = facets.dub.orEmpty(),
            volumeId = volumeId,
            state = DownloadState.QUEUED,
            createdAt = System.currentTimeMillis(),
        )
        pendingStreams[key] = PendingStreamContext(
            stream = stream,
            subtitle = subtitle,
            queuedAtNanos = System.nanoTime(),
        )
        store.saveDownload(entry)
        pumpQueue()
    }

    /**
     * Unified queue pump: schedules queued in-process downloads up to [maxConcurrent] taking
     * active Media3 transfers into account.
     */
    private suspend fun pumpQueue() = queueMutex.withLock {
        val entries = store.currentDownloads()
        val candidates = entries
            .filter { it.isRemuxed && it.state == DownloadState.QUEUED && activeJobs[it.key]?.isActive != true }
            .sortedWith(
                compareByDescending<DownloadEntry> { it.priority }
                    .thenBy { it.createdAt },
            )
        if (candidates.isEmpty()) return@withLock

        val wifiOnly = wifiOnlyFlag.get()
        val metered = isMetered()

        val media3Active = engine.currentManagerOrNull()
            ?.currentDownloads
            ?.count { it.state == Download.STATE_DOWNLOADING }
            ?: 0

        var runningCount = activeJobs.values.count { it.isActive } + media3Active
        val limit = maxConcurrent.get().coerceAtLeast(1)

        for (entry in candidates) {
            val pending = pendingStreams[entry.key]
            val isImmediateProxy = pending?.stream?.isLocalProxy == true

            if (wifiOnly && metered) {
                // Keep queued items paused waiting for Wi-Fi so they auto-resume when Wi-Fi returns.
                store.updateDownload(entry.key) { current ->
                    if (current.state == DownloadState.QUEUED) {
                        current.copy(
                            state = DownloadState.PAUSED,
                            pauseReason = PAUSE_REASON_WIFI,
                            errorMessage = context.getString(R.string.download_waiting_wifi),
                        )
                    } else {
                        current
                    }
                }
                continue
            }

            if (!isImmediateProxy && runningCount >= limit) {
                continue
            }

            launchInProcessJob(entry)
            if (!isImmediateProxy) runningCount++
        }
    }

    private fun launchInProcessJob(initialEntry: DownloadEntry) {
        val key = initialEntry.key
        val job = scope.launch(start = CoroutineStart.LAZY) {
            var currentEntry = initialEntry
            val volumeId = currentEntry.volumeId.ifBlank { VOLUME_INTERNAL }
            try {
                currentCoroutineContext().ensureActive()
                val latestEntry = entryFor(key) ?: return@launch
                if (latestEntry.state != DownloadState.QUEUED && latestEntry.state != DownloadState.DOWNLOADING) {
                    return@launch
                }
                currentEntry = latestEntry

                if (wifiOnlyFlag.get() && isMetered()) {
                    store.updateDownload(key) {
                        it.copy(
                            state = DownloadState.PAUSED,
                            pauseReason = PAUSE_REASON_WIFI,
                            errorMessage = context.getString(R.string.download_waiting_wifi),
                        )
                    }
                    return@launch
                }

                if (!storage.isVolumeAvailable(volumeId)) {
                    store.updateDownload(key) {
                        it.copy(
                            state = DownloadState.FAILED,
                            errorMessage = "Download storage is unavailable.",
                        )
                    }
                    return@launch
                }

                // Mark DOWNLOADING immediately so UI shows active progress during resolution.
                store.updateDownload(key) {
                    it.copy(
                        state = DownloadState.DOWNLOADING,
                        pauseReason = "",
                        errorMessage = "",
                    )
                }
                withContext(Dispatchers.Main) {
                    FfmpegDownloadService.start(context, currentEntry.title)
                }

                // Build an ordered list of server candidates so if the preferred server's link is
                // dead/broken during download, batch items automatically fail over to the next
                // server with the exact same quality.
                val pending = pendingStreams.remove(key)
                val waitedMs = pending?.let { (System.nanoTime() - it.queuedAtNanos) / 1_000_000L }
                    ?: Long.MAX_VALUE
                val initialCandidates: List<StreamOption> = if (
                    pending != null && (pending.stream.isLocalProxy || waitedMs <= STREAM_FRESHNESS_MS)
                ) {
                    listOf(pending.stream)
                } else {
                    resolveRankedCandidatesForEntry(currentEntry)
                }

                if (initialCandidates.isEmpty()) {
                    store.updateDownload(key) {
                        it.copy(
                            state = DownloadState.FAILED,
                            errorMessage = "No downloadable stream available.",
                        )
                    }
                    return@launch
                }
                currentCoroutineContext().ensureActive()

                val target = storage.remuxFile(volumeId, key)
                val shortReels = repository.isShortReelsSource(currentEntry.sourceId, currentEntry.sourceName)
                val chosenSubtitle = pending?.subtitle
                val canFailover = currentEntry.hasBatchPreferences()

                val triedServers = LinkedHashSet<String>()
                var candidateQueue = ArrayDeque(initialCandidates)
                var fetchedAllBackups = initialCandidates.size > 1 || !canFailover
                var attempts = 0
                var lastFailureMessage = "Stream download failed."

                while (attempts < MAX_SERVER_FAILOVER_ATTEMPTS) {
                    currentCoroutineContext().ensureActive()
                    if (candidateQueue.isEmpty()) {
                        if (!fetchedAllBackups && canFailover) {
                            fetchedAllBackups = true
                            val backups = resolveRankedCandidatesForEntry(
                                entry = currentEntry,
                                excludedServers = triedServers,
                                waitForAllServers = true,
                            )
                            candidateQueue.addAll(backups)
                        }
                        if (candidateQueue.isEmpty()) break
                    }

                    val actual = candidateQueue.removeFirst()
                    val serverKey = actual.facets.server.lowercase()
                    if (serverKey.isNotBlank() && !triedServers.add(serverKey)) {
                        continue
                    }
                    attempts++

                    // If a resolved candidate is progressive (not HLS/DASH/proxy), hand it off to
                    // Media3 cleanly; Media3's listener also handles same-quality failover on failure.
                    if (!actual.isLocalProxy && !actual.isHls && !actual.isDash) {
                        failedServersByKey.getOrPut(key) { ConcurrentHashMap.newKeySet() }.addAll(triedServers)
                        val updated = store.updateDownload(key) {
                            it.copy(
                                streamLabel = actual.label,
                                isRemuxed = false,
                                isPausable = true,
                                isAdaptive = false,
                                downloadUri = actual.url,
                                state = DownloadState.QUEUED,
                                errorMessage = "",
                            )
                        } ?: return@launch
                        dispatchMedia3Request(updated, actual, chosenSubtitle)
                        return@launch
                    }

                    val canUseHlsSegments = actual.isHls && !actual.isLocalProxy && actual.audioTracks.isEmpty()
                    val updated = store.updateDownload(key) {
                        it.copy(
                            streamLabel = actual.label,
                            isRemuxed = true,
                            isPausable = canUseHlsSegments,
                            state = DownloadState.DOWNLOADING,
                            errorMessage = "",
                        )
                    } ?: return@launch
                    currentEntry = updated

                    if (canUseHlsSegments) {
                        val stagingDir = storage.hlsStagingDir(volumeId, key)
                        val hlsResult = hlsDownloader.download(
                            key = key,
                            stream = actual,
                            stagingDir = stagingDir,
                            target = target,
                            preferredResolution = currentEntry.preferredResolution.takeIf { it > 0 }
                                ?: actual.resolution,
                            shouldPauseForWifi = { wifiOnlyFlag.get() && isMetered() },
                            reResolve = { resolveFreshForEntry(currentEntry) },
                            onProgress = { sample ->
                                emitThrottledProgress(
                                    key = key,
                                    progress = DownloadProgress(
                                        percent = sample.percent,
                                        bytesDownloaded = sample.bytesDownloaded,
                                        bytesPerSecond = sample.bytesPerSecond,
                                        etaSeconds = sample.etaSeconds,
                                    ),
                                )
                            },
                        )

                        when (hlsResult) {
                            HlsSegmentDownloader.Result.Completed -> {
                                failedServersByKey.remove(key)
                                finishRemuxSuccess(currentEntry, target, actual, chosenSubtitle, shortReels)
                                return@launch
                            }

                            HlsSegmentDownloader.Result.PausedForWifi -> {
                                val stagedBytes = storage.hlsStagingBytes(volumeId, key)
                                store.updateDownload(key) {
                                    it.copy(
                                        state = DownloadState.PAUSED,
                                        pauseReason = PAUSE_REASON_WIFI,
                                        sizeBytes = stagedBytes,
                                        errorMessage = context.getString(R.string.download_waiting_wifi),
                                    )
                                }
                                return@launch
                            }

                            is HlsSegmentDownloader.Result.Failed -> {
                                lastFailureMessage = hlsResult.message
                                val hasMore = canFailover &&
                                    attempts < MAX_SERVER_FAILOVER_ATTEMPTS &&
                                    (candidateQueue.isNotEmpty() || !fetchedAllBackups)
                                if (hasMore) {
                                    android.util.Log.i(
                                        TAG,
                                        "Server failover for $key: ${actual.label} failed (${hlsResult.message}), trying next server",
                                    )
                                    // Clear staged segments from the broken server before switching mirrors.
                                    storage.deleteHlsStaging(volumeId, key)
                                    runCatching { target.delete() }
                                    continue
                                }
                                // Final failure: keep staged segments on disk so manual Retry resumes.
                                val stagedBytes = storage.hlsStagingBytes(volumeId, key)
                                store.updateDownload(key) {
                                    it.copy(
                                        state = DownloadState.FAILED,
                                        sizeBytes = stagedBytes,
                                        errorMessage = hlsResult.message,
                                    )
                                }
                                return@launch
                            }

                            is HlsSegmentDownloader.Result.FallbackToFfmpeg -> {
                                android.util.Log.i(TAG, "HLS fallback to FFmpeg for $key: ${hlsResult.reason}")
                                storage.deleteHlsStaging(volumeId, key)
                                store.updateDownload(key) { it.copy(isPausable = false) }
                            }
                        }
                    }

                    // Direct FFmpeg path (DASH, local proxy, external audio tracks, or HLS fallback)
                    val media = if (shortReels) actual.copy(subtitles = emptyList()) else actual
                    val speedTracker = ProgressiveSpeedTracker()
                    val ok = ffmpeg.download(key, media, target) { written, percent ->
                        val (bps, _) = speedTracker.sample(written, 0L)
                        emitThrottledProgress(
                            key = key,
                            progress = DownloadProgress(
                                percent = percent,
                                bytesDownloaded = written,
                                bytesPerSecond = bps,
                            ),
                        )
                    }
                    currentCoroutineContext().ensureActive()

                    if (ok) {
                        failedServersByKey.remove(key)
                        finishRemuxSuccess(currentEntry, target, actual, chosenSubtitle, shortReels)
                        return@launch
                    }

                    lastFailureMessage = "Stream download failed."
                    val hasMore = canFailover &&
                        attempts < MAX_SERVER_FAILOVER_ATTEMPTS &&
                        (candidateQueue.isNotEmpty() || !fetchedAllBackups)
                    if (hasMore) {
                        android.util.Log.i(
                            TAG,
                            "Server failover for $key: ${actual.label} FFmpeg failed, trying next server",
                        )
                        runCatching { target.delete() }
                        continue
                    }
                    break
                }

                store.updateDownload(key) {
                    it.copy(
                        state = DownloadState.FAILED,
                        errorMessage = lastFailureMessage,
                    )
                }
            } catch (cancelled: CancellationException) {
                val userPaused = pausedKeys.remove(key)
                val wifiPaused = wifiPausedKeys.remove(key)
                if (userPaused || wifiPaused) {
                    withContext(NonCancellable) {
                        val stagedBytes = storage.hlsStagingBytes(volumeId, key)
                        store.updateDownload(key) {
                            it.copy(
                                state = DownloadState.PAUSED,
                                pauseReason = if (wifiPaused) PAUSE_REASON_WIFI else PAUSE_REASON_USER,
                                sizeBytes = stagedBytes.takeIf { b -> b > 0L } ?: it.sizeBytes,
                                errorMessage = if (wifiPaused) {
                                    context.getString(R.string.download_waiting_wifi)
                                } else {
                                    ""
                                },
                            )
                        }
                    }
                }
                throw cancelled
            } catch (error: Exception) {
                android.util.Log.w(TAG, "in-process download failed: $key", error)
                val stagedBytes = storage.hlsStagingBytes(volumeId, key)
                store.updateDownload(key) {
                    it.copy(
                        state = DownloadState.FAILED,
                        sizeBytes = stagedBytes.takeIf { b -> b > 0L } ?: it.sizeBytes,
                        errorMessage = error.message ?: "Download failed.",
                    )
                }
            } finally {
                progressLastEmitMs.remove(key)
                _progress.update { it - key }
                currentCoroutineContext()[Job]?.let { activeJobs.remove(key, it) }
                withContext(NonCancellable) {
                    pumpQueue()
                    stopFfmpegServiceIfIdle()
                }
            }
        }

        if (activeJobs.putIfAbsent(key, job) != null) {
            job.cancel()
            return
        }
        job.start()
    }

    private suspend fun finishRemuxSuccess(
        entry: DownloadEntry,
        target: File,
        stream: StreamOption,
        chosenSubtitle: SubtitleResult?,
        shortReels: Boolean,
    ) {
        val completed = store.updateDownload(entry.key) { latest ->
            latest.copy(
                state = DownloadState.COMPLETED,
                sizeBytes = target.length(),
                downloadUri = target.toURI().toString(),
                completedAt = System.currentTimeMillis(),
                pauseReason = "",
                errorMessage = "",
            )
        } ?: return

        // Save sidecar or user-chosen subtitles safely without risking video failure.
        // For batch downloads with no included sidecar or embedded subtitles, automatically
        // fetch the highest-downloaded online subtitle in the user's preferred language.
        if (shortReels) {
            fetchSubtitles(completed, stream.subtitles, null, stream.headers)
        } else {
            val sidecar = if (completed.isPausable) stream.subtitles else emptyList()
            val hasEmbedded = hasEmbeddedSubtitleTrack(target)
            fetchSubtitles(
                entry = completed,
                sourceTracks = sidecar,
                chosen = chosenSubtitle,
                streamHeaders = stream.headers,
                hasEmbeddedSubtitles = hasEmbedded,
            )
        }
    }

    private fun DownloadEntry.hasBatchPreferences(): Boolean =
        preferredServer.isNotBlank() || preferredQuality.isNotBlank() || preferredResolution > 0

    private suspend fun resolveFreshForEntry(entry: DownloadEntry): StreamOption? =
        resolveRankedCandidatesForEntry(entry).firstOrNull()

    private suspend fun resolveRankedCandidatesForEntry(
        entry: DownloadEntry,
        excludedServers: Set<String> = emptySet(),
        waitForAllServers: Boolean = false,
    ): List<StreamOption> {
        if (entry.hasBatchPreferences()) {
            var collected = emptyList<StreamOption>()
            var exactMatch: StreamOption? = null

            withTimeoutOrNull(RESOLVE_TIMEOUT_MS) {
                try {
                    repository.streamBatchesFlow(entry.sourceId, entry.episodeUrl).collect { result ->
                        result.onSuccess { batch ->
                            if (batch.streams.isNotEmpty()) {
                                collected = batch.streams
                                if (!waitForAllServers && excludedServers.isEmpty()) {
                                    val exact = batch.streams.firstOrNull { candidate ->
                                        candidate.url.isNotBlank() && isExactBatchStreamMatch(
                                            stream = candidate,
                                            preferredServer = entry.preferredServer,
                                            preferredQuality = entry.preferredQuality.takeIf { it.isNotBlank() },
                                            preferredResolution = entry.preferredResolution,
                                            preferredDub = entry.preferredDub.takeIf { it.isNotBlank() },
                                        )
                                    }
                                    if (exact != null) {
                                        exactMatch = exact
                                        throw ExactMatchShortCircuit
                                    }
                                }
                            }
                        }
                    }
                } catch (_: ExactMatchShortCircuit) {
                    // Short-circuited on exact preferred match.
                }
            }

            val ranked = rankBatchDownloadStreams(
                streams = collected,
                preferredServer = entry.preferredServer,
                preferredQuality = entry.preferredQuality.takeIf { it.isNotBlank() },
                preferredResolution = entry.preferredResolution,
                preferredDub = entry.preferredDub.takeIf { it.isNotBlank() },
                excludedServers = excludedServers,
            )
            return if (exactMatch != null) {
                (listOf(exactMatch!!) + ranked.filterNot { it.url == exactMatch!!.url })
            } else {
                ranked
            }
        }

        val streams = withTimeoutOrNull(RESOLVE_TIMEOUT_MS) {
            repository.streams(entry.sourceId, entry.episodeUrl).getOrNull()
        }.orEmpty()
        val picked = matchLabel(streams, entry.streamLabel)
        return listOfNotNull(picked)
    }

    private object ExactMatchShortCircuit : CancellationException("Exact match found")

    private fun emitThrottledProgress(key: String, progress: DownloadProgress) {
        val now = System.currentTimeMillis()
        val last = progressLastEmitMs[key] ?: 0L
        val isBoundary = progress.percent <= 0f || progress.percent >= 97f
        if (!isBoundary && now - last < PROGRESS_THROTTLE_MS) return
        progressLastEmitMs[key] = now
        _progress.update { it + (key to progress) }
    }

    // ------------------------------------------------------------ pause / resume / queue controls

    fun pause(key: String) {
        scope.launch {
            awaitReady()
            val entry = entryFor(key) ?: return@launch
            if (entry.isComplete || entry.state == DownloadState.PAUSED) return@launch

            if (entry.isRemuxed) {
                // Any QUEUED download can always be paused; active downloads can pause if isPausable.
                if (entry.state == DownloadState.DOWNLOADING && !entry.isPausable) {
                    android.util.Log.i(TAG, "pause refused for non-pausable FFmpeg download $key")
                    return@launch
                }
                pausedKeys.add(key)
                activeJobs[key]?.cancelAndJoin()
                val stagedBytes = storage.hlsStagingBytes(entry.volumeId, key)
                store.updateDownload(key) {
                    it.copy(
                        state = DownloadState.PAUSED,
                        pauseReason = PAUSE_REASON_USER,
                        sizeBytes = stagedBytes.takeIf { b -> b > 0L } ?: it.sizeBytes,
                        errorMessage = "",
                    )
                }
                pumpQueue()
                return@launch
            }

            withContext(Dispatchers.Main) {
                DownloadService.sendSetStopReason(
                    context,
                    MediaDownloadService::class.java,
                    key,
                    STOP_REASON_USER,
                    /* foreground = */ false,
                )
            }
            store.updateDownload(key) {
                it.copy(state = DownloadState.PAUSED, pauseReason = PAUSE_REASON_USER)
            }
        }
    }

    fun resume(key: String) {
        scope.launch {
            awaitReady()
            failedServersByKey.remove(key)
            val entry = entryFor(key) ?: return@launch
            if (entry.isComplete) return@launch

            if (entry.isRemuxed) {
                if (activeJobs[key]?.isActive == true) return@launch

                if (entry.state == DownloadState.FAILED &&
                    repository.isShortReelsSource(entry.sourceId, entry.sourceName)
                ) {
                    val detail = store.offlineDetail(entry.sourceId, entry.animeUrl)?.toDetail()
                        ?: repository.detail(entry.sourceId, entry.animeUrl).getOrNull()
                    val episode = detail?.episodes?.firstOrNull { it.url == entry.episodeUrl }
                    if (detail != null && episode != null) {
                        enqueueShortReels(detail, listOf(episode))
                        return@launch
                    }
                }

                // Route straight back through the unified scheduler so concurrency, Wi-Fi,
                // cancellation, and staged HLS resume all work identically to enqueue().
                store.updateDownload(key) {
                    it.copy(
                        state = DownloadState.QUEUED,
                        pauseReason = "",
                        errorMessage = "",
                    )
                }
                pumpQueue()
                return@launch
            }

            resolver.setActive(
                key = key,
                sourceId = entry.sourceId,
                episodeUrl = entry.episodeUrl,
                streamLabel = entry.streamLabel,
            )

            if (entry.state == DownloadState.FAILED) {
                retryingKeys.add(key)
                try {
                    withContext(Dispatchers.Main) {
                        DownloadService.sendRemoveDownload(
                            context,
                            MediaDownloadService::class.java,
                            key,
                            /* foreground = */ false,
                        )
                    }
                    store.updateDownload(key) {
                        it.copy(
                            state = DownloadState.QUEUED,
                            sizeBytes = 0L,
                            pauseReason = "",
                            errorMessage = "",
                        )
                    }
                    requeueMedia3(entry)
                } finally {
                    // Brief delay ensures Media3's async onDownloadRemoved callback sees retryingKeys.
                    scope.launch {
                        delay(1_500L)
                        retryingKeys.remove(key)
                    }
                }
                return@launch
            }

            withContext(Dispatchers.Main) {
                DownloadService.sendSetStopReason(
                    context,
                    MediaDownloadService::class.java,
                    key,
                    Download.STOP_REASON_NONE,
                    /* foreground = */ false,
                )
            }
            store.updateDownload(key) {
                it.copy(
                    state = DownloadState.QUEUED,
                    pauseReason = "",
                    errorMessage = "",
                )
            }
        }
    }

    /** Pauses every active or queued download that supports pausing. */
    fun pauseAll() {
        scope.launch {
            awaitReady()
            val targets = store.currentDownloads().filter {
                it.isActive && (it.state == DownloadState.QUEUED || it.canPause)
            }
            targets.forEach { entry ->
                if (entry.isRemuxed) {
                    pausedKeys.add(entry.key)
                    activeJobs[entry.key]?.cancel()
                } else {
                    withContext(Dispatchers.Main) {
                        DownloadService.sendSetStopReason(
                            context,
                            MediaDownloadService::class.java,
                            entry.key,
                            STOP_REASON_USER,
                            /* foreground = */ false,
                        )
                    }
                }
            }
            val targetKeys = targets.mapTo(HashSet()) { it.key }
            store.updateDownloads { list ->
                list.map { entry ->
                    if (entry.key in targetKeys) {
                        val staged = if (entry.isRemuxed) storage.hlsStagingBytes(entry.volumeId, entry.key) else 0L
                        entry.copy(
                            state = DownloadState.PAUSED,
                            pauseReason = PAUSE_REASON_USER,
                            sizeBytes = staged.takeIf { it > 0L } ?: entry.sizeBytes,
                        )
                    } else {
                        entry
                    }
                }
            }
        }
    }

    /** Resumes all paused downloads across both engines. */
    fun resumeAll() {
        scope.launch {
            awaitReady()
            val paused = store.currentDownloads().filter { it.state == DownloadState.PAUSED }
            if (paused.isEmpty()) return@launch
            paused.forEach { entry ->
                if (!entry.isRemuxed) {
                    resolver.setActive(
                        key = entry.key,
                        sourceId = entry.sourceId,
                        episodeUrl = entry.episodeUrl,
                        streamLabel = entry.streamLabel,
                    )
                    withContext(Dispatchers.Main) {
                        DownloadService.sendSetStopReason(
                            context,
                            MediaDownloadService::class.java,
                            entry.key,
                            Download.STOP_REASON_NONE,
                            /* foreground = */ false,
                        )
                    }
                }
            }
            val pausedSet = paused.mapTo(HashSet()) { it.key }
            store.updateDownloads { list ->
                list.map { entry ->
                    if (entry.key in pausedSet) {
                        entry.copy(state = DownloadState.QUEUED, pauseReason = "", errorMessage = "")
                    } else {
                        entry
                    }
                }
            }
            pumpQueue()
        }
    }

    /** Retries every failed download in the library. */
    fun retryAllFailed() {
        scope.launch {
            awaitReady()
            val failed = store.currentDownloads().filter { it.state == DownloadState.FAILED }
            failed.forEach { resume(it.key) }
        }
    }

    /** Moves a queued download to the front of the queue so it starts next. */
    fun prioritize(key: String) {
        scope.launch {
            awaitReady()
            store.updateDownloads { list ->
                val maxPrio = list.maxOfOrNull { it.priority } ?: 0
                list.map { entry ->
                    if (entry.key == key && entry.state == DownloadState.QUEUED) {
                        entry.copy(priority = maxPrio + 1)
                    } else {
                        entry
                    }
                }
            }
            pumpQueue()
        }
    }

    private suspend fun requeueMedia3(entry: DownloadEntry) {
        val match = resolveFreshForEntry(entry)
        if (match == null) {
            store.updateDownload(entry.key) {
                it.copy(state = DownloadState.FAILED, errorMessage = "No downloadable stream available.")
            }
            return
        }

        // If the newly resolved stream is HLS/DASH/local-proxy, hand it to the in-process
        // resumable HLS / FFmpeg pipeline instead of sending it back to Media3.
        if (match.isLocalProxy || match.isHls || match.isDash) {
            pendingStreams[entry.key] = PendingStreamContext(
                stream = match,
                subtitle = null,
                queuedAtNanos = System.nanoTime(),
            )
            store.updateDownload(entry.key) {
                it.copy(
                    streamLabel = match.label,
                    isRemuxed = true,
                    isPausable = match.isHls && !match.isLocalProxy && match.audioTracks.isEmpty(),
                    isAdaptive = false,
                    state = DownloadState.QUEUED,
                    errorMessage = "",
                )
            }
            pumpQueue()
            return
        }

        val updated = store.updateDownload(entry.key) {
            it.copy(
                streamLabel = match.label,
                downloadUri = match.url,
                isAdaptive = false,
                isRemuxed = false,
                isPausable = true,
                state = DownloadState.QUEUED,
                errorMessage = "",
            )
        } ?: return

        dispatchMedia3Request(updated, match, subtitle = null)
    }

    // ------------------------------------------------------------ removal / cancellation

    /** Cancels a download and deletes its media, staged segments, and subtitles. */
    fun remove(key: String) {
        scope.launch {
            awaitReady()
            removeInternal(listOf(key))
        }
    }

    /** Cancels and deletes multiple downloads atomically and cleans up offline details. */
    fun removeMany(keys: Collection<String>) {
        val unique = keys.distinct()
        if (unique.isEmpty()) return
        scope.launch {
            awaitReady()
            removeInternal(unique)
        }
    }

    private suspend fun removeInternal(keys: List<String>) {
        val keySet = keys.toSet()
        val before = store.currentDownloads()
        val targets = before.filter { it.key in keySet }

        // If every episode of a show is being deleted, cancel any active batch coordinator too.
        val touchedTitleKeys = targets.map { it.titleKey }.distinct()
        touchedTitleKeys.forEach { titleKey ->
            val allOfTitleRemoved = before
                .filter { it.titleKey == titleKey }
                .all { it.key in keySet }
            if (allOfTitleRemoved) {
                onCancelTitleBatch?.invoke(titleKey)
                shortReelsQueue.cancel(titleKey)
            }
        }

        // Remove entries from the store first so no in-flight callback can update them, then stop jobs.
        store.updateDownloads { list -> list.filterNot { it.key in keySet } }

        for (key in keys) {
            val entry = targets.firstOrNull { it.key == key }
            val volumeId = entry?.volumeId
            pausedKeys.remove(key)
            wifiPausedKeys.remove(key)
            pendingStreams.remove(key)
            failedServersByKey.remove(key)
            if (ffmpeg.isRunning(key)) ffmpeg.cancel(key)
            activeJobs[key]?.cancelAndJoin()
            storage.deleteHlsStaging(volumeId, key)
            if (entry?.isRemuxed == true) {
                runCatching { storage.remuxFile(volumeId, key).delete() }
            }
            withContext(Dispatchers.Main) {
                DownloadService.sendRemoveDownload(
                    context,
                    MediaDownloadService::class.java,
                    key,
                    /* foreground = */ false,
                )
            }
            storage.deleteSubtitles(volumeId, key)
            resolver.clearActive(key)
            _progress.update { it - key }
        }

        val remaining = store.currentDownloads()
        touchedTitleKeys.forEach { titleKey ->
            val stillHasEpisodes = remaining.any { it.titleKey == titleKey }
            if (!stillHasEpisodes) {
                val volumeId = targets.firstOrNull { it.titleKey == titleKey }?.volumeId
                storage.deleteArtwork(volumeId, titleKey)
                store.removeOfflineDetail(titleKey)
            }
        }

        pumpQueue()
        stopFfmpegServiceIfIdle()
    }

    /**
     * Cancels every download (including active batch/short-reel queues), deletes every media file,
     * HLS staging directory, subtitle, and offline detail, and clears the registry.
     *
     * Suspending so callers (e.g. Settings → Clear all downloads) wait for disk cleanup to finish
     * before refreshing storage figures.
     */
    suspend fun removeAll() {
        awaitReady()
        onCancelAllBatches?.invoke()
        shortReelsQueue.cancelAll()

        val entries = store.currentDownloads()
        pausedKeys.clear()
        wifiPausedKeys.clear()
        pendingStreams.clear()
        failedServersByKey.clear()

        // Cancel all active in-process jobs first.
        entries.forEach { entry ->
            if (ffmpeg.isRunning(entry.key)) ffmpeg.cancel(entry.key)
            activeJobs[entry.key]?.cancelAndJoin()
        }
        activeJobs.values.toList().forEach { it.cancelAndJoin() }

        entries.forEach { entry ->
            storage.deleteHlsStaging(entry.volumeId, entry.key)
            if (entry.isRemuxed) {
                runCatching { storage.remuxFile(entry.volumeId, entry.key).delete() }
            }
            storage.deleteSubtitles(entry.volumeId, entry.key)
            storage.deleteArtwork(entry.volumeId, entry.titleKey)
            store.removeOfflineDetail(entry.titleKey)
            resolver.clearActive(entry.key)
        }

        withContext(Dispatchers.Main) {
            DownloadService.sendRemoveAllDownloads(
                context,
                MediaDownloadService::class.java,
                /* foreground = */ false,
            )
        }

        _progress.value = emptyMap()
        store.clearDownloads()
        stopFfmpegServiceIfIdle()
    }

    // ------------------------------------------------------------ settings & Wi-Fi monitor

    /** Applies the concurrency preference live across both Media3 and the unified queue. */
    fun applyConcurrency(count: Int) {
        val clamped = count.coerceIn(DOWNLOAD_CONCURRENCY_MIN, DOWNLOAD_CONCURRENCY_MAX)
        maxConcurrent.set(clamped)
        engine.useConcurrency(clamped)
        scope.launch {
            awaitReady()
            pumpQueue()
        }
    }

    /** Applies the Wi-Fi-only preference live to Media3 AND active/paused HLS downloads. */
    fun applyRequirements(wifiOnly: Boolean) {
        wifiOnlyFlag.set(wifiOnly)
        val requirements = if (wifiOnly) {
            Requirements(Requirements.NETWORK_UNMETERED)
        } else {
            Requirements(Requirements.NETWORK)
        }
        scope.launch(Dispatchers.Main) {
            DownloadService.sendSetRequirements(
                context,
                MediaDownloadService::class.java,
                requirements,
                /* foreground = */ false,
            )
        }
        scope.launch {
            awaitReady()
            if (!wifiOnly) {
                resumeWifiPausedDownloads()
            } else if (isMetered()) {
                pauseActiveForWifi()
            }
        }
    }

    /** Updates the target download storage volume safely (without aborting in-flight Media3 jobs). */
    fun applyVolume(volumeId: String?) {
        scope.launch {
            awaitReady()
            engine.useVolume(volumeId)
        }
    }

    private fun registerNetworkMonitor() {
        if (!networkCallbackRegistered.compareAndSet(false, true)) return
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        runCatching {
            cm.registerNetworkCallback(
                request,
                object : ConnectivityManager.NetworkCallback() {
                    override fun onCapabilitiesChanged(
                        network: Network,
                        caps: NetworkCapabilities,
                    ) {
                        val unmetered = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
                        if (!wifiOnlyFlag.get()) return
                        scope.launch {
                            if (unmetered) {
                                resumeWifiPausedDownloads()
                            } else {
                                pauseActiveForWifi()
                            }
                        }
                    }

                    override fun onLost(network: Network) {
                        if (!wifiOnlyFlag.get()) return
                        scope.launch {
                            if (isMetered()) pauseActiveForWifi()
                        }
                    }
                },
            )
        }
    }

    private suspend fun pauseActiveForWifi() {
        val activePausable = store.currentDownloads().filter {
            it.isRemuxed && it.isActive && (it.state == DownloadState.QUEUED || it.isPausable)
        }
        if (activePausable.isEmpty()) return
        activePausable.forEach { entry ->
            wifiPausedKeys.add(entry.key)
            activeJobs[entry.key]?.cancel()
        }
        val keys = activePausable.mapTo(HashSet()) { it.key }
        store.updateDownloads { list ->
            list.map { entry ->
                if (entry.key in keys) {
                    val staged = storage.hlsStagingBytes(entry.volumeId, entry.key)
                    entry.copy(
                        state = DownloadState.PAUSED,
                        pauseReason = PAUSE_REASON_WIFI,
                        sizeBytes = staged.takeIf { it > 0L } ?: entry.sizeBytes,
                        errorMessage = context.getString(R.string.download_waiting_wifi),
                    )
                } else {
                    entry
                }
            }
        }
    }

    private suspend fun resumeWifiPausedDownloads() {
        val waiting = store.currentDownloads().filter {
            it.isRemuxed && it.state == DownloadState.PAUSED && it.pauseReason == PAUSE_REASON_WIFI
        }
        if (waiting.isEmpty()) return
        val keys = waiting.mapTo(HashSet()) { it.key }
        store.updateDownloads { list ->
            list.map { entry ->
                if (entry.key in keys) {
                    entry.copy(state = DownloadState.QUEUED, pauseReason = "", errorMessage = "")
                } else {
                    entry
                }
            }
        }
        pumpQueue()
    }

    // ------------------------------------------------------------ foreground notification snapshot

    data class ActiveNotificationSnapshot(
        val primaryTitle: String,
        val primaryEpisode: String,
        val percent: Int,
        val indeterminate: Boolean,
        val bytesPerSecond: Long,
        val activeCount: Int,
        val queuedCount: Int,
        val hasPausable: Boolean,
    )

    private suspend fun refreshInProcessNotification() {
        val snapshot = buildNotificationSnapshot() ?: return
        withContext(Dispatchers.Main) {
            FfmpegDownloadService.updateNotification(context, snapshot)
        }
    }

    private suspend fun buildNotificationSnapshot(): ActiveNotificationSnapshot? {
        val entries = store.currentDownloads()
        val downloading = entries.filter { it.isRemuxed && it.state == DownloadState.DOWNLOADING }
        val queued = entries.count { it.isRemuxed && it.state == DownloadState.QUEUED }
        val primary = downloading.firstOrNull() ?: return null
        val live = _progress.value[primary.key]
        val pct = (live?.percent ?: 0f).toInt().coerceIn(0, 100)
        val epLabel = primary.episodeName.ifBlank {
            primary.episodeNumber.takeIf { it >= 0f }?.let { n ->
                val clean = if (n % 1f == 0f) n.toInt().toString() else n.toString()
                "Ep $clean"
            }.orEmpty()
        }
        return ActiveNotificationSnapshot(
            primaryTitle = primary.title,
            primaryEpisode = epLabel,
            percent = pct,
            indeterminate = pct <= 0,
            bytesPerSecond = live?.bytesPerSecond ?: 0L,
            activeCount = downloading.size,
            queuedCount = queued,
            hasPausable = downloading.any { it.isPausable } || queued > 0,
        )
    }

    // ------------------------------------------------------------ temp file adoption & subtitles

    suspend fun adoptTempFile(
        tempFile: File,
        sourceId: Long,
        animeUrl: String,
        title: String,
        posterUrl: String?,
        sourceName: String,
        episode: EpisodeEntry,
        stream: StreamOption,
        detail: AnimeDetail? = null,
    ): Boolean = withContext(Dispatchers.IO) {
        if (!tempFile.isFile || tempFile.length() == 0L) return@withContext false
        awaitReady()
        val settings = store.currentSettings()
        val volumeId = settings.downloadVolume ?: VOLUME_INTERNAL

        val entry = DownloadEntry(
            sourceId = sourceId,
            animeUrl = animeUrl,
            episodeUrl = episode.url,
            title = title,
            episodeName = episode.name,
            episodeNumber = episode.number,
            posterUrl = posterUrl,
            sourceName = sourceName,
            streamLabel = stream.label,
            isAdaptive = false,
            isRemuxed = true,
            volumeId = volumeId,
            state = DownloadState.COMPLETED,
            createdAt = System.currentTimeMillis(),
        )
        val target = storage.remuxFile(volumeId, entry.key)
        val moved = tempFile.renameTo(target) || runCatching {
            tempFile.copyTo(target, overwrite = true)
            tempFile.delete()
            true
        }.getOrDefault(false)
        if (!moved) return@withContext false

        store.saveDownload(
            entry.copy(
                sizeBytes = target.length(),
                downloadUri = target.toURI().toString(),
                completedAt = System.currentTimeMillis(),
            ),
        )
        detail?.let { cacheDetail(it) }
        fetchSubtitles(entry, emptyList(), null, stream.headers)
        true
    }

    private suspend fun fetchSubtitles(
        entry: DownloadEntry,
        sourceTracks: List<SubtitleOption>,
        chosen: SubtitleResult?,
        streamHeaders: Map<String, String> = emptyMap(),
        hasEmbeddedSubtitles: Boolean = false,
    ) {
        val subtitles = subtitleRepository ?: return
        val saved = saveSourceTracks(entry, sourceTracks, streamHeaders)
        if (saved.isNotEmpty()) {
            appendSubtitles(entry.key, saved)
            return
        }

        val result = chosen ?: if (entry.autoFetchSubtitle && !hasEmbeddedSubtitles) {
            autoFindBestOnlineSubtitle(entry, subtitles)
        } else {
            null
        } ?: return

        runCatching {
            val option = subtitles.downloadForOffline(
                result = result,
                targetDir = storage.subtitleDir(entry.volumeId, entry.key),
            ) ?: return@runCatching

            appendSubtitles(
                entry.key,
                listOf(
                    DownloadedSubtitle(
                        url = option.url,
                        label = option.label,
                        language = option.language,
                    ),
                ),
            )
        }
    }

    /**
     * Searches online subtitle providers for a batch-downloaded episode with no included
     * subtitles and returns the highest-downloaded match in the user's preferred language.
     */
    private suspend fun autoFindBestOnlineSubtitle(
        entry: DownloadEntry,
        subtitles: SubtitleRepository,
    ): SubtitleResult? {
        val season = entry.season.takeIf { it > 0 }
        val query = SubtitleQuery.forEpisode(
            imdbId = entry.imdbId,
            tmdbId = entry.tmdbId,
            title = entry.title,
            isMovie = entry.isMovie,
            season = season,
            episodeNumber = entry.episodeNumber.takeIf { it >= 0f },
            storedLanguage = store.currentSettings().subtitleLanguage,
        ) ?: return null

        val results = runCatching { subtitles.search(query) }.getOrDefault(emptyList())
        return pickHighestDownloadedSubtitle(results)
    }

    /** Fast local container inspection to avoid fetching online subtitles when soft subs exist. */
    private fun hasEmbeddedSubtitleTrack(file: File): Boolean {
        if (!file.isFile || file.length() <= 0L) return false
        val extractor = android.media.MediaExtractor()
        return try {
            extractor.setDataSource(file.absolutePath)
            for (i in 0 until extractor.trackCount) {
                val mime = extractor.getTrackFormat(i)
                    .getString(android.media.MediaFormat.KEY_MIME)
                    ?.lowercase()
                    .orEmpty()
                if (mime.startsWith("text/") ||
                    mime.contains("subrip") ||
                    mime.contains("ttml") ||
                    mime.contains("subtitle") ||
                    mime.contains("dvbsubs") ||
                    mime.contains("pgs") ||
                    mime.contains("vobsub") ||
                    mime.startsWith("application/cea-")
                ) {
                    return true
                }
            }
            false
        } catch (_: Exception) {
            false
        } finally {
            runCatching { extractor.release() }
        }
    }

    private suspend fun saveSourceTracks(
        entry: DownloadEntry,
        tracks: List<SubtitleOption>,
        streamHeaders: Map<String, String>,
    ): List<DownloadedSubtitle> {
        val available = downloadableSubtitleTracks(tracks)
        if (available.isEmpty()) return emptyList()
        val dir = storage.subtitleDir(entry.volumeId, entry.key)

        return available.mapIndexedNotNull { index, track ->
            runCatching {
                val text = subtitleRepository?.rawText(track.url, streamHeaders).orEmpty()
                if (text.isBlank()) return@runCatching null
                val extension = track.url.substringBefore('?').substringAfterLast('.', "vtt")
                    .takeIf { it.length in 3..4 } ?: "vtt"
                val safeLang = track.language.filter(Char::isLetterOrDigit).ifBlank { "sub" }
                val file = File(dir, "src-$index-$safeLang.$extension")
                file.writeText(text)
                DownloadedSubtitle(
                    url = file.toURI().toString(),
                    label = track.label,
                    language = track.language,
                )
            }.getOrNull()
        }
    }

    private suspend fun appendSubtitles(key: String, tracks: List<DownloadedSubtitle>) {
        if (tracks.isEmpty()) return
        store.updateDownload(key) { current ->
            val merged = (current.subtitleTracks + tracks).distinctBy { it.url }
            current.copy(subtitleTracks = merged)
        }
    }

    private suspend fun cacheDetail(detail: AnimeDetail) {
        val volumeId = store.currentSettings().downloadVolume ?: VOLUME_INTERNAL
        val titleKey = "${detail.sourceId}::${detail.url}"

        val poster = detail.posterUrl?.let { url ->
            cacheImage(url, storage.artworkFile(volumeId, titleKey, "poster"))
        }
        val backdrop = detail.backdropUrl?.let { url ->
            cacheImage(url, storage.artworkFile(volumeId, titleKey, "backdrop"))
        }

        store.saveOfflineDetail(
            OfflineDetail.from(
                detail = detail,
                posterPath = poster,
                backdropPath = backdrop,
                savedAt = System.currentTimeMillis(),
            ),
        )
    }

    private suspend fun cacheImage(url: String, target: File): String? =
        withContext(Dispatchers.IO) {
            if (target.exists() && target.length() > 0) return@withContext target.absolutePath
            runCatching {
                val connection = (java.net.URL(url).openConnection() as java.net.HttpURLConnection)
                    .apply {
                        connectTimeout = ARTWORK_TIMEOUT_MS
                        readTimeout = ARTWORK_TIMEOUT_MS
                        instanceFollowRedirects = true
                    }
                connection.inputStream.use { input ->
                    target.outputStream().use { output -> input.copyTo(output) }
                }
                connection.disconnect()
                target.absolutePath.takeIf { target.length() > 0 }
            }.getOrElse {
                target.delete()
                null
            }
        }

    // ------------------------------------------------------------ startup reconciliation

    /**
     * Brings the registry back in line with disk and re-hydrates [DownloadStreamResolver] for
     * Media3 downloads that survived a process restart.
     */
    private suspend fun reconcile() {
        val manager = engine.manager()
        val known = mutableMapOf<String, Download>()

        manager.downloadIndex.getDownloads().use { cursor ->
            while (cursor.moveToNext()) {
                val download = cursor.download
                known[download.request.id] = download
            }
        }

        val entries = store.currentDownloads()

        val reconciled = entries.mapNotNull { entry ->
            if (!storage.isVolumeAvailable(entry.volumeId)) return@mapNotNull entry

            if (entry.isRemuxed) {
                val file = storage.remuxFile(entry.volumeId, entry.key)
                val stagedBytes = storage.hlsStagingBytes(entry.volumeId, entry.key)
                val reconciledRemux = reconcileRemuxedEntry(
                    entry = entry,
                    remuxFileBytes = file.length(),
                    stagedBytes = stagedBytes,
                )
                // Clean up truncated partial .mkv written by an interrupted non-pausable FFmpeg run.
                if (entry.state != DownloadState.COMPLETED && file.length() > 0L) {
                    runCatching { file.delete() }
                }
                return@mapNotNull reconciledRemux
            }

            val download = known[entry.key] ?: return@mapNotNull null

            val adaptive = entry.isAdaptive ||
                download.request.mimeType == MimeTypes.APPLICATION_M3U8 ||
                download.request.mimeType == MimeTypes.APPLICATION_MPD

            val orphaned = download.state == Download.STATE_COMPLETED &&
                !adaptive &&
                download.request.customCacheKey == null

            val nextState = if (orphaned) {
                DownloadState.FAILED
            } else {
                download.state.toDownloadState()
            }

            // Re-hydrate resolver so Media3 downloads resumed after restart/reboot can refresh
            // expired URLs and headers instead of immediately 403-ing.
            if (nextState == DownloadState.QUEUED ||
                nextState == DownloadState.DOWNLOADING ||
                nextState == DownloadState.PAUSED
            ) {
                resolver.setActive(
                    key = entry.key,
                    sourceId = entry.sourceId,
                    episodeUrl = entry.episodeUrl,
                    streamLabel = entry.streamLabel,
                )
            }

            entry.copy(
                state = nextState,
                isPausable = true,
                sizeBytes = download.bytesDownloaded,
                completedAt = if (download.state == Download.STATE_COMPLETED && !orphaned) {
                    entry.completedAt.takeIf { it > 0 } ?: System.currentTimeMillis()
                } else {
                    entry.completedAt
                },
            )
        }

        store.replaceDownloads(reconciled)
    }

    private suspend fun stopFfmpegServiceIfIdle() {
        val stillRunning = activeJobs.values.any { it.isActive } ||
            store.currentDownloads().any { ffmpeg.isRunning(it.key) }
        val preparing = shortReelsQueue.states.value.values.any { it.isRunning }
        if (!stillRunning && !preparing) {
            withContext(Dispatchers.Main) { FfmpegDownloadService.stop(context) }
        }
    }

    private suspend fun entryFor(key: String): DownloadEntry? =
        store.currentDownloads().firstOrNull { it.key == key }

    private val listener = object : DownloadManager.Listener {
        override fun onDownloadChanged(
            downloadManager: DownloadManager,
            download: Download,
            finalException: Exception?,
        ) {
            if (download.state == Download.STATE_FAILED) {
                android.util.Log.w(
                    TAG,
                    "download failed: ${download.request.id} " +
                        "uri=${download.request.uri} " +
                        "mime=${download.request.mimeType} " +
                        "bytes=${download.bytesDownloaded} " +
                        "reason=${finalException?.javaClass?.simpleName}: " +
                        finalException?.message,
                    finalException,
                )
            }

            scope.launch {
                val key = download.request.id
                val next = download.state.toDownloadState()
                if (next == DownloadState.COMPLETED) {
                    resolver.clearActive(key)
                    failedServersByKey.remove(key)
                }

                // Automatic same-quality server failover when a batch Media3 progressive link fails.
                if (next == DownloadState.FAILED) {
                    val existing = entryFor(key)
                    if (existing != null && existing.hasBatchPreferences()) {
                        val tried = failedServersByKey.getOrPut(key) { ConcurrentHashMap.newKeySet() }
                        val failedServer = existing.streamLabel.substringBefore('·').trim().lowercase()
                        if (failedServer.isNotBlank()) tried.add(failedServer)
                        if (tried.size < MAX_SERVER_FAILOVER_ATTEMPTS) {
                            val backup = resolveRankedCandidatesForEntry(
                                entry = existing,
                                excludedServers = tried,
                                waitForAllServers = true,
                            ).firstOrNull()
                            if (backup != null) {
                                android.util.Log.i(
                                    TAG,
                                    "Media3 server failover for $key: ${existing.streamLabel} failed -> trying ${backup.label}",
                                )
                                retryingKeys.add(key)
                                withContext(Dispatchers.Main) {
                                    DownloadService.sendRemoveDownload(
                                        context,
                                        MediaDownloadService::class.java,
                                        key,
                                        /* foreground = */ false,
                                    )
                                }
                                if (backup.isLocalProxy || backup.isHls || backup.isDash) {
                                    pendingStreams[key] = PendingStreamContext(
                                        stream = backup,
                                        subtitle = null,
                                        queuedAtNanos = System.nanoTime(),
                                    )
                                    store.updateDownload(key) {
                                        it.copy(
                                            streamLabel = backup.label,
                                            isRemuxed = true,
                                            isPausable = backup.isHls && !backup.isLocalProxy && backup.audioTracks.isEmpty(),
                                            isAdaptive = false,
                                            state = DownloadState.QUEUED,
                                            sizeBytes = 0L,
                                            errorMessage = "",
                                        )
                                    }
                                    pumpQueue()
                                } else {
                                    val updated = store.updateDownload(key) {
                                        it.copy(
                                            streamLabel = backup.label,
                                            downloadUri = backup.url,
                                            state = DownloadState.QUEUED,
                                            sizeBytes = 0L,
                                            errorMessage = "",
                                        )
                                    }
                                    if (updated != null) {
                                        dispatchMedia3Request(updated, backup, subtitle = null)
                                    }
                                }
                                scope.launch {
                                    delay(1_500L)
                                    retryingKeys.remove(key)
                                }
                                return@launch
                            }
                        }
                    }
                }

                val errorMsg = if (next == DownloadState.FAILED) {
                    finalException?.message?.take(120) ?: "Download failed."
                } else {
                    ""
                }

                store.updateDownload(key) { entry ->
                    if (entry.state == next &&
                        entry.sizeBytes == download.bytesDownloaded &&
                        entry.errorMessage == errorMsg
                    ) {
                        entry
                    } else {
                        entry.copy(
                            state = next,
                            sizeBytes = download.bytesDownloaded,
                            errorMessage = errorMsg,
                            pauseReason = if (next == DownloadState.PAUSED) {
                                entry.pauseReason.ifBlank { PAUSE_REASON_USER }
                            } else {
                                ""
                            },
                            completedAt = if (next == DownloadState.COMPLETED) {
                                System.currentTimeMillis()
                            } else {
                                entry.completedAt
                            },
                        )
                    }
                }

                if (next == DownloadState.COMPLETED ||
                    next == DownloadState.FAILED ||
                    next == DownloadState.PAUSED
                ) {
                    pumpQueue()
                }
            }
        }

        override fun onDownloadRemoved(
            downloadManager: DownloadManager,
            download: Download,
        ) {
            val key = download.request.id
            _progress.update { it - key }
            // Do not wipe resolver entry if this removal is part of a FAILED retry replacement.
            if (key !in retryingKeys) {
                resolver.clearActive(key)
            }
        }
    }

    private fun isMetered(): Boolean = runCatching {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
        caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)?.not() ?: false
    }.getOrDefault(false)

    private companion object {
        const val TAG = "WbDownload"
        const val STOP_REASON_USER = 1
        const val PAUSE_REASON_USER = "user"
        const val PAUSE_REASON_WIFI = "wifi"
        const val ACTIVE_POLL_MS = 500L
        const val IDLE_POLL_MS = 2_000L
        const val PROGRESS_THROTTLE_MS = 350L
        const val STREAM_FRESHNESS_MS = 15_000L
        const val RESOLVE_TIMEOUT_MS = 35_000L
        const val MAX_SERVER_FAILOVER_ATTEMPTS = 4
    }
}

/**
 * Picks the highest-downloaded online subtitle result for batch auto-subtitle download.
 *
 * Prefers the highest `downloads` count; breaks ties in favor of non-hearing-impaired tracks,
 * and falls back to the first non-HI (or first overall) track when providers do not report counts.
 */
internal fun pickHighestDownloadedSubtitle(results: List<SubtitleResult>): SubtitleResult? {
    if (results.isEmpty()) return null
    val hasCounts = results.any { it.downloads > 0L }
    if (!hasCounts) {
        return results.firstOrNull { !it.hearingImpaired } ?: results.first()
    }
    return results.sortedWith(
        compareByDescending<SubtitleResult> { it.downloads }
            .thenBy { it.hearingImpaired },
    ).first()
}

/**
 * Pure reconciliation rule for remuxed / HLS-staged entries after an app restart.
 *
 *  * `COMPLETED`: kept iff the final `.mkv` exists (> 0 bytes); otherwise dropped.
 *  * `QUEUED`: preserved so queued batch downloads survive restarts and resume automatically.
 *  * `PAUSED`: preserved with real staged bytes so paused HLS downloads resume where they left off.
 *  * `DOWNLOADING` (interrupted by crash/OS kill):
 *      - if staged HLS segments exist (`stagedBytes > 0`) or `isPausable`, resume cleanly as `QUEUED`
 *        (retaining staged bytes);
 *      - otherwise mark `FAILED` so the user gets an immediate Retry button instead of a permanently
 *        stuck `DOWNLOADING` row.
 *  * `FAILED`: preserved so the user can retry or delete it.
 */
internal fun reconcileRemuxedEntry(
    entry: DownloadEntry,
    remuxFileBytes: Long,
    stagedBytes: Long,
): DownloadEntry? = when (entry.state) {
    DownloadState.COMPLETED -> if (remuxFileBytes > 0L) {
        entry.copy(sizeBytes = remuxFileBytes, errorMessage = "", pauseReason = "")
    } else {
        null
    }

    DownloadState.QUEUED -> entry.copy(
        sizeBytes = stagedBytes.takeIf { it > 0L } ?: entry.sizeBytes,
    )

    DownloadState.PAUSED -> entry.copy(
        sizeBytes = stagedBytes.takeIf { it > 0L } ?: entry.sizeBytes,
    )

    DownloadState.DOWNLOADING -> if (entry.isPausable || stagedBytes > 0L) {
        entry.copy(
            state = DownloadState.QUEUED,
            isPausable = true,
            sizeBytes = stagedBytes,
            errorMessage = "",
        )
    } else {
        entry.copy(
            state = DownloadState.FAILED,
            sizeBytes = 0L,
            errorMessage = "Interrupted — tap to retry",
        )
    }

    DownloadState.FAILED -> entry.copy(
        sizeBytes = stagedBytes.takeIf { it > 0L } ?: 0L,
    )
}

/** Live progress for one running download. */
data class DownloadProgress(
    val percent: Float,
    val bytesDownloaded: Long,
    /**
     * Total size, or zero when it is not knowable.
     *
     * Only a progressive file reports a length up front. A segmented download has no total
     * until its last segment arrives.
     */
    val totalBytes: Long = 0L,
    /** Smoothed transfer speed in bytes/sec, or 0 when not yet measured. */
    val bytesPerSecond: Long = 0L,
    /** Estimated remaining seconds, or -1 when unknown. */
    val etaSeconds: Long = -1L,
)

/** Sliding-window speed & ETA tracker for progressive/FFmpeg downloads. */
private class ProgressiveSpeedTracker {
    private var lastMs = System.currentTimeMillis()
    private var lastBytes = -1L
    private var smoothedBps = 0L

    fun sample(currentBytes: Long, totalBytes: Long): Pair<Long, Long> {
        val now = System.currentTimeMillis()
        if (lastBytes < 0L) {
            lastMs = now
            lastBytes = currentBytes
            return 0L to -1L
        }
        val elapsed = now - lastMs
        if (elapsed >= 1_000L) {
            val delta = (currentBytes - lastBytes).coerceAtLeast(0L)
            val instant = delta * 1_000L / elapsed
            smoothedBps = if (smoothedBps <= 0L) instant else (smoothedBps * 3 + instant) / 4
            lastMs = now
            lastBytes = currentBytes
        }
        val eta = if (smoothedBps > 0L && totalBytes > currentBytes) {
            ((totalBytes - currentBytes) / smoothedBps).coerceAtLeast(1L)
        } else {
            -1L
        }
        return smoothedBps to eta
    }
}

@UnstableApi
private fun Int.toDownloadState(): DownloadState = when (this) {
    Download.STATE_QUEUED -> DownloadState.QUEUED
    Download.STATE_DOWNLOADING -> DownloadState.DOWNLOADING
    Download.STATE_STOPPED -> DownloadState.PAUSED
    Download.STATE_COMPLETED -> DownloadState.COMPLETED
    Download.STATE_FAILED -> DownloadState.FAILED
    else -> DownloadState.QUEUED
}

private const val ARTWORK_TIMEOUT_MS = 15_000
