package com.nuvio.tv.data.recommend

import com.nuvio.tv.core.profile.ProfileManager
import com.nuvio.tv.core.tmdb.TmdbService
import com.nuvio.tv.data.home.DAILY_TV
import com.nuvio.tv.data.home.toPreview
import com.nuvio.tv.data.home.trendingInNetherlands
import com.nuvio.tv.data.tmdb.FilmReleaseRepository
import com.nuvio.tv.data.tmdb.TmdbCatalogRepository
import com.nuvio.tv.data.tmdb.TmdbDiscoverQuery
import com.nuvio.tv.data.tmdb.TmdbMediaType
import com.nuvio.tv.data.tmdb.TmdbResult
import com.nuvio.tv.data.tmdb.TmdbTitle
import com.nuvio.tv.data.tmdb.TmdbTrendingWindow
import com.nuvio.tv.data.tmdb.onlyAtHome
import com.nuvio.tv.domain.model.ContentType
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.domain.model.PersonDetail
import com.nuvio.tv.domain.repository.DetailResult
import com.nuvio.tv.domain.repository.LibraryRepository
import com.nuvio.tv.domain.repository.TitleDetailRepository
import com.nuvio.tv.domain.repository.WatchProgressRepository
import dagger.Lazy
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull

/** [title] is the watched title that [items] come from. */
data class BecauseYouWatched(val profileId: Int, val title: String, val items: List<MetaPreview>)

/**
 * Suggests titles for one profile from its own history, what is popular, and what TMDB says people with the same
 * titles watch. All sums run on the device; TMDB only sees which titles are looked up. Nothing is kept in memory here,
 * so profiles cannot leak into each other.
 */
