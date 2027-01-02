package com.nuvio.tv.data.repository

import android.content.Context
import com.nuvio.tv.R
import com.nuvio.tv.core.logging.Log
import com.nuvio.tv.core.logging.redactUrls
import com.nuvio.tv.core.network.NetworkResult
import com.nuvio.tv.core.network.safeApiCall
import com.nuvio.tv.data.mapper.toDomain
import com.nuvio.tv.data.remote.api.AddonApi
import com.nuvio.tv.data.remote.dto.StreamDto
import com.nuvio.tv.domain.model.Addon
import com.nuvio.tv.domain.model.Stream
import dagger.hilt.android.qualifiers.ApplicationContext
import java.net.URLEncoder
import javax.inject.Inject
import kotlinx.coroutines.CancellationException

/** Gets streams over the Stremio addon protocol, which is how AIOStreams delivers them. */
class AddonStreamSource @Inject constructor(
    @ApplicationContext private val context: Context,
    private val api: AddonApi
) {
    suspend fun streams(
        addon: Addon,
        type: String,
        videoId: String
    ): NetworkResult<List<Stream>> {
        val cleanBaseUrl = addon.baseUrl.trimEnd('/')
        val queryStart = cleanBaseUrl.indexOf('?')
        val basePath = if (queryStart >= 0) cleanBaseUrl.substring(0, queryStart).trimEnd('/') else cleanBaseUrl
        val baseQuery = if (queryStart >= 0) cleanBaseUrl.substring(queryStart) else ""
        val encodedType = encodePathSegment(type)
        val encodedVideoId = encodePathSegment(videoId)
        val streamUrl = "$basePath/stream/$encodedType/$encodedVideoId.json$baseQuery"
        Log.d(TAG, "Fetching streams type=$type videoId=$videoId url=$streamUrl")

        // Display info comes from the installed addon the caller already holds. Calling
        // addonRepository.fetchAddon() here caused an unconditional manifest GET ahead of every
        // queried addon's stream request: fetchAddon is the low-level fetch that does not consult
        // the cache, so this sidestepped the manifest-cache policy in AddonRepositoryImpl.
        val addonName = addon.displayName
        val addonLogo = addon.logo

        return when (val result = safeApiCall(context) { api.getStreams(streamUrl) }) {
            is NetworkResult.Success -> {
                val (notices, playable) = result.data.streams.orEmpty().partition(StreamDto::isNotice)
                Log.d(TAG, "Streams success addon=$addonName count=${playable.size} notices=${notices.size} url=$streamUrl")
                val problem = notices.firstNotNullOfOrNull(StreamDto::problemText)
                if (playable.isEmpty() && problem != null) {
                    NetworkResult.Error(problem)
                } else {
                    val streams = playable.map { it.toDomain(addonName, addonLogo) }.withPlayableSource()
                    if (playable.isNotEmpty() && streams.isEmpty()) {
                        NetworkResult.Error(context.getString(R.string.stream_error_detail_no_direct_links))
                    } else {
                        NetworkResult.Success(streams)
                    }
                }
            }
            is NetworkResult.Error -> {
                Log.w(
                    TAG,
                    "Streams failed addon=$addonName code=${result.code} message=${result.message} url=$streamUrl"
                )
                result
            }
            NetworkResult.Loading -> NetworkResult.Loading
        }
    }

    /**
     * Fetch meta for the given content and extract inline streams from the
     * matching video entry.  Returns an empty list when the addon doesn't
     * support meta or the video has no inline streams.
     */
    suspend fun inlineStreams(
        addon: Addon,
        type: String,
        videoId: String
    ): List<Stream> {
        // For inline streams the meta is fetched using the content-level ID
        // (everything before the video-specific suffix).  For "other" type
        // the videoId IS the content ID; for series it is contentId:S:E.
        // Video ID formats:
        //   tt1234567:1:5      → metaId = tt1234567
        //   mal:63375:1:5      → metaId = mal:63375
        //   kitsu:12345:2      → metaId = kitsu:12345
        // Strategy: drop up to 2 trailing numeric segments (season, episode)
        // but never reduce below 2 segments for prefixed IDs (mal:X, kitsu:X).
        val metaId = run {
            val parts = videoId.split(":")
            if (parts.size <= 1) return@run videoId
            // Count trailing numeric segments
            val trailingNumericCount = parts.reversed().takeWhile { it.toIntOrNull() != null }.size
            // Keep at least 2 segments for prefixed IDs (e.g. "mal:63375"),
            // or 1 segment for IMDB-style IDs (e.g. "tt1234567")
            val firstSegment = parts.first()
            val minSegments = if (firstSegment.startsWith("tt") || firstSegment.toIntOrNull() != null) 1 else 2
            val segmentsToDrop = trailingNumericCount.coerceAtMost((parts.size - minSegments).coerceAtLeast(0))
            if (segmentsToDrop > 0) {
                parts.dropLast(segmentsToDrop).joinToString(":")
            } else {
                videoId
            }
        }
        val cleanBaseUrl = addon.baseUrl.trimEnd('/')
        val queryStart = cleanBaseUrl.indexOf('?')
        val basePath = if (queryStart >= 0) cleanBaseUrl.substring(0, queryStart).trimEnd('/') else cleanBaseUrl
        val baseQuery = if (queryStart >= 0) cleanBaseUrl.substring(queryStart) else ""
        val encodedType = encodePathSegment(type)
        val encodedMetaId = encodePathSegment(metaId)
        val metaUrl = "$basePath/meta/$encodedType/$encodedMetaId.json$baseQuery"
        Log.d(TAG, "Fetching inline streams via meta type=$type metaId=$metaId videoId=$videoId url=$metaUrl")
        return try {
            when (val result = safeApiCall(context) { api.getMeta(metaUrl) }) {
                is NetworkResult.Success -> {
                    val metaDto = result.data.meta ?: return emptyList()
                    val matchingVideo = metaDto.videos?.firstOrNull { it.id == videoId }
                    val streams = matchingVideo?.streams
                        ?.map { it.toDomain(addon.displayName, addon.logo) }
                        ?.withPlayableSource()
                        ?: emptyList()
                    Log.d(TAG, "Inline streams from meta: addon=${addon.displayName} videoId=$videoId found=${streams.size}")
                    streams
                }
                else -> emptyList()
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.w(TAG, "Failed to fetch inline streams from meta for ${addon.displayName}: ${e.message}")
            emptyList()
        }
    }

    private fun encodePathSegment(value: String): String =
        URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    private companion object {
        const val TAG = "AddonStreamSource"
    }
}

/** Leaves out torrents and Usenet releases the addon sent without a link: this app has no engine to open them. */
internal fun List<Stream>.withPlayableSource(): List<Stream> = filter(Stream::hasPlayableSource)

private const val MAX_PROBLEM_LENGTH = 200
private val noticeTypes = setOf("error", "statistic")

/**
 * AIOStreams reports errors and statistics as rows between the streams. `streamData.type` names them, but a server only
 * sends that field when its owner allows it. Without it, such a row is known by its link to the project page.
 */
internal fun StreamDto.isNotice(): Boolean {
    val type = (streamData as? Map<*, *>)?.get("type") as? String
    if (type in noticeTypes) return true
    val isPlayable = listOf(url, infoHash, ytId).any { !it.isNullOrBlank() } || clientResolve != null
    return !isPlayable && externalUrl?.contains("Viren070/AIOStreams", ignoreCase = true) == true
}

/** What went wrong, or null when this row only holds statistics. */
internal fun StreamDto.problemText(): String? {
    val data = streamData as? Map<*, *>
    val type = data?.get("type") as? String
    val isError = type == "error" || (type == null && name.orEmpty().contains('❌'))
    if (!isError) return null
    val error = data?.get("error") as? Map<*, *>
    val parts = listOf(error?.get("title") as? String ?: name, error?.get("description") as? String ?: description ?: title)
    val text = parts.mapNotNull { part -> part?.replace("[❌]", "")?.replace("❌", "")?.trim()?.takeIf(String::isNotEmpty) }
        .distinct().joinToString(": ").replace(Regex("\\s+"), " ")
    return redactUrls(text).take(MAX_PROBLEM_LENGTH).ifEmpty { null }
}
