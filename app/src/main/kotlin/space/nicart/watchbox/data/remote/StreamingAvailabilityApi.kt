package space.nicart.watchbox.data.remote

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/** One streaming brand/service returned by Movie of the Night's `/v4/countries` catalog. */
data class SaBrandOption(
    val id: String,
    val name: String,
    /** Country code guaranteed to carry this service (user's country when available, else fallback). */
    val countryCode: String = "us",
    /** Optional `#RRGGBB` brand theme color from Movie of the Night API. */
    val themeColorHex: String? = null,
)

/** Country entry from Movie of the Night's `/v4/countries`. */
data class SaCountryEntry(
    val code: String,
    val name: String,
    val serviceIds: List<String>,
)

/** Combined `/v4/countries` snapshot: every supported country + unified list of available brands. */
data class SaCountriesCatalog(
    val countries: Map<String, SaCountryEntry>,
    val brands: List<SaBrandOption>,
)

/** Cursor-paginated show page from Movie of the Night's `/v4/shows/search/filters`. */
data class SaPagedShows(
    val items: List<TmdbCatalogueItem>,
    val nextCursor: String?,
    val hasMore: Boolean,
)

/**
 * Client for Movie of the Night's **Streaming Availability API v4**
 * (`https://api.movieofthenight.com/v4`, developer portal:
 * `https://developers.movieofthenight.com/`).
 *
 * When the user supplies a Movie of the Night API key in Settings, powers the homepage
 * exclusively via Movie of the Night endpoints:
 *  - `GET /v4/countries` — live list of supported countries & streaming brands per country
 *  - `GET /v4/shows/top` — official daily Top 10 charts per brand & per country
 *  - `GET /v4/changes` — newly added & upcoming streaming titles in the user's country
 *  - `GET /v4/shows/search/filters` — regional trending (weekly/monthly), brand catalogs,
 *    top-rated movies, popular series, and cursor-paginated genre browsing
 */
