package com.nuvio.tv.data.recommend

import com.nuvio.tv.data.tmdb.TmdbMediaType
import com.nuvio.tv.data.tmdb.TmdbResult
import com.nuvio.tv.domain.model.MetaPreview

data class TitleKey(val type: TmdbMediaType, val id: Int) {
    override fun toString() = "${type.path}:$id"
}

/** What one title says about a taste. [weight] runs from about -1.5 to 1.5 and fades with age. */
internal data class TasteSignal(
    val contentId: String,
    val type: TmdbMediaType,
    val title: String,
    val weight: Double,
    /** Started or finished, so it is no longer a suggestion. */
    val seen: Boolean,
    val atMs: Long,
    /** An opinion the user gave by hand, which outranks everything else. */
    val rated: Boolean = false
)

internal data class TastePerson(val id: Int, val name: String, /** 0 to 1: how much the part counts. */ val share: Double)

/** A title the user has an opinion on, with what TMDB knows about it. */
internal data class TasteSeed(
    val weight: Double,
    val genres: List<Pair<Int, String>>,
    val people: List<TastePerson>,
    val year: Int?
)

data class TasteGenre(val id: Int, val name: String, /** -1 (avoided) to 1 (favourite). */ val score: Double)
data class TasteFavourite(val personId: Int, val name: String, val score: Double)

/** The taste of one profile, strongest first. Genre ids are those of films, also for series. */
data class TasteProfile(
    val genres: List<TasteGenre> = emptyList(),
    val people: List<TasteFavourite> = emptyList(),
    /** Score by first year of the decade. */
    val decades: Map<Int, Double> = emptyMap()
) {
    val isEmpty get() = genres.isEmpty() && people.isEmpty()
}

/** Why a title is suggested. */
sealed interface RecommendationReason {
    /** People who liked [title] also watch this, according to TMDB. */
    data class BecauseYouWatched(val title: String) : RecommendationReason
    data class WithPerson(val personId: Int, val name: String) : RecommendationReason
    data class LikesGenre(val genreId: Int, val name: String) : RecommendationReason
    data object WellRated : RecommendationReason
    data class Popular(val inNetherlands: Boolean) : RecommendationReason
    /** Outside the usual taste on purpose. */
    data object SomethingNew : RecommendationReason
}

data class Recommendation(
    val key: TitleKey,
    val title: MetaPreview,
    val score: Double,
    val reason: RecommendationReason
)

/** [profileId] is the profile these belong to: drop them when another profile became active meanwhile. */
data class Recommendations(
    val profileId: Int,
    val items: List<Recommendation>,
    /** Set when TMDB gave nothing at all. */
    val failure: TmdbResult? = null
)
