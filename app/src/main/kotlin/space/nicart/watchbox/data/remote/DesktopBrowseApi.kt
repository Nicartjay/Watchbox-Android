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
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap

/** Direct URL where users generate a free MDBList API key. */
const val MDBLIST_PREFERENCES_URL: String = "https://mdblist.com/preferences/"

/** One episode slot on the Simkl / Jikan airing schedule, in the device's local timezone. */
data class DesktopScheduleSlot(
    val id: String,
    val title: String,
    val airTimeLocal: String,
    val airMillis: Long,
    val episodeNumber: Int?,
    val kind: String,
    val tmdbId: Int?,
    val isMovie: Boolean,
)

/** One local calendar day on the TV or Anime airing schedule. */
data class DesktopScheduleDay(
    /** `YYYY-MM-DD` in device local timezone. */
    val dateIso: String,
    /** Human-readable chip label (e.g. `Today`, `Tomorrow`, `Sat 27 Dec`). */
    val label: String,
    val slots: List<DesktopScheduleSlot>,
)

/** A schedule slot resolved against TMDB so clicking opens Detail/Player directly. */
data class ResolvedScheduleEntry(
    val slot: DesktopScheduleSlot,
    val item: TmdbCatalogueItem,
)

/** One curated community or personal list returned by MDBList (`remote/mdblist.rs`). */
data class MdbListMeta(
    val id: Long,
    val name: String,
    val user: String,
    val items: Int,
    val likes: Int,
    val mine: Boolean,
)

/**
 * Port of WatchBox Desktop's upstream Browse APIs (`remote/anime.rs`, `remote/jikan.rs`,
 * `remote/schedule.rs`) so Android Explore returns the exact same lineups, charts, and
 * airing calendars as WatchBox Desktop, matched to TMDB for artwork & playback:
 *
 * - **Seasonal Anime**: AniList GraphQL (`graphql.anilist.co`), automatic Jikan fallback.
 * - **Anime Charts (Upcoming / Popular / Top Rated / Movies)**: Jikan v4 (`api.jikan.moe/v4`),
 *   automatic AniList GraphQL fallback when rate-limited or unreachable.
 * - **Anime Schedule**: Simkl public calendar JSON (`data.simkl.in/calendar/anime.json`),
 *   grouped by device local day with Jikan weekday fallback.
 */
