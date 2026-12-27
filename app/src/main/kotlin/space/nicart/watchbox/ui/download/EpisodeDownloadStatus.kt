package space.nicart.watchbox.ui.download

import space.nicart.watchbox.data.local.DownloadEntry
import space.nicart.watchbox.data.local.DownloadState
import space.nicart.watchbox.download.DownloadProgress

/**
 * One episode's download status, as the UI needs it.
 *
 * Merges the two halves that hold the truth: the registry knows what a download is and
 * whether it finished, and the engine knows how far a running one has got.
 */
data class EpisodeDownloadStatus(
    val state: DownloadState,
    /** 0..1, meaningful only while [state] is downloading. */
    val fraction: Float,
    val sizeBytes: Long,
    /** Total size where the server declared one, else zero. Segmented formats report none. */
    val totalBytes: Long = 0L,
    /** True when the file is on a volume that is not currently mounted. */
    val unavailable: Boolean,
    /** True for a remuxed `.mkv` download (resumable HLS or FFmpeg fallback). */
    val isRemuxed: Boolean = false,
    /** True when a remuxed download supports true pause/resume (HLS segment staging). */
    val isPausable: Boolean = false,
    /** Smoothed live speed in bytes/sec, or 0 when not measured. */
    val bytesPerSecond: Long = 0L,
    /** Estimated remaining seconds, or -1 when unknown. */
    val etaSeconds: Long = -1L,
    /** Last human-readable error message when failed or waiting for Wi-Fi. */
    val errorMessage: String = "",
    /** `"user"`, `"wifi"`, or blank. */
    val pauseReason: String = "",
) {
    val isActive: Boolean
        get() = state == DownloadState.QUEUED || state == DownloadState.DOWNLOADING

    /** Whether this download can be paused without discarding progress. */
    val canPause: Boolean
        get() = !isRemuxed || isPausable || state == DownloadState.QUEUED
}

/**
 * Builds the per-episode status map the episode list renders from.
 */
internal fun buildStatusMap(
    entries: List<DownloadEntry>,
    progress: Map<String, DownloadProgress>,
    sourceId: Long,
    animeUrl: String,
    mountedVolumes: Set<String>,
): Map<String, EpisodeDownloadStatus> = entries
    .filter { it.sourceId == sourceId && it.animeUrl == animeUrl }
    .associate { entry ->
        val live = progress[entry.key]
        entry.episodeUrl to EpisodeDownloadStatus(
            state = entry.state,
            fraction = ((live?.percent ?: 0f) / 100f).coerceIn(0f, 1f),
            sizeBytes = live?.bytesDownloaded?.takeIf { it > 0 } ?: entry.sizeBytes,
            totalBytes = live?.totalBytes ?: 0L,
            unavailable = entry.volumeId.isNotBlank() && entry.volumeId !in mountedVolumes,
            isRemuxed = entry.isRemuxed,
            isPausable = entry.isPausable,
            bytesPerSecond = live?.bytesPerSecond ?: 0L,
            etaSeconds = live?.etaSeconds ?: -1L,
            errorMessage = entry.errorMessage,
            pauseReason = entry.pauseReason,
        )
    }

/** `1.4 GB`, `812 MB`, `—` for nothing. Used wherever a file size is shown. */
fun formatBytes(bytes: Long): String = when {
    bytes <= 0L -> "—"
    bytes >= 1_000_000_000L -> "%.1f GB".format(bytes / 1_000_000_000.0)
    bytes >= 1_000_000L -> "%.0f MB".format(bytes / 1_000_000.0)
    else -> "%.0f KB".format(bytes / 1_000.0)
}

/** `5.4 MB/s`, `840 KB/s`, empty when 0. */
fun formatSpeed(bytesPerSecond: Long): String = when {
    bytesPerSecond <= 0L -> ""
    bytesPerSecond >= 1_000_000L -> "%.1f MB/s".format(bytesPerSecond / 1_000_000.0)
    else -> "%.0f KB/s".format(bytesPerSecond / 1_000.0)
}

/** `2m 15s`, `45s`, `1h 12m`, empty when unknown. */
fun formatEta(etaSeconds: Long): String = when {
    etaSeconds <= 0L -> ""
    etaSeconds < 60L -> "${etaSeconds}s left"
    etaSeconds < 3_600L -> {
        val m = etaSeconds / 60L
        val s = etaSeconds % 60L
        if (s > 0L) "${m}m ${s}s left" else "${m}m left"
    }
    else -> {
        val h = etaSeconds / 3_600L
        val m = (etaSeconds % 3_600L) / 60L
        if (m > 0L) "${h}h ${m}m left" else "${h}h left"
    }
}
