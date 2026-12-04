package space.nicart.watchbox.domain

import eu.kanade.tachiyomi.animesource.AnimeCatalogueSource
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.animesource.model.FetchType
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.network.HttpException
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.interceptor.cloudflareRequest
import okhttp3.Request
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.lastOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import eu.kanade.tachiyomi.animesource.ProgressiveVideoSource
import kotlinx.coroutines.withContext
import kotlin.random.Random
import kotlinx.coroutines.withTimeout
import space.nicart.watchbox.data.remote.ChainedRatingApi
import space.nicart.watchbox.data.remote.NoRatings
import space.nicart.watchbox.data.remote.NoTrailers
import space.nicart.watchbox.data.remote.RatingProvider
import space.nicart.watchbox.data.remote.Trailer
import space.nicart.watchbox.data.remote.TrailerProvider
import space.nicart.watchbox.data.remote.TmdbApi
import space.nicart.watchbox.data.remote.TmdbArtwork
import space.nicart.watchbox.data.remote.TmdbExtras
import space.nicart.watchbox.data.remote.TmdbEpisodeArt
import space.nicart.watchbox.data.remote.TmdbSuggestion
import space.nicart.watchbox.data.remote.TmdbType
import space.nicart.watchbox.extension.ExtensionManager
import space.nicart.watchbox.extension.SourceCollection
import space.nicart.watchbox.extension.loader.ExtensionLoader

/**
 * The single repository, backed entirely by installed extensions.
 *
 * Every call here runs third-party code from an extension APK, so each one is
 * wrapped: a source that throws, hangs, or returns nonsense must degrade to an
 * empty rail rather than take down the screen. That is also why the home feed
 * uses [withTimeout] — a source blocking on a dead host would otherwise leave
 * Home spinning forever.
 */
