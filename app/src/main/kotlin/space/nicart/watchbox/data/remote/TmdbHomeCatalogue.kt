package space.nicart.watchbox.data.remote

import java.util.Calendar
import java.util.Locale

/**
 * TMDB-exclusive catalogue definitions mirrored from WatchBox Desktop (`home.rs` / `filters.rs`):
 * streaming services ("Only on"), TV networks ("Series from"), 25 colour-washed Popular Genres,
 * anime season windows, and daily spotlight selection.
 */

sealed interface TmdbMarkSource {
    data class Network(val id: String) : TmdbMarkSource
    data class Company(val id: String) : TmdbMarkSource
    data object Icon : TmdbMarkSource
}

data class TmdbWatchProviderOption(
    val name: String,
    val id: String,
    val markSource: TmdbMarkSource,
)

data class TmdbNetworkOption(
    val name: String,
    val id: String,
)

data class TmdbGenreTile(
    val name: String,
    val backdropPath: String,
    /** RGB hex wash colour matching WatchBox Desktop's movy.sx-inspired genre cards. */
    val washRgb: Long,
    val movieGenreId: Int? = null,
    val tvGenreId: Int? = null,
) {
    val backdropUrl: String get() = "https://image.tmdb.org/t/p/w780$backdropPath"
}

/** Resolved logo URL for a streaming service or TV network tile. */
data class TmdbMarkLogo(
    val url: String,
    /** True when the logo is a square app icon rather than a transparent wordmark. */
    val isIcon: Boolean,
)

/** One movie or TV item returned from a TMDB catalogue/discover endpoint. */
data class TmdbCatalogueItem(
    val tmdbId: Int,
    val type: TmdbType,
    val title: String,
    val posterPath: String?,
    val backdropPath: String?,
    val overview: String,
    val rating: Double,
    val voteCount: Int,
    val year: String?,
    val genreIds: List<Int>,
) {
    val rentaroUrl: String get() = "/${type.path}/$tmdbId"
    val isMovie: Boolean get() = type == TmdbType.MOVIE
    val posterUrl: String? get() = resolveCatalogueImageUrl(posterPath, "w500")
    val hdPosterUrl: String? get() = resolveCatalogueImageUrl(posterPath, "original")
    val backdropUrl: String? get() = resolveCatalogueImageUrl(backdropPath, "w1280")
    val heroBackdropUrl: String? get() = resolveCatalogueImageUrl(backdropPath, "original")
    val cardBackdropUrl: String? get() = resolveCatalogueImageUrl(backdropPath, "w780")
    val genres: List<String> get() = genreIds.mapNotNull { TMDB_GENRE_NAMES[it] }.distinct()
}

private fun resolveCatalogueImageUrl(path: String?, tmdbSize: String): String? {
    val clean = path?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return if (clean.startsWith("http://", ignoreCase = true) ||
        clean.startsWith("https://", ignoreCase = true)
    ) {
        clean
    } else {
        "https://image.tmdb.org/t/p/$tmdbSize$clean"
    }
}

/** Current anime season window (`Winter`, `Spring`, `Summer`, `Fall`) matching WatchBox Desktop. */
data class TmdbAnimeSeason(
    val name: String,
    val year: Int,
    val firstDay: String,
    val lastDay: String,
) {
    /** Returns the immediately preceding 3-month anime season (e.g. Spring 2026 -> Winter 2026 -> Fall 2025). */
    fun previous(): TmdbAnimeSeason = when (name) {
        "Winter" -> of(year - 1, 10)
        "Spring" -> of(year, 1)
        "Summer" -> of(year, 4)
        else -> of(year, 7)
    }

    val label: String get() = "$name $year"

    companion object {
        fun of(year: Int, month1Based: Int): TmdbAnimeSeason {
            val quarter = ((month1Based - 1).coerceIn(0, 11)) / 3
            val name = when (quarter) {
                0 -> "Winter"
                1 -> "Spring"
                2 -> "Summer"
                else -> "Fall"
            }
            val startMonth = quarter * 3 + 1
            val endMonth = startMonth + 2
            val endDay = when (endMonth) {
                3, 12 -> 31
                6, 9 -> 30
                else -> 30
            }
            return TmdbAnimeSeason(
                name = name,
                year = year,
                firstDay = String.format(Locale.US, "%04d-%02d-01", year, startMonth),
                lastDay = String.format(Locale.US, "%04d-%02d-%02d", year, endMonth, endDay),
            )
        }

        fun current(): TmdbAnimeSeason {
            val cal = Calendar.getInstance()
            return of(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1)
        }
    }
}

