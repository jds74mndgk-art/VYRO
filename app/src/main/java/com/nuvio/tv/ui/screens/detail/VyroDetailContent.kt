package com.nuvio.tv.ui.screens.detail

import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material.icons.filled.Image
import com.nuvio.tv.ui.components.LocalArtworkChoices
import com.nuvio.tv.domain.model.artworkKey
import com.nuvio.tv.domain.model.ArtworkChoice
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.LibraryAdd
import androidx.compose.material.icons.filled.LibraryAddCheck
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.nuvio.tv.ui.theme.pageBackground
import com.nuvio.tv.R
import com.nuvio.tv.core.util.isEpisodeReleaseAired
import com.nuvio.tv.domain.model.ContentType
import com.nuvio.tv.domain.model.Meta
import com.nuvio.tv.domain.model.MetaCastMember
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.domain.model.MetaTrailer
import com.nuvio.tv.domain.model.Video
import com.nuvio.tv.domain.model.WatchProgress
import com.nuvio.tv.ui.navigation.LocalDetailChildOverlayVisible
import com.nuvio.tv.ui.theme.NuvioTheme
import com.nuvio.tv.ui.theme.accentBrush
import java.time.Clock
import java.util.Locale

private enum class VyroTab(val label: Int) {
    OVERVIEW(R.string.detail_tab_overview),
    EPISODES(R.string.detail_tab_episodes),
    TRAILERS(R.string.detail_tab_trailer),
    SIMILAR(R.string.detail_tab_more_like_this)
}

private const val PLAY = "play"

/** What the page can do. Playback and watched state live in the caller. */
class VyroDetailActions(
    val play: () -> Unit,
    val playManually: (() -> Unit)?,
    val playFromStart: () -> Unit,
    val playEpisode: (Video) -> Unit,
    val openEpisodeOptions: (Video) -> Unit,
    val selectSeason: (Int) -> Unit,
    val selectTargetSeason: (Int) -> Unit,
    val toggleSeasonWatched: (Int) -> Unit,
    val toggleLibrary: () -> Unit,
    val libraryLongPress: () -> Unit,
    val toggleMovieWatched: () -> Unit,
    val openTrailer: (MetaTrailer) -> Unit,
    val openPerson: (MetaCastMember) -> Unit,
    val openTitle: (MetaPreview) -> Unit,
    val posterOptions: (MetaPreview) -> Unit
)