class AnimeRepository(
    private val extensions: ExtensionManager,
    private val tmdb: TmdbApi,
    /**
     * Where external scores come from.
     *
     * Injected rather than constructed here so the keyless provider can be swapped
     * for a keyed one - OMDb returns IMDb, Rotten Tomatoes and Metacritic from a
     * single call on an IMDb id - without this class or the UI changing.
     */
    private val ratingProvider: RatingProvider = NoRatings,
    /**
     * Where hero trailers come from.
     *
     * Injected for the same reason as [ratingProvider], and more pressingly: the
     * implementation is a third party's private endpoint, so the day it stops
     * answering only that class changes.
     */
    private val trailerProvider: TrailerProvider = NoTrailers,
) {
    private val metadataPolicy = SourceMetadataPolicy(extensions::isShortReelsSource)

    // ------------------------------------------------------------------ home

    /**
     * Builds the home feed from the installed sources.
     *
     * There is no cross-source trending feed in this ecosystem, so the hero is
     * drawn from the first source's popular list and each source contributes one
     * rail. Sources are queried concurrently; slow or failing ones are dropped.
     */
    suspend fun homeFeed(
        collection: SourceCollection = SourceCollection.ALL,
    ): Result<HomeFeed> = runCatching {
        // Filter before querying or selecting the hero, not just before rendering rows.
        val sources = extensions.catalogueSources(collection)
        if (sources.isEmpty()) error(NO_SOURCES)

        sourceErrors.clear()

        // Confined to the IO dispatcher, like every other source call.
        //
        // Without this the whole feed ran on the caller's thread, which is the main
        // thread: `viewModelScope` is `Dispatchers.Main.immediate`, and neither
        // `coroutineScope` nor `async` changes dispatcher. Extensions issue blocking
        // OkHttp calls, so on Android that means every request either dies with
        // `NetworkOnMainThreadException` or blocks the UI thread until it times out -
        // which is exactly how a source with a working catalogue still shows nothing.
        //
        // Wraps the hero enrichment too, not just the rows: that stage issues TMDB
        // requests of its own.
        withContext(Dispatchers.IO) {
            val rows = coroutineScope {
                sources.take(MAX_ROWS)
                    .map { source -> async { source.homeRow() } }
                    .mapNotNull { it.await() }
            }

            if (rows.isEmpty()) {
                // Report what actually went wrong per source. Most failures here are
                // the source rejecting the request (WAF / TLS), not a bug in the app,
                // and a generic "nothing found" makes that impossible to tell apart.
                val detail = sourceErrors.entries
                    .joinToString("\n") { (id, message) ->
                        val name = extensions.catalogueSourceById(id)?.name ?: "Source $id"
                        "$name: $message"
                    }
                    .ifBlank { "No source returned any titles." }
                error(detail)
            }

            // The spotlight is drawn from normal sources only. Short dramas remain in
            // the feed for their dedicated section, but never enter the hero/Featured pool.
            //
            // Taking the first row's opening titles meant the same handful every launch - a
            // catalogue's ordering barely moves - and no other source was ever represented.
            //
            // Deduplicated by key before sampling: the same title routinely appears in several
            // catalogues, and a carousel repeating it looks broken. Shuffled then taken, so the
            // pick is uniform across the whole pool rather than favouring whichever source
            // happened to return first.
            //
            // Seeded per calendar day rather than left to chance. The feed reloads whenever the
            // installed extension set changes, and an unseeded shuffle would silently swap the
            // cards under the carousel while the user was looking at it - the pager is keyed on
            // item count, so a same-length reshuffle does not reset the position, it just changes
            // what each page shows. A daily seed keeps the selection stable within a session and
            // still gives a different spotlight tomorrow.
            //
            // The same shuffled pool feeds the hero and the Featured rail, taken as two
            // consecutive slices so a title never appears in both. Enrichment is the
            // expensive part (a TMDB request each), so the two are enriched together in
            // one pass rather than one after the other.
            val spotlight = coroutineScope {
                val pool = homeSpotlightCandidates(rows, ::isShortReelsSource)

                pool.shuffled(Random(heroSeed()))
                    .take(MAX_HERO + MAX_FEATURED)
                    // Only these are enriched: they are the only places a wide backdrop,
                    // a title logo, a score or a synopsis is actually shown, and enriching
                    // whole rails would mean a TMDB request per poster.
                    .map { card -> async { card.enriched() } }
                    .awaitAll()
            }

            HomeFeed(
                hero = spotlight.take(MAX_HERO),
                // Featured only carries cards TMDB actually matched: the card shows a
                // synopsis and a score, and an unmatched entry would render an empty
                // text column. Dropping them shortens the rail instead.
                featured = spotlight.drop(MAX_HERO).filter { it.overview.isNotBlank() },
                rows = rows,
            )
        }
    }

    /**
     * Shuffle seed for the spotlight: stable for a calendar day.
     *
     * Derived from the local date so the carousel does not reorder itself mid-session, and so
     * two launches on the same day agree. `currentTimeMillis` is deliberate rather than a
     * monotonic clock - the intent is "today", which is a wall-clock notion.
     */
    private fun heroSeed(): Long =
        System.currentTimeMillis() / MILLIS_PER_DAY

    /**
     * Enriches one card on demand.
     *
     * Exposed for the TV home, where the backdrop and title logo follow D-pad focus:
     * any card can become the focused one, but enriching whole rails up front would
     * be hundreds of TMDB requests for artwork that is mostly never seen. Fetching as
     * focus arrives keeps the request count proportional to what the user looks at.
     *
     * Returns the card unchanged when nothing matches, so callers need no fallback.
     */
    // On IO: called per focused card from a TV view model on the main thread, and
    // `enriched` issues TMDB requests.
    suspend fun artworkFor(card: AnimeCard): AnimeCard =
        withContext(Dispatchers.IO) { card.enriched() }

    /** Overlays TMDB artwork on a card, keeping the source fields intact. */
    private suspend fun AnimeCard.enriched(): AnimeCard {
        // Short dramas are not the similarly named films/series in TMDB.
        if (isShortReelsSource(sourceId, sourceName)) return this
        val art = guarded("tmdb($title)") {
            tmdbArtwork(sourceId, sourceName, url, title)
        } ?: return this
        return copy(
            backdropUrl = art.backdropUrl,
            heroBackdropUrl = art.heroBackdropUrl,
            cardBackdropUrl = art.cardBackdropUrl,
            logoUrl = art.logoUrl,
            tmdbPosterUrl = art.posterUrl,
            heroPosterUrl = art.heroPosterUrl,
            tmdbId = art.tmdbId,
            year = art.year,
            genres = art.genres,
            rating = art.rating,
            overview = art.overview,
            isMovie = art.type == TmdbType.MOVIE,
        )
    }

    /**
     * Resolves TMDB artwork for one entry, by id when the source gives one.
     *
     * TMDB front-end extensions encode the id in the entry URL, which is an exact
     * answer; a title search only guesses, and picks the wrong entry whenever a
     * name is shared. Sources that use their own URL scheme parse to null here and
     * keep the title search unchanged, so this is additive rather than a
     * replacement.
     *
     * [preferMovie] only applies to the title path: a URL that carries an id also
     * states the type, which is strictly better than inferring it.
     */
    private suspend fun tmdbArtwork(
        sourceId: Long,
        sourceName: String,
        url: String,
        title: String,
        preferMovie: Boolean = false,
    ): TmdbArtwork? = metadataPolicy.load(sourceId, sourceName, fallback = null) {
        TmdbApi.parseTmdbRef(url)?.let { (id, type) ->
            // Falls through to the title search when the id resolves to nothing:
            // an id can be stale, and no artwork at all is worse than a guess.
            tmdb.lookupById(id, type)?.let { return@load it }
        }
        tmdb.lookup(title, preferMovie = preferMovie)
    }

    /**
     * The home rail for one source: its latest updates, falling back to popular.
     *
     * Latest is preferred because the home screen is somewhere people return to for what has
     * appeared since last time, and a popularity chart barely moves between visits.
     *
     * The fallback is not optional. `supportsLatest` is part of the extension ABI and plenty of
     * sources report false, so a straight switch would drop those sources off the home screen
     * entirely - and if none of the installed sources supported it, [homeFeed] would treat the
     * empty result as a failure and show its error state.
     *
     * A source that claims support can still return nothing, so an empty page falls back too:
     * the claim is the extension's word, not a guarantee.
     *
     * The title says which list is being shown. Silently labelling a popularity chart "Latest"
     * would be worse than either row on its own.
     */
    private suspend fun AnimeCatalogueSource.homeRow(): AnimeRow? {
        val claimsLatest = runCatching { supportsLatest }.getOrDefault(false)

        if (claimsLatest) {
            val latest = guarded(what = "latest($name)", sourceId = id) {
                val page = withTimeout(SOURCE_TIMEOUT_MS) { getLatestUpdates(1) }
                val items = page.animes.toUniqueCards(this)
                if (items.isEmpty()) return@guarded null

                AnimeRow(
                    sourceId = id,
                    sourceName = name,
                    title = "Latest on $name",
                    items = items,
                    isLatest = true,
                )
            }

            if (latest != null) {
                android.util.Log.i(TAG, "home row for $name: latest (${latest.items.size} items)")
                return latest
            }
        }

        // Logged so which list a source ended up on is answerable without a screenshot. A
        // successful row is otherwise silent, and "latest was requested" and "latest was
        // actually shown" are different claims - the fallback is invisible from the outside.
        //
        // The outcome is logged after the call, not before it. Logging the intent up front
        // read as proof the row existed, when a source that returned nothing from BOTH
        // lists logged an identical line and then contributed no row at all.
        val popular = popularRow()
        android.util.Log.i(
            TAG,
            "home row for $name: " +
                (if (popular == null) "NONE" else "popular (${popular.items.size} items)") +
                if (claimsLatest) " [latest returned nothing]" else " [no latest support]",
        )
        return popular
    }

    private suspend fun AnimeCatalogueSource.popularRow(): AnimeRow? = guarded(
        what = "popular($name)",
        sourceId = id,
    ) {
        val page = withTimeout(SOURCE_TIMEOUT_MS) { getPopularAnime(1) }
        val items = page.animes.toUniqueCards(this)
        if (items.isEmpty()) return@guarded null

        AnimeRow(
            sourceId = id,
            sourceName = name,
            title = "Popular on $name",
            items = items,
        )
    }

    /** Latest-updates rail for one source, used by the browse screen. */
    suspend fun latest(sourceId: Long, page: Int = 1): Result<List<AnimeCard>> = runCatching {
        val source = catalogueOrThrow(sourceId)
        if (!source.supportsLatest) return@runCatching emptyList()
        withContext(Dispatchers.IO) {
            val result = source.getLatestUpdates(page)
            val cards = result.animes.toUniqueCards(source)
            // Logged with both counts: "the source returned nothing" and "everything it
            // returned was unusable" are different faults, and an empty grid looks the
            // same either way.
            android.util.Log.i(
                TAG,
                "browse latest(${source.name}) p$page: ${result.animes.size} raw -> ${cards.size} cards",
            )
            cards
        }
    }

    suspend fun popular(sourceId: Long, page: Int = 1): Result<List<AnimeCard>> = runCatching {
        val source = catalogueOrThrow(sourceId)
        withContext(Dispatchers.IO) {
            val result = source.getPopularAnime(page)
            val cards = result.animes.toUniqueCards(source)
            android.util.Log.i(
                TAG,
                "browse popular(${source.name}) p$page: ${result.animes.size} raw -> ${cards.size} cards",
            )
            cards
        }
    }

    // ---------------------------------------------------------------- search

    /** Searches one source. */
    suspend fun search(
        sourceId: Long,
        query: String,
        page: Int = 1,
        filters: AnimeFilterList = AnimeFilterList(),
    ): Result<List<AnimeCard>> = runCatching {
        val source = catalogueOrThrow(sourceId)
        withContext(Dispatchers.IO) {
            source.getSearchAnime(page, query, filters)
                .animes
                .toUniqueCards(source)
        }
    }

    /**
     * The filter list a source offers, or an empty list.
     *
     * Built fresh on every call: the ABI expects the host to mutate the returned
     * filters in place, so a cached list would leak one screen's selections into
     * the next. Guarded because `getFilterList` runs extension code that may throw.
     */
    fun filterList(sourceId: Long): AnimeFilterList =
        extensions.catalogueSourceById(sourceId)
            ?.let { source -> runCatching { source.getFilterList() }.getOrNull() }
            ?: AnimeFilterList()

    /**
     * The source's own site address, or null when it has none.
     *
     * Only [AnimeHttpSource] has a `baseUrl`; a local or non-HTTP source has no page
     * to open, hence the nullable return rather than a placeholder.
     *
     * Read through `runCatching` because `baseUrl` is an abstract property
     * implemented by extension code - some build it from a preference, so it can
     * throw or come back blank rather than being a plain constant.
     */
    fun siteUrl(sourceId: Long): String? {
        val source = extensions.catalogueSourceById(sourceId) as? AnimeHttpSource ?: return null
        return runCatching { source.baseUrl }.getOrNull()?.trim()?.takeIf { it.isNotBlank() }
    }

    /** Preserve a source's own UA/Referer when opening its site for verification. */
    fun siteRequest(sourceId: Long): Request? {
        val source = extensions.catalogueSourceById(sourceId) as? AnimeHttpSource ?: return null
        return runCatching { GET(source.baseUrl, source.headers) }.getOrNull()
    }

    /**
     * TMDB extras for a title already matched to an id.
     *
     * Separate from [detail] and called after it, because none of this is needed to render
     * the page: the episode list and artwork are, and making them wait on reviews would
     * delay the only part the user came for.
     *
     * Returns empty when the title has no TMDB match, which is the ordinary case for a
     * source-only entry rather than a failure.
     */
    suspend fun extras(detail: AnimeDetail, country: String): TmdbExtras {
        val tmdbId = detail.tmdbId ?: return TmdbExtras()
        return metadataPolicy.load(detail.sourceId, detail.sourceName, fallback = TmdbExtras()) {
            withContext(Dispatchers.IO) {
                guarded("tmdbExtras($tmdbId)") {
                    tmdb.extras(
                        id = tmdbId,
                        type = if (detail.isMovie) TmdbType.MOVIE else TmdbType.TV,
                        country = country,
                    )
                } ?: TmdbExtras()
            }
        }
    }

    /**
     * External scores for [extras], or the same object unchanged.
     *
     * A second call rather than part of [extras] so a slow or unreachable lookup
     * cannot hold back the trailers and provider list, which come from TMDB itself
     * and are the reason the page waits at all. Guarded like every other network
     * read: an absent score is decoration, never an error worth surfacing.
     */
    /**
     * External scores for [extras], or the same object unchanged.
     *
     * A second call rather than part of [extras] so a slow or unreachable lookup
     * cannot hold back the trailers and provider list, which come from TMDB itself
     * and are the reason the page waits at all. Guarded like every other network
     * read: an absent score is decoration, never an error worth surfacing.
     *
     * Takes the TMDB id as well as the entity id because the two sources are keyed
     * differently - the primary service answers on a TMDB id, the fallback needs a
     * Wikidata entity - and either may be the one that answers.
     */
    suspend fun withRatings(
        detail: AnimeDetail,
        extras: TmdbExtras,
    ): TmdbExtras = metadataPolicy.load(
        detail.sourceId, detail.sourceName, fallback = TmdbExtras(),
    ) {
        val tmdbId = detail.tmdbId
        val qid = extras.wikidataId
        if (tmdbId == null && qid == null) return@load extras
        withContext(Dispatchers.IO) {
            val ratings = guarded("ratings($tmdbId/$qid)") {
                when (val provider = ratingProvider) {
                    // Prefers the richer source and falls through when it fails, which
                    // it does often - see SheguRatingApi.
                    is ChainedRatingApi -> provider.ratingsFor(
                        tmdbId = tmdbId ?: 0,
                        isMovie = detail.isMovie,
                        wikidataId = qid,
                    )
                    else -> provider.ratings(wikidataId = qid, imdbId = null)
                }
            }.orEmpty()
            if (ratings.isEmpty()) extras else extras.copy(ratings = ratings)
        }
    }

    /**
     * A hero trailer for a title, or null.
     *
     * Null is the ordinary answer for a title the service has nothing for, and for
     * one with no TMDB match at all - the caller shows the backdrop either way, so
     * there is nothing to distinguish.
     */
    suspend fun trailer(detail: AnimeDetail): Trailer? {
        val tmdbId = detail.tmdbId ?: return null
        return metadataPolicy.load(detail.sourceId, detail.sourceName, fallback = null) {
            withContext(Dispatchers.IO) {
                guarded("trailer($tmdbId)") {
                    trailerProvider.trailer(
                        tmdbId = tmdbId,
                        imdbId = detail.imdbId,
                        isMovie = detail.isMovie,
                    )
                }
            }
        }
    }

    /**
     * The web page for one title on its source's site, or null.
     *
     * Built by asking the extension rather than joining strings: `getAnimeUrl` is the ABI's
     * own answer to "where does this live", and some sources rewrite the path or point at a
     * different host than `baseUrl`. Falls back to concatenation only when the extension
     * offers nothing, since an entry URL is source-relative by convention.
     */
    fun titleWebUrl(sourceId: Long, animeUrl: String): String? {
        val source = extensions.catalogueSourceById(sourceId) as? AnimeHttpSource ?: return null
        val stub = SAnime.create().apply { url = animeUrl }

        runCatching { source.getAnimeUrl(stub) }
            .getOrNull()
            ?.trim()
            ?.takeIf { it.startsWith("http", ignoreCase = true) }
            ?.let { return it }

        val base = siteUrl(sourceId) ?: return null
        return base.trimEnd('/') + "/" + animeUrl.trimStart('/')
    }

    /**
     * Searches every installed source at once.
     *
     * Results are grouped per source rather than merged, because relevance is not
     * comparable across sources and a merged list would bury the good matches.
     */
    suspend fun searchAll(
        query: String,
        collection: SourceCollection = SourceCollection.ALL,
    ): List<AnimeRow> {
        val sources = extensions.catalogueSources(collection)
        if (sources.isEmpty() || query.isBlank()) return emptyList()

        // On IO for the same reason as `homeFeed`: `coroutineScope` inherits the
        // caller's dispatcher, and the caller is a view model on the main thread.
        return withContext(Dispatchers.IO) {
            coroutineScope {
                sources
                    .map { source ->
                        async {
                            guarded("search(${source.name})", source.id) {
                                val page = withTimeout(SOURCE_TIMEOUT_MS) {
                                    source.getSearchAnime(1, query, AnimeFilterList())
                                }
                                val items = page.animes.toUniqueCards(source)
                                if (items.isEmpty()) return@guarded null

                                AnimeRow(
                                    sourceId = source.id,
                                    sourceName = source.name,
                                    title = source.name,
                                    items = items,
                                )
                            }
                        }
                    }
                    .mapNotNull { it.await() }
            }
        }
    }

    // ---------------------------------------------------------------- detail

    /**
     * Fetches details and the episode list together.
     *
     * Episodes come back newest-first from most sources; they are sorted
     * ascending here so "next episode" means what the user expects. Sources that
     * report `-1` for every number keep their original order.
     */
    suspend fun detail(sourceId: Long, url: String): Result<AnimeDetail> = runCatching {
        val source = catalogueOrThrow(sourceId)

        withContext(Dispatchers.IO) {
            val stub = SAnime.create().apply { this.url = url }

            val detailsResult = runCatching { source.getAnimeDetails(stub) }
            detailsResult.exceptionOrNull()?.let { error ->
                if (error is CancellationException || error.cloudflareRequest() != null) throw error
            }
            val details = detailsResult.getOrDefault(stub)

            val episodesResult = if (source is AnimeHttpSource && details.fetch_type == FetchType.Seasons) {
                // Details parsed into a fresh object often leave the URL unset, and the
                // season lookup is keyed on it.
                if (details.url.isBlank()) details.url = url
                runCatching { seasonEpisodes(source, details) }
            } else {
                runCatching {
                    source.getEpisodeList(stub)
                        .map { it.toEntry() }
                        .sortedEpisodes()
                }
            }
            episodesResult.exceptionOrNull()?.let { error ->
                if (error is CancellationException || error.cloudflareRequest() != null) throw error
                if (detailsResult.isFailure) throw error
            }
            val ordered = episodesResult.getOrDefault(emptyList())

            val resolvedTitle = details.title.ifBlank { "Untitled" }

            // One lookup per title, then one per season for stills. Resolved by the
            // URL's TMDB id when the source supplies one, so the detail page and the
            // card it was opened from cannot disagree about which entry this is.
            val art = guarded("tmdb($resolvedTitle)") {
                tmdbArtwork(sourceId, source.name, url, resolvedTitle, preferMovie = ordered.size <= 1)
            }

            // Fetched per season, keyed by season. Season 1's episodes were previously
            // used for every season, so in a multi-season show S2E1 and S3E1 both showed
            // season 1 episode 1's still, title, overview and runtime.
            val seasons = ordered.mapNotNull { it.season }.distinct().ifEmpty { listOf(1) }

            val stillsBySeason: Map<Int, Map<Int, TmdbEpisodeArt>> =
                if (art != null && art.type == TmdbType.TV) {
                    seasons.take(MAX_SEASON_LOOKUPS).associateWith { season ->
                        guarded("stills(${art.tmdbId} s$season)") {
                            tmdb.episodeStills(art.tmdbId, season = season)
                        }.orEmpty()
                    }
                } else {
                    emptyMap()
                }

            val enrichedEpisodes = if (stillsBySeason.isEmpty()) {
                ordered
            } else {
                ordered.map { episode ->
                    // Match on season and episode number; sources and TMDB agree on
                    // those far more reliably than on titles or ordering.
                    val forSeason = stillsBySeason[episode.season ?: 1].orEmpty()
                    episode.withArt(forSeason[episode.number.toInt()])
                }
            }

            val parsed = parseDescription(details.description)

            AnimeDetail(
                sourceId = source.id,
                sourceName = source.name,
                url = url,
                title = resolvedTitle,
                // TMDB first, the source's own thumbnail as the fallback.
                //
                // The order was reversed, which meant the detail page loaded the source's
                // poster and then swapped it for TMDB's on the very next frame - a visible
                // flicker on every open. TMDB is also the better asset: consistent aspect,
                // no burnt-in release text.
                posterUrl = art?.posterUrl
                    ?: details.thumbnail_url?.takeIf { it.isNotBlank() },
                backdropUrl = art?.backdropUrl,
                logoUrl = art?.logoUrl,
                tmdbId = art?.tmdbId,
                imdbId = art?.imdbId,
                year = art?.year,
                rating = art?.rating ?: 0.0,
                // Parsed rather than shown raw: sources pack studio, tags and cast
                // into this field as markdown, which a Text composable renders
                // verbatim - asterisks, brackets, URLs and all.
                description = parsed.summary.ifBlank { art?.overview.orEmpty() },
                infoFields = parsed.fields,
                infoLinks = parsed.links,
                sourceStarRating = parsed.starRating,
                author = details.author?.takeIf { it.isNotBlank() },
                artist = details.artist?.takeIf { it.isNotBlank() },
                genres = details.getGenres()?.takeIf { it.isNotEmpty() }
                    ?: art?.genres.orEmpty(),
                status = AnimeStatus.from(details.status),
                episodes = enrichedEpisodes,
                studios = art?.studios.orEmpty().map { Studio(it.name, it.logoUrl) },
            )
        }
    }

    private fun List<EpisodeEntry>.sortedEpisodes(): List<EpisodeEntry> {
        val hasNumbers = any { it.number >= 0 }
        // Season first, then number. Sorting on the number alone interleaved the
        // seasons of a multi-season show - S3E1, S2E1, S1E1, S3E2 - because every
        // season restarts at 1.
        return if (hasNumbers) {
            sortedWith(compareBy({ it.season ?: 0 }, { it.number }))
        } else {
            reversed()
        }
    }

    /**
     * Episodes of a lib 16 entry that is split into seasons, as one flat list.
     *
     * Such an entry has no episodes of its own: `getSeasonList` returns one [SAnime] per
     * season, and each of those holds the episodes. The detail page already splits a flat
     * list into season tabs, so each episode is tagged with the season it came from rather
     * than teaching the page a second layout.
     *
     * Each season is ordered on its own and the seasons are kept in the source's order.
     * Sorting the combined list would reverse it across seasons whenever the source gives no
     * episode numbers. A season that fails to load is left out rather than failing the page.
     */
    private suspend fun seasonEpisodes(
        source: AnimeHttpSource,
        anime: SAnime,
    ): List<EpisodeEntry> {
        val seasons = source.getSeasonList(anime)
        val gate = Semaphore(MAX_PARALLEL_SEASONS)

        return coroutineScope {
            seasons
                .map { season ->
                    async {
                        val episodes = guarded("seasonEpisodes(${source.name})") {
                            gate.withPermit { source.getEpisodeList(season) }
                        }.orEmpty()

                        episodes.map { it.toEntry() }
                            .sortedEpisodes()
                            .inSeason(season.season_number)
                    }
                }
                .awaitAll()
                .flatten()
        }
    }

    // ----------------------------------------------------------- suggestions

    /**
     * Related-anime suggestions for a title.
     *
     * Two tiers, in the order Anikku uses:
     *
     *  1. **The source's own related feed** (`fetchRelatedAnimeList`). Best
     *     quality, because the site itself decided what is related — but most
     *     extensions do not implement it and throw.
     *  2. **A keyword search on the same source.** Titles are split into
     *     meaningful words and the longest is searched, which finds sequels and
     *     spin-offs sharing a franchise name.
     *
     * Fetched separately from [detail] rather than inline: tier 2 is a second
     * network round-trip, and blocking the detail screen on it would delay the
     * episode list for a section the user may never scroll to.
     */
    suspend fun suggestions(
        sourceId: Long,
        animeUrl: String,
        title: String,
    ): List<AnimeCard> = withContext(Dispatchers.IO) {
        val source = extensions.catalogueSourceById(sourceId)
            ?: return@withContext emptyList()
        val stub = SAnime.create().apply { url = animeUrl; this.title = title }

        val http = source as? AnimeHttpSource

        // Tier 1: the source's own related list.
        if (http?.disableRelatedAnimes != true) {
            val own = guarded("related(${source.name})") {
                withTimeout(SOURCE_TIMEOUT_MS) {
                    http?.fetchRelatedAnimeList(stub)
                }
            }.orEmpty()

            if (own.isNotEmpty()) return@withContext own.toCards(source, excluding = animeUrl)
        }

        // A source can veto searching entirely; without search neither remaining
        // tier can produce anything.
        if (http?.disableRelatedAnimesBySearch == true) return@withContext emptyList()

        // Tier 2: TMDB recommendations, resolved against this source.
        tmdbSuggestions(source, animeUrl, title).takeIf { it.isNotEmpty() }
            ?.let { return@withContext it }

        // Tier 3: longest-word keyword search. Weakest of the three, but it is
        // the only option for a title TMDB does not know.
        val keyword = title.toSearchKeyword() ?: return@withContext emptyList()

        val found = guarded("relatedSearch(${source.name})") {
            withTimeout(SOURCE_TIMEOUT_MS) {
                source.getSearchAnime(1, keyword, AnimeFilterList()).animes
            }
        }.orEmpty()

        found.toCards(source, excluding = animeUrl)
    }

    /**
     * TMDB recommendations, filtered to what this source actually carries.
     *
     * TMDB returns titles, not extension entries: they have no source URL and so
     * cannot be played directly. Each is therefore searched on the source and
     * dropped when it is not found, which keeps every card in the rail tappable
     * at the cost of a shorter rail.
     *
     * Uses TMDB's own poster rather than the source's, since it is generally the
     * cleaner artwork, but the source URL is what makes the card playable.
     */
    private suspend fun tmdbSuggestions(
        source: AnimeCatalogueSource,
        animeUrl: String,
        title: String,
    ): List<AnimeCard> {
        if (isShortReelsSource(source.id)) return emptyList()
        val art = guarded("tmdbLookup($title)") {
            tmdbArtwork(source.id, source.name, animeUrl, title)
        }
            ?: return emptyList()

        val recommended = guarded("tmdbRecs(${art.tmdbId})") {
            tmdb.recommendations(art.tmdbId, art.type)
        }.orEmpty()

        if (recommended.isEmpty()) return emptyList()

        // Probing is capped rather than unbounded: each candidate is a search
        // request against a third-party site, and more than a rail's worth is
        // wasted work. A little headroom covers the ones that will not resolve.
        return coroutineScope {
            recommended.take(MAX_SUGGESTIONS * 2)
                .map { suggestion -> async { suggestion.resolveOn(source, animeUrl) } }
                .awaitAll()
                .filterNotNull()
                .distinctBy { it.url }
                .take(MAX_SUGGESTIONS)
        }
    }

    /** Finds this TMDB title on [source], or null when the source lacks it. */
    private suspend fun TmdbSuggestion.resolveOn(
        source: AnimeCatalogueSource,
        excluding: String,
    ): AnimeCard? {
        val hits = guarded("resolve($title)") {
            withTimeout(RESOLVE_TIMEOUT_MS) {
                source.getSearchAnime(1, title, AnimeFilterList()).animes
            }
        }.orEmpty()

        // Require a real title match, not merely the source's first result:
        // most sources return something for any query, so taking the top hit
        // blindly would fill the rail with unrelated entries.
        val match = hits.firstOrNull { it.title.matchesLoosely(title) }
            ?: return null

        if (match.url == excluding) return null

        return match.toCard(source).copy(
            tmdbPosterUrl = posterUrl,
            backdropUrl = backdropUrl,
            tmdbId = tmdbId,
            year = year,
        )
    }

    /**
     * Compares titles after normalising case, punctuation and spacing.
     *
     * Sources and TMDB disagree constantly on colons, hyphens and season
     * suffixes, so exact equality rejects almost every real match while a bare
     * `contains` accepts far too much. Containment on the normalised forms is the
     * usable middle ground.
     */
    private fun String.matchesLoosely(other: String): Boolean {
        val a = normaliseForMatch()
        val b = other.normaliseForMatch()
        if (a.isEmpty() || b.isEmpty()) return false
        return a == b || a.contains(b) || b.contains(a)
    }

    private fun String.normaliseForMatch(): String = TmdbApi.cleanTitle(this)
        .lowercase()
        .filter { it.isLetterOrDigit() || it == ' ' }
        .replace(Regex("""\s+"""), " ")
        .trim()

    /**
     * Maps a source page to cards, dropping anything that cannot be rendered.
     *
     * Deduplicated by [AnimeCard.key] because the lazy lists are keyed on it and
     * Compose treats a repeated key as a fatal error, not a warning. Sources do
     * repeat entries - the same title under two seasons, or a paginated catalogue
     * whose ordering shifted between requests - so this has to be enforced here
     * rather than assumed of the extension.
     *
     * Blank titles are dropped for the same reason they are in `toCards`: a card
     * with no title is an unlabelled poster the user cannot identify.
     */
    private fun List<SAnime>.toUniqueCards(source: AnimeCatalogueSource): List<AnimeCard> =
        asSequence()
            .filter { it.title.isNotBlank() }
            .map { it.toCard(source) }
            .distinctBy { it.key }
            .toList()

    private fun List<SAnime>.toCards(
        source: AnimeCatalogueSource,
        excluding: String,
    ): List<AnimeCard> = asSequence()
        // Drop the title being viewed; a source's own related feed often
        // includes it, and search almost always does.
        .filter { it.url != excluding }
        .filter { it.title.isNotBlank() }
        .distinctBy { it.url }
        .take(MAX_SUGGESTIONS)
        .map { it.toCard(source) }
        .toList()

    /**
     * Picks a search term from a title.
     *
     * The longest word is used because that is the most distinctive part of a
     * franchise name; short words and generic season markers match everything.
     */
    private fun String.toSearchKeyword(): String? = TmdbApi.cleanTitle(this)
        .split(' ', ':', '-', '–', '·')
        .map { it.trim() }
        .filter { it.length >= MIN_KEYWORD_LENGTH }
        .filterNot { it.lowercase() in GENERIC_WORDS }
        .maxByOrNull { it.length }

    // -------------------------------------------------------------- playback

    /**
     * Resolves streams for an episode.
     *
     * The source's own ordering is kept. Extensions sort to put their configured
     * preference first - for example, promoting the configured quality -
     * and re-sorting by height here discarded that, so a source set to
     * 1080p still had 2160p chosen for it. Which stream actually plays is decided
     * from the viewer's setting in [space.nicart.watchbox.ui.player.PlayerViewModel],
     * and the picker shows the list as the source ordered it.
     */
    suspend fun streams(
        sourceId: Long,
        episodeUrl: String,
    ): Result<List<StreamOption>> = runCatching {
        val source = catalogueOrThrow(sourceId)

        withContext(Dispatchers.IO) {
            val stub = SEpisode.create().apply { url = episodeUrl }
            val options = if (source is AnimeHttpSource && servesHosters(source)) {
                // The last emission is the complete list.
                source.hosterStreams(stub).lastOrNull().orEmpty()
            } else {
                source.getVideoList(stub).map { it.toStreamOption() }
            }

            options
                .filter { it.url.isNotBlank() }
                .ifEmpty { error("This source returned no playable streams.") }
        }
    }

    /**
     * Resolves streams, emitting each batch as the source finds it.
     *
     * A source resolving several backends in parallel has playable streams long before the
     * slowest one answers, and [streams] cannot say so - it is one call returning one finished
     * list, so the viewer waits on a spinner for work that is already done. A source
     * implementing [ProgressiveVideoSource] reports them as they land instead.
     *
     * Every emission is cumulative and replaces the last, so a collector can treat each one as
     * the whole list rather than merging. Blank URLs are dropped per emission, since a source
     * may include a placeholder it later fills in.
     *
     * A lib 16 source is progressive by construction: its hosters answer one at a time, and
     * [hosterStreams] reports each as it lands.
     *
     * A source with neither emits exactly once, which makes this safe to use everywhere: the
     * caller sees the same result it would have got from [streams], just wrapped in a flow.
     * Failure is emitted as a [Result] rather than thrown, so a collector that already has
     * usable streams is not torn down by a later backend failing.
     */
    fun streamsFlow(
        sourceId: Long,
        episodeUrl: String,
    ): Flow<Result<List<StreamOption>>> =
        streamBatchesFlow(sourceId, episodeUrl).map { result -> result.map { it.streams } }

    /**
     * Resolves streams progressively, also carrying any hosters that failed with a Cloudflare
     * challenge so the player can show them in the server picker for manual verification.
     */
    fun streamBatchesFlow(
        sourceId: Long,
        episodeUrl: String,
    ): Flow<Result<StreamBatch>> = flow {
        val source = catalogueOrThrow(sourceId)
        val stub = SEpisode.create().apply { url = episodeUrl }

        val batches: Flow<StreamBatch> = when {
            source is AnimeHttpSource && servesHosters(source) -> source.hosterStreamBatches(stub)
            source is ProgressiveVideoSource -> source.getVideoListFlow(stub)
                .map { videos -> StreamBatch(streams = videos.map { it.toStreamOption() }) }
            else -> {
                emit(streams(sourceId, episodeUrl).map { StreamBatch(streams = it) })
                return@flow
            }
        }

        var emitted = false

        // Collected inside runCatching rather than mapped through it: an exception raised part
        // way through the flow must not discard the batches that already arrived.
        val outcome = runCatching {
            batches.collect { batch ->
                val options = batch.streams.filter { it.url.isNotBlank() }

                // Empty emissions are dropped rather than forwarded. A source may report
                // nothing on its first pass and find streams later, and passing that on would
                // show "no streams" and then contradict itself.
                if (options.isNotEmpty()) {
                    emitted = true
                    emit(
                        Result.success(
                            batch.copy(streams = options),
                        ),
                    )
                }
            }
        }

        // Only reported when nothing was ever emitted. A source whose last backend failed after
        // three others succeeded has still done its job.
        if (!emitted) {
            emit(
                Result.failure(
                    outcome.exceptionOrNull()
                        ?: IllegalStateException("This source returned no playable streams."),
                ),
            )
        }
    }.flowOn(Dispatchers.IO)

    /** Resolves a single server/hoster after manual browser verification using shared cookies. */
    suspend fun streamsForServer(
        sourceId: Long,
        episodeUrl: String,
        server: String,
    ): Result<List<StreamOption>> = withContext(Dispatchers.IO) {
        runCatching {
            val source = catalogueOrThrow(sourceId)
            val stub = SEpisode.create().apply { url = episodeUrl }
            val options = if (source is AnimeHttpSource && servesHosters(source)) {
                source.loadHosterByName(stub, server)
            } else {
                source.getVideoList(stub).map { it.toStreamOption() }
            }
            options.filter { it.url.isNotBlank() }
        }
    }

    // --------------------------------------------------------------- helpers

    private fun catalogueOrThrow(sourceId: Long): AnimeCatalogueSource =
        extensions.catalogueSourceById(sourceId)
            ?: error("That source is no longer installed.")

    fun hasSources(collection: SourceCollection = SourceCollection.ALL): Boolean =
        extensions.catalogueSources(collection).isNotEmpty()

    fun isShortReelsSource(sourceId: Long, savedSourceName: String = ""): Boolean =
        extensions.isShortReelsSource(sourceId, savedSourceName)

    /**
     * True for a source whose extension lists streams through hosters.
     *
     * A lib 16 source cannot answer `getVideoList(episode)` at all - the lib 16 API has no
     * such call - while a lib 14 one has nothing else, so the declared version decides.
     */
    private fun servesHosters(source: AnimeHttpSource): Boolean =
        (extensions.extensionForSource(source.id)?.libVersion ?: 0.0) >=
            ExtensionLoader.LIB_VERSION_HOSTERS

    /**
     * Runs extension code, swallowing failures.
     *
     * Deliberately catches [Throwable]: extensions are linked at runtime, so a
     * mismatch surfaces as `NoSuchMethodError` or `AbstractMethodError` rather
     * than an `Exception`, and one bad source should not break the whole feed.
     */
    private inline fun <T> guarded(
        what: String,
        sourceId: Long? = null,
        block: () -> T?,
    ): T? = try {
        block()
    } catch (t: Throwable) {
        sourceId?.let { sourceErrors[it] = t.friendlyMessage() }
        // Logged, not silently dropped: these are the failures that matter most
        // when diagnosing a source, and they arrive as NoSuchMethodError or
        // AbstractMethodError rather than Exception because extensions are
        // linked at runtime.
        android.util.Log.w(TAG, "$what failed: ${t::class.java.simpleName}: ${t.message}", t)
        null
    }

    /** Last failure per source, so the UI can explain an empty feed. */
    val sourceErrors: MutableMap<Long, String> = java.util.concurrent.ConcurrentHashMap()


    private companion object {
        const val TAG = "AnimeRepository"
        const val NO_SOURCES = "No sources installed yet."
        // A non-interactive Cloudflare check alone can take up to 30 seconds.
        // Home/search must not cancel it before the shared session is ready.
        const val SOURCE_TIMEOUT_MS = 45_000L
        const val MAX_SUGGESTIONS = 8

        /**
         * Caps the per-season still lookups for one title.
         *
         * A long-running show would otherwise issue a request per season on every
         * detail open. Later seasons simply keep the source's own titles.
         */
        const val MAX_SEASON_LOOKUPS = 12

        /**
         * Season episode lists fetched at once for a lib 16 entry split into seasons.
         *
         * Not a cap on how many are fetched: every season is needed for its tab, and the
         * sources that split seasons are mostly self-hosted servers. This only stops a long
         * show opening a connection per season at once.
         */
        const val MAX_PARALLEL_SEASONS = 4

        /**
         * Shorter than the general source timeout: this runs once per candidate
         * and a slow site must not stall the whole rail.
         */
        const val RESOLVE_TIMEOUT_MS = 8_000L
        const val MIN_KEYWORD_LENGTH = 4

        /** Words too common to distinguish one title from another. */
        val GENERIC_WORDS = setOf(
            "the", "and", "movie", "season", "part", "final", "special",
            "series", "story", "anime", "film", "episode", "chapter",
        )
        const val MAX_ROWS = 12
        const val MAX_HERO = 6

        /** Featured rail size. Sampled from the same pool as the hero, after it. */
        const val MAX_FEATURED = 8

        /** Length of the spotlight's shuffle window. */
        const val MILLIS_PER_DAY = 24L * 60 * 60 * 1000
    }
}

