package com.nuvio.tv.core.logging

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class UrlRedactionTest {
    @Test
    fun `keeps only scheme and host`() {
        assertEquals(
            "GET https://aio.example.com:3000/… failed",
            redactUrls("GET https://user:pw@aio.example.com:3000/stremio/uuid/SECRET/manifest.json?token=SECRET failed")
        )
        assertEquals("https://aio.example.com", redactUrls("https://aio.example.com"))
        assertEquals("stremio://aio.example.com/…", redactUrls("stremio://aio.example.com/SECRET/manifest.json"))
    }

    @Test
    fun `query or fragment without a path is hidden too`() {
        assertEquals("http://h/… http://h/…", redactUrls("http://h?k=SECRET http://h#SECRET"))
    }

    @Test
    fun `hides every url and percent encoded urls`() {
        val out = redactUrls("a=https://a.tv/SECRET b=https://b.tv/SECRET route/https%3A%2F%2Fc.tv%2FSECRET/end")
        assertFalse(out, "SECRET" in out)
    }

    @Test
    fun `other text is unchanged`() {
        assertEquals("plain text 12:30", redactUrls("plain text 12:30"))
    }

    @Test
    fun `app code logs through the redacting Log`() {
        val direct = File("src").listFiles { dir -> dir.isDirectory && !dir.name.contains("test", ignoreCase = true) }!!
            .flatMap { it.walk().filter { file -> file.extension == "kt" && file.name != "Log.kt" } }
            .filter { "android.util.Log\n" in it.readText() || "android.util.Log." in it.readText() }
        assertEquals(emptyList<File>(), direct)
    }
}
