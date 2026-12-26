package space.nicart.watchbox.data.remote

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.concurrent.ConcurrentHashMap

/**
 * One Official Soundtrack / OST track from Apple's free iTunes Search API.
 *
 * Mirrors WatchBox Desktop's `remote/ost.rs`: carries album art (upgraded to 300x300) and a
 * playable 30-second AAC audio preview URL.
 */
data class OstTrack(
    val title: String,
    val artist: String,
    val album: String,
    val artworkUrl: String?,
    val previewUrl: String,
    val storeUrl: String? = null,
)

/**
 * Official Soundtrack / OST previews via Apple's free iTunes Search API (no API key needed).
 *
 * Ports WatchBox Desktop's `apps/watchbox/src/remote/ost.rs` query, relevance filter,
 * artwork resolution upgrade, and 12-hour in-memory cache.
 */
class ItunesSoundtrackApi(
    private val client: HttpClient,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val cache = ConcurrentHashMap<String, CacheEntry>()

    suspend fun soundtrack(title: String): List<OstTrack> {
        val cleanTitle = title.trim()
        val key = cleanTitle.lowercase()
        if (key.isEmpty()) return emptyList()

        val now = System.currentTimeMillis()
        cache[key]?.takeIf { now - it.savedAtMs < CACHE_TTL_MS }?.let { return it.tracks }

        val body = withTimeoutOrNull(TIMEOUT_MS) {
            runCatching {
                val response = client.get(ITUNES_SEARCH_URL) {
                    parameter("term", "$cleanTitle soundtrack")
                    parameter("media", "music")
                    parameter("entity", "song")
                    parameter("limit", "15")
                    header(HttpHeaders.Accept, "application/json")
                }
                if (response.status.isSuccess()) response.bodyAsText() else null
            }.getOrNull()
        } ?: return emptyList()

        val tracks = parseItunesSoundtrackResponse(body = body, title = cleanTitle, json = json)
        cache[key] = CacheEntry(savedAtMs = now, tracks = tracks)
        return tracks
    }

    private data class CacheEntry(
        val savedAtMs: Long,
        val tracks: List<OstTrack>,
    )

    companion object {
        private const val ITUNES_SEARCH_URL = "https://itunes.apple.com/search"
        private const val CACHE_TTL_MS = 12L * 60L * 60L * 1000L
        private const val TIMEOUT_MS = 8_000L
        internal const val MAX_TRACKS = 8
    }
}

@Serializable
private data class ItunesSearchResponse(
    val results: List<ItunesTrackDto> = emptyList(),
)

@Serializable
private data class ItunesTrackDto(
    @SerialName("trackName") val trackName: String = "",
    @SerialName("artistName") val artistName: String = "",
    @SerialName("collectionName") val collectionName: String = "",
    @SerialName("artworkUrl100") val artworkUrl100: String? = null,
    @SerialName("previewUrl") val previewUrl: String? = null,
    @SerialName("trackViewUrl") val trackViewUrl: String? = null,
)

/**
 * Pure parser and relevance filter mirroring WatchBox Desktop's `ost::soundtrack`:
 * keeps up to 8 playable preview tracks whose track or album name references the title
 * (words of length >= 3) or soundtrack/original score.
 */
internal fun parseItunesSoundtrackResponse(
    body: String,
    title: String,
    json: Json = Json { ignoreUnknownKeys = true },
): List<OstTrack> {
    val parsed = runCatching { json.decodeFromString<ItunesSearchResponse>(body) }.getOrNull()
        ?: return emptyList()
    val words = title.trim()
        .lowercase()
        .split(Regex("""\s+"""))
        .filter { it.length >= 3 }

    val out = ArrayList<OstTrack>(ItunesSoundtrackApi.MAX_TRACKS)
    for (item in parsed.results) {
        val preview = item.previewUrl?.trim()?.takeIf { it.isNotEmpty() } ?: continue
        val trackName = item.trackName.trim()
        if (trackName.isEmpty()) continue
        val hay = "${item.collectionName} $trackName".lowercase()
        val relevant = words.isEmpty() ||
            words.any { hay.contains(it) } ||
            hay.contains("soundtrack") ||
            hay.contains("original score")
        if (!relevant) continue

        out.add(
            OstTrack(
                title = trackName,
                artist = item.artistName.trim(),
                album = item.collectionName.trim(),
                artworkUrl = item.artworkUrl100
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() }
                    ?.replace("100x100bb", "300x300bb"),
                previewUrl = preview,
                storeUrl = item.trackViewUrl?.trim()?.takeIf { it.isNotEmpty() },
            ),
        )
        if (out.size >= ItunesSoundtrackApi.MAX_TRACKS) break
    }
    return out
}
