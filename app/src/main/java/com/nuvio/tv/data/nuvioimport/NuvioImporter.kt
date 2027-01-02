package com.nuvio.tv.data.nuvioimport

import com.nuvio.tv.core.profile.ProfileManager
import com.nuvio.tv.core.tmdb.TmdbService
import com.nuvio.tv.data.local.LibraryPreferences
import com.nuvio.tv.data.local.WatchProgressPreferences
import com.nuvio.tv.domain.model.ContentType
import com.nuvio.tv.domain.model.PosterShape
import com.nuvio.tv.domain.model.SavedLibraryItem
import com.nuvio.tv.domain.model.TitleDetail
import com.nuvio.tv.domain.model.WatchProgress
import com.nuvio.tv.domain.repository.DetailResult
import com.nuvio.tv.domain.repository.TitleDetailRepository
import com.nuvio.tv.domain.repository.WatchProgressRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit

internal data class NuvioImportResult(
    val added: Int,
    val alreadyThere: Int,
    val progress: Int,
    /** Saved, but TMDB gave no pictures for them. */
    val incomplete: Int
) {
    val isEmpty: Boolean get() = added == 0 && alreadyThere == 0 && progress == 0
}

/**
 * Puts a pasted Nuvio library into the active profile. It only adds: a title that is already saved with a
 * picture stays as it is, and so does watch progress that is at least as new.
 */
@Singleton
class NuvioImporter @Inject constructor(
    private val tmdb: TmdbService,
    private val titleDetails: TitleDetailRepository,
    private val library: LibraryPreferences,
    private val watchProgress: WatchProgressRepository,
    private val storedProgress: WatchProgressPreferences,
    private val profileManager: ProfileManager
) {
    private val mutex = Mutex()

    private data class Key(val id: String, val type: String)

    private data class Resolved(val id: String, val detail: TitleDetail?)

    internal suspend fun import(text: String): NuvioImportResult = mutex.withLock {
        val paste = NuvioPasteParser.parse(text)
        val profileId = profileManager.activeProfileId.value
        val resolved = resolve(
            (paste.titles.map { Key(it.id, it.type) } + paste.progress.map { Key(it.id, it.type) }).distinct()
        )
        val now = System.currentTimeMillis()

        // The same title can be listed once with an IMDb id and once with a TMDB id.
        val titles = paste.titles.distinctBy { resolved.getValue(Key(it.id, it.type)).id to it.type }
        var added = 0
        var alreadyThere = 0
        var incomplete = 0
        // Last one first, so the list keeps the order it had in Nuvio.
        titles.withIndex().reversed().forEach { (index, title) ->
            val match = resolved.getValue(Key(title.id, title.type))
            val existing = library.getItem(match.id, title.type, profileId)
            if (existing?.poster != null) {
                alreadyThere++
                return@forEach
            }
            if (match.detail == null) incomplete++
            if (existing == null) added++ else alreadyThere++
            library.addItem(savedItem(title, match, existing?.addedAt ?: (now - index)), profileId)
        }

        val stored = storedProgress.getAllRawEntries(profileId).values
            .associateBy({ Triple(it.contentId, it.season, it.episode) }, { it.lastWatched })
        val progress = paste.progress
            .map { progressEntry(it, resolved.getValue(Key(it.id, it.type)), paste, now) }
            .sortedByDescending { it.lastWatched }
            .distinctBy { Triple(it.contentId, it.season, it.episode) }
            .filter { it.lastWatched > (stored[Triple(it.contentId, it.season, it.episode)] ?: 0L) }
        watchProgress.saveProgressBatch(progress, profileId = profileId)

        NuvioImportResult(added, alreadyThere, progress.size, incomplete)
    }

    private suspend fun resolve(keys: List<Key>): Map<Key, Resolved> = coroutineScope {
        val requests = Semaphore(PARALLEL_LOOKUPS)
        keys.map { key -> async { requests.withPermit { key to resolve(key) } } }.awaitAll().toMap()
    }

    private suspend fun resolve(key: Key): Resolved {
        val tmdbId = if (key.id.startsWith(TMDB_PREFIX)) {
            key.id.removePrefix(TMDB_PREFIX).toIntOrNull()
        } else {
            tmdb.imdbToTmdb(key.id, key.type)
        }
        val detail = tmdbId?.let {
            val type = if (key.type == "series") ContentType.SERIES else ContentType.MOVIE
            (titleDetails.title(it, type) as? DetailResult.Success)?.value
        }
        // Streaming addons and watch progress know titles by their IMDb id.
        val id = if (key.id.startsWith("tt")) key.id else detail?.imdbId?.takeIf { it.startsWith("tt") } ?: key.id
        return Resolved(id, detail)
    }

    private fun savedItem(title: NuvioTitle, match: Resolved, addedAt: Long) = SavedLibraryItem(
        id = match.id,
        type = title.type,
        name = match.detail?.title ?: title.name,
        poster = match.detail?.poster,
        posterShape = PosterShape.POSTER,
        background = match.detail?.backdrop,
        description = match.detail?.description,
        releaseInfo = match.detail?.releaseInfo ?: title.year,
        imdbRating = match.detail?.rating,
        genres = match.detail?.genres.orEmpty(),
        addonBaseUrl = null,
        logo = match.detail?.logo,
        addedAt = addedAt
    )

    private fun progressEntry(entry: NuvioProgress, match: Resolved, paste: NuvioPaste, now: Long) = WatchProgress(
        contentId = match.id,
        contentType = entry.type,
        name = match.detail?.title ?: paste.titles.firstOrNull { it.id == entry.id }?.name ?: entry.id,
        poster = match.detail?.poster,
        backdrop = match.detail?.backdrop,
        logo = match.detail?.logo,
        videoId = if (entry.season != null) "${match.id}:${entry.season}:${entry.episode}" else match.id,
        season = entry.season,
        episode = entry.episode,
        episodeTitle = null,
        position = entry.positionMs,
        duration = entry.durationMs,
        lastWatched = entry.lastWatched ?: now
    )

    private companion object {
        const val TMDB_PREFIX = "tmdb:"
        const val PARALLEL_LOOKUPS = 6
    }
}
