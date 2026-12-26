package space.nicart.watchbox.data.remote

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.util.concurrent.ConcurrentHashMap

/**
 * Resolves a hero trailer by turning a TMDB YouTube key into a playable stream.
 *
 * TMDB only ever returns YouTube keys, never files. YouTube's `VISIONOS` player
 * client - reached through the same keyless InnerTube endpoint the web player
 * uses - answers with direct `googlevideo` URLs and an HLS master manifest, with
 * no signature deciphering or JavaScript runner needed. The manifest is returned
 * because it carries video and audio renditions together, so the existing unmute
 * toggle keeps working; a direct video-only MP4 is the fallback when a response
 * has no manifest.
 *
 * The player call answers `LOGIN_REQUIRED` unless a visitor token is presented,
 * so one is fetched from YouTube's tiny `sw.js_data` payload first. Measured from
 * the live service on 18 December 2026: the token fetch took ~0.2s, resolution
 * ~0.5s, and ten of ten trailer keys answered `OK`. The signed manifest URLs live
 * about six hours, so nothing is cached beyond the process.
 *
 * Every failure degrades to null and the hero shows its backdrop, like the other
 * providers. This is an undocumented endpoint and can change without notice.
 */
class YouTubeTrailerApi(
    private val client: HttpClient,
    /** The title's TMDB videos, normally backed by [TmdbApi.videos]. */
    private val videos: suspend (tmdbId: Int, isMovie: Boolean) -> List<TmdbVideo>,
) : TrailerProvider {

    /** Resolved trailers by YouTube key, for the process lifetime (signed URLs expire). */
    private val cache = ConcurrentHashMap<String, Trailer>()

    /** Keys known to have no playable stream, so a settled miss is not re-asked. */
    private val misses = ConcurrentHashMap.newKeySet<String>()

    @Volatile
    private var visitor: String? = null

    override suspend fun trailer(tmdbId: Int, isMovie: Boolean): Trailer? =
        trailerExcluding(tmdbId, imdbId = null, isMovie = isMovie, excludedUrls = emptySet())

    override suspend fun trailerExcluding(
        tmdbId: Int,
        imdbId: String?,
        isMovie: Boolean,
        excludedUrls: Set<String>,
    ): Trailer? {
        if (tmdbId <= 0) return null
        return withTimeoutOrNull(TOTAL_TIMEOUT_MS) {
            val found = runCatching { videos(tmdbId, isMovie) }.getOrNull().orEmpty()
            pickTrailerKeys(found)
                .take(MAX_CANDIDATES)
                .firstNotNullOfOrNull { key ->
                    resolve(key)?.takeIf { it.url !in excludedUrls }
                }
        }
    }

    private suspend fun resolve(videoId: String): Trailer? {
        cache[videoId]?.let { return it }
        if (videoId in misses) return null

        val first = visitor(forceRefresh = false)
        if (first != null) {
            when (val attempt = attempt(videoId, first)) {
                is Attempt.Playable -> {
                    cache[videoId] = attempt.trailer
                    return attempt.trailer
                }
                Attempt.Rejected -> {
                    misses += videoId
                    return null
                }
                Attempt.BotGate, Attempt.Retry -> Unit
            }
        }

        // A missing or stale visitor token is the usual reason for the bot gate;
        // one fresh token is worth trying before giving up on this key.
        val fresh = visitor(forceRefresh = true) ?: return null
        return when (val attempt = attempt(videoId, fresh)) {
            is Attempt.Playable -> attempt.trailer.also { cache[videoId] = it }
            Attempt.Rejected -> {
                misses += videoId
                null
            }
            Attempt.BotGate, Attempt.Retry -> null
        }
    }

    private sealed interface Attempt {
        data class Playable(val trailer: Trailer) : Attempt
        data object Rejected : Attempt
        data object BotGate : Attempt
        data object Retry : Attempt
    }

    private suspend fun attempt(videoId: String, visitorData: String): Attempt {
        val response = withTimeoutOrNull(ATTEMPT_TIMEOUT_MS) {
            runCatching {
                client.post(PLAYER_URL) {
                    contentType(ContentType.Application.Json)
                    header("User-Agent", VISIONOS_USER_AGENT)
                    header("X-YouTube-Client-Name", CLIENT_NAME_ID)
                    header("X-YouTube-Client-Version", CLIENT_VERSION)
                    header("Origin", "https://www.youtube.com")
                    header("X-Goog-Visitor-Id", visitorData)
                    setBody(json.encodeToString(PlayerRequest.serializer(), playerRequest(videoId)))
                }
            }.getOrNull()
        } ?: return Attempt.Retry

        if (!response.status.isSuccess()) return Attempt.Retry
        val body = withTimeoutOrNull(ATTEMPT_TIMEOUT_MS) {
            runCatching { response.bodyAsText() }.getOrNull()
        } ?: return Attempt.Retry
        val parsed = parsePlayer(body) ?: return Attempt.Retry

        return when {
            parsed.status.equals("OK", ignoreCase = true) ->
                parsed.trailer?.let { Attempt.Playable(it) } ?: Attempt.Retry
            parsed.status.equals("LOGIN_REQUIRED", ignoreCase = true) -> Attempt.BotGate
            else -> Attempt.Rejected
        }
    }

    private suspend fun visitor(forceRefresh: Boolean): String? {
        if (!forceRefresh) visitor?.let { return it }

        val body = withTimeoutOrNull(VISITOR_TIMEOUT_MS) {
            runCatching {
                val response = client.get(SW_DATA_URL) {
                    header("User-Agent", VISIONOS_USER_AGENT)
                }
                if (response.status.isSuccess()) response.bodyAsText() else null
            }.getOrNull()
        }

        val parsed = body?.let(::parseVisitorData)
        if (parsed != null) visitor = parsed
        return parsed
    }

    internal companion object {
        const val SW_DATA_URL = "https://www.youtube.com/sw.js_data"
        const val PLAYER_URL = "https://www.youtube.com/youtubei/v1/player?prettyPrint=false"

        private const val CLIENT_NAME_ID = "101"
        private const val CLIENT_VERSION = "1.02"
        private const val MIN_VISITOR_LENGTH = 100
        private const val MAX_CANDIDATES = 3
        private const val HLS_MIME_TYPE = "application/x-mpegURL"

        /** Tight per-step & overall caps so YouTube fallback never stalls the Detail hero. */
        internal const val VISITOR_TIMEOUT_MS: Long = 2_500L
        internal const val ATTEMPT_TIMEOUT_MS: Long = 3_500L
        internal const val TOTAL_TIMEOUT_MS: Long = 6_500L

        private const val VISIONOS_USER_AGENT =
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 15_7_3) AppleWebKit/605.1.15 " +
                "(KHTML, like Gecko) Version/26.0 Safari/605.1.15"

        private val UNSUITABLE_NAME = Regex(
            "\\b(review|reaction|featurette|interview|behind the scenes|breakdown|explained|recap)\\b",
            RegexOption.IGNORE_CASE,
        )

        val json = Json {
            ignoreUnknownKeys = true
            isLenient = true
            explicitNulls = false
            coerceInputValues = true
            // The request DTOs express the client context through defaults.
            encodeDefaults = true
        }

        private fun playerRequest(videoId: String) = PlayerRequest(
            context = PlayerContext(),
            videoId = videoId,
            contentCheckOk = true,
            racyCheckOk = true,
            playbackContext = PlaybackContext(),
        )

        /**
         * Candidate YouTube keys, best first.
         *
         * Official trailers first, then teasers, then anything else; a video whose
         * name actually says "trailer" wins ties, newest first. Entries whose name
         * reads as a review or featurette are dropped even when TMDB typed them as a
         * Trailer - Oppenheimer's newest official "Trailer" is a review, and it
         * would have been picked ahead of the real one.
         */
        internal fun pickTrailerKeys(videos: List<TmdbVideo>): List<String> =
            videos
                .filter { it.key.isNotBlank() && !UNSUITABLE_NAME.containsMatchIn(it.name) }
                .sortedWith(
                    compareBy<TmdbVideo> { if (it.official) 0 else 1 }
                        .thenBy { typeRank(it.type) }
                        .thenBy { if (it.name.contains("trailer", ignoreCase = true)) 0 else 1 }
                        .thenByDescending { it.publishedAt },
                )
                .map { it.key }
                .distinct()

        private fun typeRank(type: String): Int = when (type.lowercase()) {
            "trailer" -> 0
            "teaser" -> 1
            else -> 2
        }

        /**
         * Reads the visitor token out of the `sw.js_data` payload, or null.
         *
         * The body is YouTube's `)]}'` guarded JSON; the token is the long
         * `Cg…` string nested inside it. Found structurally rather than by a fixed
         * index, since the shape has no contract.
         */
        internal fun parseVisitorData(body: String): String? {
            val start = body.indexOf('[')
            if (start < 0) return null
            val root = runCatching { json.parseToJsonElement(body.substring(start)) }.getOrNull()
                ?: return null
            return findVisitor(root)
        }

        private fun findVisitor(element: JsonElement): String? = when (element) {
            is JsonPrimitive -> element.contentOrNull
                ?.takeIf { it.startsWith("Cg") && it.length >= MIN_VISITOR_LENGTH }
            is JsonArray -> element.firstNotNullOfOrNull(::findVisitor)
            is JsonObject -> element.values.firstNotNullOfOrNull(::findVisitor)
        }

        /** Reads a player response, or null when it is not JSON this understands. */
        internal fun parsePlayer(body: String): PlayerOutcome? {
            val response = runCatching { json.decodeFromString<PlayerResponse>(body) }.getOrNull()
                ?: return null
            val status = response.playabilityStatus.status
            val trailer = if (status.equals("OK", ignoreCase = true)) {
                pickStream(response.streamingData)
            } else {
                null
            }
            return PlayerOutcome(status = status, trailer = trailer)
        }

        private fun pickStream(data: StreamingData?): Trailer? {
            if (data == null) return null

            data.hlsManifestUrl?.takeIf { it.isNotBlank() }?.let { hls ->
                return Trailer(url = hls, mimeType = HLS_MIME_TYPE)
            }

            // A response without a manifest: use a muxed MP4 if one is offered,
            // otherwise the best H.264 adaptive video stream. Video-only is enough
            // for the muted hero; the audio toggle will simply have no audio.
            pickDirectMp4(
                data.formats.filter {
                    !it.url.isNullOrBlank() && it.mimeType.orEmpty().startsWith("video/mp4")
                },
            )?.let { return Trailer(url = it.url!!, mimeType = "video/mp4") }

            pickDirectMp4(
                data.adaptiveFormats.filter {
                    !it.url.isNullOrBlank() &&
                        it.mimeType.orEmpty().startsWith("video/mp4") &&
                        it.mimeType.orEmpty().contains("avc1", ignoreCase = true)
                },
            )?.let { return Trailer(url = it.url!!, mimeType = "video/mp4") }

            return null
        }

        /** Highest quality up to 1080p, or the smallest if everything is larger. */
        private fun pickDirectMp4(formats: List<StreamFormat>): StreamFormat? =
            formats
                .filter { (it.height ?: 0) in 1..1080 }
                .maxByOrNull { it.height ?: 0 }
                ?: formats.minByOrNull { it.height ?: 0 }
    }
}