val TMDB_WATCH_PROVIDERS: List<TmdbWatchProviderOption> = listOf(
    TmdbWatchProviderOption("Netflix", "8", TmdbMarkSource.Network("213")),
    TmdbWatchProviderOption("Disney+", "337", TmdbMarkSource.Network("2739")),
    TmdbWatchProviderOption("Amazon Prime Video", "9", TmdbMarkSource.Network("1024")),
    TmdbWatchProviderOption("Apple TV+", "350", TmdbMarkSource.Network("2552")),
    TmdbWatchProviderOption("Hulu", "15", TmdbMarkSource.Network("453")),
    TmdbWatchProviderOption("HBO Max", "1899", TmdbMarkSource.Network("3186")),
    TmdbWatchProviderOption("Paramount+", "2303", TmdbMarkSource.Network("4330")),
    TmdbWatchProviderOption("Peacock", "386", TmdbMarkSource.Network("3353")),
    TmdbWatchProviderOption("Crunchyroll", "283", TmdbMarkSource.Network("1112")),
    TmdbWatchProviderOption("Starz", "43", TmdbMarkSource.Network("318")),
    TmdbWatchProviderOption("fuboTV", "257", TmdbMarkSource.Icon),
    TmdbWatchProviderOption("YouTube", "192", TmdbMarkSource.Network("247")),
    TmdbWatchProviderOption("The Roku Channel", "207", TmdbMarkSource.Network("4692")),
    TmdbWatchProviderOption("Tubi TV", "73", TmdbMarkSource.Company("153734")),
    TmdbWatchProviderOption("Pluto TV", "300", TmdbMarkSource.Icon),
    TmdbWatchProviderOption("VIX", "457", TmdbMarkSource.Company("210842")),
    TmdbWatchProviderOption("HiDive", "430", TmdbMarkSource.Company("268708")),
)

val TMDB_NETWORKS: List<TmdbNetworkOption> = listOf(
    TmdbNetworkOption("Netflix", "213"),
    TmdbNetworkOption("HBO", "49"),
    TmdbNetworkOption("BBC One", "4"),
    TmdbNetworkOption("AMC", "174"),
    TmdbNetworkOption("Showtime", "67"),
    TmdbNetworkOption("Cartoon Network", "56"),
    TmdbNetworkOption("Adult Swim", "80"),
    TmdbNetworkOption("Fuji TV", "1"),
    TmdbNetworkOption("TV Tokyo", "98"),
    TmdbNetworkOption("Tokyo MX", "614"),
    TmdbNetworkOption("TBS", "160"),
    TmdbNetworkOption("Nippon TV", "57"),
    TmdbNetworkOption("tvN", "866"),
    TmdbNetworkOption("Apple TV+", "2552"),
    TmdbNetworkOption("Disney+", "2739"),
    TmdbNetworkOption("Prime Video", "1024"),
)

/**
 * PNG wordmark sources for Movie of the Night streaming brands (`sa:<serviceId>`), so Coil can
 * display crisp raster brand marks without an SVG decoder while unknown regional brands fall back
 * cleanly to theme-colored typography tiles.
 */
