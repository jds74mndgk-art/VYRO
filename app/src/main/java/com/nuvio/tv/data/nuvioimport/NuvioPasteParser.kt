package com.nuvio.tv.data.nuvioimport

import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

internal data class NuvioTitle(val id: String, val type: String, val name: String, val year: String?)

internal data class NuvioProgress(
    val id: String,
    val type: String,
    val season: Int?,
    val episode: Int?,
    val positionMs: Long,
    val durationMs: Long,
    /** Null when the date could not be read. */
    val lastWatched: Long?
)

internal data class NuvioPaste(val titles: List<NuvioTitle>, val progress: List<NuvioProgress>)

/** Reads the text copied from the library page of a Nuvio account: saved titles, then watch progress. */
internal object NuvioPasteParser {
    private val ID = Regex("""tt\d+|tmdb:\d+""")
    private val PROGRESS_HEADER = Regex("""(Movie|Series)\s*·.*""")
    private val EPISODE = Regex("""S(\d+)E(\d+)""")
    private val TIMES = Regex("""([\d:]+)\s*/\s*([\d:]+).*""")
    private const val LAST_WATCHED = "Last watched:"

    fun parse(text: String, zone: TimeZone = TimeZone.getDefault()): NuvioPaste {
        val lines = text.lineSequence().map(String::trim).filter(String::isNotEmpty).toList()
        return NuvioPaste(titles(lines), progress(lines, zone))
    }

    /** Title, MOVIE or SERIES, years, id. */
    private fun titles(lines: List<String>): List<NuvioTitle> = lines.indices.mapNotNull { i ->
        val type = when (lines[i]) {
            "MOVIE" -> "movie"
            "SERIES" -> "series"
            else -> return@mapNotNull null
        }
        val name = lines.getOrNull(i - 1) ?: return@mapNotNull null
        val idAt = (i + 1..i + 2).firstOrNull { lines.getOrNull(it)?.matches(ID) == true }
            ?: return@mapNotNull null
        NuvioTitle(lines[idAt], type, name, lines[i + 1].takeIf { idAt == i + 2 })
    }

    /** Id, "Series · S01E02 · …", buttons, "0:01 / 1:01:29 (0%)", percentage, date. */
    private fun progress(lines: List<String>, zone: TimeZone): List<NuvioProgress> = lines.indices.mapNotNull { i ->
        val header = PROGRESS_HEADER.matchEntire(lines[i]) ?: return@mapNotNull null
        val id = lines.getOrNull(i - 1)?.takeIf { it.matches(ID) } ?: return@mapNotNull null
        val isSeries = header.groupValues[1] == "Series"
        val episode = EPISODE.find(lines[i])
        if (isSeries && episode == null) return@mapNotNull null
        val block = lines.drop(i + 1).takeWhile { !it.matches(PROGRESS_HEADER) }.take(BLOCK_LINES)
        val times = block.firstNotNullOfOrNull { TIMES.matchEntire(it) } ?: return@mapNotNull null
        val duration = millis(times.groupValues[2])?.takeIf { it > 0 } ?: return@mapNotNull null
        NuvioProgress(
            id = id,
            type = if (isSeries) "series" else "movie",
            season = episode?.takeIf { isSeries }?.groupValues?.get(1)?.toIntOrNull(),
            episode = episode?.takeIf { isSeries }?.groupValues?.get(2)?.toIntOrNull(),
            positionMs = millis(times.groupValues[1]) ?: return@mapNotNull null,
            durationMs = duration,
            lastWatched = block.firstOrNull { it.startsWith(LAST_WATCHED) }
                ?.let { date(it.removePrefix(LAST_WATCHED).trim(), zone) }
        )
    }

    private fun millis(time: String): Long? {
        val parts = time.split(':').map { it.toLongOrNull() ?: return null }
        return parts.fold(0L) { total, part -> total * 60 + part } * 1000
    }

    private fun date(value: String, zone: TimeZone): Long? {
        val format = SimpleDateFormat("d-M-yyyy, HH:mm:ss", Locale.ROOT)
        format.timeZone = zone
        format.isLenient = false
        return format.parse(value, ParsePosition(0))?.time
    }

    private const val BLOCK_LINES = 7
}
