package space.nicart.watchbox.data.remote

/**
 * TMDB Browse modes and full TMDB `/discover/{movie|tv}` filter definitions mirroring
 * WatchBox Desktop (`screens/browse.rs` + `crates/rentaro/src/filters.rs`) and covering
 * the complete TMDB v3 Discover parameter surface.
 */

enum class TmdbBrowseMode {
    POPULAR,
    LATEST,
    ANIME,
    LISTS,
    DISCOVER,
}

sealed interface TmdbAnimeBrowseTab {
    /** Simkl + Jikan weekday airing schedule (by day). */
    data object Schedule : TmdbAnimeBrowseTab

    /** Current season (`back = 0`) or one of the 4 seasons before it (`back = 1..4`). */
    data class Season(val back: Int) : TmdbAnimeBrowseTab {
        fun resolve(current: TmdbAnimeSeason = TmdbAnimeSeason.current()): TmdbAnimeSeason {
            var s = current
            repeat(back.coerceAtLeast(0)) { s = s.previous() }
            return s
        }
    }

    data object Upcoming : TmdbAnimeBrowseTab
    data object Popular : TmdbAnimeBrowseTab
    data object TopRated : TmdbAnimeBrowseTab
    data object TopMovies : TmdbAnimeBrowseTab
    data object Newest : TmdbAnimeBrowseTab

    companion object {
        const val SEASON_COUNT = 5

        fun all(): List<TmdbAnimeBrowseTab> = buildList {
            add(Schedule)
            for (back in 0 until SEASON_COUNT) add(Season(back))
            add(Upcoming)
            add(Popular)
            add(TopRated)
            add(TopMovies)
            add(Newest)
        }
    }
}

data class TmdbBrowseList(
    val key: String,
    val label: String,
    /** TMDB v3 endpoint path; null for Discover (custom filters) and Recently Released. */
    val path: String?,
    val defaultType: TmdbType? = null,
)

const val TMDB_LIST_KEY_DISCOVER = "discover"
const val TMDB_LIST_KEY_RECENT = "recently_released"

val TMDB_BROWSE_LISTS: List<TmdbBrowseList> = listOf(
    TmdbBrowseList(TMDB_LIST_KEY_DISCOVER, "Discover (use filters)", null),
    TmdbBrowseList(TMDB_LIST_KEY_RECENT, "Recently Released", null),
    TmdbBrowseList("trending_all_day", "Trending Today", "trending/all/day"),
    TmdbBrowseList("trending_all_week", "Trending This Week", "trending/all/week"),
    TmdbBrowseList("trending_movie_day", "Trending Movies Today", "trending/movie/day", TmdbType.MOVIE),
    TmdbBrowseList("trending_movie_week", "Trending Movies This Week", "trending/movie/week", TmdbType.MOVIE),
    TmdbBrowseList("trending_tv_day", "Trending TV Today", "trending/tv/day", TmdbType.TV),
    TmdbBrowseList("trending_tv_week", "Trending TV This Week", "trending/tv/week", TmdbType.TV),
    TmdbBrowseList("movie_popular", "Popular Movies", "movie/popular", TmdbType.MOVIE),
    TmdbBrowseList("movie_top_rated", "Top Rated Movies", "movie/top_rated", TmdbType.MOVIE),
    TmdbBrowseList("movie_now_playing", "Now Playing in Theaters", "movie/now_playing", TmdbType.MOVIE),
    TmdbBrowseList("movie_upcoming", "Upcoming Movies", "movie/upcoming", TmdbType.MOVIE),
    TmdbBrowseList("tv_popular", "Popular TV Shows", "tv/popular", TmdbType.TV),
    TmdbBrowseList("tv_top_rated", "Top Rated TV Shows", "tv/top_rated", TmdbType.TV),
    TmdbBrowseList("tv_airing_today", "TV Airing Today", "tv/airing_today", TmdbType.TV),
    TmdbBrowseList("tv_on_the_air", "TV On The Air", "tv/on_the_air", TmdbType.TV),
)

val TMDB_FILTER_TYPES: List<String> = listOf(
    "All (Movies + TV)",
    "Movies only",
    "TV Shows only",
    "Animes only",
)
const val TMDB_FILTER_TYPE_ALL = 0
const val TMDB_FILTER_TYPE_MOVIES = 1
const val TMDB_FILTER_TYPE_TV = 2
const val TMDB_FILTER_TYPE_ANIMES = 3

