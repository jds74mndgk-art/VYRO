package com.nuvio.tv.data.artwork

import com.nuvio.tv.data.remote.api.TmdbImage

/**
 * Picks the TMDB image that fits a place best: the right shape first, then the language, then
 * resolution and votes. Posters and logos are English, never the app language.
 */
object ArtworkPicker {
    private val POSTER_RATIO = 0.6..0.75
    private val BACKDROP_RATIO = 1.6..1.9
    private const val POSTER_WIDTH = 500
    private const val BACKDROP_WIDTH = 1280

    /** What a vote average counts as while few people voted. */
    private const val PRIOR_SCORE = 5.0
    private const val PRIOR_VOTES = 3

    /** English first, then without text. */
    fun posters(images: List<TmdbImage>?): List<String> =
        ranked(images, POSTER_RATIO, POSTER_WIDTH, listOf("en", null))

    /** For places that crop a poster into another shape, where text would be cut off. */
    fun textlessPosters(images: List<TmdbImage>?): List<String> =
        ranked(images, POSTER_RATIO, POSTER_WIDTH, listOf(null))

    /** Without text: the title comes as a separate logo. */
    fun backdrops(images: List<TmdbImage>?): List<String> =
        ranked(images, BACKDROP_RATIO, BACKDROP_WIDTH, listOf(null))

    /** The English logo, else one without a language, else the one of the original title. */
    fun logo(images: List<TmdbImage>?, originalLanguage: String?): String? {
        return ranked(images, null, 1, listOf("en", null, originalLanguage).distinct()).firstOrNull()
    }

    private fun ranked(
        images: List<TmdbImage>?,
        ratio: ClosedFloatingPointRange<Double>?,
        width: Int,
        languages: List<String?>
    ): List<String> = images.orEmpty()
        .filter { it.filePath != null && it.iso6391 in languages && it.fits(ratio) }
        .sortedWith(
            compareBy<TmdbImage> { languages.indexOf(it.iso6391) }
                // Too small for the place only when nothing larger is there.
                .thenByDescending { (it.width ?: width) >= width }
                .thenByDescending { it.score(width) }
        )
        .mapNotNull { it.filePath }
        .distinct()

    private fun TmdbImage.fits(ratio: ClosedFloatingPointRange<Double>?): Boolean {
        val w = width ?: return true
        val h = height?.takeIf { it > 0 } ?: return true
        return ratio == null || w.toDouble() / h in ratio
    }

    private fun TmdbImage.score(wanted: Int): Double {
        val votes = voteCount ?: 0
        val rating = ((voteAverage ?: 0.0) * votes + PRIOR_SCORE * PRIOR_VOTES) / (votes + PRIOR_VOTES)
        // Up to one point for resolution, full at twice the size of the place.
        val sharpness = minOf(width ?: wanted, wanted * 2).toDouble() / (wanted * 2)
        return rating + sharpness
    }
}
