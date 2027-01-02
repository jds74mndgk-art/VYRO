package com.nuvio.tv.data.home

import android.content.Context
import com.nuvio.tv.R
import com.nuvio.tv.core.network.NetworkResult
import com.nuvio.tv.core.tmdb.TmdbService
import com.nuvio.tv.data.tmdb.FilmReleaseRepository
import com.nuvio.tv.data.tmdb.FilmStatus
import com.nuvio.tv.data.tmdb.TmdbCatalogRepository
import com.nuvio.tv.data.tmdb.TmdbDiscoverQuery
import com.nuvio.tv.data.tmdb.TmdbMediaType
import com.nuvio.tv.data.tmdb.TmdbReleaseQuery
import com.nuvio.tv.data.tmdb.TmdbResult
import com.nuvio.tv.data.tmdb.TmdbTitle
import com.nuvio.tv.data.tmdb.TmdbTrendingWindow
import com.nuvio.tv.data.tmdb.toDate
import com.nuvio.tv.domain.model.CatalogRow
import com.nuvio.tv.domain.model.ContentType
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.domain.model.PosterShape
import com.nuvio.tv.domain.model.VYRO_HOME_ID
import com.nuvio.tv.domain.model.WatchProgress
import com.nuvio.tv.domain.model.isSeriesLikeType
import com.nuvio.tv.domain.repository.WatchProgressRepository
import dagger.Lazy
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** Fills the VYRO rows of the homepage from TMDB. Films that only run in cinemas are left out. */
@Singleton
class HomeCatalogs @Inject constructor(
    @ApplicationContext private val context: Context,
    private val catalog: TmdbCatalogRepository,
    private val releases: FilmReleaseRepository,
    private val tmdbService: TmdbService,
    private val watchProgress: Lazy<WatchProgressRepository>
) {
    private class Titles(val items: List<MetaPreview>, val hasMore: Boolean = false)

    private class Failure(val result: TmdbResult) : Exception()

    suspend fun load(rowId: String, name: String, type: String, skip: Int): NetworkResult<CatalogRow> {
        val row = HomeRowKind.entries.firstOrNull { it.id == rowId }
        val mode = HomeMode.entries.firstOrNull { it.type == type }
        if (row == null || mode == null) return NetworkResult.Error("Unknown row $rowId")
        val page = skip / PAGE_SIZE + 1
        val titles = try {
            when (row) {
                HomeRowKind.TOP_PICKS -> topPicks(mode)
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
                catalogName = name,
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
        // The first of the month, so the saved answer stays valid for longer than a day.
        val recent = releases.today().withDayOfMonth(1).minusMonths(18).toString()
        val results = eachType(mode) { type ->
            catalog.discover(
                TmdbDiscoverQuery(
                    type,
                    streamingIn = "NL",
                    firstReleaseFrom = recent.takeIf { type == TmdbMediaType.MOVIE },
                    withoutGenres = DAILY_TV.takeIf { type == TmdbMediaType.TV }
                ),
                page
            )
        }
        return mixed(results, page).let { (titles, more) -> Titles(titles.map { it.toPreview() }, more) }
    }

    /** A simple start for the recommendation engine: what TMDB suggests next to recently watched titles. */
    private suspend fun topPicks(mode: HomeMode): Titles {
        val watched = withTimeoutOrNull(HISTORY_TIMEOUT_MS) { watchProgress.get().allProgress.first() }
            .orEmpty()
            .sortedByDescending { it.lastWatched }
            .distinctBy { it.contentId }
        val lists = coroutineScope {
            watched.filter { it.mediaType() in mode.media }.take(MAX_SEEDS).map { seed ->
                async {
                    val id = tmdbService.ensureTmdbId(seed.contentId, seed.contentType)?.toIntOrNull()
                    id?.let { catalog.recommendations(seed.mediaType(), it) }?.titles()
                }
            }.awaitAll().filterNotNull()
        }
        val seen = watched.flatMap { listOf(it.mediaType() to it.contentId, it.mediaType() to it.name.lowercase()) }.toSet()
        // A title that several watched titles lead to comes first.
        val scores = LinkedHashMap<TmdbTitle, Double>()
        lists.forEach { list ->
            list.forEachIndexed { index, title -> scores.merge(title, 1.0 / (index + 3), Double::plus) }
        }
        val picks = scores.entries.sortedByDescending { it.value }.map { it.key }
            .filter { (it.type to "tmdb:${it.id}") !in seen && (it.type to it.title.lowercase()) !in seen }
        val suggested = atHome(picks.take(MAX_PICKS))
        if (suggested.size >= MIN_PICKS) return Titles(suggested)

        // Nothing watched yet: recent titles with a high rating.
        val since = releases.today().withDayOfMonth(1).minusYears(3).toString()
        val rated = eachType(mode) { type ->
            catalog.discover(TmdbDiscoverQuery(type, firstReleaseFrom = since, minRating = 7.5, minVotes = 300))
        }
        return Titles((suggested + atHome(mixed(rated, 1).first)).distinctBy { it.type to it.id })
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

    private suspend fun atHome(titles: List<TmdbTitle>): List<MetaPreview> {
        val today = releases.today()
        return titles.zip(statuses(titles)).mapNotNull { (title, status) ->
            val available = when (title.type) {
                TmdbMediaType.MOVIE -> status == FilmStatus.AtHome
                TmdbMediaType.TV -> title.date.toDate()?.let { it <= today } == true
            }
            if (available) title.toPreview() else null
        }
    }

    private suspend fun statuses(titles: List<TmdbTitle>): List<FilmStatus?> = coroutineScope {
        titles.map { async { if (it.type == TmdbMediaType.MOVIE) releases.status(it.id, it.date) else null } }.awaitAll()
    }

    private fun TmdbResult.titles(): List<TmdbTitle>? =
        (this as? TmdbResult.Success)?.page?.items?.filterIsInstance<TmdbTitle>()?.filter { it.posterPath != null }

    private fun WatchProgress.mediaType() =
        if (isSeriesLikeType(contentType)) TmdbMediaType.TV else TmdbMediaType.MOVIE

    private fun TmdbTitle.toPreview() = MetaPreview(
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

    companion object {
        const val PAGE_SIZE = 20
        private const val MAX_PAGES = 10
        private const val MAX_SEEDS = 6
        private const val MAX_PICKS = 40
        private const val MIN_PICKS = 10
        private const val HISTORY_TIMEOUT_MS = 2_000L
        private const val HOME_RELEASES = "4|5|6"

        /** News, soaps and talk shows: popular every day, but not something to pick for an evening. */
        private const val DAILY_TV = "10763,10766,10767"
        private const val IMAGES = "https://image.tmdb.org/t/p"
    }
}
