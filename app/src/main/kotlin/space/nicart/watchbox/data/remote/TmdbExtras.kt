package space.nicart.watchbox.data.remote

/**
 * A trailer or teaser, always a YouTube link in practice.
 *
 * Every video TMDB returns across the titles surveyed is `site: "YouTube"` - there is no
 * direct stream URL anywhere in the payload. YouTube's own stream URLs are signed and
 * obfuscated, so Media3 cannot play one, and the app carries no WebView. Playback therefore
 * hands off to whatever handles YouTube on the device.
 */
data class TmdbVideo(
    val key: String,
    val name: String,
    val type: String,
    /** True for a studio upload rather than a fan re-post. */
    val official: Boolean,
    /** ISO date, for ordering. Blank when TMDB has none. */
    val publishedAt: String,
) {
    /** The watch page, which is what an intent can open. */
    val watchUrl: String get() = "https://www.youtube.com/watch?v=$key"

    /** Thumbnail, straight from YouTube's own image host - no API key needed. */
    val thumbnailUrl: String get() = "https://img.youtube.com/vi/$key/hqdefault.jpg"
}

/**
 * One streaming service carrying a title, in one country.
 *
 * [kind] separates the ways it is offered, because they are not interchangeable: a title on
 * a subscription service is watchable now, one listed under `buy` is not.
 */
data class TmdbProvider(
    val name: String,
    val logoUrl: String?,
    val kind: ProviderKind,
)

enum class ProviderKind {
    /** Included with a subscription. */
    STREAM,

    /** Free, advertising-supported. */
    FREE,

    /** Rental. */
    RENT,

    /** Purchase. */
    BUY,
}

/** A cast or crew person from TMDB credits, for the detail page. */
data class TmdbPerson(
    val id: Int = 0,
    val name: String,
    val role: String = "",
    val profileUrl: String? = null,
)

/** One movie or TV credit on a person's filmography. */
data class TmdbPersonCredit(
    val tmdbId: Int,
    val title: String,
    val role: String = "",
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val year: String? = null,
    /** Full ISO release or first-air date (`YYYY-MM-DD`) used for newest-to-oldest sorting. */
    val releaseDate: String? = null,
    val rating: Double = 0.0,
    val voteCount: Int = 0,
    val isMovie: Boolean = true,
    val popularity: Double = 0.0,
)

/** Rich profile for a director or cast member, backed by TMDB and/or Wikipedia. */
data class TmdbPersonDetail(
    val id: Int = 0,
    val name: String,
    val biography: String = "",
    val knownForDepartment: String = "",
    val birthday: String? = null,
    val deathday: String? = null,
    val placeOfBirth: String? = null,
    val profileUrl: String? = null,
    /** Attribution label shown in the profile header ("TMDB", "Wikipedia", or "TMDB · Wikipedia"). */
    val sourceLabel: String = "TMDB",
    val wikipediaUrl: String? = null,
    val credits: List<TmdbPersonCredit> = emptyList(),
)

/** Rich profile for a production studio/company, backed by TMDB (and Wikipedia description fallback). */
data class TmdbStudioDetail(
    val id: Int = 0,
    val name: String,
    val description: String = "",
    val headquarters: String = "",
    val originCountry: String = "",
    val homepage: String? = null,
    val logoUrl: String? = null,
    val sourceLabel: String = "TMDB",
    val wikipediaUrl: String? = null,
    val credits: List<TmdbPersonCredit> = emptyList(),
)

/** One person hit returned by TMDB search. */
data class TmdbSearchPerson(
    val id: Int,
    val name: String,
    val knownForDepartment: String = "",
    val profileUrl: String? = null,
    val knownForTitles: List<String> = emptyList(),
    val popularity: Double = 0.0,
) {
    fun toPerson(): TmdbPerson = TmdbPerson(
        id = id,
        name = name,
        role = knownForDepartment,
        profileUrl = profileUrl,
    )
}

/** Combined TMDB search payload (movies, TV shows, and people) for TMDB-exclusive search. */
data class TmdbMultiSearchResult(
    val movies: List<TmdbCatalogueItem> = emptyList(),
    val tv: List<TmdbCatalogueItem> = emptyList(),
    val people: List<TmdbSearchPerson> = emptyList(),
)

/** A viewer review, for the detail page. */
data class TmdbReview(
    val author: String,
    val content: String,
    /** Out of 10, null when the reviewer left no score. */
    val rating: Int?,
    val avatarUrl: String?,
    /** ISO date. Blank when absent. */
    val createdAt: String,
)

/**
 * The extras that are not artwork: videos, availability, reviews, ratings and ids.
 *
 * Fetched separately from [TmdbArtwork] and only for the detail page. Artwork is needed for
 * every card in every rail, while none of this is, so folding them together would mean
 * requesting reviews for a hundred posters nobody has opened.
 */
data class TmdbExtras(
    val videos: List<TmdbVideo> = emptyList(),
    val providers: List<TmdbProvider> = emptyList(),
    /** Where the provider list came from, for the "as shown in X" label. */
    val providerCountry: String = "",
    /** TMDB's own page for the region's providers, worth linking rather than reproducing. */
    val providerLink: String? = null,
    val reviews: List<TmdbReview> = emptyList(),
    /** Age rating for the user's country, e.g. `TV-MA`. Blank when none is published. */
    val certification: String = "",
    /** Descriptive tags, far more specific than genres. */
    val keywords: List<String> = emptyList(),
    /**
     * Alternative titles, for matching a source's naming against TMDB's.
     *
     * Sources frequently use a romaji or regional name where TMDB uses the English one.
     */
    val alternativeTitles: List<String> = emptyList(),
    /** TheTVDB id, a second mapping route where the primary one has no match. */
    val tvdbId: Int? = null,
    /**
     * Wikidata entity id, e.g. `Q190050`.
     *
     * Carried because it is the key external scores are looked up by, and it rides
     * along on the `external_ids` this request already asks for - so it costs
     * nothing to keep. Null for titles Wikidata has no entry for.
     */
    val wikidataId: String? = null,
    /**
     * External scores, filled in after the rest of the extras.
     *
     * Empty is ordinary rather than a failure: the keyless source behind these has
     * no entry for most television. Fetched separately so a slow or unavailable
     * lookup cannot hold up the sections that came from TMDB itself.
     */
    val ratings: List<ExternalRating> = emptyList(),
    /** Air date of the next episode, ISO. Blank when nothing is scheduled. */
    val nextEpisodeAirDate: String = "",
    /** Episode number of the next airing, 0 when unknown. */
    val nextEpisodeNumber: Int = 0,
    /** Directors / creators from TMDB credits and `created_by`. */
    val directors: List<TmdbPerson> = emptyList(),
    /** Principal cast ordered by TMDB billing order. */
    val cast: List<TmdbPerson> = emptyList(),
    /** Number of TMDB user votes behind the title's score, 0 when unknown. */
    val voteCount: Int = 0,
) {
    val hasAnything: Boolean
        get() = videos.isNotEmpty() ||
            providers.isNotEmpty() ||
            reviews.isNotEmpty() ||
            certification.isNotBlank() ||
            keywords.isNotEmpty() ||
            directors.isNotEmpty() ||
            cast.isNotEmpty()
}