val SA_BRAND_MARK_SOURCES: Map<String, TmdbMarkSource> = mapOf(
    "netflix" to TmdbMarkSource.Network("213"),
    "disney" to TmdbMarkSource.Network("2739"),
    "prime" to TmdbMarkSource.Network("1024"),
    "apple" to TmdbMarkSource.Network("2552"),
    "hbo" to TmdbMarkSource.Network("3186"),
    "hulu" to TmdbMarkSource.Network("453"),
    "paramount" to TmdbMarkSource.Network("4330"),
    "peacock" to TmdbMarkSource.Network("3353"),
    "crunchyroll" to TmdbMarkSource.Network("1112"),
    "starz" to TmdbMarkSource.Network("318"),
    "showtime" to TmdbMarkSource.Network("67"),
    "mubi" to TmdbMarkSource.Company("19975"),
    "tubi" to TmdbMarkSource.Company("153734"),
    "roku" to TmdbMarkSource.Network("4692"),
    "iplayer" to TmdbMarkSource.Network("4"),
    "itvx" to TmdbMarkSource.Network("9"),
    "all4" to TmdbMarkSource.Network("26"),
    "britbox" to TmdbMarkSource.Network("3337"),
    "crave" to TmdbMarkSource.Network("1344"),
    "stan" to TmdbMarkSource.Network("1255"),
    "curiosity" to TmdbMarkSource.Network("2349"),
    "discovery" to TmdbMarkSource.Network("64"),
    "hotstar" to TmdbMarkSource.Network("3919"),
    "zee5" to TmdbMarkSource.Network("2590"),
    "amc" to TmdbMarkSource.Network("174"),
    "mgm" to TmdbMarkSource.Network("6219"),
    "shudder" to TmdbMarkSource.Network("2076"),
    "now" to TmdbMarkSource.Network("214"),
    "wow" to TmdbMarkSource.Network("49"),
)

val TMDB_POPULAR_GENRES: List<TmdbGenreTile> = listOf(
    TmdbGenreTile("Comedy", "/66Kn4XWhkuPkJxOJyPEx4U2CUfN.jpg", 0x1C4D5E, movieGenreId = 35, tvGenreId = 35),
    TmdbGenreTile("Action", "/8ZTVqvKDQ8emSGUEMjsS4yHAwrp.jpg", 0xB42318, movieGenreId = 28),
    TmdbGenreTile("Drama", "/c6OLXfKAk5BKeR6broC8pYiCquX.jpg", 0x0F6B63, movieGenreId = 18, tvGenreId = 18),
    TmdbGenreTile("Horror", "/qVGpxnjrGlHaSTCqTQI6viBDSfp.jpg", 0x5B1A6B, movieGenreId = 27),
    TmdbGenreTile("Romance", "/1YnZchmaGc8dchgRPDpR1KGrixA.jpg", 0xC0142A, movieGenreId = 10749),
    TmdbGenreTile("Adventure", "/8sNiAPPYU14PUepFNeSNGUTiHW.jpg", 0x854D0E, movieGenreId = 12),
    TmdbGenreTile("Science Fiction", "/9BBTo63ANSmhC4e6r62OJFuK2GL.jpg", 0x1D4E89, movieGenreId = 878),
    TmdbGenreTile("Thriller", "/suaEOtk1N1sgg2MTM7oZd2cfVp3.jpg", 0x1F3A4D, movieGenreId = 53),
    TmdbGenreTile("Animation", "/jJKZaTBNenlFclQyjrnvzkRmvWE.jpg", 0x5B21B6, movieGenreId = 16, tvGenreId = 16),
    TmdbGenreTile("Crime", "/rlay2M5QYvi6igbGcFjq8jxeusY.jpg", 0x1A2332, movieGenreId = 80, tvGenreId = 80),
    TmdbGenreTile("Fantasy", "/kkoiH8ZWxJ9WSAjOadGtuHUQxbm.jpg", 0x4338CA, movieGenreId = 14),
    TmdbGenreTile("Mystery", "/iWak7wT0j6ycCc8lKr4NBz9c7n5.jpg", 0x312E81, movieGenreId = 9648, tvGenreId = 9648),
    TmdbGenreTile("Documentary", "/8rft8A9nH43IReybFtYt21ezfMK.jpg", 0x334155, movieGenreId = 99, tvGenreId = 99),
    TmdbGenreTile("Family", "/g7CHF8gTLGooTbP4GznIGwaqAGL.jpg", 0xA07828, movieGenreId = 10751, tvGenreId = 10751),
    TmdbGenreTile("History", "/8FCHJ21JBQOgATY2WI8vwYAiXg8.jpg", 0x78716C, movieGenreId = 36),
    TmdbGenreTile("Music", "/dcvbs8z0GEXslC1kCT77x19XDeR.jpg", 0x9D174D, movieGenreId = 10402),
    TmdbGenreTile("War", "/ddIkmH3TpR6XSc47jj0BrGK5Rbz.jpg", 0x44403C, movieGenreId = 10752),
    TmdbGenreTile("Western", "/hEQYZq2CDB2LSJVxxlazdBOKeyW.jpg", 0x7C2D12, movieGenreId = 37, tvGenreId = 37),
    TmdbGenreTile("Action & Adventure", "/9P4IIMYY3HifqeruZq0ZZ9g7YUi.jpg", 0x9A3412, tvGenreId = 10759),
    TmdbGenreTile("Sci-Fi & Fantasy", "/zZqpAXxVSBtxV9qPBcscfXBcL2w.jpg", 0x1D4E89, tvGenreId = 10765),
    TmdbGenreTile("Reality", "/hEUigxkQ6JTsKDUab8TL8trGOAc.jpg", 0x2D6AA8, tvGenreId = 10764),
    TmdbGenreTile("Kids", "/8GlKBQJTFZp9mpLXJrmNCtdTyxx.jpg", 0x0369A1, tvGenreId = 10762),
    TmdbGenreTile("News", "/qLMfcvdCcCGD2BNLH8b6ZCBuO7D.jpg", 0x0F766E, tvGenreId = 10763),
    TmdbGenreTile("Talk", "/q31EEBycbOyX7GGJP4GTPI5WJRO.jpg", 0x57534E, tvGenreId = 10767),
    TmdbGenreTile("War & Politics", "/8nkOWsMtWZvp7IGuYdVbJeoWzQx.jpg", 0x44403C, tvGenreId = 10768),
)

