package com.nuvio.tv.data.recommend

import com.nuvio.tv.core.tracking.TrackingListStatus
import com.nuvio.tv.core.tracking.localLibraryStatusKey
import com.nuvio.tv.data.tmdb.TmdbMediaType
import com.nuvio.tv.domain.model.LibraryEntry
import com.nuvio.tv.domain.model.WatchProgress
import com.nuvio.tv.domain.model.WatchedItem
import com.nuvio.tv.domain.model.isSeriesLikeType
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.pow

/** Turns what a profile watched, saved and rated into signals. Knows nothing about genres or people. */
internal object TasteSignals {
    private const val LIKED = 1.5
    private const val WATCHED_AGAIN = 1.5
    private const val FINISHED = 1.0
    private const val SAVED = 0.5
    private const val HALFWAY = 0.4
    private const val STOPPED_EARLY = -0.3
    private const val DROPPED = -0.5

    private const val HALF_LIFE_DAYS = 90.0
    private val DAY_MS = TimeUnit.DAYS.toMillis(1)
    private val EARLY_MS = TimeUnit.MINUTES.toMillis(10)

    /** Less than this is a stream that failed or a wrong click, never an opinion. */
    private val REAL_START_MS = TimeUnit.MINUTES.toMillis(1)

    /** Signals up to [TasteMemory.clearedAtMs] only tell that a title was seen. */
    fun collect(
        progress: List<WatchProgress>,
        watched: List<WatchedItem>,
        library: List<LibraryEntry>,
        memory: TasteMemory,
        nowMs: Long
    ): List<TasteSignal> {
        val rowsByTitle = progress.groupBy { it.contentId to mediaType(it.contentType) }
        val marksByTitle = watched.groupBy { it.contentId to mediaType(it.contentType) }
        val seen = (rowsByTitle.keys + marksByTitle.keys).mapNotNull { title ->
            val (contentId, type) = title
            watchSignal(contentId, type, rowsByTitle[title].orEmpty(), marksByTitle[title].orEmpty(), nowMs)
        }
        val saved = library.map(::librarySignal)
        val ratings = memory.ratings.mapNotNull { (key, rating) ->
            val type = TmdbMediaType.entries.firstOrNull { it.path == key.substringBefore(':') } ?: return@mapNotNull null
            val weight = if (rating.liked) LIKED else -LIKED
            TasteSignal("tmdb:${key.substringAfter(':')}", type, rating.title, weight, seen = false, rating.atMs, rated = true)
        }
        return (seen + saved + ratings).map { signal ->
            val cleared = memory.clearedAtMs > 0 && signal.atMs <= memory.clearedAtMs
            signal.copy(weight = if (cleared) 0.0 else signal.weight * freshness(signal.atMs, nowMs))
        }
    }

    /** The same title can be known by several ids and come from several sources: the strongest opinion counts. */
    fun merge(signals: List<TasteSignal>): TasteSignal =
        signals.maxWith(compareBy<TasteSignal> { it.rated }.thenBy { abs(it.weight) })
            .copy(seen = signals.any { it.seen }, atMs = signals.maxOf { it.atMs })

    private fun watchSignal(
        contentId: String,
        type: TmdbMediaType,
        rows: List<WatchProgress>,
        marks: List<WatchedItem>,
        nowMs: Long
    ): TasteSignal? {
        val started = rows.filter { it.isCompleted() || it.watchedMs() == null || it.watchedMs()!! >= REAL_START_MS }
        if (started.isEmpty() && marks.isEmpty()) return null
        val atMs = maxOf(started.maxOfOrNull { it.lastWatched } ?: 0L, marks.maxOfOrNull { it.watchedAt } ?: 0L)
        val finished = (started.filter { it.isCompleted() }.map { it.season to it.episode } +
            marks.map { it.season to it.episode }).distinct().size
        val wentOn = started.any { it.watchedMs().let { ms -> ms == null || ms >= EARLY_MS } }
        val again = type == TmdbMediaType.MOVIE && wentOn && marks.any { it.watchedAt > 0 && atMs - it.watchedAt > DAY_MS }
        val weight = when {
            again -> WATCHED_AGAIN
            finished > 0 && type == TmdbMediaType.MOVIE -> FINISHED
            // One episode is a try, three are a choice.
            finished > 0 -> FINISHED * minOf(finished + 1, 4) / 4
            wentOn -> HALFWAY
            // Maybe just a pause.
            nowMs - atMs < DAY_MS -> 0.0
            else -> STOPPED_EARLY
        }
        val name = (started.maxByOrNull { it.lastWatched }?.name ?: marks.first().title)
        return TasteSignal(contentId, type, name, weight, seen = true, atMs)
    }

    /** Null when the source only keeps a percentage. */
    private fun WatchProgress.watchedMs(): Long? = when {
        position > 0 -> position
        duration > 0 -> (progressPercentage * duration).toLong()
        progressPercentage > 0f -> null
        else -> 0L
    }

    private fun librarySignal(entry: LibraryEntry): TasteSignal {
        fun has(status: TrackingListStatus) = localLibraryStatusKey(status) in entry.listKeys
        val type = mediaType(entry.type)
        val id = entry.tmdbId?.let { "tmdb:$it" } ?: entry.id
        val (weight, seen) = when {
            has(TrackingListStatus.DROPPED) -> DROPPED to true
            has(TrackingListStatus.COMPLETED) -> FINISHED to true
            has(TrackingListStatus.WATCHING) -> SAVED to true
            else -> SAVED to false
        }
        return TasteSignal(id, type, entry.name, weight, seen, entry.listedAt)
    }

    /** A signal without a date counts as one half-life old. */
    private fun freshness(atMs: Long, nowMs: Long): Double {
        if (atMs <= 0) return 0.5
        val days = (nowMs - atMs).coerceAtLeast(0).toDouble() / DAY_MS
        return 0.5.pow(days / HALF_LIFE_DAYS)
    }

    private fun mediaType(contentType: String) =
        if (isSeriesLikeType(contentType)) TmdbMediaType.TV else TmdbMediaType.MOVIE
}