/** The episode to put in focus when the page opens, after playback or from Continue Watching. */
data class VyroEpisodeTarget(val season: Int, val episode: Int)

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun VyroDetailContent(
    meta: Meta,
    state: MetaDetailsUiState,
    actions: VyroDetailActions,
    episodeTarget: VyroEpisodeTarget?,
    onEpisodeTargetConsumed: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: VyroDetailViewModel = hiltViewModel()
) {
    val extras by viewModel.state.collectAsStateWithLifecycle()
    val detail = extras.detail
    val isSeries = meta.type == ContentType.SERIES || meta.videos.isNotEmpty()
    LaunchedEffect(meta.id, state.selectedSeason, detail != null) {
        viewModel.load(meta, state.selectedSeason.takeIf { isSeries })
    }

    val tmdbEpisodes = extras.seasons[state.selectedSeason].orEmpty().associateBy { it.episode }
    val episodes = state.episodesForSeason.map { video ->
        val tmdb = tmdbEpisodes[video.episode] ?: return@map video
        video.copy(
            title = tmdb.title,
            overview = tmdb.overview ?: video.overview,
            thumbnail = tmdb.thumbnail ?: video.thumbnail,
            runtime = video.runtime ?: tmdb.runtime
        )
    }
    val cast = detail?.cast?.takeIf { it.isNotEmpty() } ?: meta.castMembers
    val trailers = (detail?.trailers?.takeIf { it.isNotEmpty() } ?: meta.trailers).filter { it.playbackKey != null }
    val similar = detail?.similar ?: state.moreLikeThis
    val description = detail?.description ?: meta.description

    val tabs = buildList {
        add(VyroTab.OVERVIEW)
        if (isSeries && state.seasons.isNotEmpty()) add(VyroTab.EPISODES)
        if (trailers.isNotEmpty()) add(VyroTab.TRAILERS)
        if (similar.isNotEmpty()) add(VyroTab.SIMILAR)
    }
    var selectedTab by rememberSaveable(meta.id) { mutableStateOf(VyroTab.OVERVIEW) }
    val tab = selectedTab.takeIf { it in tabs } ?: VyroTab.OVERVIEW

    val focus = rememberFocusMemory(meta.id, PLAY)
    // The large picture on the left follows the episode under the selector.
    var focusedEpisodeId by remember(meta.id) { mutableStateOf<String?>(null) }
    val focusedEpisode = episodes.firstOrNull { it.id == focusedEpisodeId }
    fun episodeModifier(video: Video) = focus.track(episodeKey(video)).onFocusChanged {
        if (it.hasFocus) focusedEpisodeId = video.id else if (focusedEpisodeId == video.id) focusedEpisodeId = null
    }
    val bodyState = rememberLazyListState()
    val childOverlayVisible = LocalDetailChildOverlayVisible.current
    LaunchedEffect(meta.id, childOverlayVisible) {
        if (!childOverlayVisible && episodeTarget == null) focus.restore(PLAY)
    }
    LaunchedEffect(episodeTarget, episodes) {
        val target = episodeTarget ?: return@LaunchedEffect
        if (target.season !in state.seasons) {
            if (state.seasons.isNotEmpty()) onEpisodeTargetConsumed()
            return@LaunchedEffect
        }
        // Also keeps late watch progress from switching the season away.
        actions.selectTargetSeason(target.season)
        if (state.selectedSeason != target.season) return@LaunchedEffect
        val index = episodes.indexOfFirst { it.episode == target.episode }
        if (index < 0) {
            if (episodes.isNotEmpty()) {
                onEpisodeTargetConsumed()
                focus.restore(PLAY)
            }
            return@LaunchedEffect
        }
        selectedTab = VyroTab.EPISODES
        bodyState.scrollToItem(1 + index / EPISODES_PER_ROW)
        focus.last = episodeKey(episodes[index])
        focus.restore(PLAY)
        onEpisodeTargetConsumed()
    }

    val choices = LocalArtworkChoices.current
    val choice = choices[artworkKey(meta.apiType, meta.id)] ?: ArtworkChoice()
    var choosingArtwork by remember(meta.id) { mutableStateOf(false) }
    val posterChoices = detail?.posterChoices.orEmpty()
    val backdropChoices = detail?.backdropChoices.orEmpty()
    if (choosingArtwork) {
        ArtworkDialog(
            posters = posterChoices,
            backdrops = backdropChoices,
            choice = choice,
            onChoose = { viewModel.chooseArtwork(meta, it) },
            onDismiss = { choosingArtwork = false }
        )
    }

    Row(
        modifier = modifier
            .fillMaxSize()
            .pageBackground()
            .padding(start = 40.dp, end = 40.dp, top = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(35.dp)
    ) {
        ArtPanel(
            meta = meta,
            image = choice.poster ?: detail?.artwork ?: detail?.backdrop ?: meta.backdropUrl ?: meta.poster,
            title = detail?.title ?: meta.name,
            focusedEpisode = focusedEpisode,
            state = state,
            episodes = episodes,
            description = description,
            onResume = actions.play,
            focus = focus
        )
        Column(Modifier.weight(1f).fillMaxHeight()) {
            Header(meta, detail, isSeries, state)
            val chooseArtwork: () -> Unit = { choosingArtwork = true }
            Actions(
                meta, state, isSeries, actions, focus,
                onChooseArtwork = chooseArtwork.takeIf { posterChoices.size > 1 || backdropChoices.size > 1 }
            )
            Row(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 6.dp)
                    .focusRestorer(focus.requester("tab-" + tab.name))
                    .focusGroup(),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                tabs.forEach { entry ->
                    TabLabel(
                        text = stringResource(entry.label),
                        selected = entry == tab,
                        onClick = { selectedTab = entry },
                        modifier = focus.track("tab-" + entry.name)
                    )
                }
            }
            LazyColumn(
                state = bodyState,
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(start = 4.dp, end = 4.dp, bottom = 40.dp)
            ) {
                when (tab) {
                    VyroTab.OVERVIEW -> {
                        item { Facts(meta, detail, description, isSeries) }
                        if (cast.isNotEmpty()) item {
                            SectionTitle(stringResource(R.string.detail_cast))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(4.dp)) {
                                itemsIndexed(cast.take(20)) { index, person ->
                                    PersonChip(
                                        person.name, person.character, person.photo,
                                        onClick = { actions.openPerson(person) },
                                        modifier = focus.track("cast-$index")
                                    )
                                }
                            }
                        }
                        if (isSeries && episodes.isNotEmpty()) item {
                            SectionTitle(seasonLabel(state.selectedSeason))
                            val start = episodes.indexOfFirst { it.id == state.nextToWatch?.nextVideoId }.coerceAtLeast(0)
                            val rowState = rememberLazyListState(initialFirstVisibleItemIndex = start)
                            LazyRow(
                                state = rowState,
                                horizontalArrangement = Arrangement.spacedBy(11.dp),
                                contentPadding = PaddingValues(4.dp)
                            ) {
                                items(episodes, key = { it.id }) { EpisodeCard(it, state, actions, episodeModifier(it)) }
                            }
                        } else if (!isSeries && similar.isNotEmpty()) item {
                            SectionTitle(stringResource(R.string.detail_tab_more_like_this))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(11.dp), contentPadding = PaddingValues(4.dp)) {
                                itemsIndexed(similar.take(12)) { index, title ->
                                    PosterTile(
                                        title,
                                        onClick = { actions.openTitle(title) },
                                        onLongClick = { actions.posterOptions(title) },
                                        modifier = focus.track("row-$index")
                                    )
                                }
                            }
                        }
                    }
                    VyroTab.EPISODES -> {
                        item {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(4.dp)) {
                                items(state.seasons) { season ->
                                    VyroPill(
                                        onClick = { actions.selectSeason(season) },
                                        onLongClick = { actions.toggleSeasonWatched(season) },
                                        label = seasonLabel(season),
                                        primary = season == state.selectedSeason,
                                        modifier = focus.track("season-$season")
                                    )
                                }
                            }
                        }
                        items(episodes.chunked(EPISODES_PER_ROW)) { row ->
                            Row(Modifier.padding(4.dp), horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                                row.forEach { EpisodeCard(it, state, actions, episodeModifier(it)) }
                            }
                        }
                    }
                    VyroTab.TRAILERS -> items(trailers.chunked(3)) { row ->
                        Row(Modifier.padding(4.dp), horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                            row.forEach { trailer ->
                                MediaCard(
                                    image = trailer.thumbnail ?: trailer.ytId?.let { "https://i.ytimg.com/vi/$it/hqdefault.jpg" },
                                    title = trailer.name ?: trailer.type.orEmpty(),
                                    subtitle = trailer.type,
                                    width = 155.dp,
                                    imageHeight = 87.dp,
                                    onClick = { actions.openTrailer(trailer) },
                                    modifier = focus.track("trailer-" + trailer.playbackKey)
                                )
                            }
                        }
                    }
                    VyroTab.SIMILAR -> items(similar.chunked(4)) { row ->
                        Row(Modifier.padding(4.dp), horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                            row.forEach { title ->
                                PosterTile(
                                    title,
                                    onClick = { actions.openTitle(title) },
                                    onLongClick = { actions.posterOptions(title) },
                                    modifier = focus.track("similar-" + title.id)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private const val EPISODES_PER_ROW = 3

private fun episodeKey(video: Video) = "ep-" + video.id

private fun resumable(state: MetaDetailsUiState): WatchProgress? =
    state.nextToWatch?.takeIf { it.isResume }?.watchProgress

/**
 * The large art on the left, with where to pick up at the bottom. While an episode has focus it shows that
 * episode's still and summary instead.
 */
@Composable
private fun ArtPanel(
    meta: Meta,
    image: String?,
    title: String,
    focusedEpisode: Video?,
    state: MetaDetailsUiState,
    episodes: List<Video>,
    description: String?,
    onResume: () -> Unit,
    focus: FocusMemory
) {
    Box(
        Modifier
            .width(350.dp)
            .fillMaxHeight()
            .padding(bottom = 16.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(NuvioTheme.colors.BackgroundElevated)
    ) {
        if (focusedEpisode != null) {
            EpisodePreview(focusedEpisode, fallbackImage = image)
            return@Box
        }
        // Without any picture the panel names the title; a loading picture covers the name.
        if (image == null) {
            Text(
                title,
                style = MaterialTheme.typography.headlineSmall,
                color = NuvioTheme.colors.TextSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.Center).padding(24.dp)
            )
        }
        AsyncImage(image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        val progress = resumable(state) ?: return@Box
        val episode = episodes.firstOrNull { it.season == progress.season && it.episode == progress.episode }
        val heading = if (progress.season != null && progress.episode != null) {
            listOfNotNull(
                stringResource(R.string.season_episode_format, progress.season, progress.episode),
                episode?.title ?: progress.episodeTitle
            ).joinToString(" · ")
        } else {
            meta.name
        }
        VyroSurface(
            onClick = onResume,
            container = Color(0xD90B0A10),
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(12.dp).then(focus.track("resume"))
        ) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    listOfNotNull(stringResource(R.string.continue_watching), timeLeft(progress)).joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = NuvioTheme.colors.TextSecondary
                )
                Text(
                    heading,
                    style = MaterialTheme.typography.titleSmall,
                    color = NuvioTheme.colors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                ProgressLine(progress.progressPercentage)
                (episode?.overview ?: description)?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = NuvioTheme.colors.TextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/** The still keeps its own 16:9 shape, so nothing is cut off, with the summary below it. */
@Composable
private fun EpisodePreview(video: Video, fallbackImage: String?) {
    Column(Modifier.fillMaxSize()) {
        AsyncImage(
            video.thumbnail ?: fallbackImage,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f)
        )
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val number = if (video.season != null && video.episode != null) {
                stringResource(R.string.season_episode_format, video.season, video.episode)
            } else {
                null
            }
            Text(
                listOfNotNull(number, video.runtime?.let { stringResource(R.string.detail_minutes, it) }).joinToString(" · "),
                style = MaterialTheme.typography.labelSmall,
                color = NuvioTheme.colors.TextSecondary
            )
            Text(
                video.title,
                style = MaterialTheme.typography.titleMedium,
                color = NuvioTheme.colors.TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            video.overview?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = NuvioTheme.colors.TextSecondary,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
            }
        }
    }
}

@Composable
private fun timeLeft(progress: WatchProgress): String? {
    val minutes = (progress.remainingTime / 60_000).toInt()
    return if (minutes > 0) stringResource(R.string.cw_min_left, minutes) else null
}

@Composable
private fun Header(
    meta: Meta,
    detail: com.nuvio.tv.domain.model.TitleDetail?,
    isSeries: Boolean,
    state: MetaDetailsUiState
) {
    val title = detail?.title ?: meta.name
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        TitleMark(title, detail?.logo, Modifier.weight(1f))
        detail?.rating?.let {
            Column(horizontalAlignment = Alignment.End) {
                Text("★ " + formatScore(it), style = MaterialTheme.typography.titleMedium, color = NuvioTheme.colors.TextPrimary)
                Text("TMDB", style = MaterialTheme.typography.labelSmall, color = NuvioTheme.colors.TextSecondary)
            }
        }
    }
    val seasonCount = if (isSeries) state.seasons.count { it > 0 } else 0
    val runtime = detail?.runtimeMinutes?.let {
        if (it < 60) stringResource(R.string.detail_minutes, it) else stringResource(R.string.detail_runtime_hours, it / 60, it % 60)
    } ?: meta.runtime?.takeIf { !isSeries }
    val line = listOfNotNull(
        detail?.releaseInfo ?: meta.releaseInfo,
        if (seasonCount > 0) pluralStringResource(R.plurals.detail_seasons, seasonCount, seasonCount) else runtime,
        (detail?.ageRating ?: meta.ageRating)?.let { age -> if (age.all(Char::isDigit)) "$age+" else age },
        (detail?.genres?.takeIf { it.isNotEmpty() } ?: meta.genres).take(3).joinToString(", ").ifEmpty { null }
    ).joinToString(" · ")
    Text(
        line,
        style = MaterialTheme.typography.bodyMedium,
        color = NuvioTheme.colors.TextSecondary,
        modifier = Modifier.padding(top = 4.dp, bottom = 10.dp)
    )
}

/** The title's own logo, or the name in text when there is none or it does not load. */
@Composable
private fun TitleMark(title: String, logo: String?, modifier: Modifier) {
    var failed by remember(logo) { mutableStateOf(false) }
    if (logo != null && !failed) {
        AsyncImage(
            logo,
            contentDescription = title,
            contentScale = ContentScale.Fit,
            alignment = Alignment.CenterStart,
            onError = { failed = true },
            modifier = modifier.height(72.dp).padding(end = 24.dp)
        )
    } else {
        Text(
            title,
            fontSize = if (title.length > 14) 30.sp else 40.sp,
            fontWeight = FontWeight.Bold,
            color = NuvioTheme.colors.TextPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = modifier
        )
    }
}

/** Play (which reads "Watched" once seen), the library plus, and the watched and restart buttons. */
@Composable
private fun Actions(
    meta: Meta,
    state: MetaDetailsUiState,
    isSeries: Boolean,
    actions: VyroDetailActions,
    focus: FocusMemory,
    onChooseArtwork: (() -> Unit)?
) {
    val watched = if (isSeries) {
        remember(meta.videos, state.watchedEpisodes, state.episodeProgressMap) { allEpisodesWatched(meta, state) }
    } else {
        state.isMovieWatched
    }
    Row(Modifier.padding(start = 2.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        VyroPill(
            onClick = actions.play,
            onLongClick = actions.playManually,
            label = stringResource(if (watched) R.string.detail_btn_watched else R.string.detail_btn_play),
            icon = if (watched) Icons.Default.Check else Icons.Default.PlayArrow,
            primary = true,
            modifier = focus.track(PLAY)
        )
        VyroPill(
            onClick = actions.toggleLibrary,
            onLongClick = actions.libraryLongPress,
            icon = if (state.isInLibrary) Icons.Default.LibraryAddCheck else Icons.Default.LibraryAdd,
            description = stringResource(
                if (state.isInLibrary) R.string.hero_remove_from_library else R.string.hero_add_to_library
            ),
            modifier = focus.track("library")
        )
        if (!isSeries) {
            VyroPill(
                onClick = actions.toggleMovieWatched,
                icon = Icons.Default.Visibility,
                description = stringResource(
                    if (state.isMovieWatched) R.string.episodes_mark_unwatched else R.string.episodes_mark_watched
                ),
                primary = state.isMovieWatched,
                modifier = focus.track("watched")
            )
        }
        if (resumable(state) != null) {
            VyroPill(
                onClick = actions.playFromStart,
                icon = Icons.Default.Replay,
                description = stringResource(R.string.detail_btn_from_start),
                modifier = focus.track("restart")
            )
        }
        if (onChooseArtwork != null) {
            VyroPill(
                onClick = onChooseArtwork,
                icon = Icons.Default.Image,
                description = stringResource(R.string.vyro_artwork_title),
                modifier = focus.track("artwork")
            )
        }
    }
}

private fun allEpisodesWatched(meta: Meta, state: MetaDetailsUiState): Boolean {
    val clock = Clock.systemDefaultZone()
    val aired = meta.videos.filter {
        (it.season ?: 0) > 0 && it.episode != null && it.available != false &&
            isEpisodeReleaseAired(it.released, clock) != false
    }
    return aired.isNotEmpty() && aired.all {
        val key = it.season!! to it.episode!!
        key in state.watchedEpisodes || state.episodeProgressMap[key]?.isCompleted() == true
    }
}

@Composable
private fun TabLabel(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    VyroSurface(onClick = onClick, modifier = modifier) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 6.dp).width(IntrinsicSize.Max)) {
            Text(
                text.uppercase(Locale.getDefault()),
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) NuvioTheme.colors.TextPrimary else NuvioTheme.colors.TextSecondary,
                maxLines = 1
            )
            val line = Modifier.padding(top = 4.dp).fillMaxWidth().height(3.dp)
            Box(if (selected) line.background(NuvioTheme.palette.accentBrush()) else line)
        }
    }
}

@Composable
private fun Facts(meta: Meta, detail: com.nuvio.tv.domain.model.TitleDetail?, description: String?, isSeries: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
        description?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = NuvioTheme.colors.TextPrimary)
        }
        val makers = detail?.directors?.map { it.name } ?: meta.director
        if (makers.isNotEmpty()) {
            Fact(
                stringResource(if (isSeries) R.string.cast_role_creator else R.string.cast_role_director),
                makers.take(3).joinToString(", ")
            )
        }
        detail?.originalTitle?.let { original ->
            val language = detail.originalLanguage?.let { Locale(it).getDisplayLanguage(Locale.getDefault()) }
            Fact(
                stringResource(R.string.detail_original_title),
                listOfNotNull(original, language?.replaceFirstChar { it.uppercase() }).joinToString(" · ")
            )
        }
    }
}

