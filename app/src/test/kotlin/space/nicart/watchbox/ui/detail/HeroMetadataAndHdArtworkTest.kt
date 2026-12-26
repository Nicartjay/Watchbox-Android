package space.nicart.watchbox.ui.detail

import org.junit.Assert.assertEquals
import org.junit.Test
import space.nicart.watchbox.data.remote.PosterCandidate
import space.nicart.watchbox.data.remote.TmdbArtwork
import space.nicart.watchbox.data.remote.TmdbExtras
import space.nicart.watchbox.data.remote.TmdbType
import space.nicart.watchbox.data.remote.pickBestHdTextlessPoster
import space.nicart.watchbox.domain.AnimeCard
import space.nicart.watchbox.domain.AnimeDetail
import space.nicart.watchbox.domain.AnimeStatus
import space.nicart.watchbox.domain.EpisodeEntry
import space.nicart.watchbox.domain.upgradeTmdbImageUrl
import space.nicart.watchbox.ui.home.buildHomeHeroMetaParts

class HeroMetadataAndHdArtworkTest {

    @Test
    fun `portraitHeroImage upgrades cached TMDB w500 posters to original HD`() {
        val detail = AnimeDetail(
            sourceId = 1L,
            sourceName = "Source",
            url = "/movie/10",
            title = "Dunkirk",
            posterUrl = "https://image.tmdb.org/t/p/w500/poster.jpg",
            backdropUrl = "https://image.tmdb.org/t/p/w1280/backdrop.jpg",
            description = "",
            author = null,
            artist = null,
            genres = emptyList(),
            status = AnimeStatus.COMPLETED,
            episodes = emptyList(),
        )

        assertEquals(
            "https://image.tmdb.org/t/p/original/poster.jpg",
            detail.portraitHeroImage,
        )
        assertEquals(
            "https://image.tmdb.org/t/p/original/backdrop.jpg",
            detail.fullBleedHeroImage,
        )
    }

    @Test
    fun `portraitHeroImage prefers explicit original heroPosterUrl over fallback`() {
        val detail = AnimeDetail(
            sourceId = 1L,
            sourceName = "Source",
            url = "/movie/10",
            title = "Dunkirk",
            posterUrl = "https://image.tmdb.org/t/p/w500/poster.jpg",
            heroPosterUrl = "https://image.tmdb.org/t/p/original/textless.jpg",
            description = "",
            author = null,
            artist = null,
            genres = emptyList(),
            status = AnimeStatus.COMPLETED,
            episodes = emptyList(),
        )

        assertEquals(
            "https://image.tmdb.org/t/p/original/textless.jpg",
            detail.portraitHeroImage,
        )
    }

    @Test
    fun `tmdbArtwork resolvedHdPosterUrl upgrades cached w500 when hdPosterUrl is absent`() {
        val cached = TmdbArtwork(
            tmdbId = 1,
            type = TmdbType.MOVIE,
            title = "Dunkirk",
            backdropUrl = null,
            heroBackdropUrl = null,
            cardBackdropUrl = null,
            posterUrl = "https://image.tmdb.org/t/p/w500/abc.jpg",
            hdPosterUrl = null,
            logoUrl = null,
            overview = "",
            year = "2017",
            rating = 7.5,
            genres = emptyList(),
            seasonCount = 0,
        )
        assertEquals(
            "https://image.tmdb.org/t/p/original/abc.jpg",
            cached.resolvedHdPosterUrl(),
        )
    }

    @Test
    fun `buildHomeHeroMetaParts includes year and content type below logo`() {
        val movie = AnimeCard(
            sourceId = 1L,
            url = "/movie/1",
            title = "Dune",
            posterUrl = null,
            sourceName = "CineStream",
            tmdbId = 438631,
            year = "2024",
            genres = listOf("Sci-Fi", "Adventure"),
            rating = 8.4,
            isMovie = true,
        )
        assertEquals(listOf("2024", "Movie"), buildHomeHeroMetaParts(movie))

        val series = movie.copy(isMovie = false)
        assertEquals(listOf("2024", "TV"), buildHomeHeroMetaParts(series))
    }

    @Test
    fun `buildDetailHeroMeta formats certification, year, hours-minutes runtime, episodes and status`() {
        val movieDetail = AnimeDetail(
            sourceId = 1L,
            sourceName = "CineStream",
            url = "/movie/1",
            title = "Star Wars",
            posterUrl = null,
            year = "2017",
            description = "",
            author = null,
            artist = null,
            genres = emptyList(),
            status = AnimeStatus.COMPLETED,
            episodes = listOf(
                EpisodeEntry(
                    url = "/ep/1",
                    name = "Movie",
                    number = 1f,
                    dateUpload = 0L,
                    scanlator = null,
                    runtimeMinutes = 152,
                ),
            ),
            extras = TmdbExtras(certification = "PG-13"),
        )
        assertEquals(
            "PG-13  ·  2017  ·  2h 32m  ·  Movie  ·  CineStream",
            buildDetailHeroMeta(movieDetail),
        )

        val seriesDetail = movieDetail.copy(
            episodes = listOf(
                EpisodeEntry(
                    url = "/ep/1",
                    name = "Ep 1",
                    number = 1f,
                    dateUpload = 0L,
                    scanlator = null,
                    runtimeMinutes = 48,
                ),
                EpisodeEntry(
                    url = "/ep/2",
                    name = "Ep 2",
                    number = 2f,
                    dateUpload = 0L,
                    scanlator = null,
                    runtimeMinutes = 48,
                ),
            ),
            status = AnimeStatus.ONGOING,
            extras = TmdbExtras(certification = "TV-MA"),
        )
        assertEquals(
            "TV-MA  ·  2017  ·  48m  ·  2 eps  ·  Ongoing  ·  CineStream",
            buildDetailHeroMeta(seriesDetail),
        )
    }

    @Test
    fun `upgradeTmdbImageUrl upgrades any TMDB size segment to original and leaves non-TMDB intact`() {
        assertEquals(
            "https://image.tmdb.org/t/p/original/abc.jpg",
            upgradeTmdbImageUrl("https://image.tmdb.org/t/p/w185/abc.jpg"),
        )
        assertEquals(
            "https://image.tmdb.org/t/p/original/abc.jpg",
            upgradeTmdbImageUrl("https://image.tmdb.org/t/p/w342/abc.jpg"),
        )
        assertEquals(
            "https://image.tmdb.org/t/p/original/abc.jpg",
            upgradeTmdbImageUrl("https://image.tmdb.org/t/p/w780/abc.jpg"),
        )
        assertEquals(
            "https://image.tmdb.org/t/p/original/abc.jpg",
            upgradeTmdbImageUrl("https://image.tmdb.org/t/p/h632/abc.jpg"),
        )
        assertEquals(
            "https://cdn.example.com/posters/w500/show.jpg",
            upgradeTmdbImageUrl("https://cdn.example.com/posters/w500/show.jpg"),
        )
    }

    @Test
    fun `pickBestHdTextlessPoster prefers HD resolution over low-res higher-voted fan uploads`() {
        val lowRes = PosterCandidate("/low.jpg", width = 500, height = 750, voteAverage = 9.9)
        val hdPoster = PosterCandidate("/hd.jpg", width = 2000, height = 3000, voteAverage = 5.4)
        val svg = PosterCandidate("/vec.svg", width = 3000, height = 4500, voteAverage = 10.0)

        assertEquals("/hd.jpg", pickBestHdTextlessPoster(listOf(lowRes, hdPoster, svg)))
    }
}
