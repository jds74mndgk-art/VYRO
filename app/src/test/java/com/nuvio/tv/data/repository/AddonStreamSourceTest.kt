package com.nuvio.tv.data.repository

import android.content.Context
import com.nuvio.tv.core.network.NetworkResult
import com.nuvio.tv.data.remote.api.AddonApi
import com.nuvio.tv.data.remote.dto.StreamResponseDto
import com.nuvio.tv.domain.model.Addon
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

class AddonStreamSourceTest {
    private val addon = Addon(
        id = "a", name = "AIOStreams", version = "1", description = null, logo = null, baseUrl = "https://aio.example.com/s/u/p",
        catalogs = emptyList(), types = emptyList(), resources = emptyList()
    )
    private val playable = """{"name":"4K","url":"https://cdn.example.com/f.mkv","streamData":{"type":"debrid","size":5}}"""
    private val error = """{"name":"[❌] Torrentio","externalUrl":"https://github.com/Viren070/AIOStreams",
        "streamData":{"type":"error","error":{"title":"[❌] Torrentio","description":"Failed to fetch https://t.example.com/KEY/x"}}}"""
    private val oldError = """{"name":"[❌] Comet","description":"Timed out","externalUrl":"https://github.com/Viren070/AIOStreams"}"""
    private val statistic = """{"name":"Stats","externalUrl":"https://github.com/Viren070/AIOStreams","streamData":{"type":"statistic"}}"""

    private suspend fun load(vararg streams: String): NetworkResult<List<com.nuvio.tv.domain.model.Stream>> {
        val body = Moshi.Builder().add(KotlinJsonAdapterFactory()).build().adapter(StreamResponseDto::class.java)
            .fromJson("""{"streams":[${streams.joinToString(",")}]}""")!!
        val api = mockk<AddonApi> { coEvery { getStreams("https://aio.example.com/s/u/p/stream/movie/tt1.json") } returns Response.success(body) }
        return AddonStreamSource(mockk<Context>(relaxed = true), api).streams(addon, "movie", "tt1")
    }

    @Test
    fun `notices never end up between the streams`() = runTest {
        val result = load(error, playable, oldError, statistic) as NetworkResult.Success
        assertEquals(listOf("4K"), result.data.map { it.name })
    }

    @Test
    fun `only errors become a message without secrets`() = runTest {
        assertEquals(NetworkResult.Error("Torrentio: Failed to fetch https://t.example.com/…"), load(error, statistic))
        assertEquals(NetworkResult.Error("Comet: Timed out"), load(oldError))
    }

    @Test
    fun `statistics alone mean no streams, and other links stay`() = runTest {
        assertTrue((load(statistic) as NetworkResult.Success).data.isEmpty())
        val link = """{"name":"Trailer site","externalUrl":"https://example.com/watch"}"""
        assertEquals(1, (load(link) as NetworkResult.Success).data.size)
    }

    @Test
    fun `streams without a link are left out and direct links stay`() = runTest {
        val direct = """{"name":"Direct","url":"https://cdn.example.com/f.mkv","infoHash":"abc","fileIdx":1}"""
        val torrent = """{"name":"Torrent","infoHash":"abc","fileIdx":1}"""
        val magnet = """{"name":"Magnet","url":"magnet:?xt=urn:btih:abc"}"""
        val nzb = """{"name":"Nzb","nzbUrl":"https://indexer.example.com/get.nzb"}"""

        val result = (load(torrent, direct, magnet, nzb) as NetworkResult.Success).data

        assertEquals(listOf("Direct"), result.map { it.name })
        assertEquals("https://cdn.example.com/f.mkv", result.single().getStreamUrl())
        assertEquals("abc", result.single().infoHash)
        assertTrue(load(torrent, nzb) is NetworkResult.Error)
    }
}
