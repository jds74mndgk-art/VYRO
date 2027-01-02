package com.nuvio.tv.data.tmdb

import com.nuvio.tv.data.artwork.ArtworkPicker
import com.nuvio.tv.data.local.TmdbSettingsDataStore
import com.nuvio.tv.data.local.database.MetadataCacheDao
import com.nuvio.tv.data.remote.api.TmdbAggregateCreditsResponse
import com.nuvio.tv.data.remote.api.TmdbApi
import com.nuvio.tv.data.remote.api.TmdbCreditsResponse
import com.nuvio.tv.data.remote.api.TmdbDiscoverResult
import com.nuvio.tv.data.remote.api.TmdbEpisode
import com.nuvio.tv.data.remote.api.TmdbPersonPageResponse
import com.nuvio.tv.data.remote.api.TmdbSeasonResponse
import com.nuvio.tv.data.remote.api.TmdbTitlePageResponse
import com.nuvio.tv.data.remote.api.TmdbVideoResult
import com.nuvio.tv.domain.model.ContentType
import com.nuvio.tv.domain.model.MetaCastMember
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.domain.model.MetaTrailer
import com.nuvio.tv.domain.model.PersonDetail
import com.nuvio.tv.domain.model.PosterShape
import com.nuvio.tv.domain.model.SeasonSummary
import com.nuvio.tv.domain.model.TitleDetail
import com.nuvio.tv.domain.model.Video
import com.nuvio.tv.domain.repository.DetailResult
import com.nuvio.tv.domain.repository.TitleDetailRepository
import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.JsonDataException
import com.squareup.moshi.Moshi
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import retrofit2.Response

