package com.nuvio.tv.data.home

import android.content.Context
import com.nuvio.tv.R
import com.nuvio.tv.core.tmdb.TmdbService
import com.nuvio.tv.core.util.isUnreleased
import com.nuvio.tv.data.tmdb.FilmReleaseRepository
import com.nuvio.tv.data.tmdb.FilmStatus
import com.nuvio.tv.domain.model.ContentType
import com.nuvio.tv.domain.model.MetaPreview
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/** Gives a short note for each film that is not available at home yet, by item id. */
fun interface ReleaseNotes {
    suspend fun notesFor(items: List<MetaPreview>): Map<String, String>
}

class TmdbReleaseNotes @Inject constructor(
    @ApplicationContext private val context: Context,
    private val releases: FilmReleaseRepository,
    private val tmdbService: TmdbService
) : ReleaseNotes {
    override suspend fun notesFor(items: List<MetaPreview>): Map<String, String> = coroutineScope {
        val today = releases.today()
        items.filter { it.type == ContentType.MOVIE && it.isRecent(today) && !it.isUnreleased(today) }
            .take(MAX_LOOKUPS)
            .map { item ->
                async {
                    val filmId = tmdbService.ensureTmdbId(item.id, "movie")?.toIntOrNull() ?: return@async null
                    val note = releases.status(filmId, item.released)?.let { context.releaseNote(it, today) }
                    note?.let { item.id to it }
                }
            }
            .awaitAll()
            .filterNotNull()
            .toMap()
    }

    private fun MetaPreview.isRecent(today: LocalDate): Boolean {
        val year = YEAR.find(released ?: releaseInfo ?: return false)?.value?.toInt() ?: return false
        return year >= today.year - 1
    }

    private companion object {
        const val MAX_LOOKUPS = 20
        val YEAR = Regex("""\b(19|20)\d{2}\b""")
    }
}

/** Null when there is nothing to tell: the film is at home, or no date is known. */
internal fun Context.releaseNote(status: FilmStatus, today: LocalDate): String? = when (status) {
    FilmStatus.AtHome -> null
    is FilmStatus.InCinema -> status.homeDate?.let { fromDate(it, today) } ?: getString(R.string.release_in_cinemas)
    is FilmStatus.Expected -> status.homeDate?.let { fromDate(it, today) }
}

private fun Context.fromDate(date: LocalDate, today: LocalDate): String {
    val pattern = if (date.year == today.year) "d MMMM" else "d MMMM yyyy"
    val locale = resources.configuration.locales[0]
    return getString(R.string.release_at_home_from, date.format(DateTimeFormatter.ofPattern(pattern, locale)))
}
