package com.nuvio.tv.ui.screens.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.nuvio.tv.R
import com.nuvio.tv.domain.model.ArtworkChoice
import com.nuvio.tv.ui.components.NuvioDialog
import com.nuvio.tv.ui.theme.NuvioTheme

/** Picking the poster and backdrop of one title by hand. Each pick is saved at once. */
@Composable
internal fun ArtworkDialog(
    posters: List<String>,
    backdrops: List<String>,
    choice: ArtworkChoice,
    onChoose: (ArtworkChoice) -> Unit,
    onDismiss: () -> Unit
) {
    val first = remember { FocusRequester() }
    NuvioDialog(onDismiss = onDismiss, title = stringResource(R.string.vyro_artwork_title), width = 640.dp) {
        ImageRow(R.string.vyro_artwork_poster, posters, choice.poster, 80.dp, 120.dp, first) {
            onChoose(choice.copy(poster = it))
        }
        ImageRow(
            R.string.vyro_artwork_backdrop, backdrops, choice.backdrop, 160.dp, 90.dp,
            first.takeIf { posters.isEmpty() }
        ) { onChoose(choice.copy(backdrop = it)) }
        VyroPill(onClick = { onChoose(ArtworkChoice()) }, label = stringResource(R.string.vyro_artwork_automatic))
    }
    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
}

@Composable
private fun ImageRow(
    label: Int,
    images: List<String>,
    chosen: String?,
    width: Dp,
    height: Dp,
    first: FocusRequester?,
    onPick: (String) -> Unit
) {
    if (images.isEmpty()) return
    Text(stringResource(label), style = MaterialTheme.typography.labelLarge, color = NuvioTheme.colors.TextSecondary)
    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        itemsIndexed(images) { index, image ->
            VyroSurface(
                onClick = { onPick(image) },
                modifier = Modifier
                    .size(width, height)
                    .then(if (index == 0 && first != null) Modifier.focusRequester(first) else Modifier),
                container = NuvioTheme.colors.BackgroundCard
            ) {
                AsyncImage(image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                if (image == chosen) {
                    Box(Modifier.align(Alignment.TopEnd).padding(4.dp)) {
                        Icon(Icons.Default.Check, contentDescription = null, tint = Color.White)
                    }
                }
            }
        }
    }
}
