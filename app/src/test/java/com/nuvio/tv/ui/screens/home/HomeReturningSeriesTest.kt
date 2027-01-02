package com.nuvio.tv.ui.screens.home

import com.nuvio.tv.domain.model.CalendarEpisode
import com.nuvio.tv.domain.model.CalendarSeries
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HomeReturningSeriesTest {

    private val now = Instant.parse("2027-01-02T12:00:00Z").toEpochMilli()

    private fun episode(season: Int, number: Int, released: String) =
        CalendarEpisode(videoId = "x:$season:$number", season = season, episode = number, released = released)

    private fun series(id: String, vararg episodes: CalendarEpisode) =
        CalendarSeries(contentId = id, contentType = "series", episodes = episodes.toList(), fetchedAt = 0L, nextRefreshAt = 0L)

    private fun watched(vararg seen: Pair<Int, Int>): (String) -> Set<Pair<Int, Int>> = { seen.toSet() }

    @Test
    fun `announces a new season within thirty days of a watched series`() {
        val entry = series("a", episode(3, 1, "2027-01-20T20:00:00Z"))
        assertEquals(3, seasonNotice(listOf(entry), watched(2 to 8), now)?.season)
    }

    @Test
    fun `stays quiet too far ahead or long after the start`() {
        val far = series("a", episode(3, 1, "2027-03-01T20:00:00Z"))
        val old = series("b", episode(3, 1, "2026-12-20T20:00:00Z"))
        assertNull(seasonNotice(listOf(far, old), watched(2 to 8), now))
    }

    @Test
    fun `needs the season before and drops once the new one is started`() {
        val entry = series("a", episode(3, 1, "2026-12-30T20:00:00Z"))
        assertNull(seasonNotice(listOf(entry), watched(1 to 2), now))
        assertNull(seasonNotice(listOf(entry), watched(2 to 8, 3 to 1), now))
    }

    @Test
    fun `upcoming lists the next episode of each series soonest first`() {
        val later = series("a", episode(2, 1, "2027-02-01T20:00:00Z"), episode(2, 2, "2027-02-08T20:00:00Z"))
        val sooner = series("b", episode(1, 4, "2026-12-01T20:00:00Z"), episode(1, 5, "2027-01-05T20:00:00Z"))
        val upcoming = upcomingEpisodes(listOf(later, sooner), now)
        assertEquals(listOf("b" to 5, "a" to 1), upcoming.map { it.series.contentId to it.episode.episode })
    }
}