val TMDB_SORT_OPTIONS: List<Pair<String, String>> = listOf(
    "Most popular" to "popularity.desc",
    "Least popular" to "popularity.asc",
    "Highest rated" to "vote_average.desc",
    "Lowest rated" to "vote_average.asc",
    "Most voted" to "vote_count.desc",
    "Least voted" to "vote_count.asc",
    "Newest" to "release.desc",
    "Oldest" to "release.asc",
    "Highest revenue" to "revenue.desc",
    "Lowest revenue" to "revenue.asc",
    "Title (A-Z)" to "title.asc",
    "Title (Z-A)" to "title.desc",
)

val TMDB_MONETIZATION_TYPES: List<Pair<String, String>> = listOf(
    "Subscription" to "flatrate",
    "Free" to "free",
    "With ads" to "ads",
    "Rent" to "rent",
    "Buy" to "buy",
)

val TMDB_RELEASE_TYPES: List<Pair<String, String>> = listOf(
    "Premiere" to "1",
    "Theatrical (limited)" to "2",
    "Theatrical" to "3",
    "Digital" to "4",
    "Physical" to "5",
    "TV" to "6",
)

val TMDB_FILTER_REGIONS: List<Pair<String, String>> = listOf(
    "United States" to "US",
    "Philippines" to "PH",
    "United Kingdom" to "GB",
    "Canada" to "CA",
    "Australia" to "AU",
    "Japan" to "JP",
    "South Korea" to "KR",
    "India" to "IN",
    "Indonesia" to "ID",
    "Singapore" to "SG",
    "Thailand" to "TH",
    "Germany" to "DE",
    "France" to "FR",
    "Spain" to "ES",
    "Italy" to "IT",
    "Brazil" to "BR",
    "Mexico" to "MX",
)

val TMDB_ORIGIN_COUNTRIES: List<Pair<String, String>> = listOf(
    "Any" to "",
    "United States" to "US",
    "Japan" to "JP",
    "South Korea" to "KR",
    "United Kingdom" to "GB",
    "Philippines" to "PH",
    "China" to "CN",
    "Taiwan" to "TW",
    "Hong Kong" to "HK",
    "India" to "IN",
    "France" to "FR",
    "Germany" to "DE",
    "Spain" to "ES",
    "Italy" to "IT",
    "Canada" to "CA",
    "Australia" to "AU",
    "Thailand" to "TH",
    "Indonesia" to "ID",
    "Brazil" to "BR",
    "Mexico" to "MX",
    "Sweden" to "SE",
    "Denmark" to "DK",
    "Norway" to "NO",
    "Turkey" to "TR",
)

val TMDB_FILTER_LANGUAGES: List<Pair<String, String>> = listOf(
    "Any" to "",
    "English" to "en",
    "Japanese" to "ja",
    "Korean" to "ko",
    "Chinese" to "zh",
    "Filipino" to "tl",
    "Spanish" to "es",
    "French" to "fr",
    "German" to "de",
    "Italian" to "it",
    "Portuguese" to "pt",
    "Hindi" to "hi",
    "Thai" to "th",
    "Indonesian" to "id",
    "Russian" to "ru",
    "Arabic" to "ar",
    "Turkish" to "tr",
    "Vietnamese" to "vi",
    "Swedish" to "sv",
    "Norwegian" to "no",
    "Danish" to "da",
    "Polish" to "pl",
    "Dutch" to "nl",
)

val TMDB_MIN_RATINGS: List<Pair<String, String>> = listOf(
    "Any" to "",
    "5+" to "5",
    "6+" to "6",
    "7+" to "7",
    "8+" to "8",
    "9+" to "9",
)

val TMDB_MAX_RATINGS: List<Pair<String, String>> = listOf(
    "Any" to "",
    "Up to 9" to "9",
    "Up to 8" to "8",
    "Up to 7" to "7",
    "Up to 6" to "6",
    "Up to 5" to "5",
)

val TMDB_MIN_VOTES: List<Pair<String, String>> = listOf(
    "Any" to "",
    "10+" to "10",
    "50+" to "50",
    "100+" to "100",
    "500+" to "500",
    "1,000+" to "1000",
    "5,000+" to "5000",
)

data class TmdbRuntimeOption(val label: String, val min: String?, val max: String?)

val TMDB_RUNTIMES: List<TmdbRuntimeOption> = listOf(
    TmdbRuntimeOption("Any", null, null),
    TmdbRuntimeOption("Under 60 min", null, "60"),
    TmdbRuntimeOption("Under 90 min", null, "90"),
    TmdbRuntimeOption("90-120 min", "90", "120"),
    TmdbRuntimeOption("120-150 min", "120", "150"),
    TmdbRuntimeOption("Over 150 min", "150", null),
)

