package com.nuvio.tv.ui.screens.search

import com.nuvio.tv.ui.components.LocalArtworkChoices
import com.nuvio.tv.domain.model.artworkKey
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Border
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.nuvio.tv.R
import com.nuvio.tv.data.search.SearchHit
import com.nuvio.tv.data.search.SearchKind
import com.nuvio.tv.data.tmdb.FilmStatus
import com.nuvio.tv.ui.theme.NuvioTheme
import com.nuvio.tv.ui.theme.pageBackground
import kotlinx.coroutines.launch

private const val COLUMNS = 5

/** Search over the whole screen: a field for the Android keyboard and a grid that follows the typing. */
@Composable
fun VyroSearchScreen(
    onOpenTitle: (itemId: String, itemType: String) -> Unit,
    onOpenPerson: (personId: Int, name: String) -> Unit,
    viewModel: VyroSearchViewModel = hiltViewModel()
) {
    val results by viewModel.results.collectAsStateWithLifecycle()
    val gridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val firstCard = remember { FocusRequester() }
    val openedCard = remember { FocusRequester() }
    val restore = remember { viewModel.lastOpened }

    LaunchedEffect(Unit) {
        viewModel.retry()
        if (restore != null) {
            // The grid needs a frame or two before the card exists.
            repeat(3) { withFrameNanos { } }
            runCatching { openedCard.requestFocus() }
        }
    }

    Column(Modifier.fillMaxSize().pageBackground().padding(top = 8.dp)) {
        SearchField(
            query = viewModel.query,
            onQueryChange = {
                viewModel.onQueryChange(it)
                scope.launch { gridState.scrollToItem(0) }
            },
            onDone = {
                keyboard?.hide()
                runCatching { firstCard.requestFocus() }
            },
            onMove = { focusManager.moveFocus(it) }
        )
        val caption = when {
            results.problem != null && results.hits.isEmpty() -> stringResource(R.string.vyro_search_unavailable)
            results.query.isEmpty() -> stringResource(R.string.vyro_search_trending)
            results.hits.isNotEmpty() -> stringResource(R.string.vyro_search_result_count, results.hits.size)
            results.isLoading -> ""
            else -> stringResource(R.string.vyro_search_none)
        }
        Text(
            text = caption,
            style = MaterialTheme.typography.bodyMedium,
            color = NuvioTheme.colors.TextSecondary,
            modifier = Modifier.padding(start = 40.dp, top = 12.dp)
        )
        LazyVerticalGrid(
            columns = GridCells.Fixed(COLUMNS),
            state = gridState,
            contentPadding = PaddingValues(start = 40.dp, end = 40.dp, top = 10.dp, bottom = 40.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize().focusGroup()
        ) {
            items(results.hits, key = { "${it.kind}/${it.id}" }) { hit ->
                val key = "${hit.kind}/${hit.id}"
                var modifier: Modifier = Modifier
                if (hit === results.hits.first()) modifier = modifier.focusRequester(firstCard)
                if (key == restore) modifier = modifier.focusRequester(openedCard)
                ResultCard(
                    hit = hit,
                    modifier = modifier,
                    onClick = {
                        viewModel.lastOpened = key
                        val person = hit.tmdbId
                        when (hit.kind) {
                            SearchKind.PERSON -> if (person != null) onOpenPerson(person, hit.title)
                            SearchKind.SERIES -> onOpenTitle(hit.id, "series")
                            SearchKind.MOVIE -> onOpenTitle(hit.id, "movie")
                        }
                    }
                )
            }
        }
    }
}

/** The keyboard only opens on OK, so that moving down past the field stays possible. */
@Composable
private fun SearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    onDone: () -> Unit,
    onMove: (FocusDirection) -> Unit
) {
    val keyboard = LocalSoftwareKeyboardController.current
    var focused by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    val gradient = Brush.horizontalGradient(NuvioTheme.palette.accentGradient)
    val textStyle = MaterialTheme.typography.headlineMedium.copy(color = NuvioTheme.colors.TextPrimary, fontSize = 24.sp)

    LaunchedEffect(editing) {
        if (editing) {
            withFrameNanos { }
            keyboard?.show()
        }
    }

    Column(Modifier.fillMaxWidth().padding(horizontal = 40.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Default.Search,
                contentDescription = null,
                tint = if (focused) NuvioTheme.colors.TextPrimary else NuvioTheme.colors.TextSecondary,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(10.dp))
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                readOnly = !editing,
                singleLine = true,
                textStyle = textStyle,
                cursorBrush = SolidColor(if (editing) NuvioTheme.colors.TextPrimary else Color.Transparent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search, autoCorrectEnabled = false),
                keyboardActions = KeyboardActions(onSearch = {
                    editing = false
                    onDone()
                }),
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 8.dp)
                    .onFocusChanged {
                        focused = it.isFocused
                        if (!it.isFocused) editing = false
                    }
                    .onPreviewKeyEvent {
                        val down = it.type == KeyEventType.KeyDown
                        when (it.key) {
                            Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                                if (it.type == KeyEventType.KeyUp) {
                                    editing = true
                                    keyboard?.show()
                                }
                                true
                            }
                            // The field would keep these to move its cursor.
                            Key.DirectionDown -> {
                                if (down) onMove(FocusDirection.Down)
                                true
                            }
                            Key.DirectionUp -> {
                                if (down) onMove(FocusDirection.Up)
                                true
                            }
                            else -> false
                        }
                    },
                decorationBox = { field ->
                    Box {
                        if (query.isEmpty()) {
                            Text(
                                stringResource(R.string.search_placeholder),
                                style = textStyle,
                                color = NuvioTheme.colors.TextTertiary
                            )
                        }
                        field()
                    }
                }
            )
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(if (focused) 3.dp else 1.dp)
                .background(gradient)
        )
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun ResultCard(hit: SearchHit, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(8.dp)
    val kind = stringResource(
        when (hit.kind) {
            SearchKind.MOVIE -> R.string.vyro_search_movie
            SearchKind.SERIES -> R.string.vyro_search_series
            SearchKind.PERSON -> R.string.vyro_search_person
        }
    )
    val label = when (hit.release) {
        is FilmStatus.InCinema -> stringResource(R.string.vyro_search_in_cinema)
        is FilmStatus.Expected -> stringResource(R.string.vyro_search_expected)
        else -> null
    }
    Card(
        onClick = onClick,
        modifier = modifier.aspectRatio(16f / 9f),
        shape = CardDefaults.shape(shape = shape),
        colors = CardDefaults.colors(
            containerColor = NuvioTheme.colors.BackgroundCard,
            focusedContainerColor = NuvioTheme.colors.BackgroundCard
        ),
        border = CardDefaults.border(
            focusedBorder = Border(border = BorderStroke(2.dp, NuvioTheme.colors.FocusRing), shape = shape)
        ),
        scale = CardDefaults.scale(focusedScale = 1.06f)
    ) {
        Box(Modifier.fillMaxSize()) {
            // A title without a backdrop keeps the plain card with its name: a cut up poster looks worse.
            val isPerson = hit.kind == SearchKind.PERSON
            val type = if (hit.kind == SearchKind.SERIES) "series" else "movie"
            val chosen = LocalArtworkChoices.current[artworkKey(type, hit.id)]?.backdrop
            AsyncImage(
                model = if (isPerson) hit.poster else chosen ?: hit.backdrop,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                // Keep the face of a person and the top of a poster in view.
                alignment = if (isPerson) Alignment.TopCenter else Alignment.Center,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(0.4f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.9f)))
            )
            Column(Modifier.align(Alignment.BottomStart).padding(10.dp)) {
                Text(
                    hit.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    listOfNotNull(kind, hit.date?.take(4)?.takeIf { it.isNotBlank() }).joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.75f)
                )
            }
            if (label != null) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.Black,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(percent = 50))
                        .background(Brush.horizontalGradient(NuvioTheme.palette.accentGradient))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
    }
}
