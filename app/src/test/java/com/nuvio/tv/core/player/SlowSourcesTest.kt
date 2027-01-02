package com.nuvio.tv.core.player

import com.nuvio.tv.data.local.NextEpisodeThresholdMode
import com.nuvio.tv.data.local.StreamAutoPlayMode
import com.nuvio.tv.data.local.StreamAutoPlaySource
import com.nuvio.tv.domain.model.Stream
import com.nuvio.tv.domain.model.StreamBehaviorHints
import com.nuvio.tv.ui.screens.player.PlayerNextEpisodeRules
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SlowSourcesTest {
    @After
    fun reset() = SlowSources.clear()

    private fun stream(file: String) = Stream(
        name = file,
        title = null,
        description = null,
        url = "https://example.com/$file",
        ytId = null,
        infoHash = null,
        fileIdx = null,
        externalUrl = null,
        behaviorHints = StreamBehaviorHints(
            notWebReady = null,
            bingeGroup = null,
            countryWhitelist = null,
            proxyHeaders = null,
            filename = file
        ),
        addonName = "addon",
        addonLogo = null
    )

    private fun pick(streams: List<Stream>) = StreamAutoPlaySelector.selectAutoPlayStream(
        streams = streams,
        mode = StreamAutoPlayMode.FIRST_STREAM,
        regexPattern = "",
        source = StreamAutoPlaySource.ALL_SOURCES,
        installedAddonNames = setOf("addon"),
        selectedAddons = emptySet()
    )

    @Test
    fun `a slow source is passed over while there is another`() {
        val slow = stream("slow.mkv")
        val other = stream("other.mkv")
        SlowSources.mark("slow.mkv", null, null, null)

        assertEquals(other, pick(listOf(slow, other)))
        assertEquals(slow, pick(listOf(slow)))
    }

    @Test
    fun `the mark expires after a day`() {
        SlowSources.mark("slow.mkv", null, null, null, now = 0L)

        assertTrue(SlowSources.isSlow(stream("slow.mkv"), now = 1_000L))
        assertFalse(SlowSources.isSlow(stream("slow.mkv"), now = 25 * 60 * 60 * 1_000L))
    }

    @Test
    fun `next episode sources are searched shortly before the button`() {
        fun preload(positionMs: Long) = PlayerNextEpisodeRules.shouldPreloadNextEpisode(
            positionMs = positionMs,
            durationMs = 3_600_000L,
            skipIntervals = emptyList(),
            thresholdMode = NextEpisodeThresholdMode.MINUTES_BEFORE_END,
            thresholdPercent = 99f,
            thresholdMinutesBeforeEnd = 2f
        )

        assertFalse(preload(3_440_000L))
        assertTrue(preload(3_455_000L))
    }
}
