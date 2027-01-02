@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.nuvio.tv.ui.screens.player

import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.nuvio.tv.R
import com.nuvio.tv.data.local.NightMode
import com.nuvio.tv.domain.model.Stream
import com.nuvio.tv.domain.model.Subtitle
import com.nuvio.tv.ui.util.languageCodeToName

private val PanelColor = Color(0xF217161E)
private val PanelText = Color(0xFFF4F1F6)
private val PanelMuted = Color(0xFFA7A2B2)
private val BadgeGradient = listOf(Color(0xFFFF2D87), Color(0xFFFF7A59), Color(0xFFFFD23F))

/** The panel on the right side. The video keeps playing; left or back closes it. */
@Composable
private fun PlayerSidePanel(
    title: String,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    initialIndex: Int = 0,
    listState: LazyListState = rememberLazyListState(initialFirstVisibleItemIndex = (initialIndex - 3).coerceAtLeast(0)),
    content: LazyListScope.() -> Unit
) {
    Column(
        modifier = modifier
            .padding(vertical = 20.dp, horizontal = 20.dp)
            .width(340.dp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(16.dp))
            .background(PanelColor)
            .padding(horizontal = 16.dp, vertical = 20.dp)
            .focusProperties { exit = { FocusRequester.Cancel } }
            .focusGroup()
            .onKeyEvent { event ->
                val code = event.nativeKeyEvent.keyCode
                val down = event.nativeKeyEvent.action == KeyEvent.ACTION_DOWN
                when (code) {
                    KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_INFO -> {
                        if (down) onClose()
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> true
                    else -> false
                }
            }
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            color = PanelText,
            modifier = Modifier.padding(start = 8.dp, bottom = 12.dp)
        )
        LazyColumn(state = listState, verticalArrangement = Arrangement.spacedBy(2.dp), content = content)
    }
}

/** Moves focus to [requester] once it is on screen. */
@Composable
private fun InitialFocus(requester: FocusRequester, key: Any? = Unit) {
    LaunchedEffect(key) {
        repeat(3) {
            withFrameNanos { }
            if (runCatching { requester.requestFocus() }.isSuccess) return@LaunchedEffect
        }
    }
}