class DesktopBrowseApi(
    private val client: HttpClient,
    private val tmdb: TmdbApi,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    private data class CacheEntry<T>(val savedAtMs: Long, val value: T)

    private val browseCache = ConcurrentHashMap<String, CacheEntry<List<TmdbCatalogueItem>>>()
    private val scheduleCache = ConcurrentHashMap<String, CacheEntry<List<DesktopScheduleDay>>>()
    private val mdbListsCache = ConcurrentHashMap<String, CacheEntry<List<MdbListMeta>>>()
    private val mdbListItemsCache = ConcurrentHashMap<String, CacheEntry<List<TmdbCatalogueItem>>>()
    private val jikanGate = Mutex()
    @Volatile
    private var lastJikanMs: Long = 0L
    @Volatile
    private var jikanDownUntilMs: Long = 0L

    // ------------------------------------------------------------ Anime Browse

    /** Matches WatchBox Desktop's `Browse → Anime` tabs verbatim. */
    suspend fun animeBrowse(tab: TmdbAnimeBrowseTab, page: Int = 1): List<TmdbCatalogueItem> {
        val key = "anime:$tab:$page"
        browseCache[key]?.takeIf { System.currentTimeMillis() - it.savedAtMs < BROWSE_TTL_MS }
            ?.let { return it.value }

        val items = when (tab) {
            TmdbAnimeBrowseTab.Schedule -> emptyList()
            is TmdbAnimeBrowseTab.Season -> {
                val season = tab.resolve()
                aniListSeason(season, page)
                    ?: jikanBrowse(tab, page)
                    ?: tmdb.animeBrowse(tab, page)
            }
            TmdbAnimeBrowseTab.Upcoming,
            TmdbAnimeBrowseTab.Popular,
            TmdbAnimeBrowseTab.TopRated,
            TmdbAnimeBrowseTab.TopMovies,
            -> {
                jikanBrowse(tab, page)
                    ?: aniListChart(tab, page)
                    ?: tmdb.animeBrowse(tab, page)
            }
            TmdbAnimeBrowseTab.Newest -> tmdb.animeBrowse(tab, page)
        }
        if (items.isNotEmpty()) {
            browseCache[key] = CacheEntry(System.currentTimeMillis(), items)
        }
        return items
    }

    // ------------------------------------------------------------ Anime Schedule (Simkl + Jikan fallback)

    /** Anime airing calendar from Simkl (`anime.json`), with Jikan weekday fallback. */
    suspend fun animeScheduleDays(): List<DesktopScheduleDay> {
        val cacheKey = "simkl:anime"
        scheduleCache[cacheKey]?.takeIf { System.currentTimeMillis() - it.savedAtMs < SCHEDULE_TTL_MS }
            ?.let { return it.value }

        val simklDays = runCatching {
            val response = withTimeoutOrNull(10_000L) {
                client.get(SIMKL_ANIME_CALENDAR) {
                    header("User-Agent", WATCHBOX_UA)
                }
            } ?: return@runCatching emptyList()
            if (!response.status.isSuccess()) return@runCatching emptyList()
            val entries = json.decodeFromString<List<SimklEntryDto>>(response.bodyAsText())
            groupSimklAnimeEntriesByLocalDay(entries)
        }.getOrDefault(emptyList())

        val days = simklDays.ifEmpty { jikanWeekdayFallbackDays() }
        if (days.isNotEmpty()) {
            scheduleCache[cacheKey] = CacheEntry(System.currentTimeMillis(), days)
        }
        return days
    }

    /** Resolves one day's Simkl/Jikan slots against TMDB (bounded concurrency = 8). */
    suspend fun resolveScheduleDay(slots: List<DesktopScheduleSlot>): List<ResolvedScheduleEntry> = coroutineScope {
        val gate = Semaphore(LOOKUP_CONCURRENCY)
        val resolved = slots.take(40).map { slot ->
            async {
                gate.withPermit {
                    val type = if (slot.isMovie) TmdbType.MOVIE else TmdbType.TV
                    val item = slot.tmdbId?.let { id -> tmdb.catalogueItemById(id, type) }
                        ?: tmdb.searchCatalogueItem(
                            titles = listOf(slot.title),
                            year = null,
                            isMovie = slot.isMovie,
                            preferAnimation = true,
                        )
                    item?.let { ResolvedScheduleEntry(slot = slot, item = it) }
                }
            }
        }.awaitAll().filterNotNull()

        val seen = HashSet<String>()
        resolved.filter { seen.add("${it.item.type.path}:${it.item.tmdbId}:${it.slot.episodeNumber}") }
    }

    private suspend fun jikanWeekdayFallbackDays(): List<DesktopScheduleDay> {
        val todayCal = Calendar.getInstance()
        val isoFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val weekdays = arrayOf("sunday", "monday", "tuesday", "wednesday", "thursday", "friday", "saturday")
        val out = mutableListOf<DesktopScheduleDay>()

        for (offset in 0 until 7) {
            val cal = (todayCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, offset) }
            val dayName = weekdays[(cal.get(Calendar.DAY_OF_WEEK) - 1).coerceIn(0, 6)]
            val resp = fetchJikanList("$JIKAN_BASE/schedules?filter=$dayName&sfw=true&limit=25") ?: continue
            val dateIso = isoFmt.format(cal.time)
            val slots = resp.data.map { dto ->
                val title = dto.titleEnglish?.takeIf { it.isNotBlank() } ?: dto.title
                DesktopScheduleSlot(
                    id = "jikan-${dto.malId}-$dateIso",
                    title = title,
                    airTimeLocal = dto.broadcast?.time?.takeIf { it.isNotBlank() } ?: "TBA",
                    airMillis = cal.timeInMillis,
                    episodeNumber = null,
                    kind = "Anime",
                    tmdbId = null,
                    isMovie = dto.type.equals("Movie", ignoreCase = true),
                )
            }
            if (slots.isNotEmpty()) {
                out += DesktopScheduleDay(
                    dateIso = dateIso,
                    label = formatDayChipLabel(dateIso, offset),
                    slots = slots,
                )
            }
        }
        return out
    }

    // ------------------------------------------------------------ MDBList Lists (remote/mdblist.rs)

    /** Loads the user's own MDBList lists (first) followed by MDBList's top community lists. */
    suspend fun mdbLists(apiKey: String): Result<List<MdbListMeta>> = runCatching {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            error("Add your free MDBList API key to browse curated & personal lists.")
        }
        mdbListsCache[cleanKey]?.takeIf { System.currentTimeMillis() - it.savedAtMs < BROWSE_TTL_MS }
            ?.let { return@runCatching it.value }

        coroutineScope {
            val userJob = async {
                withTimeoutOrNull(12_000L) {
                    runCatching {
                        val resp = client.get("$MDBLIST_BASE/lists/user?apikey=$cleanKey") {
                            header("User-Agent", WATCHBOX_UA)
                        }
                        if (!resp.status.isSuccess()) return@runCatching emptyList()
                        json.decodeFromString<List<MdbListMetaDto>>(resp.bodyAsText())
                    }.getOrDefault(emptyList())
                }.orEmpty()
            }
            val topJob = async {
                withTimeoutOrNull(12_000L) {
                    val resp = client.get("$MDBLIST_BASE/lists/top?apikey=$cleanKey") {
                        header("User-Agent", WATCHBOX_UA)
                    }
                    if (!resp.status.isSuccess()) {
                        error("MDBList returned HTTP ${resp.status.value}")
                    }
                    json.decodeFromString<List<MdbListMetaDto>>(resp.bodyAsText())
                }
            }

            val out = ArrayList<MdbListMeta>()
            val seenIds = HashSet<Long>()
            userJob.await().take(12).forEach { dto ->
                if (dto.name.isNotBlank() && seenIds.add(dto.id)) {
                    out.add(
                        MdbListMeta(
                            id = dto.id,
                            name = dto.name.trim(),
                            user = dto.userName.ifBlank { "You" },
                            items = dto.items,
                            likes = dto.likes,
                            mine = true,
                        ),
                    )
                }
            }

            val topList = runCatching { topJob.await() }.getOrElse { err ->
                if (out.isNotEmpty()) emptyList() else throw err
            }.orEmpty()

            topList.take(24).forEach { dto ->
                if (dto.name.isNotBlank() && seenIds.add(dto.id)) {
                    out.add(
                        MdbListMeta(
                            id = dto.id,
                            name = dto.name.trim(),
                            user = dto.userName,
                            items = dto.items,
                            likes = dto.likes,
                            mine = false,
                        ),
                    )
                }
            }

            if (out.isNotEmpty()) {
                mdbListsCache[cleanKey] = CacheEntry(System.currentTimeMillis(), out)
            }
            out
        }
    }

    /** Fetches TMDB-resolved cards for one MDBList list ID (up to [limit] items). */
    suspend fun mdbListItems(
        listId: Long,
        apiKey: String,
        limit: Int = 14,
    ): Result<List<TmdbCatalogueItem>> = runCatching {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) error("MDBList API key required.")
        val clamped = limit.coerceIn(1, 60)
        val cacheKey = "$listId:$clamped"
        mdbListItemsCache[cacheKey]?.takeIf { System.currentTimeMillis() - it.savedAtMs < BROWSE_TTL_MS }
            ?.let { return@runCatching it.value }

        val resp = withTimeoutOrNull(12_000L) {
            client.get("$MDBLIST_BASE/lists/$listId/items?apikey=$cleanKey&limit=$clamped") {
                header("User-Agent", WATCHBOX_UA)
            }
        } ?: error("MDBList timed out.")
        if (!resp.status.isSuccess()) {
            error("MDBList returned HTTP ${resp.status.value}")
        }

        val rawItems = parseMdbListItemsResponse(resp.bodyAsText(), json).take(clamped)
        val resolved = coroutineScope {
            val gate = Semaphore(LOOKUP_CONCURRENCY)
            rawItems.map { item ->
                async {
                    gate.withPermit {
                        val tmdbId = item.ids?.tmdb ?: item.id ?: return@withPermit null
                        if (tmdbId <= 0) return@withPermit null
                        val type = if (item.mediatype.equals("movie", ignoreCase = true)) {
                            TmdbType.MOVIE
                        } else {
                            TmdbType.TV
                        }
                        tmdb.catalogueItemById(tmdbId.toInt(), type)
                            ?: item.title.trim().takeIf { it.isNotBlank() }?.let { title ->
                                TmdbCatalogueItem(
                                    tmdbId = tmdbId.toInt(),
                                    type = type,
                                    title = title,
                                    posterPath = null,
                                    backdropPath = null,
                                    overview = "",
                                    rating = 0.0,
                                    voteCount = 0,
                                    year = item.releaseYear?.toString(),
                                    genreIds = emptyList(),
                                )
                            }
                    }
                }
            }.awaitAll().filterNotNull().distinctBy { it.type to it.tmdbId }
        }

        if (resolved.isNotEmpty()) {
            mdbListItemsCache[cacheKey] = CacheEntry(System.currentTimeMillis(), resolved)
        }
        resolved
    }

    // ------------------------------------------------------------ AniList GraphQL

    private suspend fun aniListSeason(season: TmdbAnimeSeason, page: Int): List<TmdbCatalogueItem>? {
        val vars = buildJsonObject {
            put("season", season.name.uppercase(Locale.US))
            put("year", season.year)
            put("page", page)
            put("perPage", 30)
        }
        val media = queryAniList(ANILIST_SEASON_QUERY, vars) ?: return null
        return resolveAniListToTmdb(media)
    }

    private suspend fun aniListChart(tab: TmdbAnimeBrowseTab, page: Int): List<TmdbCatalogueItem>? {
        val vars = buildJsonObject {
            put("page", page)
            put("perPage", 25)
            when (tab) {
                TmdbAnimeBrowseTab.Upcoming -> {
                    put("status", "NOT_YET_RELEASED")
                    put("sort", "POPULARITY_DESC")
                }
                TmdbAnimeBrowseTab.Popular -> {
                    put("sort", "POPULARITY_DESC")
                }
                TmdbAnimeBrowseTab.TopRated -> {
                    put("sort", "SCORE_DESC")
                }
                TmdbAnimeBrowseTab.TopMovies -> {
                    put("format", "MOVIE")
                    put("sort", "SCORE_DESC")
                }
                is TmdbAnimeBrowseTab.Season -> {
                    val s = tab.resolve()
                    put("season", s.name.uppercase(Locale.US))
                    put("seasonYear", s.year)
                    put("sort", "POPULARITY_DESC")
                }
                else -> return null
            }
        }
        val media = queryAniList(ANILIST_BROWSE_QUERY, vars) ?: return null
        return resolveAniListToTmdb(media)
    }

    private suspend fun queryAniList(query: String, variables: JsonObject): List<AniListMediaDto>? {
        val payload = buildJsonObject {
            put("query", query)
            put("variables", variables)
        }.toString()
        val response = withTimeoutOrNull(10_000L) {
            runCatching {
                client.post(ANILIST_URL) {
                    contentType(ContentType.Application.Json)
                    header("Accept", "application/json")
                    header("User-Agent", WATCHBOX_UA)
                    setBody(payload)
                }
            }.getOrNull()
        } ?: return null
        if (!response.status.isSuccess()) return null
        val parsed = runCatching {
            json.decodeFromString<AniListResponseDto>(response.bodyAsText())
        }.getOrNull() ?: return null
        return parsed.data?.page?.media
    }

    private suspend fun resolveAniListToTmdb(media: List<AniListMediaDto>): List<TmdbCatalogueItem> = coroutineScope {
        val gate = Semaphore(LOOKUP_CONCURRENCY)
        val resolved = media.map { m ->
            async {
                gate.withPermit {
                    val titles = listOfNotNull(m.title.english, m.title.romaji, m.title.native)
                    val isMovie = m.format.equals("MOVIE", ignoreCase = true)
                    val matched = tmdb.searchCatalogueItem(
                        titles = titles,
                        year = m.startDate?.year,
                        isMovie = isMovie,
                        preferAnimation = true,
                    ) ?: return@withPermit null
                    // Keep AniList's score if TMDB hasn't scored an upcoming/brand-new show yet.
                    val score = if (matched.rating > 0.0) matched.rating else ((m.averageScore ?: 0) / 10.0)
                    matched.copy(rating = score)
                }
            }
        }.awaitAll().filterNotNull()

        resolved.distinctBy { it.type to it.tmdbId }
    }

    // ------------------------------------------------------------ Jikan v4 (MyAnimeList)

    private suspend fun jikanBrowse(tab: TmdbAnimeBrowseTab, page: Int): List<TmdbCatalogueItem>? {
        val url = when (tab) {
            TmdbAnimeBrowseTab.Upcoming -> "$JIKAN_BASE/seasons/upcoming?sfw=true&limit=25&page=$page"
            TmdbAnimeBrowseTab.Popular -> "$JIKAN_BASE/top/anime?filter=bypopularity&sfw=true&limit=25&page=$page"
            TmdbAnimeBrowseTab.TopRated -> "$JIKAN_BASE/top/anime?sfw=true&limit=25&page=$page"
            TmdbAnimeBrowseTab.TopMovies -> "$JIKAN_BASE/top/anime?type=movie&sfw=true&limit=25&page=$page"
            is TmdbAnimeBrowseTab.Season -> {
                val s = tab.resolve()
                "$JIKAN_BASE/seasons/${s.year}/${s.name.lowercase(Locale.US)}?sfw=true&limit=25&page=$page"
            }
            else -> return null
        }

        val resp = fetchJikanList(url) ?: return null
        if (resp.data.isEmpty()) return emptyList()

        return coroutineScope {
            val gate = Semaphore(LOOKUP_CONCURRENCY)
            resp.data.map { dto ->
                async {
                    gate.withPermit {
                        val titles = listOfNotNull(dto.titleEnglish, dto.title, dto.titleJapanese)
                        val isMovie = dto.type.equals("Movie", ignoreCase = true)
                        val matched = tmdb.searchCatalogueItem(
                            titles = titles,
                            year = dto.year,
                            isMovie = isMovie,
                            preferAnimation = true,
                        ) ?: return@withPermit null
                        val score = if (matched.rating > 0.0) matched.rating else (dto.score ?: 0.0)
                        matched.copy(rating = score)
                    }
                }
            }.awaitAll().filterNotNull().distinctBy { it.type to it.tmdbId }
        }
    }

    private suspend fun fetchJikanList(url: String): JikanListResponseDto? {
        val now = System.currentTimeMillis()
        if (now < jikanDownUntilMs) return null

        // Pacing gate matching Desktop's 360ms gap for Jikan's 3 req/s rate limit.
        jikanGate.withLock {
            val waitMs = JIKAN_MIN_GAP_MS - (System.currentTimeMillis() - lastJikanMs)
            if (waitMs > 0) delay(waitMs)
            lastJikanMs = System.currentTimeMillis()
        }

        val response = withTimeoutOrNull(8_000L) {
            runCatching {
                client.get(url) {
                    header("User-Agent", WATCHBOX_UA)
                    header("Accept", "application/json")
                }
            }.getOrNull()
        }
        if (response == null) {
            jikanDownUntilMs = System.currentTimeMillis() + JIKAN_DOWN_COOLDOWN_MS
            return null
        }
        if (response.status.value == 429) {
            delay(1_100L)
            val retry = withTimeoutOrNull(8_000L) {
                runCatching {
                    client.get(url) {
                        header("User-Agent", WATCHBOX_UA)
                        header("Accept", "application/json")
                    }
                }.getOrNull()
            } ?: return null
            if (!retry.status.isSuccess()) return null
            return runCatching { json.decodeFromString<JikanListResponseDto>(retry.bodyAsText()) }.getOrNull()
        }
        if (!response.status.isSuccess()) return null
        return runCatching { json.decodeFromString<JikanListResponseDto>(response.bodyAsText()) }.getOrNull()
    }

    companion object {
        private const val ANILIST_URL = "https://graphql.anilist.co"
        private const val JIKAN_BASE = "https://api.jikan.moe/v4"
        private const val SIMKL_ANIME_CALENDAR = "https://data.simkl.in/calendar/anime.json"
        private const val MDBLIST_BASE = "https://api.mdblist.com"
        private const val WATCHBOX_UA = "WatchBox/Android"
        private const val LOOKUP_CONCURRENCY = 8
        private const val JIKAN_MIN_GAP_MS = 360L
        private const val JIKAN_DOWN_COOLDOWN_MS = 5 * 60_000L
        private const val BROWSE_TTL_MS = 30 * 60_000L
        private const val SCHEDULE_TTL_MS = 30 * 60_000L

        private const val ANILIST_SEASON_QUERY = """
            query (${'$'}season: MediaSeason, ${'$'}year: Int, ${'$'}page: Int, ${'$'}perPage: Int) {
              Page(page: ${'$'}page, perPage: ${'$'}perPage) {
                pageInfo { hasNextPage }
                media(season: ${'$'}season, seasonYear: ${'$'}year, type: ANIME, sort: POPULARITY_DESC, isAdult: false, format_not: MUSIC) {
                  id format averageScore
                  title { romaji english native }
                  startDate { year }
                }
              }
            }
        """

        private const val ANILIST_BROWSE_QUERY = """
            query (${'$'}page: Int, ${'$'}perPage: Int, ${'$'}sort: [MediaSort], ${'$'}status: MediaStatus, ${'$'}format: MediaFormat, ${'$'}season: MediaSeason, ${'$'}seasonYear: Int) {
              Page(page: ${'$'}page, perPage: ${'$'}perPage) {
                pageInfo { hasNextPage }
                media(type: ANIME, isAdult: false, format_not: MUSIC, sort: ${'$'}sort, status: ${'$'}status, format: ${'$'}format, season: ${'$'}season, seasonYear: ${'$'}seasonYear) {
                  id format averageScore
                  title { romaji english native }
                  startDate { year }
                }
              }
            }
        """
    }
}

