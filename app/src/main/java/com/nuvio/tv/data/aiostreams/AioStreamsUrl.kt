package com.nuvio.tv.data.aiostreams

import com.nuvio.tv.domain.model.Addon
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

sealed interface AioStreamsUrl {
    /** [baseUrl] is the addon address without `/manifest.json`. */
    data class Valid(val baseUrl: String) : AioStreamsUrl
    data object Invalid : AioStreamsUrl

    /** The address of the configuration page: it holds no configuration of its own. */
    data object ConfigurePage : AioStreamsUrl

    companion object {
        fun parse(input: String): AioStreamsUrl {
            val text = input.trim()
            if (text.isEmpty() || text.any(Char::isWhitespace)) return Invalid
            val withScheme = when {
                text.startsWith("stremio://", ignoreCase = true) -> "https://" + text.substring("stremio://".length)
                "://" in text -> text
                else -> "https://$text"
            }
            val url = withScheme.toHttpUrlOrNull() ?: return Invalid
            if ('.' !in url.host && ':' !in url.host && url.host != "localhost") return Invalid
            val segments = url.encodedPathSegments.filter(String::isNotEmpty)
            val path = if (segments.lastOrNull() in setOf("manifest.json", "configure")) segments.dropLast(1) else segments
            val isPublicInstance = path.isEmpty() || path == listOf("stremio")
            if (isPublicInstance && segments.lastOrNull() != "manifest.json") return ConfigurePage
            val cleaned = url.newBuilder().fragment(null).encodedPath("/").apply { path.forEach(::addEncodedPathSegment) }.build()
            return Valid(
                cleaned.newBuilder().query(null).build().toString().trimEnd('/') +
                    cleaned.encodedQuery?.let { "?$it" }.orEmpty()
            )
        }
    }
}

/** Recognises an AIOStreams addon that was added without the link screen. Its owner can rename it, so this can miss one. */
fun Addon.looksLikeAioStreams(): Boolean =
    id.contains("aiostreams", ignoreCase = true) || name.contains("aiostreams", ignoreCase = true)
