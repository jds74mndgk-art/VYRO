package com.nuvio.tv.data.nuvioimport

import com.nuvio.tv.core.profile.ProfileManager
import com.nuvio.tv.core.tmdb.TmdbService
import com.nuvio.tv.data.local.LibraryPreferences
import com.nuvio.tv.data.local.WatchProgressPreferences
import com.nuvio.tv.domain.model.SavedLibraryItem
import com.nuvio.tv.domain.model.TitleDetail
import com.nuvio.tv.domain.model.WatchProgress
import com.nuvio.tv.domain.repository.DetailResult
import com.nuvio.tv.domain.repository.TitleDetailRepository
import com.nuvio.tv.domain.repository.WatchProgressRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class NuvioImporterTest {
    private val tmdb = mockk<TmdbService> { coEvery { imdbToTmdb("tt0000001", "series") } returns 42 }
    private val detail = mockk<TitleDetail>(relaxed = true) {
        every { imdbId } returns "tt0000001"
        every { title } returns "Example Show"
    }
    private val details = mockk<TitleDetailRepository> {
        coEvery { title(42, any()) } returns DetailResult.Success(detail)
    }
    private val library = mockk<LibraryPreferences>(relaxed = true) {
        coEvery { getItem(any(), any(), any()) } returns null
    }
    private val progress = mockk<WatchProgressRepository>(relaxed = true)
    private val stored = mockk<WatchProgressPreferences> { coEvery { getAllRawEntries(any()) } returns emptyMap() }
    private val profile = mockk<ProfileManager> { every { activeProfileId } returns MutableStateFlow(1) }

    private val importer = NuvioImporter(tmdb, details, library, progress, stored, profile)

    @Test
    fun `a title listed with both kinds of id is saved once, under its IMDb id`() = runBlocking {
        val saved = slot<SavedLibraryItem>()
        coEvery { library.addItem(capture(saved), 1) } returns Unit

        val result = importer.import(
            "Example Show\nSERIES\n2020-\ntt0000001\nExample Show\nSERIES\n2020-\ntmdb:42"
        )

        assertEquals(NuvioImportResult(added = 1, alreadyThere = 0, progress = 0, incomplete = 0), result)
        assertEquals("tt0000001", saved.captured.id)
        coVerify(exactly = 1) { library.addItem(any(), any()) }
    }

    @Test
    fun `newer watch progress on the device is kept`() = runBlocking {
        val newer = mockk<WatchProgress> {
            every { contentId } returns "tt0000001"
            every { season } returns 1
            every { episode } returns 1
            every { lastWatched } returns Long.MAX_VALUE
        }
        coEvery { stored.getAllRawEntries(1) } returns mapOf("key" to newer)

        val result = importer.import(
            "tt0000001\nSeries · S01E01 · Tt0000001\n1:00 / 40:00 (2%)\nLast watched: 01-01-2026, 10:00:00"
        )

        assertEquals(0, result.progress)
    }
}