/** Parses Simkl anime RFC 3339 timestamps into device local calendar days starting from today. */
internal fun groupSimklAnimeEntriesByLocalDay(
    entries: List<SimklEntryDto>,
    nowMs: Long = System.currentTimeMillis(),
): List<DesktopScheduleDay> {
    val isoFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val timeFmt = SimpleDateFormat("HH:mm", Locale.US)
    val todayCal = Calendar.getInstance().apply {
        timeInMillis = nowMs
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    val todayStartMs = todayCal.timeInMillis
    val todayIso = isoFmt.format(Date(todayStartMs))
    val tomorrowIso = isoFmt.format(Date(todayStartMs + 24 * 3_600_000L))

    val byDay = sortedMapOf<String, MutableList<DesktopScheduleSlot>>()
    entries.forEach { entry ->
        val millis = parseRfc3339Millis(entry.date) ?: return@forEach
        // Keep from today through the next 14 days so the schedule strip opens right on Today.
        if (millis < todayStartMs || millis > todayStartMs + 15L * 24 * 3_600_000L) return@forEach
        val dateIso = isoFmt.format(Date(millis))
        val timeLocal = timeFmt.format(Date(millis))
        val isMovie = entry.animeType.equals("movie", ignoreCase = true)
        val slot = DesktopScheduleSlot(
            id = "simkl-${entry.ids.simklId}-${entry.episode?.episode ?: 0}-$dateIso",
            title = entry.title.trim(),
            airTimeLocal = timeLocal,
            airMillis = millis,
            episodeNumber = entry.episode?.episode,
            kind = "Anime",
            tmdbId = extractNumericId(entry.ids.tmdb),
            isMovie = isMovie,
        )
        byDay.getOrPut(dateIso) { mutableListOf() }.add(slot)
    }

    return byDay.entries.map { (dateIso, slots) ->
        val label = when (dateIso) {
            todayIso -> "Today"
            tomorrowIso -> "Tomorrow"
            else -> formatIsoDayShort(dateIso)
        }
        DesktopScheduleDay(
            dateIso = dateIso,
            label = label,
            slots = slots.sortedBy { it.airMillis },
        )
    }
}

private fun formatDayChipLabel(dateIso: String, offsetFromToday: Int): String = when (offsetFromToday) {
    0 -> "Today"
    1 -> "Tomorrow"
    else -> formatIsoDayShort(dateIso)
}

private fun formatIsoDayShort(dateIso: String): String {
    val parsed = runCatching {
        SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(dateIso)
    }.getOrNull() ?: return dateIso
    return SimpleDateFormat("EEE d MMM", Locale.US).format(parsed)
}

internal fun parseRfc3339Millis(raw: String): Long? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    val patterns = listOf(
        "yyyy-MM-dd'T'HH:mm:ssXXX",
        "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
        "yyyy-MM-dd'T'HH:mm:ss'Z'",
        "yyyy-MM-dd'T'HH:mm:ssZ",
    )
    for (p in patterns) {
        val sdf = SimpleDateFormat(p, Locale.US).apply {
            if (p.endsWith("'Z'")) timeZone = TimeZone.getTimeZone("UTC")
        }
        runCatching { sdf.parse(trimmed)?.time }.getOrNull()?.let { return it }
    }
    return null
}

