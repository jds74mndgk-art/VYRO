package com.nuvio.tv.ui.screens.search

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nuvio.tv.data.search.SearchEngine
import com.nuvio.tv.data.search.SearchResults
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class VyroSearchViewModel @Inject constructor(engine: SearchEngine) : ViewModel() {

    /** Read by the text field directly, so that fast typing never lags behind. */
    var query by mutableStateOf("")
        private set

    /** The card that had focus last, to return to it after a detail page. */
    var lastOpened: String? = null

    private val typed = MutableStateFlow("")
    private val attempt = MutableStateFlow(0)

    val results: StateFlow<SearchResults> = combine(typed, attempt) { text, _ -> text }
        .flatMapLatest { engine.search(it) }
        .stateIn(viewModelScope, SharingStarted.Lazily, SearchResults("", emptyList(), isLoading = true))

    fun onQueryChange(text: String) {
        query = text
        typed.value = text
        lastOpened = null
    }

    fun retry() {
        if (results.value.problem != null) attempt.update { it + 1 }
    }
}
