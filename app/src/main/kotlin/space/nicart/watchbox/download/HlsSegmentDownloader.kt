package space.nicart.watchbox.download

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import space.nicart.watchbox.domain.StreamOption
import java.io.File
import java.io.IOException
import java.net.URI
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Resumable HLS segment downloader.
 *
 * Downloads HLS segments into a per-episode staging directory using atomic `.tmp` -> `.seg`
 * renames so the download can be paused, survive app restarts, handle Wi-Fi drops, and refresh
 * expiring signed URLs mid-transfer without losing previously fetched segments.
 *
 * Once every segment is on disk, [FfmpegDownloader.remuxLocalHls] performs a fast offline
 * stream-copy remux into the final Matroska `.mkv` file and removes the staging directory.
 *
 * Exotic playlists (live streams without `#EXT-X-ENDLIST`, separate audio renditions,
 * byte-range playlists, or non-AES-128 encryption) cleanly return [Result.FallbackToFfmpeg].
 */
class HlsSegmentDownloader(
    private val ffmpeg: FfmpegDownloader,
    httpClient: OkHttpClient? = null,
) {
    private val client: OkHttpClient = httpClient ?: OkHttpClient.Builder()
        .connectTimeout(CONNECT_TIMEOUT_SEC, TimeUnit.SECONDS)
        .readTimeout(READ_TIMEOUT_SEC, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    sealed interface Result {
        data object Completed : Result
        data object PausedForWifi : Result
        data class FallbackToFfmpeg(val reason: String) : Result
        data class Failed(val message: String) : Result
    }

    data class ProgressSample(
        val bytesDownloaded: Long,
        val percent: Float,
        val bytesPerSecond: Long,
        val etaSeconds: Long,
    )

    /**
     * Downloads an HLS [stream] into [stagingDir], then remuxes locally into [target].
     *
     * On [CancellationException] (user pause or cancel), [stagingDir] is intentionally preserved
     * so a pause can resume from the last completed segment; the caller deletes [stagingDir]
     * only when cancelling/removing.
     */
    suspend fun download(
        key: String,
        stream: StreamOption,
        stagingDir: File,
        target: File,
        preferredResolution: Int = stream.resolution,
        shouldPauseForWifi: () -> Boolean = { false },
        reResolve: suspend () -> StreamOption? = { null },
        onProgress: (ProgressSample) -> Unit = {},
    ): Result = withContext(Dispatchers.IO) {
        if (stream.isLocalProxy || stream.audioTracks.isNotEmpty()) {
            return@withContext Result.FallbackToFfmpeg("local proxy or external audio tracks")
        }

        stagingDir.mkdirs()

        var activeStream = stream
        var playlist = when (val fetched = fetchMediaPlaylist(activeStream, preferredResolution)) {
            is PlaylistFetch.Success -> fetched.playlist
            is PlaylistFetch.AuthError -> {
                val refreshed = reResolve() ?: return@withContext Result.Failed("Stream expired (HTTP ${fetched.code})")
                activeStream = refreshed
                when (val retry = fetchMediaPlaylist(activeStream, preferredResolution)) {
                    is PlaylistFetch.Success -> retry.playlist
                    is PlaylistFetch.Fallback -> return@withContext Result.FallbackToFfmpeg(retry.reason)
                    is PlaylistFetch.AuthError -> return@withContext Result.Failed("HTTP ${retry.code}")
                    is PlaylistFetch.Error -> return@withContext Result.Failed(retry.message)
                }
            }
            is PlaylistFetch.Fallback -> return@withContext Result.FallbackToFfmpeg(fetched.reason)
            is PlaylistFetch.Error -> return@withContext Result.Failed(fetched.message)
        }

        if (playlist.segments.isEmpty()) {
            return@withContext Result.FallbackToFfmpeg("empty media playlist")
        }

        val totalSegments = playlist.segments.size
        val keyCache = java.util.concurrent.ConcurrentHashMap<String, ByteArray>()
        val refreshMutex = Mutex()
        var lastRefreshAtMs = 0L
        var consecutiveRefreshes = 0

        // Fetch fMP4 init segment if declared via #EXT-X-MAP
        val initFile = File(stagingDir, "init.mp4")
        val initUri = playlist.initMapUri
        if (initUri != null && (!initFile.isFile || initFile.length() == 0L)) {
            currentCoroutineContext().ensureActive()
            if (shouldPauseForWifi()) return@withContext Result.PausedForWifi
            val initBytes = fetchBytesWithRetry(initUri, activeStream.headers)
                ?: return@withContext Result.Failed("Could not download HLS init segment")
            writeAtomically(initFile, initBytes)
        }

        // Count already-completed segments on disk (supports pause/resume across sessions)
        var initialBytes = if (initFile.isFile) initFile.length() else 0L
        var initialCompleted = 0
        for (idx in 0 until totalSegments) {
            val segFile = segmentFile(stagingDir, idx)
            if (segFile.isFile && segFile.length() > 0L) {
                initialCompleted++
                initialBytes += segFile.length()
            }
        }

        val completedCount = AtomicInteger(initialCompleted)
        val totalBytes = AtomicLong(initialBytes)
        val speedTracker = SpeedEstimator()

        fun emitProgress(remuxing: Boolean = false) {
            val done = completedCount.get()
            val bytes = totalBytes.get()
            val pct = if (remuxing) {
                REMUX_START_PERCENT
            } else {
                (done.toFloat() / totalSegments.toFloat() * REMUX_START_PERCENT)
                    .coerceIn(0f, REMUX_START_PERCENT)
            }
            val (bps, eta) = speedTracker.sample(bytes, done, totalSegments)
            onProgress(
                ProgressSample(
                    bytesDownloaded = bytes,
                    percent = pct,
                    bytesPerSecond = bps,
                    etaSeconds = if (remuxing) 2L else eta,
                ),
            )
        }

        emitProgress()

        // Download remaining segments with bounded per-download parallelism
        val wifiPaused = java.util.concurrent.atomic.AtomicBoolean(false)
        val workerError = java.util.concurrent.atomic.AtomicReference<String?>(null)
        val fallbackReason = java.util.concurrent.atomic.AtomicReference<String?>(null)
        val segmentSlots = Semaphore(SEGMENT_PARALLELISM)

        suspend fun refreshPlaylistIfNeeded(failedAtMs: Long): Boolean = refreshMutex.withLock {
            // Another worker already refreshed after this failure started.
            if (lastRefreshAtMs > failedAtMs) return@withLock true
            if (consecutiveRefreshes >= MAX_CONSECUTIVE_REFRESHES) return@withLock false

            val refreshed = reResolve() ?: return@withLock false
            val fetched = fetchMediaPlaylist(refreshed, preferredResolution)
            if (fetched !is PlaylistFetch.Success) return@withLock false
            if (fetched.playlist.segments.size != totalSegments) {
                fallbackReason.compareAndSet(null, "playlist segment count changed on refresh")
                return@withLock false
            }

            activeStream = refreshed
            playlist = fetched.playlist
            keyCache.clear()
            lastRefreshAtMs = System.currentTimeMillis()
            consecutiveRefreshes++
            true
        }

        try {
            coroutineScope {
                val tasks = (0 until totalSegments).map { index ->
                    async(Dispatchers.IO) {
                        val dest = segmentFile(stagingDir, index)
                        if (dest.isFile && dest.length() > 0L) return@async

                        segmentSlots.withPermit {
                            currentCoroutineContext().ensureActive()
                            if (wifiPaused.get() || workerError.get() != null || fallbackReason.get() != null) {
                                return@withPermit
                            }
                            if (shouldPauseForWifi()) {
                                wifiPaused.set(true)
                                return@withPermit
                            }

                            var lastError: String? = null
                            var succeeded = false
                            for (attempt in 1..MAX_SEGMENT_ATTEMPTS) {
                                currentCoroutineContext().ensureActive()
                                if (shouldPauseForWifi()) {
                                    wifiPaused.set(true)
                                    return@withPermit
                                }

                                val attemptStarted = System.currentTimeMillis()
                                val currentPlaylist = playlist
                                val currentHeaders = activeStream.headers
                                val seg = currentPlaylist.segments[index]

                                when (val res = fetchBytes(seg.uri, currentHeaders)) {
                                    is BytesFetch.Success -> {
                                        val plain = if (seg.keyUri != null) {
                                            var keyBytes = keyCache[seg.keyUri]
                                            var keyRetry = false
                                            var keyAbort = false
                                            if (keyBytes == null) {
                                                when (val kRes = fetchBytes(seg.keyUri, currentHeaders)) {
                                                    is BytesFetch.Success -> {
                                                        keyCache[seg.keyUri] = kRes.bytes
                                                        keyBytes = kRes.bytes
                                                    }
                                                    is BytesFetch.AuthError -> {
                                                        if (refreshPlaylistIfNeeded(attemptStarted)) {
                                                            lastError = "HTTP ${kRes.code} on key"
                                                            keyRetry = true
                                                        } else {
                                                            lastError = "Key expired (HTTP ${kRes.code})"
                                                            keyAbort = true
                                                        }
                                                    }
                                                    is BytesFetch.Error -> {
                                                        lastError = kRes.message
                                                        delay(attempt * 500L)
                                                        keyRetry = true
                                                    }
                                                }
                                            }
                                            if (keyRetry) continue
                                            if (keyAbort || keyBytes == null) break
                                            decryptAes128(
                                                encrypted = res.bytes,
                                                keyBytes = keyBytes,
                                                iv = seg.iv ?: computeAes128Iv(currentPlaylist.mediaSequence + index),
                                            )
                                        } else {
                                            res.bytes
                                        }

                                        writeAtomically(dest, plain)
                                        // Progress made -> reset consecutive auth refresh budget.
                                        consecutiveRefreshes = 0
                                        totalBytes.addAndGet(plain.size.toLong())
                                        completedCount.incrementAndGet()
                                        emitProgress()
                                        succeeded = true
                                        break
                                    }

                                    is BytesFetch.AuthError -> {
                                        lastError = "HTTP ${res.code}"
                                        if (!refreshPlaylistIfNeeded(attemptStarted)) {
                                            break
                                        }
                                    }

                                    is BytesFetch.Error -> {
                                        lastError = res.message
                                        if (attempt < MAX_SEGMENT_ATTEMPTS) {
                                            delay(attempt * 600L)
                                        }
                                    }
                                }
                            }

                            if (!succeeded && !wifiPaused.get()) {
                                workerError.compareAndSet(
                                    null,
                                    lastError ?: "Failed downloading segment ${index + 1}/$totalSegments",
                                )
                            }
                        }
                    }
                }
                tasks.awaitAll()
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        }

        if (wifiPaused.get()) return@withContext Result.PausedForWifi
        fallbackReason.get()?.let { return@withContext Result.FallbackToFfmpeg(it) }
        workerError.get()?.let { return@withContext Result.Failed(it) }

        currentCoroutineContext().ensureActive()

        // All segments are on disk -> write a clean local unencrypted playlist and remux offline.
        emitProgress(remuxing = true)
        val localPlaylist = File(stagingDir, "local.m3u8")
        writeLocalPlaylist(localPlaylist, playlist, hasInit = initUri != null && initFile.isFile)

        val ok = ffmpeg.remuxLocalHls(
            key = key,
            localPlaylist = localPlaylist,
            target = target,
        ) { _, remuxFraction ->
            val pct = (REMUX_START_PERCENT + remuxFraction * (100f - REMUX_START_PERCENT))
                .coerceIn(REMUX_START_PERCENT, 100f)
            onProgress(
                ProgressSample(
                    bytesDownloaded = totalBytes.get(),
                    percent = pct,
                    bytesPerSecond = 0L,
                    etaSeconds = 0L,
                ),
            )
        }

        if (!ok) {
            return@withContext Result.Failed("Local remux failed")
        }

        runCatching { stagingDir.deleteRecursively() }
        Result.Completed
    }

    private fun writeLocalPlaylist(
        out: File,
        playlist: HlsMediaPlaylist,
        hasInit: Boolean,
    ) {
        val maxDuration = playlist.segments
            .maxOfOrNull { kotlin.math.ceil(it.durationSec).toInt() }
            ?.coerceAtLeast(1)
            ?: 10
        val content = buildString {
            appendLine("#EXTM3U")
            appendLine("#EXT-X-VERSION:7")
            appendLine("#EXT-X-TARGETDURATION:$maxDuration")
            appendLine("#EXT-X-MEDIA-SEQUENCE:0")
            appendLine("#EXT-X-PLAYLIST-TYPE:VOD")
            if (hasInit) {
                appendLine("#EXT-X-MAP:URI=\"init.mp4\"")
            }
            playlist.segments.forEachIndexed { index, seg ->
                if (seg.discontinuity) appendLine("#EXT-X-DISCONTINUITY")
                appendLine("#EXTINF:${"%.3f".format(java.util.Locale.US, seg.durationSec)},")
                appendLine(segmentFileName(index))
            }
            appendLine("#EXT-X-ENDLIST")
        }
        out.writeText(content)
    }

    private sealed interface PlaylistFetch {
        data class Success(val playlist: HlsMediaPlaylist) : PlaylistFetch
        data class Fallback(val reason: String) : PlaylistFetch
        data class AuthError(val code: Int) : PlaylistFetch
        data class Error(val message: String) : PlaylistFetch
    }

    private fun fetchMediaPlaylist(
        stream: StreamOption,
        preferredResolution: Int,
    ): PlaylistFetch {
        val url = ffmpegInputUrl(stream.url)
        val first = fetchText(url, stream.headers)
        val text = when (first) {
            is TextFetch.Success -> first.text
            is TextFetch.AuthError -> return PlaylistFetch.AuthError(first.code)
            is TextFetch.Error -> return PlaylistFetch.Error(first.message)
        }

        if (!text.contains("#EXTM3U")) {
            return PlaylistFetch.Fallback("response is not an M3U8 playlist")
        }

        if (text.contains("#EXT-X-STREAM-INF")) {
            val master = parseHlsMasterPlaylist(text, first.finalUrl)
            if (master.hasSeparateAudioTracks) {
                return PlaylistFetch.Fallback("separate HLS audio rendition")
            }
            val variant = selectMasterVariant(master.variants, preferredResolution)
                ?: return PlaylistFetch.Fallback("no selectable HLS variant")

            return when (val second = fetchText(variant.uri, stream.headers)) {
                is TextFetch.Success -> parseMediaOrFallback(second.text, second.finalUrl)
                is TextFetch.AuthError -> PlaylistFetch.AuthError(second.code)
                is TextFetch.Error -> PlaylistFetch.Error(second.message)
            }
        }

        return parseMediaOrFallback(text, first.finalUrl)
    }

    private fun parseMediaOrFallback(text: String, baseUrl: String): PlaylistFetch {
        return when (val parsed = parseHlsMediaPlaylist(text, baseUrl)) {
            is HlsMediaParseResult.Supported -> PlaylistFetch.Success(parsed.playlist)
            is HlsMediaParseResult.Unsupported -> PlaylistFetch.Fallback(parsed.reason)
        }
    }

    private sealed interface TextFetch {
        data class Success(val text: String, val finalUrl: String) : TextFetch
        data class AuthError(val code: Int) : TextFetch
        data class Error(val message: String) : TextFetch
    }

    private sealed interface BytesFetch {
        data class Success(val bytes: ByteArray) : BytesFetch
        data class AuthError(val code: Int) : BytesFetch
        data class Error(val message: String) : BytesFetch
    }

    private fun fetchText(url: String, headers: Map<String, String>): TextFetch = try {
        val request = buildRequest(url, headers)
        client.newCall(request).execute().use { resp ->
            when {
                resp.code == 401 || resp.code == 403 -> TextFetch.AuthError(resp.code)
                !resp.isSuccessful -> TextFetch.Error("HTTP ${resp.code}")
                else -> TextFetch.Success(
                    text = resp.body?.string().orEmpty(),
                    finalUrl = resp.request.url.toString(),
                )
            }
        }
    } catch (e: IOException) {
        TextFetch.Error(e.message ?: "Network error")
    }

    private fun fetchBytes(url: String, headers: Map<String, String>): BytesFetch = try {
        val request = buildRequest(url, headers)
        client.newCall(request).execute().use { resp ->
            when {
                resp.code == 401 || resp.code == 403 -> BytesFetch.AuthError(resp.code)
                !resp.isSuccessful -> BytesFetch.Error("HTTP ${resp.code}")
                else -> {
                    val bytes = resp.body?.bytes()
                    if (bytes == null || bytes.isEmpty()) {
                        BytesFetch.Error("Empty segment response")
                    } else {
                        BytesFetch.Success(bytes)
                    }
                }
            }
        }
    } catch (e: IOException) {
        BytesFetch.Error(e.message ?: "Network error")
    }

    private suspend fun fetchBytesWithRetry(url: String, headers: Map<String, String>): ByteArray? {
        for (attempt in 1..MAX_SEGMENT_ATTEMPTS) {
            currentCoroutineContext().ensureActive()
            when (val res = fetchBytes(url, headers)) {
                is BytesFetch.Success -> return res.bytes
                is BytesFetch.AuthError -> return null
                is BytesFetch.Error -> if (attempt < MAX_SEGMENT_ATTEMPTS) delay(attempt * 500L)
            }
        }
        return null
    }

    private fun buildRequest(url: String, headers: Map<String, String>): Request {
        val builder = Request.Builder().url(url)
        var hasUserAgent = false
        headers.forEach { (k, v) ->
            if (k.equals("User-Agent", ignoreCase = true)) hasUserAgent = true
            builder.header(k, v)
        }
        if (!hasUserAgent) {
            builder.header("User-Agent", DEFAULT_USER_AGENT)
        }
        return builder.build()
    }

    private fun writeAtomically(dest: File, bytes: ByteArray) {
        val tmp = File(dest.parentFile, "${dest.name}.tmp")
        tmp.writeBytes(bytes)
        if (!tmp.renameTo(dest)) {
            tmp.copyTo(dest, overwrite = true)
            tmp.delete()
        }
    }

    private fun segmentFile(dir: File, index: Int): File = File(dir, segmentFileName(index))

    private fun segmentFileName(index: Int): String = "seg_%06d.seg".format(java.util.Locale.US, index)

    companion object {
        private const val CONNECT_TIMEOUT_SEC = 20L
        private const val READ_TIMEOUT_SEC = 30L
        private const val SEGMENT_PARALLELISM = 4
        private const val MAX_SEGMENT_ATTEMPTS = 3
        private const val MAX_CONSECUTIVE_REFRESHES = 2
        private const val REMUX_START_PERCENT = 97f
        private const val DEFAULT_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
    }
}

// ------------------------------------------------------------ HLS Parsing & Crypto Helpers

internal data class HlsVariant(
    val uri: String,
    val bandwidth: Long,
    val height: Int,
)

internal data class HlsMasterPlaylist(
    val variants: List<HlsVariant>,
    val hasSeparateAudioTracks: Boolean,
)

internal data class HlsSegment(
    val uri: String,
    val durationSec: Double,
    val keyUri: String? = null,
    val iv: ByteArray? = null,
    val discontinuity: Boolean = false,
)

internal data class HlsMediaPlaylist(
    val segments: List<HlsSegment>,
    val mediaSequence: Long,
    val initMapUri: String? = null,
)

internal sealed interface HlsMediaParseResult {
    data class Supported(val playlist: HlsMediaPlaylist) : HlsMediaParseResult
    data class Unsupported(val reason: String) : HlsMediaParseResult
}

internal fun parseHlsMasterPlaylist(text: String, baseUrl: String): HlsMasterPlaylist {
    val lines = text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
    val variants = mutableListOf<HlsVariant>()
    var hasSeparateAudio = false

    var pendingBandwidth = 0L
    var pendingHeight = 0
    var expectVariantUri = false

    for (line in lines) {
        when {
            line.startsWith("#EXT-X-MEDIA:") -> {
                val attrs = parseHlsAttributes(line.substringAfter(":"))
                if (attrs["TYPE"].equals("AUDIO", ignoreCase = true) && !attrs["URI"].isNullOrBlank()) {
                    hasSeparateAudio = true
                }
            }
            line.startsWith("#EXT-X-STREAM-INF:") -> {
                val attrs = parseHlsAttributes(line.substringAfter(":"))
                pendingBandwidth = attrs["BANDWIDTH"]?.toLongOrNull() ?: 0L
                pendingHeight = attrs["RESOLUTION"]
                    ?.substringAfter('x', missingDelimiterValue = "")
                    ?.toIntOrNull()
                    ?: 0
                expectVariantUri = true
            }
            line.startsWith("#") -> Unit
            expectVariantUri -> {
                variants += HlsVariant(
                    uri = resolveHlsUrl(baseUrl, line),
                    bandwidth = pendingBandwidth,
                    height = pendingHeight,
                )
                expectVariantUri = false
                pendingBandwidth = 0L
                pendingHeight = 0
            }
        }
    }

    return HlsMasterPlaylist(variants = variants, hasSeparateAudioTracks = hasSeparateAudio)
}

internal fun selectMasterVariant(variants: List<HlsVariant>, preferredHeight: Int): HlsVariant? {
    if (variants.isEmpty()) return null
    if (preferredHeight > 0) {
        variants.filter { it.height == preferredHeight }.maxByOrNull { it.bandwidth }?.let { return it }
        variants.filter { it.height in 1..preferredHeight }.maxByOrNull { it.height }?.let { return it }
    }
    return variants.maxByOrNull { it.bandwidth } ?: variants.first()
}

internal fun parseHlsMediaPlaylist(text: String, baseUrl: String): HlsMediaParseResult {
    val lines = text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
    if (lines.none { it == "#EXT-X-ENDLIST" }) {
        return HlsMediaParseResult.Unsupported("live playlist without EXT-X-ENDLIST")
    }
    if (lines.any { it.startsWith("#EXT-X-BYTERANGE:") }) {
        return HlsMediaParseResult.Unsupported("byte-range playlist")
    }

    var mediaSequence = 0L
    var initMapUri: String? = null
    var currentKeyUri: String? = null
    var currentIv: ByteArray? = null
    var pendingDuration: Double? = null
    var pendingDiscontinuity = false
    val segments = mutableListOf<HlsSegment>()

    for (line in lines) {
        when {
            line.startsWith("#EXT-X-MEDIA-SEQUENCE:") -> {
                mediaSequence = line.substringAfter(":").trim().toLongOrNull() ?: 0L
            }
            line.startsWith("#EXT-X-MAP:") -> {
                val attrs = parseHlsAttributes(line.substringAfter(":"))
                if (attrs["BYTERANGE"] != null) {
                    return HlsMediaParseResult.Unsupported("byte-range init map")
                }
                val rawUri = attrs["URI"]?.takeIf { it.isNotBlank() }
                if (rawUri != null) initMapUri = resolveHlsUrl(baseUrl, rawUri)
            }
            line.startsWith("#EXT-X-KEY:") -> {
                val attrs = parseHlsAttributes(line.substringAfter(":"))
                val method = attrs["METHOD"]?.uppercase() ?: "NONE"
                when (method) {
                    "NONE" -> {
                        currentKeyUri = null
                        currentIv = null
                    }
                    "AES-128" -> {
                        val rawUri = attrs["URI"]?.takeIf { it.isNotBlank() }
                            ?: return HlsMediaParseResult.Unsupported("AES-128 key missing URI")
                        currentKeyUri = resolveHlsUrl(baseUrl, rawUri)
                        currentIv = attrs["IV"]?.let(::parseHexIv)
                    }
                    else -> return HlsMediaParseResult.Unsupported("unsupported encryption $method")
                }
            }
            line == "#EXT-X-DISCONTINUITY" -> {
                pendingDiscontinuity = true
            }
            line.startsWith("#EXTINF:") -> {
                pendingDuration = line.substringAfter(":").substringBefore(",").trim().toDoubleOrNull() ?: 0.0
            }
            line.startsWith("#") -> Unit
            pendingDuration != null -> {
                segments += HlsSegment(
                    uri = resolveHlsUrl(baseUrl, line),
                    durationSec = pendingDuration,
                    keyUri = currentKeyUri,
                    iv = currentIv,
                    discontinuity = pendingDiscontinuity,
                )
                pendingDuration = null
                pendingDiscontinuity = false
            }
        }
    }

    return HlsMediaParseResult.Supported(
        HlsMediaPlaylist(
            segments = segments,
            mediaSequence = mediaSequence,
            initMapUri = initMapUri,
        ),
    )
}

internal fun parseHlsAttributes(raw: String): Map<String, String> {
    val result = LinkedHashMap<String, String>()
    var i = 0
    val n = raw.length
    while (i < n) {
        while (i < n && (raw[i] == ',' || raw[i].isWhitespace())) i++
        val keyStart = i
        while (i < n && raw[i] != '=' && raw[i] != ',') i++
        if (i >= n || raw[i] != '=') break
        val key = raw.substring(keyStart, i).trim().uppercase()
        i++ // skip '='
        val value = if (i < n && raw[i] == '"') {
            i++
            val valStart = i
            while (i < n && raw[i] != '"') i++
            val v = raw.substring(valStart, i)
            if (i < n && raw[i] == '"') i++
            v
        } else {
            val valStart = i
            while (i < n && raw[i] != ',') i++
            raw.substring(valStart, i).trim()
        }
        if (key.isNotEmpty()) result[key] = value
    }
    return result
}

internal fun resolveHlsUrl(baseUrl: String, relative: String): String {
    if (relative.startsWith("http://", ignoreCase = true) ||
        relative.startsWith("https://", ignoreCase = true)
    ) {
        return relative
    }
    return runCatching { URI(baseUrl).resolve(relative).toString() }.getOrDefault(relative)
}

internal fun parseHexIv(raw: String): ByteArray? {
    val hex = raw.removePrefix("0x").removePrefix("0X").trim()
    if (hex.length > 32 || hex.isEmpty()) return null
    val padded = hex.padStart(32, '0')
    return runCatching {
        ByteArray(16) { idx ->
            padded.substring(idx * 2, idx * 2 + 2).toInt(16).toByte()
        }
    }.getOrNull()
}

internal fun computeAes128Iv(sequenceNumber: Long): ByteArray {
    val iv = ByteArray(16)
    for (i in 0 until 8) {
        iv[15 - i] = ((sequenceNumber ushr (8 * i)) and 0xFF).toByte()
    }
    return iv
}

internal fun decryptAes128(encrypted: ByteArray, keyBytes: ByteArray, iv: ByteArray): ByteArray {
    val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
    cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), IvParameterSpec(iv))
    return cipher.doFinal(encrypted)
}

