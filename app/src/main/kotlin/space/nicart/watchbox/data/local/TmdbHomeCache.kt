package space.nicart.watchbox.data.local

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import space.nicart.watchbox.core.network.DAILY_CACHE_MILLIS
import space.nicart.watchbox.core.network.WEEKLY_CACHE_MILLIS
import space.nicart.watchbox.data.remote.SaBrandOption
import space.nicart.watchbox.data.remote.TmdbAnimeSeason
import space.nicart.watchbox.data.remote.TmdbMarkLogo
import space.nicart.watchbox.domain.AnimeCard
import java.io.File

/**
 * Schema version for [CachedTmdbHome]. Bump whenever a homepage row switches upstream API
 * (v2 = AniList/Jikan seasonal anime, v3 = unified Movie of the Night API v4 brands & pure mode)
 * so devices automatically refresh out of stale weekly disk caches on next launch.
 */
const val CURRENT_HOME_CACHE_VERSION: Int = 4

/** Freshness decision for the persisted TMDB Exclusive Homepage cache. */
enum class HomeCacheFreshness {
    /** Hero (< 24h) and weekly rows (< 7d) are both fresh — zero network needed. */
    FRESH,

    /** Weekly rows (< 7d) are still fresh, but the daily hero (>= 24h) should refresh silently. */
    REFRESH_HERO_ONLY,

    /** Weekly rows (>= 7d) are stale — refresh the full homepage silently in the background. */
    REFRESH_ALL,
}

/** Evaluates independent daily hero and weekly row freshness windows. */
internal fun evaluateHomeCacheFreshness(
    heroSavedAtMs: Long,
    rowsSavedAtMs: Long,
    nowMs: Long = System.currentTimeMillis(),
): HomeCacheFreshness {
    val rowsAge = nowMs - rowsSavedAtMs
    if (rowsSavedAtMs <= 0L || rowsAge >= WEEKLY_CACHE_MILLIS) {
        return HomeCacheFreshness.REFRESH_ALL
    }
    val heroAge = nowMs - heroSavedAtMs
    if (heroSavedAtMs <= 0L || heroAge >= DAILY_CACHE_MILLIS) {
        return HomeCacheFreshness.REFRESH_HERO_ONLY
    }
    return HomeCacheFreshness.FRESH
}

/**
 * Disk persistence for the TMDB Exclusive Homepage.
 *
 * Stored inside the app's artwork cache directory so cold starts render instantaneously from
 * local disk (with Coil's disk-cached images) and follow a weekly refresh cadence for rows
 * while updating only the hero daily.
 */
class TmdbHomeCache(private val cacheDir: File) {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        explicitNulls = false
        encodeDefaults = true
    }

    private fun fileFor(sourceId: Long, artworkLanguage: String): File =
        File(cacheDir, "tmdb_home_${sourceId}_${artworkLanguage.lowercase()}.json")

    fun read(sourceId: Long, artworkLanguage: String): CachedTmdbHome? {
        val file = fileFor(sourceId, artworkLanguage).takeIf { it.isFile } ?: return null
        val parsed = runCatching {
            json.decodeFromString<CachedTmdbHome>(file.readText())
        }.getOrNull() ?: return null
        return parsed.takeIf { it.cacheVersion >= CURRENT_HOME_CACHE_VERSION }
    }

    fun write(sourceId: Long, artworkLanguage: String, payload: CachedTmdbHome) {
        val file = fileFor(sourceId, artworkLanguage)
        runCatching {
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, "${file.name}.tmp")
            val versioned = payload.copy(cacheVersion = CURRENT_HOME_CACHE_VERSION)
            tmp.writeText(json.encodeToString(versioned))
            if (!tmp.renameTo(file)) {
                file.writeText(tmp.readText())
                tmp.delete()
            }
        }
    }

    fun clear() {
        runCatching {
            cacheDir.listFiles { f -> f.name.startsWith("tmdb_home_") }
                ?.forEach { it.delete() }
        }
    }
}

@Serializable
data class CachedTmdbHome(
    val cacheVersion: Int = 1,
    val heroSavedAtMs: Long,
    val rowsSavedAtMs: Long,
    val countryCode: String,
    val spotlight: List<CachedAnimeCard> = emptyList(),
    val top10: List<CachedAnimeCard> = emptyList(),
    val countryTrending: List<CachedAnimeCard> = emptyList(),
    val onAir: List<CachedAnimeCard> = emptyList(),
    val latest: List<CachedAnimeCard> = emptyList(),
    val animeSeasonName: String = "",
    val animeSeasonYear: Int = 0,
    val animeSeasonFirstDay: String = "",
    val animeSeasonLastDay: String = "",
    val anime: List<CachedAnimeCard> = emptyList(),
    val serviceRows: Map<String, List<CachedAnimeCard>> = emptyMap(),
    val networkRows: Map<String, List<CachedAnimeCard>> = emptyMap(),
    val topRated: List<CachedAnimeCard> = emptyList(),
    val markLogos: Map<String, CachedMarkLogo> = emptyMap(),
    val cardLogos: Map<String, String?> = emptyMap(),
    val usesStreamingAvailability: Boolean = false,
    val saBrands: List<CachedSaBrand> = emptyList(),
    val saBrandRows: Map<String, List<CachedAnimeCard>> = emptyMap(),
) {
    fun toSeasonOrCurrent(): TmdbAnimeSeason =
        if (animeSeasonName.isNotBlank() && animeSeasonYear > 0) {
            TmdbAnimeSeason(
                name = animeSeasonName,
                year = animeSeasonYear,
                firstDay = animeSeasonFirstDay,
                lastDay = animeSeasonLastDay,
            )
        } else {
            TmdbAnimeSeason.current()
        }
}