internal data class PlayerOutcome(
    val status: String,
    val trailer: Trailer?,
)

@Serializable
private data class PlayerRequest(
    val context: PlayerContext,
    val videoId: String,
    val contentCheckOk: Boolean,
    val racyCheckOk: Boolean,
    val playbackContext: PlaybackContext,
)

@Serializable
private data class PlayerContext(
    val client: PlayerClient = PlayerClient(),
)

@Serializable
private data class PlayerClient(
    val clientName: String = "VISIONOS",
    val clientVersion: String = "1.02",
    val deviceMake: String = "Apple",
    val deviceModel: String = "RealityDevice17,1",
    val userAgent: String =
        "Mozilla/5.0 (Macintosh; Intel Mac OS X 15_7_3) AppleWebKit/605.1.15 " +
            "(KHTML, like Gecko) Version/26.0 Safari/605.1.15",
    val osName: String = "visionOS",
    val osVersion: String = "26.5.23O471",
    val hl: String = "en",
    val timeZone: String = "UTC",
    val utcOffsetMinutes: Int = 0,
)

@Serializable
private data class PlaybackContext(
    val contentPlaybackContext: ContentPlaybackContext = ContentPlaybackContext(),
)

@Serializable
private data class ContentPlaybackContext(
    val html5Preference: String = "HTML5_PREF_WANTS",
)

@Serializable
private data class PlayerResponse(
    val playabilityStatus: PlayabilityStatus = PlayabilityStatus(),
    val streamingData: StreamingData? = null,
)

@Serializable
private data class PlayabilityStatus(
    val status: String = "",
    val reason: String = "",
)

@Serializable
private data class StreamingData(
    val formats: List<StreamFormat> = emptyList(),
    val adaptiveFormats: List<StreamFormat> = emptyList(),
    val hlsManifestUrl: String? = null,
)

@Serializable
private data class StreamFormat(
    val itag: Int = 0,
    val url: String? = null,
    val mimeType: String? = null,
    val qualityLabel: String? = null,
    val height: Int? = null,
    val bitrate: Int? = null,
)
