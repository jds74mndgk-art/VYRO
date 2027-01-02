package com.nuvio.tv.ui.screens.player

import org.junit.Assert.assertEquals
import org.junit.Test

class VyroPlayerLabelsTest {
    @Test
    fun badgesDescribeWhatIsPlaying() {
        val info = PlayerMediaInfo(videoWidth = 3840, videoHeight = 1600, hdr = listOf("DV", "HDR10"), audioProfiles = listOf("Atmos"))
        assertEquals(listOf("4K", "Dolby Vision", "Dolby Atmos", "5.1"), playerQualityBadges(info, 6))
        assertEquals(emptyList<String>(), playerQualityBadges(PlayerMediaInfo(), null))
    }

    @Test
    fun sourceLabelsComeFromTheReleaseName() {
        assertEquals(listOf("4K", "Dolby Vision", "Atmos"), streamQualityLabels("Movie.2160p.DV.HDR10.DDP5.1.Atmos.mkv"))
        assertEquals(listOf("1080p", "5.1"), streamQualityLabels("Movie.1080p.BluRay.DDP5.1.x264"))
        assertEquals(listOf("4K", "HDR10+"), streamQualityLabels("4K HDR10+"))
    }

    @Test
    fun fileSizesAndDvdripsAreNotMistakenForQuality() {
        assertEquals(listOf("720p"), streamQualityLabels("Movie 720p DVDRip 5.1 GB"))
        assertEquals(emptyList<String>(), streamQualityLabels("Movie 15.1GB"))
    }

    @Test
    fun remainingTimeRoundsUp() {
        assertEquals(31, remainingMinutes(3_000_000L, 1_180_000L))
        assertEquals(0, remainingMinutes(1_000L, 5_000L))
    }
}
