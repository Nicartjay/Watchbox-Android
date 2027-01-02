package space.nicart.watchbox.download

import android.content.Context
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.FFmpegKitConfig
import com.arthenica.ffmpegkit.FFmpegSession
import com.arthenica.ffmpegkit.Level
import com.arthenica.ffmpegkit.LogCallback
import com.arthenica.ffmpegkit.ReturnCode
import com.arthenica.ffmpegkit.StatisticsCallback
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import space.nicart.watchbox.domain.StreamOption
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicReference

/**
 * Downloads or remuxes a stream with FFmpeg.
 *
 * Used for:
 *  * Fast offline local remuxing of staged HLS segments ([remuxLocalHls]).
 *  * Fallback direct downloading for DASH, extension-hosted localhost proxies, and exotic HLS
 *    manifests ([download]).
 *
 * Arguments are passed directly as an explicit array rather than shell-parsed, preventing header
 * quoting bugs, and duration is extracted inline from FFmpeg's own stream inspection logs rather
 * than running a separate blocking `ffprobe` pass that cannot be cancelled cleanly.
 */
class FfmpegDownloader(private val context: Context) {

    /** Session ids by download key, so one download can be cancelled without touching others. */
    private val sessions = ConcurrentHashMap<String, Long>()

    /**
     * Downloads [stream] directly to [target], reporting bytes written and percentage through
     * [onProgress].
     *
     * Blocks until finished. Returns true on success; false when failed or cancelled, deleting
     * any partial output file on failure.
     */
    suspend fun download(
        key: String,
        stream: StreamOption,
        target: File,
        onProgress: (bytesWritten: Long, percent: Float) -> Unit,
    ): Boolean = withContext(Dispatchers.IO) {
        currentCoroutineContext().ensureActive()
        // Info level lets us parse `Duration: HH:MM:SS.xx` inline without a blocking ffprobe pass;
        // only warnings and errors are forwarded to logcat.
        FFmpegKitConfig.setLogLevel(Level.AV_LOG_INFO)

        target.parentFile?.mkdirs()
        if (target.exists()) target.delete()

        val args = buildDownloadArgs(stream, target)
        executeSession(key, args, target, onProgress)
    }

    /**
     * Fast offline remux of a local unencrypted HLS playlist (`local.m3u8` + `.seg` files) into a
     * single Matroska `.mkv` file at [target].
     */
    suspend fun remuxLocalHls(
        key: String,
        localPlaylist: File,
        target: File,
        onProgress: (bytesWritten: Long, fraction: Float) -> Unit = { _, _ -> },
    ): Boolean = withContext(Dispatchers.IO) {
        currentCoroutineContext().ensureActive()
        FFmpegKitConfig.setLogLevel(Level.AV_LOG_INFO)

        target.parentFile?.mkdirs()
        if (target.exists()) target.delete()

        val copyArgs = buildLocalHlsRemuxArgs(localPlaylist, target, copySubtitles = true)
        if (executeSession(key, copyArgs, target) { written, percent ->
                onProgress(written, (percent / 100f).coerceIn(0f, 1f))
            }
        ) {
            return@withContext true
        }
        // Fallback for streams carrying subtitle codecs Matroska cannot stream-copy (e.g. mov_text).
        currentCoroutineContext().ensureActive()
        if (target.exists()) target.delete()
        val srtArgs = buildLocalHlsRemuxArgs(localPlaylist, target, copySubtitles = false)
        executeSession(key, srtArgs, target) { written, percent ->
            onProgress(written, (percent / 100f).coerceIn(0f, 1f))
        }
    }