class StreamingAvailabilityApi(
    private val client: HttpClient,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val cache = ConcurrentHashMap<String, CacheEntry>()

    @Volatile
    private var countriesCache: Pair<Long, Map<String, SaCountryDto>>? = null

    @Volatile
    private var backoffUntilMs: Long = 0L

    @Volatile
    private var lastKeyHash: Int = 0

    private fun isKeyUsable(apiKey: String): Boolean {
        val clean = apiKey.trim()
        if (clean.isEmpty()) return false
        val hash = clean.hashCode()
        if (hash != lastKeyHash) {
            lastKeyHash = hash
            backoffUntilMs = 0L
            cache.clear()
            countriesCache = null
        }
        return System.currentTimeMillis() >= backoffUntilMs
    }

    /**
     * Fetches `/v4/countries` (cached 24h) and builds:
     *  - every supported country (`countries`)
     *  - the unified brand list (`brands`), putting brands available in [userCountryCode] first
     *    (in Movie of the Night's regional order), followed by all remaining brands available
     *    across the Movie of the Night API so every brand in the single homepage bar works.
     */
    suspend fun countriesAndBrands(
        apiKey: String,
        userCountryCode: String = "US",
    ): SaCountriesCatalog {
        val cleanKey = apiKey.trim()
        val cc = normalizeCountry(userCountryCode)
        val rawMap = fetchCountriesMap(cleanKey)
        if (rawMap.isEmpty()) {
            return SaCountriesCatalog(
                countries = emptyMap(),
                brands = SA_DEFAULT_BRANDS.map { it.copy(countryCode = if (it.id in GLOBAL_CORE_SERVICES) cc else it.countryCode) },
            )
        }
        return buildSaCountriesCatalog(rawMap, cc)
    }

    /**
     * Returns the Top 20 countries supported by Movie of the Night API, placing [currentCountryCode]
     * first when supported.
     */
    suspend fun supportedTopCountries(
        apiKey: String,
        currentCountryCode: String = "US",
    ): List<TmdbCountryOption> {
        val rawMap = fetchCountriesMap(apiKey.trim())
        if (rawMap.isEmpty()) return orderedTrendingCountries(currentCountryCode)
        val supportedUpper = rawMap.keys.mapTo(HashSet()) { it.uppercase(Locale.US) }
        return buildSupportedTop20Countries(supportedUpper, currentCountryCode)
    }

    /**
     * Top popular streaming titles this week in [countryCode] (for Homepage Top 10 & Spotlight).
     */
    suspend fun trendingWeekly(
        apiKey: String,
        countryCode: String = "US",
    ): List<TmdbCatalogueItem> {
        val cc = normalizeCountry(countryCode)
        return searchFiltersPage(
            apiKey = apiKey,
            params = mapOf(
                "country" to cc,
                "order_by" to "popularity_1week",
                "order_direction" to "desc",
            ),
        ).items
    }

    /**
     * Per-country trending titles for [window]:
     *  - `DAILY`: official daily `/v4/shows/top` across that country's actual top streaming
     *    services (discovered from `/v4/countries`), falling back to `popularity_1week` if empty
     *  - `WEEKLY`: `popularity_1week`
     *  - `MONTHLY`: `popularity_1month`
     */
    suspend fun trendingByCountry(
        apiKey: String,
        countryCode: String,
        window: TrendingWindow,
    ): List<TmdbCatalogueItem> {
        val cleanKey = apiKey.trim()
        if (!isKeyUsable(cleanKey)) return emptyList()
        val cc = normalizeCountry(countryCode)

        if (window == TrendingWindow.DAILY) {
            val rawCountries = fetchCountriesMap(cleanKey)
            val countryServices = rawCountries[cc]?.services.orEmpty()
                .map { it.id.trim().lowercase(Locale.US) }
                .filter { it in OFFICIAL_TOP_SERVICES }
                .ifEmpty { listOf("netflix", "prime", "disney", "apple") }
                .take(4)

            val topCharts = coroutineScope {
                countryServices.map { svc ->
                    async { topShowsForService(cleanKey, cc, svc) }
                }.awaitAll()
            }
            val merged = interleaveLists(topCharts)
            if (merged.isNotEmpty()) return merged
        }

        val orderBy = when (window) {
            TrendingWindow.DAILY,
            TrendingWindow.WEEKLY,
            -> "popularity_1week"
            TrendingWindow.MONTHLY -> "popularity_1month"
        }
        return searchFiltersPage(
            apiKey = cleanKey,
            params = mapOf(
                "country" to cc,
                "order_by" to orderBy,
                "order_direction" to "desc",
            ),
        ).items
    }

    /**
     * Newly released movies & series now streaming digitally in [countryCode].
     *
     * Restricts to [currentYear - 1 .. currentYear] so older catalog re-additions (e.g. a 1985
     * film newly licensed on a service this week) never pollute "Recently Released".
     */
    suspend fun recentlyReleased(
        apiKey: String,
        countryCode: String = "US",
    ): List<TmdbCatalogueItem> = coroutineScope {
        val cleanKey = apiKey.trim()
        if (!isKeyUsable(cleanKey)) return@coroutineScope emptyList()
        val cc = normalizeCountry(countryCode)
        val currentYear = Calendar.getInstance().get(Calendar.YEAR)
        val minYear = currentYear - 1

        val releaseDateJob = async {
            searchFiltersPage(
                apiKey = cleanKey,
                params = mapOf(
                    "country" to cc,
                    "order_by" to "release_date",
                    "order_direction" to "desc",
                    "year_min" to minYear.toString(),
                    "year_max" to currentYear.toString(),
                    "rating_min" to "55",
                ),
            ).items
        }
        val newChangesJob = async {
            catalogChanges(cleanKey, cc, changeType = "new", showType = null)
        }
        val freshDrops = filterRecentReleaseItems(newChangesJob.await(), minYear = minYear, maxYear = currentYear)
        val recentByDate = filterRecentReleaseItems(releaseDateJob.await(), minYear = minYear, maxYear = currentYear)
        (recentByDate + freshDrops)
            .distinctBy { it.tmdbId to it.type }
            .take(20)
    }

    /**
     * Current & upcoming series in [countryCode], combining recent upcoming `/v4/changes`
     * with currently popular weekly series.
     */
    suspend fun popularSeries(
        apiKey: String,
        countryCode: String = "US",
    ): List<TmdbCatalogueItem> = coroutineScope {
        val cleanKey = apiKey.trim()
        if (!isKeyUsable(cleanKey)) return@coroutineScope emptyList()
        val cc = normalizeCountry(countryCode)
        val currentYear = Calendar.getInstance().get(Calendar.YEAR)

        val upcomingJob = async {
            catalogChanges(cleanKey, cc, changeType = "upcoming", showType = "series")
        }
        val popularJob = async {
            searchFiltersPage(
                apiKey = cleanKey,
                params = mapOf(
                    "country" to cc,
                    "show_type" to "series",
                    "order_by" to "popularity_1week",
                    "order_direction" to "desc",
                ),
            ).items
        }
        val recentUpcoming = filterRecentReleaseItems(
            upcomingJob.await(),
            minYear = currentYear - 2,
            maxYear = currentYear + 1,
        )
        (recentUpcoming.take(6) + popularJob.await())
            .distinctBy { it.tmdbId to it.type }
            .take(20)
    }

    /**
     * Top rated movies available for streaming in [countryCode].
     */
    suspend fun topRatedMovies(
        apiKey: String,
        countryCode: String = "US",
    ): List<TmdbCatalogueItem> {
        val cc = normalizeCountry(countryCode)
        return searchFiltersPage(
            apiKey = apiKey,
            params = mapOf(
                "country" to cc,
                "show_type" to "movie",
                "order_by" to "rating",
                "order_direction" to "desc",
                "rating_min" to "75",
            ),
        ).items
    }

    /**
     * Official daily Top 10 (combined movies & series) for a Movie of the Night [serviceId] in
     * [countryCode], falling back to Movie of the Night's `/v4/shows/search/filters?catalogs={serviceId}`
     * for brands without an official Top 10 chart (or to pad up to 10 items).
     */
    suspend fun brandCatalog(
        apiKey: String,
        serviceId: String,
        countryCode: String = "US",
    ): List<TmdbCatalogueItem> {
        val cleanKey = apiKey.trim()
        if (!isKeyUsable(cleanKey)) return emptyList()
        val cleanService = serviceId.trim().lowercase(Locale.US)
        if (cleanService.isEmpty()) return emptyList()
        val cc = normalizeCountry(countryCode)

        val official = if (cleanService in OFFICIAL_TOP_SERVICES) {
            topShowsForService(cleanKey, cc, cleanService)
        } else {
            emptyList()
        }
        if (official.size >= 10) return official.take(10)

        val popular = searchFiltersPage(
            apiKey = cleanKey,
            params = mapOf(
                "country" to cc,
                "catalogs" to cleanService,
                "order_by" to "popularity_1week",
                "order_direction" to "desc",
            ),
        ).items
        return (official + popular).distinctBy { it.tmdbId to it.type }.take(10)
    }

    /**
     * Cursor-paginated Popular Genre catalog purely from Movie of the Night API.
     */
    suspend fun genreCatalogPage(
        apiKey: String,
        genre: TmdbGenreTile,
        countryCode: String = "US",
        cursor: String? = null,
    ): SaPagedShows {
        val genreSlug = tmdbGenreToStreamingAvailabilityId(genre.name)
            ?: return SaPagedShows(emptyList(), null, false)
        val cc = normalizeCountry(countryCode)
        val params = buildMap {
            put("country", cc)
            put("genres", genreSlug)
            put("order_by", "popularity_1week")
            put("order_direction", "desc")
            if (!cursor.isNullOrBlank()) put("cursor", cursor)
        }
        return searchFiltersPage(apiKey = apiKey, params = params)
    }

    private suspend fun fetchCountriesMap(apiKey: String): Map<String, SaCountryDto> {
        if (!isKeyUsable(apiKey)) return emptyMap()
        val now = System.currentTimeMillis()
        countriesCache?.takeIf { now - it.first < COUNTRIES_CACHE_TTL_MS }?.let { return it.second }

        val body = request(apiKey = apiKey, path = "countries", params = emptyMap()) ?: return emptyMap()
        val parsed = parseStreamingAvailabilityCountries(body, json)
        if (parsed.isNotEmpty()) {
            countriesCache = now to parsed
        }
        return parsed
    }

    private suspend fun topShowsForService(
        apiKey: String,
        countryCode: String,
        serviceId: String,
    ): List<TmdbCatalogueItem> {
        val cacheKey = "top:$countryCode:$serviceId"
        val now = System.currentTimeMillis()
        cache[cacheKey]?.takeIf { now - it.savedAtMs < CACHE_TTL_MS }?.let { return it.items }

        val body = request(
            apiKey = apiKey,
            path = "shows/top",
            params = mapOf(
                "country" to countryCode,
                "service" to serviceId,
            ),
        ) ?: return emptyList()

        val items = parseStreamingAvailabilityTopShows(body, json)
        if (items.isNotEmpty()) {
            cache[cacheKey] = CacheEntry(savedAtMs = now, items = items)
        }
        return items
    }

    private suspend fun catalogChanges(
        apiKey: String,
        countryCode: String,
        changeType: String,
        showType: String?,
    ): List<TmdbCatalogueItem> {
        val cacheKey = "changes:$countryCode:$changeType:${showType.orEmpty()}"
        val now = System.currentTimeMillis()
        cache[cacheKey]?.takeIf { now - it.savedAtMs < CACHE_TTL_MS }?.let { return it.items }

        val body = request(
            apiKey = apiKey,
            path = "changes",
            params = buildMap {
                put("country", countryCode)
                put("change_type", changeType)
                put("item_type", "show")
                if (!showType.isNullOrBlank()) put("show_type", showType)
            },
        ) ?: return emptyList()

        val items = parseStreamingAvailabilityChangesResponse(body, json)
        if (items.isNotEmpty()) {
            cache[cacheKey] = CacheEntry(savedAtMs = now, items = items)
        }
        return items
    }

    private suspend fun searchFiltersPage(
        apiKey: String,
        params: Map<String, String>,
    ): SaPagedShows {
        val cleanKey = apiKey.trim()
        if (!isKeyUsable(cleanKey)) return SaPagedShows(emptyList(), null, false)

        val cacheKey = "filters:" + params.entries.sortedBy { it.key }.joinToString("&") { "${it.key}=${it.value}" }
        val now = System.currentTimeMillis()
        cache[cacheKey]?.takeIf { now - it.savedAtMs < CACHE_TTL_MS }?.let {
            return SaPagedShows(it.items, it.nextCursor, it.hasMore)
        }

        val body = request(
            apiKey = cleanKey,
            path = "shows/search/filters",
            params = params,
        ) ?: return SaPagedShows(emptyList(), null, false)

        val page = parseStreamingAvailabilitySearchPage(body, json)
        if (page.items.isNotEmpty()) {
            cache[cacheKey] = CacheEntry(
                savedAtMs = now,
                items = page.items,
                nextCursor = page.nextCursor,
                hasMore = page.hasMore,
            )
        }
        return page
    }

    private suspend fun request(
        apiKey: String,
        path: String,
        params: Map<String, String>,
    ): String? {
        if (!isKeyUsable(apiKey)) return null
        return withTimeoutOrNull(TIMEOUT_MS) {
            runCatching {
                val response = client.get("$BASE_URL/$path") {
                    params.forEach { (k, v) -> parameter(k, v) }
                    header("X-API-Key", apiKey.trim())
                    header(HttpHeaders.Accept, "application/json")
                }
                val code = response.status.value
                if (code == 401 || code == 403 || code == 429) {
                    backoffUntilMs = System.currentTimeMillis() + BACKOFF_MS
                    return@runCatching null
                }
                if (response.status.isSuccess()) response.bodyAsText() else null
            }.getOrNull()
        }
    }

    private fun normalizeCountry(code: String): String {
        val clean = code.trim().lowercase(Locale.US)
        return if (clean.length == 2 && clean.all { it in 'a'..'z' }) clean else "us"
    }

    private data class CacheEntry(
        val savedAtMs: Long,
        val items: List<TmdbCatalogueItem>,
        val nextCursor: String? = null,
        val hasMore: Boolean = false,
    )

    companion object {
        const val DEVELOPER_PORTAL_URL = "https://developers.movieofthenight.com/"
        private const val BASE_URL = "https://api.movieofthenight.com/v4"
        private const val TIMEOUT_MS = 9_000L
        private const val CACHE_TTL_MS = 6L * 60L * 60L * 1000L
        private const val COUNTRIES_CACHE_TTL_MS = 24L * 60L * 60L * 1000L
        private const val BACKOFF_MS = 10L * 60L * 1000L

        private val GLOBAL_CORE_SERVICES = setOf(
            "netflix",
            "prime",
            "disney",
            "apple",
            "hbo",
            "crunchyroll",
            "mubi",
            "curiosity",
        )

        private val OFFICIAL_TOP_SERVICES = setOf(
            "netflix",
            "prime",
            "disney",
            "apple",
            "hbo",
            "hulu",
            "paramount",
            "peacock",
            "crunchyroll",
            "starz",
        )
    }
}

