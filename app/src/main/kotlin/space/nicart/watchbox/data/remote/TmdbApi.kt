package space.nicart.watchbox.data.remote

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import space.nicart.watchbox.core.network.DAILY_CACHE_MILLIS
import space.nicart.watchbox.data.local.ARTWORK_LANGUAGE_DEFAULT
import java.io.File
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * TMDB artwork lookup.
 *
 * Extensions only expose a portrait poster URL, which is not enough for the
 * Nuvio-style layout: the hero needs a wide backdrop and a transparent title
 * logo, and episode cards need stills. TMDB supplies all three, keyed off the
 * title string the extension already gave us.
 *
 * This is enrichment only — never a content source. If a lookup fails the UI
 * falls back to the extension's own poster, so a TMDB outage degrades the
 * artwork rather than breaking playback.
 *
 * Responses are parsed explicitly rather than through ContentNegotiation, for the
 * same reason as the extension repo index: it keeps the parser lenient about
 * fields TMDB adds over time.
 */
class TmdbApi(
    private val client: HttpClient,
    private val apiKey: String,
    private val diskCacheDir: File? = null,
) {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        explicitNulls = false
        coerceInputValues = true
    }

    private data class MemoryEntry(
        val savedAtMs: Long,
        val value: Any,
    )

    /** Memoises hits and misses in memory with a 24-hour refresh window. */
    private val cache = ConcurrentHashMap<String, MemoryEntry>()

    private fun getFreshMemory(key: String): Any? {
        val entry = cache[key] ?: return null
        if (System.currentTimeMillis() - entry.savedAtMs >= DAILY_CACHE_MILLIS) {
            cache.remove(key, entry)
            return null
        }
        return entry.value
    }

    private fun putMemory(key: String, value: Any) {
        cache[key] = MemoryEntry(savedAtMs = System.currentTimeMillis(), value = value)
    }

    /** Clears both in-memory and daily disk caches. */
    fun clearCache() {
        cache.clear()
        runCatching {
            diskCacheDir?.takeIf { it.exists() }?.listFiles()?.forEach { it.deleteRecursively() }
        }
    }

    private fun diskCacheFile(namespace: String, key: String): File? {
        val dir = diskCacheDir ?: return null
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$artworkLanguage::$namespace::$key".toByteArray())
            .joinToString("") { "%02x".format(it) }
        return File(dir, "$digest.json")
    }

    private fun readDiskArtwork(key: String): Pair<TmdbArtwork, Boolean>? {
        val file = diskCacheFile("art", key)?.takeIf { it.isFile } ?: return null
        return runCatching {
            val cached = json.decodeFromString<CachedTmdbArtwork>(file.readText())
            val fresh = System.currentTimeMillis() - cached.savedAtMs < DAILY_CACHE_MILLIS
            cached.artwork to fresh
        }.getOrNull()
    }

    private fun writeDiskArtwork(key: String, artwork: TmdbArtwork) {
        val file = diskCacheFile("art", key) ?: return
        runCatching {
            file.parentFile?.mkdirs()
            file.writeText(
                json.encodeToString(
                    CachedTmdbArtwork(savedAtMs = System.currentTimeMillis(), artwork = artwork),
                ),
            )
        }
    }

    private fun readDiskStills(key: String): Pair<Map<Int, TmdbEpisodeArt>, Boolean>? {
        val file = diskCacheFile("stills", key)?.takeIf { it.isFile } ?: return null
        return runCatching {
            val cached = json.decodeFromString<CachedTmdbStills>(file.readText())
            val fresh = System.currentTimeMillis() - cached.savedAtMs < DAILY_CACHE_MILLIS
            cached.stills.associateBy { it.number } to fresh
        }.getOrNull()
    }

    private fun writeDiskStills(key: String, stills: Map<Int, TmdbEpisodeArt>) {
        val file = diskCacheFile("stills", key) ?: return
        runCatching {
            file.parentFile?.mkdirs()
            file.writeText(
                json.encodeToString(
                    CachedTmdbStills(
                        savedAtMs = System.currentTimeMillis(),
                        stills = stills.values.toList(),
                    ),
                ),
            )
        }
    }

    /**
     * Preferred language for posters and logos.
     *
     * Held here rather than threaded through every call site: artwork is requested from
     * rails, heroes, detail pages and the cast layer, and passing a language through all of
     * them to reach two selection points would touch far more code than it informs.
     *
     * Written from settings at startup and whenever it changes. Volatile because the write
     * comes from a coroutine and the reads happen on whichever thread a lookup runs on.
     */
    @Volatile
    private var artworkLanguage: String = ARTWORK_LANGUAGE_DEFAULT

    /**
     * Sets the artwork language and drops anything already resolved.
     *
     * The cache has to go: entries hold the URLs chosen under the previous language, so
     * keeping them would leave every already-seen title on its old logo until the process
     * restarted - which reads as the setting not working.
     */
    fun setArtworkLanguage(code: String) {
        val next = code.trim().lowercase().ifBlank { ARTWORK_LANGUAGE_DEFAULT }
        if (next == artworkLanguage) return
        artworkLanguage = next
        clearCache()
    }

    /**
     * Exact lookup by TMDB id, for sources whose URLs already carry one.
     *
     * Some extensions are TMDB front-ends and encode the id in the entry URL
     * (`/movie/1719380`, `/tv/94997`). Searching by title throws that away and
     * guesses, which is how a card ends up with another title's artwork: several
     * unrelated entries share a name, and the search endpoint returns them in
     * relevance order that has nothing to do with which one the source meant.
     * When the id is known, the answer is not a guess.
     *
     * Keyed separately from the title cache: the two can disagree, and the id is
     * the trustworthy one.
     */
    suspend fun lookupById(tmdbId: Int, type: TmdbType): TmdbArtwork? {
        if (apiKey.isBlank() || tmdbId <= 0) return null

        val key = "id:${type.path}:$tmdbId"
        getFreshMemory(key)?.let { return it as? TmdbArtwork }

        val diskHit = readDiskArtwork(key)
        if (diskHit != null && diskHit.second) {
            putMemory(key, diskHit.first)
            return diskHit.first
        }

        val artwork = details(tmdbId, type)
        if (artwork != null) {
            putMemory(key, artwork)
            writeDiskArtwork(key, artwork)
            return artwork
        }
        // Keep previously cached artwork visible if the daily refresh fails offline.
        diskHit?.first?.let { stale ->
            putMemory(key, stale)
            return stale
        }
        putMemory(key, MISS)
        return null
    }

    /**
     * Best-effort match for [title].
     *
     * Anime titles are messy: extensions append season markers, "(Dub)",
     * bracketed tags and release years, and many sources use the romaji name
     * where TMDB uses the English one. So this tries the cleaned title first,
     * then the raw title, and searches TV before movies because the large
     * majority of extension content is episodic.
     *
     * A guess by nature. Prefer [lookupById] when the source supplies an id.
     */
    suspend fun lookup(title: String, preferMovie: Boolean = false): TmdbArtwork? {
        if (apiKey.isBlank() || title.isBlank()) return null

        val key = "lookup:${title.lowercase()}:$preferMovie"
        getFreshMemory(key)?.let { return it as? TmdbArtwork }

        val diskHit = readDiskArtwork(key)
        if (diskHit != null && diskHit.second) {
            putMemory(key, diskHit.first)
            return diskHit.first
        }

        val cleaned = cleanTitle(title)
        val queries = listOf(cleaned, title).distinct().filter { it.isNotBlank() }
        val types = if (preferMovie) {
            listOf(TmdbType.MOVIE, TmdbType.TV)
        } else {
            listOf(TmdbType.TV, TmdbType.MOVIE)
        }

        for (type in types) {
            for (query in queries) {
                val hit = search(query, type) ?: continue
                val artwork = details(hit, type)
                if (artwork != null) {
                    putMemory(key, artwork)
                    writeDiskArtwork(key, artwork)
                    return artwork
                }
            }
        }

        diskHit?.first?.let { stale ->
            putMemory(key, stale)
            return stale
        }
        putMemory(key, MISS)
        return null
    }

    /**
     * Searches TMDB and picks the best candidate for [query].
     *
     * Prefers a title-verified hit over TMDB's own ranking. TMDB's first result is
     * usually right, but when it is wrong it is confidently wrong - searching a
     * romaji title with no TMDB entry returns whatever shares a word, and the
     * resulting artwork is attached to the wrong show for as long as it stays cached.
     *
     * The unverified first result is still used as a last resort, because rejecting
     * it outright would lose the many correct matches whose titles differ
     * legitimately (romaji vs English, punctuation, subtitles TMDB omits). So this
     * reorders rather than filters: verified first, TMDB's ranking after.
     */
    private suspend fun search(query: String, type: TmdbType): Int? = request(
        path = "search/${type.path}",
        params = mapOf("query" to query, "include_adult" to "true"),
    )?.let { body ->
        val results = runCatching { json.decodeFromString<SearchResponse>(body) }
            .getOrNull()
            ?.results
            ?.filter { it.id != 0 }
            ?: return@let null

        val verified = results.firstOrNull { Companion.titleMatches(query, it.displayTitle) }
        (verified ?: results.firstOrNull())?.id
    }

    private suspend fun details(id: Int, type: TmdbType): TmdbArtwork? {
        val body = request(
            path = "${type.path}/$id",
            params = mapOf(
                // external_ids rides along on the request we already make, so the IMDb id
                // costs nothing extra. Subtitle providers key on IMDb, not TMDB, and this
                // is the only place the two are ever linked.
                "append_to_response" to "images,external_ids",
                // The chosen language, then English, then the language-neutral set - which
                // is the clean text-free logos and the textless posters the portrait hero
                // uses. Requested together because the selection falls back through exactly
                // this order, and asking for one at a time would cost a request per step.
                "include_image_language" to imageLanguageParam(),
            ),
        ) ?: return null

        val dto = runCatching { json.decodeFromString<DetailsResponse>(body) }.getOrNull()
            ?: return null

        return TmdbArtwork(
            tmdbId = id,
            type = type,
            title = dto.displayTitle,
            imdbId = dto.resolvedImdbId,
            backdropUrl = image(dto.backdropPath, BACKDROP_SIZE),
            // Full resolution, for the TV home's full-screen hero. w1280 is narrower
            // than the panel it fills there, so it visibly upscales.
            heroBackdropUrl = image(dto.backdropPath, HERO_BACKDROP_SIZE),
            // Same image, smaller transform: used by landscape cards, where the
            // hero-sized asset would be wasted bandwidth.
            cardBackdropUrl = image(dto.backdropPath, CARD_BACKDROP_SIZE),
            posterUrl = image(dto.posterPath, POSTER_SIZE),
            // Full-resolution poster for full-screen portrait heroes when no textless cut exists.
            hdPosterUrl = image(dto.posterPath, HERO_BACKDROP_SIZE),
            // Full-height, because a portrait hero fills the screen: the card transform
            // would upscale visibly at that size.
            heroPosterUrl = image(dto.textlessPosterPath, HERO_BACKDROP_SIZE),
            logoUrl = image(dto.logoPathFor(artworkLanguage), LOGO_SIZE),
            overview = dto.overview.orEmpty(),
            year = dto.year,
            rating = dto.voteAverage,
            ratingCount = dto.voteCount,
            genres = dto.genres.orEmpty().map { it.name },
            seasonCount = dto.numberOfSeasons,
            studios = dto.productionCompanies.orEmpty()
                .filter { it.name.isNotBlank() }
                .map { company ->
                    TmdbStudio(
                        id = company.id,
                        name = company.name,
                        logoUrl = image(company.logoPath, STUDIO_LOGO_SIZE),
                    )
                },
        )
    }

    /**
     * Episode stills and titles for one season.
     *
     * Returned keyed by episode number so the caller can merge them onto the
     * extension's own episode list without assuming the two orders agree.
     */
    suspend fun episodeStills(tmdbId: Int, season: Int): Map<Int, TmdbEpisodeArt> {
        val key = "season:$tmdbId:$season"

        @Suppress("UNCHECKED_CAST")
        getFreshMemory(key)?.let { return if (it === MISS) emptyMap() else it as Map<Int, TmdbEpisodeArt> }

        val diskHit = readDiskStills(key)
        if (diskHit != null && diskHit.second) {
            putMemory(key, diskHit.first)
            return diskHit.first
        }

        val body = request("tv/$tmdbId/season/$season", emptyMap())
        val episodes = body
            ?.let { runCatching { json.decodeFromString<SeasonResponse>(it) }.getOrNull() }
            ?.episodes
            .orEmpty()

        if (episodes.isEmpty()) {
            diskHit?.first?.let { stale ->
                putMemory(key, stale)
                return stale
            }
            putMemory(key, MISS)
            return emptyMap()
        }

        val art = episodes.associate { episode ->
            episode.episodeNumber to TmdbEpisodeArt(
                number = episode.episodeNumber,
                name = episode.name.orEmpty(),
                overview = episode.overview.orEmpty(),
                stillUrl = image(episode.stillPath, STILL_SIZE),
                airDate = episode.airDate,
                rating = episode.voteAverage,
                runtimeMinutes = episode.runtime,
            )
        }
        putMemory(key, art)
        writeDiskStills(key, art)
        return art
    }

    /**
     * Titles TMDB considers related.
     *
     * Uses `/recommendations` rather than `/similar`: the two sound
     * interchangeable but are not. For Frieren, recommendations returned
     * "To Your Eternity" and "The Ancient Magus' Bride" while similar returned
     * unrelated entries, so similar is not worth offering as a fallback.
     *
     * Returned as plain titles plus artwork. They carry no source URL, so the
     * caller must resolve each against an installed extension before any of them
     * can be played.
     */
    suspend fun recommendations(tmdbId: Int, type: TmdbType): List<TmdbSuggestion> {
        val key = "recs:${type.path}:$tmdbId"

        @Suppress("UNCHECKED_CAST")
        getFreshMemory(key)?.let {
            return if (it === MISS) emptyList() else it as List<TmdbSuggestion>
        }

        val body = request("${type.path}/$tmdbId/recommendations", emptyMap())
        val results = body
            ?.let { runCatching { json.decodeFromString<RecommendationResponse>(it) }.getOrNull() }
            ?.results
            .orEmpty()
            .mapNotNull { entry ->
                val name = entry.displayTitle.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                TmdbSuggestion(
                    tmdbId = entry.id,
                    title = name,
                    posterUrl = image(entry.posterPath, POSTER_SIZE),
                    backdropUrl = image(entry.backdropPath, BACKDROP_SIZE),
                    year = entry.year,
                    isMovie = entry.mediaType == "movie" || type == TmdbType.MOVIE,
                )
            }

        putMemory(key, results.ifEmpty { MISS })
        return results
    }

    /**
     * A title's YouTube video keys - trailers, teasers and featurettes.
     *
     * Its own endpoint rather than reading the videos already carried by [extras],
     * because the trailer fallback can run before the detail page's extras request
     * arrives, or when it failed. Ordered the same way as the videos rail in [extras].
     */
    suspend fun videos(id: Int, type: TmdbType): List<TmdbVideo> {
        if (id <= 0) return emptyList()
        val key = "videos:${type.path}:$id"
        getFreshMemory(key)?.let { cached ->
            return (cached as? List<*>)?.filterIsInstance<TmdbVideo>() ?: emptyList()
        }

        val body = request(path = "${type.path}/$id/videos", params = emptyMap())
        val parsed = body
            ?.let { runCatching { json.decodeFromString<VideoList>(it) }.getOrNull() }
            ?: return emptyList()
        val found = parseVideos(parsed.results)
        putMemory(key, found)
        return found
    }

    private fun parseVideos(results: List<VideoEntry>?): List<TmdbVideo> =
        results.orEmpty()
            .filter { it.site.equals("YouTube", ignoreCase = true) && it.key.isNotBlank() }
            // Official first, then trailers before teasers, then newest. A fan re-upload
            // at the top of the list looks like the app picked badly.
            .sortedWith(
                compareByDescending<VideoEntry> { it.official }
                    .thenByDescending { it.type.equals("Trailer", ignoreCase = true) }
                    .thenByDescending { it.publishedAt },
            )
            .map {
                TmdbVideo(
                    key = it.key,
                    name = it.name.ifBlank { it.type },
                    type = it.type,
                    official = it.official,
                    publishedAt = it.publishedAt,
                )
            }

    /**
     * Videos, availability, reviews, ratings and ids for one title.
     *
     * One request, not six: `append_to_response` folds every sub-endpoint into the same
     * payload for the same rate-limit cost, and the whole thing is ~66KB.
     *
     * Fetched only for a detail page, and separately from [lookupById], because none of it
     * is needed for a card in a rail - bundling them would request reviews for every poster
     * on the home screen.
     *
     * [country] selects the provider list and the age rating. TMDB carries 129 countries and
     * they differ substantially, so showing another region's would be actively misleading
     * about what the user can watch.
     */
    suspend fun extras(id: Int, type: TmdbType, country: String): TmdbExtras {
        val key = "extras:${type.path}:$id:$country"
        getFreshMemory(key)?.let { return it as? TmdbExtras ?: TmdbExtras() }

        val body = request(
            path = "${type.path}/$id",
            params = mapOf(
                "append_to_response" to
                    "videos,watch/providers,reviews,keywords,content_ratings," +
                    "release_dates,alternative_titles,external_ids,credits",
            ),
        )

        val extras = body
            ?.let { runCatching { json.decodeFromString<ExtrasResponse>(it) }.getOrNull() }
            ?.toExtras(country)
            ?: TmdbExtras()

        putMemory(key, extras)
        return extras
    }

    private fun ExtrasResponse.toExtras(country: String): TmdbExtras {
        val entry = watchProviders?.results?.get(country)

        val providers = buildList {
            entry?.flatrate?.forEach { add(it.toProvider(ProviderKind.STREAM)) }
            entry?.free?.forEach { add(it.toProvider(ProviderKind.FREE)) }
            entry?.ads?.forEach { add(it.toProvider(ProviderKind.FREE)) }
            entry?.rent?.forEach { add(it.toProvider(ProviderKind.RENT)) }
            entry?.buy?.forEach { add(it.toProvider(ProviderKind.BUY)) }
        }
            // The same service appears under several kinds - Netflix as both flatrate and
            // ads - and one logo per service is the useful presentation. The first wins,
            // and the build order above puts the most favourable kind first.
            .distinctBy { it.name }

        return TmdbExtras(
            videos = parseVideos(videos?.results),
            providers = providers,
            providerCountry = country,
            providerLink = entry?.link,
            reviews = reviews?.results.orEmpty()
                .filter { it.content.isNotBlank() }
                .map {
                    TmdbReview(
                        author = it.author.ifBlank { "Anonymous" },
                        content = it.content,
                        rating = it.authorDetails?.rating?.toInt(),
                        avatarUrl = it.authorDetails?.avatarPath?.let { path ->
                            // TMDB stores some avatars as a Gravatar URL with a leading
                            // slash, which would otherwise be joined onto the image host.
                            if (path.startsWith("/http")) path.removePrefix("/")
                            else image(path, AVATAR_SIZE)
                        },
                        createdAt = it.createdAt,
                    )
                },
            // Movies publish certifications under release_dates, series under
            // content_ratings, so both are read and whichever exists wins.
            //
            // Falls back to US when the user's country publishes none, which is common:
            // of three titles sampled against PH, only one had a local rating while all
            // three had a US one. A US rating is recognisable enough to be useful, and an
            // empty field tells the viewer nothing.
            certification = certificationFor(country).ifBlank { certificationFor(FALLBACK_CERT_COUNTRY) },
            keywords = (keywords?.results ?: keywords?.keywords).orEmpty()
                .mapNotNull { it.name.takeIf { n -> n.isNotBlank() } },
            alternativeTitles = alternativeTitles?.results.orEmpty()
                .mapNotNull { it.title.takeIf { t -> t.isNotBlank() } }
                .distinct(),
            tvdbId = externalIds?.tvdbId,
            wikidataId = externalIds?.wikidataId?.takeIf { it.isNotBlank() },
            nextEpisodeAirDate = nextEpisodeToAir?.airDate.orEmpty(),
            nextEpisodeNumber = nextEpisodeToAir?.episodeNumber ?: 0,
            directors = parseDirectors(),
            cast = parseCast(),
            voteCount = voteCount,
        )
    }

    private fun ExtrasResponse.parseDirectors(): List<TmdbPerson> {
        val crew = credits?.crew.orEmpty()
        val exactDirectors = crew
            .filter { it.job.equals("Director", ignoreCase = true) && it.name.isNotBlank() }
            .map {
                TmdbPerson(
                    id = it.id,
                    name = it.name.trim(),
                    role = "Director",
                    profileUrl = image(it.profilePath, PROFILE_SIZE),
                )
            }
        val creators = createdBy.orEmpty()
            .filter { it.name.isNotBlank() }
            .map {
                TmdbPerson(
                    id = it.id,
                    name = it.name.trim(),
                    role = "Creator",
                    profileUrl = image(it.profilePath, PROFILE_SIZE),
                )
            }
        val combined = buildList {
            addAll(exactDirectors)
            addAll(creators)
            if (isEmpty()) {
                crew
                    .filter {
                        it.name.isNotBlank() && (
                            it.job.equals("Series Director", ignoreCase = true) ||
                                it.job.equals("Showrunner", ignoreCase = true) ||
                                it.department.equals("Directing", ignoreCase = true)
                            )
                    }
                    .forEach {
                        add(
                            TmdbPerson(
                                id = it.id,
                                name = it.name.trim(),
                                role = it.job.ifBlank { "Directing" },
                                profileUrl = image(it.profilePath, PROFILE_SIZE),
                            ),
                        )
                    }
            }
        }
        return combined
            .distinctBy { if (it.id > 0) "id:${it.id}" else it.name.lowercase() }
            .take(6)
    }

    private fun ExtrasResponse.parseCast(): List<TmdbPerson> =
        credits?.cast.orEmpty()
            .filter { it.name.isNotBlank() }
            .sortedBy { it.order }
            .distinctBy { if (it.id > 0) "id:${it.id}" else it.name.lowercase() }
            .take(40)
            .map {
                TmdbPerson(
                    id = it.id,
                    name = it.name.trim(),
                    role = it.character.trim(),
                    profileUrl = image(it.profilePath, PROFILE_SIZE),
                )
            }

    /**
     * Fetches TMDB biography, personal metadata, and combined filmography for a person.
     *
     * When [personId] is absent (for example, a fallback credit parsed from an extension),
     * resolves the person via `/search/person` first.
     */
    suspend fun personDetails(personId: Int, name: String): TmdbPersonDetail? {
        if (apiKey.isBlank()) return null

        val cleanName = name.trim()
        val cacheKey = if (personId > 0) "person:id:$personId" else "person:name:${cleanName.lowercase()}"
        getFreshMemory(cacheKey)?.let {
            return if (it === MISS) null else it as? TmdbPersonDetail
        }

        val resolvedId = personId.takeIf { it > 0 }
            ?: cleanName.takeIf { it.isNotBlank() }?.let { searchPerson(it) }

        if (resolvedId == null || resolvedId <= 0) {
            putMemory(cacheKey, MISS)
            return null
        }

        val body = request(
            path = "person/$resolvedId",
            params = mapOf("append_to_response" to "combined_credits"),
        )
        val dto = body?.let {
            runCatching { json.decodeFromString<PersonDetailResponse>(it) }.getOrNull()
        }
        if (dto == null || dto.name.isBlank()) {
            putMemory(cacheKey, MISS)
            return null
        }

        val detail = dto.toPersonDetail()
        putMemory(cacheKey, detail)
        if (detail.id > 0) putMemory("person:id:${detail.id}", detail)
        return detail
    }

    private suspend fun searchPerson(name: String): Int? = request(
        path = "search/person",
        params = mapOf("query" to name, "include_adult" to "false"),
    )?.let { body ->
        val results = runCatching { json.decodeFromString<PersonSearchResponse>(body) }
            .getOrNull()
            ?.results
            ?.filter { it.id > 0 && it.name.isNotBlank() }
            ?: return@let null

        val exact = results.firstOrNull { it.name.equals(name, ignoreCase = true) }
        (exact ?: results.firstOrNull())?.id
    }

    private fun PersonDetailResponse.toPersonDetail(): TmdbPersonDetail {
        val castCredits = combinedCredits?.cast.orEmpty().mapNotNull { entry ->
            val title = entry.displayTitle.trim()
            if (entry.id <= 0 || title.isBlank()) return@mapNotNull null
            TmdbPersonCredit(
                tmdbId = entry.id,
                title = title,
                role = entry.character.trim(),
                posterUrl = image(entry.posterPath, POSTER_SIZE),
                backdropUrl = image(entry.backdropPath, CARD_BACKDROP_SIZE),
                year = entry.year,
                releaseDate = entry.isoDate,
                rating = entry.voteAverage,
                voteCount = entry.voteCount,
                isMovie = !entry.mediaType.equals("tv", ignoreCase = true),
                popularity = entry.popularity,
            )
        }
        val crewCredits = combinedCredits?.crew.orEmpty().mapNotNull { entry ->
            val title = entry.displayTitle.trim()
            if (entry.id <= 0 || title.isBlank()) return@mapNotNull null
            TmdbPersonCredit(
                tmdbId = entry.id,
                title = title,
                role = entry.job.ifBlank { entry.department }.trim(),
                posterUrl = image(entry.posterPath, POSTER_SIZE),
                backdropUrl = image(entry.backdropPath, CARD_BACKDROP_SIZE),
                year = entry.year,
                releaseDate = entry.isoDate,
                rating = entry.voteAverage,
                voteCount = entry.voteCount,
                isMovie = !entry.mediaType.equals("tv", ignoreCase = true),
                popularity = entry.popularity,
            )
        }
        return TmdbPersonDetail(
            id = id,
            name = name.trim(),
            biography = biography.orEmpty().trim(),
            knownForDepartment = knownForDepartment.orEmpty().trim(),
            birthday = birthday?.takeIf { it.isNotBlank() },
            deathday = deathday?.takeIf { it.isNotBlank() },
            placeOfBirth = placeOfBirth?.takeIf { it.isNotBlank() },
            profileUrl = image(profilePath, PROFILE_LARGE_SIZE),
            sourceLabel = "TMDB",
            credits = mergePersonCredits(
                cast = castCredits,
                crew = crewCredits,
                knownForDepartment = knownForDepartment.orEmpty(),
            ),
        )
    }

    /**
     * Fetches TMDB company profile + movies and TV shows produced by that studio.
     *
     * When [companyId] is absent (e.g. from older cached artwork), resolves it via
     * `/search/company` first.
     */
    suspend fun studioDetails(companyId: Int, name: String): TmdbStudioDetail? {
        if (apiKey.isBlank()) return null

        val cleanName = name.trim()
        val cacheKey = if (companyId > 0) "studio:id:$companyId" else "studio:name:${cleanName.lowercase()}"
        getFreshMemory(cacheKey)?.let {
            return if (it === MISS) null else it as? TmdbStudioDetail
        }

        val resolvedId = companyId.takeIf { it > 0 }
            ?: cleanName.takeIf { it.isNotBlank() }?.let { searchCompany(it) }

        if (resolvedId == null || resolvedId <= 0) {
            putMemory(cacheKey, MISS)
            return null
        }

        val detail = coroutineScope {
            val infoDeferred = async {
                request(path = "company/$resolvedId", params = emptyMap())
                    ?.let { runCatching { json.decodeFromString<CompanyDetailResponse>(it) }.getOrNull() }
            }
            val moviesP1 = async { fetchStudioCreditPage(resolvedId, TmdbType.MOVIE, page = 1) }
            val moviesP2 = async { fetchStudioCreditPage(resolvedId, TmdbType.MOVIE, page = 2) }
            val tvP1 = async { fetchStudioCreditPage(resolvedId, TmdbType.TV, page = 1) }
            val tvP2 = async { fetchStudioCreditPage(resolvedId, TmdbType.TV, page = 2) }

            val info = infoDeferred.await()
            val credits = sortStudioCredits(
                moviesP1.await() + moviesP2.await() + tvP1.await() + tvP2.await(),
            )
            val resolvedName = info?.name?.trim()?.takeIf { it.isNotBlank() } ?: cleanName
            if (resolvedName.isBlank() && credits.isEmpty()) return@coroutineScope null

            TmdbStudioDetail(
                id = info?.id?.takeIf { it > 0 } ?: resolvedId,
                name = resolvedName,
                description = info?.description.orEmpty().trim(),
                headquarters = info?.headquarters.orEmpty().trim(),
                originCountry = info?.originCountry.orEmpty().trim(),
                homepage = info?.homepage?.trim()?.takeIf { it.isNotBlank() },
                logoUrl = image(info?.logoPath, LOGO_SIZE),
                sourceLabel = "TMDB",
                credits = credits,
            )
        }

        if (detail == null) {
            putMemory(cacheKey, MISS)
            return null
        }
        putMemory(cacheKey, detail)
        if (detail.id > 0) putMemory("studio:id:${detail.id}", detail)
        return detail
    }

    private suspend fun searchCompany(name: String): Int? = request(
        path = "search/company",
        params = mapOf("query" to name, "page" to "1"),
    )?.let { body ->
        val results = runCatching { json.decodeFromString<CompanySearchResponse>(body) }
            .getOrNull()
            ?.results
            ?.filter { it.id > 0 && it.name.isNotBlank() }
            ?: return@let null

        val exact = results.firstOrNull { it.name.equals(name, ignoreCase = true) }
        (exact ?: results.firstOrNull())?.id
    }

    private suspend fun fetchStudioCreditPage(
        companyId: Int,
        type: TmdbType,
        page: Int,
    ): List<TmdbPersonCredit> {
        val body = request(
            path = "discover/${type.path}",
            params = mapOf(
                "with_companies" to companyId.toString(),
                "sort_by" to "popularity.desc",
                "include_adult" to "false",
                "page" to page.toString(),
            ),
        ) ?: return emptyList()
        val dto = runCatching { json.decodeFromString<CataloguePageResponse>(body) }.getOrNull()
            ?: return emptyList()
        return dto.results.orEmpty().mapNotNull { entry ->
            val title = (entry.title ?: entry.name).orEmpty().trim()
            if (entry.id <= 0 || title.isBlank()) return@mapNotNull null
            val isoDate = (entry.releaseDate ?: entry.firstAirDate)?.trim()?.takeIf { it.length >= 4 }
            TmdbPersonCredit(
                tmdbId = entry.id,
                title = title,
                role = "",
                posterUrl = image(entry.posterPath, POSTER_SIZE),
                backdropUrl = image(entry.backdropPath, CARD_BACKDROP_SIZE),
                year = isoDate?.take(4)?.takeIf { it.length == 4 },
                releaseDate = isoDate,
                rating = entry.voteAverage,
                voteCount = entry.voteCount,
                isMovie = type == TmdbType.MOVIE,
                popularity = entry.popularity,
            )
        }
    }

    /**
     * Searches TMDB for Movies, TV Shows, and People in parallel (for TMDB-exclusive search).
     */
    suspend fun searchMultiAndPeople(query: String): TmdbMultiSearchResult {
        val clean = query.trim()
        if (apiKey.isBlank() || clean.isEmpty()) return TmdbMultiSearchResult()
        val cacheKey = "cat:search-multi:${clean.lowercase()}"
        getFreshCatalogueMemory(cacheKey)?.let { return it as TmdbMultiSearchResult }

        val result = coroutineScope {
            val multiBody = async {
                request(
                    path = "search/multi",
                    params = mapOf(
                        "query" to clean,
                        "include_adult" to "false",
                        "page" to "1",
                    ),
                )
            }
            val personBody = async {
                request(
                    path = "search/person",
                    params = mapOf(
                        "query" to clean,
                        "include_adult" to "false",
                        "page" to "1",
                    ),
                )
            }
            parseTmdbMultiAndPeopleSearch(
                multiBody = multiBody.await(),
                personBody = personBody.await(),
                json = json,
            )
        }
        if (result.movies.isNotEmpty() || result.tv.isNotEmpty() || result.people.isNotEmpty()) {
            putMemory(cacheKey, result)
        }
        return result
    }

    // ------------------------------------------------- TMDB Exclusive Home

    /** Fetches `/trending/all/week` (TOP 10 & Spotlight pool). */
    suspend fun trendingAllWeek(page: Int = 1): List<TmdbCatalogueItem> =
        catalogueList("trending/all/week", mapOf("page" to page.toString()), defaultType = null)

    /** Fetches `/tv/on_the_air` ("Current & upcoming TV shows"). */
    suspend fun tvOnTheAir(page: Int = 1): List<TmdbCatalogueItem> =
        catalogueList("tv/on_the_air", mapOf("page" to page.toString()), defaultType = TmdbType.TV)

    /** Fetches `/movie/top_rated` ("Top rated movies"). */
    suspend fun movieTopRated(page: Int = 1): List<TmdbCatalogueItem> =
        catalogueList("movie/top_rated", mapOf("page" to page.toString()), defaultType = TmdbType.MOVIE)

    /** Fetches recently released movies + TV shows via TMDB `/discover`, interleaved. */
    suspend fun recentlyReleased(page: Int = 1): List<TmdbCatalogueItem> {
        if (apiKey.isBlank()) return emptyList()
        val key = "cat:recent:$page"
        @Suppress("UNCHECKED_CAST")
        getFreshCatalogueMemory(key)?.let { return it as List<TmdbCatalogueItem> }

        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val items = coroutineScope {
            val movies = async {
                fetchCataloguePage(
                    path = "discover/movie",
                    params = mapOf(
                        "page" to page.toString(),
                        "sort_by" to "primary_release_date.desc",
                        "vote_count.gte" to MIN_VOTES_FOR_RECENT_SORT,
                        "primary_release_date.lte" to today,
                    ),
                    defaultType = TmdbType.MOVIE,
                )
            }
            val tv = async {
                fetchCataloguePage(
                    path = "discover/tv",
                    params = mapOf(
                        "page" to page.toString(),
                        "sort_by" to "first_air_date.desc",
                        "vote_count.gte" to MIN_VOTES_FOR_RECENT_SORT,
                        "first_air_date.lte" to today,
                    ),
                    defaultType = TmdbType.TV,
                )
            }
            interleaveCatalogue(movies.await(), tv.await())
        }
        if (items.isNotEmpty()) putMemory(key, items)
        return items
    }

    /**
     * Fetches anime airing in [season] directly from TMDB `/discover/tv`
     * (`with_genres=16`, `with_original_language=ja`), sorted newest year first then popularity.
     */
    suspend fun animeThisSeason(season: TmdbAnimeSeason, page: Int = 1): List<TmdbCatalogueItem> {
        if (apiKey.isBlank()) return emptyList()
        val key = "cat:anime:${season.name}:${season.year}:$page"
        @Suppress("UNCHECKED_CAST")
        getFreshCatalogueMemory(key)?.let { return it as List<TmdbCatalogueItem> }

        val primary = fetchCataloguePage(
            path = "discover/tv",
            params = mapOf(
                "page" to page.toString(),
                "with_genres" to "16",
                "with_original_language" to "ja",
                "air_date.gte" to season.firstDay,
                "air_date.lte" to season.lastDay,
                "sort_by" to "popularity.desc",
            ),
            defaultType = TmdbType.TV,
        )
        val items = if (primary.size >= 8) {
            primary
        } else {
            val fallback = fetchCataloguePage(
                path = "discover/tv",
                params = mapOf(
                    "page" to page.toString(),
                    "with_genres" to "16",
                    "with_original_language" to "ja",
                    "sort_by" to "popularity.desc",
                ),
                defaultType = TmdbType.TV,
            )
            (primary + fallback).distinctBy { it.tmdbId to it.type }
        }.sortedByDescending { it.year ?: "" }

        if (items.isNotEmpty()) putMemory(key, items)
        return items
    }

    /** Fetches a single TMDB movie or TV item as a [TmdbCatalogueItem] by its numeric TMDB id. */
    suspend fun catalogueItemById(tmdbId: Int, type: TmdbType): TmdbCatalogueItem? {
        if (apiKey.isBlank() || tmdbId <= 0) return null
        val key = "cat:item:${type.path}:$tmdbId"
        getFreshCatalogueMemory(key)?.let { return it as TmdbCatalogueItem }
        val body = request("${type.path}/$tmdbId", emptyMap()) ?: return null
        val dto = runCatching { json.decodeFromString<CatalogueDetailDto>(body) }.getOrNull() ?: return null
        val title = (dto.title ?: dto.name).orEmpty().trim()
        if (title.isBlank()) return null
        val date = (dto.releaseDate ?: dto.firstAirDate)?.trim()
        val item = TmdbCatalogueItem(
            tmdbId = dto.id.takeIf { it > 0 } ?: tmdbId,
            type = type,
            title = title,
            posterPath = dto.posterPath?.takeIf { it.isNotBlank() },
            backdropPath = dto.backdropPath?.takeIf { it.isNotBlank() },
            overview = dto.overview.orEmpty().trim(),
            rating = dto.voteAverage,
            voteCount = dto.voteCount,
            year = date?.take(4)?.takeIf { it.length == 4 },
            genreIds = dto.genres.orEmpty().map { it.id },
        )
        putMemory(key, item)
        return item
    }

    /**
     * Resolves an upstream title (from AniList, Jikan/MAL, or Simkl) to its matching TMDB card,
     * preferring Animation genre and matching release year when available.
     */
    suspend fun searchCatalogueItem(
        titles: List<String>,
        year: Int?,
        isMovie: Boolean,
        preferAnimation: Boolean = false,
    ): TmdbCatalogueItem? {
        if (apiKey.isBlank()) return null
        val candidates = titles.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        if (candidates.isEmpty()) return null

        val primaryType = if (isMovie) TmdbType.MOVIE else TmdbType.TV
        val secondaryType = if (isMovie) TmdbType.TV else TmdbType.MOVIE
        val cacheKey = "cat:match:${primaryType.path}:${year ?: 0}:${preferAnimation}:${candidates.first().lowercase()}"
        getFreshCatalogueMemory(cacheKey)?.let { return it as TmdbCatalogueItem }

        suspend fun tryType(type: TmdbType, query: String): TmdbCatalogueItem? {
            val params = buildMap {
                put("query", query)
                put("page", "1")
                if (year != null && year > 1900) {
                    put(if (type == TmdbType.MOVIE) "year" else "first_air_date_year", year.toString())
                }
            }
            val list = fetchCataloguePage("search/${type.path}", params, defaultType = type)
            if (list.isEmpty()) return null
            if (preferAnimation) {
                list.firstOrNull { 16 in it.genreIds }?.let { return it }
            }
            return list.first()
        }

        var matched: TmdbCatalogueItem? = null
        for (q in candidates) {
            matched = tryType(primaryType, q)
            if (matched != null) break
        }
        if (matched == null && year != null) {
            // Retry without strict year constraint (anime seasons often bridge year boundaries on TMDB).
            for (q in candidates) {
                val list = fetchCataloguePage(
                    "search/${primaryType.path}",
                    mapOf("query" to q, "page" to "1"),
                    defaultType = primaryType,
                )
                matched = if (preferAnimation) {
                    list.firstOrNull { 16 in it.genreIds } ?: list.firstOrNull()
                } else {
                    list.firstOrNull()
                }
                if (matched != null) break
            }
        }
        if (matched == null) {
            matched = tryType(secondaryType, candidates.first())
        }
        if (matched != null) {
            putMemory(cacheKey, matched)
        }
        return matched
    }

    /** Resolves a free-text keyword, person, or production company name to its top TMDB id. */
    suspend fun searchDiscoverEntityId(endpoint: String, query: String): Int? {
        val clean = query.trim()
        if (apiKey.isBlank() || clean.isBlank()) return null
        val key = "cat:entity:$endpoint:${clean.lowercase()}"
        getFreshCatalogueMemory(key)?.let { return it as Int }
        val body = request("search/$endpoint", mapOf("query" to clean, "page" to "1")) ?: return null
        val id = runCatching { json.decodeFromString<SearchIdResponse>(body) }
            .getOrNull()
            ?.results
            ?.firstOrNull { it.id > 0 }
            ?.id
        if (id != null) putMemory(key, id)
        return id
    }

    /** TMDB-only Anime browse tabs (fallback / Newest). */
    suspend fun animeBrowse(tab: TmdbAnimeBrowseTab, page: Int = 1): List<TmdbCatalogueItem> {
        if (apiKey.isBlank()) return emptyList()
        return when (tab) {
            TmdbAnimeBrowseTab.Schedule -> emptyList()
            is TmdbAnimeBrowseTab.Season -> animeThisSeason(tab.resolve(), page = page)
            TmdbAnimeBrowseTab.Upcoming -> {
                val today = isoDateOffset(0)
                val key = "cat:anime:upcoming:$today:$page"
                @Suppress("UNCHECKED_CAST")
                getFreshCatalogueMemory(key)?.let { return it as List<TmdbCatalogueItem> }
                val items = fetchCataloguePage(
                    path = "discover/tv",
                    params = mapOf(
                        "page" to page.toString(),
                        "with_genres" to "16",
                        "with_original_language" to "ja",
                        "first_air_date.gte" to today,
                        "sort_by" to "popularity.desc",
                    ),
                    defaultType = TmdbType.TV,
                )
                if (items.isNotEmpty()) putMemory(key, items)
                items
            }
            TmdbAnimeBrowseTab.Popular -> {
                val key = "cat:anime:popular:$page"
                @Suppress("UNCHECKED_CAST")
                getFreshCatalogueMemory(key)?.let { return it as List<TmdbCatalogueItem> }
                val items = fetchCataloguePage(
                    path = "discover/tv",
                    params = mapOf(
                        "page" to page.toString(),
                        "with_genres" to "16",
                        "with_original_language" to "ja",
                        "sort_by" to "popularity.desc",
                    ),
                    defaultType = TmdbType.TV,
                )
                if (items.isNotEmpty()) putMemory(key, items)
                items
            }
            TmdbAnimeBrowseTab.TopRated -> {
                val key = "cat:anime:top-rated:$page"
                @Suppress("UNCHECKED_CAST")
                getFreshCatalogueMemory(key)?.let { return it as List<TmdbCatalogueItem> }
                val items = fetchCataloguePage(
                    path = "discover/tv",
                    params = mapOf(
                        "page" to page.toString(),
                        "with_genres" to "16",
                        "with_original_language" to "ja",
                        "sort_by" to "vote_average.desc",
                        "vote_count.gte" to MIN_VOTES_FOR_RATING_SORT,
                    ),
                    defaultType = TmdbType.TV,
                )
                if (items.isNotEmpty()) putMemory(key, items)
                items
            }
            TmdbAnimeBrowseTab.TopMovies -> {
                val key = "cat:anime:movies:$page"
                @Suppress("UNCHECKED_CAST")
                getFreshCatalogueMemory(key)?.let { return it as List<TmdbCatalogueItem> }
                val items = fetchCataloguePage(
                    path = "discover/movie",
                    params = mapOf(
                        "page" to page.toString(),
                        "with_genres" to "16",
                        "with_original_language" to "ja",
                        "sort_by" to "vote_average.desc",
                        "vote_count.gte" to MIN_VOTES_FOR_RATING_SORT,
                    ),
                    defaultType = TmdbType.MOVIE,
                )
                if (items.isNotEmpty()) putMemory(key, items)
                items
            }
            TmdbAnimeBrowseTab.Newest -> {
                val today = isoDateOffset(0)
                val key = "cat:anime:newest:$today:$page"
                @Suppress("UNCHECKED_CAST")
                getFreshCatalogueMemory(key)?.let { return it as List<TmdbCatalogueItem> }
                val items = fetchCataloguePage(
                    path = "discover/tv",
                    params = mapOf(
                        "page" to page.toString(),
                        "with_genres" to "16",
                        "with_original_language" to "ja",
                        "sort_by" to "first_air_date.desc",
                        "first_air_date.lte" to today,
                        "vote_count.gte" to MIN_VOTES_FOR_RECENT_SORT,
                    ),
                    defaultType = TmdbType.TV,
                )
                if (items.isNotEmpty()) putMemory(key, items)
                items
            }
        }
    }

    /** Full TMDB Discover & ready-made list query mirrored from WatchBox Desktop's Browse tab. */
    suspend fun discoverBrowse(
        filters: TmdbDiscoverFilters,
        page: Int = 1,
    ): List<TmdbCatalogueItem> {
        if (apiKey.isBlank()) return emptyList()
        val selectedList = TMDB_BROWSE_LISTS.getOrNull(filters.listIndex)
        if (selectedList != null && selectedList.key != TMDB_LIST_KEY_DISCOVER) {
            if (selectedList.key == TMDB_LIST_KEY_RECENT) {
                return recentlyReleased(page = page)
            }
            val path = selectedList.path ?: return emptyList()
            val key = "cat:list:${selectedList.key}:$page"
            @Suppress("UNCHECKED_CAST")
            getFreshCatalogueMemory(key)?.let { return it as List<TmdbCatalogueItem> }
            val items = fetchCataloguePage(
                path = path,
                params = mapOf("page" to page.toString()),
                defaultType = selectedList.defaultType,
            )
            if (items.isNotEmpty()) putMemory(key, items)
            return items
        }

        val today = isoDateOffset(0)
        val cacheKey = "cat:discover:${filters.hashCode()}:$today:$page"
        @Suppress("UNCHECKED_CAST")
        getFreshCatalogueMemory(cacheKey)?.let { return it as List<TmdbCatalogueItem> }

        // Resolve optional free-text Keyword / Person / Studio filters into TMDB numeric IDs in parallel.
        val (keywordId, personId, companyId) = coroutineScope {
            val kwJob = async { searchDiscoverEntityId("keyword", filters.keywordQuery) }
            val pJob = async { searchDiscoverEntityId("person", filters.personQuery) }
            val cJob = async { searchDiscoverEntityId("company", filters.companyQuery) }
            Triple(kwJob.await(), pJob.await(), cJob.await())
        }

        val items = when (filters.typeIndex) {
            TMDB_FILTER_TYPE_MOVIES -> fetchCataloguePage(
                path = "discover/movie",
                params = filters.buildDiscoverParams(
                    isMovie = true,
                    today = today,
                    page = page,
                    resolvedKeywordId = keywordId,
                    resolvedPersonId = personId,
                    resolvedCompanyId = companyId,
                ),
                defaultType = TmdbType.MOVIE,
            )
            TMDB_FILTER_TYPE_TV, TMDB_FILTER_TYPE_ANIMES -> fetchCataloguePage(
                path = "discover/tv",
                params = filters.buildDiscoverParams(
                    isMovie = false,
                    today = today,
                    page = page,
                    resolvedKeywordId = keywordId,
                    resolvedPersonId = personId,
                    resolvedCompanyId = companyId,
                ),
                defaultType = TmdbType.TV,
            )
            else -> coroutineScope {
                val movieJob = async {
                    fetchCataloguePage(
                        path = "discover/movie",
                        params = filters.buildDiscoverParams(
                            isMovie = true,
                            today = today,
                            page = page,
                            resolvedKeywordId = keywordId,
                            resolvedPersonId = personId,
                            resolvedCompanyId = companyId,
                        ),
                        defaultType = TmdbType.MOVIE,
                    )
                }
                val tvJob = async {
                    fetchCataloguePage(
                        path = "discover/tv",
                        params = filters.buildDiscoverParams(
                            isMovie = false,
                            today = today,
                            page = page,
                            resolvedKeywordId = keywordId,
                            resolvedPersonId = personId,
                            resolvedCompanyId = companyId,
                        ),
                        defaultType = TmdbType.TV,
                    )
                }
                interleaveCatalogue(movieJob.await(), tvJob.await())
            }
        }
        if (items.isNotEmpty()) putMemory(cacheKey, items)
        return items
    }

    /**
     * Popular-this-week titles on one streaming service ("Only on <service>"), movies + TV.
     *
     * Constrains release/airing dates to recent windows so classic catalog reruns do not crowd
     * out what is actually popular this week, while falling back to a wider recent window for
     * niche providers with smaller weekly slates.
     */
    suspend fun discoverByWatchProvider(
        providerId: String,
        region: String = "US",
        page: Int = 1,
    ): List<TmdbCatalogueItem> {
        if (apiKey.isBlank() || providerId.isBlank()) return emptyList()
        val cleanRegion = region.trim().uppercase().ifBlank { "US" }
        val key = "cat:provider:week:$providerId:$cleanRegion:$page"
        @Suppress("UNCHECKED_CAST")
        getFreshCatalogueMemory(key)?.let { return it as List<TmdbCatalogueItem> }

        val today = isoDateOffset(0)
        val items = coroutineScope {
            val movies = async {
                val fresh = fetchCataloguePage(
                    path = "discover/movie",
                    params = mapOf(
                        "page" to page.toString(),
                        "with_watch_providers" to providerId,
                        "watch_region" to cleanRegion,
                        "primary_release_date.gte" to isoDateOffset(-180),
                        "primary_release_date.lte" to today,
                        "sort_by" to "popularity.desc",
                    ),
                    defaultType = TmdbType.MOVIE,
                )
                if (fresh.size >= 8) fresh else {
                    val yearWindow = fetchCataloguePage(
                        path = "discover/movie",
                        params = mapOf(
                            "page" to page.toString(),
                            "with_watch_providers" to providerId,
                            "watch_region" to cleanRegion,
                            "primary_release_date.gte" to isoDateOffset(-365),
                            "primary_release_date.lte" to today,
                            "sort_by" to "popularity.desc",
                        ),
                        defaultType = TmdbType.MOVIE,
                    )
                    (fresh + yearWindow).distinctBy { it.tmdbId to it.type }
                }
            }
            val tv = async {
                val airingThisWeek = fetchCataloguePage(
                    path = "discover/tv",
                    params = mapOf(
                        "page" to page.toString(),
                        "with_watch_providers" to providerId,
                        "watch_region" to cleanRegion,
                        "air_date.gte" to isoDateOffset(-14),
                        "air_date.lte" to today,
                        "sort_by" to "popularity.desc",
                    ),
                    defaultType = TmdbType.TV,
                )
                if (airingThisWeek.size >= 8) airingThisWeek else {
                    val recentWindow = fetchCataloguePage(
                        path = "discover/tv",
                        params = mapOf(
                            "page" to page.toString(),
                            "with_watch_providers" to providerId,
                            "watch_region" to cleanRegion,
                            "air_date.gte" to isoDateOffset(-120),
                            "air_date.lte" to today,
                            "sort_by" to "popularity.desc",
                        ),
                        defaultType = TmdbType.TV,
                    )
                    (airingThisWeek + recentWindow).distinctBy { it.tmdbId to it.type }
                }
            }
            interleaveCatalogue(movies.await(), tv.await())
        }
        if (items.isNotEmpty()) putMemory(key, items)
        return items
    }

    /**
     * Popular-this-week TV series from one network ("Series from <network>").
     *
     * Prefers shows with episodes airing in the last 14 days, smoothly widening to 120 days
     * (and 365 days as a final fallback) so older finished series do not dominate the row.
     */
    suspend fun discoverByNetwork(networkId: String, page: Int = 1): List<TmdbCatalogueItem> {
        if (apiKey.isBlank() || networkId.isBlank()) return emptyList()
        val key = "cat:network:week:$networkId:$page"
        @Suppress("UNCHECKED_CAST")
        getFreshCatalogueMemory(key)?.let { return it as List<TmdbCatalogueItem> }

        val today = isoDateOffset(0)
        val weekly = fetchCataloguePage(
            path = "discover/tv",
            params = mapOf(
                "page" to page.toString(),
                "with_networks" to networkId,
                "air_date.gte" to isoDateOffset(-14),
                "air_date.lte" to today,
                "sort_by" to "popularity.desc",
            ),
            defaultType = TmdbType.TV,
        )
        val items = if (weekly.size >= 10) {
            weekly
        } else {
            val recent = fetchCataloguePage(
                path = "discover/tv",
                params = mapOf(
                    "page" to page.toString(),
                    "with_networks" to networkId,
                    "air_date.gte" to isoDateOffset(-120),
                    "air_date.lte" to today,
                    "sort_by" to "popularity.desc",
                ),
                defaultType = TmdbType.TV,
            )
            val merged = (weekly + recent).distinctBy { it.tmdbId to it.type }
            if (merged.size >= 8) {
                merged
            } else {
                val annual = fetchCataloguePage(
                    path = "discover/tv",
                    params = mapOf(
                        "page" to page.toString(),
                        "with_networks" to networkId,
                        "air_date.gte" to isoDateOffset(-365),
                        "air_date.lte" to today,
                        "sort_by" to "popularity.desc",
                    ),
                    defaultType = TmdbType.TV,
                )
                (merged + annual).distinctBy { it.tmdbId to it.type }
            }
        }
        if (items.isNotEmpty()) putMemory(key, items)
        return items
    }

    /** Popular titles in one genre tile ("Popular Genres"). */
    suspend fun discoverByGenre(genre: TmdbGenreTile, page: Int = 1): List<TmdbCatalogueItem> {
        if (apiKey.isBlank()) return emptyList()
        val key = "cat:genre:${genre.name}:$page"
        @Suppress("UNCHECKED_CAST")
        getFreshCatalogueMemory(key)?.let { return it as List<TmdbCatalogueItem> }

        val items = coroutineScope {
            val movieJob = genre.movieGenreId?.let { id ->
                async {
                    fetchCataloguePage(
                        path = "discover/movie",
                        params = mapOf(
                            "page" to page.toString(),
                            "with_genres" to id.toString(),
                            "sort_by" to "popularity.desc",
                        ),
                        defaultType = TmdbType.MOVIE,
                    )
                }
            }
            val tvJob = genre.tvGenreId?.let { id ->
                async {
                    fetchCataloguePage(
                        path = "discover/tv",
                        params = mapOf(
                            "page" to page.toString(),
                            "with_genres" to id.toString(),
                            "sort_by" to "popularity.desc",
                        ),
                        defaultType = TmdbType.TV,
                    )
                }
            }
            interleaveCatalogue(movieJob?.await().orEmpty(), tvJob?.await().orEmpty())
        }
        if (items.isNotEmpty()) putMemory(key, items)
        return items
    }

    /**
     * Fetches country-scoped trending/popular movies & TV shows for [countryCode] and [window].
     *
     * TMDB's `/trending` endpoint is global, so regional trending combines country-scoped
     * `/movie/now_playing?region=` and `/discover/{movie|tv}?watch_region=` queries with
     * window-appropriate release/airing spans for Daily, Weekly, and Monthly views.
     */
    suspend fun trendingByCountry(
        countryCode: String,
        window: TrendingWindow,
        page: Int = 1,
    ): List<TmdbCatalogueItem> {
        if (apiKey.isBlank()) return emptyList()
        val cc = countryCode.trim().uppercase(Locale.US).takeIf { it.length == 2 } ?: "US"
        val key = "cat:country:$cc:${window.name}:$page"
        @Suppress("UNCHECKED_CAST")
        getFreshCatalogueMemory(key)?.let { return it as List<TmdbCatalogueItem> }

        val today = isoDateOffset(0)
        val monetization = "flatrate|free|ads|rent|buy"

        val items = coroutineScope {
            when (window) {
                TrendingWindow.DAILY -> {
                    val movies = async {
                        val nowPlaying = fetchCataloguePage(
                            path = "movie/now_playing",
                            params = mapOf("page" to page.toString(), "region" to cc),
                            defaultType = TmdbType.MOVIE,
                        )
                        if (nowPlaying.size >= 8) nowPlaying else {
                            val recent = fetchCataloguePage(
                                path = "discover/movie",
                                params = mapOf(
                                    "page" to page.toString(),
                                    "watch_region" to cc,
                                    "region" to cc,
                                    "with_watch_monetization_types" to monetization,
                                    "primary_release_date.gte" to isoDateOffset(-30),
                                    "primary_release_date.lte" to today,
                                    "sort_by" to "popularity.desc",
                                ),
                                defaultType = TmdbType.MOVIE,
                            )
                            (nowPlaying + recent).distinctBy { it.tmdbId to it.type }
                        }
                    }
                    val tv = async {
                        val airingNow = fetchCataloguePage(
                            path = "discover/tv",
                            params = mapOf(
                                "page" to page.toString(),
                                "watch_region" to cc,
                                "with_watch_monetization_types" to monetization,
                                "air_date.gte" to isoDateOffset(-3),
                                "air_date.lte" to today,
                                "sort_by" to "popularity.desc",
                            ),
                            defaultType = TmdbType.TV,
                        )
                        if (airingNow.size >= 8) airingNow else {
                            val airingRecent = fetchCataloguePage(
                                path = "discover/tv",
                                params = mapOf(
                                    "page" to page.toString(),
                                    "watch_region" to cc,
                                    "with_watch_monetization_types" to monetization,
                                    "air_date.gte" to isoDateOffset(-14),
                                    "air_date.lte" to today,
                                    "sort_by" to "popularity.desc",
                                ),
                                defaultType = TmdbType.TV,
                            )
                            (airingNow + airingRecent).distinctBy { it.tmdbId to it.type }
                        }
                    }
                    interleaveCatalogue(movies.await(), tv.await())
                }

                TrendingWindow.WEEKLY -> {
                    val movies = async {
                        fetchCataloguePage(
                            path = "discover/movie",
                            params = mapOf(
                                "page" to page.toString(),
                                "watch_region" to cc,
                                "region" to cc,
                                "with_watch_monetization_types" to monetization,
                                "sort_by" to "popularity.desc",
                            ),
                            defaultType = TmdbType.MOVIE,
                        )
                    }
                    val tv = async {
                        fetchCataloguePage(
                            path = "discover/tv",
                            params = mapOf(
                                "page" to page.toString(),
                                "watch_region" to cc,
                                "with_watch_monetization_types" to monetization,
                                "sort_by" to "popularity.desc",
                            ),
                            defaultType = TmdbType.TV,
                        )
                    }
                    interleaveCatalogue(movies.await(), tv.await())
                }

                TrendingWindow.MONTHLY -> {
                    val movies = async {
                        val recentMonth = fetchCataloguePage(
                            path = "discover/movie",
                            params = mapOf(
                                "page" to page.toString(),
                                "watch_region" to cc,
                                "region" to cc,
                                "with_watch_monetization_types" to monetization,
                                "primary_release_date.gte" to isoDateOffset(-60),
                                "primary_release_date.lte" to today,
                                "sort_by" to "popularity.desc",
                            ),
                            defaultType = TmdbType.MOVIE,
                        )
                        if (recentMonth.size >= 8) recentMonth else {
                            val broader = fetchCataloguePage(
                                path = "discover/movie",
                                params = mapOf(
                                    "page" to page.toString(),
                                    "watch_region" to cc,
                                    "region" to cc,
                                    "with_watch_monetization_types" to monetization,
                                    "primary_release_date.gte" to isoDateOffset(-180),
                                    "primary_release_date.lte" to today,
                                    "sort_by" to "vote_count.desc",
                                ),
                                defaultType = TmdbType.MOVIE,
                            )
                            (recentMonth + broader).distinctBy { it.tmdbId to it.type }
                        }
                    }
                    val tv = async {
                        fetchCataloguePage(
                            path = "discover/tv",
                            params = mapOf(
                                "page" to page.toString(),
                                "watch_region" to cc,
                                "with_watch_monetization_types" to monetization,
                                "air_date.gte" to isoDateOffset(-30),
                                "air_date.lte" to today,
                                "sort_by" to "popularity.desc",
                            ),
                            defaultType = TmdbType.TV,
                        )
                    }
                    interleaveCatalogue(movies.await(), tv.await())
                }
            }
        }

        if (items.isNotEmpty()) putMemory(key, items)
        return items
    }

    private fun isoDateOffset(daysOffset: Int): String {
        val cal = java.util.Calendar.getInstance()
        cal.add(java.util.Calendar.DAY_OF_YEAR, daysOffset)
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
    }

    /** Fetches just the transparent TMDB title logo URL for a movie or TV show (cached). */
    suspend fun titleLogo(tmdbId: Int, type: TmdbType, size: String = LOGO_SIZE): String? {
        if (apiKey.isBlank() || tmdbId <= 0) return null
        val key = "logo:${type.path}:$tmdbId:$artworkLanguage"
        getFreshMemory(key)?.let {
            return if (it === MISS) null else it as? String
        }
        val body = request(
            path = "${type.path}/$tmdbId/images",
            params = mapOf("include_image_language" to imageLanguageParam()),
        )
        val logoPath = body
            ?.let { runCatching { json.decodeFromString<Images>(it) }.getOrNull() }
            ?.logos
            .orEmpty()
            .map { ArtworkCandidate(it.filePath, it.iso6391, it.voteAverage) }
            .let { pickArtworkByLanguage(it, artworkLanguage) }

        val resolved = image(logoPath, size)
        putMemory(key, resolved ?: MISS)
        return resolved
    }

    /**
     * Fetches TMDB wordmark/icon logos for every streaming service and TV network tile,
     * mirroring WatchBox Desktop's `mark_paths` lookup.
     */
    suspend fun fetchMarkLogos(): Map<String, TmdbMarkLogo> {
        if (apiKey.isBlank()) return emptyMap()
        val cacheKey = "cat:mark-logos"
        @Suppress("UNCHECKED_CAST")
        getFreshMemory(cacheKey)?.let { return it as Map<String, TmdbMarkLogo> }

        val resolved = coroutineScope {
            val serviceWordmarks = TMDB_WATCH_PROVIDERS.mapNotNull { provider ->
                val target = when (val src = provider.markSource) {
                    is TmdbMarkSource.Network -> "network/${src.id}"
                    is TmdbMarkSource.Company -> "company/${src.id}"
                    TmdbMarkSource.Icon -> null
                } ?: return@mapNotNull null
                async {
                    val body = request(target, emptyMap())
                    val path = body
                        ?.let { runCatching { json.decodeFromString<MarkLogoResponse>(it) }.getOrNull() }
                        ?.logoPath
                    image(path, STUDIO_LOGO_SIZE)?.let { "service:${provider.id}" to TmdbMarkLogo(it, isIcon = false) }
                }
            }

            val networkWordmarks = TMDB_NETWORKS.map { network ->
                async {
                    val body = request("network/${network.id}", emptyMap())
                    val path = body
                        ?.let { runCatching { json.decodeFromString<MarkLogoResponse>(it) }.getOrNull() }
                        ?.logoPath
                    image(path, STUDIO_LOGO_SIZE)?.let { "network:${network.id}" to TmdbMarkLogo(it, isIcon = false) }
                }
            }

            val saBrandWordmarks = SA_BRAND_MARK_SOURCES.entries.mapNotNull { (saId, src) ->
                val target = when (src) {
                    is TmdbMarkSource.Network -> "network/${src.id}"
                    is TmdbMarkSource.Company -> "company/${src.id}"
                    TmdbMarkSource.Icon -> null
                } ?: return@mapNotNull null
                async {
                    val body = request(target, emptyMap())
                    val path = body
                        ?.let { runCatching { json.decodeFromString<MarkLogoResponse>(it) }.getOrNull() }
                        ?.logoPath
                    image(path, STUDIO_LOGO_SIZE)?.let { "sa:$saId" to TmdbMarkLogo(it, isIcon = false) }
                }
            }

            val providerIcons = listOf("tv", "movie").map { kind ->
                async {
                    val body = request("watch/providers/$kind", mapOf("watch_region" to "US"))
                    body?.let { runCatching { json.decodeFromString<WatchProviderCatalogResponse>(it) }.getOrNull() }
                        ?.results
                        .orEmpty()
                }
            }

            val out = LinkedHashMap<String, TmdbMarkLogo>()
            (serviceWordmarks + networkWordmarks + saBrandWordmarks).awaitAll().filterNotNull().forEach { (k, v) ->
                out[k] = v
            }
            val validServiceIds = TMDB_WATCH_PROVIDERS.map { it.id }.toSet()
            providerIcons.awaitAll().flatten().forEach { dto ->
                val id = dto.providerId.toString()
                if (id in validServiceIds && "service:$id" !in out) {
                    image(dto.logoPath, PROVIDER_LOGO_SIZE)?.let { url ->
                        out["service:$id"] = TmdbMarkLogo(url, isIcon = true)
                    }
                }
                tmdbProviderToStreamingAvailabilityService(id)?.let { saId ->
                    if ("sa:$saId" !in out) {
                        image(dto.logoPath, PROVIDER_LOGO_SIZE)?.let { url ->
                            out["sa:$saId"] = TmdbMarkLogo(url, isIcon = true)
                        }
                    }
                }
            }
            out
        }

        if (resolved.isNotEmpty()) putMemory(cacheKey, resolved)
        return resolved
    }

    private fun getFreshCatalogueMemory(key: String): Any? {
        val entry = cache[key] ?: return null
        if (System.currentTimeMillis() - entry.savedAtMs >= CATALOGUE_CACHE_MILLIS) {
            cache.remove(key, entry)
            return null
        }
        return entry.value
    }

    private suspend fun catalogueList(
        path: String,
        params: Map<String, String>,
        defaultType: TmdbType?,
    ): List<TmdbCatalogueItem> {
        if (apiKey.isBlank()) return emptyList()
        val key = "cat:$path:${params.entries.sortedBy { it.key }.joinToString("&") { "${it.key}=${it.value}" }}"
        @Suppress("UNCHECKED_CAST")
        getFreshCatalogueMemory(key)?.let { return it as List<TmdbCatalogueItem> }

        val items = fetchCataloguePage(path, params, defaultType)
        if (items.isNotEmpty()) putMemory(key, items)
        return items
    }

    private suspend fun fetchCataloguePage(
        path: String,
        params: Map<String, String>,
        defaultType: TmdbType?,
    ): List<TmdbCatalogueItem> {
        val body = request(path, params) ?: return emptyList()
        val dto = runCatching { json.decodeFromString<CataloguePageResponse>(body) }.getOrNull()
            ?: return emptyList()
        return dto.results.orEmpty().mapNotNull { entry ->
            if (entry.id <= 0) return@mapNotNull null
            if (entry.mediaType.equals("person", ignoreCase = true)) return@mapNotNull null
            val type = when (entry.mediaType?.lowercase()) {
                "movie" -> TmdbType.MOVIE
                "tv" -> TmdbType.TV
                else -> defaultType ?: if (entry.title != null) TmdbType.MOVIE else TmdbType.TV
            }
            val title = (entry.title ?: entry.name).orEmpty().trim()
            if (title.isBlank()) return@mapNotNull null
            val date = (entry.releaseDate ?: entry.firstAirDate)?.trim()
            TmdbCatalogueItem(
                tmdbId = entry.id,
                type = type,
                title = title,
                posterPath = entry.posterPath?.takeIf { it.isNotBlank() },
                backdropPath = entry.backdropPath?.takeIf { it.isNotBlank() },
                overview = entry.overview.orEmpty().trim(),
                rating = entry.voteAverage,
                voteCount = entry.voteCount,
                year = date?.take(4)?.takeIf { it.length == 4 },
                genreIds = entry.genreIds.orEmpty(),
            )
        }
    }

    private fun ExtrasResponse.certificationFor(country: String): String =
        contentRatings?.results
            ?.firstOrNull { it.country.equals(country, ignoreCase = true) }
            ?.rating
            ?.takeIf { it.isNotBlank() }
            ?: releaseDates?.results
                ?.firstOrNull { it.country.equals(country, ignoreCase = true) }
                ?.releaseDates
                ?.firstNotNullOfOrNull { it.certification?.takeIf { c -> c.isNotBlank() } }
                .orEmpty()

    private fun ProviderEntry.toProvider(kind: ProviderKind) = TmdbProvider(
        name = providerName,
        logoUrl = image(logoPath, PROVIDER_LOGO_SIZE),
        kind = kind,
    )

    private suspend fun request(path: String, params: Map<String, String>): String? {
        val query = (params + ("api_key" to apiKey) + ("language" to "en-US"))
            .entries
            .joinToString("&") { (k, v) -> "$k=${v.urlEncoded()}" }

        return runCatching {
            val response = client.get("$BASE/$path?$query")
            if (response.status.isSuccess()) response.bodyAsText() else null
        }.onFailure {
            // Enrichment is optional, so a failure degrades artwork rather than
            // breaking the screen; still worth a breadcrumb.
            android.util.Log.w(TAG, "GET $path failed: ${it::class.java.simpleName}")
        }.getOrNull()
    }

    /**
     * The `include_image_language` value: the chosen language, English, and neutral.
     *
     * Deduplicated, so choosing English does not ask for it twice - TMDB accepts that but
     * it makes the request look wrong to anyone reading it.
     */
    private fun imageLanguageParam(): String =
        listOf(artworkLanguage, "en", "null").distinct().joinToString(",")

    private fun image(path: String?, size: String): String? =
        path?.takeIf { it.isNotBlank() }?.let { "$IMAGE_BASE/$size$it" }

    companion object {
        private const val TAG = "WbTmdb"
        private const val BASE = "https://api.themoviedb.org/3"
        private const val IMAGE_BASE = "https://image.tmdb.org/t/p"
        private const val CATALOGUE_CACHE_MILLIS = 30L * 60L * 1000L

        private const val BACKDROP_SIZE = "w1280"

        /**
         * Backdrop size for a full-bleed hero.
         *
         * TMDB's backdrop transforms stop at w1280, which is *below* a 1080p panel and
         * far below a 4K one - so the TV home's full-screen hero was upscaling every
         * backdrop and the softness is obvious at that size. `original` is the only
         * option above w1280.
         *
         * Deliberately a separate field rather than raising [BACKDROP_SIZE]: the phone
         * hero and the detail pages draw the same image at a fraction of the size, and
         * an original-resolution asset is several times the bytes for no visible gain
         * there. Building the URL costs nothing until something actually loads it.
         */
        private const val HERO_BACKDROP_SIZE = "original"

        /**
         * Backdrop size for landscape cards.
         *
         * The full-bleed hero backdrop is w1280, but a card is a fraction of the
         * screen: serving w1280 per card would download roughly ten times the pixels
         * actually drawn, for a whole row at once.
         */
        private const val CARD_BACKDROP_SIZE = "w780"
        private const val POSTER_SIZE = "w500"
        private const val LOGO_SIZE = "w500"

        /** Provider logos render as small square chips. */
        private const val PROVIDER_LOGO_SIZE = "w92"

        /** Where to look for an age rating when the user's own country publishes none. */
        private const val FALLBACK_CERT_COUNTRY = "US"

        /** Review avatars, shown at about 32dp. */
        private const val AVATAR_SIZE = "w45"

        /** Cast & director portrait circles on the detail page and full-cast sheet. */
        private const val PROFILE_SIZE = "w185"

        /** High-resolution portrait on the person detail screen. */
        private const val PROFILE_LARGE_SIZE = "h632"

        /**
         * Studio logos are small on screen, so a small transform is enough.
         *
         * `w185` rather than `original`: these render at roughly 20dp tall in a row of
         * several, and the full-size asset would be a needless download per studio.
         */
        private const val STUDIO_LOGO_SIZE = "w185"
        private const val STILL_SIZE = "w300"

        /** Marks a negative result so a miss is not retried on every scroll. */
        private val MISS = Any()

        /**
         * Strips the decorations extensions add to titles.
         *
         * Order matters: bracketed tags go first so a "[Dub]" suffix cannot
         * survive as stray punctuation, and the trailing-year strip runs last
         * because a year is only noise once the rest is gone.
         */
        fun cleanTitle(raw: String): String = raw
            .replace(Regex("""[\[(]\s*(dub|sub|subbed|dubbed|uncensored|raw)\s*[\])]""", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("""\[[^]]*]"""), " ")
            .replace(Regex("""\bseason\s*\d+\b""", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("""\bs\d{1,2}\b""", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("""\bpart\s*\d+\b""", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("""\b(2nd|3rd|\d+th)\s+season\b""", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("""\bfinal\s+season\b""", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("""第\s*\d+\s*季"""), " ")
            .replace(Regex("""\(\s*(19|20)\d{2}\s*\)"""), " ")
            .replace(Regex("""\s{2,}"""), " ")
            .trim()
            .trim('-', ':', '·', '–')
            .trim()

        /**
         * Collapses a title to letters and digits for comparison.
         *
         * Deleting separators rather than replacing them with spaces is deliberate:
         * it makes `Re:ZERO`, `Re Zero` and `RE-ZERO` identical, which is exactly the
         * class of difference that separates a source's title from TMDB's.
         *
         * Non-Latin titles collapse to an empty string. Callers must treat that as
         * "cannot verify" rather than "no match", or every Japanese-titled entry would
         * be rejected.
         */
        fun normaliseTitle(raw: String): String =
            raw.lowercase().replace(Regex("""[^a-z0-9]"""), "")

        /**
         * A normalised tail that marks a sequel rather than a different show.
         *
         * Anchored, so the whole remainder must be a season marker. This is what stops
         * a prefix match from claiming an unrelated title: searching "Monster" must not
         * accept "Monster Musume", but must still accept "Monster Season 2".
         *
         * Adapted from Zangetsu's `_seasonSuffix`, with Roman numerals extended past
         * VI and an `s2` short form added - both appear in extension titles that
         * Zangetsu never sees, because it does not read from Aniyomi sources.
         */
        private val SEASON_SUFFIX = Regex(
            """^(season\d*|\d+(st|nd|rd|th)?season|s\d{1,2}|\d{1,2}|""" +
                """ii|iii|iv|v|vi|vii|viii|ix|x|part\d*|cour\d*|final(season)?)$""",
        )

        /**
         * True when [candidate] is the title [wanted] asked for.
         *
         * Accepts an exact normalised match, or [wanted] plus a season marker - TMDB
         * indexes a sequel as "<base> Season 2" where a source often says just the
         * base name.
         *
         * Rejects a bare prefix otherwise. That asymmetry is the whole point: a
         * substring test would match "Monster" to "Monster Musume", and a wrong id is
         * never reconsidered once cached, so a false accept is worse than a miss.
         */
        fun titleMatches(wanted: String, candidate: String): Boolean {
            val want = normaliseTitle(wanted)
            val cand = normaliseTitle(candidate)
            if (want.isEmpty() || cand.isEmpty()) return false
            if (want == cand) return true
            if (!cand.startsWith(want)) return false
            return SEASON_SUFFIX.matches(cand.substring(want.length))
        }

        /**
         * Reads a TMDB id out of a source entry URL, or null.
         *
         * TMDB front-end extensions build their URLs straight from the id, so the
         * exact answer is already in hand and a title search is pure loss. The
         * `/movie/` or `/tv/` segment also states the media type, which otherwise
         * has to be inferred from the episode count.
         *
         * Deliberately strict. This runs against every source, and a loose match
         * would read an unrelated path number as a TMDB id and confidently attach
         * the wrong artwork - worse than the fuzzy title search it replaces,
         * because a wrong id is never reconsidered. So the segment must be the
         * whole path, optionally followed by a query or fragment: `/movie/123`
         * matches, `/anime/movie/123` and `/movie/123/season/2` do not.
         */
        fun parseTmdbRef(url: String): Pair<Int, TmdbType>? {
            val match = TMDB_URL.find(url.trim()) ?: return null
            val type = when (match.groupValues[1].lowercase()) {
                "movie" -> TmdbType.MOVIE
                "tv" -> TmdbType.TV
                else -> return null
            }
            // toIntOrNull rejects anything that would overflow, rather than
            // truncating it into a valid-looking id for an unrelated entry.
            val id = match.groupValues[2].toIntOrNull()?.takeIf { it > 0 } ?: return null
            return id to type
        }

        /** `/movie/123`, `/tv/456`, with an optional leading host and trailing query. */
        private val TMDB_URL = Regex(
            """^(?:https?://[^/]+)?/(movie|tv)/(\d+)/?(?:[?#].*)?$""",
            RegexOption.IGNORE_CASE,
        )
    }
}

@Serializable
enum class TmdbType(val path: String) {
    MOVIE("movie"),
    TV("tv"),
}

/**
 * One studio credited on a title.
 *
 * [logoUrl] is null for studios TMDB has no logo for, which is common for smaller
 * ones - the name is always usable, the logo is not.
 */
@Serializable
data class TmdbStudio(
    val name: String,
    val logoUrl: String?,
    val id: Int = 0,
)

/** Artwork and metadata merged onto an extension entry. */
@Serializable
data class TmdbArtwork(
    val tmdbId: Int,
    val type: TmdbType,
    val title: String,
    /**
     * IMDb id, when TMDB has one. Null is common for obscure titles.
     *
     * Carried because subtitle providers index by IMDb rather than TMDB, and this lookup is
     * the only point where the app sees both.
     */
    val imdbId: String? = null,
    val backdropUrl: String?,
    /** The same backdrop at full resolution, for a full-bleed hero. */
    val heroBackdropUrl: String?,
    /** The same backdrop at card size. */
    val cardBackdropUrl: String?,
    val posterUrl: String?,
    /** Full-resolution (`original`) poster for full-screen portrait heroes. */
    val hdPosterUrl: String? = null,
    val logoUrl: String?,
    val overview: String,
    val year: String?,
    val rating: Double,
    val ratingCount: Int = 0,
    val genres: List<String>,
    val seasonCount: Int,
    /**
     * A textless portrait poster, for a portrait hero. Null when TMDB has none.
     *
     * Separate from [posterUrl], which is the one-per-title default and usually carries a
     * title treatment - fine on a small card, wrong behind a logo the app draws itself.
     */
    val heroPosterUrl: String? = null,
    /** Credited studios, most significant first. Empty when TMDB listed none. */
    val studios: List<TmdbStudio> = emptyList(),
) {
    /**
     * Full-resolution (`original`) poster URL, upgrading cached `w500` URLs from disk caches
     * written before [hdPosterUrl] was added.
     */
    fun resolvedHdPosterUrl(): String? =
        hdPosterUrl ?: posterUrl?.replace("/w500/", "/original/")
}

/**
 * A TMDB-recommended title.
 *
 * Deliberately not an [space.nicart.watchbox.domain.AnimeCard]: it has no source
 * URL yet and is therefore not playable until matched to an extension entry.
 */
data class TmdbSuggestion(
    val tmdbId: Int,
    val title: String,
    val posterUrl: String?,
    val backdropUrl: String?,
    val year: String?,
    val isMovie: Boolean,
)

@Serializable
data class TmdbEpisodeArt(
    val number: Int,
    val name: String,
    val overview: String,
    val stillUrl: String?,
    val airDate: String?,
    val rating: Double,
    val runtimeMinutes: Int?,
)

@Serializable
private data class CachedTmdbArtwork(
    val savedAtMs: Long,
    val artwork: TmdbArtwork,
)

@Serializable
private data class CachedTmdbStills(
    val savedAtMs: Long,
    val stills: List<TmdbEpisodeArt>,
)

// ---------------------------------------------------------------- wire format

@Serializable
private data class SearchResponse(val results: List<SearchResult>? = null)

@Serializable
private data class SearchResult(
    val id: Int = 0,
    /** Movies use `title`, series use `name`; only one is ever populated. */
    val name: String? = null,
    val title: String? = null,
) {
    val displayTitle: String get() = title ?: name ?: ""
}

@Serializable
private data class DetailsResponse(
    val id: Int = 0,
    val name: String? = null,
    val title: String? = null,
    val overview: String? = null,
    @SerialName("backdrop_path") val backdropPath: String? = null,
    @SerialName("poster_path") val posterPath: String? = null,
    @SerialName("vote_average") val voteAverage: Double = 0.0,
    @SerialName("vote_count") val voteCount: Int = 0,
    @SerialName("first_air_date") val firstAirDate: String? = null,
    @SerialName("release_date") val releaseDate: String? = null,
    @SerialName("number_of_seasons") val numberOfSeasons: Int = 0,
    val genres: List<Genre>? = null,
    val images: Images? = null,
    /**
     * Studios, in TMDB's own order - which puts the animation studio first.
     *
     * `networks` is deliberately ignored. For an anime series it lists every regional
     * broadcaster that carried it: Jujutsu Kaisen reports 6 companies and 34 networks,
     * almost all of them local Japanese stations, which is noise rather than
     * information.
     */
    @SerialName("production_companies") val productionCompanies: List<Company>? = null,
    /** Present on movies at the top level. TV series carry it under external_ids only. */
    @SerialName("imdb_id") val imdbId: String? = null,
    @SerialName("external_ids") val externalIds: ExternalIds? = null,
) {
    val displayTitle: String get() = name ?: title ?: ""

    /**
     * The IMDb id, from wherever this response happens to carry it.
     *
     * Movies expose `imdb_id` at the top level; TV series only inside `external_ids`. Blanks
     * are treated as absent because TMDB returns an empty string rather than null for titles
     * it has no IMDb match for.
     */
    val resolvedImdbId: String?
        get() = (imdbId ?: externalIds?.imdbId)?.takeIf { it.isNotBlank() }

    val year: String? get() = (firstAirDate ?: releaseDate)
        ?.take(4)
        ?.takeIf { it.length == 4 }

    /**
     * Prefers an English logo, then a language-neutral one, then anything.
     * Language-neutral entries are usually the clean text-free marks, which is
     * what the hero wants.
     *
     * Raster only. TMDB serves some logos as SVG - The Mentalist's first three English
     * entries are `.svg` - and Coil has no SVG decoder registered, so those fail to
     * decode and the hero silently falls back to plain text. The failure is invisible:
     * the request succeeds with `content-type: image/svg+xml` and nothing reports an
     * error.
     *
     * Filtering rather than adding `coil-svg`: an SVG logo is a minority case (1 in 12
     * across a sample of popular titles) and every one of those titles also ships a
     * raster version, so the dependency would buy nothing this does not.
     */
    /**
     * A language-neutral poster, if TMDB has one.
     *
     * These are the textless prints - artwork with no title treatment burnt in - which is
     * what a portrait hero wants: the app draws the logo itself, so a poster carrying its
     * own title renders the name twice, often in a different typeface.
     *
     * Ordered by TMDB's own vote average, since the neutral set includes both official
     * key art and fan uploads and the votes separate them better than upload order does.
     *
     * Null when TMDB lists none, which is common for smaller titles - the caller then
     * falls back to the landscape backdrop.
     */
    val textlessPosterPath: String?
        get() = pickBestHdTextlessPoster(
            images?.posters.orEmpty()
                .filter { it.iso6391 == null }
                .map { PosterCandidate(it.filePath, it.width, it.height, it.voteAverage) },
        )

    /**
     * A poster in [language], falling back through English to whatever exists.
     *
     * Used only when the hero is not the portrait one: [textlessPosterPath] is preferred
     * there, since the app draws the title logo itself and a poster carrying its own would
     * print the name twice.
     */
    fun posterPathFor(language: String): String? =
        images?.posters.orEmpty().pickByLanguage(language)

    /**
     * The title logo in [language], falling back through English to whatever exists.
     *
     * A logo is drawn per-market, so this is the setting's main effect: someone watching
     * Japanese releases can have the Japanese lettering with an English interface.
     */
    fun logoPathFor(language: String): String? =
        images?.logos.orEmpty().pickByLanguage(language)

    private fun List<ImageEntry>.pickByLanguage(language: String): String? =
        pickArtworkByLanguage(
            candidates = map { ArtworkCandidate(it.filePath, it.iso6391, it.voteAverage) },
            language = language,
        )

    val bestLogoPath: String?
        get() = logoPathFor("en")
}

@Serializable
private data class Genre(val name: String = "")

@Serializable
private data class Company(
    val id: Int = 0,
    val name: String = "",
    @SerialName("logo_path") val logoPath: String? = null,
)

@Serializable
private data class Images(
    val logos: List<ImageEntry>? = null,
    val posters: List<ImageEntry>? = null,
)

@Serializable
private data class ExternalIds(@SerialName("imdb_id") val imdbId: String? = null)

@Serializable
private data class ImageEntry(
    @SerialName("file_path") val filePath: String = "",
    @SerialName("iso_639_1") val iso6391: String? = null,
    @SerialName("vote_average") val voteAverage: Double = 0.0,
    val width: Int = 0,
    val height: Int = 0,
)

@Serializable
private data class RecommendationResponse(val results: List<RecommendationEntry>? = null)

@Serializable
private data class RecommendationEntry(
    val id: Int = 0,
    val name: String? = null,
    val title: String? = null,
    @SerialName("poster_path") val posterPath: String? = null,
    @SerialName("backdrop_path") val backdropPath: String? = null,
    @SerialName("first_air_date") val firstAirDate: String? = null,
    @SerialName("release_date") val releaseDate: String? = null,
    @SerialName("media_type") val mediaType: String? = null,
) {
    val displayTitle: String get() = name ?: title ?: ""

    val year: String? get() = (firstAirDate ?: releaseDate)
        ?.take(4)
        ?.takeIf { it.length == 4 }
}

@Serializable
private data class SeasonResponse(val episodes: List<SeasonEpisode>? = null)

@Serializable
private data class SeasonEpisode(
    @SerialName("episode_number") val episodeNumber: Int = 0,
    val name: String? = null,
    val overview: String? = null,
    @SerialName("still_path") val stillPath: String? = null,
    @SerialName("air_date") val airDate: String? = null,
    @SerialName("vote_average") val voteAverage: Double = 0.0,
    val runtime: Int? = null,
)

private fun String.urlEncoded(): String =
    java.net.URLEncoder.encode(this, "UTF-8").replace("+", "%20")

// ---------------------------------------------------------------- extras DTOs

@Serializable
private data class ExtrasResponse(
    val videos: VideoList? = null,
    @SerialName("watch/providers") val watchProviders: WatchProviders? = null,
    val reviews: ReviewList? = null,
    val keywords: KeywordList? = null,
    @SerialName("content_ratings") val contentRatings: ContentRatingList? = null,
    @SerialName("release_dates") val releaseDates: ReleaseDateList? = null,
    @SerialName("alternative_titles") val alternativeTitles: AltTitleList? = null,
    @SerialName("external_ids") val externalIds: ExtrasExternalIds? = null,
    @SerialName("next_episode_to_air") val nextEpisodeToAir: NextEpisode? = null,
    @SerialName("created_by") val createdBy: List<CreatorEntry>? = null,
    val credits: CreditsResponse? = null,
    @SerialName("vote_count") val voteCount: Int = 0,
)

@Serializable
private data class CreatorEntry(
    val id: Int = 0,
    val name: String = "",
    @SerialName("profile_path") val profilePath: String? = null,
)

@Serializable
private data class CreditsResponse(
    val cast: List<CastEntry>? = null,
    val crew: List<CrewEntry>? = null,
)

@Serializable
private data class CastEntry(
    val id: Int = 0,
    val name: String = "",
    val character: String = "",
    @SerialName("profile_path") val profilePath: String? = null,
    val order: Int = Int.MAX_VALUE,
)

@Serializable
private data class CrewEntry(
    val id: Int = 0,
    val name: String = "",
    val job: String = "",
    val department: String = "",
    @SerialName("profile_path") val profilePath: String? = null,
)

@Serializable
private data class PersonSearchResponse(
    val results: List<PersonSearchHit>? = null,
)

@Serializable
private data class PersonSearchHit(
    val id: Int = 0,
    val name: String = "",
)

@Serializable
private data class PersonDetailResponse(
    val id: Int = 0,
    val name: String = "",
    val biography: String? = null,
    @SerialName("known_for_department") val knownForDepartment: String? = null,
    val birthday: String? = null,
    val deathday: String? = null,
    @SerialName("place_of_birth") val placeOfBirth: String? = null,
    @SerialName("profile_path") val profilePath: String? = null,
    @SerialName("combined_credits") val combinedCredits: PersonCombinedCredits? = null,
)

@Serializable
private data class PersonCombinedCredits(
    val cast: List<PersonCreditEntry>? = null,
    val crew: List<PersonCreditEntry>? = null,
)

@Serializable
private data class PersonCreditEntry(
    val id: Int = 0,
    val title: String? = null,
    val name: String? = null,
    val character: String = "",
    val job: String = "",
    val department: String = "",
    @SerialName("media_type") val mediaType: String = "movie",
    @SerialName("poster_path") val posterPath: String? = null,
    @SerialName("backdrop_path") val backdropPath: String? = null,
    @SerialName("release_date") val releaseDate: String? = null,
    @SerialName("first_air_date") val firstAirDate: String? = null,
    @SerialName("vote_average") val voteAverage: Double = 0.0,
    @SerialName("vote_count") val voteCount: Int = 0,
    val popularity: Double = 0.0,
) {
    val displayTitle: String get() = title ?: name ?: ""
    val isoDate: String?
        get() = (releaseDate ?: firstAirDate)?.trim()?.takeIf { it.length >= 4 }
    val year: String?
        get() = isoDate
            ?.take(4)
            ?.takeIf { it.length == 4 }
}

@Serializable
private data class VideoList(val results: List<VideoEntry>? = null)

@Serializable
private data class VideoEntry(
    val key: String = "",
    val name: String = "",
    val site: String = "",
    val type: String = "",
    val official: Boolean = false,
    @SerialName("published_at") val publishedAt: String = "",
)

@Serializable
private data class WatchProviders(val results: Map<String, ProviderCountry>? = null)

@Serializable
private data class ProviderCountry(
    val link: String? = null,
    val flatrate: List<ProviderEntry>? = null,
    val free: List<ProviderEntry>? = null,
    val ads: List<ProviderEntry>? = null,
    val rent: List<ProviderEntry>? = null,
    val buy: List<ProviderEntry>? = null,
)

@Serializable
private data class ProviderEntry(
    @SerialName("provider_name") val providerName: String = "",
    @SerialName("logo_path") val logoPath: String? = null,
)

@Serializable
private data class ReviewList(val results: List<ReviewEntry>? = null)

@Serializable
private data class ReviewEntry(
    val author: String = "",
    val content: String = "",
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("author_details") val authorDetails: AuthorDetails? = null,
)

@Serializable
private data class AuthorDetails(
    val rating: Double? = null,
    @SerialName("avatar_path") val avatarPath: String? = null,
)

/** TV returns `results`, movies return `keywords`; both shapes are accepted. */
@Serializable
private data class KeywordList(
    val results: List<KeywordEntry>? = null,
    val keywords: List<KeywordEntry>? = null,
)

@Serializable
private data class KeywordEntry(val name: String = "")

@Serializable
private data class ContentRatingList(val results: List<ContentRatingEntry>? = null)

@Serializable
private data class ContentRatingEntry(
    @SerialName("iso_3166_1") val country: String = "",
    val rating: String = "",
)

@Serializable
private data class ReleaseDateList(val results: List<ReleaseDateCountry>? = null)

@Serializable
private data class ReleaseDateCountry(
    @SerialName("iso_3166_1") val country: String = "",
    @SerialName("release_dates") val releaseDates: List<ReleaseDateEntry>? = null,
)

@Serializable
private data class ReleaseDateEntry(val certification: String? = null)

@Serializable
private data class AltTitleList(val results: List<AltTitleEntry>? = null)

@Serializable
private data class AltTitleEntry(val title: String = "")

@Serializable
private data class ExtrasExternalIds(
    @SerialName("tvdb_id") val tvdbId: Int? = null,
    @SerialName("wikidata_id") val wikidataId: String? = null,
)

@Serializable
private data class NextEpisode(
    @SerialName("air_date") val airDate: String = "",
    @SerialName("episode_number") val episodeNumber: Int = 0,
)

/**
 * One image TMDB offers, reduced to what the choice depends on.
 *
 * Mirrors the response DTO rather than exposing it, so the selection rule can be tested
 * without constructing a serialised payload.
 */
internal data class ArtworkCandidate(
    val filePath: String,
    val language: String?,
    val voteAverage: Double,
)

/**
 * Picks the highest-voted image in [language], then English, then language-neutral, then
 * anything at all.
 *
 * The fallback chain matters more than the preference. TMDB's coverage outside English is
 * patchy, so a strict match would leave most titles with no logo - and a missing logo is
 * worse than one in the wrong language, because the hero then falls back to plain text.
 *
 * English is tried before language-neutral because a neutral entry is usually the textless
 * cut: correct for a poster behind a logo, wrong for the logo itself, where it would show
 * artwork with no title on it.
 *
 * SVG is excluded throughout: Coil has no SVG decoder registered, so those fail to decode
 * and the caller silently gets nothing.
 *
 * Ordered by vote within each step, since the set mixes official key art with fan uploads
 * and the votes separate them better than upload order does.
 */
internal data class PosterCandidate(
    val filePath: String,
    val width: Int,
    val height: Int,
    val voteAverage: Double,
)

/**
 * Picks the highest-voted HD textless poster (`width >= 1000` when available) so a low-res
 * fan upload with a lucky vote average cannot displace an official 2000x3000 poster.
 */
internal fun pickBestHdTextlessPoster(candidates: List<PosterCandidate>): String? {
    val raster = candidates.filterNot { it.filePath.isBlank() || it.filePath.endsWith(".svg", ignoreCase = true) }
    if (raster.isEmpty()) return null
    val hd = raster.filter { it.width >= 1000 || it.height >= 1500 }
    val pool = hd.ifEmpty { raster }
    return pool.maxWithOrNull(
        compareBy<PosterCandidate> { it.voteAverage }
            .thenBy { it.width * it.height },
    )?.filePath
}

internal fun pickArtworkByLanguage(
    candidates: List<ArtworkCandidate>,
    language: String,
): String? {
    val usable = candidates.filterNot { it.filePath.endsWith(".svg", ignoreCase = true) }
    if (usable.isEmpty()) return null

    val wanted = language.trim().lowercase().ifBlank { ARTWORK_LANGUAGE_DEFAULT }

    fun bestOf(predicate: (ArtworkCandidate) -> Boolean) =
        usable.filter(predicate).maxByOrNull { it.voteAverage }

    return (
        bestOf { it.language.equals(wanted, ignoreCase = true) }
            ?: bestOf { it.language.equals(ARTWORK_LANGUAGE_DEFAULT, ignoreCase = true) }
            ?: bestOf { it.language == null }
            ?: usable.maxByOrNull { it.voteAverage }
        )?.filePath
}

private val SELF_ROLE_REGEX = Regex(
    """^(self|himself|herself|themselves)(\s*[-–/(].*)?$""",
    RegexOption.IGNORE_CASE,
)

private val DIRECTING_ROLES = setOf(
    "director",
    "series director",
    "creator",
    "showrunner",
    "co-director",
)

/**
 * Merges and ranks a person's TMDB cast + crew credits so related shows reflect their best-known
 * scripted work rather than talk-show cameos or duplicate entries.
 */
internal fun mergePersonCredits(
    cast: List<TmdbPersonCredit>,
    crew: List<TmdbPersonCredit>,
    knownForDepartment: String,
    limit: Int = 40,
): List<TmdbPersonCredit> {
    val preferCrew = knownForDepartment.equals("Directing", ignoreCase = true) ||
        knownForDepartment.equals("Writing", ignoreCase = true) ||
        knownForDepartment.equals("Production", ignoreCase = true) ||
        cast.isEmpty()

    val primary = if (preferCrew) {
        val directing = crew.filter { it.role.lowercase() in DIRECTING_ROLES }
        if (directing.isNotEmpty()) directing + crew else crew + cast
    } else {
        cast + crew.filter { it.role.lowercase() in DIRECTING_ROLES }
    }

    // Deduplicate by (tmdbId, isMovie), preferring the first (primary-role) occurrence.
    val unique = LinkedHashMap<Pair<Int, Boolean>, TmdbPersonCredit>()
    for (credit in primary) {
        val key = credit.tmdbId to credit.isMovie
        val existing = unique[key]
        if (existing == null || (existing.role.isBlank() && credit.role.isNotBlank())) {
            unique[key] = credit
        }
    }

    fun TmdbPersonCredit.sortDateKey(): String {
        val raw = releaseDate?.trim().orEmpty()
        if (raw.length >= 10) return raw.take(10)
        if (raw.length >= 4) return raw.take(4) + "-00-00"
        val y = year?.trim().orEmpty()
        return if (y.length == 4) "$y-00-00" else ""
    }

    return unique.values
        .sortedWith(
            compareByDescending<TmdbPersonCredit> { !SELF_ROLE_REGEX.matches(it.role.trim()) }
                .thenByDescending { it.sortDateKey().isNotEmpty() }
                .thenByDescending { it.sortDateKey() }
                .thenByDescending { !it.posterUrl.isNullOrBlank() }
                .thenByDescending { it.popularity + (it.voteCount * 0.02) }
                .thenByDescending { it.rating },
        )
        .take(limit)
}

@Serializable
private data class CataloguePageResponse(
    val results: List<CatalogueItemDto>? = null,
)

@Serializable
private data class CatalogueItemDto(
    val id: Int = 0,
    val title: String? = null,
    val name: String? = null,
    @SerialName("media_type") val mediaType: String? = null,
    @SerialName("poster_path") val posterPath: String? = null,
    @SerialName("backdrop_path") val backdropPath: String? = null,
    val overview: String? = null,
    @SerialName("vote_average") val voteAverage: Double = 0.0,
    @SerialName("vote_count") val voteCount: Int = 0,
    @SerialName("release_date") val releaseDate: String? = null,
    @SerialName("first_air_date") val firstAirDate: String? = null,
    @SerialName("genre_ids") val genreIds: List<Int>? = null,
    val popularity: Double = 0.0,
)

@Serializable
private data class CompanyDetailResponse(
    val id: Int = 0,
    val name: String = "",
    val description: String? = null,
    val headquarters: String? = null,
    @SerialName("origin_country") val originCountry: String? = null,
    val homepage: String? = null,
    @SerialName("logo_path") val logoPath: String? = null,
)

@Serializable
private data class CompanySearchResponse(
    val results: List<CompanySearchEntry>? = null,
)

@Serializable
private data class CompanySearchEntry(
    val id: Int = 0,
    val name: String = "",
)

@Serializable
private data class MultiSearchResponse(
    val results: List<MultiSearchEntry>? = null,
)

@Serializable
private data class MultiSearchEntry(
    val id: Int = 0,
    @SerialName("media_type") val mediaType: String? = null,
    val title: String? = null,
    val name: String? = null,
    @SerialName("poster_path") val posterPath: String? = null,
    @SerialName("backdrop_path") val backdropPath: String? = null,
    @SerialName("profile_path") val profilePath: String? = null,
    val overview: String? = null,
    @SerialName("vote_average") val voteAverage: Double = 0.0,
    @SerialName("vote_count") val voteCount: Int = 0,
    @SerialName("release_date") val releaseDate: String? = null,
    @SerialName("first_air_date") val firstAirDate: String? = null,
    @SerialName("genre_ids") val genreIds: List<Int>? = null,
    @SerialName("known_for_department") val knownForDepartment: String? = null,
    @SerialName("known_for") val knownFor: List<MultiSearchKnownFor>? = null,
    val popularity: Double = 0.0,
)

@Serializable
private data class MultiSearchKnownFor(
    val title: String? = null,
    val name: String? = null,
) {
    val displayTitle: String get() = (title ?: name).orEmpty().trim()
}

internal fun sortStudioCredits(
    credits: List<TmdbPersonCredit>,
    limit: Int = 60,
): List<TmdbPersonCredit> {
    val unique = LinkedHashMap<Pair<Int, Boolean>, TmdbPersonCredit>()
    for (credit in credits) {
        val key = credit.tmdbId to credit.isMovie
        if (key !in unique) unique[key] = credit
    }

    fun TmdbPersonCredit.sortDateKey(): String {
        val raw = releaseDate?.trim().orEmpty()
        if (raw.length >= 10) return raw.take(10)
        if (raw.length >= 4) return raw.take(4) + "-00-00"
        val y = year?.trim().orEmpty()
        return if (y.length == 4) "$y-00-00" else ""
    }

    return unique.values
        .sortedWith(
            compareByDescending<TmdbPersonCredit> { !it.posterUrl.isNullOrBlank() }
                .thenByDescending { it.sortDateKey().isNotEmpty() }
                .thenByDescending { it.sortDateKey() }
                .thenByDescending { it.popularity + (it.voteCount * 0.02) }
                .thenByDescending { it.rating },
        )
        .take(limit)
}

internal fun parseTmdbMultiAndPeopleSearch(
    multiBody: String?,
    personBody: String?,
    json: Json = Json { ignoreUnknownKeys = true },
): TmdbMultiSearchResult {
    val movies = ArrayList<TmdbCatalogueItem>()
    val tv = ArrayList<TmdbCatalogueItem>()
    val peopleById = LinkedHashMap<Int, TmdbSearchPerson>()

    fun addPerson(entry: MultiSearchEntry) {
        val name = entry.name?.trim().orEmpty()
        if (entry.id <= 0 || name.isBlank()) return
        val knownFor = entry.knownFor.orEmpty()
            .map { it.displayTitle }
            .filter { it.isNotBlank() }
            .distinct()
            .take(3)
        val candidate = TmdbSearchPerson(
            id = entry.id,
            name = name,
            knownForDepartment = entry.knownForDepartment.orEmpty().trim(),
            profileUrl = entry.profilePath?.takeIf { it.isNotBlank() }
                ?.let { "https://image.tmdb.org/t/p/w185$it" },
            knownForTitles = knownFor,
            popularity = entry.popularity,
        )
        val existing = peopleById[entry.id]
        if (existing == null ||
            (existing.profileUrl == null && candidate.profileUrl != null) ||
            (existing.knownForTitles.isEmpty() && candidate.knownForTitles.isNotEmpty())
        ) {
            peopleById[entry.id] = candidate
        }
    }

    multiBody?.let { body ->
        runCatching { json.decodeFromString<MultiSearchResponse>(body) }
            .getOrNull()
            ?.results
            .orEmpty()
            .forEach { entry ->
                when (entry.mediaType?.lowercase()) {
                    "movie" -> {
                        val title = (entry.title ?: entry.name).orEmpty().trim()
                        if (entry.id > 0 && title.isNotBlank()) {
                            val date = (entry.releaseDate ?: entry.firstAirDate)?.trim()
                            movies.add(
                                TmdbCatalogueItem(
                                    tmdbId = entry.id,
                                    type = TmdbType.MOVIE,
                                    title = title,
                                    posterPath = entry.posterPath?.takeIf { it.isNotBlank() },
                                    backdropPath = entry.backdropPath?.takeIf { it.isNotBlank() },
                                    overview = entry.overview.orEmpty().trim(),
                                    rating = entry.voteAverage,
                                    voteCount = entry.voteCount,
                                    year = date?.take(4)?.takeIf { it.length == 4 },
                                    genreIds = entry.genreIds.orEmpty(),
                                ),
                            )
                        }
                    }

                    "tv" -> {
                        val title = (entry.name ?: entry.title).orEmpty().trim()
                        if (entry.id > 0 && title.isNotBlank()) {
                            val date = (entry.firstAirDate ?: entry.releaseDate)?.trim()
                            tv.add(
                                TmdbCatalogueItem(
                                    tmdbId = entry.id,
                                    type = TmdbType.TV,
                                    title = title,
                                    posterPath = entry.posterPath?.takeIf { it.isNotBlank() },
                                    backdropPath = entry.backdropPath?.takeIf { it.isNotBlank() },
                                    overview = entry.overview.orEmpty().trim(),
                                    rating = entry.voteAverage,
                                    voteCount = entry.voteCount,
                                    year = date?.take(4)?.takeIf { it.length == 4 },
                                    genreIds = entry.genreIds.orEmpty(),
                                ),
                            )
                        }
                    }

                    "person" -> addPerson(entry)
                }
            }
    }

    personBody?.let { body ->
        runCatching { json.decodeFromString<MultiSearchResponse>(body) }
            .getOrNull()
            ?.results
            .orEmpty()
            .forEach { addPerson(it) }
    }

    val sortedPeople = peopleById.values
        .sortedWith(
            compareByDescending<TmdbSearchPerson> { !it.profileUrl.isNullOrBlank() }
                .thenByDescending { it.popularity },
        )
        .take(20)

    return TmdbMultiSearchResult(
        movies = movies.distinctBy { it.tmdbId },
        tv = tv.distinctBy { it.tmdbId },
        people = sortedPeople,
    )
}

@Serializable
private data class MarkLogoResponse(
    @SerialName("logo_path") val logoPath: String? = null,
)

@Serializable
private data class WatchProviderCatalogResponse(
    val results: List<WatchProviderCatalogItem>? = null,
)

@Serializable
private data class WatchProviderCatalogItem(
    @SerialName("provider_id") val providerId: Int = 0,
    @SerialName("logo_path") val logoPath: String? = null,
)

@Serializable
private data class CatalogueDetailDto(
    val id: Int = 0,
    val title: String? = null,
    val name: String? = null,
    @SerialName("poster_path") val posterPath: String? = null,
    @SerialName("backdrop_path") val backdropPath: String? = null,
    val overview: String? = null,
    @SerialName("vote_average") val voteAverage: Double = 0.0,
    @SerialName("vote_count") val voteCount: Int = 0,
    @SerialName("release_date") val releaseDate: String? = null,
    @SerialName("first_air_date") val firstAirDate: String? = null,
    val genres: List<CatalogueGenreDto>? = null,
)

@Serializable
private data class CatalogueGenreDto(
    val id: Int = 0,
)

@Serializable
private data class SearchIdResponse(
    val results: List<SearchIdEntry>? = null,
)

@Serializable
private data class SearchIdEntry(
    val id: Int = 0,
)

/** Interleaves two TMDB lists (typically movies + TV) while deduplicating by `(tmdbId, type)`. */
internal fun interleaveCatalogue(
    first: List<TmdbCatalogueItem>,
    second: List<TmdbCatalogueItem>,
): List<TmdbCatalogueItem> {
    val max = maxOf(first.size, second.size)
    val merged = ArrayList<TmdbCatalogueItem>(first.size + second.size)
    for (i in 0 until max) {
        if (i < first.size) merged.add(first[i])
        if (i < second.size) merged.add(second[i])
    }
    return merged.distinctBy { it.tmdbId to it.type }
}
