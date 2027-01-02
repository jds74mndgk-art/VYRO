package com.nuvio.tv.data.recommend

import com.nuvio.tv.data.tmdb.TmdbMediaType
import com.nuvio.tv.domain.model.MetaPreview
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sqrt

internal data class Candidate(val key: TitleKey, val title: MetaPreview, val genreIds: List<Int>)

/** What TMDB suggests next to a title the user liked: [titles] in TMDB's order. */
internal data class SimilarTitles(val seedTitle: String, val weight: Double, val titles: List<TitleKey>)

internal data class RankingInput(
    val candidates: List<Candidate>,
    val profile: TasteProfile = TasteProfile(),
    val similar: List<SimilarTitles> = emptyList(),
    /** The titles of each favourite, by person id. */
    val credits: Map<Int, Set<TitleKey>> = emptyMap(),
    /** Most popular first. */
    val popularInNetherlands: List<TitleKey> = emptyList(),
    val popularWorldwide: List<TitleKey> = emptyList(),
    val shown: Map<String, ShownTitle> = emptyMap(),
    /** Epoch day. */
    val today: Long = 0
)

internal data class Scored(
    val candidate: Candidate,
    val score: Double,
    val reason: RecommendationReason,
    /** Good, but nothing in the profile leads to it. */
    val outsideTaste: Boolean
)

/** The sums behind the recommendations. Works on the device, without network, storage or clock. */
internal object RecommendationEngine {
    // Starting values from VYRO_DISCOVERY_ENGINE.md. Together 1.
    private const val THEME = 0.35
    private const val PEOPLE = 0.20
    private const val SIMILAR = 0.20
    private const val QUALITY = 0.15
    private const val POPULARITY = 0.10

    /** Votes that the average of all titles counts for, so three tens do not beat a thousand eights. */
    private const val PRIOR_VOTES = 200.0
    private const val PRIOR_RATING = 6.5
    private const val MAX_SAME_GENRE = 3
    private const val NEW_EVERY = 10
    const val SHOWN_DAYS = 5L

    /** TMDB has joint genres for series. Films keep them apart. */
    private val seriesGenres = mapOf(10759 to listOf(28, 12), 10765 to listOf(878, 14), 10768 to listOf(10752))
    private val sharedGenres = setOf(16, 35, 80, 99, 18, 10751, 9648, 37)

    fun filmGenres(ids: List<Int>): List<Int> = ids.flatMap { seriesGenres[it] ?: listOf(it) }.distinct()

    /** The genre to ask TMDB for, null where it has no such genre. */
    fun genreFor(type: TmdbMediaType, filmGenre: Int): Int? = when {
        type == TmdbMediaType.MOVIE || filmGenre in sharedGenres -> filmGenre
        else -> seriesGenres.entries.firstOrNull { filmGenre in it.value }?.key
    }

    fun profile(seeds: List<TasteSeed>): TasteProfile {
        val genres = HashMap<Int, Double>()
        val names = HashMap<Int, String>()
        val people = HashMap<Int, Double>()
        val peopleNames = HashMap<Int, String>()
        val decades = HashMap<Int, Double>()
        seeds.filter { it.weight != 0.0 }.forEach { seed ->
            val ids = filmGenres(seed.genres.map { it.first })
            ids.forEach { genres.merge(it, seed.weight / sqrt(ids.size.toDouble()), Double::plus) }
            seed.genres.forEach { (id, name) ->
                // The name of a joint genre only serves until a film brings the exact one.
                seriesGenres[id]?.forEach { names.putIfAbsent(it, name) } ?: names.put(id, name)
            }
            seed.people.forEach {
                people.merge(it.id, seed.weight * it.share, Double::plus)
                peopleNames[it.id] = it.name
            }
            seed.year?.let { decades.merge(it / 10 * 10, seed.weight, Double::plus) }
        }
        // One title alone does not make a genre or a person a full favourite.
        val topGenre = maxOf(1.0, genres.values.maxOfOrNull(::abs) ?: 0.0)
        val topPerson = maxOf(2.0, people.values.maxOrNull() ?: 0.0)
        val topDecade = maxOf(1.0, decades.values.maxOfOrNull(::abs) ?: 0.0)
        return TasteProfile(
            genres = genres.map { (id, sum) -> TasteGenre(id, names.getValue(id), sum / topGenre) }
                .sortedWith(compareByDescending<TasteGenre> { it.score }.thenBy { it.id }),
            people = people.filterValues { it > 0 }
                .map { (id, sum) -> TasteFavourite(id, peopleNames.getValue(id), sum / topPerson) }
                .sortedWith(compareByDescending<TasteFavourite> { it.score }.thenBy { it.personId }),
            decades = decades.mapValues { it.value / topDecade }
        )
    }

