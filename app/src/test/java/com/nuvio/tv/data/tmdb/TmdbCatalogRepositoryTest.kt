package com.nuvio.tv.data.tmdb

import com.nuvio.tv.data.local.database.CachedMetadata
import com.nuvio.tv.data.local.database.MetadataCacheDao
import com.nuvio.tv.data.remote.api.TmdbApi
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory

class TmdbCatalogRepositoryTest {
    private class MemoryCache : MetadataCacheDao {
        val entries = mutableMapOf<String, CachedMetadata>()
        override suspend fun get(key: String) = entries[key]
        override suspend fun put(entry: CachedMetadata) { entries[entry.key] = entry }
        override suspend fun deleteFetchedBefore(timeMs: Long) { entries.values.removeAll { it.fetchedAtMs < timeMs } }
    }

    private val cache = MemoryCache()
    private val paths = mutableListOf<String>()
    private val queries = mutableListOf<Map<String, String?>>()
    private var code = 200
    private var now = TimeUnit.DAYS.toMillis(1000)
    private val body = """{"page":1,"total_pages":3,"results":[
        {"id":1,"media_type":"movie","title":"Dune","release_date":"2021-09-15","genre_ids":[878],"vote_count":9},
        {"id":1,"media_type":"tv","name":"Pride","first_air_date":""},
        {"id":2,"media_type":"person","name":"Zendaya","profile_path":"/z.jpg"},
        {"id":3,"media_type":"collection","name":"Skip me"},{"id":4,"media_type":"movie"}]}"""

    private val client = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
        val url = chain.request().url
        paths += url.encodedPath
        queries += url.queryParameterNames.associateWith(url::queryParameter)
        Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(code).message("x")
            .body(body.toResponseBody("application/json".toMediaType())).build()
    }).build()
    private val api = Retrofit.Builder().baseUrl("https://tmdb.test/3/").client(client)
        .addConverterFactory(MoshiConverterFactory.create(Moshi.Builder().add(KotlinJsonAdapterFactory()).build()))
        .build().create(TmdbApi::class.java)

    private fun repository(key: String = "KEY") = TmdbCatalogRepository(api, cache, { "en" }, { key }, { now })

    @Test
    fun `search mixes films, series and people`() = runTest {
        val page = (repository().search("  dune   part ") as TmdbResult.Success).page
        assertEquals(
            listOf(
                TmdbTitle(1, TmdbMediaType.MOVIE, "Dune", date = "2021-09-15", voteCount = 9, genreIds = listOf(878)),
                TmdbTitle(1, TmdbMediaType.TV, "Pride"),
                TmdbPerson(2, "Zendaya", "/z.jpg")
            ), page.items
        )
        assertEquals(3, page.totalPages)
        assertFalse("the key must not be stored", cache.entries.any { "KEY" in it.key || "KEY" in it.value.json })
    }

    @Test
    fun `a list is asked once while it is fresh`() = runTest {
        repeat(2) { repository().trending(TmdbMediaType.TV, TmdbTrendingWindow.DAY) }
        repository().popular(TmdbMediaType.MOVIE)
        repository().topRated(TmdbMediaType.MOVIE)
        assertEquals(listOf("/3/trending/tv/day", "/3/movie/popular", "/3/movie/top_rated"), paths)
        now += TimeUnit.HOURS.toMillis(7)
        repository().trending(TmdbMediaType.TV, TmdbTrendingWindow.DAY)
        assertEquals(4, paths.size)
    }

    @Test
    fun `discover sends the filters that TMDB needs together`() = runTest {
        repository().discover(TmdbDiscoverQuery(TmdbMediaType.TV, streamingIn = "NL"))
        repository().filmReleases(TmdbReleaseQuery("US", "4|5|6", to = "2027-01-02"))
        assertEquals(listOf("/3/discover/tv", "/3/discover/movie"), paths)
        assertEquals("NL", queries[0]["watch_region"])
        assertEquals("flatrate|free|ads", queries[0]["with_watch_monetization_types"])
        assertEquals("US", queries[1]["region"])
        assertEquals("4|5|6", queries[1]["with_release_type"])
        assertEquals("2027-01-02", queries[1]["release_date.lte"])
        assertFalse("release_date.gte" in queries[1])
    }

    @Test
    fun `an outage shows the old answer for at most thirty days`() = runTest {
        repository().popular(TmdbMediaType.MOVIE)
        code = 503
        now += TimeUnit.DAYS.toMillis(2)
        assertTrue((repository().popular(TmdbMediaType.MOVIE) as TmdbResult.Success).isStale)
        now += TimeUnit.DAYS.toMillis(30)
        assertEquals(TmdbResult.Unavailable, repository().popular(TmdbMediaType.MOVIE))
    }

    @Test
    fun `key problems are told apart`() = runTest {
        assertEquals(TmdbResult.MissingKey, repository("").popular(TmdbMediaType.MOVIE))
        assertTrue(paths.isEmpty())
        code = 401
        assertEquals(TmdbResult.InvalidKey, repository().popular(TmdbMediaType.MOVIE))
    }
}