/**
 * Fallback list of streaming brands supported by Movie of the Night API v4 if `/v4/countries`
 * hasn't returned yet; superseded automatically by the live `/v4/countries` response.
 */
val SA_DEFAULT_BRANDS: List<SaBrandOption> = listOf(
    SaBrandOption("netflix", "Netflix", "us", "#E50914"),
    SaBrandOption("disney", "Disney+", "us", "#113CCF"),
    SaBrandOption("prime", "Prime Video", "us", "#00A8E1"),
    SaBrandOption("apple", "Apple TV+", "us", "#FFFFFF"),
    SaBrandOption("hbo", "Max", "us", "#002BE7"),
    SaBrandOption("hulu", "Hulu", "us", "#1CE783"),
    SaBrandOption("paramount", "Paramount+", "us", "#0064FF"),
    SaBrandOption("peacock", "Peacock", "us", "#F4B400"),
    SaBrandOption("crunchyroll", "Crunchyroll", "us", "#F47521"),
    SaBrandOption("starz", "Starz", "us", "#00B5AD"),
    SaBrandOption("mubi", "MUBI", "us", "#2B56F5"),
    SaBrandOption("tubi", "Tubi", "us", "#FA382F"),
    SaBrandOption("pluto", "Pluto TV", "us", "#FFF200"),
    SaBrandOption("curiosity", "Curiosity Stream", "us", "#F5A623"),
    SaBrandOption("iplayer", "BBC iPlayer", "gb", "#FF4C98"),
    SaBrandOption("itvx", "ITVX", "gb", "#C8F500"),
    SaBrandOption("all4", "Channel 4", "gb", "#00B4A6"),
    SaBrandOption("britbox", "BritBox", "us", "#1E90FF"),
    SaBrandOption("crave", "Crave", "ca", "#2D6BFF"),
    SaBrandOption("stan", "Stan", "au", "#0072FF"),
    SaBrandOption("hotstar", "JioHotstar", "in", "#0F1014"),
    SaBrandOption("zee5", "ZEE5", "in", "#8230C6"),
    SaBrandOption("wow", "WOW", "de", "#00D1B2"),
)

