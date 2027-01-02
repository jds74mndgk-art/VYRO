package com.nuvio.tv.domain.model

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

/** Images picked by hand for one title. Null leaves that image to the app. */
@Immutable
@Serializable
data class ArtworkChoice(val poster: String? = null, val backdrop: String? = null)

/** A film and a series can share an id, so the type is part of the key. */
fun artworkKey(type: String, id: String): String = (if (isSeriesLikeType(type)) "tv:" else "movie:") + id

fun MetaPreview.withArtwork(choices: Map<String, ArtworkChoice>): MetaPreview {
    val choice = choices[artworkKey(apiType, id)] ?: return this
    return copy(
        poster = choice.poster ?: poster,
        background = choice.backdrop ?: background,
        landscapePoster = choice.backdrop ?: landscapePoster
    )
}