val TMDB_CERTIFICATIONS: List<String> = listOf("Any", "G", "PG", "PG-13", "R", "NC-17")

val TMDB_SERIES_STATUS: List<String> = listOf(
    "Any",
    "Returning",
    "Planned",
    "In production",
    "Ended",
    "Cancelled",
    "Pilot",
)

val TMDB_SERIES_TYPES: List<String> = listOf(
    "Any",
    "Documentary",
    "News",
    "Miniseries",
    "Reality",
    "Scripted",
    "Talk Show",
    "Video",
)

val TMDB_ALL_GENRES: List<String> = listOf(
    "Action",
    "Action & Adventure",
    "Adventure",
    "Animation",
    "Comedy",
    "Crime",
    "Documentary",
    "Drama",
    "Family",
    "Fantasy",
    "History",
    "Horror",
    "Kids",
    "Music",
    "Mystery",
    "News",
    "Reality",
    "Romance",
    "Sci-Fi & Fantasy",
    "Science Fiction",
    "Soap",
    "TV Movie",
    "Talk",
    "Thriller",
    "War",
    "War & Politics",
    "Western",
)

private val TMDB_MOVIE_GENRE_IDS: Map<String, String> = mapOf(
    "Action" to "28",
    "Adventure" to "12",
    "Animation" to "16",
    "Comedy" to "35",
    "Crime" to "80",
    "Documentary" to "99",
    "Drama" to "18",
    "Family" to "10751",
    "Fantasy" to "14",
    "History" to "36",
    "Horror" to "27",
    "Music" to "10402",
    "Mystery" to "9648",
    "Romance" to "10749",
    "Science Fiction" to "878",
    "TV Movie" to "10770",
    "Thriller" to "53",
    "War" to "10752",
    "Western" to "37",
)

private val TMDB_TV_GENRE_IDS: Map<String, String> = mapOf(
    "Action & Adventure" to "10759",
    "Animation" to "16",
    "Comedy" to "35",
    "Crime" to "80",
    "Documentary" to "99",
    "Drama" to "18",
    "Family" to "10751",
    "Kids" to "10762",
    "Mystery" to "9648",
    "News" to "10763",
    "Reality" to "10764",
    "Sci-Fi & Fantasy" to "10765",
    "Soap" to "10766",
    "Talk" to "10767",
    "War & Politics" to "10768",
    "Western" to "37",
)

internal const val MIN_VOTES_FOR_RATING_SORT = "200"
internal const val MIN_VOTES_FOR_RECENT_SORT = "50"

internal fun tmdbSortValue(index: Int, isMovie: Boolean): String {
    val raw = TMDB_SORT_OPTIONS.getOrNull(index)?.second ?: "popularity.desc"
    return when {
        raw == "release.desc" && isMovie -> "primary_release_date.desc"
        raw == "release.desc" -> "first_air_date.desc"
        raw == "release.asc" && isMovie -> "primary_release_date.asc"
        raw == "release.asc" -> "first_air_date.asc"
        (raw == "revenue.desc" || raw == "revenue.asc") && !isMovie -> "popularity.desc"
        raw == "title.asc" && !isMovie -> "name.asc"
        raw == "title.desc" && !isMovie -> "name.desc"
        else -> raw
    }
}

