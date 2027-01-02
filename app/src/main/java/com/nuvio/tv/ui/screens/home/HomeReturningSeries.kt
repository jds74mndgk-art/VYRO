package com.nuvio.tv.ui.screens.home

import android.text.format.DateFormat
import androidx.compose.runtime.Immutable
import androidx.lifecycle.viewModelScope
import com.nuvio.tv.R
import com.nuvio.tv.core.calendar.validSiblingIds
import com.nuvio.tv.core.util.parseEpisodeReleaseInstant
import com.nuvio.tv.domain.model.CalendarEpisode
import com.nuvio.tv.domain.model.CalendarSeries
import com.nuvio.tv.domain.model.ContentType
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.domain.model.PosterShape
import com.nuvio.tv.ui.util.formatEpisodeAirDateLabel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch

private const val HERO_BEFORE_MS = 30L * 24 * 60 * 60_000L
private const val HERO_AFTER_MS = 7L * 24 * 60 * 60_000L
private const val RECOMPUTE_MS = 15 * 60_000L
private const val CALENDAR_START_DELAY_MS = 6_000L

/** Below the number at which a row offers "See all", which this row has no page for. */
private const val MAX_UPCOMING = 14

/** What the homepage says about the followed series: one notice for the top and the dated episodes. */
@Immutable
data class ReturningSeries(
    val hero: MetaPreview? = null,
    val upcoming: List<MetaPreview> = emptyList()
)

internal data class SeasonNotice(val series: CalendarSeries, val season: Int, val releasedAt: Long)

internal data class UpcomingEpisode(val series: CalendarSeries, val episode: CalendarEpisode, val releasedAt: Long)

private fun CalendarEpisode.releasedAtMs(): Long? = parseEpisodeReleaseInstant(released)?.toEpochMilli()

/**
 * The series to announce at the top: a new season that starts within 30 days or started in the last
 * 7, of a series watched up to the season before it and not yet started on the new one. The season
 * closest to now wins.
 */
internal fun seasonNotice(
    series: List<CalendarSeries>,
    watched: (String) -> Set<Pair<Int, Int>>,
    nowMs: Long
): SeasonNotice? = series.flatMap { entry ->
    val seen = watched(entry.contentId)
    entry.episodes.mapNotNull { episode ->
        if (episode.season < 2 || episode.episode != 1) return@mapNotNull null
        val releasedAt = episode.releasedAtMs() ?: return@mapNotNull null
        if (releasedAt - nowMs > HERO_BEFORE_MS || nowMs - releasedAt > HERO_AFTER_MS) return@mapNotNull null
        if (seen.none { it.first == episode.season - 1 } || seen.any { it.first >= episode.season }) {
            return@mapNotNull null
        }
        SeasonNotice(entry, episode.season, releasedAt)
    }
}.minByOrNull { kotlin.math.abs(it.releasedAt - nowMs) }

/** The next dated episode of every followed series, soonest first. */
internal fun upcomingEpisodes(series: List<CalendarSeries>, nowMs: Long): List<UpcomingEpisode> =
    series.mapNotNull { entry ->
        entry.episodes
            .mapNotNull { episode ->
                if (episode.season == 0) return@mapNotNull null
                val releasedAt = episode.releasedAtMs() ?: return@mapNotNull null
                if (releasedAt > nowMs) UpcomingEpisode(entry, episode, releasedAt) else null
            }
            .minByOrNull { it.releasedAt }
    }.sortedBy { it.releasedAt }

private fun CalendarSeries.toPreview(releaseNote: String? = null, notice: String? = null) = MetaPreview(
    id = contentId,
    type = ContentType.SERIES,
    rawType = contentType,
    name = name,
    poster = poster ?: background,
    posterShape = PosterShape.POSTER,
    background = background,
    logo = logo,
    description = null,
    releaseInfo = null,
    imdbRating = null,
    genres = emptyList(),
    releaseNote = releaseNote,
    notice = notice
)

private fun localDate(epochMs: Long): LocalDate =
    Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).toLocalDate()

/** "14 March", with the year when it is not this one. */
private fun longDate(date: LocalDate): String {
    val locale = Locale.getDefault()
    val skeleton = if (date.year == LocalDate.now().year) "dMMMM" else "dMMMMy"
    return DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, skeleton), locale).format(date)
}

internal fun HomeViewModel.returningSeriesFlow(): Flow<ReturningSeries> {
    val ticks = flow {
        while (true) {
            emit(Unit)
            delay(RECOMPUTE_MS)
        }
    }
    return combine(
        calendarRepository.series,
        watchProgressRepository.allProgress,
        watchProgressRepository.watchedItems,
        ticks
    ) { series, progress, watchedItems, _ ->
        val watched = HashMap<String, MutableSet<Pair<Int, Int>>>()
        fun add(id: String, season: Int?, episode: Int?) {
            if (season != null && episode != null) watched.getOrPut(id) { HashSet() } += season to episode
        }
        progress.forEach { add(it.contentId, it.season, it.episode) }
        watchedItems.forEach { add(it.contentId, it.season, it.episode) }
        watchProgressRepository.getWatchedShowEpisodes().forEach { (id, episodes) ->
            watched.getOrPut(id) { HashSet() } += episodes
        }
        val siblings = watchProgressRepository.getShowIdSiblings()
        val nowMs = System.currentTimeMillis()

        val hero = seasonNotice(
            series.filter { !it.background.isNullOrBlank() },
            { id -> siblings.validSiblingIds(id).flatMapTo(HashSet()) { watched[it].orEmpty() } },
            nowMs
        )?.let { notice ->
            val text = if (notice.releasedAt > nowMs) {
                appContext.getString(R.string.hero_season_from, notice.season, longDate(localDate(notice.releasedAt)))
            } else {
                appContext.getString(R.string.hero_season_now, notice.season)
            }
            notice.series.toPreview(notice = text)
        }
        val upcoming = upcomingEpisodes(series, nowMs).take(MAX_UPCOMING).map { next ->
            next.series.toPreview(
                releaseNote = appContext.getString(
                    R.string.home_upcoming_note,
                    next.episode.season,
                    next.episode.episode,
                    formatEpisodeAirDateLabel(localDate(next.releasedAt))
                )
            )
        }
        ReturningSeries(hero, upcoming)
    }.flowOn(Dispatchers.Default).distinctUntilChanged()
}

/** The calendar only loads what is asked for, so Home asks once for the series that are due. */
internal fun HomeViewModel.refreshFollowedSeriesOnStart() {
    viewModelScope.launch {
        initialCwResolved.first { it }
        delay(CALENDAR_START_DELAY_MS)
        calendarRepository.refresh()
    }
}
