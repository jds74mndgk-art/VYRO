package com.nuvio.tv.data.tmdb

import com.nuvio.tv.core.logging.Log
import com.nuvio.tv.data.local.database.CachedMetadata
import com.nuvio.tv.data.local.database.MetadataCacheDao
import com.nuvio.tv.data.remote.api.TmdbApi
import com.nuvio.tv.data.remote.api.TmdbMovieAvailabilityResponse
import com.nuvio.tv.domain.model.ContentType
import com.nuvio.tv.domain.model.MetaPreview
import com.squareup.moshi.JsonDataException
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeParseException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

sealed interface FilmStatus {
    data object AtHome : FilmStatus

    /** [homeDate] is null while no date at home is known. */
    data class InCinema(val homeDate: LocalDate?) : FilmStatus
    data class Expected(val homeDate: LocalDate?) : FilmStatus
}

@Serializable
private data class FilmRelease(
    val homeDate: String? = null,
    val cinemaDate: String? = null,
    val onService: Boolean = false
)

/**
 * Tells whether a film can be watched at home: digital, on disc or on tv. Dutch dates count first, then
 * American ones. Without either, being offered by a streaming service is enough.
 */
@Singleton
class FilmReleaseRepository internal constructor(
    private val api: TmdbApi,
    private val cache: MetadataCacheDao,
    private val keyProvider: () -> String,
    private val nowMs: () -> Long
) {
    private val apiKey: String get() = keyProvider()

    @Inject
    constructor(api: TmdbApi, cache: MetadataCacheDao) : this(
        api, cache, { TmdbKey.value }, System::currentTimeMillis
    )

    private val json = Json { ignoreUnknownKeys = true }
    private val requests = Semaphore(MAX_REQUESTS)

    /** [firstRelease] is the date TMDB gives in lists. Returns null when the dates could not be read. */
    suspend fun status(filmId: Int, firstRelease: String?): FilmStatus? {
        val today = today()
        val first = firstRelease.toDate()
        // TMDB often has no home dates for older films, and those left the cinema long ago.
        if (first != null && first < today.minusYears(OLD_FILM_YEARS)) return FilmStatus.AtHome
        return release(filmId)?.status(today)
    }

    fun today(): LocalDate = Instant.ofEpochMilli(nowMs()).atZone(ZoneId.systemDefault()).toLocalDate()

    private fun FilmRelease.status(today: LocalDate): FilmStatus {
        val home = homeDate.toDate()
        val cinema = cinemaDate.toDate()
        return when {
            home != null && home <= today -> FilmStatus.AtHome
            home == null && onService -> FilmStatus.AtHome
            cinema != null && cinema <= today && cinema >= today.minusDays(CINEMA_RUN_DAYS) -> FilmStatus.InCinema(home)
            else -> FilmStatus.Expected(home)
        }
    }

    private suspend fun release(filmId: Int): FilmRelease? {
        if (apiKey.isBlank()) return null
        val key = "tmdb/release/$filmId"
        val cached = cache.get(key)
        val known = cached?.decode()
        if (known != null) {
            val age = nowMs() - cached.fetchedAtMs
            // Once at home a film stays there. Until then a date can appear or move any day.
            if (known.status(today()) == FilmStatus.AtHome || age in 0 until RECHECK_MS) return known
        }
        val fetched = requests.withPermit { fetch(filmId) } ?: return known
        cache.put(CachedMetadata(key, json.encodeToString(FilmRelease.serializer(), fetched), nowMs()))
        return fetched
    }

    private suspend fun fetch(filmId: Int): FilmRelease? = try {
        api.getMovieAvailability(filmId, apiKey).takeIf { it.isSuccessful }?.body()?.toRelease()
    } catch (e: IOException) {
        Log.w(TAG, "Release dates failed: ${e.javaClass.simpleName}")
        null
    } catch (e: JsonDataException) {
        Log.w(TAG, "Unexpected release dates", e)
        null
    }

    private fun TmdbMovieAvailabilityResponse.toRelease(): FilmRelease {
        val countries = releaseDates?.results.orEmpty().associateBy { it.iso31661 }
        fun earliest(types: Set<Int>) = COUNTRIES.firstNotNullOfOrNull { country ->
            countries[country]?.releaseDates.orEmpty()
                .filter { it.type in types }
                .mapNotNull { it.releaseDate.toDate() }
                .minOrNull()
        }
        return FilmRelease(
            homeDate = earliest(HOME_TYPES)?.toString(),
            cinemaDate = earliest(CINEMA_TYPES)?.toString(),
            // "Buy" is left out: stores already list films there for pre-order.
            onService = COUNTRIES.mapNotNull { watchProviders?.results?.get(it) }.any { offers ->
                listOf(offers.flatrate, offers.free, offers.ads, offers.rent).any { !it.isNullOrEmpty() }
            }
        )
    }

    private fun CachedMetadata.decode(): FilmRelease? = try {
        this@FilmReleaseRepository.json.decodeFromString(FilmRelease.serializer(), json)
    } catch (e: SerializationException) {
        null
    }

    private companion object {
        const val TAG = "FilmRelease"
        const val MAX_REQUESTS = 6
        const val OLD_FILM_YEARS = 2L
        const val CINEMA_RUN_DAYS = 120L
        val COUNTRIES = listOf("NL", "US")
        val HOME_TYPES = setOf(4, 5, 6)
        val CINEMA_TYPES = setOf(2, 3)
        val RECHECK_MS = TimeUnit.DAYS.toMillis(1)
    }
}

/** Keeps the series that started and the films that can be watched at home. Ids are `tmdb:<id>`. */
internal suspend fun FilmReleaseRepository.onlyAtHome(titles: List<MetaPreview>): List<MetaPreview> = coroutineScope {
    val today = today()
    titles.map { title ->
        async {
            val available = if (title.type == ContentType.MOVIE) {
                val id = title.id.removePrefix("tmdb:").toIntOrNull()
                id != null && status(id, title.released) == FilmStatus.AtHome
            } else {
                title.released.toDate()?.let { it <= today } == true
            }
            title.takeIf { available }
        }
    }.awaitAll().filterNotNull()
}

/** Reads the day from `yyyy-MM-dd`, with or without a time behind it. */
internal fun String?.toDate(): LocalDate? = try {
    this?.trim()?.take(10)?.takeIf { it.length == 10 }?.let(LocalDate::parse)
} catch (e: DateTimeParseException) {
    null
}