@Serializable
internal data class SaCountryDto(
    @SerialName("countryCode") val countryCode: String = "",
    val name: String = "",
    val services: List<SaServiceDto> = emptyList(),
)

@Serializable
internal data class SaServiceDto(
    val id: String = "",
    val name: String = "",
    @SerialName("themeColorCode") val themeColorCode: String? = null,
)

@Serializable
private data class SaSearchResponse(
    val shows: List<SaShowDto>? = null,
    @SerialName("hasMore") val hasMore: Boolean = false,
    @SerialName("nextCursor") val nextCursor: String? = null,
)

@Serializable
private data class SaChangesResponse(
    val changes: List<SaChangeDto>? = null,
    val shows: Map<String, SaShowDto>? = null,
)

@Serializable
private data class SaChangeDto(
    @SerialName("showId") val showId: String = "",
)

@Serializable
private data class SaShowDto(
    val id: String = "",
    @SerialName("showType") val showType: String = "",
    @SerialName("tmdbId") val tmdbId: String? = null,
    val title: String = "",
    val overview: String? = null,
    @SerialName("releaseYear") val releaseYear: Int? = null,
    @SerialName("firstAirYear") val firstAirYear: Int? = null,
    val rating: Int = 0,
    val genres: List<SaGenreDto>? = null,
    @SerialName("imageSet") val imageSet: SaImageSetDto? = null,
)