    internal fun buildLocalHlsRemuxArgs(
        localPlaylist: File,
        target: File,
        copySubtitles: Boolean = true,
    ): Array<String> = arrayOf(
        "-allowed_extensions", "ALL",
        "-protocol_whitelist", "file,crypto,data",
        "-i", localPlaylist.absolutePath,
        "-map", "0:v",
        "-map", "0:a?",
        "-map", "0:s?",
        "-c:v", "copy",
        "-c:a", "copy",
        "-c:s", if (copySubtitles) "copy" else "srt",
        "-f", "matroska",
        "-y", target.absolutePath,
    )

    private suspend fun executeSession(
        key: String,
        args: Array<String>,
        target: File,
        onProgress: (bytesWritten: Long, percent: Float) -> Unit,
    ): Boolean {
        currentCoroutineContext().ensureActive()
        val durationMsRef = AtomicReference(0.0)

        val logCallback = LogCallback { log ->
            val msg = log.message ?: return@LogCallback
            if (durationMsRef.get() <= 0.0) {
                parseFfmpegDurationMs(msg)?.let { parsed ->
                    durationMsRef.compareAndSet(0.0, parsed)
                }
            }
            if (log.level.ordinal <= Level.AV_LOG_WARNING.ordinal) {
                msg.trim().takeIf { it.isNotEmpty() }?.let {
                    android.util.Log.w(TAG, "[$key] $it")
                }
            }
        }

        val statsCallback = StatisticsCallback { stats ->
            val written = stats.size.coerceAtLeast(0L)
            val durationMs = durationMsRef.get()
            val percent = if (durationMs > 0.0) {
                (stats.time / durationMs * 100.0).toFloat().coerceIn(0f, 100f)
            } else {
                0f
            }
            onProgress(written, percent)
        }

        val session: FFmpegSession = FFmpegSession.create(
            args,
            null,
            logCallback,
            statsCallback,
        )

        val sessionId = session.sessionId
        sessions[key] = sessionId

        // Tie coroutine cancellation directly to FFmpegKit.cancel so cancelling the job always
        // aborts the native process immediately without racing on sessions[key].
        val cancelHook = currentCoroutineContext()[Job]?.invokeOnCompletion { cause ->
            if (cause != null) {
                FFmpegKit.cancel(sessionId)
            }
        }

        try {
            currentCoroutineContext().ensureActive()
            FFmpegKitConfig.ffmpegExecute(session)

            val ok = ReturnCode.isSuccess(session.returnCode)
            if (!ok) {
                if (ReturnCode.isCancel(session.returnCode)) {
                    android.util.Log.i(TAG, "[$key] cancelled")
                } else {
                    android.util.Log.w(
                        TAG,
                        "[$key] failed rc=${session.returnCode} " +
                            "(${session.returnCode?.value?.describeFfmpegError()}) " +
                            (session.failStackTrace ?: ""),
                    )
                }
                target.delete()
            }
            return ok
        } finally {
            cancelHook?.dispose()
            sessions.remove(key, sessionId)
        }
    }

    /** Stops one download. Its partial file is removed by [download] as it unwinds. */
    fun cancel(key: String) {
        sessions[key]?.let { FFmpegKit.cancel(it) }
    }

    fun isRunning(key: String): Boolean = sessions.containsKey(key)