    /** Best first. Watched titles must be left out of the candidates already. */
    fun score(input: RankingInput): List<Scored> {
        val genres = input.profile.genres.associateBy { it.id }
        val netherlands = ranks(input.popularInNetherlands)
        val worldwide = ranks(input.popularWorldwide)
        val similar = HashMap<TitleKey, MutableList<Pair<String, Double>>>()
        input.similar.filter { it.weight > 0 }.forEach { list ->
            list.titles.forEachIndexed { index, key ->
                similar.getOrPut(key) { mutableListOf() } += list.seedTitle to list.weight / (1 + index / 5.0)
            }
        }
        return input.candidates.distinctBy { it.key }.map { candidate ->
            val key = candidate.key
            val ids = filmGenres(candidate.genreIds)
            val genreFit = if (ids.isEmpty()) 0.0 else ids.sumOf { genres[it]?.score ?: 0.0 } / ids.size
            val year = candidate.title.released?.take(4)?.toIntOrNull()
            val decadeFit = year?.let { input.profile.decades[it / 10 * 10] } ?: 0.0
            val theme = 0.8 * genreFit + 0.2 * decadeFit

            val favourites = input.profile.people.filter { key in input.credits[it.personId].orEmpty() }
            val people = favourites.sumOf { it.score }.coerceAtMost(1.0)
            val leads = similar[key].orEmpty()
            val alike = 1 - exp(-leads.sumOf { it.second })
            val quality = quality(candidate.title)
            val inNetherlands = netherlands[key] ?: 0.0
            val popularity = maxOf(inNetherlands, 0.5 * (worldwide[key] ?: 0.0))

            val parts = buildList<Pair<Double, RecommendationReason>> {
                leads.maxByOrNull { it.second }?.let {
                    add(SIMILAR * alike to RecommendationReason.BecauseYouWatched(it.first))
                }
                favourites.maxByOrNull { it.score }?.let {
                    add(PEOPLE * people to RecommendationReason.WithPerson(it.personId, it.name))
                }
                ids.mapNotNull { genres[it] }.maxByOrNull { it.score }?.takeIf { it.score > 0 }?.let {
                    add(THEME * theme to RecommendationReason.LikesGenre(it.id, it.name))
                }
                add(QUALITY * quality to RecommendationReason.WellRated)
                add(POPULARITY * popularity to RecommendationReason.Popular(inNetherlands > 0))
            }
            val total = THEME * theme + PEOPLE * people + SIMILAR * alike + QUALITY * quality + POPULARITY * popularity
            val tired = tiredness(input.shown[key.toString()], input.today)
            Scored(
                candidate = candidate,
                // A disliked genre can push the sum below zero, where a factor would lift it.
                score = if (total > 0) total * tired else total,
                reason = parts.maxBy { it.first }.second,
                outsideTaste = !input.profile.isEmpty && leads.isEmpty() && favourites.isEmpty() &&
                    genreFit in 0.0..0.2 && quality >= 0.5
            )
        }.sortedWith(
            compareByDescending<Scored> { it.score }
                .thenByDescending { it.candidate.title.voteCount }
                .thenBy { it.candidate.key.toString() }
        )
    }

    /**
     * The part of [scored] worth a check on being out at home: a bit more than fits, plus titles outside the taste.
     * One genre may not fill it, or [arrange] has nothing to vary with.
     */
    fun shortlist(scored: List<Scored>, limit: Int): List<Scored> {
        val size = limit + limit / 2
        val perGenre = HashMap<Int?, Int>()
        val (varied, rest) = scored.partition { perGenre.merge(it.mainGenre(), 1, Int::plus)!! <= limit * 3 / 4 }
        val best = varied.take(size) + rest.take((size - varied.size).coerceAtLeast(0))
        val outside = varied.drop(size).filter { it.outsideTaste }.take(limit / 5)
        return best + outside
    }

    /** At most three titles of one main genre in a row, and about one in ten outside the usual taste. */
    fun arrange(scored: List<Scored>, limit: Int): List<Scored> {
        val left = scored.toMutableList()
        val result = ArrayList<Scored>()
        while (left.isNotEmpty() && result.size < limit) {
            val newcomer = if (result.size % NEW_EVERY == NEW_EVERY - 1) left.firstOrNull { it.outsideTaste } else null
            val lastGenres = result.takeLast(MAX_SAME_GENRE).map { it.mainGenre() }
            val worn = lastGenres.firstOrNull()?.takeIf { lastGenres.size == MAX_SAME_GENRE && lastGenres.distinct().size == 1 }
            val next = newcomer?.copy(reason = RecommendationReason.SomethingNew)
                ?: left.firstOrNull { worn == null || it.mainGenre() != worn }
                ?: left.first()
            left.removeAll { it.candidate.key == next.candidate.key }
            result += next
        }
        return result
    }

    private fun Scored.mainGenre(): Int? = filmGenres(candidate.genreIds).firstOrNull()

    /** 0 to 1, where a 5 is nothing special and a 9 is perfect. */
    private fun quality(title: MetaPreview): Double {
        val votes = (title.voteCount ?: 0).toDouble()
        val rating = ((title.imdbRating ?: 0f) * votes + PRIOR_RATING * PRIOR_VOTES) / (votes + PRIOR_VOTES)
        return ((rating - 5) / 4).coerceIn(0.0, 1.0)
    }

    private fun ranks(keys: List<TitleKey>): Map<TitleKey, Double> {
        val unique = keys.distinct()
        return unique.withIndex().associate { (index, key) -> key to 1 - index.toDouble() / unique.size }
    }

    /** Today does not count, so a row keeps its order during the day. */
    private fun tiredness(shown: ShownTitle?, today: Long): Double {
        if (shown == null || shown.opened || today - shown.lastDay > SHOWN_DAYS) return 1.0
        val days = if (shown.lastDay == today) shown.days - 1 else shown.days
        return 0.9.pow(days).coerceAtLeast(0.6)
    }
}
