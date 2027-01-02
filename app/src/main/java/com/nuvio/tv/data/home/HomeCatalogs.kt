package com.nuvio.tv.data.home

import android.content.Context
import com.nuvio.tv.R
import com.nuvio.tv.data.recommend.RecommendationReason
import com.nuvio.tv.data.recommend.Recommender
import com.nuvio.tv.core.network.NetworkResult
import com.nuvio.tv.data.tmdb.FilmReleaseRepository
import com.nuvio.tv.data.tmdb.FilmStatus
import com.nuvio.tv.data.tmdb.TmdbCatalogRepository
import com.nuvio.tv.data.tmdb.TmdbDiscoverQuery
import com.nuvio.tv.data.tmdb.TmdbMediaType
import com.nuvio.tv.data.tmdb.TmdbReleaseQuery
import com.nuvio.tv.data.tmdb.TmdbResult
import com.nuvio.tv.data.tmdb.TmdbTitle
import com.nuvio.tv.data.tmdb.onlyAtHome
import com.nuvio.tv.data.tmdb.TmdbTrendingWindow
import com.nuvio.tv.data.tmdb.toDate
import com.nuvio.tv.domain.model.CatalogRow
import com.nuvio.tv.domain.model.ContentType
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.domain.model.PosterShape
import com.nuvio.tv.domain.model.VYRO_HOME_ID
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/** Fills the VYRO rows of the homepage from TMDB. Films that only run in cinemas are left out. */
@Singleton
class HomeCatalogs @Inject constructor(
    @ApplicationContext private val context: Context,
    private val catalog: TmdbCatalogRepository,
    private val releases: FilmReleaseRepository,
    private val recommender: Recommender
) {
    private class Titles(val items: List<MetaPreview>, val hasMore: Boolean = false)

    private class Failure(val result: TmdbResult) : Exception()

    suspend fun load(rowId: String, name: String, type: String, skip: Int): NetworkResult<CatalogRow> {
        val row = HomeRowKind.entries.firstOrNull { it.id == rowId }
        val mode = HomeMode.entries.firstOrNull { it.type == type }
        if (row == null || mode == null) return NetworkResult.Error("Unknown row $rowId")
        val page = skip / PAGE_SIZE + 1
        var title = name
        val titles = try {
            when (row) {
                HomeRowKind.TOP_PICKS -> topPicks(mode)
                HomeRowKind.BECAUSE_YOU_WATCHED -> {
                    val because = recommender.becauseYouWatched(mode.media.toSet())
                    because?.let { title = context.getString(R.string.home_row_because_title, it.title) }
                    Titles(because?.items.orEmpty())
                }
                HomeRowKind.HIDDEN_GEMS -> Titles(recommender.hiddenGems(mode.media.toSet()))
                HomeRowKind.TRENDING_NETHERLANDS -> trendingInNetherlands(mode, page)
                HomeRowKind.TRENDING -> trending(mode, page)
                HomeRowKind.POPULAR -> popular(mode, page)
                HomeRowKind.COMING_HOME -> comingHome()
            }
        } catch (e: Failure) {
            val message = if (e.result == TmdbResult.InvalidKey) {
                R.string.home_rows_invalid_key
            } else {
                R.string.home_rows_unavailable
            }
            return NetworkResult.Error(context.getString(message))
        }
        return NetworkResult.Success(
            CatalogRow(
                addonId = VYRO_HOME_ID,
                addonName = "VYRO",
                addonBaseUrl = "",
                catalogId = rowId,
                catalogName = title,
                type = ContentType.fromString(type),
                rawType = type,
                items = titles.items,
                hasMore = titles.hasMore,
                currentPage = page - 1,
                supportsSkip = row.hasMorePages,
                skipStep = PAGE_SIZE,
                nextSkip = page * PAGE_SIZE
            )
        )
    }

    private suspend fun trending(mode: HomeMode, page: Int): Titles {
        val result = when (val single = mode.media.singleOrNull()) {
            null -> catalog.trendingAll(TmdbTrendingWindow.WEEK, page)
            else -> catalog.trending(single, TmdbTrendingWindow.WEEK, page)
        }
        return mixed(listOf(result), page).let { Titles(atHome(it.first), it.second) }
    }

    private suspend fun popular(mode: HomeMode, page: Int): Titles {
        val results = eachType(mode) { type ->
            when (type) {
                TmdbMediaType.MOVIE -> catalog.filmReleases(
                    TmdbReleaseQuery("US", HOME_RELEASES, to = releases.today().toString(), minVotes = 50),
                    page
                )
                TmdbMediaType.TV -> catalog.discover(
                    TmdbDiscoverQuery(type, minVotes = 50, withoutGenres = DAILY_TV),
                    page
                )
            }
        }
        return mixed(results, page).let { Titles(atHome(it.first), it.second) }
    }

    /**
     * TMDB has no trending list per country. This is its popularity, limited to what Dutch streaming
     * services offer now, so these films need no release check.
     */
    private suspend fun trendingInNetherlands(mode: HomeMode, page: Int): Titles {
        val results = eachType(mode) { type ->
            catalog.discover(trendingInNetherlands(type, releases.today()), page)
        }
        return mixed(results, page).let { (titles, more) -> Titles(titles.map { it.toPreview() }, more) }
    }

    /** The suggestions of the recommendation engine, each with a short reason in place of the year. */
    private suspend fun topPicks(mode: HomeMode): Titles {
        val result = recommender.recommend(mode.media.toSet(), MAX_PICKS)
        if (result.items.isEmpty()) result.failure?.let { throw Failure(it) }
        return Titles(result.items.map { it.title.copy(releaseNote = reason(it.reason)) })
    }

    private fun reason(reason: RecommendationReason): String = when (reason) {
        is RecommendationReason.BecauseYouWatched -> context.getString(R.string.reason_because, reason.title)
        is RecommendationReason.WithPerson -> context.getString(R.string.reason_person, reason.name)
        is RecommendationReason.LikesGenre -> context.getString(R.string.reason_genre, reason.name)
        RecommendationReason.WellRated -> context.getString(R.string.reason_well_rated)
        is RecommendationReason.Popular -> context.getString(
            if (reason.inNetherlands) R.string.reason_popular_nl else R.string.reason_popular
        )
        RecommendationReason.SomethingNew -> context.getString(R.string.reason_new)
    }

    /** Films with a date at home first, soonest on top, then films in the cinema without a date yet. */
    private suspend fun comingHome(): Titles {
        val today = releases.today()
        val digital = listOf("NL", "US").map { region ->
            TmdbReleaseQuery(
                region,
                HOME_RELEASES,
                from = today.plusDays(1).toString(),
                to = today.plusMonths(3).toString()
            )
        }
        val cinema = TmdbReleaseQuery("NL", "2|3", from = today.minusMonths(3).toString(), to = today.toString())
        val results = coroutineScope { (digital + cinema).map { async { catalog.filmReleases(it) } }.awaitAll() }
        val films = mixed(results, 1).first
        val coming = films.zip(statuses(films)).mapNotNull { (film, status) ->
            val note = status?.let { context.releaseNote(it, today) } ?: return@mapNotNull null
            val homeDate = when (status) {
                is FilmStatus.InCinema -> status.homeDate
                is FilmStatus.Expected -> status.homeDate
                FilmStatus.AtHome -> null
            }
            film.toPreview().copy(releaseNote = note) to (homeDate ?: LocalDate.MAX)
        }
        return Titles(coming.sortedBy { it.second }.map { it.first })
    }

    private suspend fun eachType(mode: HomeMode, load: suspend (TmdbMediaType) -> TmdbResult) =
        coroutineScope { mode.media.map { async { load(it) } }.awaitAll() }

    /** Takes one title from each list in turn. One working list is enough. */
    private fun mixed(results: List<TmdbResult>, page: Int): Pair<List<TmdbTitle>, Boolean> {
        val lists = results.mapNotNull { it.titles() }
        if (lists.isEmpty()) throw Failure(results.first())
        val titles = (0 until lists.maxOf { it.size })
            .flatMap { index -> lists.mapNotNull { it.getOrNull(index) } }
            .distinctBy { it.type to it.id }
        val lastPage = results.filterIsInstance<TmdbResult.Success>().maxOf { it.page.totalPages }
        return titles to (page < minOf(lastPage, MAX_PAGES))
    }

    private suspend fun atHome(titles: List<TmdbTitle>): List<MetaPreview> =
        releases.onlyAtHome(titles.map { it.toPreview() })

    private suspend fun statuses(titles: List<TmdbTitle>): List<FilmStatus?> = coroutineScope {
        titles.map { async { if (it.type == TmdbMediaType.MOVIE) releases.status(it.id, it.date) else null } }.awaitAll()
    }

    private fun TmdbResult.titles(): List<TmdbTitle>? =
        (this as? TmdbResult.Success)?.page?.items?.filterIsInstance<TmdbTitle>()?.filter { it.posterPath != null }

    companion object {
        const val PAGE_SIZE = 20
        private const val MAX_PAGES = 10
        private const val MAX_PICKS = 40
        private const val HOME_RELEASES = "4|5|6"

    }
}