@Serializable
data class CachedMarkLogo(
    val url: String,
    val isIcon: Boolean,
) {
    fun toDomain(): TmdbMarkLogo = TmdbMarkLogo(url = url, isIcon = isIcon)
}

fun TmdbMarkLogo.toCached(): CachedMarkLogo = CachedMarkLogo(url = url, isIcon = isIcon)

@Serializable
data class CachedSaBrand(
    val id: String,
    val name: String,
    val countryCode: String = "us",
    val themeColorHex: String? = null,
) {
    fun toDomain(): SaBrandOption = SaBrandOption(
        id = id,
        name = name,
        countryCode = countryCode,
        themeColorHex = themeColorHex,
    )
}

fun SaBrandOption.toCached(): CachedSaBrand = CachedSaBrand(
    id = id,
    name = name,
    countryCode = countryCode,
    themeColorHex = themeColorHex,
)

@Serializable
data class CachedAnimeCard(
    val sourceId: Long,
    val url: String,
    val title: String,
    val posterUrl: String? = null,
    val sourceName: String = "",
    val backdropUrl: String? = null,
    val heroBackdropUrl: String? = null,
    val cardBackdropUrl: String? = null,
    val logoUrl: String? = null,
    val tmdbPosterUrl: String? = null,
    val heroPosterUrl: String? = null,
    val tmdbId: Int? = null,
    val year: String? = null,
    val genres: List<String> = emptyList(),
    val rating: Double = 0.0,
    val overview: String = "",
    val isMovie: Boolean = false,
) {
    fun toDomain(): AnimeCard = AnimeCard(
        sourceId = sourceId,
        url = url,
        title = title,
        posterUrl = posterUrl,
        sourceName = sourceName,
        backdropUrl = backdropUrl,
        heroBackdropUrl = heroBackdropUrl,
        cardBackdropUrl = cardBackdropUrl,
        logoUrl = logoUrl,
        tmdbPosterUrl = tmdbPosterUrl,
        heroPosterUrl = heroPosterUrl,
        tmdbId = tmdbId,
        year = year,
        genres = genres,
        rating = rating,
        overview = overview,
        isMovie = isMovie,
    )
}

fun AnimeCard.toCached(): CachedAnimeCard = CachedAnimeCard(
    sourceId = sourceId,
    url = url,
    title = title,
    posterUrl = posterUrl,
    sourceName = sourceName,
    backdropUrl = backdropUrl,
    heroBackdropUrl = heroBackdropUrl,
    cardBackdropUrl = cardBackdropUrl,
    logoUrl = logoUrl,
    tmdbPosterUrl = tmdbPosterUrl,
    heroPosterUrl = heroPosterUrl,
    tmdbId = tmdbId,
    year = year,
    genres = genres,
    rating = rating,
    overview = overview,
    isMovie = isMovie,
)

/** Collects key image URLs from the homepage so Coil can warm its disk cache ahead of reopens. */
internal fun collectHomePrefetchUrls(
    spotlight: List<AnimeCard>,
    top10: List<AnimeCard>,
    countryTrending: List<AnimeCard>,
    onAir: List<AnimeCard>,
    latest: List<AnimeCard>,
    anime: List<AnimeCard>,
    serviceItems: List<AnimeCard>,
    networkItems: List<AnimeCard>,
    topRated: List<AnimeCard>,
    markLogos: Map<String, TmdbMarkLogo>,
    cardLogos: Map<String, String?>,
): List<String> = buildList {
    // Spotlight hero HD posters, HD backdrops, and title logos first.
    spotlight.forEach { card ->
        card.portraitHeroImage?.let(::add)
        card.fullBleedImage?.let(::add)
        card.logoUrl?.let(::add)
    }
    // Service & network brand wordmarks / icons.
    markLogos.values.forEach { add(it.url) }
    // TOP 10 (#1 backdrop + #2..#10 posters).
    top10.forEachIndexed { idx, card ->
        if (idx == 0) (card.backdropUrl ?: card.displayPoster)?.let(::add)
        else card.displayPoster?.let(::add)
        card.logoUrl?.let(::add)
    }
    // Portrait poster rows: country trending, current & upcoming TV, recently released.
    listOf(countryTrending, onAir, latest).forEach { row ->
        row.take(8).forEach { card ->
            card.displayPoster?.let(::add)
        }
    }
    // First 8 visible landscape cards of the remaining wide rows + their title logos.
    listOf(anime, serviceItems, networkItems, topRated).forEach { row ->
        row.take(8).forEach { card ->
            (card.cardBackdropUrl ?: card.backdropUrl ?: card.displayPoster)?.let(::add)
            (cardLogos[card.key] ?: card.logoUrl)?.let(::add)
        }
    }
    // Include any additional resolved title logos so every cached logo stays warm.
    cardLogos.values.forEach { logo -> logo?.let(::add) }
}.filter { it.isNotBlank() }.distinct()
