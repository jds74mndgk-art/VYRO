package com.nuvio.tv.data.artwork

import com.nuvio.tv.data.remote.api.TmdbImage
import com.nuvio.tv.domain.model.ArtworkChoice
import com.nuvio.tv.domain.model.artworkKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ArtworkPickerTest {
    private fun poster(path: String, language: String?, width: Int = 1000, vote: Double = 5.0, votes: Int = 1) =
        TmdbImage(path, language, width = width, height = width * 3 / 2, voteAverage = vote, voteCount = votes)

    private fun backdrop(path: String, language: String?, width: Int = 1920, vote: Double = 5.0, votes: Int = 1) =
        TmdbImage(path, language, width = width, height = width * 9 / 16, voteAverage = vote, voteCount = votes)

    @Test
    fun `posters are English, then without text, never Dutch`() {
        val images = listOf(
            poster("/nl", "nl", vote = 10.0, votes = 50),
            poster("/plain", null, vote = 9.0, votes = 50),
            poster("/en", "en")
        )
        assertEquals(listOf("/en", "/plain"), ArtworkPicker.posters(images))
        assertEquals(listOf("/plain"), ArtworkPicker.textlessPosters(images))
    }

    @Test
    fun `backdrops have no text and are wide and large enough first`() {
        val images = listOf(
            backdrop("/text", "en", vote = 10.0, votes = 50),
            backdrop("/small", null, width = 780, vote = 10.0, votes = 50),
            TmdbImage("/square", null, width = 2000, height = 2000),
            backdrop("/large", null)
        )
        assertEquals(listOf("/large", "/small"), ArtworkPicker.backdrops(images))
    }

    @Test
    fun `many votes count for more than one high vote`() {
        val images = listOf(
            poster("/one", "en", vote = 10.0, votes = 1),
            poster("/many", "en", vote = 8.0, votes = 40)
        )
        assertEquals("/many", ArtworkPicker.posters(images).first())
    }

    @Test
    fun `the logo is English, else without language, else the original one`() {
        val nl = TmdbImage("/nl", "nl")
        val ja = TmdbImage("/ja", "ja")
        val plain = TmdbImage("/plain", null)
        assertEquals("/plain", ArtworkPicker.logo(listOf(nl, ja, plain), "ja"))
        assertEquals("/ja", ArtworkPicker.logo(listOf(nl, ja), "ja"))
        assertNull(ArtworkPicker.logo(listOf(nl), "ja"))
        assertNull(ArtworkPicker.logo(null, null))
    }

    @Test
    fun `a film and a series with one id keep their own choice`() {
        assertNotEquals(artworkKey("movie", "tmdb:1"), artworkKey("series", "tmdb:1"))
        assertEquals(artworkKey("tv", "tmdb:1"), artworkKey("series", "tmdb:1"))
        assertEquals(ArtworkChoice(), ArtworkChoice(null, null))
    }
}