/** News, soaps and talk shows: popular every day, but not something to pick for an evening. */
internal const val DAILY_TV = "10763,10766,10767"

private const val IMAGES = "https://image.tmdb.org/t/p"

/** Popular titles that a Dutch streaming service offers now. */
internal fun trendingInNetherlands(type: TmdbMediaType, today: LocalDate) = TmdbDiscoverQuery(
    type,
    streamingIn = "NL",
    // The first of the month, so the saved answer stays valid for longer than a day.
    firstReleaseFrom = today.withDayOfMonth(1).minusMonths(18).toString().takeIf { type == TmdbMediaType.MOVIE },
    withoutGenres = DAILY_TV.takeIf { type == TmdbMediaType.TV }
)

internal fun TmdbTitle.toPreview() = MetaPreview(
    id = "tmdb:$id",
    type = if (type == TmdbMediaType.TV) ContentType.SERIES else ContentType.MOVIE,
    name = title,
    poster = posterPath?.let { "$IMAGES/w500$it" },
    posterShape = PosterShape.POSTER,
    background = backdropPath?.let { "$IMAGES/w1280$it" },
    logo = null,
    description = overview,
    releaseInfo = date?.take(4),
    released = date,
    imdbRating = voteAverage?.takeIf { it > 0 }?.toFloat(),
    voteCount = voteCount,
    genres = emptyList()
)