/** Complete TMDB Discover filter state covering every TMDB `/discover/movie` & `/discover/tv` parameter. */
data class TmdbDiscoverFilters(
    val listIndex: Int = 0,
    val typeIndex: Int = TMDB_FILTER_TYPE_ALL,
    val sortIndex: Int = 0,
    val languageIndex: Int = 0,
    val originCountryIndex: Int = 0,
    val year: String = "",
    /** Optional `YYYY-MM-DD` or `YYYY` lower date bound (`primary_release_date.gte` / `first_air_date.gte`). */
    val dateFrom: String = "",
    /** Optional `YYYY-MM-DD` or `YYYY` upper date bound (`primary_release_date.lte` / `first_air_date.lte`). */
    val dateTo: String = "",
    val minRatingIndex: Int = 0,
    val maxRatingIndex: Int = 0,
    val minVotesIndex: Int = 0,
    val genres: Set<String> = emptySet(),
    /** When true, joins `with_genres` with `|` (match any) instead of `,` (match all). */
    val matchAnyGenre: Boolean = false,
    val excludeGenres: Set<String> = emptySet(),
    val regionIndex: Int = 0,
    val providerIds: Set<String> = emptySet(),
    val monetizationTypes: Set<String> = emptySet(),
    val runtimeIndex: Int = 0,
    val certificationIndex: Int = 0,
    val releaseTypes: Set<String> = emptySet(),
    val seriesStatusIndex: Int = 0,
    val seriesTypeIndex: Int = 0,
    val networkIds: Set<String> = emptySet(),
    val screenedTheatrically: Boolean = false,
    /** Free-text names resolved to TMDB IDs via `/search/keyword`, `/search/person`, `/search/company`. */
    val keywordQuery: String = "",
    val personQuery: String = "",
    val companyQuery: String = "",
) {
    /** Number of active filters differing from defaults. */
    fun activeCount(): Int {
        val d = TmdbDiscoverFilters()
        val scalarCount = listOf(
            listIndex != d.listIndex,
            typeIndex != d.typeIndex,
            sortIndex != d.sortIndex,
            languageIndex != d.languageIndex,
            originCountryIndex != d.originCountryIndex,
            year.trim().isNotEmpty(),
            dateFrom.trim().isNotEmpty(),
            dateTo.trim().isNotEmpty(),
            minRatingIndex != d.minRatingIndex,
            maxRatingIndex != d.maxRatingIndex,
            minVotesIndex != d.minVotesIndex,
            matchAnyGenre != d.matchAnyGenre,
            regionIndex != d.regionIndex,
            runtimeIndex != d.runtimeIndex,
            certificationIndex != d.certificationIndex,
            seriesStatusIndex != d.seriesStatusIndex,
            seriesTypeIndex != d.seriesTypeIndex,
            screenedTheatrically != d.screenedTheatrically,
            keywordQuery.trim().isNotEmpty(),
            personQuery.trim().isNotEmpty(),
            companyQuery.trim().isNotEmpty(),
        ).count { it }
        return scalarCount + genres.size + excludeGenres.size + providerIds.size +
            monetizationTypes.size + releaseTypes.size + networkIds.size
    }

    /** Builds TMDB `/discover/{movie|tv}` query params cleanly respecting media-type rules. */
    fun buildDiscoverParams(
        isMovie: Boolean,
        today: String,
        page: Int,
        resolvedKeywordId: Int? = null,
        resolvedPersonId: Int? = null,
        resolvedCompanyId: Int? = null,
    ): Map<String, String> = linkedMapOf<String, String>().apply {
        val animesOnly = typeIndex == TMDB_FILTER_TYPE_ANIMES
        put("page", page.coerceAtLeast(1).toString())
        put("sort_by", tmdbSortValue(sortIndex, isMovie))

        val genreLookup = if (isMovie) TMDB_MOVIE_GENRE_IDS else TMDB_TV_GENRE_IDS
        val includedIds = buildList {
            if (animesOnly) add("16")
            genres.mapNotNullTo(this) { genreLookup[it] }
        }.distinct()
        if (includedIds.isNotEmpty()) {
            val sep = if (matchAnyGenre && !animesOnly) "|" else ","
            put("with_genres", includedIds.joinToString(sep))
        }

        val excludedIds = excludeGenres.mapNotNull { genreLookup[it] }
            .filterNot { it in includedIds }
            .distinct()
        if (excludedIds.isNotEmpty()) {
            put("without_genres", excludedIds.joinToString(","))
        }

        val lang = TMDB_FILTER_LANGUAGES.getOrNull(languageIndex)?.second.orEmpty()
        if (animesOnly) {
            put("with_original_language", "ja")
        } else if (lang.isNotEmpty()) {
            put("with_original_language", lang)
        }

        val originCountry = TMDB_ORIGIN_COUNTRIES.getOrNull(originCountryIndex)?.second.orEmpty()
        if (originCountry.isNotEmpty()) {
            put("with_origin_country", originCountry)
        }

        val dateField = if (isMovie) "primary_release_date" else "first_air_date"
        val cleanYear = year.trim()
        if (cleanYear.length == 4 && cleanYear.all { it.isDigit() }) {
            put(if (isMovie) "primary_release_year" else "first_air_date_year", cleanYear)
        }
        normalizeDateBound(dateFrom, isStart = true)?.let { put("$dateField.gte", it) }
        val explicitDateTo = normalizeDateBound(dateTo, isStart = false)
        explicitDateTo?.let { put("$dateField.lte", it) }

        val minRating = TMDB_MIN_RATINGS.getOrNull(minRatingIndex)?.second.orEmpty()
        if (minRating.isNotEmpty()) {
            put("vote_average.gte", minRating)
        }
        val maxRating = TMDB_MAX_RATINGS.getOrNull(maxRatingIndex)?.second.orEmpty()
        if (maxRating.isNotEmpty()) {
            put("vote_average.lte", maxRating)
        }

        val explicitMinVotes = TMDB_MIN_VOTES.getOrNull(minVotesIndex)?.second.orEmpty()
        val rawSort = TMDB_SORT_OPTIONS.getOrNull(sortIndex)?.second.orEmpty()
        val effectiveVoteFloor = when {
            explicitMinVotes.isNotEmpty() -> explicitMinVotes
            minRating.isNotEmpty() || rawSort.startsWith("vote_average.") -> MIN_VOTES_FOR_RATING_SORT
            rawSort.startsWith("release.") -> MIN_VOTES_FOR_RECENT_SORT
            else -> ""
        }
        if (effectiveVoteFloor.isNotEmpty()) {
            put("vote_count.gte", effectiveVoteFloor)
        }
        if (rawSort.startsWith("release.") && explicitDateTo == null) {
            put("$dateField.lte", today)
        }

        val orderedProviders = TMDB_WATCH_PROVIDERS.map { it.id }.filter { it in providerIds }
        val orderedMonetization = TMDB_MONETIZATION_TYPES.map { it.second }.filter { it in monetizationTypes }
        if (orderedProviders.isNotEmpty() || orderedMonetization.isNotEmpty()) {
            put("watch_region", TMDB_FILTER_REGIONS.getOrNull(regionIndex)?.second ?: "US")
            if (orderedProviders.isNotEmpty()) {
                put("with_watch_providers", orderedProviders.joinToString("|"))
            }
            if (orderedMonetization.isNotEmpty()) {
                put("with_watch_monetization_types", orderedMonetization.joinToString("|"))
            }
        }

        // Runtime applies to both movies and TV in TMDB v3 Discover.
        TMDB_RUNTIMES.getOrNull(runtimeIndex)?.let { rt ->
            rt.min?.let { put("with_runtime.gte", it) }
            rt.max?.let { put("with_runtime.lte", it) }
        }

        if (isMovie) {
            if (certificationIndex in 1 until TMDB_CERTIFICATIONS.size) {
                put("certification_country", "US")
                put("certification", TMDB_CERTIFICATIONS[certificationIndex])
            }
            val orderedReleaseTypes = TMDB_RELEASE_TYPES.map { it.second }.filter { it in releaseTypes }
            if (orderedReleaseTypes.isNotEmpty()) {
                put("with_release_type", orderedReleaseTypes.joinToString("|"))
            }
            if (resolvedPersonId != null && resolvedPersonId > 0) {
                put("with_people", resolvedPersonId.toString())
            }
        } else {
            if (seriesStatusIndex in 1 until TMDB_SERIES_STATUS.size) {
                put("with_status", (seriesStatusIndex - 1).toString())
            }
            if (seriesTypeIndex in 1 until TMDB_SERIES_TYPES.size) {
                put("with_type", (seriesTypeIndex - 1).toString())
            }
            val orderedNetworks = TMDB_NETWORKS.map { it.id }.filter { it in networkIds }
            if (orderedNetworks.isNotEmpty()) {
                put("with_networks", orderedNetworks.joinToString("|"))
            }
            if (screenedTheatrically) {
                put("screened_theatrically", "true")
            }
        }

        if (resolvedKeywordId != null && resolvedKeywordId > 0) {
            put("with_keywords", resolvedKeywordId.toString())
        }
        if (resolvedCompanyId != null && resolvedCompanyId > 0) {
            put("with_companies", resolvedCompanyId.toString())
        }
    }
}

/** Accepts either `YYYY-MM-DD` or `YYYY` (expanded to Jan 1 / Dec 31). */
internal fun normalizeDateBound(raw: String, isStart: Boolean): String? {
    val t = raw.trim()
    if (t.length == 4 && t.all { it.isDigit() }) {
        return if (isStart) "$t-01-01" else "$t-12-31"
    }
    if (t.length == 10 && t[4] == '-' && t[7] == '-' &&
        t.filterIndexed { i, _ -> i != 4 && i != 7 }.all { it.isDigit() }
    ) {
        return t
    }
    return null
}
