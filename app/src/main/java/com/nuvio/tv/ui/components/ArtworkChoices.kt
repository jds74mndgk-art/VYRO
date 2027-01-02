package com.nuvio.tv.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import com.nuvio.tv.domain.model.ArtworkChoice
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.domain.model.withArtwork

/** The images picked by hand. A choice wins over what the app would show. */
val LocalArtworkChoices = compositionLocalOf { emptyMap<String, ArtworkChoice>() }

@Composable
fun MetaPreview.withChosenArtwork(): MetaPreview {
    val choices = LocalArtworkChoices.current
    return remember(this, choices) { withArtwork(choices) }
}
