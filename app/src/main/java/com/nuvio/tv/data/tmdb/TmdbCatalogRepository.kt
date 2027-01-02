package com.nuvio.tv.data.tmdb

import com.nuvio.tv.BuildConfig
import com.nuvio.tv.core.logging.Log
import com.nuvio.tv.data.local.TmdbSettingsDataStore
import com.nuvio.tv.data.local.database.CachedMetadata
import com.nuvio.tv.data.local.database.MetadataCacheDao
import com.nuvio.tv.data.remote.api.TmdbApi
import com.nuvio.tv.data.remote.api.TmdbDiscoverResponse
import com.nuvio.tv.data.remote.api.TmdbDiscoverResult
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import retrofit2.Response

enum class TmdbMediaType(val path: String) { MOVIE("movie"), TV("tv") }

enum class TmdbTrendingWindow(val path: String) { DAY("day"), WEEK("week") }

@Serializable
sealed interface TmdbItem {
    val id: Int
}

@Serializable
@SerialName("title")
data class TmdbTitle(
    override val id: Int,
    val type: TmdbMediaType,
    val title: String,
    val originalTitle: String? = null,
    val overview: String? = null,
    val posterPath: String? = null,
    val backdropPath: String? = null,
    /** First release or first broadcast, as `yyyy-MM-dd`. Says nothing about being available at home. */
    val date: String? = null,
    val voteAverage: Double? = null,
    val voteCount: Int = 0,
    val popularity: Double = 0.0,
    val genreIds: List<Int> = emptyList()
) : TmdbItem

@Serializable
@SerialName("person")
data class TmdbPerson(
    override val id: Int,
    val name: String,
    val profilePath: String? = null,
    val popularity: Double = 0.0
) : TmdbItem

/** Filters for a list that TMDB has no ready-made version of. Dates are `yyyy-MM-dd`. */
data class TmdbDiscoverQuery(
    val type: TmdbMediaType,
    /** Only titles on a streaming service in this country. */
    val streamingIn: String? = null,
    val firstReleaseFrom: String? = null,
    val minRating: Double? = null,
    val minVotes: Int? = null,
    val withoutGenres: String? = null
)

/** Films with a release of one of [types] in [region] between two dates. */
data class TmdbReleaseQuery(
    val region: String,
    val types: String,
    val from: String? = null,
    val to: String? = null,
    val minVotes: Int? = null
)

@Serializable
data class TmdbPage(val items: List<TmdbItem>, val page: Int, val totalPages: Int)

sealed interface TmdbResult {
    /** [isStale] means TMDB could not be reached and an older answer is shown. */
    data class Success(val page: TmdbPage, val isStale: Boolean = false) : TmdbResult
    data object MissingKey : TmdbResult
    data object InvalidKey : TmdbResult
    data object Unavailable : TmdbResult
}

