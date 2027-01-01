package com.nuvio.tv.core.server

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AioStreamsLinkServerTest {
    private val received = mutableListOf<String>()
    private val server = AioStreamsLinkServer.start(
        AioStreamsLinkServer.page("Link <it>", "hint", "send", "busy", "failed")
    ) { url ->
        received += url
        AioStreamsLinkServer.Reply(url.startsWith("https"), "ontvangen ✓")
    }!!
    private val http = OkHttpClient()

    @After
    fun stop() = server.stop()

    private fun call(path: String, body: String? = null): Pair<Int, String> {
        val request = Request.Builder().url("http://127.0.0.1:${server.listeningPort}$path")
            .apply { if (body != null) post(body.toRequestBody("text/plain".toMediaType())) }.build()
        return http.newCall(request).execute().use { it.code to it.body!!.string() }
    }

    @Test
    fun `receives an address and answers with the outcome`() {
        val url = "https://aio.example.com/stremio/u/p%2Bq/manifest.json?a=1&b=2"
        assertEquals(200 to "ontvangen ✓", call(server.path, url))
        assertEquals(listOf(url), received)
        assertEquals(400, call(server.path, "nope").first)
    }

    @Test
    fun `nothing works without the code from the QR`() {
        assertEquals(404, call("/").first)
        assertEquals(404, call("/0000", "https://x").first)
        assertEquals(400, call(server.path, "x".repeat(20_000)).first)
        assertTrue(received.isEmpty())
    }

    @Test
    fun `page escapes its texts`() {
        assertTrue("Link &lt;it&gt;" in call(server.path).second)
    }
}
