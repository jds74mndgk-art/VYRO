@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.nuvio.tv.ui.screens.settings

import com.nuvio.tv.ui.theme.NuvioTheme

import android.view.KeyEvent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.TextStyle
import com.nuvio.tv.R
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.nuvio.tv.core.build.AppFeaturePolicy
import com.nuvio.tv.data.local.PlayerPreference
import com.nuvio.tv.data.local.PlayerSettings
import com.nuvio.tv.data.local.NextEpisodeThresholdMode
import com.nuvio.tv.data.local.StreamAutoPlayMode
import com.nuvio.tv.data.local.StreamAutoPlaySource
import com.nuvio.tv.ui.components.NuvioDialog
import kotlin.math.roundToInt
import java.util.Locale

@Composable
internal fun PlaybackUpNextSection(
    settings: PlayerSettings,
    onUpdate: PlaybackSettingsUpdate,
    onOpenDialog: (PlaybackDialog) -> Unit
) {
    SettingsToggleRow(
        title = stringResource(R.string.autoplay_preload_next_episode),
        subtitle = stringResource(R.string.autoplay_preload_next_episode_sub),
        checked = settings.preloadNextEpisodeSources,
        onToggle = { onUpdate { setPreloadNextEpisodeSources(!settings.preloadNextEpisodeSources) } }
    )

    SettingsToggleRow(
        title = stringResource(R.string.autoplay_next_episode),
        subtitle = stringResource(R.string.autoplay_next_episode_sub),
        checked = settings.streamAutoPlayNextEpisodeEnabled,
        onToggle = { onUpdate { setStreamAutoPlayNextEpisodeEnabled(!settings.streamAutoPlayNextEpisodeEnabled) } }
    )

    if (settings.streamAutoPlayNextEpisodeEnabled && settings.streamAutoPlayMode == StreamAutoPlayMode.MANUAL) {
        SettingsToggleRow(
            title = stringResource(R.string.autoplay_next_episode_fallback),
            subtitle = stringResource(R.string.autoplay_next_episode_fallback_sub),
            checked = settings.streamAutoPlayNextEpisodeFallbackEnabled,
            onToggle = {
                onUpdate { setStreamAutoPlayNextEpisodeFallbackEnabled(!settings.streamAutoPlayNextEpisodeFallbackEnabled) }
            }
        )
    }

    SettingsActionRow(
        title = stringResource(R.string.autoplay_threshold_mode),
        subtitle = null,
        value = when (settings.nextEpisodeThresholdMode) {
            NextEpisodeThresholdMode.PERCENTAGE -> stringResource(R.string.autoplay_threshold_pct)
            NextEpisodeThresholdMode.MINUTES_BEFORE_END -> stringResource(R.string.autoplay_threshold_min)
        },
        onClick = { onOpenDialog(PlaybackDialog.NEXT_EPISODE_THRESHOLD_MODE) }
    )

    when (settings.nextEpisodeThresholdMode) {
        NextEpisodeThresholdMode.PERCENTAGE -> SliderSettingsItem(
            title = stringResource(R.string.autoplay_threshold_pct_title),
            subtitle = stringResource(R.string.autoplay_threshold_pct_sub),
            value = (settings.nextEpisodeThresholdPercent * 2f).roundToInt(),
            valueText = "${formatHalfStepValue(settings.nextEpisodeThresholdPercent)}%",
            minValue = 194,
            maxValue = 200,
            step = 1,
            onValueChange = { value -> onUpdate { setNextEpisodeThresholdPercent(value / 2f) } }
        )
        NextEpisodeThresholdMode.MINUTES_BEFORE_END -> SliderSettingsItem(
            title = stringResource(R.string.autoplay_threshold_min_title),
            subtitle = stringResource(R.string.autoplay_threshold_pct_sub),
            value = (settings.nextEpisodeThresholdMinutesBeforeEnd * 2f).roundToInt(),
            valueText = "${formatHalfStepValue(settings.nextEpisodeThresholdMinutesBeforeEnd)} min",
            minValue = 0,
            maxValue = 7,
            step = 1,
            onValueChange = { value -> onUpdate { setNextEpisodeThresholdMinutesBeforeEnd(value / 2f) } }
        )
    }

    if (settings.streamAutoPlayNextEpisodeEnabled) {
        SettingsToggleRow(
            title = stringResource(R.string.still_watching_setting_title),
            subtitle = stringResource(R.string.still_watching_setting_sub),
            checked = settings.stillWatchingEnabled,
            onToggle = { onUpdate { setStillWatchingEnabled(!settings.stillWatchingEnabled) } }
        )

        if (settings.stillWatchingEnabled) {
            SliderSettingsItem(
                title = stringResource(R.string.still_watching_threshold_title),
                subtitle = stringResource(R.string.still_watching_threshold_sub),
                value = settings.stillWatchingEpisodeThreshold,
                valueText = "${settings.stillWatchingEpisodeThreshold}",
                minValue = 2,
                maxValue = 6,
                step = 1,
                onValueChange = { threshold -> onUpdate { setStillWatchingEpisodeThreshold(threshold) } }
            )
        }
    }

    SettingsToggleRow(
        title = stringResource(R.string.autoplay_prefer_binge_group),
        subtitle = stringResource(R.string.autoplay_prefer_binge_group_sub),
        checked = settings.streamAutoPlayPreferBingeGroupForNextEpisode,
        onToggle = {
            onUpdate {
                setStreamAutoPlayPreferBingeGroupForNextEpisode(!settings.streamAutoPlayPreferBingeGroupForNextEpisode)
            }
        }
    )

    if (settings.streamAutoPlayPreferBingeGroupForNextEpisode) {
        SettingsToggleRow(
            title = stringResource(R.string.autoplay_reuse_binge_group),
            subtitle = stringResource(R.string.autoplay_reuse_binge_group_sub),
            checked = settings.streamAutoPlayReuseBingeGroup,
            onToggle = { onUpdate { setStreamAutoPlayReuseBingeGroup(!settings.streamAutoPlayReuseBingeGroup) } }
        )
    }

    SettingsToggleRow(
        title = stringResource(R.string.autoplay_post_play_recommendations),
        subtitle = stringResource(R.string.autoplay_post_play_recommendations_sub),
        checked = settings.postPlayRecommendationsEnabled,
        onToggle = { onUpdate { setPostPlayRecommendationsEnabled(!settings.postPlayRecommendationsEnabled) } }
    )

    if (settings.postPlayRecommendationsEnabled) {
        SliderSettingsItem(
            title = stringResource(R.string.autoplay_post_play_movie_threshold),
            subtitle = stringResource(R.string.autoplay_post_play_movie_threshold_sub),
            value = settings.postPlayMovieThresholdPercent,
            valueText = "${settings.postPlayMovieThresholdPercent}%",
            minValue = PlayerSettings.MIN_POST_PLAY_MOVIE_THRESHOLD_PERCENT,
            maxValue = PlayerSettings.MAX_POST_PLAY_MOVIE_THRESHOLD_PERCENT,
            step = 1,
            onValueChange = { percent -> onUpdate { setPostPlayMovieThresholdPercent(percent) } }
        )
    }
}

