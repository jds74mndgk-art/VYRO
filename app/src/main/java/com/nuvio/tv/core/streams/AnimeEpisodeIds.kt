package com.nuvio.tv.core.streams

import java.util.Locale

internal val ANIME_ID_PREFIXES = setOf("kitsu", "mal", "anilist", "anidb")

/**
 * Absolute episode number encoded in [videoId], or null when the id is not an
 * anime absolute-episode form (`prefix:showId:episode`).
 */
fun absoluteAnimeEpisodeNumber(videoId: String): Int? {
    val parts = videoId.trim().split(':')
    // MAL/Kitsu/AniList/AniDB episode IDs are exactly three segments.
    // There is no season field on these trackers.
    if (parts.size != 3) return null
    val prefix = parts[0].lowercase(Locale.US)
    if (prefix !in ANIME_ID_PREFIXES) return null
    // Require a non-empty numeric show id so garbage like "mal::12" is rejected.
    if (parts[1].isBlank() || parts[1].toLongOrNull() == null) return null
    return parts[2].toIntOrNull()
}