/**
 * Whether a source description contains prose, not just scraped metadata.
 *
 * Several sources build a description out of markdown metadata blocks - AniDB emits
 * `**Type:** TV | **Rating:** 7.4`, then `**Alternative Titles:**` and `**Links:**` -
 * and append the synopsis only if the page had one. A plain `isNotBlank` check
 * therefore reports a description for an entry that has no summary at all, which both
 * suppresses the TMDB overview fallback and puts raw markdown on the detail page.
 *
 * A paragraph counts as prose when it does not open with a markdown marker. Cheaper
 * and more robust than enumerating each source's labels, which differ per source and
 * change with any extension update.
 */
internal fun String.hasSummary(): Boolean = parseDescription(this).summary.isNotBlank()

/**
 * Turns a raw throwable into something a user can act on.
 *
 * Most source failures are the site refusing the request rather than a bug, so the
 * common network cases get plain wording; anything unexpected keeps its class name
 * because that is what makes an ABI mismatch identifiable.
 *
 * Top-level rather than private to the repository because the view models render
 * these strings directly. They previously fell back to `error.message`, which is
 * where "HTTP error 404" reached the screen - a message that reads like a bug in
 * the app when it actually means the source's API moved.
 */
internal fun Throwable.friendlyMessage(): String = when {
    this is javax.net.ssl.SSLException ->
        "TLS handshake failed - the site rejected the connection"
    this is java.net.UnknownHostException -> "Host not found"
    this is java.net.SocketTimeoutException ||
        this is kotlinx.coroutines.TimeoutCancellationException -> "Timed out"
    this is NoSuchMethodError || this is AbstractMethodError ||
        this is NoClassDefFoundError ->
        "Incompatible extension (${this::class.java.simpleName})"
    // "HTTP error 404" tells a user nothing they can act on. The status code is the
    // one piece of information that separates "this extension is out of date" from
    // "the site is blocking you" from "the site is down", and those need different
    // responses - only the first is fixed by updating the extension.
    this is HttpException -> when (code) {
        404 -> "Not found (404) - the site changed; this extension may need an update"
        401, 403 -> "Access denied ($code) - the site is blocking this request"
        429 -> "Rate limited (429) - too many requests; try again shortly"
        in 500..599 -> "The site is having problems ($code)"
        else -> "The site returned HTTP $code"
    }
    else -> message?.takeIf { it.isNotBlank() } ?: this::class.java.simpleName
}
