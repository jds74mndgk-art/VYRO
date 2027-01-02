package com.nuvio.tv.ui.screens.library

import android.view.KeyEvent as AndroidKeyEvent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.focusable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.nuvio.tv.ui.theme.pageBackground
import com.nuvio.tv.domain.model.LibrarySourceMode
import com.nuvio.tv.domain.model.PosterShape
import com.nuvio.tv.ui.components.EmptyScreenState
import com.nuvio.tv.ui.components.GridContentCard
import com.nuvio.tv.ui.screens.home.HeroBackdropState
import kotlinx.coroutines.delay
import com.nuvio.tv.ui.components.PosterCardDefaults
import com.nuvio.tv.ui.components.LoadingIndicator
import com.nuvio.tv.ui.theme.NuvioTheme
import com.nuvio.tv.ui.util.localizedContentType
import com.nuvio.tv.ui.util.restoreGridFocus
import androidx.compose.ui.res.stringResource
import com.nuvio.tv.R

private const val KEY_REPEAT_THROTTLE_MS = 80L

// A requester can be attached before its card is ready to accept focus.
internal suspend fun requestLibraryFocus(
    attempts: Int = 2,
    retryDelayMs: Long = 16,
    request: () -> Boolean
): Boolean {
    repeat(attempts) { attempt ->
        if (attempt > 0) delay(retryDelayMs)
        try {
            if (request()) return true
        } catch (_: IllegalStateException) {
            // Lazy grid hasn't attached the requester yet.
        }
    }
    return false
}

@Composable
private fun localizedTypeLabel(key: String): String = when (key.lowercase()) {
    LibraryTypeTab.ALL_KEY -> stringResource(R.string.library_type_all)
    else -> localizedContentType(key)
}

