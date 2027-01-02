package com.nuvio.tv.data.recommend

import android.content.Context
import com.nuvio.tv.core.profile.ProfileManager
import com.nuvio.tv.core.tmdb.TmdbService
import com.nuvio.tv.data.local.ProfileDataStoreFactory
import com.nuvio.tv.data.recommend.RecommendationReason.BecauseYouWatched
import com.nuvio.tv.data.tmdb.FilmReleaseRepository
import com.nuvio.tv.data.tmdb.FilmStatus
import com.nuvio.tv.data.tmdb.TmdbCatalogRepository
import com.nuvio.tv.data.tmdb.TmdbMediaType
import com.nuvio.tv.data.tmdb.TmdbMediaType.MOVIE
import com.nuvio.tv.data.tmdb.TmdbPage
import com.nuvio.tv.data.tmdb.TmdbResult
import com.nuvio.tv.data.tmdb.TmdbTitle
import com.nuvio.tv.domain.model.TitleDetail
import com.nuvio.tv.domain.model.WatchProgress
import com.nuvio.tv.domain.repository.DetailResult
import com.nuvio.tv.domain.repository.LibraryRepository
import com.nuvio.tv.domain.repository.TitleDetailRepository
import com.nuvio.tv.domain.repository.WatchProgressRepository
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import java.time.LocalDate
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Profile 1 watched a horror film (100), profile 2 a comedy (200). */
class RecommenderTest {
    @get:Rule val folder = TemporaryFolder()

    private val day = 86_400_000L
    private var now = 20_000 * day
    private val active = MutableStateFlow(1)
    private val loaded = MutableStateFlow(true)
    private val histories = mutableMapOf(1 to listOf(watched(100, "Scary")), 2 to listOf(watched(200, "Funny")))

    private val profiles = mockk<ProfileManager> { every { activeProfileId } returns active }
    private val progress = mockk<WatchProgressRepository> {
        every { allProgress } returns active.map { histories[it].orEmpty() }
        every { watchedItems } returns flowOf(emptyList())
        every { observeRemoteProgressLoaded(any()) } returns loaded
    }
    private val library = mockk<LibraryRepository> { every { libraryItems } returns flowOf(emptyList()) }
    private val catalog = mockk<TmdbCatalogRepository> {
        coEvery { recommendations(any(), any()) } returns found()
        coEvery { recommendations(MOVIE, 100) } returns found(film(1, 27), film(2, 27), film(200, 35))
        coEvery { recommendations(MOVIE, 200) } returns found(film(11, 35), film(12, 35), film(100, 27))
        coEvery { trending(any(), any(), any()) } returns found()
        coEvery { discover(any(), any()) } returns found()
        coEvery { discover(match { it.streamingIn == "NL" && it.type == MOVIE }, any()) } returns found(film(50, 18), film(51, 18))
    }
    private val details = mockk<TitleDetailRepository> {
        coEvery { title(any(), any()) } returns DetailResult.NotFound
        coEvery { title(100, any()) } returns DetailResult.Success(detail(100, 27, "Horror"))
        coEvery { title(200, any()) } returns DetailResult.Success(detail(200, 35, "Comedy"))
    }
    private val inCinema = mutableSetOf<Int>()
    private val releases = mockk<FilmReleaseRepository> {
        every { today() } answers { LocalDate.ofEpochDay(now / day) }
        coEvery { status(any(), any()) } answers {
            if (firstArg<Int>() in inCinema) FilmStatus.InCinema(null) else FilmStatus.AtHome
        }
    }
    private val tmdbService = mockk<TmdbService> {
        coEvery { ensureTmdbId(any(), any(), any()) } answers { firstArg<String>().removePrefix("tt") }
    }
    private val store by lazy {
        TasteStore(
            ProfileDataStoreFactory(
                mockk<Context>(relaxed = true) {
                    every { applicationContext } returns this
                    every { filesDir } returns folder.root
                }
            )
        )
    }
    private val recommender by lazy {
        Recommender({ progress }, { library }, catalog, details, releases, tmdbService, store, profiles) { now }
    }

    private fun watched(id: Int, name: String) = WatchProgress(
        "tt$id", "movie", name, null, null, null, "v", null, null, null, 95, 100, lastWatched = 20_000 * day - day
    )

    private fun film(id: Int, genre: Int) =
        TmdbTitle(id, MOVIE, "Film $id", posterPath = "/p", date = "2020-01-01", voteAverage = 7.0, voteCount = 500, genreIds = listOf(genre))

    private fun found(vararg items: TmdbTitle) = TmdbResult.Success(TmdbPage(items.toList(), 1, 1))

    private fun detail(id: Int, genre: Int, name: String) = mockk<TitleDetail>(relaxed = true) {
        every { tmdbId } returns id
        every { genreIds } returns listOf(genre)
        every { genres } returns listOf(name)
        every { released } returns "2020-01-01"
    }