@Composable
private fun Fact(label: String, value: String) {
    Row {
        Text(label, style = MaterialTheme.typography.bodySmall, color = NuvioTheme.colors.TextSecondary, modifier = Modifier.width(110.dp))
        Text(value, style = MaterialTheme.typography.bodySmall, color = NuvioTheme.colors.TextPrimary)
    }
}

@Composable
private fun EpisodeCard(video: Video, state: MetaDetailsUiState, actions: VyroDetailActions, modifier: Modifier) {
    val key = video.season?.let { s -> video.episode?.let { e -> s to e } }
    val progress = key?.let(state.episodeProgressMap::get)
    val watched = progress?.isCompleted() == true || key in state.watchedEpisodes
    val started = progress?.takeIf { !watched && it.isInProgress() }
    MediaCard(
        image = video.thumbnail,
        title = listOfNotNull(video.episode?.toString(), video.title).joinToString(". "),
        subtitle = listOfNotNull(
            video.runtime?.let { stringResource(R.string.detail_minutes, it) },
            started?.let { timeLeft(it) },
            if (watched) stringResource(R.string.episodes_cd_watched) else null
        ).joinToString(" · "),
        width = 155.dp,
        imageHeight = 87.dp,
        progress = started?.progressPercentage,
        onClick = { actions.playEpisode(video) },
        onLongClick = { actions.openEpisodeOptions(video) },
        modifier = modifier
    )
}

@Composable
private fun seasonLabel(season: Int): String =
    if (season == 0) stringResource(R.string.episodes_specials) else stringResource(R.string.episodes_season, season)
