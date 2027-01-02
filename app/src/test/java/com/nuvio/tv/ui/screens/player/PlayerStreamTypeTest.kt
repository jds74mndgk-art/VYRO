package com.nuvio.tv.ui.screens.player

import org.junit.Assert.assertEquals
import org.junit.Test

class PlayerStreamTypeTest {
    @Test fun `files on the device are local and other links are direct`() {
        assertEquals(PlayerStreamType.LOCAL, streamTypeOf("file:///storage/emulated/0/Movie.mkv"))
        assertEquals(PlayerStreamType.LOCAL, streamTypeOf("content://media/external/video/1"))
        assertEquals(PlayerStreamType.DIRECT, streamTypeOf("https://cdn.example/Show.S01E01.mkv"))
    }

    @Test fun `a direct link names its addon`() {
        assertEquals("Direct · AIOStreams", streamTypeLabel(PlayerStreamType.DIRECT, "AIOStreams"))
        assertEquals("Direct", streamTypeLabel(PlayerStreamType.DIRECT, null))
        assertEquals("Local", streamTypeLabel(PlayerStreamType.LOCAL, "AIOStreams"))
    }
}
