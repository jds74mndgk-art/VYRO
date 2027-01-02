package com.nuvio.tv.data.search

import com.nuvio.tv.data.tmdb.FilmReleaseRepository
import com.nuvio.tv.data.tmdb.FilmStatus
import com.nuvio.tv.data.tmdb.TmdbCatalogRepository
import com.nuvio.tv.data.tmdb.TmdbDiscoverQuery
import com.nuvio.tv.data.tmdb.TmdbMediaType
import com.nuvio.tv.data.tmdb.TmdbResult
import com.nuvio.tv.data.tmdb.TmdbTrendingWindow
import com.nuvio.tv.data.tmdb.toDate
import com.nuvio.tv.domain.model.isSeriesLikeType
import com.nuvio.tv.domain.repository.LibraryRepository
import com.nuvio.tv.domain.repository.WatchProgressRepository
import dagger.Lazy
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.CoroutineContext
import kotlin.math.ln
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Searches films, series and people at once and ranks them together, without any AI service.
 *
 * Collect [search] with `flatMapLatest` or `collectLatest`, so that a new letter stops the search
 * for the previous text.
 */
@Singleton
class SearchEngine internal constructor(
    private val catalog: TmdbCatalogRepository,
    private val releases: FilmReleaseRepository,
    /** Titles the user watched or saved. */
    private val ownTitles: suspend () -> List<SearchHit>,
    /** Where matching and ranking run, away from the screen. */
    private val context: CoroutineContext
) {
    @Inject
    constructor(
        catalog: TmdbCatalogRepository,
        releases: FilmReleaseRepository,
        watchProgress: Lazy<WatchProgressRepository>,
        library: Lazy<LibraryRepository>
    ) : this(catalog, releases, { readOwnTitles(watchProgress.get(), library.get()) }, Dispatchers.Default)

    /** Everything seen in TMDB answers, so that known titles appear at once and typos can be matched. */
    private val index = LinkedHashMap<String, SearchHit>()

    @Volatile
    private var isWarm = false

    /**
     * Emits what is already on the device, then the answer from TMDB, then the same answer with the
     * release status of the films. A blank [query] gives a grid of films and series that are trending now.
     */
    fun search(query: String, filter: SearchFilter = SearchFilter.ALL): Flow<SearchResults> = flow {
        val typed = query.trim()
        if (SearchText.normalize(typed).isEmpty()) {
            discover(filter)
            return@flow
        }
        val own = ownTitles()
        val local = rank(typed, filter, own, emptyList(), emptyList())
        val askTmdb = SearchText.normalize(typed).length >= MIN_REMOTE_LENGTH
        emit(SearchResults(typed, local, isLoading = askTmdb))
        if (!askTmdb) return@flow

        delay(DEBOUNCE_MS)
        val (direct, genre) = coroutineScope {
            val direct = async { catalog.search(typed) }
            val genre = async { genreTitles(typed) }
            direct.await() to genre.await()
        }
        val found = direct.hits()
        val relaxed = if (direct is TmdbResult.Success && genre.isEmpty() && found.isWeakFor(typed)) {
            relaxedHits(typed)
        } else {
            emptyList()
        }
        remember(found + genre + relaxed)
        val ranked = rank(typed, filter, own, found, genre)
        val problem = direct.problem()
        emit(SearchResults(typed, ranked, isLoading = ranked.any { it.kind == SearchKind.MOVIE }, problem = problem))
        if (ranked.any { it.kind == SearchKind.MOVIE }) {
            emit(SearchResults(typed, withRelease(ranked), problem = problem))
        }
    }.flowOn(context)

    /** Loads the popular titles into the index. Safe to call again; the answers are cached. */
    suspend fun warmUp() {
        if (isWarm) return
        val results = coroutineScope {
            TmdbMediaType.entries.flatMap { type ->
                (1..WARM_PAGES).flatMap { page ->
                    listOf(async { catalog.popular(type, page) }, async { catalog.topRated(type, page) })
                }
            }.awaitAll()
        }
        remember(results.flatMap { it.hits() })
        isWarm = results.all { it is TmdbResult.Success }
    }

    /** What the screen shows before anything is typed. Like the homepage, it leaves out films still in cinemas. */
    private suspend fun FlowCollector<SearchResults>.discover(filter: SearchFilter) {
        emit(SearchResults("", emptyList(), isLoading = true))
        val results = coroutineScope {
            (1..DISCOVER_PAGES).map { async { catalog.trendingAll(TmdbTrendingWindow.WEEK, it) } }.awaitAll()
        }
        val hits = results.flatMap { it.hits() }
            .distinctBy { it.key() }
            .filter { it.kind != SearchKind.PERSON && it.kind in filter.kinds }
        remember(hits)
        val problem = results.first().problem().takeIf { hits.isEmpty() }
        emit(SearchResults("", atHome(hits), problem = problem))
        warmUp()
    }

    private suspend fun atHome(hits: List<SearchHit>): List<SearchHit> {
        val today = releases.today()
        return coroutineScope {
            hits.map { hit ->
                async {
                    val available = if (hit.kind == SearchKind.MOVIE) {
                        hit.tmdbId?.let { releases.status(it, hit.date) } == FilmStatus.AtHome
                    } else {
                        hit.date.toDate()?.let { it <= today } == true
                    }
                    hit.takeIf { available }
                }
            }.awaitAll().filterNotNull()
        }
    }

    private fun rank(
        query: String,
        filter: SearchFilter,
        own: List<SearchHit>,
        found: List<SearchHit>,
        genre: List<SearchHit>
    ): List<SearchHit> {
        val known = synchronized(index) { index.values.toList() }
        val foundAt = found.withIndex().associate { (position, hit) -> hit.key() to position }
        val genreKeys = genre.mapTo(HashSet()) { it.key() }
        val ownNames = own.mapTo(HashSet()) { it.kind to SearchText.normalize(it.title) }

        // TMDB answers come first, so they win over an older or poorer copy of the same title.
        val unique = LinkedHashMap<Pair<SearchKind, String>, SearchHit>()
        (found + genre + known).forEach { unique.putIfAbsent(it.key(), it) }
        val tmdbNames = unique.values.mapTo(HashSet()) { it.kind to SearchText.normalize(it.title) }
        own.filter { (it.kind to SearchText.normalize(it.title)) !in tmdbNames }
            .forEach { unique.putIfAbsent(it.key(), it) }

        return unique.values.asSequence()
            .filter { it.kind in filter.kinds }
            .mapNotNull { hit ->
                var text = textScore(query, hit)
                // TMDB also matches names it does not send back, such as a title in another language.
                foundAt[hit.key()]?.let { text = maxOf(text, OTHER_NAME - it * OTHER_NAME_STEP) }
                if (hit.key() in genreKeys) text = maxOf(text, IN_GENRE)
                if (text <= 0.0) return@mapNotNull null
                val isOwn = (hit.kind to SearchText.normalize(hit.title)) in ownNames
                val relevance = TEXT_WEIGHT * text +
                    POPULARITY_WEIGHT * popularity(hit) +
                    RATING_WEIGHT * rating(hit) +
                    TASTE_WEIGHT * (if (isOwn) 1.0 else 0.0)
                val exact = SearchText.isExact(query, hit.title) ||
                    hit.originalTitle?.let { SearchText.isExact(query, it) } == true
                Triple(hit, exact, relevance)
            }
            .sortedWith(compareByDescending<Triple<SearchHit, Boolean, Double>> { it.second }.thenByDescending { it.third })
            .map { it.first }
            .take(MAX_HITS)
            .toList()
    }

    private fun textScore(query: String, hit: SearchHit) = maxOf(
        SearchText.score(query, hit.title),
        hit.originalTitle?.let { SearchText.score(query, it) } ?: 0.0
    )

    private fun popularity(hit: SearchHit) = (ln(1 + hit.popularity) / ln(1 + TOP_POPULARITY)).coerceIn(0.0, 1.0)

    /** A high rating from only a few votes counts for less. */
    private fun rating(hit: SearchHit) =
        (hit.rating ?: 0.0) / 10 * (hit.votes.toDouble() / TRUSTED_VOTES).coerceAtMost(1.0)

    private fun List<SearchHit>.isWeakFor(query: String) =
        SearchText.normalize(query).length >= MIN_RELAXED_LENGTH &&
            none { textScore(query, it) >= SearchText.CONTAINS }

    /** TMDB finds nothing for a typo, so ask again with less of the text. Only close matches are kept. */
    private suspend fun relaxedHits(query: String): List<SearchHit> {
        val words = SearchText.normalize(query).split(' ')
        val longest = words.maxBy { it.length }
        val variants = (words.filter { words.size > 1 && it.length >= MIN_RELAXED_LENGTH } +
            listOf(longest.length - 3, longest.length / 2, 3).map { longest.take(maxOf(it, 3)) })
            .distinct()
            .filter { it != SearchText.normalize(query) }
            .take(MAX_VARIANTS)
        val results = coroutineScope { variants.map { async { catalog.search(it) } }.awaitAll() }
        return results.flatMap { it.hits() }.filter { textScore(query, it) > 0.0 }
    }

    private suspend fun genreTitles(query: String): List<SearchHit> {
        val genre = SearchGenres.find(query) ?: return emptyList()
        val queries = listOfNotNull(
            genre.movie?.let { TmdbDiscoverQuery(TmdbMediaType.MOVIE, withGenres = "$it", minVotes = GENRE_VOTES) },
            genre.series?.let { TmdbDiscoverQuery(TmdbMediaType.TV, withGenres = "$it", minVotes = GENRE_VOTES) }
        )
        val results = coroutineScope { queries.map { async { catalog.discover(it) } }.awaitAll() }
        return results.flatMap { it.hits() }
    }

    private suspend fun withRelease(hits: List<SearchHit>): List<SearchHit> = coroutineScope {
        hits.map { hit ->
            async {
                val id = hit.tmdbId
                if (hit.kind != SearchKind.MOVIE || id == null) return@async hit
                val status = releases.status(id, hit.date)
                hit.copy(release = status?.takeIf { it != FilmStatus.AtHome })
            }
        }.awaitAll()
    }

    private fun remember(hits: List<SearchHit>) = synchronized(index) {
        hits.forEach { hit ->
            val key = "${hit.kind}/${hit.id}"
            index.remove(key)
            index[key] = hit
        }
        val oldest = index.keys.iterator()
        while (index.size > MAX_INDEX) {
            oldest.next()
            oldest.remove()
        }
    }

    private fun SearchHit.key() = kind to id

    private fun TmdbResult.hits(): List<SearchHit> =
        (this as? TmdbResult.Success)?.page?.items?.mapNotNull { it.toHit() }.orEmpty()

    private fun TmdbResult.problem(): SearchProblem? = when (this) {
        is TmdbResult.Success -> null
        TmdbResult.MissingKey -> SearchProblem.MISSING_KEY
        TmdbResult.InvalidKey -> SearchProblem.INVALID_KEY
        TmdbResult.Unavailable -> SearchProblem.UNAVAILABLE
    }

    private companion object {
        const val DEBOUNCE_MS = 250L
        const val MIN_REMOTE_LENGTH = 2
        const val MIN_RELAXED_LENGTH = 4
        const val MAX_VARIANTS = 3
        const val MAX_HITS = 40
        const val MAX_INDEX = 3_000
        const val WARM_PAGES = 5
        const val GENRE_VOTES = 100
        const val DISCOVER_PAGES = 2

        const val TEXT_WEIGHT = 0.6
        const val POPULARITY_WEIGHT = 0.2
        const val RATING_WEIGHT = 0.1
        const val TASTE_WEIGHT = 0.1
        const val TOP_POPULARITY = 500.0
        const val TRUSTED_VOTES = 200.0
        const val OTHER_NAME = 0.4
        const val OTHER_NAME_STEP = 0.005
        const val IN_GENRE = 0.4
    }
}

private const val OWN_TIMEOUT_MS = 1_000L

private suspend fun readOwnTitles(
    watchProgress: WatchProgressRepository,
    library: LibraryRepository
): List<SearchHit> {
    val watched = withTimeoutOrNull(OWN_TIMEOUT_MS) { watchProgress.allProgress.first() }.orEmpty().map {
        SearchHit(
            id = it.contentId,
            kind = kindOf(it.contentType),
            title = it.name,
            poster = it.poster,
            backdrop = it.backdrop
        )
    }
    val saved = withTimeoutOrNull(OWN_TIMEOUT_MS) { library.libraryItems.first() }.orEmpty().map {
        SearchHit(
            id = it.id,
            kind = kindOf(it.type),
            title = it.name,
            poster = it.poster,
            backdrop = it.background,
            overview = it.description,
            date = it.releaseInfo,
            rating = it.imdbRating?.toDouble()
        )
    }
    return (saved + watched).filter { it.title.isNotBlank() }.distinctBy { it.kind to it.id }
}

private fun kindOf(type: String) = if (isSeriesLikeType(type)) SearchKind.SERIES else SearchKind.MOVIE