val TMDB_GENRE_NAMES: Map<Int, String> = mapOf(
    12 to "Adventure",
    14 to "Fantasy",
    16 to "Animation",
    18 to "Drama",
    27 to "Horror",
    28 to "Action",
    35 to "Comedy",
    36 to "History",
    37 to "Western",
    53 to "Thriller",
    80 to "Crime",
    99 to "Documentary",
    878 to "Science Fiction",
    9648 to "Mystery",
    10402 to "Music",
    10749 to "Romance",
    10751 to "Family",
    10752 to "War",
    10759 to "Action & Adventure",
    10762 to "Kids",
    10763 to "News",
    10764 to "Reality",
    10765 to "Sci-Fi & Fantasy",
    10766 to "Soap",
    10767 to "Talk",
    10768 to "War & Politics",
    10770 to "TV Movie",
)

/**
 * Picks up to [limit] spotlight items from [popular] and [latest], preferring titles that carry
 * a backdrop/poster and deduplicating by `(tmdbId, type)`, rotated daily so Home stays fresh.
 */
internal fun selectDailySpotlight(
    popular: List<TmdbCatalogueItem>,
    latest: List<TmdbCatalogueItem>,
    daySeed: Long = System.currentTimeMillis() / (24L * 60 * 60 * 1000),
    limit: Int = 6,
): List<TmdbCatalogueItem> {
    val pool = (popular.take(12) + latest.take(8))
        .distinctBy { it.tmdbId to it.type }
        .filter { !it.backdropPath.isNullOrBlank() || !it.posterPath.isNullOrBlank() }
    if (pool.size <= limit) return pool

    // Always anchor #1 trending first, then rotate the remaining pool deterministically per day.
    val head = pool.first()
    val tail = pool.drop(1)
    val shift = ((daySeed % tail.size) + tail.size).toInt() % tail.size
    val rotated = tail.drop(shift) + tail.take(shift)
    return listOf(head) + rotated.take(limit - 1)
}

