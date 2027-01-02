package com.nuvio.tv.data.home

import android.content.Context
import com.nuvio.tv.R
import com.nuvio.tv.core.network.NetworkResult
import com.nuvio.tv.core.tmdb.TmdbService
import com.nuvio.tv.data.tmdb.FilmReleaseRepository
import com.nuvio.tv.data.tmdb.FilmStatus
import com.nuvio.tv.data.tmdb.TmdbCatalogRepository
import com.nuvio.tv.data.tmdb.TmdbItem
import com.nuvio.tv.data.tmdb.TmdbMediaType
import com.nuvio.tv.data.tmdb.TmdbMediaType.MOVIE
import com.nuvio.tv.data.tmdb.TmdbMediaType.TV
import com.nuvio.tv.data.tmdb.TmdbPage
import com.nuvio.tv.data.tmdb.TmdbPerson
import com.nuvio.tv.data.tmdb.TmdbResult
import com.nuvio.tv.data.tmdb.TmdbTitle
import com.nuvio.tv.domain.model.CatalogRow
import com.nuvio.tv.domain.model.ContentType
import com.nuvio.tv.domain.model.WatchProgress
import com.nuvio.tv.domain.model.withoutRepeatedTitles
import com.nuvio.tv.domain.repository.WatchProgressRepository
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeCatalogsTest {
    private val today = LocalDate.of(2027, 1, 2)
    private val context = mockk<Context> {
        every { getString(any()) } answers { "text ${firstArg<Int>()}" }
        every { getString(any(), any()) } answers { "from ${secondArg<Array<Any>>().first()}" }
        every { resources.configuration.locales[0] } returns Locale("nl")
    }
    private val catalog = mockk<TmdbCatalogRepository>()
    private val statuses = mutableMapOf<Int, FilmStatus?>()
    private val releases = mockk<FilmReleaseRepository> {
        every { today() } returns today
        coEvery { status(any(), any()) } answers { statuses.getOrDefault(firstArg<Int>(), FilmStatus.AtHome) }
    }
    private val tmdbService = mockk<TmdbService> {
        coEvery { ensureTmdbId(any(), any(), any()) } answers { firstArg<String>().removePrefix("tt") }
    }
    private val history = mockk<WatchProgressRepository> { every { allProgress } returns flowOf(emptyList()) }
    private val home = HomeCatalogs(context, catalog, releases, tmdbService) { history }

    private fun film(id: Int) = TmdbTitle(id, MOVIE, "Film $id", posterPath = "/p", date = "2026-12-01")
    private fun series(id: Int, date: String? = "2026-12-01") = TmdbTitle(id, TV, "Series $id", posterPath = "/p", date = date)
    private fun found(vararg items: TmdbItem, pages: Int = 1) = TmdbResult.Success(TmdbPage(items.toList(), 1, pages))

    private suspend fun row(kind: HomeRowKind, mode: HomeMode = HomeMode.ALL, skip: Int = 0): CatalogRow =
        (home.load(kind.id, "Name", mode.type, skip) as NetworkResult.Success).data

    private fun CatalogRow.shown() = items.map { "${it.apiType} ${it.id}" }

    @Test
    fun `trending mixes films and series and leaves out what is not at home`() = runTest {
        statuses[2] = FilmStatus.InCinema(null)
        statuses[3] = null
        coEvery { catalog.trendingAll(any(), 2) } returns found(
            film(1), series(1), TmdbPerson(9, "Someone"), film(2), film(3), series(4, "2027-05-01"), series(5, null), film(6),
            pages = 3
        )
        val row = row(HomeRowKind.TRENDING, skip = 20)
        assertEquals(listOf("movie tmdb:1", "series tmdb:1", "movie tmdb:6"), row.shown())
        assertEquals(listOf(1, 40, true), listOf(row.currentPage, row.nextSkip, row.hasMore))
    }

    @Test
    fun `the series mode asks for series only`() = runTest {
        coEvery { catalog.trending(TV, any(), 1) } returns found(series(1))
        coEvery { catalog.discover(match { it.type == TV }, 1) } returns found(series(2))
        assertEquals(listOf("series tmdb:1"), row(HomeRowKind.TRENDING, HomeMode.SERIES).shown())
        assertEquals(listOf("series tmdb:2"), row(HomeRowKind.POPULAR, HomeMode.SERIES).shown())
        assertEquals(listOf("series tmdb:2"), row(HomeRowKind.TRENDING_NETHERLANDS, HomeMode.SERIES).shown())
    }

    @Test
    fun `popular takes films and series in turn and survives one failed list`() = runTest {
        coEvery { catalog.filmReleases(any(), 1) } returns found(film(1), film(2), film(3))
        coEvery { catalog.discover(match { it.type == TV }, 1) } returns found(series(4))
        assertEquals(
            listOf("movie tmdb:1", "series tmdb:4", "movie tmdb:2", "movie tmdb:3"),
            row(HomeRowKind.POPULAR).shown()
        )
        coEvery { catalog.discover(match { it.type == TV }, 1) } returns TmdbResult.Unavailable
        assertEquals(3, row(HomeRowKind.POPULAR).items.size)
    }

    @Test
    fun `a wrong key is reported`() = runTest {
        coEvery { catalog.trendingAll(any(), 1) } returns TmdbResult.InvalidKey
        val error = home.load("trending", "Name", "all", 0) as NetworkResult.Error
        assertEquals("text ${R.string.home_rows_invalid_key}", error.message)
    }

    @Test
    fun `coming home lists the soonest film first and the cinema after it`() = runTest {
        statuses[1] = FilmStatus.InCinema(null)
        statuses[2] = FilmStatus.InCinema(LocalDate.of(2027, 3, 2))
        statuses[3] = FilmStatus.Expected(LocalDate.of(2027, 2, 14))
        statuses[4] = FilmStatus.Expected(null)
        coEvery { catalog.filmReleases(any(), 1) } returns found(film(1), film(2), film(3), film(4), film(5))
        val row = row(HomeRowKind.COMING_HOME)
        assertEquals(listOf("movie tmdb:3", "movie tmdb:2", "movie tmdb:1"), row.shown())
        assertEquals(
            listOf("from 14 februari", "from 2 maart", "text ${R.string.release_in_cinemas}"),
            row.items.map { it.cardSubtitle }
        )
    }

    @Test
    fun `top picks follow the history and skip watched titles`() = runTest {
        fun watched(id: Int, type: String, name: String) =
            WatchProgress("tt$id", type, name, null, null, null, "v", null, null, null, 1, 2, lastWatched = id.toLong())
        every { history.allProgress } returns flowOf(listOf(watched(100, "movie", "Film 1"), watched(200, "series", "Other")))
        coEvery { catalog.recommendations(MOVIE, 100) } returns found(*(1..12).map(::film).toTypedArray())
        coEvery { catalog.recommendations(TV, 200) } returns found(film(12), series(50))
        val ids = row(HomeRowKind.TOP_PICKS).shown()
        assertFalse("movie tmdb:1" in ids)
        // Both lists lead to this film.
        assertEquals("movie tmdb:12", ids.first())
        assertEquals(12, ids.size)
    }

    @Test
    fun `top picks without history are well rated titles`() = runTest {
        coEvery { catalog.discover(match { it.minRating != null }, 1) } answers {
            if (firstArg<com.nuvio.tv.data.tmdb.TmdbDiscoverQuery>().type == MOVIE) found(film(1)) else found(series(2))
        }
        assertEquals(listOf("movie tmdb:1", "series tmdb:2"), row(HomeRowKind.TOP_PICKS).shown())
    }

    @Test
    fun `each mode has its own rows`() {
        assertEquals(HomeRowKind.entries.map { it.id }, vyroHome(HomeMode.ALL) { "$it" }.catalogs.map { it.id })
        val series = vyroHome(HomeMode.SERIES) { "$it" }.catalogs
        assertFalse(series.any { it.id == HomeRowKind.COMING_HOME.id })
        assertTrue(series.all { it.type == ContentType.SERIES })
    }

    @Test
    fun `a title shows in one row only, unless a row would become too short`() = runTest {
        coEvery { catalog.trendingAll(any(), 1) } returns found(*(1..10).map(::film).toTypedArray())
        val first = row(HomeRowKind.TRENDING)
        val second = first.copy(catalogId = "popular", items = first.items.drop(5) + (11..16).map { first.items[0].copy(id = "tmdb:$it") })
        val short = first.copy(catalogId = "short", items = first.items.take(7))
        val addon = first.copy(addonId = "other")
        val rows = withoutRepeatedTitles(listOf(first, second, short, addon))
        assertSame(first, rows[0])
        assertEquals((11..16).map { "tmdb:$it" }, rows[1].items.map { it.id })
        assertSame(short, rows[2])
        assertSame(addon, rows[3])
    }
}