@Serializable
private data class SaGenreDto(
    val id: String = "",
    val name: String = "",
)

@Serializable
private data class SaImageSetDto(
    @SerialName("verticalPoster") val verticalPoster: Map<String, String>? = null,
    @SerialName("horizontalPoster") val horizontalPoster: Map<String, String>? = null,
    @SerialName("verticalBackdrop") val verticalBackdrop: Map<String, String>? = null,
    @SerialName("horizontalBackdrop") val horizontalBackdrop: Map<String, String>? = null,
)

internal fun parseStreamingAvailabilityCountries(
    body: String,
    json: Json = Json { ignoreUnknownKeys = true },
): Map<String, SaCountryDto> {
    val parsed = runCatching { json.decodeFromString<Map<String, SaCountryDto>>(body) }.getOrNull()
        ?: return emptyMap()
    return parsed.entries
        .associate { (k, v) ->
            val cc = v.countryCode.ifBlank { k }.trim().lowercase(Locale.US)
            cc to v.copy(countryCode = cc)
        }
}

internal fun buildSaCountriesCatalog(
    rawMap: Map<String, SaCountryDto>,
    userCountryCode: String,
): SaCountriesCatalog {
    val cc = userCountryCode.trim().lowercase(Locale.US).ifBlank { "us" }
    val countries = rawMap.mapValues { (code, dto) ->
        SaCountryEntry(
            code = code.uppercase(Locale.US),
            name = dto.name.ifBlank { tmdbCountryOption(code).name },
            serviceIds = dto.services.map { it.id.trim().lowercase(Locale.US) }.filter { it.isNotEmpty() },
        )
    }

    val seen = LinkedHashMap<String, SaBrandOption>()

    // 1. User's country services first, preserving Movie of the Night's regional popularity order.
    rawMap[cc]?.services.orEmpty().forEach { svc ->
        val id = svc.id.trim().lowercase(Locale.US)
        if (id.isNotEmpty() && id !in seen) {
            seen[id] = SaBrandOption(
                id = id,
                name = svc.name.ifBlank { id.replaceFirstChar { it.uppercase() } },
                countryCode = cc,
                themeColorHex = svc.themeColorCode?.takeIf { it.isNotBlank() },
            )
        }
    }

    // 2. Remaining brands across all supported countries, ordered by global presence & flagship priority.
    val countryCount = HashMap<String, Int>()
    val firstDtoById = HashMap<String, SaServiceDto>()
    val preferredCountryById = HashMap<String, String>()
    val regionPreference = listOf("us", "gb", "ca", "au", "jp", "kr", "in", "de", "fr")

    for (pref in regionPreference) {
        rawMap[pref]?.services.orEmpty().forEach { svc ->
            val id = svc.id.trim().lowercase(Locale.US)
            if (id.isNotEmpty() && id !in preferredCountryById) {
                preferredCountryById[id] = pref
                firstDtoById[id] = svc
            }
        }
    }
    rawMap.forEach { (countryKey, countryDto) ->
        countryDto.services.forEach { svc ->
            val id = svc.id.trim().lowercase(Locale.US)
            if (id.isNotEmpty()) {
                countryCount[id] = (countryCount[id] ?: 0) + 1
                firstDtoById.putIfAbsent(id, svc)
                preferredCountryById.putIfAbsent(id, countryKey)
            }
        }
    }

    val flagshipOrder = SA_DEFAULT_BRANDS.mapIndexed { idx, b -> b.id to idx }.toMap()
    val remaining = firstDtoById.keys
        .filterNot { it in seen }
        .sortedWith(
            compareBy<String>(
                { flagshipOrder[it] ?: Int.MAX_VALUE },
                { -(countryCount[it] ?: 0) },
                { it },
            ),
        )

    for (id in remaining) {
        val svc = firstDtoById[id] ?: continue
        seen[id] = SaBrandOption(
            id = id,
            name = svc.name.ifBlank { id.replaceFirstChar { it.uppercase() } },
            countryCode = preferredCountryById[id] ?: "us",
            themeColorHex = svc.themeColorCode?.takeIf { it.isNotBlank() },
        )
    }

    return SaCountriesCatalog(
        countries = countries,
        brands = seen.values.toList(),
    )
}