    /**
     * Builds the ffmpeg argument array directly (no shell string parsing, so quotes/spaces in
     * HTTP headers such as cookies cannot break argument splitting).
     */
    internal fun buildDownloadArgs(stream: StreamOption, target: File): Array<String> {
        val headerValue = stream.headers
            .takeIf { it.isNotEmpty() }
            ?.entries
            ?.joinToString("") { "${it.key}: ${it.value}\r\n" }
            .orEmpty()

        val args = mutableListOf<String>()

        fun addInput(url: String) {
            if (url.startsWith("http", ignoreCase = true) && headerValue.isNotEmpty()) {
                args += "-headers"
                args += headerValue
            }
            args += "-i"
            args += ffmpegInputUrl(url)
        }

        val subtitleTracks = stream.subtitles.filter { it.url.isNotBlank() }
        val audioTracks = stream.audioTracks.filter { it.url.isNotBlank() }

        addInput(stream.url)
        subtitleTracks.forEach { addInput(it.url) }
        audioTracks.forEach { addInput(it.url) }

        args += listOf("-map", "0:v", "-map", "0:a?", "-map", "0:s?")

        subtitleTracks.forEachIndexed { i, _ ->
            args += listOf("-map", "${i + 1}:s?")
        }
        // Optional `?` so an expired external audio track URL does not abort the video download.
        audioTracks.forEachIndexed { i, _ ->
            args += listOf("-map", "${subtitleTracks.size + i + 1}:a?")
        }

        // Matroska natively supports copying ASS/SSA, SubRip, WebVTT, PGS, and VobSub tracks
        // losslessly — converting to `srt` strips ASS vector masks, positioning, and signs.
        // Only fall back to `srt` for MP4 containers whose `mov_text` (tx3g) codec cannot be
        // stream-copied into Matroska.
        val isMp4Input = stream.url.substringBefore('?').substringBefore('#')
            .lowercase()
            .let { it.endsWith(".mp4") || it.endsWith(".m4v") || it.endsWith(".mov") }
        val subtitleCodec = if (isMp4Input && subtitleTracks.isEmpty()) "srt" else "copy"

        args += listOf(
            "-c:v", "copy",
            "-c:a", "copy",
            "-c:s", subtitleCodec,
            "-f", "matroska",
        )

        subtitleTracks.forEachIndexed { i, track ->
            args += listOf("-metadata:s:s:$i", "title=${track.language.sanitised()}")
            args += listOf("-metadata:s:s:$i", "language=${track.language.sanitised()}")
        }
        audioTracks.forEachIndexed { i, track ->
            args += listOf("-metadata:s:a:$i", "title=${track.language.sanitised()}")
        }

        args += listOf("-y", target.absolutePath)
        return args.toTypedArray()
    }

    private fun Int.describeFfmpegError(): String {
        val tag = String(
            CharArray(4) { i -> ((-this shr (8 * i)) and 0xFF).toChar() },
        ).filter { it.isLetterOrDigit() || it == ' ' }

        return when (tag) {
            "INDA" -> "invalid data - the server did not return media"
            "0KOI" -> "end of file - the response was truncated"
            "!RTS" -> "stream not found"
            "4FF8", "8FF4" -> "protocol not found"
            else -> tag.ifBlank { "unknown" }
        }
    }

    private fun String.sanitised(): String =
        filter { it.isLetterOrDigit() || it == ' ' || it == '-' || it == '_' }
            .trim()
            .ifBlank { "und" }

    private companion object {
        const val TAG = "WbFfmpeg"
    }
}

private val DURATION_REGEX = Regex("""Duration:\s*(\d{2,}):(\d{2}):(\d{2})(?:\.(\d+))?""")

/** Extracts media duration in milliseconds from FFmpeg's `Duration: HH:MM:SS.xx` log line. */
internal fun parseFfmpegDurationMs(logLine: String): Double? {
    val match = DURATION_REGEX.find(logLine) ?: return null
    val hours = match.groupValues[1].toLongOrNull() ?: return null
    val minutes = match.groupValues[2].toLongOrNull() ?: return null
    val seconds = match.groupValues[3].toLongOrNull() ?: return null
    val fracRaw = match.groupValues[4]
    val fracMs = when {
        fracRaw.isEmpty() -> 0.0
        fracRaw.length == 1 -> (fracRaw.toDoubleOrNull() ?: 0.0) * 100.0
        fracRaw.length == 2 -> (fracRaw.toDoubleOrNull() ?: 0.0) * 10.0
        else -> (fracRaw.take(3).toDoubleOrNull() ?: 0.0)
    }
    val totalMs = ((hours * 3600L + minutes * 60L + seconds) * 1000L) + fracMs
    return totalMs.takeIf { it > 0.0 }
}
