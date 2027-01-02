package com.nuvio.tv.data.nuvioimport

import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Test

class NuvioPasteParserTest {
    // Invented titles and ids in the layout of the Nuvio library page.
    private val paste = """
        Library
        2 items saved
        Add Item

        Example Show
        SERIES
        2020–
        tt0000001
        Edit
        Delete

        Example Film
        MOVIE
        2019
        tmdb:42
        Edit
        Delete

        library

        tt0000001
        Series · S02E03 · Tt0000001
        Edit
        Delete
        14:32 / 42:31 (34%)
        34%
        Last watched: 18-11-2026, 23:32:28
        tt0000002
        Movie · Tt0000002
        Edit
        Delete
        40:24 / 2:29:21 (27%)
        27%
        Last watched: unknown
    """.trimIndent()

    private val result = NuvioPasteParser.parse(paste, TimeZone.getTimeZone("UTC"))

    @Test
    fun `reads saved titles with either kind of id`() {
        assertEquals(
            listOf(
                NuvioTitle("tt0000001", "series", "Example Show", "2020–"),
                NuvioTitle("tmdb:42", "movie", "Example Film", "2019")
            ),
            result.titles
        )
    }

    @Test
    fun `reads watch progress of an episode and a film`() {
        assertEquals(
            listOf(
                NuvioProgress("tt0000001", "series", 2, 3, 872_000, 2_551_000, 1_795_044_748_000),
                NuvioProgress("tt0000002", "movie", null, null, 2_424_000, 8_961_000, null)
            ),
            result.progress
        )
    }

    @Test
    fun `finds nothing in other text`() {
        assertEquals(NuvioPaste(emptyList(), emptyList()), NuvioPasteParser.parse("https://example.org/manifest.json"))
    }
}
