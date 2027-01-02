package com.nuvio.tv.data.recommend

import com.nuvio.tv.core.tracking.TrackingListStatus
import com.nuvio.tv.core.tracking.localLibraryStatusKey
import com.nuvio.tv.domain.model.LibraryEntry
import com.nuvio.tv.domain.model.WatchProgress
import com.nuvio.tv.domain.model.WatchedItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TasteSignalsTest {
    private val day = 86_400_000L
    private val now = 1000 * day

    private fun progress(minutes: Double, daysAgo: Int = 2, type: String = "movie", episode: Int? = null) = WatchProgress(
        "tt1", type, "Title", null, null, null, "v", episode?.let { 1 }, episode, null,
        (minutes * 60_000).toLong(), 100 * 60_000L, now - daysAgo * day
    )

    private fun mark(daysAgo: Int, type: String = "movie", episode: Int? = null) =
        WatchedItem("tt1", type, "Title", episode?.let { 1 }, episode, now - daysAgo * day)

    private fun collect(
        progress: List<WatchProgress> = emptyList(),
        watched: List<WatchedItem> = emptyList(),
        library: List<LibraryEntry> = emptyList(),
        memory: TasteMemory = TasteMemory()
    ) = TasteSignals.collect(progress, watched, library, memory, now)

    private fun weight(vararg rows: WatchProgress) = collect(rows.toList()).single().weight

    @Test
    fun `finishing counts most, stopping early counts against`() {
        assertTrue(weight(progress(95.0)) > weight(progress(50.0)))
        assertTrue(weight(progress(50.0)) > 0)
        assertTrue(weight(progress(5.0)) < 0)
        assertEquals("maybe a pause", 0.0, weight(progress(5.0, daysAgo = 0)), 0.0)
    }

    @Test
    fun `a stream that failed is no signal at all`() {
        assertTrue(collect(listOf(progress(0.2))).isEmpty())
    }

    @Test
    fun `watching a film again counts extra`() {
        val again = collect(listOf(progress(50.0)), listOf(mark(daysAgo = 40))).single()
        assertTrue(again.weight > weight(progress(95.0)))
    }

    @Test
    fun `more episodes say more, and an early stop after them says nothing`() {
        val one = weight(progress(95.0, type = "series", episode = 1))
        val rows = (1..3).map { progress(95.0, type = "series", episode = it) } + progress(5.0, type = "series", episode = 4)
        assertTrue(weight(*rows.toTypedArray()) > one)
        assertTrue(one > 0)
    }

    @Test
    fun `old signals fade to half in ninety days`() {
        assertEquals(0.5, weight(progress(95.0, daysAgo = 90)), 0.001)
        assertEquals(0.25, weight(progress(95.0, daysAgo = 180)), 0.001)
    }

    @Test
    fun `the library counts by its status`() {
        fun entry(status: TrackingListStatus) = collect(
            library = listOf(
                LibraryEntry(
                    "tt1", "movie", "Title", null, background = null, logo = null, description = null, releaseInfo = null,
                    imdbRating = null, genres = emptyList(), addonBaseUrl = null,
                    listKeys = setOf(localLibraryStatusKey(status)), listedAt = now
                )
            )
        ).single()
        assertTrue(entry(TrackingListStatus.PLAN_TO_WATCH).let { it.weight > 0 && !it.seen })
        assertTrue(entry(TrackingListStatus.DROPPED).let { it.weight < 0 && it.seen })
        assertTrue(entry(TrackingListStatus.COMPLETED).let { it.weight > 0 && it.seen })
    }

    @Test
    fun `a rating by hand beats what was watched`() {
        val signals = collect(
            listOf(progress(95.0, daysAgo = 0)),
            memory = TasteMemory(ratings = mapOf("movie:1" to TitleRating(false, "Title", now - 90 * day)))
        )
        val merged = TasteSignals.merge(signals)
        assertTrue(merged.weight < 0)
        assertTrue(merged.seen)
    }

    @Test
    fun `after clearing, older titles only count as seen`() {
        val memory = TasteMemory(clearedAtMs = now - 10 * day)
        val before = collect(listOf(progress(95.0, daysAgo = 20)), memory = memory).single()
        assertEquals(0.0, before.weight, 0.0)
        assertTrue(before.seen)
        assertFalse(collect(listOf(progress(95.0, daysAgo = 5)), memory = memory).single().weight == 0.0)
    }
}