private fun formatHalfStepValue(value: Float): String {
    return if (value % 1f == 0f) {
        value.toInt().toString()
    } else {
        String.format(Locale.US, "%.1f", value)
    }
}

@Composable
internal fun AutoPlaySettingsDialogs(
    dialog: PlaybackDialog?,
    settings: PlayerSettings,
    installedAddonNames: List<String>,
    onUpdate: PlaybackSettingsUpdate,
    onDismiss: () -> Unit
) {
    when (dialog) {
        PlaybackDialog.NEXT_EPISODE_THRESHOLD_MODE -> NextEpisodeThresholdModeDialog(
            selectedMode = settings.nextEpisodeThresholdMode,
            onModeSelected = { mode ->
                onUpdate { setNextEpisodeThresholdMode(mode) }
                onDismiss()
            },
            onDismiss = onDismiss
        )
        else -> Unit
    }
}

@Composable
private fun NextEpisodeThresholdModeDialog(
    selectedMode: NextEpisodeThresholdMode,
    onModeSelected: (NextEpisodeThresholdMode) -> Unit,
    onDismiss: () -> Unit
) {
    val options = listOf(
        SettingsPickerOption(
            NextEpisodeThresholdMode.PERCENTAGE,
            stringResource(R.string.autoplay_threshold_pct),
            stringResource(R.string.autoplay_threshold_pct_desc)
        ),
        SettingsPickerOption(
            NextEpisodeThresholdMode.MINUTES_BEFORE_END,
            stringResource(R.string.autoplay_threshold_min),
            stringResource(R.string.autoplay_threshold_min_desc)
        )
    )

    SettingsSingleChoiceDialog(
        title = stringResource(R.string.autoplay_threshold_mode),
        options = options,
        selectedValue = selectedMode,
        onOptionSelected = onModeSelected,
        onDismiss = onDismiss,
        width = 520.dp,
        maxHeight = 320.dp
    )
}