/** Extra high-traffic Movie of the Night countries used when filling the Top 20 directory. */
private val SA_EXTRA_TOP_COUNTRIES: List<String> = listOf(
    "HK", "MY", "NL", "PL", "AR", "NO", "DK", "FI", "NZ", "ZA", "AE", "VN", "CL", "CO", "PT", "BE",
)

internal fun buildSupportedTop20Countries(
    supportedUpperCodes: Set<String>,
    currentCountryCode: String,
): List<TmdbCountryOption> {
    val currentClean = currentCountryCode.trim().uppercase(Locale.US)
    val candidates = buildList {
        if (currentClean.length == 2 && currentClean in supportedUpperCodes) {
            add(currentClean)
        }
        TMDB_TRENDING_COUNTRIES.forEach { opt ->
            if (opt.code in supportedUpperCodes && opt.code !in this) add(opt.code)
        }
        SA_EXTRA_TOP_COUNTRIES.forEach { code ->
            if (code in supportedUpperCodes && code !in this) add(code)
        }
        supportedUpperCodes.sorted().forEach { code ->
            if (code !in this) add(code)
        }
    }
    return candidates.take(20).map { tmdbCountryOption(it) }
}

internal fun tmdbProviderToStreamingAvailabilityService(tmdbProviderId: String): String? =
    when (tmdbProviderId.trim()) {
        "8" -> "netflix"
        "337" -> "disney"
        "9" -> "prime"
        "350" -> "apple"
        "15" -> "hulu"
        "1899" -> "hbo"
        "2303" -> "paramount"
        "386" -> "peacock"
        "283" -> "crunchyroll"
        "43" -> "starz"
        "73" -> "tubi"
        "300" -> "pluto"
        "207" -> "roku"
        else -> null
    }