    private suspend fun row(profile: Int): List<Recommendation> {
        active.value = profile
        val result = recommender.recommend()
        assertEquals(profile, result.profileId)
        return result.items
    }

    private fun List<Recommendation>.ids() = map { it.key.id }
    private fun personal(items: List<Recommendation>) = items.filter { it.reason is BecauseYouWatched || it.key.id < 50 }

    @Test
    fun `each profile gets its own suggestions from its own history`() = runBlocking {
        val first = row(1)
        val second = row(2)
        // What the other profile watched may be suggested, what this one watched may not.
        assertEquals(setOf(1, 2, 200, 50, 51), first.ids().toSet())
        assertEquals(setOf(11, 12, 100, 50, 51), second.ids().toSet())
        assertEquals(listOf("Horror"), run { active.value = 1; recommender.taste().genres.map { it.name } })
        assertEquals(listOf("Comedy"), run { active.value = 2; recommender.taste().genres.map { it.name } })
        assertEquals(first, row(1))
    }

    @Test
    fun `clearing one profile leaves the other alone`() = runBlocking {
        val second = row(2)
        recommender.rate(1, TitleKey(MOVIE, 7), "Seven", liked = true)
        recommender.rate(2, TitleKey(MOVIE, 8), "Eight", liked = true)
        recommender.clear(1)

        val cleared = row(1)
        assertTrue(personal(cleared).isEmpty())
        assertFalse("still seen", 100 in cleared.ids())
        assertTrue(recommender.taste().isEmpty)
        assertEquals(TasteMemory(clearedAtMs = now), store.observe(1).first())
        assertEquals(setOf("movie:8"), store.observe(2).first().ratings.keys)
        assertEquals(second.ids().toSet(), row(2).ids().toSet())
    }

    @Test
    fun `what one profile was shown does not tire the other`() = runBlocking {
        recommender.onShown(1, listOf(TitleKey(MOVIE, 50)))
        recommender.onShown(1, listOf(TitleKey(MOVIE, 50)))
        now += day
        recommender.onShown(1, listOf(TitleKey(MOVIE, 50)))
        recommender.onOpened(1, TitleKey(MOVIE, 50))
        assertEquals(ShownTitle(2, now / day, opened = true), store.observe(1).first().shown["movie:50"])
        assertTrue(store.observe(2).first().shown.isEmpty())
    }

    @Test
    fun `switching off one profile stops remembering there only`() = runBlocking {
        recommender.setEnabled(1, false)
        recommender.onShown(1, listOf(TitleKey(MOVIE, 50)))
        assertTrue(store.observe(1).first().shown.isEmpty())
        assertEquals(setOf(50, 51), row(1).ids().toSet())
        assertTrue(personal(row(2)).isNotEmpty())
        assertTrue(recommender.isEnabled(2))
    }

    @Test
    fun `a switch while the history loads never mixes two profiles`() = runBlocking {
        loaded.value = false
        val pending = async(start = CoroutineStart.UNDISPATCHED) { recommender.recommend() }
        while (loaded.subscriptionCount.value == 0) kotlinx.coroutines.delay(5)
        active.value = 2
        loaded.value = true
        val result = pending.await()
        assertEquals(1, result.profileId)
        assertTrue(personal(result.items).isEmpty())
    }

    @Test
    fun `films that only run in cinemas are left out`() = runBlocking {
        inCinema += listOf(1, 50)
        val ids = row(1).ids()
        assertFalse(1 in ids || 50 in ids)
        assertTrue(2 in ids)
    }

    @Test
    fun `the row of a watched title skips what was seen and stops when switched off`() = runBlocking {
        coEvery { catalog.recommendations(MOVIE, 100) } returns
            found(*((1..6).map { film(it, 27) } + film(100, 27)).toTypedArray())
        val row = recommender.becauseYouWatched(setOf(MOVIE))!!
        assertEquals("Scary", row.title)
        assertEquals((1..6).map { "tmdb:$it" }, row.items.map { it.id })
        recommender.setEnabled(1, false)
        assertEquals(null, recommender.becauseYouWatched(setOf(MOVIE)))
    }

    @Test
    fun `hidden gems leave out famous and seen titles`() = runBlocking {
        coEvery { catalog.discover(match { it.minRating == 7.2 }, 2) } returns
            found(film(60, 18), film(61, 18).copy(voteCount = 20_000), film(100, 27))
        assertEquals(listOf("tmdb:60"), recommender.hiddenGems(setOf(MOVIE)).map { it.id })
    }

    @Test
    fun `a new profile starts with popular titles`() = runBlocking {
        assertEquals(setOf(50, 51), row(3).ids().toSet())
    }

    @Test
    fun `a wrong key is reported`() = runBlocking {
        coEvery { catalog.discover(any(), any()) } returns TmdbResult.InvalidKey
        active.value = 3
        val result = recommender.recommend(setOf(TmdbMediaType.MOVIE))
        assertEquals(TmdbResult.InvalidKey, result.failure)
    }
}
