package com.nuvio.tv.data.recommend

import com.nuvio.tv.data.recommend.RecommendationReason.BecauseYouWatched
import com.nuvio.tv.data.recommend.RecommendationReason.LikesGenre
import com.nuvio.tv.data.recommend.RecommendationReason.Popular
import com.nuvio.tv.data.recommend.RecommendationReason.SomethingNew
import com.nuvio.tv.data.recommend.RecommendationReason.WithPerson
import com.nuvio.tv.data.tmdb.TmdbMediaType.MOVIE
import com.nuvio.tv.data.tmdb.TmdbMediaType.TV
import com.nuvio.tv.data.tmdb.TmdbTitle
import com.nuvio.tv.data.home.toPreview
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecommendationEngineTest {
    private val horror = 27 to "Horror"
    private val comedy = 35 to "Comedy"

    private fun candidate(id: Int, vararg genres: Int, rating: Double = 7.0, votes: Int = 1000, year: Int = 2020) =
        Candidate(
            TitleKey(MOVIE, id),
            TmdbTitle(id, MOVIE, "Film $id", date = "$year-01-01", voteAverage = rating, voteCount = votes).toPreview(),
            genres.toList()
        )

    private fun seed(weight: Double, vararg genres: Pair<Int, String>, people: List<TastePerson> = emptyList()) =
        TasteSeed(weight, genres.toList(), people, 2021)

    private fun List<Scored>.ids() = map { it.candidate.key.id }

    /** Ten horror films and ten comedies of equal quality. */
    private val mixed = (1..10).map { candidate(it, 27) } + (11..20).map { candidate(it, 35) }

    @Test
    fun `two tastes give clearly different rows`() {
        fun row(genre: Pair<Int, String>) = RecommendationEngine.score(
            RankingInput(mixed, RecommendationEngine.profile(listOf(seed(1.0, genre), seed(0.8, genre))))
        )
        val scary = row(horror)
        val funny = row(comedy)
        assertEquals((1..10).toSet(), scary.take(10).ids().toSet())
        assertEquals((11..20).toSet(), funny.take(10).ids().toSet())
        assertEquals(LikesGenre(27, "Horror"), scary.first().reason)
    }

    @Test
    fun `a genre the user stops early sinks`() {
        val profile = RecommendationEngine.profile(listOf(seed(1.0, comedy), seed(-1.0, horror)))
        val ids = RecommendationEngine.score(RankingInput(listOf(candidate(1, 27), candidate(2, 18)), profile)).ids()
        assertEquals(listOf(2, 1), ids)
    }

    @Test
    fun `films and series share their genres`() {
        val profile = RecommendationEngine.profile(listOf(TasteSeed(1.0, listOf(10765 to "Sci-Fi & Fantasy"), emptyList(), null)))
        assertEquals(setOf(878, 14), profile.genres.map { it.id }.toSet())
        assertEquals(10765, RecommendationEngine.genreFor(TV, 878))
        assertEquals(null, RecommendationEngine.genreFor(TV, 27))
    }

    @Test
    fun `similar titles and favourite people lift a title and explain it`() {
        val actor = TastePerson(7, "Someone", 1.0)
        val profile = RecommendationEngine.profile(
            listOf(seed(1.0, people = listOf(actor)), seed(1.0, people = listOf(actor)))
        )
        val scored = RecommendationEngine.score(
            RankingInput(
                candidates = (1..3).map { candidate(it) },
                profile = profile,
                similar = listOf(SimilarTitles("Dark", 1.0, listOf(TitleKey(MOVIE, 3)))),
                credits = mapOf(7 to setOf(TitleKey(MOVIE, 2)))
            )
        ).associate { it.candidate.key.id to it }
        assertEquals(WithPerson(7, "Someone"), scored.getValue(2).reason)
        assertEquals(BecauseYouWatched("Dark"), scored.getValue(3).reason)
        assertTrue(scored.getValue(1).score < minOf(scored.getValue(2).score, scored.getValue(3).score))
    }

    @Test
    fun `a new user gets quality and popularity, and few votes do not win`() {
        val scored = RecommendationEngine.score(
            RankingInput(
                candidates = listOf(candidate(1, rating = 10.0, votes = 3), candidate(2, rating = 8.5), candidate(3, rating = 5.0)),
                popularInNetherlands = listOf(TitleKey(MOVIE, 3))
            )
        )
        assertEquals(2, scored.first().candidate.key.id)
        assertEquals(Popular(inNetherlands = true), scored.first { it.candidate.key.id == 3 }.reason)
        assertTrue(scored.none { it.outsideTaste })
    }

    @Test
    fun `popular in the Netherlands counts more than popular worldwide`() {
        val ids = RecommendationEngine.score(
            RankingInput(
                listOf(candidate(1), candidate(2)),
                popularInNetherlands = listOf(TitleKey(MOVIE, 2)),
                popularWorldwide = listOf(TitleKey(MOVIE, 1))
            )
        ).ids()
        assertEquals(listOf(2, 1), ids)
    }

    @Test
    fun `no more than three of a genre in a row and one in ten is new`() {
        val profile = RecommendationEngine.profile(listOf(seed(1.0, horror), seed(0.5, comedy)))
        val candidates = (1..30).map { candidate(it, 27) } + (31..45).map { candidate(it, 35) } +
            (46..60).map { candidate(it, 99, rating = 8.0) }
        val scored = RecommendationEngine.score(RankingInput(candidates, profile))
        val row = RecommendationEngine.arrange(RecommendationEngine.shortlist(scored, 20), 20)
        assertEquals(20, row.ids().distinct().size)
        assertTrue(row.windowed(4).none { four -> four.map { it.candidate.genreIds }.distinct().size == 1 })
        assertEquals(listOf(9, 19), row.indices.filter { row[it].reason == SomethingNew })
    }

    @Test
    fun `one genre only still fills the row`() {
        val scored = RecommendationEngine.score(RankingInput((1..8).map { candidate(it, 27) }))
        assertEquals(8, RecommendationEngine.arrange(scored, 20).size)
    }

    @Test
    fun `a title shown for days sinks, but not today, not after a break and not when opened`() {
        val today = 1000L
        fun first(shown: ShownTitle): Int {
            val input = RankingInput(
                listOf(candidate(1, rating = 7.1), candidate(2)), shown = mapOf("movie:1" to shown), today = today
            )
            return RecommendationEngine.score(input).ids().first()
        }
        assertEquals(2, first(ShownTitle(3, today - 1)))
        assertEquals(1, first(ShownTitle(1, today)))
        assertEquals(1, first(ShownTitle(3, today - 6)))
        assertEquals(1, first(ShownTitle(3, today - 1, opened = true)))
    }

    @Test
    fun `a large history and many candidates stay fast`() {
        val seeds = (1..2000).map { i ->
            TasteSeed(1.0, listOf(i % 20 to "Genre"), listOf(TastePerson(i, "P$i", 1.0)), 1950 + i % 75)
        }
        val started = System.nanoTime()
        val profile = RecommendationEngine.profile(seeds)
        val scored = RecommendationEngine.score(RankingInput((1..2000).map { candidate(it, it % 20) }, profile.copy(people = profile.people.take(6))))
        val row = RecommendationEngine.arrange(scored, 40)
        assertEquals(40, row.size)
        assertNotEquals(0, profile.people.size)
        assertTrue((System.nanoTime() - started) / 1_000_000 < 2_000)
    }
}
