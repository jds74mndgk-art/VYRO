package com.nuvio.tv.domain.repository

import com.nuvio.tv.domain.model.ContentType
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.domain.model.PersonDetail
import com.nuvio.tv.domain.model.TitleDetail
import com.nuvio.tv.domain.model.Video

sealed interface DetailResult<out T> {
    /** [isStale] means the source could not be reached and an older answer is shown. */
    data class Success<T>(val value: T, val isStale: Boolean = false) : DetailResult<T>
    data object MissingKey : DetailResult<Nothing>
    data object InvalidKey : DetailResult<Nothing>
    data object NotFound : DetailResult<Nothing>
    data object Unavailable : DetailResult<Nothing>
}

/**
 * Data for the detail and person pages, loaded step by step: [title] fills the first screen in one request,
 * [season] follows when episodes are shown.
 */
interface TitleDetailRepository {
    suspend fun title(tmdbId: Int, type: ContentType): DetailResult<TitleDetail>

    /** With [imdbId] the episodes get the ids that streaming addons know. */
    suspend fun season(tmdbId: Int, season: Int, imdbId: String?): DetailResult<List<Video>>

    /** Credits are ordered by number of votes, so the best known come first. */
    suspend fun person(personId: Int): DetailResult<PersonDetail>

    /**
     * Leaves out films that only run in cinemas or are still to come, for rows such as similar titles.
     * Costs a request per recent film, so call it after the page is on screen.
     */
    suspend fun onlyAtHome(titles: List<MetaPreview>): List<MetaPreview>
}