/** Time window tabs for per-country TMDB trending. */
enum class TrendingWindow {
    DAILY,
    WEEKLY,
    MONTHLY,
}

data class TmdbCountryOption(
    val code: String,
    val name: String,
    val flag: String,
)

/** Top 20 global regions for the "All Countries" flag poster directory. */
val TMDB_TRENDING_COUNTRIES: List<TmdbCountryOption> = listOf(
    TmdbCountryOption("PH", "Philippines", countryFlagEmoji("PH")),
    TmdbCountryOption("US", "United States", countryFlagEmoji("US")),
    TmdbCountryOption("JP", "Japan", countryFlagEmoji("JP")),
    TmdbCountryOption("KR", "South Korea", countryFlagEmoji("KR")),
    TmdbCountryOption("GB", "United Kingdom", countryFlagEmoji("GB")),
    TmdbCountryOption("CA", "Canada", countryFlagEmoji("CA")),
    TmdbCountryOption("AU", "Australia", countryFlagEmoji("AU")),
    TmdbCountryOption("IN", "India", countryFlagEmoji("IN")),
    TmdbCountryOption("ID", "Indonesia", countryFlagEmoji("ID")),
    TmdbCountryOption("TH", "Thailand", countryFlagEmoji("TH")),
    TmdbCountryOption("SG", "Singapore", countryFlagEmoji("SG")),
    TmdbCountryOption("TW", "Taiwan", countryFlagEmoji("TW")),
    TmdbCountryOption("FR", "France", countryFlagEmoji("FR")),
    TmdbCountryOption("DE", "Germany", countryFlagEmoji("DE")),
    TmdbCountryOption("ES", "Spain", countryFlagEmoji("ES")),
    TmdbCountryOption("IT", "Italy", countryFlagEmoji("IT")),
    TmdbCountryOption("BR", "Brazil", countryFlagEmoji("BR")),
    TmdbCountryOption("MX", "Mexico", countryFlagEmoji("MX")),
    TmdbCountryOption("TR", "Turkey", countryFlagEmoji("TR")),
    TmdbCountryOption("SE", "Sweden", countryFlagEmoji("SE")),
)

/** Converts an ISO-3166-1 alpha-2 code (e.g. `"PH"`) into its Unicode flag emoji (`🇵🇭`). */
fun countryFlagEmoji(code: String): String {
    val clean = code.trim().uppercase(Locale.US)
    if (clean.length != 2 || clean.any { it !in 'A'..'Z' }) return "🌐"
    val first = 0x1F1E6 + (clean[0] - 'A')
    val second = 0x1F1E6 + (clean[1] - 'A')
    return String(Character.toChars(first)) + String(Character.toChars(second))
}

/** Resolves display metadata for any two-letter ISO country code. */
fun tmdbCountryOption(code: String): TmdbCountryOption {
    val clean = code.trim().uppercase(Locale.US).ifBlank { "US" }
    TMDB_TRENDING_COUNTRIES.firstOrNull { it.code == clean }?.let { return it }
    val displayName = runCatching {
        Locale.Builder().setRegion(clean).build().getDisplayCountry(Locale.ENGLISH)
    }.getOrNull()?.takeIf { it.isNotBlank() && !it.equals(clean, ignoreCase = true) } ?: clean
    return TmdbCountryOption(
        code = clean,
        name = displayName,
        flag = countryFlagEmoji(clean),
    )
}

/**
 * Returns the Top 20 countries list, placing the user's detected country first when it is in
 * the top 20 (or replacing the last slot when outside so the directory stays strictly 20 items).
 */
fun orderedTrendingCountries(currentCountryCode: String): List<TmdbCountryOption> {
    val current = tmdbCountryOption(currentCountryCode)
    val others = TMDB_TRENDING_COUNTRIES.filterNot { it.code == current.code }
    return (listOf(current) + others).take(TMDB_TRENDING_COUNTRIES.size)
}