/** Lists and search from TMDB, kept in the database so the app opens fast and works through a short outage. */
@Singleton
class TmdbCatalogRepository internal constructor(
    private val api: TmdbApi,
    private val cache: MetadataCacheDao,
    private val language: () -> String,
    private val apiKey: String,
    private val nowMs: () -> Long
) {
    @Inject
    constructor(api: TmdbApi, cache: MetadataCacheDao, settings: TmdbSettingsDataStore) : this(
        api = api,
        cache = cache,
        language = { settings.settings.value.language },
        apiKey = BuildConfig.TMDB_API_KEY,
        nowMs = System::currentTimeMillis
    )

    private val json = Json {
        ignoreUnknownKeys = true
        classDiscriminator = "kind"
    }

    @Volatile
    private var lastCleanupMs = 0L

    /** Films and series together, in the order of TMDB. */
    suspend fun trendingAll(window: TmdbTrendingWindow, page: Int = 1): TmdbResult =
        load("trending/all/${window.path}", page, LIST_FRESH_MS, null) { key, language ->
            api.getTrending("all", window.path, key, language, page)
        }

    suspend fun trending(type: TmdbMediaType, window: TmdbTrendingWindow, page: Int = 1): TmdbResult =
        load("trending/${type.path}/${window.path}", page, LIST_FRESH_MS, type) { key, language ->
            api.getTrending(type.path, window.path, key, language, page)
        }

    suspend fun popular(type: TmdbMediaType, page: Int = 1): TmdbResult =
        load("popular/${type.path}", page, LIST_FRESH_MS, type) { key, language ->
            api.getPopular(type.path, key, language, page)
        }

    suspend fun topRated(type: TmdbMediaType, page: Int = 1): TmdbResult =
        load("top_rated/${type.path}", page, LIST_FRESH_MS, type) { key, language ->
            api.getTopRated(type.path, key, language, page)
        }

    suspend fun recommendations(type: TmdbMediaType, id: Int): TmdbResult =
        load("recommendations/${type.path}/$id", 1, SEARCH_FRESH_MS, type) { key, language ->
            api.getRecommendedTitles(type.path, id, key, language)
        }

    /** Most popular first. */
    suspend fun discover(query: TmdbDiscoverQuery, page: Int = 1): TmdbResult =
        load("discover/$query", page, LIST_FRESH_MS, query.type) { key, language ->
            val offers = query.streamingIn?.let { "flatrate|free|ads" }
            when (query.type) {
                TmdbMediaType.MOVIE -> api.discoverMovies(
                    apiKey = key,
                    language = language,
                    page = page,
                    sortBy = SORT_POPULAR,
                    voteCountGte = query.minVotes,
                    releaseDateGte = query.firstReleaseFrom,
                    voteAverageGte = query.minRating,
                    watchRegion = query.streamingIn,
                    withWatchMonetizationTypes = offers,
                    withoutGenres = query.withoutGenres
                )
                TmdbMediaType.TV -> api.discoverTv(
                    apiKey = key,
                    language = language,
                    page = page,
                    sortBy = SORT_POPULAR,
                    voteCountGte = query.minVotes,
                    firstAirDateGte = query.firstReleaseFrom,
                    voteAverageGte = query.minRating,
                    watchRegion = query.streamingIn,
                    withWatchMonetizationTypes = offers,
                    withoutGenres = query.withoutGenres
                )
            }
        }

    /** Most popular first. */
    suspend fun filmReleases(query: TmdbReleaseQuery, page: Int = 1): TmdbResult =
        load("releases/$query", page, LIST_FRESH_MS, TmdbMediaType.MOVIE) { key, language ->
            api.discoverReleases(
                key, language, page, SORT_POPULAR, query.region, query.types, query.from, query.to, query.minVotes
            )
        }

    /** Films, series and people together, in the order of TMDB. */
    suspend fun search(query: String, page: Int = 1): TmdbResult {
        val cleaned = query.trim().replace(Regex("\\s+"), " ")
        if (cleaned.isEmpty()) return TmdbResult.Success(TmdbPage(emptyList(), 1, 1))
        return load("search/${cleaned.lowercase()}", page, SEARCH_FRESH_MS, null) { key, language ->
            api.searchMulti(key, cleaned, language, page)
        }
    }

    private suspend fun load(
        name: String,
        page: Int,
        freshMs: Long,
        type: TmdbMediaType?,
        request: suspend (apiKey: String, language: String) -> Response<TmdbDiscoverResponse>
    ): TmdbResult {
        if (apiKey.isBlank()) return TmdbResult.MissingKey
        val language = language()
        val key = "tmdb/$language/$name/$page"
        val cached = cache.get(key)?.takeIf { nowMs() - it.fetchedAtMs in 0 until KEEP_MS }
        if (cached != null && nowMs() - cached.fetchedAtMs < freshMs) {
            cached.decode()?.let { return TmdbResult.Success(it) }
        }

        val failure = try {
            val response = request(apiKey, language)
            val body = response.body()
            if (response.isSuccessful && body != null) {
                val result = body.toPage(type, page)
                cache.put(CachedMetadata(key, json.encodeToString(TmdbPage.serializer(), result), nowMs()))
                cleanUp()
                return TmdbResult.Success(result)
            }
            if (response.code() == 401) TmdbResult.InvalidKey else TmdbResult.Unavailable
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            Log.w(TAG, "Request $name failed: ${e.javaClass.simpleName}")
            TmdbResult.Unavailable
        } catch (e: com.squareup.moshi.JsonDataException) {
            Log.w(TAG, "Unexpected answer for $name", e)
            TmdbResult.Unavailable
        }
        if (failure == TmdbResult.InvalidKey) return failure
        return cached?.decode()?.let { TmdbResult.Success(it, isStale = true) } ?: failure
    }

    private suspend fun cleanUp() {
        if (nowMs() - lastCleanupMs < TimeUnit.DAYS.toMillis(1)) return
        lastCleanupMs = nowMs()
        cache.deleteFetchedBefore(nowMs() - KEEP_MS)
    }

    private fun CachedMetadata.decode(): TmdbPage? = try {
        this@TmdbCatalogRepository.json.decodeFromString(TmdbPage.serializer(), json)
    } catch (e: SerializationException) {
        null
    }

    private fun TmdbDiscoverResponse.toPage(type: TmdbMediaType?, requestedPage: Int) = TmdbPage(
        items = results.orEmpty().mapNotNull { it.toItem(type) }.distinctBy { it::class to it.id to (it as? TmdbTitle)?.type },
        page = page ?: requestedPage,
        totalPages = totalPages ?: 1
    )

    private fun TmdbDiscoverResult.toItem(knownType: TmdbMediaType?): TmdbItem? {
        val name = (title ?: name)?.takeIf(String::isNotBlank) ?: return null
        if (knownType == null && mediaType == "person") {
            return TmdbPerson(id, name, profilePath, popularity ?: 0.0)
        }
        val type = knownType ?: TmdbMediaType.entries.firstOrNull { it.path == mediaType } ?: return null
        return TmdbTitle(
            id = id,
            type = type,
            title = name,
            originalTitle = originalTitle ?: originalName,
            overview = overview?.takeIf(String::isNotBlank),
            posterPath = posterPath,
            backdropPath = backdropPath,
            date = (releaseDate ?: firstAirDate)?.takeIf(String::isNotBlank),
            voteAverage = voteAverage,
            voteCount = voteCount ?: 0,
            popularity = popularity ?: 0.0,
            genreIds = genreIds.orEmpty()
        )
    }

    private companion object {
        const val TAG = "TmdbCatalog"
        const val SORT_POPULAR = "popularity.desc"
        val LIST_FRESH_MS = TimeUnit.HOURS.toMillis(6)
        val SEARCH_FRESH_MS = TimeUnit.DAYS.toMillis(1)
        val KEEP_MS = TimeUnit.DAYS.toMillis(30)
    }
}