internal fun extractNumericId(el: JsonElement?): Int? {
    val prim = el as? JsonPrimitive ?: return null
    return prim.intOrNull ?: prim.content.trim().toIntOrNull()
}

// ------------------------------------------------------------ Wire DTOs

@Serializable
private data class AniListResponseDto(
    val data: AniListDataDto? = null,
)

@Serializable
private data class AniListDataDto(
    @SerialName("Page") val page: AniListPageDto? = null,
)

@Serializable
private data class AniListPageDto(
    val media: List<AniListMediaDto> = emptyList(),
)

@Serializable
private data class AniListMediaDto(
    val id: Long = 0,
    val format: String? = null,
    val averageScore: Int? = null,
    val title: AniListTitleDto = AniListTitleDto(),
    val startDate: AniListStartDateDto? = null,
)

@Serializable
private data class AniListTitleDto(
    val romaji: String? = null,
    val english: String? = null,
    val native: String? = null,
)

@Serializable
private data class AniListStartDateDto(
    val year: Int? = null,
)

@Serializable
private data class JikanListResponseDto(
    val data: List<JikanAnimeDto> = emptyList(),
)

@Serializable
private data class JikanAnimeDto(
    @SerialName("mal_id") val malId: Long = 0,
    val title: String = "",
    @SerialName("title_english") val titleEnglish: String? = null,
    @SerialName("title_japanese") val titleJapanese: String? = null,
    val type: String? = null,
    val score: Double? = null,
    val year: Int? = null,
    val broadcast: JikanBroadcastDto? = null,
)

