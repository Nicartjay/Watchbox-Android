package space.nicart.watchbox.ui.download

import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import space.nicart.watchbox.data.local.WatchBoxStore
import space.nicart.watchbox.domain.AnimeDetail
import space.nicart.watchbox.domain.AnimeRepository
import space.nicart.watchbox.domain.EpisodeEntry
import space.nicart.watchbox.domain.StreamOption
import space.nicart.watchbox.download.DownloadController
import space.nicart.watchbox.ui.player.facets
import java.util.concurrent.ConcurrentHashMap

/** Live status for a multi-episode batch download on a series detail page. */
data class BatchDownloadState(
    val total: Int = 0,
    val processed: Int = 0,
    val queued: Int = 0,
    val skipped: Int = 0,
    val failed: Int = 0,
    val isRunning: Boolean = false,
    val serverLabel: String = "",
    val qualityLabel: String = "",
    val currentEpisodeLabel: String = "",
    val lastError: String? = null,
) {
    val isVisible: Boolean get() = total > 0 && (isRunning || queued > 0 || failed > 0 || lastError != null)
}

/**
 * Ranks all usable streams for an episode in a batch download so the downloader can both pick
 * the best match initially and automatically fail over to the next server with the same quality
 * if the preferred server's link is dead or broken.
 *
 * Priority order:
 * 1. Preferred server + exact same quality (+ matching dub when specified).
 * 2. Preferred server + closest available resolution (preferring <= preferred, else nearest above).
 * 3. Other available servers with the exact same quality (+ matching dub when specified).
 * 4. Closest available resolution across remaining servers (preferring <= preferred, else nearest above).
 */
internal fun rankBatchDownloadStreams(
    streams: List<StreamOption>,
    preferredServer: String,
    preferredQuality: String?,
    preferredResolution: Int,
    preferredDub: String?,
    excludedServers: Set<String> = emptySet(),
): List<StreamOption> {
    val usable = streams
        .filter { it.url.isNotBlank() }
        .filterNot { stream ->
            val server = stream.facets.server
            server.isNotBlank() && excludedServers.any { it.equals(server, ignoreCase = true) }
        }
    if (usable.isEmpty()) return emptyList()

    fun StreamOption.matchesServer(): Boolean =
        preferredServer.isNotBlank() && facets.server.equals(preferredServer, ignoreCase = true)

    fun StreamOption.matchesQuality(): Boolean {
        val byLabel = !preferredQuality.isNullOrBlank() &&
            facets.quality.equals(preferredQuality, ignoreCase = true)
        val byHeight = preferredResolution > 0 && resolution == preferredResolution
        return byLabel || byHeight
    }

    fun StreamOption.matchesDub(): Boolean =
        !preferredDub.isNullOrBlank() && facets.dub.equals(preferredDub, ignoreCase = true)

    fun List<StreamOption>.sortByDub(): List<StreamOption> {
        if (preferredDub.isNullOrBlank()) return this
        return sortedByDescending { it.matchesDub() }
    }

    fun List<StreamOption>.sortByClosestResolution(): List<StreamOption> {
        if (preferredResolution <= 0) {
            return sortedWith(
                compareByDescending<StreamOption> { it.matchesDub() }
                    .thenByDescending { it.resolution },
            )
        }
        val atOrBelow = filter { it.resolution in 1..preferredResolution }
            .sortedWith(
                compareByDescending<StreamOption> { it.matchesDub() }
                    .thenByDescending { it.resolution },
            )
        val above = filter { it.resolution > preferredResolution }
            .sortedWith(
                compareByDescending<StreamOption> { it.matchesDub() }
                    .thenBy { it.resolution },
            )
        val unknown = filter { it.resolution <= 0 }.sortByDub()
        return atOrBelow + above + unknown
    }

    val seenUrls = LinkedHashSet<String>()
    val ranked = mutableListOf<StreamOption>()
    fun addAllUnique(list: List<StreamOption>) {
        list.forEach { s ->
            if (seenUrls.add(s.url)) ranked += s
        }
    }

    val onPreferredServer = usable.filter { it.matchesServer() }
    if (onPreferredServer.isNotEmpty()) {
        // Tier 1: preferred server + exact same quality
        addAllUnique(onPreferredServer.filter { it.matchesQuality() }.sortByDub())
        // Tier 2: preferred server + closest resolution
        addAllUnique(onPreferredServer.sortByClosestResolution())
    }

    val otherServers = usable.filterNot { it.matchesServer() }
    // Tier 3: other servers with exact same quality (deduped so failover tries distinct servers first)
    val sameQualityOthers = otherServers
        .filter { it.matchesQuality() }
        .sortByDub()
    addAllUnique(sameQualityOthers)

    // Tier 4: remaining servers ordered by closest resolution
    addAllUnique(otherServers.sortByClosestResolution())

    return ranked
}

/**
 * Picks the best stream for a subsequent episode in a batch download.
 */