@Singleton
class Recommender internal constructor(
    private val watchProgress: Lazy<WatchProgressRepository>,
    private val library: Lazy<LibraryRepository>,
    private val catalog: TmdbCatalogRepository,
    private val details: TitleDetailRepository,
    private val releases: FilmReleaseRepository,
    private val tmdbService: TmdbService,
    private val store: TasteStore,
    private val profileManager: ProfileManager,
    private val nowMs: () -> Long
) {
    @Inject
    constructor(
        watchProgress: Lazy<WatchProgressRepository>,
        library: Lazy<LibraryRepository>,
        catalog: TmdbCatalogRepository,
        details: TitleDetailRepository,
        releases: FilmReleaseRepository,
        tmdbService: TmdbService,
        store: TasteStore,
        profileManager: ProfileManager
    ) : this(
        watchProgress, library, catalog, details, releases, tmdbService, store, profileManager, System::currentTimeMillis
    )

    private class KnownTitle(val key: TitleKey, val signal: TasteSignal)

    private class History(val titles: List<KnownTitle>, /** Seen titles that TMDB could not place. */ val unknown: Set<Pair<TmdbMediaType, String>>)

    private val requests = Semaphore(MAX_REQUESTS)

    suspend fun recommend(
        media: Set<TmdbMediaType> = TmdbMediaType.entries.toSet(),
        limit: Int = 40
    ): Recommendations {
        val profileId = profileManager.activeProfileId.value
        val memory = store.observe(profileId).first()
        val history = history(profileId, memory)
        val taste = if (memory.enabled) taste(history) else TasteProfile()
        return coroutineScope {
            val people = taste.people.take(MAX_PEOPLE).map { async { person(it.personId) } }
            val liked = if (memory.enabled) history.liked().filter { it.key.type in media }.take(MAX_SIMILAR) else emptyList()
            val similar = liked.map { async { it to titles(catalog.recommendations(it.key.type, it.key.id)) } }
            val today = releases.today()
            val netherlands = media.map { type -> async { catalog.discover(trendingInNetherlands(type, today)) } }
            val worldwide = media.map { type -> async { catalog.trending(type, TmdbTrendingWindow.WEEK) } }
            val good = media.flatMap { goodTitles(it, taste, today) }.map { async { catalog.discover(it) } }

            val persons = people.awaitAll().filterNotNull()
            val similarLists = similar.awaitAll()
            val netherlandsResults = netherlands.awaitAll()
            val dutch = netherlandsResults.flatMapInTurn()
            val world = worldwide.awaitAll().flatMapInTurn()
            val candidates = (similarLists.flatMap { it.second } + dutch + world + good.awaitAll().flatMap(::titles))
                .map { Candidate(it.key(), it.toPreview(), it.genreIds) } + persons.flatMap { it.candidates() }

            val seen = history.titles.filter { it.signal.seen || it.signal.rated }.mapTo(HashSet()) { it.key }
            val fresh = candidates.filter {
                it.key.type in media && it.key !in seen && it.genreIds.none(DAILY_GENRES::contains) &&
                    (it.key.type to it.title.name.lowercase()) !in history.unknown
            }
            val scored = RecommendationEngine.score(
                RankingInput(
                    candidates = fresh,
                    profile = taste,
                    similar = similarLists.map { (seed, list) ->
                        SimilarTitles(seed.signal.title, seed.signal.weight, list.map { it.key() })
                    },
                    credits = persons.associate { person -> person.tmdbId to person.candidates().mapTo(HashSet()) { it.key } },
                    popularInNetherlands = dutch.map { it.key() },
                    popularWorldwide = world.map { it.key() },
                    shown = if (memory.enabled) memory.shown else emptyMap(),
                    today = today.toEpochDay()
                )
            )
            val shortlist = RecommendationEngine.shortlist(scored, limit)
            val atHome = releases.onlyAtHome(shortlist.map { it.candidate.title }).mapTo(HashSet()) { it.type to it.id }
            val items = RecommendationEngine.arrange(
                shortlist.filter { (it.candidate.title.type to it.candidate.title.id) in atHome }, limit
            ).map { Recommendation(it.candidate.key, it.candidate.title, it.score, it.reason) }
            Recommendations(
                profileId,
                items,
                failure = if (candidates.isEmpty()) netherlandsResults.firstOrNull { it !is TmdbResult.Success } else null
            )
        }
    }

    /**
     * What TMDB suggests next to the title this profile liked most recently and that gives enough to show.
     * Null when there is no such title, or when recommendations are switched off.
     */
    suspend fun becauseYouWatched(media: Set<TmdbMediaType>): BecauseYouWatched? {
        val profileId = profileManager.activeProfileId.value
        val memory = store.observe(profileId).first()
        if (!memory.enabled) return null
        val history = history(profileId, memory)
        val seeds = history.liked().filter { it.signal.seen && it.key.type in media }
            .sortedByDescending { it.signal.atMs }.take(MAX_ROW_SEEDS)
        for (seed in seeds) {
            val similar = history.fresh(titles(catalog.recommendations(seed.key.type, seed.key.id)))
            val atHome = releases.onlyAtHome(similar.take(ROW_LIMIT).map { it.toPreview() })
            if (atHome.size >= MIN_ROW) return BecauseYouWatched(profileId, seed.signal.title, atHome)
        }
        return null
    }

    /** Titles with a high rating that few people voted on, in the favourite genres first. */
    suspend fun hiddenGems(media: Set<TmdbMediaType>): List<MetaPreview> {
        val profileId = profileManager.activeProfileId.value
        val memory = store.observe(profileId).first()
        val history = history(profileId, memory)
        val taste = if (memory.enabled) taste(history) else TasteProfile()
        val found = coroutineScope {
            media.flatMap { type ->
                val genres = taste.genres.filter { it.score > 0 }
                    .mapNotNull { RecommendationEngine.genreFor(type, it.id) }.distinct().take(MAX_GENRES)
                val query = TmdbDiscoverQuery(
                    type,
                    minRating = 7.2,
                    minVotes = 200,
                    withoutGenres = DAILY_TV.takeIf { type == TmdbMediaType.TV },
                    withGenres = genres.joinToString("|").ifEmpty { null }
                )
                // The first page is full of famous titles, so look further down.
                GEM_PAGES.map { page -> async { catalog.discover(query, page) } }
            }.awaitAll()
        }.flatMapInTurn()
        val gems = history.fresh(found).filter { (it.voteCount ?: 0) <= MAX_GEM_VOTES }.distinctBy { it.key() }
        return releases.onlyAtHome(gems.take(ROW_LIMIT).map { it.toPreview() })
    }

    /** Leaves out what the profile has seen or rated, and the daily programmes. */
    private fun History.fresh(found: List<TmdbTitle>): List<TmdbTitle> {
        val done = titles.filter { it.signal.seen || it.signal.rated }.mapTo(HashSet()) { it.key }
        return found.filter {
            it.key() !in done && it.genreIds.none(DAILY_GENRES::contains) &&
                (it.type to it.title.lowercase()) !in unknown
        }
    }

    /** What the engine thinks the active profile likes, to show to the user. Empty when switched off. */
    suspend fun taste(): TasteProfile {
        val profileId = profileManager.activeProfileId.value
        val memory = store.observe(profileId).first()
        return if (memory.enabled) taste(history(profileId, memory)) else TasteProfile()
    }

    suspend fun isEnabled(profileId: Int): Boolean = store.observe(profileId).first().enabled

    /** Off means: suggestions no longer use this profile's history, and nothing new is remembered. */
    suspend fun setEnabled(profileId: Int, enabled: Boolean) = store.update(profileId) { it.copy(enabled = enabled) }

    /** [liked] null takes the rating back. */
    suspend fun rate(profileId: Int, key: TitleKey, title: String, liked: Boolean?) = store.update(profileId) { memory ->
        val others = memory.ratings - key.toString()
        memory.copy(ratings = if (liked == null) others else others + (key.toString() to TitleRating(liked, title, nowMs())))
    }

    /** Call with the titles that were really on screen. */
    suspend fun onShown(profileId: Int, keys: Collection<TitleKey>) = store.update(profileId) { memory ->
        if (!memory.enabled) return@update memory
        val today = releases.today().toEpochDay()
        val recent = memory.shown.filterValues { today - it.lastDay <= RecommendationEngine.SHOWN_DAYS }
        memory.copy(
            shown = recent + keys.associate { key ->
                val before = recent[key.toString()]
                key.toString() to when {
                    before == null -> ShownTitle(1, today)
                    before.lastDay == today -> before
                    else -> before.copy(days = before.days + 1, lastDay = today)
                }
            }
        )
    }

    suspend fun onOpened(profileId: Int, key: TitleKey) = store.update(profileId) { memory ->
        val shown = memory.shown[key.toString()] ?: return@update memory
        memory.copy(shown = memory.shown + (key.toString() to shown.copy(opened = true)))
    }

    /**
     * Forgets the taste of one profile. Its watch history and library stay, and watched titles still are not suggested,
     * but only what happens from now on shapes the new taste.
     */
    suspend fun clear(profileId: Int) = store.update(profileId) { TasteMemory(enabled = it.enabled, clearedAtMs = nowMs()) }

    private suspend fun history(profileId: Int, memory: TasteMemory): History {
        val signals = signals(profileId, memory).sortedByDescending { it.atMs }
        val ids = coroutineScope {
            signals.mapIndexed { index, signal ->
                async {
                    val known = signal.contentId.removePrefix("tmdb:").toIntOrNull()
                    known ?: if (index < MAX_LOOKUPS) requests.withPermit {
                        tmdbService.ensureTmdbId(signal.contentId, signal.type.path)?.toIntOrNull()
                    } else null
                }
            }.awaitAll()
        }
        val (placed, unknown) = signals.zip(ids).partition { it.second != null }
        return History(
            titles = placed.groupBy({ TitleKey(it.first.type, it.second!!) }, { it.first })
                .map { (key, same) -> KnownTitle(key, TasteSignals.merge(same)) },
            unknown = unknown.filter { it.first.seen }.mapTo(HashSet()) { it.first.type to it.first.title.lowercase() }
        )
    }

    /**
     * The history flows follow the active profile. Reading stops and gives nothing when that is no longer [profileId],
     * or when its own source is not loaded yet, so the history of another profile never counts.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun signals(profileId: Int, memory: TasteMemory): List<TasteSignal> =
        withTimeoutOrNull(HISTORY_TIMEOUT_MS) {
            profileManager.activeProfileId.mapLatest { active ->
                if (active != profileId) return@mapLatest emptyList()
                val repository = watchProgress.get()
                repository.observeRemoteProgressLoaded(profileId).first { it }
                TasteSignals.collect(
                    progress = repository.allProgress.first(),
                    watched = repository.watchedItems.first(),
                    library = library.get().libraryItems.first(),
                    memory = memory,
                    nowMs = nowMs()
                )
            }.first()
        }.orEmpty()

    private fun History.liked() = titles.filter { it.signal.weight > 0 }.sortedByDescending { it.signal.weight }

    private suspend fun taste(history: History): TasteProfile = coroutineScope {
        val disliked = history.titles.filter { it.signal.weight < 0 }.sortedBy { it.signal.weight }
        val seeds = (history.liked().take(MAX_LIKED) + disliked.take(MAX_DISLIKED)).map { title ->
            async { requests.withPermit { seed(title) } }
        }
        RecommendationEngine.profile(seeds.awaitAll().filterNotNull())
    }

    private suspend fun seed(title: KnownTitle): TasteSeed? {
        val type = if (title.key.type == TmdbMediaType.TV) ContentType.SERIES else ContentType.MOVIE
        val detail = (details.title(title.key.id, type) as? DetailResult.Success)?.value ?: return null
        val people = detail.directors.map { it to 1.0 } + detail.cast.take(MAX_CAST).map { it to 0.6 }
        return TasteSeed(
            weight = title.signal.weight,
            genres = detail.genreIds.zip(detail.genres),
            people = people.mapNotNull { (person, share) -> person.tmdbId?.let { TastePerson(it, person.name, share) } }
                .distinctBy { it.id },
            year = detail.released?.take(4)?.toIntOrNull()
        )
    }

    private suspend fun person(id: Int): PersonDetail? = (details.person(id) as? DetailResult.Success)?.value

    private fun PersonDetail.candidates(): List<Candidate> =
        (movieCredits.take(MAX_CREDITS) + tvCredits.take(MAX_CREDITS)).mapNotNull { credit ->
            credit.key()?.let { Candidate(it, credit, creditGenres[credit.type to credit.id].orEmpty()) }
        }

    /** Well rated titles: recent ones for everybody, and some of the favourite genres. */
    private fun goodTitles(type: TmdbMediaType, taste: TasteProfile, today: LocalDate): List<TmdbDiscoverQuery> {
        val since = today.withDayOfMonth(1).minusYears(3).toString()
        val recent = TmdbDiscoverQuery(type, firstReleaseFrom = since, minRating = 7.5, minVotes = 300)
        val genres = taste.genres.filter { it.score > 0 }.mapNotNull { RecommendationEngine.genreFor(type, it.id) }
        return listOf(recent) + genres.distinct().take(MAX_GENRES).map {
            TmdbDiscoverQuery(type, minRating = 7.0, minVotes = 300, withGenres = "$it")
        }
    }

    private fun titles(result: TmdbResult): List<TmdbTitle> =
        (result as? TmdbResult.Success)?.page?.items.orEmpty().filterIsInstance<TmdbTitle>().filter { it.posterPath != null }

    /** One title from each list in turn, so films and series stay equally popular. */
    private fun List<TmdbResult>.flatMapInTurn(): List<TmdbTitle> {
        val lists = map(::titles)
        return (0 until (lists.maxOfOrNull { it.size } ?: 0)).flatMap { index -> lists.mapNotNull { it.getOrNull(index) } }
    }

    private fun TmdbTitle.key() = TitleKey(type, id)

    private fun MetaPreview.key(): TitleKey? = id.removePrefix("tmdb:").toIntOrNull()?.let {
        TitleKey(if (type == ContentType.SERIES) TmdbMediaType.TV else TmdbMediaType.MOVIE, it)
    }

    private companion object {
        const val HISTORY_TIMEOUT_MS = 3_000L
        const val MAX_REQUESTS = 6
        const val MAX_LOOKUPS = 150
        const val MAX_LIKED = 20
        const val MAX_DISLIKED = 5
        const val MAX_SIMILAR = 8
        const val MAX_PEOPLE = 6
        const val MAX_CAST = 4
        const val MAX_CREDITS = 15
        const val MAX_GENRES = 2
        const val MAX_ROW_SEEDS = 3
        const val ROW_LIMIT = 30
        const val MIN_ROW = 6
        const val MAX_GEM_VOTES = 3_000
        val GEM_PAGES = 2..3
        val DAILY_GENRES = DAILY_TV.split(',').map(String::toInt).toSet()
    }
}
