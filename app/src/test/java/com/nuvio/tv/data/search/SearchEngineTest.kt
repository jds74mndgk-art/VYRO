package com.nuvio.tv.data.search

import com.nuvio.tv.data.local.database.CachedMetadata
import com.nuvio.tv.data.local.database.MetadataCacheDao
import com.nuvio.tv.data.remote.api.TmdbApi
import com.nuvio.tv.data.tmdb.FilmReleaseRepository
import com.nuvio.tv.data.tmdb.FilmStatus
import com.nuvio.tv.data.tmdb.TmdbCatalogRepository
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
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

@OptIn(ExperimentalCoroutinesApi::class)
class SearchEngineTest {
    private class MemoryCache : MetadataCacheDao {
        private val entries = java.util.concurrent.ConcurrentHashMap<String, CachedMetadata>()
        override suspend fun get(key: String) = entries[key]
        override suspend fun put(entry: CachedMetadata) { entries[entry.key] = entry }
        override suspend fun deleteFetchedBefore(timeMs: Long) { entries.values.removeAll { it.fetchedAtMs < timeMs } }
    }

    private data class Title(
        val id: Int,
        val name: String,
        val type: String = "movie",
        val popularity: Int = 50,
        val date: String = "2019-05-01",
        val otherName: String? = null,
        val genre: Int = 18,
        /** Too little known for the popular lists, so only a search can find it. */
        val obscure: Boolean = false
    ) {
        fun json() = """{"id":$id,"media_type":"$type","${if (type == "tv") "name" else "title"}":"$name",
            "${if (type == "tv") "first_air_date" else "release_date"}":"$date","poster_path":"/p$id.jpg",
            "profile_path":"/f$id.jpg","popularity":$popularity,"vote_average":7.5,"vote_count":900}"""
    }

    private val titles = listOf(
        Title(1, "Interstellar", popularity = 180),
        Title(2, "Stranger Things", "tv", popularity = 300),
        Title(3, "Stranger", popularity = 20),
        Title(4, "Spider-Man: No Way Home", popularity = 200),
        Title(5, "Breaking Bad", "tv", popularity = 250),
        Title(6, "The Batman", popularity = 150),
        Title(7, "Batman Begins", popularity = 90),
        Title(8, "Oppenheimer", popularity = 220),
        Title(9, "Amélie", popularity = 40, otherName = "Le Fabuleux Destin d'Amélie Poulain"),
        Title(10, "Dune", popularity = 100),
        Title(11, "Dune: Part Two", popularity = 400),
        Title(12, "Harry Potter and the Philosopher's Stone", popularity = 160),
        Title(13, "Wednesday", "tv", popularity = 350),
        Title(14, "The Godfather", popularity = 130),
        Title(15, "Game of Thrones", "tv", popularity = 320),
        Title(16, "Money Heist", "tv", otherName = "La Casa de Papel"),
        Title(17, "Dunkirk", popularity = 60),
        Title(18, "Undercover", "tv", popularity = 15, obscure = true),
        Title(19, "Tom Holland", "person", popularity = 80),
        Title(20, "Penoza", "tv", popularity = 5, obscure = true),
        Title(21, "Nightfall", popularity = 70, date = "2026-12-20", genre = 53)
    )