internal fun tmdbGenreToStreamingAvailabilityId(genreName: String): String? =
    when (genreName.trim().lowercase()) {
        "comedy" -> "comedy"
        "action", "action & adventure" -> "action"
        "drama" -> "drama"
        "horror" -> "horror"
        "romance" -> "romance"
        "adventure" -> "adventure"
        "science fiction", "sci-fi & fantasy" -> "scifi"
        "thriller" -> "thriller"
        "animation" -> "animation"
        "crime" -> "crime"
        "fantasy" -> "fantasy"
        "mystery" -> "mystery"
        "documentary" -> "documentary"
        "family", "kids" -> "family"
        "history" -> "history"
        "music" -> "music"
        "war", "war & politics" -> "war"
        "western" -> "western"
        "reality" -> "reality"
        "news" -> "news"
        "talk" -> "talk"
        else -> null
    }

internal fun parseStreamingAvailabilityTopShows(
    body: String,
    json: Json = Json { ignoreUnknownKeys = true },
): List<TmdbCatalogueItem> {
    val list = runCatching { json.decodeFromString<List<SaShowDto>>(body) }.getOrNull()
        ?: return emptyList()
    return list.mapNotNull { it.toCatalogueItem() }.distinctBy { it.tmdbId to it.type }
}

internal fun parseStreamingAvailabilitySearchPage(
    body: String,
    json: Json = Json { ignoreUnknownKeys = true },
): SaPagedShows {
    val resp = runCatching { json.decodeFromString<SaSearchResponse>(body) }.getOrNull()
        ?: return SaPagedShows(emptyList(), null, false)
    val items = resp.shows.orEmpty().mapNotNull { it.toCatalogueItem() }.distinctBy { it.tmdbId to it.type }
    val cursor = resp.nextCursor?.trim()?.takeIf { it.isNotEmpty() }
    return SaPagedShows(
        items = items,
        nextCursor = cursor,
        hasMore = resp.hasMore && cursor != null,
    )
}

internal fun parseStreamingAvailabilitySearchResponse(
    body: String,
    json: Json = Json { ignoreUnknownKeys = true },
): List<TmdbCatalogueItem> = parseStreamingAvailabilitySearchPage(body, json).items

internal fun parseStreamingAvailabilityChangesResponse(
    body: String,
    json: Json = Json { ignoreUnknownKeys = true },
): List<TmdbCatalogueItem> {
    val resp = runCatching { json.decodeFromString<SaChangesResponse>(body) }.getOrNull()
        ?: return emptyList()
    val showsById = resp.shows.orEmpty()
    val ordered = resp.changes.orEmpty()
        .mapNotNull { change -> showsById[change.showId]?.toCatalogueItem() }
    val fallback = if (ordered.isEmpty()) showsById.values.mapNotNull { it.toCatalogueItem() } else ordered
    return fallback.distinctBy { it.tmdbId to it.type }
}

private val SA_TMDB_ID_REGEX = Regex("""^(movie|tv)/(\d+)$""", RegexOption.IGNORE_CASE)

