package com.nuvio.tv.data.tmdb

import com.nuvio.tv.data.local.database.CachedMetadata
import com.nuvio.tv.data.local.database.MetadataCacheDao
import com.nuvio.tv.data.remote.api.TmdbApi
import com.nuvio.tv.domain.model.ContentType
import com.nuvio.tv.domain.repository.DetailResult
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory

class TmdbDetailRepositoryTest {
    private class MemoryCache : MetadataCacheDao {
        val entries = mutableMapOf<String, CachedMetadata>()
        override suspend fun get(key: String) = entries[key]
        override suspend fun put(entry: CachedMetadata) { entries[entry.key] = entry }
        override suspend fun deleteFetchedBefore(timeMs: Long) { entries.values.removeAll { it.fetchedAtMs < timeMs } }
    }

    private val cache = MemoryCache()
    private val paths = mutableListOf<String>()
    private var code = 200
    private var body = "{}"
    private var now = LocalDate.of(2027, 1, 2).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private val client = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
        paths += chain.request().url.encodedPath
        Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(code).message("x")
            .body(body.toResponseBody("application/json".toMediaType())).build()
    }).build()
    private val api = Retrofit.Builder().baseUrl("https://tmdb.test/3/").client(client)
        .addConverterFactory(MoshiConverterFactory.create(Moshi.Builder().add(KotlinJsonAdapterFactory()).build()))
        .build().create(TmdbApi::class.java)

    private fun repository(key: String = "KEY") = TmdbDetailRepository(
        api, cache, FilmReleaseRepository(api, cache, { key }, { now }), { "en" }, { key }, { now }
    )

    private val series = """{"id":7,"name":"Northern Light","original_name":"Noorderlicht","first_air_date":"2025-03-01",
        "last_air_date":"2026-03-01","status":"Returning Series","vote_average":8.7,"vote_count":40,
        "external_ids":{"imdb_id":"tt7"},"created_by":[{"id":1,"name":"Sanne"}],
        "seasons":[{"season_number":0,"episode_count":2},{"season_number":1,"episode_count":6},{"season_number":2,"episode_count":0}],
        "aggregate_credits":{"cast":[{"id":2,"name":"Lotte","roles":[{"character":"Extra","episode_count":1},{"character":"Mila","episode_count":6}]},{"name":"No id"}]},
        "content_ratings":{"results":[{"iso_3166_1":"US","rating":"TV-14"},{"iso_3166_1":"NL","rating":"16"}]},
        "images":{"logos":[{"file_path":"/nl.png","iso_639_1":"nl"},{"file_path":"/en.png","iso_639_1":"en"}]},
        "videos":{"results":[{"key":"clip","site":"YouTube","type":"Clip"},{"key":"v","site":"Vimeo","type":"Trailer"},{"key":"tr","site":"YouTube","type":"Trailer"}]},
        "recommendations":{"results":[]},
        "similar":{"results":[{"id":7,"name":"Itself","poster_path":"/a.jpg"},{"id":8,"name":"Other","poster_path":"/b.jpg"},{"id":9,"name":"No poster"}]}}"""

    private fun <T> DetailResult<T>.value() = (this as DetailResult.Success).value

    @Test
    fun `a series page comes from one request`() = runTest {
        body = series
        val detail = repository().title(7, ContentType.SERIES).value()
        assertEquals(listOf("/3/tv/7"), paths)
        assertEquals("tt7", detail.imdbId)
        assertEquals("2025-", detail.releaseInfo)
        assertEquals("16", detail.ageRating)
        assertEquals(listOf("Sanne"), detail.directors.map { it.name })
        assertEquals(listOf("Lotte" to "Mila"), detail.cast.map { it.name to it.character })
        assertEquals(listOf(1, 0), detail.seasons.map { it.number })
        assertEquals(listOf("tr", "clip"), detail.trailers.map { it.ytId })
        assertEquals(listOf("tmdb:8"), detail.similar.map { it.id })
        assertEquals(ContentType.SERIES, detail.similar.single().type)
        assertTrue(detail.logo!!.endsWith("/en.png"))
    }

    @Test
    fun `missing fields leave a usable film page`() = runTest {
        body = """{"id":3,"original_title":"Untitled","vote_average":0.0,"vote_count":0}"""
        val detail = repository().title(3, ContentType.MOVIE).value()
        assertEquals("Untitled", detail.title)
        assertNull(detail.rating)
        assertNull(detail.releaseInfo)
        assertNull(detail.poster)
        assertTrue(detail.cast.isEmpty() && detail.similar.isEmpty() && detail.trailers.isEmpty())
    }

    @Test
    fun `a stored page is used again and covers an outage`() = runTest {
        body = series
        val first = repository().title(7, ContentType.SERIES).value()
        assertEquals(first, repository().title(7, ContentType.SERIES).value())
        assertEquals(1, paths.size)
        now += TimeUnit.DAYS.toMillis(2)
        code = 500
        val stale = repository().title(7, ContentType.SERIES) as DetailResult.Success
        assertTrue(stale.isStale)
        assertEquals(first, stale.value)
    }

    @Test
    fun `the detail picture differs from the poster and has no text if it can`() = runTest {
        body = """{"id":3,"title":"Film","poster_path":"/main.jpg","images":{"posters":[
            {"file_path":"/main.jpg"},{"file_path":"/en.jpg","iso_639_1":"en"},{"file_path":"/plain.jpg"}]}}"""
        assertTrue(repository().title(3, ContentType.MOVIE).value().artwork!!.endsWith("/plain.jpg"))
    }

    @Test
    fun `episodes carry the id that addons know`() = runTest {
        body = """{"season_number":2,"episodes":[{"episode_number":1,"name":"Signal","runtime":48,"still_path":"/s.jpg"},{"episode_number":2}]}"""
        val episodes = repository().season(7, 2, "tt7").value()
        assertEquals(listOf("/3/tv/7/season/2"), paths)
        assertEquals(listOf("tt7:2:1", "tt7:2:2"), episodes.map { it.id })
        assertEquals(listOf("Signal", "Episode 2"), episodes.map { it.title })
        assertEquals("tmdb:7:2:1", repository().season(7, 2, null).value().first().id)
    }

    @Test
    fun `a person's best known work comes first and talk shows are left out`() = runTest {
        body = """{"id":5,"name":"Eva","known_for_department":"Acting","combined_credits":{"cast":[
            {"id":1,"media_type":"movie","title":"Small","poster_path":"/a.jpg","vote_count":5},
            {"id":2,"media_type":"tv","name":"Talk","poster_path":"/b.jpg","genre_ids":[10767],"vote_count":900},
            {"id":3,"media_type":"movie","title":"Big","poster_path":"/c.jpg","vote_count":500},
            {"id":3,"media_type":"movie","title":"Big","poster_path":"/c.jpg","vote_count":500},
            {"id":4,"media_type":"tv","name":"Show","poster_path":"/d.jpg","vote_count":50}]}}"""
        val person = repository().person(5).value()
        assertEquals(listOf("/3/person/5"), paths)
        assertEquals(listOf("Big", "Small"), person.movieCredits.map { it.name })
        assertEquals(listOf("Show"), person.tvCredits.map { it.name })
    }

    @Test
    fun `failures are told apart`() = runTest {
        assertEquals(DetailResult.MissingKey, repository("").title(1, ContentType.MOVIE))
        assertTrue(paths.isEmpty())
        code = 401
        assertEquals(DetailResult.InvalidKey, repository().person(1))
        code = 404
        assertEquals(DetailResult.NotFound, repository().person(1))
        code = 503
        assertEquals(DetailResult.Unavailable, repository().person(1))
    }

    @Test
    fun `series that have yet to start are not at home`() = runTest {
        body = """{"id":7,"name":"Show","recommendations":{"results":[
            {"id":1,"media_type":"tv","name":"Old","poster_path":"/a.jpg","first_air_date":"2020-01-01"},
            {"id":2,"media_type":"tv","name":"Later","poster_path":"/b.jpg","first_air_date":"2028-01-01"},
            {"id":3,"media_type":"movie","title":"Classic","poster_path":"/c.jpg","release_date":"1999-01-01"}]}}"""
        val repository = repository()
        val similar = repository.title(7, ContentType.SERIES).value().similar
        assertEquals(listOf("Old", "Classic"), repository.onlyAtHome(similar).map { it.name })
        assertEquals(listOf("/3/tv/7"), paths)
    }
}