@OptIn(ExperimentalTvMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
fun LibraryScreen(
    viewModel: LibraryViewModel = hiltViewModel(),
    showBuiltInHeader: Boolean = true,
    onNavigateToDetail: (String, String, String?) -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val watchedMovieIds by viewModel.watchedMovieIds.collectAsState()
    val watchedSeriesIds by viewModel.watchedSeriesIds.collectAsState()
    val primaryFocusRequester = remember { FocusRequester() }
    val gridState = rememberLazyGridState()
    var pendingPrimaryFocus by remember { mutableStateOf(true) }
    // Only read this in effects and focus callbacks, never on every grid recomposition.
    var lastFocusedPosterKey by rememberSaveable { mutableStateOf<String?>(null) }
    val visibleItemKeys = remember(uiState.visibleItems) {
        uiState.visibleItems.map { "${it.type}:${it.id}" }
    }
    val visibleItemIndexByKey = remember(visibleItemKeys) {
        visibleItemKeys.withIndex().associate { (index, key) -> key to index }
    }
    val posterFocusRequesters = remember(visibleItemKeys) {
        mutableMapOf<String, FocusRequester>()
    }
    val layoutDirection = LocalLayoutDirection.current
    val firstVisiblePosterKey = visibleItemKeys.firstOrNull()
    val firstVisibleCardKey = visibleItemKeys.let { keys ->
        if (layoutDirection == LayoutDirection.Rtl) {
            keys.lastOrNull()  // Last in logical order = rightmost in RTL
        } else {
            keys.firstOrNull() // First in logical order = leftmost in LTR
        }
    }
    val posterCardStyle = remember(uiState.posterCardWidthDp, uiState.posterCardCornerRadiusDp) {
        PosterCardDefaults.Style.copy(
            width = uiState.posterCardWidthDp.dp,
            height = (uiState.posterCardWidthDp * 3 / 2).dp,
            cornerRadius = uiState.posterCardCornerRadiusDp.dp
        )
    }

    LaunchedEffect(uiState.isLoading) {
        if (uiState.isLoading) {
            pendingPrimaryFocus = true
        }
    }

    LaunchedEffect(uiState.isLoading, uiState.sourceMode, uiState.listTabs.size) {
        if (!uiState.isLoading && pendingPrimaryFocus) {
            val restoreKey = lastFocusedPosterKey
            val restoreIndex = restoreKey?.let { visibleItemIndexByKey[it] }
            val restoreRequester = if (restoreIndex != null && restoreKey != null) {
                posterFocusRequesters.getOrPut(restoreKey) { FocusRequester() }
            } else {
                null
            }

            var focused = false
            if (restoreIndex != null && restoreRequester != null) {
                if (gridState.firstVisibleItemIndex == 0 && gridState.firstVisibleItemScrollOffset == 0) {
                    runCatching { gridState.scrollToItem(restoreIndex) }
                }
                focused = requestLibraryFocus { restoreRequester.requestFocus() }
            }
            if (!focused) {
                requestLibraryFocus { primaryFocusRequester.requestFocus() }
            }
            pendingPrimaryFocus = false
        }
    }

    LaunchedEffect(uiState.sortSelectionVersion, firstVisiblePosterKey) {
        if (uiState.sortSelectionVersion <= 0L) return@LaunchedEffect
        val targetKey = firstVisiblePosterKey ?: return@LaunchedEffect
        runCatching { gridState.scrollToItem(0) }
        val targetRequester = posterFocusRequesters.getOrPut(targetKey) { FocusRequester() }
        requestLibraryFocus(attempts = 6, retryDelayMs = 24) { targetRequester.requestFocus() }
    }

    if (uiState.isLoading) {
        val loadingFocusRequester = remember { FocusRequester() }
        val loadingLabel = stringResource(R.string.library_syncing_library)
        LaunchedEffect(uiState.isLoading) {
            loadingFocusRequester.requestFocus()
        }

        Box(
            modifier = Modifier
                .fillMaxSize(),
            contentAlignment = androidx.compose.ui.Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .focusRequester(loadingFocusRequester)
                    .semantics { contentDescription = loadingLabel }
                    .focusable()
            )
            Column(
                horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                LoadingIndicator()
                Text(
                    text = stringResource(R.string.library_syncing_library),
                    style = MaterialTheme.typography.bodyMedium,
                    color = NuvioTheme.colors.TextSecondary
                )
            }
        }
        return
    }

    val lastKeyRepeatTime = remember { longArrayOf(0L) }

    val globalLandscape = com.nuvio.tv.ui.components.LocalLandscapePosterMode.current

    LazyVerticalGrid(
        columns = GridCells.Adaptive(
            minSize = if (globalLandscape) posterCardStyle.height else posterCardStyle.width
        ),
        state = gridState,
        modifier = Modifier
            .fillMaxSize()
            .pageBackground()
            .restoreGridFocus {
                val key = lastFocusedPosterKey?.takeIf { it in visibleItemIndexByKey } ?: firstVisibleCardKey
                key?.let { posterFocusRequesters[it] }
            }
            .onPreviewKeyEvent { event ->
                val native = event.nativeKeyEvent
                if (native.action == AndroidKeyEvent.ACTION_DOWN && native.repeatCount > 0) {
                    val now = System.currentTimeMillis()
                    if (now - lastKeyRepeatTime[0] < KEY_REPEAT_THROTTLE_MS) {
                        return@onPreviewKeyEvent true
                    }
                    lastKeyRepeatTime[0] = now
                }
                false
            },
        contentPadding = PaddingValues(start = NuvioTheme.spacing.xxxl, end = NuvioTheme.spacing.xxxl, top = NuvioTheme.spacing.xl, bottom = NuvioTheme.spacing.xxl),
        horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.md),
        verticalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.lg)
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            LibraryHeader(
                showTitle = showBuiltInHeader,
                typeTabs = uiState.availableTypeTabs,
                selectedTypeKey = uiState.selectedTypeTab?.key ?: LibraryTypeTab.ALL_KEY,
                sortOptions = uiState.availableSortOptions,
                selectedSort = uiState.selectedSortOption,
                primaryFocusRequester = primaryFocusRequester,
                onSelectType = viewModel::onSelectTypeTab,
                onSelectSort = viewModel::onSelectSortOption
            )
        }

        if (uiState.visibleItems.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                val title = when {
                    uiState.sourceMode == LibrarySourceMode.TRAKT && !uiState.isSourceAvailable -> stringResource(R.string.library_empty_trakt_not_auth_title)
                    uiState.sourceMode == LibrarySourceMode.SIMKL && !uiState.isSourceAvailable -> stringResource(R.string.library_empty_simkl_not_auth_title)
                    else -> stringResource(R.string.library_empty_title)
                }
                val subtitle = when {
                    uiState.sourceMode == LibrarySourceMode.TRAKT && !uiState.isSourceAvailable -> stringResource(R.string.library_empty_trakt_not_auth_subtitle)
                    uiState.sourceMode == LibrarySourceMode.SIMKL && !uiState.isSourceAvailable -> stringResource(R.string.library_empty_simkl_not_auth_subtitle)
                    uiState.sourceMode == LibrarySourceMode.TRAKT || uiState.sourceMode == LibrarySourceMode.MDBLIST -> stringResource(R.string.library_empty_trakt_hint)
                    uiState.sourceMode == LibrarySourceMode.SIMKL -> stringResource(R.string.library_empty_simkl_hint)
                    else -> stringResource(R.string.library_empty_local_hint)
                }
                EmptyScreenState(
                    title = title,
                    subtitle = subtitle,
                    icon = Icons.Default.BookmarkBorder,
                    modifier = Modifier.padding(vertical = NuvioTheme.spacing.xl),
                    height = Dp.Unspecified
                )
            }
        }

        items(uiState.visibleItems, key = { "${it.type}:${it.id}" }) { item ->
            val focusKey = "${item.type}:${item.id}"
            val isSeries = item.type.equals("series", ignoreCase = true) || item.type.equals("tv", ignoreCase = true)
            val previewForLongPress = remember(item) {
                item.toMetaPreview().copy(posterShape = PosterShape.POSTER)
            }
            var hasFocus by remember { mutableStateOf(false) }
            Column(modifier = Modifier.onFocusChanged { hasFocus = it.hasFocus }) {
                GridContentCard(
                    item = previewForLongPress,
                    posterCardStyle = posterCardStyle,
                    isWatched = if (isSeries) item.id in watchedSeriesIds else item.id in watchedMovieIds,
                    isInLibrary = false,
                    focusRequester = posterFocusRequesters.getOrPut(focusKey) { FocusRequester() },
                    showLabel = false,
                    onFocused = {
                        lastFocusedPosterKey = focusKey
                        viewModel.prefetchMetaOnFocus(item.id, item.type)
                    },
                    onClick = {
                        lastFocusedPosterKey = focusKey
                        val backdrop = viewModel.getCachedBackdrop(item.id, item.type)
                        HeroBackdropState.update(backdrop)
                        onNavigateToDetail(item.id, item.type, item.addonBaseUrl)
                    },
                    onLongPress = {
                        lastFocusedPosterKey = focusKey
                        viewModel.posterOptions.show(previewForLongPress, item.addonBaseUrl)
                    }
                )
                // Always takes up its line, so the grid does not jump when focus moves.
                val year = item.releaseInfo?.take(4)?.takeIf { it.length == 4 && it.all(Char::isDigit) }
                Text(
                    text = listOfNotNull(localizedTypeLabel(item.type), year).joinToString(" · "),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (hasFocus) NuvioTheme.colors.TextSecondary else Color.Transparent,
                    maxLines = 1,
                    modifier = Modifier.padding(top = NuvioTheme.spacing.sm, start = NuvioTheme.spacing.xxs)
                )
            }
        }

        item(span = { GridItemSpan(maxLineSpan) }) { Spacer(modifier = Modifier.height(NuvioTheme.spacing.sm)) }
    }

    val posterOptionsState by viewModel.posterOptions.state.collectAsState()
    com.nuvio.tv.ui.components.posteroptions.PosterOptionsHost(
        state = posterOptionsState,
        controller = viewModel.posterOptions,
        onNavigateToDetail = { id, type, addonBaseUrl ->
            onNavigateToDetail(id, type, addonBaseUrl.takeIf { it.isNotBlank() })
        }
    )
}

