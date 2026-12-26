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
import kotlinx.coroutines.withTimeoutOrNull
import space.nicart.watchbox.data.local.DownloadEntry
import space.nicart.watchbox.data.local.DownloadState
import space.nicart.watchbox.data.local.WatchBoxStore
import space.nicart.watchbox.domain.AnimeDetail
import space.nicart.watchbox.domain.AnimeRepository
import space.nicart.watchbox.domain.EpisodeEntry
import space.nicart.watchbox.domain.StreamOption
import space.nicart.watchbox.download.DownloadController
import space.nicart.watchbox.ui.player.facets
import java.util.concurrent.ConcurrentHashMap

/** Live preparation progress for a multi-episode batch download on a series detail page. */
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
    val isVisible: Boolean get() = total > 0 && (isRunning || queued > 0 || failed > 0)
}

/**
 * Picks the best stream for a subsequent episode in a batch download.
 *
 * Priority order:
 * 1. Preferred server + exact same quality (+ matching dub when specified).
 * 2. Preferred server + closest available resolution (preferring <= preferred, else nearest above).
 * 3. Next available server with the exact same quality (+ matching dub when specified).
 * 4. Closest available resolution across any server (preferring <= preferred, else nearest above).
 */
internal fun pickBatchDownloadStream(
    streams: List<StreamOption>,
    preferredServer: String,
    preferredQuality: String?,
    preferredResolution: Int,
    preferredDub: String?,
): StreamOption? {
    val usable = streams.filter { it.url.isNotBlank() }
    if (usable.isEmpty()) return null

    fun StreamOption.matchesServer(): Boolean =
        preferredServer.isNotBlank() && facets.server.equals(preferredServer, ignoreCase = true)

    fun StreamOption.matchesQuality(): Boolean {
        val byLabel = !preferredQuality.isNullOrBlank() &&
            facets.quality.equals(preferredQuality, ignoreCase = true)
        val byHeight = preferredResolution > 0 && resolution == preferredResolution
        return byLabel || byHeight
    }

    fun List<StreamOption>.preferDub(): List<StreamOption> {
        if (preferredDub.isNullOrBlank()) return this
        return filter { it.facets.dub.equals(preferredDub, ignoreCase = true) }
            .ifEmpty { this }
    }

    fun List<StreamOption>.pickClosestResolution(): StreamOption? {
        if (isEmpty()) return null
        if (preferredResolution > 0) {
            filter { it.resolution in 1..preferredResolution }
                .maxByOrNull { it.resolution }
                ?.let { return it }
            filter { it.resolution > preferredResolution }
                .minByOrNull { it.resolution }
                ?.let { return it }
        }
        return maxByOrNull { it.resolution } ?: firstOrNull()
    }

    val onPreferredServer = usable.filter { it.matchesServer() }
    if (onPreferredServer.isNotEmpty()) {
        // Tier 1: exact same server + exact same quality
        val exactSameServer = onPreferredServer.filter { it.matchesQuality() }
        if (exactSameServer.isNotEmpty()) {
            return exactSameServer.preferDub().firstOrNull()
        }
        // Tier 2: same server + nearest resolution
        return onPreferredServer.preferDub().pickClosestResolution()
    }

    // Tier 3: preferred server unavailable -> next available server with the exact same quality
    val sameQualityOtherServer = usable.filter { it.matchesQuality() }
    if (sameQualityOtherServer.isNotEmpty()) {
        return sameQualityOtherServer.preferDub().firstOrNull()
    }

    // Tier 4: closest resolution on any available server
    return usable.preferDub().pickClosestResolution()
}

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
 * Application-scoped coordinator that resolves and queues multi-episode batch downloads sequentially
 * through [DownloadController.enqueue] using the user's selected server and quality (falling back
 * to the next server offering the same quality when the preferred server is absent).
 *
 * Lives on [space.nicart.watchbox.AppContainer] so navigating away from Detail does not cancel
 * queuing the remaining episodes.
 */