    private val searched = CopyOnWriteArrayList<String>()
    private var code = 200
    private val now = LocalDate.of(2027, 1, 2).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    /** Behaves like TMDB where it matters: a name only matches when it holds the typed text. */
    private val client = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
        val url = chain.request().url
        val path = url.encodedPath.removePrefix("/3/")
        val listed = titles.filter { !it.obscure && it.type != "person" }
        val results = when {
            path == "search/multi" -> {
                val query = url.queryParameter("query")!!.lowercase()
                searched += query
                titles.filter { query in it.name.lowercase() || query in it.otherName.orEmpty().lowercase() }
            }
            path.startsWith("trending") -> listed.filter { it.id <= 5 || it.id == 21 }
            path.startsWith("discover/movie") -> listed.filter {
                it.type == "movie" && "${it.genre}" == url.queryParameter("with_genres")
            }
            path.startsWith("movie/popular") || path.startsWith("movie/top_rated") -> listed.filter { it.type == "movie" }
            path.startsWith("tv/popular") || path.startsWith("tv/top_rated") -> listed.filter { it.type == "tv" }
            else -> emptyList()
        }
        // Film 21 is in Dutch cinemas now and has no date at home yet.
        val body = if (path == "movie/21") {
            """{"id":21,"release_dates":{"results":[{"iso_3166_1":"NL","release_dates":[
                {"type":3,"release_date":"2026-12-20T00:00:00.000Z"}]}]}}"""
        } else {
            """{"page":1,"total_pages":1,"results":[${results.joinToString(",") { it.json() }}]}"""
        }
        Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(code).message("x")
            .body(body.toResponseBody("application/json".toMediaType())).build()
    }).build()

    private val api = Retrofit.Builder().baseUrl("https://tmdb.test/3/").client(client)
        .addConverterFactory(MoshiConverterFactory.create(Moshi.Builder().add(KotlinJsonAdapterFactory()).build()))
        .build().create(TmdbApi::class.java)

    private var own = emptyList<SearchHit>()

    private fun engine(): SearchEngine {
        val cache = MemoryCache()
        return SearchEngine(
            TmdbCatalogRepository(api, cache, { "en" }, { "KEY" }, { now }),
            FilmReleaseRepository(api, cache, { "KEY" }, { now }),
            { own },
            EmptyCoroutineContext
        )
    }

    @Test
    fun `a fixed list of searches shows the right title in the first five`() = runTest {
        val engine = engine().apply { warmUp() }
        val expected = mapOf(
            "interstellar" to "Interstellar",
            "intersteller" to "Interstellar",
            "intrestellar" to "Interstellar",
            "stranger thi" to "Stranger Things",
            "strnger things" to "Stranger Things",
            "strangerthings" to "Stranger Things",
            "spiderman" to "Spider-Man: No Way Home",
            "spider man no way" to "Spider-Man: No Way Home",
            "braking bad" to "Breaking Bad",
            "batman" to "The Batman",
            "opnheimer" to "Oppenheimer",
            "oppenhiemer" to "Oppenheimer",
            "amelie" to "Amélie",
            "harry poter" to "Harry Potter and the Philosopher's Stone",
            "wensday" to "Wednesday",
            "godfahter" to "The Godfather",
            "game of throns" to "Game of Thrones",
            "casa de papel" to "Money Heist",
            "tom holand" to "Tom Holland",
            "undercovr" to "Undercover",
            "penosa" to "Penoza"
        )
        val missed = expected.filter { (query, title) ->
            title !in engine.search(query).last().hits.take(5).map { it.title }
        }
        assertEquals(emptyMap<String, String>(), missed)
    }

    @Test
    fun `an exact title is on top, even when another is far more popular`() = runTest {
        val hits = engine().apply { warmUp() }.search("dune").last().hits
        assertEquals(listOf("Dune", "Dune: Part Two"), hits.take(2).map { it.title })
    }

    @Test
    fun `films, series and people are mixed and can be filtered`() = runTest {
        val engine = engine()
        val all = engine.search("st").last().hits
        assertTrue(all.map { it.kind }.containsAll(listOf(SearchKind.MOVIE, SearchKind.SERIES)))
        assertTrue(engine.search("st", SearchFilter.SERIES).last().hits.all { it.kind == SearchKind.SERIES })
        assertEquals(SearchKind.PERSON, engine.search("tom").last().hits.first().kind)
    }

    @Test
    fun `a film that only runs in cinemas is found and marked`() = runTest {
        val hits = engine().search("nightfall").last().hits
        assertEquals(FilmStatus.InCinema(null), hits.single().release)
        assertNull(engine().search("dunkirk").last().hits.single().release)
    }

    @Test
    fun `known titles appear before TMDB answers`() = runTest {
        own = listOf(SearchHit("tt1", SearchKind.SERIES, "Dark"))
        val first = engine().search("da").first()
        assertEquals(listOf("Dark"), first.hits.map { it.title })
        assertTrue(first.isLoading)
        assertTrue(searched.isEmpty())
    }

    @Test
    fun `a genre word gives titles of that genre`() = runTest {
        assertEquals("Nightfall", engine().search("Thriller").last().hits.single().title)
    }

    @Test
    fun `a blank search shows what is trending, without films that are still in cinemas`() = runTest {
        val results = engine().search("  ").toList().last()
        // Nightfall is trending too, but only runs in cinemas.
        assertEquals(listOf(1, 2, 3, 4, 5), results.hits.map { it.tmdbId })
        assertTrue(searched.isEmpty())
    }

    @Test
    fun `a new letter stops the search for the previous text`() = runTest {
        val engine = engine()
        val typed = MutableStateFlow("du")
        val job = launch { typed.collectLatest { text -> engine.search(text).collect {} } }
        runCurrent()
        advanceTimeBy(100)
        typed.value = "dune"
        runCurrent()
        advanceTimeBy(300)
        runCurrent()
        while (searched.isEmpty()) runCurrent()
        assertEquals(listOf("dune"), searched.toList())
        job.cancel()
    }

    @Test
    fun `without TMDB the own titles are still found`() = runTest {
        code = 500
        own = listOf(SearchHit("tt1", SearchKind.SERIES, "Dark"))
        val results = engine().search("dark").last()
        assertEquals(listOf("Dark"), results.hits.map { it.title })
        assertEquals(SearchProblem.UNAVAILABLE, results.problem)
    }
}