@Composable
private fun PanelRow(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    detail: String? = null,
    trailing: String? = null,
    onAdjust: ((Int) -> Unit)? = null
) {
    Card(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (onAdjust == null) Modifier else Modifier.onPreviewKeyEvent { event ->
                    val direction = when (event.nativeKeyEvent.keyCode) {
                        KeyEvent.KEYCODE_DPAD_LEFT -> -1
                        KeyEvent.KEYCODE_DPAD_RIGHT -> 1
                        else -> return@onPreviewKeyEvent false
                    }
                    if (event.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) onAdjust(direction)
                    true
                }
            ),
        colors = CardDefaults.colors(
            containerColor = Color.Transparent,
            focusedContainerColor = PanelText,
            contentColor = PanelText,
            focusedContentColor = Color(0xFF0B0A10)
        ),
        shape = CardDefaults.shape(RoundedCornerShape(10.dp)),
        scale = CardDefaults.scale(focusedScale = 1f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = label, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (!detail.isNullOrBlank()) {
                    Text(
                        text = detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalContentColor.current.copy(alpha = 0.65f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (trailing != null) {
                Spacer(modifier = Modifier.width(12.dp))
                Text(text = trailing, style = MaterialTheme.typography.titleSmall)
            }
        }
    }
}

@Composable
private fun PanelHeader(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = PanelMuted,
        modifier = Modifier.padding(start = 8.dp, top = 14.dp, bottom = 6.dp)
    )
}

@Composable
internal fun PlayerQualityBadges(badges: List<String>, modifier: Modifier = Modifier) {
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        badges.forEachIndexed { index, badge ->
            val shape = RoundedCornerShape(5.dp)
            Text(
                text = badge,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = if (index == 0) Color(0xFF0B0A10) else Color.White,
                modifier = Modifier
                    .then(
                        if (index == 0) Modifier.background(Brush.horizontalGradient(BadgeGradient), shape)
                        else Modifier.border(1.dp, Color.White.copy(alpha = 0.55f), shape)
                    )
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
}

internal fun audioTrackLabel(track: TrackInfo): String =
    track.language?.takeUnless { PlayerSubtitleUtils.isUnknownLanguage(it) }
        ?.let(::languageCodeToName)
        ?: track.name

internal fun audioTrackDetail(track: TrackInfo): String =
    listOfNotNull(
        track.name.takeUnless { it.isBlank() || it.equals(audioTrackLabel(track), ignoreCase = true) },
        track.codec.takeUnless { codec -> codec == null || track.name.contains(codec, ignoreCase = true) },
        track.channelCount?.let { CustomDefaultTrackNameProvider.getChannelLayoutName(it) }
    ).joinToString(" · ")

@Composable
internal fun VyroAudioPanel(
    uiState: PlayerUiState,
    onEvent: (PlayerEvent) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tracks = uiState.audioTracks
    val selected = tracks.indexOfFirst { it.isSelected }
        .takeIf { it >= 0 } ?: tracks.indexOfFirst { it.index == uiState.selectedAudioTrackIndex }
    val initial = selected.coerceAtLeast(0)
    val focus = remember { FocusRequester() }
    PlayerSidePanel(stringResource(R.string.vyro_player_audio), onClose, modifier, initialIndex = initial) {
        itemsIndexed(tracks) { position, track ->
            PanelRow(
                label = audioTrackLabel(track),
                detail = audioTrackDetail(track),
                trailing = if (position == selected) "✓" else null,
                onClick = { onEvent(PlayerEvent.OnSelectAudioTrack(track.index)) },
                modifier = if (position == initial) Modifier.focusRequester(focus) else Modifier
            )
        }
        item { PanelHeader(stringResource(R.string.vyro_player_extra)) }
        if (uiState.isNightModeAvailable) {
            item {
                val modes = NightMode.entries
                PanelRow(
                    label = stringResource(R.string.vyro_player_night_mode),
                    detail = stringResource(R.string.vyro_player_night_mode_hint),
                    trailing = nightModeLabel(uiState.nightMode),
                    onClick = {
                        onEvent(PlayerEvent.OnSetNightMode(modes[(uiState.nightMode.ordinal + 1) % modes.size]))
                    }
                )
            }
        }
        item {
            PanelRow(
                label = stringResource(R.string.vyro_player_audio_delay),
                detail = stringResource(R.string.vyro_player_delay_hint),
                trailing = formatPlayerDelay(uiState.audioDelayMs),
                onClick = { onEvent(PlayerEvent.OnSetAudioDelayMs(0)) },
                onAdjust = { direction ->
                    val next = (uiState.audioDelayMs + direction * AUDIO_DELAY_PANEL_STEP_MS)
                        .coerceIn(AUDIO_DELAY_MIN_MS, AUDIO_DELAY_MAX_MS)
                    onEvent(PlayerEvent.OnSetAudioDelayMs(next))
                },
                modifier = if (tracks.isEmpty()) Modifier.focusRequester(focus) else Modifier
            )
        }
    }
    InitialFocus(focus)
}

private const val AUDIO_DELAY_PANEL_STEP_MS = 50

@Composable
private fun nightModeLabel(mode: NightMode): String = stringResource(
    when (mode) {
        NightMode.OFF -> R.string.audio_night_mode_off
        NightMode.LIGHT -> R.string.audio_night_mode_light
        NightMode.MEDIUM -> R.string.audio_night_mode_medium
        NightMode.STRONG -> R.string.audio_night_mode_strong
    }
)

@Composable
internal fun VyroSubtitlePanel(
    uiState: PlayerUiState,
    onEvent: (PlayerEvent) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val offLabel = stringResource(R.string.vyro_player_off)
    val unknownLabel = stringResource(R.string.subtitle_language_unknown)
    val builtInLabel = stringResource(R.string.subtitle_built_in)
    val forcedLabel = stringResource(R.string.sub_forced_lang)
    val style = uiState.subtitleStyle
    val selectedLanguage = selectedSubtitleLanguageKey(
        internalTracks = uiState.subtitleTracks,
        selectedInternalIndex = uiState.selectedSubtitleTrackIndex,
        selectedAddonSubtitle = uiState.selectedAddonSubtitle
    )
    val selectedOption = selectedSubtitleOptionId(
        internalTracks = uiState.subtitleTracks,
        selectedInternalIndex = uiState.selectedSubtitleTrackIndex,
        selectedAddonSubtitle = uiState.selectedAddonSubtitle
    )
    val languages = buildSubtitleLanguageRailItems(
        internalTracks = uiState.subtitleTracks,
        addonSubtitles = uiState.addonSubtitles,
        preferredLanguage = style.preferredLanguage,
        secondaryPreferredLanguage = style.secondaryPreferredLanguage,
        showOnlyPreferredLanguages = style.filtersToPreferredLanguages,
        currentLanguageKey = selectedLanguage,
        noneLabel = offLabel,
        unknownLabel = unknownLabel
    ).map { if (it.key == SubtitleOffLanguageKey) it.copy(label = offLabel) else it }

    // A short list first: the chosen languages, English and Dutch. The rest is one row away.
    var showAll by remember { mutableStateOf(false) }
    val shortKeys = remember(style.preferredLanguage, style.secondaryPreferredLanguage, selectedLanguage) {
        setOf(SubtitleOffLanguageKey, selectedLanguage, "en", "nl") +
            preferredOverlayLanguageOrder(style.preferredLanguage, style.secondaryPreferredLanguage)
    }
    val shown = if (showAll) languages else languages.filter { it.key in shortKeys }
    // Focus goes by language, not by row number: "more languages" reorders the list.
    val focusKey = remember { selectedLanguage.takeIf { key -> shown.any { it.key == key } } ?: SubtitleOffLanguageKey }
    val initial = shown.indexOfFirst { it.key == focusKey }.coerceAtLeast(0)
    val focus = remember { FocusRequester() }

    fun optionsFor(key: String): List<SubtitleOptionRailItem> =
        buildSubtitleOptionRailItems(
            selectedLanguageKey = key,
            internalTracks = uiState.subtitleTracks,
            addonSubtitles = uiState.addonSubtitles,
            installedAddonOrder = uiState.installedSubtitleAddonOrder,
            selectedOptionId = selectedOption,
            builtInLabel = builtInLabel,
            forcedLabel = forcedLabel,
            unknownLabel = unknownLabel
        ).sortedBy { option ->
            // Forced tracks only translate foreign lines, so they are never the first pick.
            uiState.subtitleTracks.any { it.isForced && it.index == option.internalTrackIndex }
        }

    PlayerSidePanel(stringResource(R.string.vyro_player_subtitles), onClose, modifier, initialIndex = initial) {
        itemsIndexed(shown, key = { _, language -> language.key }) { _, language ->
            val isSelected = language.key == selectedLanguage
            val options = if (isSelected) optionsFor(language.key) else emptyList()
            val current = options.indexOfFirst { it.id == selectedOption }
            PanelRow(
                label = language.label,
                detail = if (options.size > 1 && current >= 0) {
                    stringResource(R.string.vyro_player_version, current + 1, options.size) +
                        " · " + options[current].sourceLabel
                } else null,
                trailing = if (isSelected) "✓" else null,
                onClick = {
                    if (language.key == SubtitleOffLanguageKey) {
                        onEvent(PlayerEvent.OnDisableSubtitles)
                    } else {
                        // Again on the chosen language tries its next version.
                        val choices = if (isSelected) options else optionsFor(language.key)
                        val next = choices.getOrNull(if (isSelected) (current + 1) % choices.size.coerceAtLeast(1) else 0)
                        next?.internalTrackIndex?.let { onEvent(PlayerEvent.OnSelectSubtitleTrack(it)) }
                        next?.addonSubtitle?.let { onEvent(PlayerEvent.OnSelectAddonSubtitle(it)) }
                    }
                },
                modifier = if (language.key == focusKey) Modifier.focusRequester(focus) else Modifier
            )
        }
        if (!showAll && languages.size > shown.size) {
            item(key = "more") {
                PanelRow(
                    label = stringResource(R.string.vyro_player_more_languages),
                    trailing = "›",
                    onClick = { showAll = true }
                )
            }
        }
        if (uiState.isLoadingAddonSubtitles) {
            item(key = "loading") { PanelHeader(stringResource(R.string.vyro_player_loading_subtitles)) }
        }
        item(key = "extra") { PanelHeader(stringResource(R.string.vyro_player_extra)) }
        item(key = "size") {
            val normal = if (uiState.isAssSubtitleStyleActive) 100 else 120
            val size = uiState.editableSubtitleStyle.size
            val (label, next) = when {
                size < normal - 10 -> R.string.vyro_player_size_small to normal
                size <= normal + 10 -> R.string.vyro_player_size_normal to normal + 30
                else -> R.string.vyro_player_size_large to normal - 30
            }
            PanelRow(
                label = stringResource(R.string.vyro_player_size),
                trailing = stringResource(label),
                onClick = { onEvent(PlayerEvent.OnSetSubtitleSize(next)) }
            )
        }
        item(key = "delay") {
            PanelRow(
                label = stringResource(R.string.vyro_player_subtitle_delay),
                detail = stringResource(R.string.vyro_player_delay_hint),
                trailing = formatPlayerDelay(uiState.subtitleDelayMs),
                onClick = { onEvent(PlayerEvent.OnResetSubtitleDelay()) },
                onAdjust = { onEvent(PlayerEvent.OnAdjustSubtitleDelay(it * SUBTITLE_DELAY_STEP_MS)) }
            )
        }
    }
    // Also runs when the "more languages" row disappears, so focus stays in the list.
    InitialFocus(focus, key = showAll)
}

@Composable
internal fun VyroInfoPanel(
    uiState: PlayerUiState,
    badges: List<String>,
    onOtherSource: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val info = uiState.streamInfoData
    val focus = remember { FocusRequester() }
    val audio = uiState.audioTracks.firstOrNull { it.isSelected }
    val subtitle = (info?.subtitleLanguage ?: info?.subtitleName)?.let(Subtitle::languageCodeToName)
    PlayerSidePanel(stringResource(R.string.vyro_player_info), onClose, modifier) {
        item {
            Column(modifier = Modifier.padding(horizontal = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.vyro_player_now_playing).uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    color = PanelMuted
                )
                if (badges.isNotEmpty()) PlayerQualityBadges(badges)
                val source = listOfNotNull(
                    info?.fileSize?.takeIf { it > 0 }?.let(::formatSourceSize),
                    info?.addonName?.let { stringResource(R.string.vyro_player_via, it) }
                ).joinToString(" · ")
                if (source.isNotBlank()) {
                    Text(text = source, style = MaterialTheme.typography.bodyMedium, color = PanelMuted)
                }
                if (audio != null) {
                    Text(
                        text = stringResource(
                            R.string.vyro_player_info_audio,
                            listOf(audioTrackLabel(audio), audioTrackDetail(audio))
                                .filter { it.isNotBlank() }.joinToString(" · ")
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = PanelMuted
                    )
                }
                Text(
                    text = stringResource(
                        R.string.vyro_player_info_subtitles,
                        subtitle ?: stringResource(R.string.vyro_player_off)
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = PanelMuted
                )
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
        item {
            PanelRow(
                label = stringResource(R.string.vyro_player_other_source),
                detail = stringResource(R.string.vyro_player_other_source_hint),
                trailing = "›",
                onClick = onOtherSource,
                modifier = Modifier.focusRequester(focus)
            )
        }
    }
    InitialFocus(focus)
}

private fun sourceText(stream: Stream): String =
    listOfNotNull(stream.name, stream.title, stream.description, stream.behaviorHints?.filename, stream.quality)
        .joinToString(" ")

@Composable
internal fun VyroSourcesPanel(
    uiState: PlayerUiState,
    currentFilename: String?,
    onSelect: (Stream) -> Unit,
    onReload: () -> Unit,
    onExpand: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val streams = uiState.sourceFilteredStreams
    val current = remember(streams, uiState.currentStreamUrl, uiState.currentStreamName, currentFilename) {
        findCurrentStreamIndex(
            streams = streams,
            currentStreamInfoHash = uiState.currentStreamInfoHash,
            currentStreamFileIdx = uiState.currentStreamFileIdx,
            currentStreamAddonName = uiState.currentStreamAddonName,
            currentStreamUrl = uiState.currentStreamUrl,
            currentStreamName = uiState.currentStreamName,
            currentStreamDescription = uiState.currentStreamDescription,
            currentFilename = currentFilename
        )
    }
    val initial = current.coerceAtLeast(0)
    val focus = remember { FocusRequester() }
    // Opens at the playing source once there are results; until then the status row holds focus.
    val listState = rememberLazyListState()
    LaunchedEffect(streams.isEmpty()) {
        if (streams.isNotEmpty()) listState.scrollToItem((initial - 3).coerceAtLeast(0))
    }
    PlayerSidePanel(stringResource(R.string.vyro_player_sources), onClose, modifier, listState = listState) {
        if (streams.isEmpty()) {
            item {
                PanelRow(
                    label = stringResource(
                        if (uiState.isLoadingSourceStreams) R.string.vyro_player_searching
                        else R.string.vyro_player_no_sources
                    ),
                    detail = uiState.sourceStreamsError,
                    onClick = { if (!uiState.isLoadingSourceStreams) onReload() },
                    modifier = Modifier.focusRequester(focus)
                )
            }
        }
        itemsIndexed(streams) { position, stream ->
            if (position == streams.lastIndex) LaunchedEffect(streams.size) { onExpand() }
            val labels = remember(stream) { streamQualityLabels(sourceText(stream)) }
            val size = stream.behaviorHints?.videoSize?.takeIf { it > 0 }?.let(::formatSourceSize)
            val name = stream.name?.replace('\n', ' ')?.takeIf { it.isNotBlank() } ?: stream.addonName
            PanelRow(
                label = if (labels.isEmpty()) name else labels.joinToString(" · "),
                detail = size ?: name.takeIf { labels.isNotEmpty() },
                trailing = if (position == current) "✓" else null,
                onClick = { onSelect(stream) },
                modifier = if (position == initial) Modifier.focusRequester(focus) else Modifier
            )
        }
    }
    InitialFocus(focus, key = streams.isEmpty())
}
