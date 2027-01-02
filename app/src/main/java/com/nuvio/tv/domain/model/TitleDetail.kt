package com.nuvio.tv.domain.model

import androidx.compose.runtime.Immutable

/** Everything the detail page of a film or series shows, except the episodes: those load per season. */
@Immutable
data class TitleDetail(
    val tmdbId: Int,
    val type: ContentType,
    val imdbId: String?,
    val title: String,
    val originalTitle: String?,
    /** ISO 639-1. */
    val originalLanguage: String?,
    val description: String?,
    val poster: String?,
    val backdrop: String?,
    val logo: String?,
    /** First release or first broadcast, as `yyyy-MM-dd`. */
    val released: String?,
    /** "2025", or for a series "2022-2025" and "2025-" while it still runs. */
    val releaseInfo: String?,
    val status: String?,
    /** Films only. */
    val runtimeMinutes: Int?,
    /** TMDB's score out of ten, null while nobody voted. TMDB has no IMDb score. */
    val rating: Float?,
    val genres: List<String>,
    /** The Dutch certification, else the American one, as TMDB writes it ("16", "PG-13"). */
    val ageRating: String?,
    /** The directors of a film, the creators of a series. */
    val directors: List<MetaCastMember>,
    val cast: List<MetaCastMember>,
    /** Series only. Specials (season 0) come last. */
    val seasons: List<SeasonSummary>,
    /** Trailers first, then teasers, clips and the rest. */
    val trailers: List<MetaTrailer>,
    /** May hold films that are not out at home yet. */
    val similar: List<MetaPreview>,
    /** A second picture for the detail page, other than the poster and backdrop seen elsewhere. */
    val artwork: String? = null,
    /** Posters and backdrops to choose from by hand, the best first. */
    val posterChoices: List<String> = emptyList(),
    val backdropChoices: List<String> = emptyList(),
    /** TMDB's ids of [genres], in the same order. */
    val genreIds: List<Int> = emptyList()
)

@Immutable
data class SeasonSummary(
    val number: Int,
    val name: String?,
    val episodeCount: Int,
    val airDate: String?,
    val poster: String?
)
