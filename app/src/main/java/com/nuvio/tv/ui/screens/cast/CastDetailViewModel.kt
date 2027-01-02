package com.nuvio.tv.ui.screens.cast

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nuvio.tv.R
import com.nuvio.tv.core.poster.withCustomPosterUrls
import com.nuvio.tv.domain.repository.DetailResult
import com.nuvio.tv.domain.repository.TitleDetailRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class CastDetailViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: TitleDetailRepository,
    private val watchProgressRepository: com.nuvio.tv.domain.repository.WatchProgressRepository,
    private val watchedSeriesStateHolder: com.nuvio.tv.data.local.WatchedSeriesStateHolder,
    private val layoutPreferenceDataStore: com.nuvio.tv.data.local.LayoutPreferenceDataStore,
    val posterOptions: com.nuvio.tv.ui.components.posteroptions.PosterOptionsController,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    val personId: Int = savedStateHandle.get<String>("personId")?.toIntOrNull() ?: 0
    val personName: String = (savedStateHandle.get<String>("personName") ?: "").let { raw ->
        runCatching { java.net.URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw)
    }

    private val _uiState = MutableStateFlow<CastDetailUiState>(CastDetailUiState.Loading)
    val uiState: StateFlow<CastDetailUiState> = _uiState.asStateFlow()

    init {
        posterOptions.bind(viewModelScope)
        loadPersonDetail()
    }

    fun retry() {
        _uiState.value = CastDetailUiState.Loading
        loadPersonDetail()
    }

    private fun loadPersonDetail() {
        viewModelScope.launch {
            val person = (repository.person(personId) as? DetailResult.Success)?.value
            if (person == null) {
                _uiState.value = CastDetailUiState.Error(
                    context.getString(R.string.cast_error_load_details_for, personName)
                )
                return@launch
            }
            val pattern = layoutPreferenceDataStore.customPosterUrlPattern.first()
            val enabledScreens = layoutPreferenceDataStore.customPosterEnabledScreens.first()
            val effectivePattern = com.nuvio.tv.core.poster.patternForScreen(
                pattern, com.nuvio.tv.core.poster.CustomPosterScreen.DETAILS, enabledScreens
            )
            fun overlay(detail: com.nuvio.tv.domain.model.PersonDetail) = if (effectivePattern.isBlank()) detail else {
                detail.copy(
                    movieCredits = detail.movieCredits.withCustomPosterUrls(effectivePattern),
                    tvCredits = detail.tvCredits.withCustomPosterUrls(effectivePattern)
                )
            }
            _uiState.value = CastDetailUiState.Success(overlay(person))
            // Costs a request per recent film, so the page shows first.
            val films = repository.onlyAtHome(person.movieCredits)
            _uiState.value = CastDetailUiState.Success(overlay(person.copy(movieCredits = films)))
        }
    }
}