// The order in which the sort button steps through its choices.
private val SortCycle = listOf(
    LibrarySortOption.ADDED_DESC,
    LibrarySortOption.RELEASED_DESC,
    LibrarySortOption.TITLE_ASC
)

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun LibraryHeader(
    showTitle: Boolean,
    typeTabs: List<LibraryTypeTab>,
    selectedTypeKey: String,
    sortOptions: List<LibrarySortOption>,
    selectedSort: LibrarySortOption,
    primaryFocusRequester: FocusRequester,
    onSelectType: (LibraryTypeTab) -> Unit,
    onSelectSort: (LibrarySortOption) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.sm),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
    ) {
        if (showTitle) {
            Text(
                text = stringResource(R.string.library_title),
                style = MaterialTheme.typography.headlineMedium,
                color = NuvioTheme.colors.TextPrimary,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(end = NuvioTheme.spacing.lg)
            )
        }
        val hasSelectedTab = typeTabs.any { it.key == selectedTypeKey }
        typeTabs.forEachIndexed { index, tab ->
            val selected = tab.key == selectedTypeKey
            LibraryChip(
                text = when (tab.key) {
                    "movie" -> stringResource(R.string.home_mode_movies)
                    "series" -> stringResource(R.string.home_mode_series)
                    else -> localizedTypeLabel(tab.key)
                },
                selected = selected,
                onClick = { onSelectType(tab) },
                modifier = if (selected || (!hasSelectedTab && index == 0)) {
                    Modifier.focusRequester(primaryFocusRequester)
                } else {
                    Modifier
                }
            )
        }
        Spacer(modifier = Modifier.weight(1f))
        val cycle = SortCycle.filter { it in sortOptions }
        if (cycle.isNotEmpty()) {
            val label = when (selectedSort) {
                LibrarySortOption.ADDED_DESC -> R.string.library_sort_button_added
                LibrarySortOption.RELEASED_DESC -> R.string.library_sort_button_released
                LibrarySortOption.TITLE_ASC -> R.string.library_sort_button_title
                else -> selectedSort.labelResId
            }
            LibraryChip(
                text = "⇅ " + stringResource(label),
                selected = false,
                onClick = { onSelectSort(cycle[(cycle.indexOf(selectedSort) + 1) % cycle.size]) }
            )
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun LibraryChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Button(
        onClick = onClick,
        modifier = modifier.semantics { this.selected = selected },
        colors = ButtonDefaults.colors(
            containerColor = if (selected) NuvioTheme.colors.TextPrimary.copy(alpha = 0.12f) else Color.Transparent,
            contentColor = if (selected) NuvioTheme.colors.TextPrimary else NuvioTheme.colors.TextSecondary,
            focusedContainerColor = NuvioTheme.colors.TextPrimary,
            focusedContentColor = NuvioTheme.colors.Background
        )
    ) {
        Text(text)
    }
}
