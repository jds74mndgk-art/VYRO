package com.nuvio.tv.ui.screens.player

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.nuvio.tv.R
import com.nuvio.tv.ui.theme.NuvioTheme
import com.nuvio.tv.ui.util.contentTextDirection
import com.nuvio.tv.ui.util.localizeEpisodeTitle
import java.util.Date
import kotlinx.coroutines.delay

@Composable
fun PauseOverlay(
    visible: Boolean,
    onClose: () -> Unit,
    title: String,
    logo: String?,
    episodeTitle: String?,
    season: Int?,
    episode: Int?,
    description: String?,
    badges: List<String>,
    remainingMinutes: Int?,
    modifier: Modifier = Modifier,
    showClock: Boolean = true
) {
    PlayerOverlayScaffold(
        visible = visible,
        onDismiss = onClose,
        modifier = modifier,
        captureKeys = false,
        dismissOnBackgroundClick = true,
        contentPadding = PaddingValues(
            start = NuvioTheme.spacing.huge,
            end = NuvioTheme.spacing.huge,
            top = 40.dp,
            bottom = 60.dp
        ),
        topEndContent = {
            if (showClock) {
                PauseOverlayClock()
            }
        }
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Bottom
        ) {
            Column(modifier = Modifier.fillMaxWidth(0.55f)) {
                var logoFailed by remember(logo) { mutableStateOf(false) }
                if (!logo.isNullOrBlank() && !logoFailed) {
                    val context = LocalContext.current
                    val logoRequest = remember(context, logo) {
                        ImageRequest.Builder(context)
                            .data(logo)
                            .memoryCacheKey(logo)
                            .crossfade(true)
                            .build()
                    }
                    AsyncImage(
                        model = logoRequest,
                        contentDescription = title,
                        contentScale = ContentScale.Fit,
                        alignment = Alignment.BottomStart,
                        modifier = Modifier.height(96.dp),
                        onError = { logoFailed = true }
                    )
                } else {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontWeight = FontWeight.ExtraBold,
                            textDirection = title.contentTextDirection()
                        ),
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (season != null && episode != null) {
                    val context = LocalContext.current
                    val line = listOfNotNull(
                        stringResource(R.string.vyro_player_episode_line, season, episode),
                        episodeTitle?.takeIf { it.isNotBlank() }?.localizeEpisodeTitle(context)
                    ).joinToString(" · ")
                    Text(
                        text = line,
                        style = MaterialTheme.typography.titleMedium.copy(textDirection = line.contentTextDirection()),
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = NuvioTheme.spacing.md)
                    )
                }

                if (!description.isNullOrBlank()) {
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            textDirection = description.contentTextDirection()
                        ),
                        color = NuvioTheme.colors.TextSecondary,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = NuvioTheme.spacing.md)
                    )
                }

                if (badges.isNotEmpty()) {
                    PlayerQualityBadges(badges, modifier = Modifier.padding(top = NuvioTheme.spacing.lg))
                }

                Text(
                    text = if (remainingMinutes != null) {
                        stringResource(R.string.vyro_player_paused_left, remainingMinutes)
                    } else {
                        stringResource(R.string.vyro_player_paused)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = NuvioTheme.colors.TextTertiary,
                    modifier = Modifier.padding(top = NuvioTheme.spacing.lg)
                )
            }
        }
    }
}

@Composable
private fun PauseOverlayClock(modifier: Modifier = Modifier) {
    var nowMillis by remember { mutableStateOf(System.currentTimeMillis()) }
    val context = LocalContext.current
    val formatter = remember(context) { DateFormat.getTimeFormat(context) }

    LaunchedEffect(Unit) {
        while (true) {
            val current = System.currentTimeMillis()
            nowMillis = current
            val delayMs = (60_000L - (current % 60_000L)).coerceAtLeast(1_000L)
            delay(delayMs)
        }
    }

    Text(
        text = formatter.format(Date(nowMillis)),
        style = MaterialTheme.typography.headlineSmall.copy(
            fontWeight = FontWeight.Normal,
            fontSize = 34.sp
        ),
        color = Color.White.copy(alpha = 0.95f),
        modifier = modifier
    )
}