internal fun pickBatchDownloadStream(
    streams: List<StreamOption>,
    preferredServer: String,
    preferredQuality: String?,
    preferredResolution: Int,
    preferredDub: String?,
): StreamOption? = rankBatchDownloadStreams(
    streams = streams,
    preferredServer = preferredServer,
    preferredQuality = preferredQuality,
    preferredResolution = preferredResolution,
    preferredDub = preferredDub,
).firstOrNull()

internal fun isExactBatchStreamMatch(
    stream: StreamOption,
    preferredServer: String,
    preferredQuality: String?,
    preferredResolution: Int,
    preferredDub: String?,
): Boolean {
    val facets = stream.facets
    val serverOk = preferredServer.isNotBlank() &&
        facets.server.equals(preferredServer, ignoreCase = true)
    if (!serverOk) return false
    val qualityOk = (!preferredQuality.isNullOrBlank() &&
        facets.quality.equals(preferredQuality, ignoreCase = true)) ||
        (preferredResolution > 0 && stream.resolution == preferredResolution) ||
        (preferredQuality.isNullOrBlank() && preferredResolution <= 0)
    if (!qualityOk) return false
    if (preferredDub.isNullOrBlank()) return true
    return facets.dub.equals(preferredDub, ignoreCase = true)
}

/**
 * Application-scoped coordinator that queues multi-episode batch downloads lazily through
 * [DownloadController.enqueueBatchLazy].
 *
 * Episodes enter the unified queue immediately with their chosen server, quality, and dub
 * preferences and resolve fresh URLs only when entering an active download slot — avoiding
 * double-resolution, expiring URLs while waiting in queue, and long upfront preparation delays.
 */
@UnstableApi
class BatchDownloadCoordinator(
    @Suppress("unused") private val repository: AnimeRepository,
    private val downloads: DownloadController,
    @Suppress("unused") private val store: WatchBoxStore,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<String, Job>()

    private val _states = MutableStateFlow<Map<String, BatchDownloadState>>(emptyMap())
    val states: StateFlow<Map<String, BatchDownloadState>> = _states.asStateFlow()

    fun enqueueBatch(
        detail: AnimeDetail,
        episodes: List<EpisodeEntry>,
        anchorEpisodeUrl: String,
        chosenStream: StreamOption,
    ) {
        val uniqueEpisodes = episodes.distinctBy { it.url }
        if (uniqueEpisodes.isEmpty()) return

        val facets = chosenStream.facets
        val preferredServer = facets.server
        val preferredQuality = facets.quality
        val preferredResolution = chosenStream.resolution

        val titleKey = detail.key
        activeJobs.remove(titleKey)?.cancel()

        update(titleKey) {
            BatchDownloadState(
                total = uniqueEpisodes.size,
                processed = 0,
                queued = 0,
                skipped = 0,
                failed = 0,
                isRunning = true,
                serverLabel = preferredServer,
                qualityLabel = preferredQuality
                    ?: preferredResolution.takeIf { it > 0 }?.let { "${it}p" }.orEmpty(),
                currentEpisodeLabel = uniqueEpisodes.first().displayName,
            )
        }

        lateinit var launchedJob: Job
        launchedJob = scope.launch {
            try {
                val result = downloads.enqueueBatchLazy(
                    detail = detail,
                    episodes = uniqueEpisodes,
                    anchorEpisodeUrl = anchorEpisodeUrl,
                    chosenStream = chosenStream,
                )
                update(titleKey) {
                    it.copy(
                        processed = uniqueEpisodes.size,
                        queued = result.queued,
                        skipped = result.skipped,
                        failed = if (result.error != null) uniqueEpisodes.size - result.queued - result.skipped else 0,
                        isRunning = false,
                        currentEpisodeLabel = "",
                        lastError = result.error,
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                update(titleKey) {
                    it.copy(
                        processed = uniqueEpisodes.size,
                        failed = uniqueEpisodes.size,
                        isRunning = false,
                        currentEpisodeLabel = "",
                        lastError = error.message ?: "Could not queue episodes.",
                    )
                }
            } finally {
                // Only clear tracking and running state if this job is still the active one
                // for [titleKey], preventing a cancelled previous batch from clobbering a new one.
                if (activeJobs.remove(titleKey, launchedJob)) {
                    update(titleKey) { it.copy(isRunning = false, currentEpisodeLabel = "") }
                }
            }
        }
        activeJobs[titleKey] = launchedJob
    }

    fun cancel(titleKey: String) {
        activeJobs.remove(titleKey)?.cancel()
        update(titleKey) { it.copy(isRunning = false, currentEpisodeLabel = "") }
    }

    fun cancelAll() {
        val keys = activeJobs.keys.toList()
        keys.forEach { cancel(it) }
    }

    fun dismissStatus(titleKey: String) {
        if (activeJobs.containsKey(titleKey)) return
        _states.update { it - titleKey }
    }

    private fun update(key: String, transform: (BatchDownloadState) -> BatchDownloadState) {
        _states.update { map ->
            val current = map[key] ?: BatchDownloadState()
            map + (key to transform(current))
        }
    }
}
