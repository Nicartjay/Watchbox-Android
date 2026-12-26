package space.nicart.watchbox.data.remote

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import space.nicart.watchbox.core.network.DAILY_CACHE_MILLIS
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

/** Summary returned by the English Wikipedia REST API for a person. */
data class WikipediaPersonSummary(
    val title: String,
    val extract: String,
    val description: String = "",
    val thumbnailUrl: String? = null,
    val pageUrl: String? = null,
)

/**
 * Keyless Wikipedia biography lookup for cast and directors.
 *
 * Used whenever TMDB lacks a biography (very common for anime voice actors, regional
 * performers, or extension-only credits without a TMDB id) or when TMDB is unreachable.
 */
class WikipediaPersonApi(
    private val client: HttpClient,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        explicitNulls = false
        coerceInputValues = true
    }

    private data class CacheEntry(val savedAtMs: Long, val value: Any)

    private val cache = ConcurrentHashMap<String, CacheEntry>()

    suspend fun lookup(name: String): WikipediaPersonSummary? {
        val cleanName = name.trim()
        if (cleanName.isBlank()) return null

        val key = cleanName.lowercase()
        cache[key]?.let { entry ->
            if (System.currentTimeMillis() - entry.savedAtMs < DAILY_CACHE_MILLIS) {
                return entry.value as? WikipediaPersonSummary
            }
            cache.remove(key, entry)
        }

        // Direct summary lookup first — fastest and avoids a search round-trip for exact titles.
        val direct = fetchSummary(cleanName)
        val resolved = if (direct != null) {
            direct
        } else {
            // Fall back to Wikipedia search with cinema disambiguation terms if the bare name
            // missed or hit a disambiguation page (e.g. "Chris Evans" -> actor vs radio host).
            val searchTitle = searchTitle("$cleanName actor OR director OR film")
                ?: searchTitle(cleanName)
            searchTitle?.let { fetchSummary(it) }
        }

        cache[key] = CacheEntry(
            savedAtMs = System.currentTimeMillis(),
            value = resolved ?: MISS,
        )
        return resolved
    }

    private suspend fun fetchSummary(title: String): WikipediaPersonSummary? {
        val encoded = URLEncoder.encode(title.replace(' ', '_'), "UTF-8").replace("+", "%20")
        val body = runCatching {
            val response = client.get("$SUMMARY_BASE/$encoded") {
                header(HttpHeaders.UserAgent, USER_AGENT)
                header(HttpHeaders.Accept, "application/json")
            }
            if (response.status.isSuccess()) response.bodyAsText() else null
        }.getOrNull() ?: return null

        return parseSummary(body, json)
    }

    private suspend fun searchTitle(query: String): String? {
        val encoded = URLEncoder.encode(query, "UTF-8").replace("+", "%20")
        val url = "$SEARCH_BASE?action=query&list=search&srsearch=$encoded&srlimit=3&format=json"
        val body = runCatching {
            val response = client.get(url) {
                header(HttpHeaders.UserAgent, USER_AGENT)
                header(HttpHeaders.Accept, "application/json")
            }
            if (response.status.isSuccess()) response.bodyAsText() else null
        }.getOrNull() ?: return null

        return parseSearchTitle(body, json)
    }

    companion object {
        private const val SUMMARY_BASE = "https://en.wikipedia.org/api/rest_v1/page/summary"
        private const val SEARCH_BASE = "https://en.wikipedia.org/w/api.php"
        private const val USER_AGENT = "WatchBox/1.0 (Android; cinema metadata enrichment)"
        private val MISS = Any()

        internal fun parseSummary(
            body: String,
            json: Json = Json { ignoreUnknownKeys = true; isLenient = true; explicitNulls = false },
        ): WikipediaPersonSummary? {
            val dto = runCatching { json.decodeFromString<WikiSummaryResponse>(body) }.getOrNull()
                ?: return null
            if (dto.type.equals("disambiguation", ignoreCase = true)) return null
            val extract = dto.extract.trim()
            if (extract.isBlank()) return null
            return WikipediaPersonSummary(
                title = dto.title.trim(),
                extract = extract,
                description = dto.description.orEmpty().trim(),
                thumbnailUrl = dto.originalImage?.source?.takeIf { it.isNotBlank() }
                    ?: dto.thumbnail?.source?.takeIf { it.isNotBlank() },
                pageUrl = dto.contentUrls?.mobile?.page?.takeIf { it.isNotBlank() }
                    ?: dto.contentUrls?.desktop?.page?.takeIf { it.isNotBlank() },
            )
        }

        internal fun parseSearchTitle(
            body: String,
            json: Json = Json { ignoreUnknownKeys = true; isLenient = true; explicitNulls = false },
        ): String? {
            val dto = runCatching { json.decodeFromString<WikiSearchResponse>(body) }.getOrNull()
                ?: return null
            return dto.query?.search.orEmpty()
                .firstOrNull { it.title.isNotBlank() }
                ?.title
                ?.trim()
        }
    }
}

@Serializable
private data class WikiSummaryResponse(
    val type: String = "",
    val title: String = "",
    val description: String? = null,
    val extract: String = "",
    val thumbnail: WikiImage? = null,
    @SerialName("originalimage") val originalImage: WikiImage? = null,
    @SerialName("content_urls") val contentUrls: WikiContentUrls? = null,
)

@Serializable
private data class WikiImage(val source: String = "")

@Serializable
private data class WikiContentUrls(
    val desktop: WikiPageUrl? = null,
    val mobile: WikiPageUrl? = null,
)

@Serializable
private data class WikiPageUrl(val page: String = "")

@Serializable
private data class WikiSearchResponse(val query: WikiSearchQuery? = null)

@Serializable
private data class WikiSearchQuery(val search: List<WikiSearchHit>? = null)

@Serializable
private data class WikiSearchHit(val title: String = "")