/** Sliding-window download speed & ETA estimator (thread-safe). */
internal class SpeedEstimator {
    private var windowStartMs = System.currentTimeMillis()
    private var windowStartBytes = -1L
    private var lastBps = 0L

    @Synchronized
    fun sample(totalBytes: Long, completedSegments: Int, totalSegments: Int): Pair<Long, Long> {
        val now = System.currentTimeMillis()
        if (windowStartBytes < 0L) {
            windowStartMs = now
            windowStartBytes = totalBytes
            return 0L to -1L
        }
        val elapsedMs = now - windowStartMs
        if (elapsedMs >= 1_000L) {
            val deltaBytes = (totalBytes - windowStartBytes).coerceAtLeast(0L)
            val instantBps = deltaBytes * 1_000L / elapsedMs
            lastBps = if (lastBps <= 0L) instantBps else (lastBps * 3 + instantBps) / 4
            windowStartMs = now
            windowStartBytes = totalBytes
        }

        val eta = if (lastBps > 0L && completedSegments > 0 && completedSegments < totalSegments) {
            val avgSegmentBytes = totalBytes.toDouble() / completedSegments.toDouble()
            val remainingBytes = avgSegmentBytes * (totalSegments - completedSegments)
            (remainingBytes / lastBps).toLong().coerceAtLeast(1L)
        } else {
            -1L
        }
        return lastBps to eta
    }
}
