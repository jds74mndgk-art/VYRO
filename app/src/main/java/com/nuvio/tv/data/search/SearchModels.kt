package com.nuvio.tv.data.search

import com.nuvio.tv.data.tmdb.FilmStatus
import com.nuvio.tv.data.tmdb.TmdbItem
import com.nuvio.tv.data.tmdb.TmdbMediaType
import com.nuvio.tv.data.tmdb.TmdbPerson
import com.nuvio.tv.data.tmdb.TmdbTitle

enum class SearchKind { MOVIE, SERIES, PERSON }

enum class SearchFilter(internal val kinds: Set<SearchKind>) {
    ALL(SearchKind.entries.toSet()),
    MOVIES(setOf(SearchKind.MOVIE)),
    SERIES(setOf(SearchKind.SERIES)),
    PEOPLE(setOf(SearchKind.PERSON))
}

data class SearchHit(
    /** `tmdb:<id>`, or the id under which a watched or saved title is known. */
    val id: String,
    val kind: SearchKind,
    val title: String,
    val originalTitle: String? = null,
    /** Poster, or the photo of a person. */
    val poster: String? = null,
    val backdrop: String? = null,
    val overview: String? = null,
    /** First release or first broadcast, as `yyyy-MM-dd` or only the year. */
    val date: String? = null,
    val rating: Double? = null,
    val votes: Int = 0,
    val popularity: Double = 0.0,
    /** Set for a film that cannot be watched at home yet. Such films are shown, with a label. */
    val release: FilmStatus? = null
) {
    val tmdbId: Int? get() = id.removePrefix("tmdb:").takeIf { id.startsWith("tmdb:") }?.toIntOrNull()
}

enum class SearchProblem { MISSING_KEY, INVALID_KEY, UNAVAILABLE }

data class SearchResults(
    val query: String,
    val hits: List<SearchHit>,
    /** More is on the way, so an empty list does not yet mean nothing was found. */
    val isLoading: Boolean = false,
    /** TMDB could not answer; [hits] then only holds what was already on the device. */
    val problem: SearchProblem? = null
)

private const val IMAGES = "https://image.tmdb.org/t/p"

/** Null for a result that has nothing to show on a card. */
internal fun TmdbItem.toHit(): SearchHit? = when (this) {
    is TmdbTitle -> SearchHit(
        id = "tmdb:$id",
        kind = if (type == TmdbMediaType.TV) SearchKind.SERIES else SearchKind.MOVIE,
        title = title,
        originalTitle = originalTitle,
        poster = posterPath?.let { "$IMAGES/w500$it" },
        backdrop = backdropPath?.let { "$IMAGES/w780$it" },
        overview = overview,
        date = date,
        rating = voteAverage?.takeIf { it > 0 },
        votes = voteCount,
        popularity = popularity
    ).takeIf { posterPath != null || backdropPath != null }
    is TmdbPerson -> profilePath?.let {
        SearchHit(
            id = "tmdb:$id",
            kind = SearchKind.PERSON,
            title = name,
            poster = "$IMAGES/w500$it",
            popularity = popularity
        )
    }
}
