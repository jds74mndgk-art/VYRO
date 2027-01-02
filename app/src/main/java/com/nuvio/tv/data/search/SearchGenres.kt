package com.nuvio.tv.data.search

/** TMDB genre ids for a typed genre word, in Dutch or English. Null where TMDB has no such genre. */
internal data class SearchGenre(val movie: Int?, val series: Int?)

internal object SearchGenres {
    private val words: Map<String, SearchGenre> = buildMap {
        fun add(movie: Int?, series: Int?, vararg names: String) =
            names.forEach { put(it, SearchGenre(movie, series)) }

        add(28, 10759, "actie", "action")
        add(12, 10759, "avontuur", "adventure")
        add(16, 16, "animatie", "animation")
        add(35, 35, "komedie", "comedy")
        add(80, 80, "misdaad", "crime")
        add(99, 99, "documentaire", "documentaires", "documentary")
        add(18, 18, "drama")
        add(10751, 10751, "familie", "family")
        add(14, 10765, "fantasy")
        add(36, null, "geschiedenis", "history")
        add(27, null, "horror")
        add(10402, null, "muziek", "music")
        add(9648, 9648, "mysterie", "mystery")
        add(10749, null, "romantiek", "romantisch", "romance")
        add(878, 10765, "sciencefiction", "science fiction", "sci fi", "scifi")
        add(53, null, "thriller", "thrillers")
        add(10752, 10768, "oorlog", "war")
        add(37, 37, "western", "westerns")
    }

    fun find(query: String): SearchGenre? = words[SearchText.normalize(query)]
}