/** Detail and person pages from TMDB. The answers are stored as they came, cut down to what is shown. */
@Singleton
class TmdbDetailRepository internal constructor(
    private val api: TmdbApi,
    dao: MetadataCacheDao,
    private val releases: FilmReleaseRepository,
    private val language: () -> String,
    private val keyProvider: () -> String,
    nowMs: () -> Long
) : TitleDetailRepository {
    @Inject
    constructor(
        api: TmdbApi,
        dao: MetadataCacheDao,
        releases: FilmReleaseRepository,
        settings: TmdbSettingsDataStore
    ) : this(
        api, dao, releases, { settings.settings.value.language }, { TmdbKey.value }, System::currentTimeMillis
    )

    private val apiKey: String get() = keyProvider()

    private val cache = TmdbCache(dao, nowMs)
    private val moshi = Moshi.Builder().build()
    private val titlePages = moshi.adapter(TmdbTitlePageResponse::class.java)
    private val seasonPages = moshi.adapter(TmdbSeasonResponse::class.java)
    private val personPages = moshi.adapter(TmdbPersonPageResponse::class.java)

    override suspend fun title(tmdbId: Int, type: ContentType): DetailResult<TitleDetail> {
        val isSeries = type == ContentType.SERIES || type == ContentType.TV
        val path = if (isSeries) "tv" else "movie"
        return load("title3/$path/$tmdbId", TITLE_FRESH_MS, titlePages, { it.trimmed() }) { language ->
            val languages = "${language.substringBefore('-')},en,null"
            if (isSeries) api.getTvPage(tmdbId, apiKey, language, languages, languages)
            else api.getMoviePage(tmdbId, apiKey, language, languages, languages)
        }.map { it.toDetail(isSeries) }
    }

    override suspend fun season(tmdbId: Int, season: Int, imdbId: String?): DetailResult<List<Video>> =
        load("season/$tmdbId/$season", SEASON_FRESH_MS, seasonPages, { it }) { language ->
            api.getTvSeasonDetails(tmdbId, season, apiKey, language)
        }.map { page ->
            val show = imdbId?.takeIf(String::isNotBlank) ?: "tmdb:$tmdbId"
            val poster = image(page.posterPath, "w500")
            page.episodes.orEmpty().mapNotNull { it.toVideo(show, season, poster) }
        }

    override suspend fun person(personId: Int): DetailResult<PersonDetail> =
        load("person/$personId", PERSON_FRESH_MS, personPages, { it }) { language ->
            api.getPersonPage(personId, apiKey, language)
        }.map { it.toPerson() }

    override suspend fun onlyAtHome(titles: List<MetaPreview>): List<MetaPreview> = releases.onlyAtHome(titles)

    private suspend fun <T> load(
        name: String,
        freshMs: Long,
        adapter: JsonAdapter<T>,
        trim: (T) -> T,
        request: suspend (language: String) -> Response<T>
    ): DetailResult<T> {
        if (apiKey.isBlank()) return DetailResult.MissingKey
        val language = language()
        return cache.load(
            key = "tmdb/$language/$name",
            freshMs = freshMs,
            encode = adapter::toJson,
            decode = { stored ->
                try {
                    adapter.fromJson(stored)
                } catch (e: IOException) {

                    null
                } catch (e: JsonDataException) {
                    null
                }
            },
            request = { request(language) },
            convert = trim
        )
    }

    private fun <T, R> DetailResult<T>.map(transform: (T) -> R): DetailResult<R> = when (this) {
        is DetailResult.Success -> DetailResult.Success(transform(value), isStale)
        DetailResult.MissingKey -> DetailResult.MissingKey
        DetailResult.InvalidKey -> DetailResult.InvalidKey
        DetailResult.NotFound -> DetailResult.NotFound
        DetailResult.Unavailable -> DetailResult.Unavailable
    }

    /** Long running series list thousands of people. */
    private fun TmdbTitlePageResponse.trimmed() = copy(
        credits = credits?.let { all ->
            TmdbCreditsResponse(all.cast?.take(MAX_CAST), all.crew?.filter { it.job == DIRECTOR })
        },
        aggregateCredits = aggregateCredits?.let { TmdbAggregateCreditsResponse(cast = it.cast?.take(MAX_CAST)) },
        images = images?.let { it.copy(backdrops = it.backdrops?.take(MAX_IMAGES), posters = it.posters?.take(MAX_IMAGES)) }
    )

    private fun TmdbTitlePageResponse.toDetail(isSeries: Boolean): TitleDetail {
        val released = (if (isSeries) firstAirDate else releaseDate).orNull()
        val similarResults = recommendations?.results.orEmpty().ifEmpty { similar?.results.orEmpty() }
        val type = if (isSeries) ContentType.SERIES else ContentType.MOVIE
        // The main poster and backdrop follow the app language; posters stay English.
        val englishApp = language().startsWith("en")
        val posters = ArtworkPicker.posters(images?.posters)
        val backdrops = ArtworkPicker.backdrops(images?.backdrops)
        val shownPoster = posterPath?.takeIf { englishApp } ?: posters.firstOrNull() ?: posterPath
        val shownBackdrop = backdrops.firstOrNull() ?: backdropPath
        return TitleDetail(
            tmdbId = id,
            type = type,
            imdbId = (imdbId ?: externalIds?.imdbId).orNull(),
            title = (title ?: name).orNull() ?: (originalTitle ?: originalName).orEmpty(),
            originalTitle = (originalTitle ?: originalName).orNull(),
            originalLanguage = originalLanguage.orNull(),
            description = overview.orNull(),
            poster = image(shownPoster, "w500"),
            backdrop = image(shownBackdrop, "w1280"),
            logo = image(ArtworkPicker.logo(images?.logos, originalLanguage.orNull()), "w500"),
            released = released,
            releaseInfo = years(released, isSeries),
            status = status.orNull(),
            runtimeMinutes = runtime?.takeIf { !isSeries && it > 0 },
            rating = voteAverage?.takeIf { (voteCount ?: 0) > 0 }?.toFloat(),
            genres = genres.orEmpty().map { it.name },
            genreIds = genres.orEmpty().map { it.id },
            ageRating = ageRating(isSeries),
            directors = if (isSeries) creators() else directors(),
            cast = if (isSeries) seriesCast() else filmCast(),
            seasons = seasons.orEmpty()
                .mapNotNull { season ->
                    val number = season.seasonNumber ?: return@mapNotNull null
                    val episodes = season.episodeCount?.takeIf { it > 0 } ?: return@mapNotNull null
                    SeasonSummary(
                        number, season.name.orNull(), episodes, season.airDate.orNull(),
                        image(season.posterPath, "w500")
                    )
                }
                .sortedBy { if (it.number == 0) Int.MAX_VALUE else it.number },
            trailers = trailers(videos?.results.orEmpty()),
            similar = similarResults
                .filter { it.id != id && it.posterPath != null }
                .mapNotNull { it.toPreview(type) }
                .distinctBy { it.id },
            artwork = artwork(shownPoster, shownBackdrop),
            posterChoices = posters.take(MAX_CHOICES).mapNotNull { image(it, "w500") },
            backdropChoices = backdrops.take(MAX_CHOICES).mapNotNull { image(it, "w1280") }
        )
    }

    /** A poster without text crops best, then any other poster, then another backdrop. */
    private fun TmdbTitlePageResponse.artwork(shownPoster: String?, shownBackdrop: String?): String? {
        val poster = ArtworkPicker.textlessPosters(images?.posters).firstOrNull { it != shownPoster }
            ?: ArtworkPicker.posters(images?.posters).firstOrNull { it != shownPoster }
        return image(poster, "w780")
            ?: image(ArtworkPicker.backdrops(images?.backdrops).firstOrNull { it != shownBackdrop }, "w1280")
    }

    private fun TmdbTitlePageResponse.filmCast() = credits?.cast.orEmpty().mapNotNull {
        person(it.id, it.name, it.character, it.profilePath)
    }.distinctBy { it.tmdbId }

    private fun TmdbTitlePageResponse.seriesCast() = aggregateCredits?.cast.orEmpty().mapNotNull { member ->
        val role = member.roles.orEmpty().maxByOrNull { it.episodeCount ?: 0 }?.character
        person(member.id, member.name, role, member.profilePath)
    }.distinctBy { it.tmdbId }

    private fun TmdbTitlePageResponse.directors() = credits?.crew.orEmpty()
        .filter { it.job == DIRECTOR }
        .mapNotNull { person(it.id, it.name, it.job, it.profilePath) }
        .distinctBy { it.tmdbId }

    private fun TmdbTitlePageResponse.creators() = createdBy.orEmpty()
        .mapNotNull { person(it.id, it.name, "Creator", it.profilePath) }
        .distinctBy { it.tmdbId }

    /** Without an id or a name there is no person page to open. */
    private fun person(id: Int?, name: String?, role: String?, photo: String?): MetaCastMember? {
        if (id == null || name.isNullOrBlank()) return null
        return MetaCastMember(name, role.orNull(), image(photo, "w185"), id)
    }

    private fun TmdbTitlePageResponse.ageRating(isSeries: Boolean): String? =
        RATING_COUNTRIES.firstNotNullOfOrNull { country ->
            if (isSeries) {
                contentRatings?.results.orEmpty().firstOrNull { it.iso31661 == country }?.rating.orNull()
            } else {
                releaseDates?.results.orEmpty().firstOrNull { it.iso31661 == country }
                    ?.releaseDates.orEmpty().firstNotNullOfOrNull { it.certification.orNull() }
            }
        }

    private fun TmdbTitlePageResponse.years(released: String?, isSeries: Boolean): String? {
        val start = released?.take(4) ?: return null
        if (!isSeries) return start
        val end = lastAirDate.orNull()?.take(4)
        return when {
            status != "Ended" && status != "Canceled" -> "$start-"
            end == null || end == start -> start
            else -> "$start-$end"
        }
    }

    private fun trailers(videos: List<TmdbVideoResult>): List<MetaTrailer> {
        val preferred = language().substringBefore('-')
        return videos
            .filter { it.site == "YouTube" && !it.key.isNullOrBlank() }
            .sortedWith(
                compareBy<TmdbVideoResult> { VIDEO_TYPES.indexOf(it.type).let { i -> if (i < 0) VIDEO_TYPES.size else i } }
                    .thenByDescending { it.iso6391 == preferred }
                    .thenByDescending { it.official == true }
                    .thenByDescending { it.publishedAt.orEmpty() }
            )
            .distinctBy { it.key }
            .map {
                MetaTrailer(
                    source = "TMDB",
                    type = it.type,
                    name = it.name.orNull(),
                    ytId = it.key,
                    lang = it.iso6391,
                    thumbnail = "https://i.ytimg.com/vi/${it.key}/hqdefault.jpg"
                )
            }
    }

    private fun TmdbEpisode.toVideo(show: String, season: Int, seasonPoster: String?): Video? {
        val number = episodeNumber ?: return null
        return Video(
            id = "$show:$season:$number",
            title = name.orNull() ?: "Episode $number",
            released = airDate.orNull(),
            thumbnail = image(stillPath, "w500"),
            season = season,
            episode = number,
            overview = overview.orNull(),
            runtime = runtime?.takeIf { it > 0 },
            seasonPoster = seasonPoster
        )
    }

    private fun TmdbDiscoverResult.toPreview(fallback: ContentType?): MetaPreview? {
        val type = when (mediaType) {
            "movie" -> ContentType.MOVIE
            "tv" -> ContentType.SERIES
            else -> fallback ?: return null
        }
        return preview(
            id, type, title ?: name, posterPath, backdropPath, overview,
            releaseDate ?: firstAirDate, voteAverage, voteCount
        )
    }

    private fun preview(
        id: Int,
        type: ContentType,
        name: String?,
        poster: String?,
        backdrop: String?,
        overview: String?,
        date: String?,
        vote: Double?,
        votes: Int?
    ): MetaPreview? {
        if (name.isNullOrBlank()) return null
        return MetaPreview(
            id = "tmdb:$id",
            type = type,
            name = name,
            poster = image(poster, "w500"),
            posterShape = PosterShape.POSTER,
            background = image(backdrop, "w1280"),
            logo = null,
            description = overview.orNull(),
            releaseInfo = date.orNull()?.take(4),
            released = date.orNull(),
            imdbRating = vote?.takeIf { it > 0 }?.toFloat(),
            voteCount = votes ?: 0,
            genres = emptyList()
        )
    }

    private fun TmdbPersonPageResponse.toPerson(): PersonDetail {
        val acting = credits?.cast.orEmpty()
            // A guest on a talk show or in the news is not what someone is known for.
            .filter { credit -> credit.genreIds.orEmpty().none { it in APPEARANCE_GENRES } }
            .filter { it.posterPath != null }
            .mapNotNull { c ->
                val type = creditType(c.mediaType) ?: return@mapNotNull null
                preview(
                    c.id, type, c.title ?: c.name, c.posterPath, c.backdropPath, c.overview,
                    c.releaseDate ?: c.firstAirDate, c.voteAverage, c.voteCount
                )
            }
        val making = credits?.crew.orEmpty()
            .filter { it.posterPath != null && (it.job == DIRECTOR || it.job in WRITING_JOBS) }
            .mapNotNull { c ->
                val type = creditType(c.mediaType) ?: return@mapNotNull null
                preview(
                    c.id, type, c.title ?: c.name, c.posterPath, c.backdropPath, c.overview,
                    c.releaseDate ?: c.firstAirDate, c.voteAverage, c.voteCount
                )
            }
        val isActor = knownForDepartment == null || knownForDepartment == "Acting"
        val known = (if (isActor) acting.ifEmpty { making } else making.ifEmpty { acting })
            .sortedByDescending { it.voteCount }
            .distinctBy { it.type to it.id }
        val genres = credits?.cast.orEmpty().map { Triple(it.mediaType, it.id, it.genreIds) } +
            credits?.crew.orEmpty().map { Triple(it.mediaType, it.id, it.genreIds) }
        return PersonDetail(
            tmdbId = id,
            name = name.orEmpty(),
            biography = biography.orNull(),
            birthday = birthday.orNull(),
            deathday = deathday.orNull(),
            placeOfBirth = placeOfBirth.orNull(),
            profilePhoto = image(profilePath, "w500"),
            knownFor = knownForDepartment.orNull(),
            movieCredits = known.filter { it.type == ContentType.MOVIE },
            tvCredits = known.filter { it.type == ContentType.SERIES },
            creditGenres = genres.mapNotNull { (mediaType, id, ids) ->
                creditType(mediaType)?.let { (it to "tmdb:$id") to ids.orEmpty() }
            }.toMap()
        )
    }

    private fun creditType(mediaType: String?) = when (mediaType) {
        "movie" -> ContentType.MOVIE
        "tv" -> ContentType.SERIES
        else -> null
    }

    private fun image(path: String?, size: String): String? =
        path.orNull()?.let { "https://image.tmdb.org/t/p/$size$it" }

    private fun String?.orNull(): String? = this?.trim()?.takeIf(String::isNotEmpty)

    private companion object {
        const val MAX_CAST = 100
        const val MAX_IMAGES = 30
        const val MAX_CHOICES = 10
        const val DIRECTOR = "Director"
        val WRITING_JOBS = setOf("Writer", "Screenplay", "Creator")

        /** News and talk shows. */
        val APPEARANCE_GENRES = setOf(10763, 10767)
        val RATING_COUNTRIES = listOf("NL", "US")
        val VIDEO_TYPES = listOf("Trailer", "Teaser", "Clip", "Featurette", "Behind the Scenes")
        val TITLE_FRESH_MS = TimeUnit.DAYS.toMillis(1)
        val SEASON_FRESH_MS = TimeUnit.HOURS.toMillis(6)
        val PERSON_FRESH_MS = TimeUnit.DAYS.toMillis(7)
    }
}