@UnstableApi
class BatchDownloadCoordinator(
    private val repository: AnimeRepository,
    private val downloads: DownloadController,
    private val store: WatchBoxStore,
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
        val preferredDub = facets.dub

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

        val job = scope.launch {
            try {
                val existingByKey = store.currentDownloads().associateBy { it.key }
                var queuedCount = 0
                var skippedCount = 0
                var failedCount = 0
                var processedCount = 0
                var lastError: String? = null

                for (episode in uniqueEpisodes) {
                    update(titleKey) {
                        it.copy(currentEpisodeLabel = episode.displayName)
                    }

                    val existingKey = "${detail.sourceId}::${detail.url}::${episode.url}"
                    val existing = existingByKey[existingKey]
                    val alreadyPresent = existing != null &&
                        existing.state != DownloadState.FAILED
                    if (alreadyPresent) {
                        skippedCount++
                        processedCount++
                        update(titleKey) {
                            it.copy(
                                processed = processedCount,
                                skipped = skippedCount,
                            )
                        }
                        continue
                    }

                    val targetStream = if (episode.url == anchorEpisodeUrl) {
                        chosenStream
                    } else {
                        resolveEpisodeStream(
                            sourceId = detail.sourceId,
                            episodeUrl = episode.url,
                            preferredServer = preferredServer,
                            preferredQuality = preferredQuality,
                            preferredResolution = preferredResolution,
                            preferredDub = preferredDub,
                        )
                    }

                    if (targetStream != null) {
                        try {
                            downloads.enqueue(
                                sourceId = detail.sourceId,
                                animeUrl = detail.url,
                                title = detail.title,
                                posterUrl = detail.posterUrl,
                                sourceName = detail.sourceName,
                                episode = episode,
                                stream = targetStream,
                                subtitle = null,
                                detail = detail,
                            ).await()
                            queuedCount++
                        } catch (error: CancellationException) {
                            throw error
                        } catch (error: Exception) {
                            failedCount++
                            lastError = error.message ?: "Failed to queue ${episode.displayName}"
                        }
                    } else {
                        failedCount++
                        lastError = "No playable server found for ${episode.displayName}"
                    }

                    processedCount++
                    update(titleKey) {
                        it.copy(
                            processed = processedCount,
                            queued = queuedCount,
                            skipped = skippedCount,
                            failed = failedCount,
                            lastError = lastError,
                        )
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } finally {
                activeJobs.remove(titleKey)
                update(titleKey) { it.copy(isRunning = false, currentEpisodeLabel = "") }
            }
        }
        activeJobs[titleKey] = job
    }

    fun cancel(titleKey: String) {
        activeJobs.remove(titleKey)?.cancel()
        update(titleKey) { it.copy(isRunning = false, currentEpisodeLabel = "") }
    }

    fun dismissStatus(titleKey: String) {
        if (activeJobs.containsKey(titleKey)) return
        _states.update { it - titleKey }
    }

    private suspend fun resolveEpisodeStream(
        sourceId: Long,
        episodeUrl: String,
        preferredServer: String,
        preferredQuality: String?,
        preferredResolution: Int,
        preferredDub: String?,
    ): StreamOption? {
        var collected = emptyList<StreamOption>()
        var exactMatch: StreamOption? = null

        withTimeoutOrNull(PER_EPISODE_TIMEOUT_MS) {
            try {
                repository.streamBatchesFlow(sourceId, episodeUrl).collect { result ->
                    result.onSuccess { batch ->
                        if (batch.streams.isNotEmpty()) {
                            collected = batch.streams
                            val exact = batch.streams.firstOrNull { candidate ->
                                candidate.url.isNotBlank() && isExactBatchStreamMatch(
                                    stream = candidate,
                                    preferredServer = preferredServer,
                                    preferredQuality = preferredQuality,
                                    preferredResolution = preferredResolution,
                                    preferredDub = preferredDub,
                                )
                            }
                            if (exact != null) {
                                exactMatch = exact
                                throw ExactMatchFound
                            }
                        }
                    }
                }
            } catch (_: ExactMatchFound) {
                // Short-circuited as soon as the preferred server & exact quality arrived.
            }
        }

        return exactMatch ?: pickBatchDownloadStream(
            streams = collected,
            preferredServer = preferredServer,
            preferredQuality = preferredQuality,
            preferredResolution = preferredResolution,
            preferredDub = preferredDub,
        )
    }

    private fun update(key: String, transform: (BatchDownloadState) -> BatchDownloadState) {
        _states.update { map ->
            val current = map[key] ?: BatchDownloadState()
            map + (key to transform(current))
        }
    }

    private object ExactMatchFound : CancellationException("Exact batch stream match found")

    companion object {
        private const val PER_EPISODE_TIMEOUT_MS = 30_000L
    }
}
