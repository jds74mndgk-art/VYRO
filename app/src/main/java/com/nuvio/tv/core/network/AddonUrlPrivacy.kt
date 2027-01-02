package com.nuvio.tv.core.network

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

private val protocolPaths = setOf("manifest.json", "catalog", "meta", "stream", "subtitles", "addon_catalog")

/**
 * True when an addon URL holds more than a host and the addon protocol, such as the configuration in an AIOStreams URL.
 * Such a URL is a secret: outside the encrypted addon list it must not be written to disk.
 */
fun hasPrivateAddonPath(url: String): Boolean {
    val parsed = url.toHttpUrlOrNull() ?: return url.isNotBlank()
    val first = parsed.encodedPathSegments.firstOrNull(String::isNotEmpty)
    return (first != null && first !in protocolPaths) || parsed.query != null || parsed.username.isNotEmpty()
}
