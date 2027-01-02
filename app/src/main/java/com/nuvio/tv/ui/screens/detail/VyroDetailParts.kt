package com.nuvio.tv.ui.screens.detail

import com.nuvio.tv.ui.components.withChosenArtwork
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.ui.theme.NuvioTheme
import com.nuvio.tv.ui.theme.accentBrush
import java.util.Locale

/** Remembers which item had focus, so it comes back after the player or a person page. */
class FocusMemory(initial: String, private val onChange: (String) -> Unit) {
    private val requesters = mutableMapOf<String, FocusRequester>()
    var last: String = initial
        set(value) {
            field = value
            onChange(value)
        }

    fun requester(key: String) = requesters.getOrPut(key) { FocusRequester() }

    fun track(key: String): Modifier =
        Modifier.focusRequester(requester(key)).onFocusChanged { if (it.isFocused) last = key }

    /** Falls back to [fallback] when the remembered item is no longer on screen. */
    suspend fun restore(fallback: String) {
        if (!requester(last).requestFocusAfterFrames()) requester(fallback).requestFocusAfterFrames()
    }
}

@Composable
fun rememberFocusMemory(key: String, initial: String): FocusMemory {
    var saved by rememberSaveable(key) { mutableStateOf(initial) }
    return remember(key) { FocusMemory(saved) { saved = it } }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun VyroSurface(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    shape: Shape = RoundedCornerShape(10.dp),
    container: Color = Color.Transparent,
    content: @Composable BoxScope.() -> Unit
) {
    Card(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier,
        shape = CardDefaults.shape(shape),
        colors = CardDefaults.colors(containerColor = container, focusedContainerColor = container),
        border = CardDefaults.border(
            focusedBorder = Border(BorderStroke(2.dp, NuvioTheme.colors.TextPrimary), shape = shape)
        ),
        scale = CardDefaults.scale(focusedScale = 1.03f)
    ) {
        Box(content = content)
    }
}

/** A round or pill shaped action. Without a [label] only the icon shows. */
@Composable
fun VyroPill(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    icon: ImageVector? = null,
    description: String? = label,
    primary: Boolean = false,
    onLongClick: (() -> Unit)? = null
) {
    val content = if (primary) NuvioTheme.colors.OnSecondary else NuvioTheme.colors.TextPrimary
    val shape = RoundedCornerShape(percent = 50)
    VyroSurface(onClick = onClick, onLongClick = onLongClick, modifier = modifier, shape = shape) {
        val fill = if (primary) {
            Modifier.background(NuvioTheme.palette.accentBrush())
        } else {
            Modifier.background(Color.White.copy(alpha = 0.12f))
        }
        Row(
            modifier = fill.height(36.dp).padding(horizontal = if (label == null) 10.dp else 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            icon?.let { Icon(it, contentDescription = description, tint = content, modifier = Modifier.size(18.dp)) }
            label?.let {
                Text(it, color = content, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
fun ProgressLine(fraction: Float, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(3.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.2f))) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(fraction.coerceIn(0f, 1f)).background(NuvioTheme.palette.accentBrush()))
    }
}

/** A still with a title and a line below it, used for episodes, trailers and posters. */
@Composable
fun MediaCard(
    image: String?,
    title: String,
    subtitle: String?,
    width: Dp,
    imageHeight: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    progress: Float? = null,
    onLongClick: (() -> Unit)? = null
) {
    Column(Modifier.width(width)) {
        VyroSurface(
            onClick = onClick,
            onLongClick = onLongClick,
            modifier = modifier.width(width).height(imageHeight),
            container = NuvioTheme.colors.BackgroundElevated
        ) {
            AsyncImage(image, contentDescription = title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            progress?.let { ProgressLine(it, Modifier.align(Alignment.BottomCenter).padding(8.dp)) }
        }
        Text(
            title,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = NuvioTheme.colors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp)
        )
        subtitle?.let {
            Text(it, style = MaterialTheme.typography.labelSmall, color = NuvioTheme.colors.TextSecondary, maxLines = 1)
        }
    }
}

@Composable
fun PosterTile(item: MetaPreview, onClick: () -> Unit, modifier: Modifier = Modifier, onLongClick: (() -> Unit)? = null) {
    MediaCard(
        image = item.withChosenArtwork().poster,
        title = item.name,
        subtitle = listOfNotNull(item.releaseInfo, item.imdbRating?.let { "★ " + formatScore(it) })
            .joinToString(" · ").ifEmpty { null },
        width = 100.dp,
        imageHeight = 148.dp,
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier
    )
}

@Composable
fun PersonChip(name: String, role: String?, photo: String?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    VyroSurface(onClick = onClick, modifier = modifier.width(80.dp)) {
        Column(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier.size(48.dp).clip(CircleShape).background(NuvioTheme.colors.BackgroundElevated),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    name.split(' ').mapNotNull { it.firstOrNull() }.take(2).joinToString(""),
                    color = NuvioTheme.colors.TextSecondary
                )
                AsyncImage(photo, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
            listOfNotNull(name, role).forEachIndexed { index, line ->
                Text(
                    line,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (index == 0) NuvioTheme.colors.TextPrimary else NuvioTheme.colors.TextSecondary,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = if (index == 0) 6.dp else 0.dp, start = 4.dp, end = 4.dp)
                )
            }
        }
    }
}

@Composable
fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = NuvioTheme.colors.TextSecondary,
        modifier = Modifier.padding(top = 10.dp, bottom = 8.dp)
    )
}

fun formatScore(score: Float): String = String.format(Locale.getDefault(), "%.1f", score)
