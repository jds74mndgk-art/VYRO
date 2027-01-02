package com.nuvio.tv.data.tmdb

import com.nuvio.tv.data.local.database.CachedMetadata
import com.nuvio.tv.data.local.database.MetadataCacheDao
import com.nuvio.tv.data.remote.api.TmdbApi
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory

class FilmReleaseRepositoryTest {
    private class MemoryCache : MetadataCacheDao {
        val entries = mutableMapOf<String, CachedMetadata>()
        override suspend fun get(key: String) = entries[key]
        override suspend fun put(entry: CachedMetadata) { entries[entry.key] = entry }
        override suspend fun deleteFetchedBefore(timeMs: Long) = Unit
    }

    private val cache = MemoryCache()
    private var today = LocalDate.of(2027, 1, 2)
    private var requests = 0
    private var code = 200
    private var body = ""

    private val client = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
        requests++
        Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(code).message("x")
            .body(body.toResponseBody("application/json".toMediaType())).build()
    }).build()
    private val api = Retrofit.Builder().baseUrl("https://tmdb.test/3/").client(client)
        .addConverterFactory(MoshiConverterFactory.create(Moshi.Builder().add(KotlinJsonAdapterFactory()).build()))
        .build().create(TmdbApi::class.java)
    private val repository = FilmReleaseRepository(api, cache, { "KEY" }) {
        today.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }

    private fun dates(vararg countries: Pair<String, Map<Int, String>>, services: String = "{}") {
        val list = countries.joinToString { (country, dates) ->
            val items = dates.entries.joinToString { """{"type":${it.key},"release_date":"${it.value}T00:00:00.000Z"}""" }
            """{"iso_3166_1":"$country","release_dates":[$items]}"""
        }
        body = """{"id":1,"release_dates":{"results":[$list]},"watch/providers":{"results":$services}}"""
    }

    private suspend fun status() = repository.status(1, "2026-12-16")

    @Test
    fun `a film that only runs in cinemas is not at home`() = runTest {
        dates("NL" to mapOf(3 to "2026-12-16"), "US" to mapOf(3 to "2026-12-18"))
        assertEquals(FilmStatus.InCinema(null), status())
    }

    @Test
    fun `the Dutch date counts before the American one`() = runTest {
        dates("NL" to mapOf(3 to "2026-12-16", 4 to "2027-02-14"), "US" to mapOf(4 to "2026-12-20"))
        assertEquals(FilmStatus.InCinema(LocalDate.of(2027, 2, 14)), status())
    }

    @Test
    fun `the American date counts when there is no Dutch one`() = runTest {
        dates("NL" to mapOf(3 to "2026-12-16"), "US" to mapOf(4 to "2027-01-02"))
        assertEquals(FilmStatus.AtHome, status())
    }

    @Test
    fun `without dates a streaming service is enough, but a pre-order is not`() = runTest {
        dates("NL" to mapOf(3 to "2026-12-16"), services = """{"NL":{"buy":[{"provider_id":2}]}}""")
        assertEquals(FilmStatus.InCinema(null), status())
        cache.entries.clear()
        dates("NL" to mapOf(3 to "2026-12-16"), services = """{"NL":{"flatrate":[{"provider_id":8}]}}""")
        assertEquals(FilmStatus.AtHome, status())
    }

    @Test
    fun `a film is not in the cinema before its cinema date or months after it`() = runTest {
        dates("NL" to mapOf(3 to "2027-01-20"))
        assertEquals(FilmStatus.Expected(null), status())
        cache.entries.clear()
        dates("NL" to mapOf(3 to "2026-06-01"))
        assertEquals(FilmStatus.Expected(null), status())
    }

    @Test
    fun `an old film needs no request`() = runTest {
        assertEquals(FilmStatus.AtHome, repository.status(1, "1999-03-31"))
        assertEquals(0, requests)
    }

    @Test
    fun `only films that are not at home are asked again after a day`() = runTest {
        dates("NL" to mapOf(3 to "2026-12-16", 4 to "2027-01-05"))
        repeat(2) { status() }
        assertEquals(1, requests)
        today = LocalDate.of(2027, 1, 4)
        assertEquals(FilmStatus.InCinema(LocalDate.of(2027, 1, 5)), status())
        assertEquals(2, requests)
        today = LocalDate.of(2027, 1, 20)
        assertEquals(FilmStatus.AtHome, status())
        assertEquals(2, requests)
        assertFalse(cache.entries.any { "KEY" in it.key || "KEY" in it.value.json })
    }

    @Test
    fun `an outage gives the last known answer, or none`() = runTest {
        code = 503
        assertNull(status())
        code = 200
        dates("NL" to mapOf(3 to "2026-12-16"))
        status()
        code = 503
        today = today.plusDays(3)
        assertEquals(FilmStatus.InCinema(null), status())
    }
}
