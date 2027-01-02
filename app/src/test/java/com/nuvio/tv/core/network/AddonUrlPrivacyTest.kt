package com.nuvio.tv.core.network

import org.junit.Assert.assertEquals
import org.junit.Test

class AddonUrlPrivacyTest {
    @Test
    fun `only bare protocol urls are public`() {
        val cases = mapOf(
            "https://v3-cinemeta.strem.io" to false,
            "https://v3-cinemeta.strem.io/catalog/movie/top.json" to false,
            "https://v3-cinemeta.strem.io/manifest.json" to false,
            "https://aio.example.com/stremio/uuid/secret" to true,
            "https://aio.example.com/stremio/uuid/secret/stream/movie/tt1.json" to true,
            "https://a.example.com/manifest.json?token=x" to true,
            "https://user:pw@a.example.com" to true
        )
        for ((url, expected) in cases) assertEquals(url, expected, hasPrivateAddonPath(url))
    }
}
