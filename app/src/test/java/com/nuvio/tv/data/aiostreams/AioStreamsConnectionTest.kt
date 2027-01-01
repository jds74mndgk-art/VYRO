package com.nuvio.tv.data.aiostreams

import com.nuvio.tv.core.network.NetworkResult
import com.nuvio.tv.data.local.AddonPreferences
import com.nuvio.tv.domain.model.Addon
import com.nuvio.tv.domain.model.AddonBehaviorHints
import com.nuvio.tv.domain.model.AddonResource
import com.nuvio.tv.domain.repository.AddonRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class AioStreamsConnectionTest {
    private val base = "https://aio.example.com/stremio/uuid/secret"

    private fun addon(baseUrl: String, resources: List<String> = listOf("stream"), configRequired: Boolean? = null) = Addon(
        id = "com.aiostreams.test", name = "AIOStreams", version = "1", description = null, logo = null, baseUrl = baseUrl,
        catalogs = emptyList(), types = emptyList(),
        resources = resources.map { AddonResource(it, emptyList(), null) },
        behaviorHints = AddonBehaviorHints(configurationRequired = configRequired)
    )

    private val preferences = mockk<AddonPreferences>(relaxed = true) { every { aioStreamsUrl } returns flowOf(null) }

    private fun repository(installed: List<Addon>, result: NetworkResult<Addon>) = mockk<AddonRepository>(relaxed = true) {
        every { getInstalledAddons() } returns flowOf(installed)
        coEvery { fetchAddon(any()) } returns result
    }

    @Test
    fun `accepts the forms people copy`() {
        for (input in listOf(
            "$base/manifest.json", " $base/ ", "$base/configure", "stremio://aio.example.com/stremio/uuid/secret/manifest.json",
            "aio.example.com/stremio/uuid/secret/manifest.json#x"
        )) assertEquals(input, AioStreamsUrl.Valid(base), AioStreamsUrl.parse(input))
        assertEquals(AioStreamsUrl.Valid("http://192.168.1.5:3000/stremio/u/p%2Bq?k=v"),
            AioStreamsUrl.parse("http://192.168.1.5:3000/stremio/u/p%2Bq/manifest.json?k=v"))
    }

    @Test
    fun `refuses pages and text without a configuration`() {
        assertEquals(AioStreamsUrl.ConfigurePage, AioStreamsUrl.parse("https://aio.example.com/stremio/configure"))
        assertEquals(AioStreamsUrl.ConfigurePage, AioStreamsUrl.parse("https://aio.example.com"))
        for (input in listOf("", "hello", "two words.com", "ftp://aio.example.com/x"))
            assertEquals(input, AioStreamsUrl.Invalid, AioStreamsUrl.parse(input))
    }

    @Test
    fun `a new link is added before the old one goes`() = runTest {
        val old = addon("https://old.example.com/stremio/a/b")
        val repository = repository(listOf(old), NetworkResult.Success(addon(base)))
        assertEquals(AioStreamsLinkResult.Linked("AIOStreams"), AioStreamsConnection(repository, preferences).link("$base/manifest.json"))
        coVerifyOrder {
            repository.addAddon(base)
            preferences.setAioStreamsUrl(base)
            repository.removeAddon(old.baseUrl)
        }
    }

    @Test
    fun `linking the same address again keeps it`() = runTest {
        val repository = repository(listOf(addon(base)), NetworkResult.Success(addon(base)))
        AioStreamsConnection(repository, preferences).link(base)
        coVerify(exactly = 0) { repository.removeAddon(any()) }
    }

    @Test
    fun `a failed check changes nothing`() = runTest {
        val cases = mapOf(
            NetworkResult.Error("Unauthorized", 401) to AioStreamsLinkResult.Rejected(401),
            NetworkResult.Error("Trust anchor for certification path not found.") to AioStreamsLinkResult.BadCertificate,
            NetworkResult.Error("timeout") to AioStreamsLinkResult.Unreachable,
            NetworkResult.Success(addon(base, resources = listOf("catalog"))) to AioStreamsLinkResult.NoStreams,
            NetworkResult.Success(addon(base, configRequired = true)) to AioStreamsLinkResult.NotConfigured
        )
        for ((answer, expected) in cases) {
            val repository = repository(emptyList(), answer)
            assertEquals(expected, AioStreamsConnection(repository, preferences).link(base))
            coVerify(exactly = 0) { repository.addAddon(any()) }
        }
    }
}
