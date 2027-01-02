package com.nuvio.tv.ui.screens.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nuvio.tv.core.tmdb.TmdbService
import com.nuvio.tv.data.local.ArtworkChoiceStore
import com.nuvio.tv.domain.model.ArtworkChoice
import com.nuvio.tv.domain.model.ContentType
import com.nuvio.tv.domain.model.Meta
import com.nuvio.tv.domain.model.TitleDetail
import com.nuvio.tv.domain.model.Video
import com.nuvio.tv.domain.model.artworkKey
import com.nuvio.tv.domain.repository.DetailResult
import com.nuvio.tv.domain.repository.StreamRepository
import com.nuvio.tv.domain.repository.TitleDetailRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class VyroDetailExtras(
    val detail: TitleDetail? = null,
    /** TMDB episodes per season number, for titles and stills in the app's language. */
    val seasons: Map<Int, List<Video>> = emptyMap()
)

/** The TMDB side of the detail page. Playback, progress and library stay in [MetaDetailsViewModel]. */
@HiltViewModel
class VyroDetailViewModel @Inject constructor(
    private val repository: TitleDetailRepository,
    private val tmdbService: TmdbService,
    private val artworkChoices: ArtworkChoiceStore,
    private val streamRepository: StreamRepository
) : ViewModel() {

    private val _state = MutableStateFlow(VyroDetailExtras())
    val state: StateFlow<VyroDetailExtras> = _state.asStateFlow()

    private var loadedId: String? = null
    private var prefetchJob: Job? = null
    private val requestedSeasons = mutableSetOf<Int>()

    fun load(meta: Meta, season: Int?) {
        if (loadedId != meta.id) {
            loadedId = meta.id
            requestedSeasons.clear()
            _state.value = VyroDetailExtras()
            viewModelScope.launch {
                val type = when (meta.apiType.lowercase()) {
                    "movie" -> ContentType.MOVIE
                    "series", "tv", "show" -> ContentType.SERIES
                    else -> return@launch
                }
                val tmdbId = tmdbService.ensureTmdbId(meta.id, meta.apiType, fallbackImdbId = meta.imdbId)
                    ?.toIntOrNull() ?: return@launch
                val detail = (repository.title(tmdbId, type) as? DetailResult.Success)?.value ?: return@launch
                // Similar titles wait for the cinema filter, so no card disappears under the focus.
                _state.update { it.copy(detail = detail.copy(similar = emptyList())) }
                season?.let(::loadSeason)
                // Costs a request per recent film, so the page shows first.
                val atHome = repository.onlyAtHome(detail.similar)
                _state.update { it.copy(detail = detail.copy(similar = atHome)) }
            }
        } else {
            season?.let(::loadSeason)
        }
    }

    /**
     * Searches the sources of what Play would start, so Play finds them ready. The stream
     * repository shares and keeps the search, so nothing is done with the results here.
     */
    fun prefetchStreams(type: String, videoId: String, season: Int?, episode: Int?) {
        prefetchJob?.cancel()
        prefetchJob = viewModelScope.launch {
            streamRepository.getStreamsFromAllAddons(type, videoId, season, episode).collect()
        }
    }

    /** Saved under every id the title goes by, so rows, search and Continue Watching all find it. */
    fun chooseArtwork(meta: Meta, choice: ArtworkChoice) {
        val detail = _state.value.detail
        val keys = listOfNotNull(meta.id, meta.imdbId, detail?.imdbId, detail?.let { "tmdb:${it.tmdbId}" })
            .distinct()
            .map { artworkKey(meta.apiType, it) }
        viewModelScope.launch { artworkChoices.set(keys, choice) }
    }

    private fun loadSeason(season: Int) {
        val detail = _state.value.detail ?: return
        if (detail.type != ContentType.SERIES || !requestedSeasons.add(season)) return
        viewModelScope.launch {
            val result = repository.season(detail.tmdbId, season, detail.imdbId)
            if (result is DetailResult.Success) {
                _state.update { it.copy(seasons = it.seasons + (season to result.value)) }
            } else {
                requestedSeasons.remove(season)
            }
        }
    }
}