@Serializable
private data class JikanBroadcastDto(
    val time: String? = null,
)

@Serializable
internal data class SimklEntryDto(
    val title: String = "",
    val date: String = "",
    val ids: SimklIdsDto = SimklIdsDto(),
    val episode: SimklEpisodeDto? = null,
    @SerialName("anime_type") val animeType: String? = null,
)

@Serializable
internal data class SimklIdsDto(
    @SerialName("simkl_id") val simklId: Long = 0,
    val tmdb: JsonElement? = null,
)

@Serializable
internal data class SimklEpisodeDto(
    val episode: Int? = null,
)

@Serializable
private data class MdbListMetaDto(
    val id: Long = 0L,
    val name: String = "",
    @SerialName("user_name") val userName: String = "",
    val items: Int = 0,
    val likes: Int = 0,
)

@Serializable
internal data class MdbListIdsDto(
    val tmdb: Long? = null,
)

@Serializable
internal data class MdbListItemDto(
    val id: Long? = null,
    val ids: MdbListIdsDto? = null,
    val mediatype: String = "",
    val title: String = "",
    @SerialName("release_year") val releaseYear: Int? = null,
    val rank: Long? = null,
)

/** Parses both MDBList response shapes: split `{ movies, shows }` sorted by rank AND flat `[...]`. */
internal fun parseMdbListItemsResponse(body: String, json: Json = Json { ignoreUnknownKeys = true; isLenient = true }): List<MdbListItemDto> {
    val root = runCatching { json.parseToJsonElement(body) }.getOrNull() ?: return emptyList()
    return when (root) {
        is JsonArray -> runCatching { json.decodeFromJsonElement<List<MdbListItemDto>>(root) }.getOrDefault(emptyList())
        is JsonObject -> {
            val movies = root["movies"]?.let {
                runCatching { json.decodeFromJsonElement<List<MdbListItemDto>>(it) }.getOrDefault(emptyList())
            }.orEmpty().map { if (it.mediatype.isBlank()) it.copy(mediatype = "movie") else it }
            val shows = root["shows"]?.let {
                runCatching { json.decodeFromJsonElement<List<MdbListItemDto>>(it) }.getOrDefault(emptyList())
            }.orEmpty().map { if (it.mediatype.isBlank()) it.copy(mediatype = "show") else it }
            (movies + shows).sortedBy { it.rank ?: Long.MAX_VALUE }
        }
        else -> emptyList()
    }
}