private fun SaShowDto.toCatalogueItem(): TmdbCatalogueItem? {
    val cleanTitle = title.trim()
    if (cleanTitle.isEmpty()) return null

    val parsedTmdb = parseSaTmdbIdentifier(tmdbId, showType) ?: return null
    val (numericId, tmdbType) = parsedTmdb

    val poster = pickBestImageUrl(
        imageSet?.verticalPoster,
        preferredKeys = listOf("w480", "480", "w600", "600", "w720", "720", "w360", "360", "w240", "240"),
    )
    val backdrop = pickBestImageUrl(
        imageSet?.horizontalBackdrop,
        preferredKeys = listOf("w1080", "1080", "w1440", "1440", "w720", "720", "w480", "480"),
    ) ?: pickBestImageUrl(
        imageSet?.horizontalPoster,
        preferredKeys = listOf("w1080", "1080", "w720", "720", "w480", "480"),
    )

    val year = (releaseYear ?: firstAirYear)?.takeIf { it in 1900..2100 }?.toString()
    val ratingTenScale = (rating.coerceIn(0, 100) / 10.0)
    val mappedGenreIds = genres.orEmpty().mapNotNull { g -> saGenreToTmdbId(g.id.ifBlank { g.name }) }.distinct()

    return TmdbCatalogueItem(
        tmdbId = numericId,
        type = tmdbType,
        title = cleanTitle,
        posterPath = poster,
        backdropPath = backdrop,
        overview = overview.orEmpty().trim(),
        rating = ratingTenScale,
        voteCount = 0,
        year = year,
        genreIds = mappedGenreIds,
    )
}

internal fun parseSaTmdbIdentifier(
    rawTmdbId: String?,
    showType: String,
): Pair<Int, TmdbType>? {
    val clean = rawTmdbId?.trim().orEmpty()
    if (clean.isEmpty()) return null
    SA_TMDB_ID_REGEX.matchEntire(clean)?.let { match ->
        val id = match.groupValues[2].toIntOrNull() ?: return null
        if (id <= 0) return null
        val type = if (match.groupValues[1].equals("movie", ignoreCase = true)) {
            TmdbType.MOVIE
        } else {
            TmdbType.TV
        }
        return id to type
    }
    val numeric = clean.toIntOrNull()?.takeIf { it > 0 } ?: return null
    val type = if (showType.equals("series", ignoreCase = true) || showType.equals("tv", ignoreCase = true)) {
        TmdbType.TV
    } else {
        TmdbType.MOVIE
    }
    return numeric to type
}

private fun pickBestImageUrl(
    variants: Map<String, String>?,
    preferredKeys: List<String>,
): String? {
    if (variants.isNullOrEmpty()) return null
    for (key in preferredKeys) {
        variants[key]?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
    }
    return variants.values.firstOrNull { it.isNotBlank() }?.trim()
}

private fun saGenreToTmdbId(idOrName: String): Int? = when (idOrName.trim().lowercase()) {
    "action" -> 28
    "adventure" -> 12
    "animation" -> 16
    "comedy" -> 35
    "crime" -> 80
    "documentary" -> 99
    "drama" -> 18
    "family" -> 10751
    "fantasy" -> 14
    "history" -> 36
    "horror" -> 27
    "music" -> 10402
    "mystery" -> 9648
    "news" -> 10763
    "reality" -> 10764
    "romance" -> 10749
    "scifi", "science fiction" -> 878
    "talk" -> 10767
    "thriller" -> 53
    "war" -> 10752
    "western" -> 37
    else -> null
}

internal fun filterRecentReleaseItems(
    items: List<TmdbCatalogueItem>,
    minYear: Int,
    maxYear: Int,
): List<TmdbCatalogueItem> = items.filter { item ->
    val y = item.year?.toIntOrNull() ?: return@filter false
    y in minYear..maxYear
}

private fun interleaveLists(lists: List<List<TmdbCatalogueItem>>): List<TmdbCatalogueItem> {
    val nonEmpty = lists.filter { it.isNotEmpty() }
    if (nonEmpty.isEmpty()) return emptyList()
    val max = nonEmpty.maxOf { it.size }
    val out = ArrayList<TmdbCatalogueItem>()
    for (i in 0 until max) {
        for (list in nonEmpty) {
            if (i < list.size) out.add(list[i])
        }
    }
    return out.distinctBy { it.tmdbId to it.type }
}
