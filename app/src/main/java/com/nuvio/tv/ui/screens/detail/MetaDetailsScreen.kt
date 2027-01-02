package com.nuvio.tv.ui.screens.detail

import com.nuvio.tv.core.tracking.providerId
import com.nuvio.tv.ui.util.isRtlLayout
import com.nuvio.tv.ui.components.LocalPlaybackAvailability
import com.nuvio.tv.ui.navigation.DetailEntryEpisodeFocus
import com.nuvio.tv.ui.navigation.LocalDetailChildClosedEpoch
import com.nuvio.tv.ui.navigation.LocalDetailChildOverlayVisible
import android.widget.Toast

import com.nuvio.tv.ui.theme.NuvioTheme
import com.nuvio.tv.ui.theme.NuvioMotion

import android.view.KeyEvent
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewResponder
import androidx.compose.foundation.relocation.bringIntoViewResponder
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.BorderStroke
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.Stable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.drawBehind
import com.nuvio.tv.ui.components.BackgroundTrailerRequestEffect
import com.nuvio.tv.core.player.LocalBackgroundTrailerController
import com.nuvio.tv.core.player.BackgroundTrailerRequest
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.runtime.State
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.nuvio.tv.R
import com.nuvio.tv.ui.components.posteroptions.PosterListPickerDialog
import com.nuvio.tv.ui.util.dpadVerticalFastScroll
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.hilt.navigation.compose.hiltViewModel
import com.nuvio.tv.ui.util.localizedGenreLabel
import com.nuvio.tv.ui.util.recompositionHighlighter
import com.nuvio.tv.ui.util.towardEnd
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListPrefetchStrategy
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.draw.clip
import androidx.tv.material3.Border
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import coil3.imageLoader
import coil3.memory.MemoryCache
import coil3.request.ImageRequest
import coil3.request.crossfade
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import com.nuvio.tv.domain.model.ContentType
import com.nuvio.tv.domain.model.isSeriesLikeType
import com.nuvio.tv.domain.model.DetailImdbRatingsVisibility
import com.nuvio.tv.domain.model.EpisodeOptionsOverlayStyle
import com.nuvio.tv.domain.model.HomeImdbRatingsVisibility
import com.nuvio.tv.domain.model.LibrarySourceMode
import com.nuvio.tv.domain.model.Meta
import com.nuvio.tv.domain.model.MetaCastMember
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.domain.model.MetaTrailer
import com.nuvio.tv.domain.model.resolveContentLanguage
import com.nuvio.tv.domain.model.MDBListRatings
import com.nuvio.tv.domain.model.NextToWatch
import com.nuvio.tv.domain.model.TraktCommentReview
import com.nuvio.tv.domain.model.Video
import com.nuvio.tv.domain.model.WatchProgress
import com.nuvio.tv.ui.components.ErrorState
import com.nuvio.tv.ui.components.MetaDetailsSkeleton
import com.nuvio.tv.ui.components.PlayManualOverrideDialog
import com.nuvio.tv.ui.components.SynopsisOverlay
import com.nuvio.tv.ui.components.TrailerPlayer
import com.nuvio.tv.ui.components.artwork.LocalArtworkGlass
import com.nuvio.tv.ui.components.posteroptions.TrackingRemovalConfirmationDialog
import com.nuvio.tv.core.tracking.supportsMembershipFor
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope

private enum class RestoreTarget {
    HERO,
    EPISODE,
    CAST_MEMBER,
    MORE_LIKE_THIS,
    TRAILER,
    COLLECTION,
    COMPANY_OR_NETWORK
}

private class DetailTapScroll {
    var rapidDown: Boolean = false
    var lastKey: Int = 0
    var lastDownAt: Long = 0L
}

private const val RAPID_DOWN_TAP_MS = 280L
private const val LOADING_SKELETON_DELAY_MS = 300L
private const val BACKDROP_CROSSFADE_MS = 400

private enum class PeopleSectionTab {
    CAST,
    RATINGS,
    MORE_LIKE_THIS,
    TRAILER,
    COLLECTION
}

private data class PeopleTabItem(
    val tab: PeopleSectionTab,
    val label: String,
    val focusRequester: FocusRequester
)

internal fun DetailEntryEpisodeFocus.resolveEpisode(videos: List<Video>): Video? =
    videos.firstOrNull { videoId.isNotBlank() && it.id == videoId && it.season != null }
        ?: videos.firstOrNull { it.season == season && it.episode == episode }

private data class DetailReturnEpisodeFocusRequest(
    val season: Int?,
    val episode: Int?,
    val allowSeasonAdvance: Boolean = true
)

private fun resolveDetailReturnEpisodeFocusTarget(
    meta: Meta,
    request: DetailReturnEpisodeFocusRequest?
): Video? {
    val requestedSeason = request?.season ?: return null
    val requestedEpisode = request.episode ?: return null

    val orderedEpisodes = meta.videos
        .filter { it.season != null && it.episode != null }
        .sortedWith(compareBy({ it.season }, { it.episode }))
    if (orderedEpisodes.isEmpty()) return null

    val matchedIndex = orderedEpisodes.indexOfFirst {
        it.season == requestedSeason && it.episode == requestedEpisode
    }
    if (matchedIndex < 0) return null

    return orderedEpisodes[matchedIndex]
}

private data class SeasonEpisodes(val season: Int, val episodes: List<Video>)

internal fun resolveVisibleEpisodeRestoreId(
    requestedId: String?,
    episodesForSeason: List<Video>,
    nextVideoId: String?
): String? {
    requestedId?.let { id ->
        if (episodesForSeason.any { it.id == id }) return id
    }
    nextVideoId?.let { id ->
        if (episodesForSeason.any { it.id == id }) return id
    }
    return episodesForSeason.firstOrNull()?.id
}

internal fun resolveSeasonEpisodeFocusId(
    episodesForSeason: List<Video>,
    lastFocusedEpisodeId: String?,
    nextToWatch: NextToWatch?,
    defaultSeriesVideoId: String?,
    isRestoringEpisode: Boolean
): String? {
    val nextEpisodeId = if (isRestoringEpisode) {
        null
    } else {
        nextToWatch?.nextVideoId
            ?: nextToWatch?.let { ntw -> episodesForSeason.firstOrNull { it.season == ntw.nextSeason && it.episode == ntw.nextEpisode }?.id }
            ?: defaultSeriesVideoId?.takeIf { defaultId -> episodesForSeason.any { it.id == defaultId } }
    }
    val preferredEpisodeId = lastFocusedEpisodeId
        ?: nextEpisodeId?.takeIf { episodesForSeason.any { ep -> ep.id == it } }
    return preferredEpisodeId?.takeIf { id -> episodesForSeason.any { it.id == id } }
        ?: episodesForSeason.firstOrNull()?.id
}

internal fun Modifier.episodeRowFocusLanding(
    landingFocusRequester: FocusRequester,
    isCurrentRow: Boolean,
    resolveTarget: () -> FocusRequester?
): Modifier = focusRequester(landingFocusRequester)
    .focusProperties {
        onEnter = {
            if (isCurrentRow) {
                resolveTarget()?.requestFocus()
            }
        }
    }
    .focusGroup()

internal fun resolveReturnFocusSeason(
    playedSeason: Int?,
    selectedSeason: Int,
    nextSeason: Int?,
    availableSeasons: Collection<Int>,
    hasWaitedForSeasonAdvance: Boolean = false
): Int? {
    val next = nextSeason?.takeIf { it in availableSeasons }
    val played = playedSeason?.takeIf { it in availableSeasons }
    val selected = selectedSeason.takeIf { it in availableSeasons }
    return when {
        next != null && played != null && next > played -> next
        hasWaitedForSeasonAdvance &&
            selected != null &&
            played != null &&
            selected > played -> selected
        played != null -> played
        next != null -> next
        else -> selected
    }
}

internal fun isLastEpisodeOfSeason(
    allVideos: List<Video>,
    season: Int?,
    episode: Int?
): Boolean {
    if (season == null || episode == null) return false
    val lastEpisode = allVideos
        .filter { it.season == season }
        .mapNotNull { it.episode }
        .maxOrNull() ?: return false
    return episode >= lastEpisode
}

internal fun hasLaterAvailableSeason(
    playedSeason: Int?,
    availableSeasons: Collection<Int>
): Boolean = playedSeason != null && availableSeasons.any { it > playedSeason }

internal fun shouldWaitForReturnFocusSeasonAdvance(
    playedSeason: Int?,
    playedEpisode: Int?,
    nextSeason: Int?,
    allVideos: List<Video>,
    availableSeasons: Collection<Int>
): Boolean {
    if (!isLastEpisodeOfSeason(allVideos, playedSeason, playedEpisode)) return false
    if (!hasLaterAvailableSeason(playedSeason, availableSeasons)) return false
    return nextSeason == null || (playedSeason != null && nextSeason <= playedSeason)
}

internal sealed class ReturnFocusStep {
    data object WaitForSeasonAdvance : ReturnFocusStep()
    data class SelectSeason(val season: Int) : ReturnFocusStep()
    data class RestoreEpisode(val episodeId: String, val consumeRequest: Boolean) : ReturnFocusStep()
    data object Idle : ReturnFocusStep()
}

internal fun resolveImmediateNextEpisodeId(
    allVideos: List<Video>,
    fromEpisodeId: String?,
    nextVideoId: String?
): String? {
    if (fromEpisodeId == null || nextVideoId == null || fromEpisodeId == nextVideoId) return null
    val ordered = allVideos
        .filter { it.season != null && it.episode != null }
        .sortedWith(compareBy({ it.season }, { it.episode }))
    val index = ordered.indexOfFirst { it.id == fromEpisodeId }
    if (index < 0 || index + 1 >= ordered.size) return null
    return ordered[index + 1].id.takeIf { it == nextVideoId }
}

internal fun resolveReturnFocusStep(
    playedSeason: Int?,
    playedEpisode: Int?,
    selectedSeason: Int,
    nextSeason: Int?,
    availableSeasons: Collection<Int>,
    allVideos: List<Video>,
    requestedEpisodeId: String?,
    episodesForSeason: List<Video>,
    nextVideoId: String?,
    alreadyRestoredId: String?,
    hasWaitedForSeasonAdvance: Boolean,
    allowWaitForSeasonAdvance: Boolean = true
): ReturnFocusStep {
    val advancedNextId = resolveImmediateNextEpisodeId(
        allVideos = allVideos,
        fromEpisodeId = requestedEpisodeId,
        nextVideoId = nextVideoId
    )
    val focusEpisodeId = advancedNextId ?: requestedEpisodeId
    val focusVideo = focusEpisodeId?.let { id -> allVideos.firstOrNull { it.id == id } }
    val focusSeason = focusVideo?.season ?: playedSeason
    val focusEpisode = focusVideo?.episode ?: playedEpisode

    val waitingForAdvance = allowWaitForSeasonAdvance &&
        advancedNextId == null &&
        shouldWaitForReturnFocusSeasonAdvance(
            playedSeason = playedSeason,
            playedEpisode = playedEpisode,
            nextSeason = nextSeason,
            allVideos = allVideos,
            availableSeasons = availableSeasons
        )
    val bingeAheadOfProgress = nextSeason != null &&
        playedSeason != null &&
        nextSeason < playedSeason
    if (waitingForAdvance && !hasWaitedForSeasonAdvance && !bingeAheadOfProgress) {
        return ReturnFocusStep.WaitForSeasonAdvance
    }

    val exitIsFinale = isLastEpisodeOfSeason(allVideos, focusSeason, focusEpisode)
    val seasonToShow = when {
        advancedNextId != null ->
            focusSeason?.takeIf { it in availableSeasons }
        requestedEpisodeId != null && !exitIsFinale ->
            playedSeason?.takeIf { it in availableSeasons }
                ?: resolveReturnFocusSeason(
                    playedSeason = playedSeason,
                    selectedSeason = selectedSeason,
                    nextSeason = nextSeason,
                    availableSeasons = availableSeasons,
                    hasWaitedForSeasonAdvance = hasWaitedForSeasonAdvance
                )
        else -> resolveReturnFocusSeason(
            playedSeason = playedSeason,
            selectedSeason = selectedSeason,
            nextSeason = nextSeason,
            availableSeasons = availableSeasons,
            hasWaitedForSeasonAdvance = hasWaitedForSeasonAdvance
        )
    }
    if (seasonToShow != null && seasonToShow != selectedSeason) {
        return ReturnFocusStep.SelectSeason(seasonToShow)
    }

    val restoreEpisodeId = resolveVisibleEpisodeRestoreId(
        requestedId = focusEpisodeId,
        episodesForSeason = episodesForSeason,
        nextVideoId = nextVideoId
    ) ?: return ReturnFocusStep.Idle

    if (restoreEpisodeId == alreadyRestoredId) {
        return ReturnFocusStep.Idle
    }

    return ReturnFocusStep.RestoreEpisode(
        episodeId = restoreEpisodeId,
        consumeRequest = !waitingForAdvance || bingeAheadOfProgress
    )
}

private const val RETURN_FOCUS_SEASON_ADVANCE_WAIT_MS = 400L

private const val USER_INTERACTION_DISPATCH_DEBOUNCE_MS = 120L


private fun formatDetailYearRange(releaseInfo: String?): String? {
    if (releaseInfo.isNullOrBlank()) return null
    return releaseInfo.trim()
}

private fun applyDither(bmp: android.graphics.Bitmap) {
    val pixels = IntArray(bmp.width * bmp.height)
    bmp.getPixels(pixels, 0, bmp.width, 0, 0, bmp.width, bmp.height)
    val rng = java.util.Random(0)
    for (i in pixels.indices) {
        val p = pixels[i]
        val a = (p ushr 24) and 0xFF
        val r = (p ushr 16) and 0xFF
        val g = (p ushr 8) and 0xFF
        val b = p and 0xFF
        val noise = rng.nextInt(3) - 1
        pixels[i] = ((a shl 24) or
            ((r + noise).coerceIn(0, 255) shl 16) or
            ((g + noise).coerceIn(0, 255) shl 8) or
            (b + noise).coerceIn(0, 255))
    }
    bmp.setPixels(pixels, 0, bmp.width, 0, 0, bmp.width, bmp.height)
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun MetaDetailsScreen(
    viewModel: MetaDetailsViewModel = hiltViewModel(),
    entryEpisodeFocus: DetailEntryEpisodeFocus? = null,
    returnFocusSeason: Int? = null,
    returnFocusEpisode: Int? = null,
    returnFocusAllowSeasonAdvance: Boolean = true,
    heroRestoreToken: Int = 0,
    heroBackdropUrl: String? = null,
    playOnLoad: Boolean = false,
    playOnLoadManually: Boolean = false,
    onBackPress: () -> Unit,
    onReturnFocusConsumed: () -> Unit = {},
    onNavigateToCastDetail: (personId: Int, personName: String, preferCrew: Boolean) -> Unit = { _, _, _ -> },
    onNavigateToTmdbEntityBrowse: (entityKind: String, entityId: Int, entityName: String, sourceType: String) -> Unit = { _, _, _, _ -> },
    onNavigateToDetail: (itemId: String, itemType: String, addonBaseUrl: String?) -> Unit = { _, _, _ -> },
    onPlayClick: (
        videoId: String,
        contentType: String,
        contentId: String,
        title: String,
        poster: String?,
        backdrop: String?,
        logo: String?,
        season: Int?,
        episode: Int?,
        episodeName: String?,
        genres: String?,
        year: String?,
        runtime: Int?,
        contentLanguage: String?
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
    onPlayManuallyClick: (
        videoId: String,
        contentType: String,
        contentId: String,
        title: String,
        poster: String?,
        backdrop: String?,
        logo: String?,
        season: Int?,
        episode: Int?,
        episodeName: String?,
        genres: String?,
        year: String?,
        runtime: Int?,
        contentLanguage: String?
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
    onPlayStartFromBeginningClick: (
        videoId: String,
        contentType: String,
        contentId: String,
        title: String,
        poster: String?,
        backdrop: String?,
        logo: String?,
        season: Int?,
        episode: Int?,
        episodeName: String?,
        genres: String?,
        year: String?,
        runtime: Int?,
        contentLanguage: String?
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> }
) {
    val playbackAvailability = LocalPlaybackAvailability.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val posterCardCornerRadiusDp by viewModel.posterCardCornerRadiusDp.collectAsStateWithLifecycle()
    val effectiveAutoplayEnabled by viewModel.effectiveAutoplayEnabled.collectAsStateWithLifecycle(
        initialValue = false
    )
    val selectedComment = uiState.selectedComment
    var commentOverlayDirection by remember { mutableIntStateOf(0) }
    var restorePlayFocusAfterTrailerBackToken by rememberSaveable { mutableIntStateOf(0) }
    var restoreSharedTrailerFocusToken by rememberSaveable { mutableIntStateOf(0) }
    var isTrailerPaused by remember { mutableStateOf(false) }
    val playOnLoadConsumed = rememberSaveable { mutableStateOf(false) }
    val playOnLoadHandoffDispatched = rememberSaveable { mutableStateOf(false) }
    val playOnLoadReturnObserved = rememberSaveable { mutableStateOf(false) }
    val suppressInitialPlayOnLoadContent = playOnLoad && !playOnLoadReturnObserved.value
    val playOnLoadReturnContentReady = !uiState.isLoading && uiState.meta != null
    var playOnLoadReturnRevealRequested by remember(playOnLoad) { mutableStateOf(!playOnLoad) }
    var playOnLoadReturnContentRevealed by remember(playOnLoad) { mutableStateOf(!playOnLoad) }

    LaunchedEffect(playOnLoad, playOnLoadReturnObserved.value, playOnLoadReturnContentReady) {
        if (!playOnLoad || (playOnLoadReturnObserved.value && playOnLoadReturnContentReady)) {
            playOnLoadReturnRevealRequested = true
        }
    }
    val playOnLoadReturnContentAlpha by animateFloatAsState(
        targetValue = if (playOnLoadReturnRevealRequested) 1f else 0f,
        animationSpec = NuvioMotion.mediumTween(),
        label = "playOnLoadReturnContentAlpha",
        finishedListener = { playOnLoadReturnContentRevealed = it == 1f }
    )

    val childOverlayVisible = LocalDetailChildOverlayVisible.current
    BackHandler(enabled = !childOverlayVisible) {
        if (selectedComment != null) {
            commentOverlayDirection = 0
            viewModel.onEvent(MetaDetailsEvent.OnDismissCommentOverlay)
        } else if (uiState.isSharedTrailerOverlayVisible) {
            restoreSharedTrailerFocusToken += 1
            viewModel.onEvent(MetaDetailsEvent.OnDismissSharedTrailer)
        } else if (uiState.isTrailerPlaying) {
            restorePlayFocusAfterTrailerBackToken += 1
            isTrailerPaused = false
            viewModel.onEvent(MetaDetailsEvent.OnTrailerBackPress)
        } else {
            onBackPress()
        }
    }

    val currentIsTrailerPlaying by rememberUpdatedState(uiState.isTrailerPlaying)
    val currentShowTrailerControls by rememberUpdatedState(uiState.showTrailerControls)
    val trailerControllerFocusRequester = remember { FocusRequester() }
    var trailerSeekOverlayVisible by remember { mutableStateOf(false) }
    val trailerSeekOverlayState = remember { TrailerSeekOverlayState() }
    var trailerSeekToken by remember { mutableIntStateOf(0) }
    var trailerSeekDeltaMs by remember { mutableLongStateOf(0L) }
    var lastUserInteractionDispatchMs by remember { mutableLongStateOf(0L) }
    val onTrailerProgressChanged = remember(trailerSeekOverlayState) {
        { position: Long, duration: Long ->
            trailerSeekOverlayState.positionMs = position
            trailerSeekOverlayState.durationMs = duration
        }
    }

    LaunchedEffect(uiState.isTrailerPlaying, uiState.showTrailerControls) {
        if (uiState.isTrailerPlaying && uiState.showTrailerControls) {
            trailerControllerFocusRequester.requestFocusAfterFrames()
        }
    }

    val ratingViewModel: RatingViewModel = hiltViewModel()
    val ratingContext = LocalContext.current
    LaunchedEffect(ratingViewModel) {
        ratingViewModel.results.collect { result ->
            val message = when {
                !result.saved -> ratingContext.getString(
                    R.string.rating_failed,
                    result.provider?.let { ratingContext.getString(trackingProviderNameRes(it)) }.orEmpty()
                )
                result.removed -> ratingContext.getString(R.string.rating_removed)
                else -> ratingContext.getString(R.string.rating_saved)
            }
            viewModel.onEvent(MetaDetailsEvent.OnShowMessage(message, isError = !result.saved))
        }
    }

    LaunchedEffect(uiState.userMessage) {
        if (uiState.userMessage != null) {
            delay(2500)
            viewModel.onEvent(MetaDetailsEvent.OnClearMessage)
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        if (
            playOnLoad &&
            playOnLoadHandoffDispatched.value &&
            lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        ) {
            playOnLoadReturnObserved.value = true
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    viewModel.onEvent(MetaDetailsEvent.OnLifecyclePause)
                }
                Lifecycle.Event.ON_RESUME -> {
                    if (playOnLoad && playOnLoadHandoffDispatched.value) {
                        playOnLoadReturnObserved.value = true
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val rootBackgroundTrailerController = LocalBackgroundTrailerController.current
    val detailBackground = rememberDetailBackground(
        mode = uiState.backgroundMode,
        artworkUrl = uiState.meta?.let { it.backdropUrl ?: it.poster } ?: heroBackdropUrl
    )
    val trailerGrowing = !playOnLoad &&
        (uiState.isTrailerPlaying || uiState.isBackgroundTrailerPlaying) &&
        rootBackgroundTrailerController?.isGrowing == true &&
        rootBackgroundTrailerController.isRendering(uiState.trailerUrl)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind {
                val ownTrailerRendering = (uiState.isTrailerPlaying || uiState.isBackgroundTrailerPlaying) &&
                    rootBackgroundTrailerController?.isRendering(uiState.trailerUrl) == true
                if (!ownTrailerRendering) detailBackground.drawBase(this)
            }
            .onPreviewKeyEvent { keyEvent ->
                if (currentIsTrailerPlaying) {
                    if (currentShowTrailerControls) {
                        if (keyEvent.nativeKeyEvent.action != KeyEvent.ACTION_DOWN) {
                            return@onPreviewKeyEvent false
                        }
                        when (keyEvent.nativeKeyEvent.keyCode) {
                            KeyEvent.KEYCODE_DPAD_CENTER,
                            KeyEvent.KEYCODE_ENTER,
                            KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                                isTrailerPaused = !isTrailerPaused
                                trailerSeekOverlayVisible = true
                                true
                            }
                            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                                isTrailerPaused = !isTrailerPaused
                                true
                            }
                            KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                                isTrailerPaused = true
                                true
                            }
                            KeyEvent.KEYCODE_MEDIA_PLAY -> {
                                isTrailerPaused = false
                                true
                            }
                            KeyEvent.KEYCODE_DPAD_UP -> {
                                trailerSeekOverlayVisible = true
                                true
                            }
                            KeyEvent.KEYCODE_DPAD_DOWN -> {
                                trailerSeekOverlayVisible = false
                                true
                            }
                            KeyEvent.KEYCODE_DPAD_LEFT -> {
                                val repeatCount = keyEvent.nativeKeyEvent.repeatCount
                                val delta = when {
                                    repeatCount >= 12 -> -12_000L
                                    repeatCount >= 6 -> -8_000L
                                    repeatCount >= 2 -> -5_000L
                                    else -> -3_000L
                                }
                                trailerSeekDeltaMs = delta
                                trailerSeekToken += 1
                                trailerSeekOverlayVisible = true
                                true
                            }
                            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                                val repeatCount = keyEvent.nativeKeyEvent.repeatCount
                                val delta = when {
                                    repeatCount >= 12 -> 12_000L
                                    repeatCount >= 6 -> 8_000L
                                    repeatCount >= 2 -> 5_000L
                                    else -> 3_000L
                                }
                                trailerSeekDeltaMs = delta
                                trailerSeekToken += 1
                                trailerSeekOverlayVisible = true
                                true
                            }
                            else -> false
                        }
                    }
                    // During auto trailer preview, consume all keys except back/ESC so content doesn't scroll.
                    val keyCode = keyEvent.nativeKeyEvent.keyCode
                    return@onPreviewKeyEvent keyCode != KeyEvent.KEYCODE_BACK &&
                            keyCode != KeyEvent.KEYCODE_ESCAPE
                }
                if (keyEvent.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
                    val nativeEvent = keyEvent.nativeKeyEvent
                    val shouldDispatch =
                        nativeEvent.repeatCount == 0 &&
                            (nativeEvent.eventTime - lastUserInteractionDispatchMs) >=
                            USER_INTERACTION_DISPATCH_DEBOUNCE_MS
                    if (shouldDispatch) {
                        lastUserInteractionDispatchMs = nativeEvent.eventTime
                        viewModel.onEvent(MetaDetailsEvent.OnUserInteraction)
                    }
                }
                false
            }
    ) {
        when {
            uiState.isLoading || (trailerGrowing && uiState.meta != null) -> {
                val loadingTrailerUrl = uiState.trailerUrl?.takeIf {
                    uiState.isTrailerPlaying || uiState.isBackgroundTrailerPlaying
                }
                if (rootBackgroundTrailerController != null) {
                    val loadingTrailerOwner = remember { "details_loading_${System.identityHashCode(Any())}" }
                    BackgroundTrailerRequestEffect(
                        controller = rootBackgroundTrailerController,
                        owner = loadingTrailerOwner,
                        request = loadingTrailerUrl?.let { url ->
                            BackgroundTrailerRequest(
                                videoUrl = url,
                                audioUrl = uiState.trailerAudioUrl,
                                isPaused = isTrailerPaused,
                                cropToFill = uiState.isBackgroundTrailerPlaying,
                                autoCropLetterbox = uiState.isBackgroundTrailerPlaying,
                                onEnded = { viewModel.onEvent(MetaDetailsEvent.OnTrailerEnded) }
                            )
                        }
                    )
                }
                var showLoadingSkeleton by remember { mutableStateOf(false) }
                LaunchedEffect(trailerGrowing) {
                    if (trailerGrowing) return@LaunchedEffect
                    delay(LOADING_SKELETON_DELAY_MS)
                    showLoadingSkeleton = true
                }
                val loadingTrailerRendering = loadingTrailerUrl != null &&
                    rootBackgroundTrailerController?.isRendering(loadingTrailerUrl) == true
                val loadingBackdropAlpha by animateFloatAsState(
                    targetValue = when {
                        loadingTrailerRendering -> 0f
                        entryEpisodeFocus != null || returnFocusEpisode != null -> detailBackground.scrolledArtworkAlpha
                        else -> 1f
                    },
                    animationSpec = tween(durationMillis = 800),
                    label = "loadingBackdropFade"
                )
                val loadingGradientAlpha by animateFloatAsState(
                    targetValue = if (
                        (uiState.isTrailerPlaying && loadingTrailerRendering) ||
                        entryEpisodeFocus != null || returnFocusEpisode != null
                    ) 0f else 1f,
                    animationSpec = tween(durationMillis = 800),
                    label = "loadingGradientFade"
                )
                val hasLoadingBackdrop = !heroBackdropUrl.isNullOrBlank() || loadingTrailerUrl != null
                if (playOnLoad && !playOnLoadReturnContentRevealed) {
                    PlaybackHandoffBackdrop(backdropUrl = heroBackdropUrl)
                } else {
                    if (!heroBackdropUrl.isNullOrBlank()) {
                        val localContext = LocalContext.current
                        val localDensity = LocalDensity.current
                        val configuration = LocalConfiguration.current
                        val loadingBackdropWidthPx = remember(configuration, localDensity) {
                            with(localDensity) { configuration.screenWidthDp.dp.roundToPx() }
                        }
                        val loadingBackdropHeightPx = remember(configuration, localDensity) {
                            with(localDensity) { configuration.screenHeightDp.dp.roundToPx() }
                        }
                        val loadingBackdropRequest = remember(localContext, heroBackdropUrl, loadingBackdropWidthPx, loadingBackdropHeightPx) {
                            ImageRequest.Builder(localContext)
                                .data(heroBackdropUrl)
                                .crossfade(false)
                                .size(width = loadingBackdropWidthPx, height = loadingBackdropHeightPx)
                                .build()
                        }
                        AsyncImage(
                            model = loadingBackdropRequest,
                            contentDescription = null,
                            onSuccess = { detailBackground.onArtworkLoaded(loadingBackdropRequest) },
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer { alpha = loadingBackdropAlpha },
                            contentScale = ContentScale.Crop,
                            alignment = Alignment.TopEnd
                        )
                    } else if (loadingTrailerUrl != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer { alpha = loadingBackdropAlpha }
                                .background(NuvioTheme.colors.Background)
                        )
                    }
                    if (hasLoadingBackdrop) {
                        DetailBackdropFade(detailBackground) { loadingGradientAlpha }
                    }
                    if (showLoadingSkeleton && !(uiState.isTrailerPlaying && loadingTrailerRendering)) {
                        val skeletonAlpha = remember { Animatable(0f) }
                        LaunchedEffect(Unit) {
                            skeletonAlpha.animateTo(1f, tween(durationMillis = NuvioMotion.tokens.durations.overlay))
                        }
                        Box(
                            modifier = Modifier.graphicsLayer {
                                alpha = skeletonAlpha.value
                                compositingStrategy = CompositingStrategy.ModulateAlpha
                            }
                        ) {
                            MetaDetailsSkeleton(
                                backdropAware = hasLoadingBackdrop
                            )
                        }
                    }
                }
            }
            uiState.error != null -> {
                ErrorState(
                    message = uiState.error ?: stringResource(R.string.error_generic),
                    onRetry = { viewModel.onEvent(MetaDetailsEvent.OnRetry) }
                )
            }
            uiState.meta != null -> {
                val meta = uiState.meta!!
                val context = LocalContext.current
                val genresString = remember(meta.genres) {
                    meta.genres.takeIf { it.isNotEmpty() }
                        ?.joinToString(" • ") { localizedGenreLabel(context, it) }
                }
                val yearString = remember(meta.releaseInfo) {
                    formatDetailYearRange(meta.releaseInfo)
                }
                val playEpisode: (Video) -> Unit = playEpisode@{ video ->
                    if (!playbackAvailability.canStream(meta.apiType, video.id, meta.id, video)) {
                        Toast.makeText(context, R.string.playback_unavailable_message, Toast.LENGTH_SHORT).show()
                        return@playEpisode
                    }
                    onPlayClick(
                        video.id,
                        meta.apiType,
                        meta.id,
                        meta.name,
                        video.thumbnail ?: meta.poster,
                        meta.backdropUrl,
                        meta.logo,
                        video.season,
                        video.episode,
                        video.title,
                        null,
                        null,
                        video.runtime,
                        meta.resolveContentLanguage()
                    )
                }
                val playEpisodeManually: (Video) -> Unit = playEpisodeManually@{ video ->
                    if (!playbackAvailability.canStream(meta.apiType, video.id, meta.id, video)) {
                        Toast.makeText(context, R.string.playback_unavailable_message, Toast.LENGTH_SHORT).show()
                        return@playEpisodeManually
                    }
                    onPlayManuallyClick(
                        video.id,
                        meta.apiType,
                        meta.id,
                        meta.name,
                        video.thumbnail ?: meta.poster,
                        meta.backdropUrl,
                        meta.logo,
                        video.season,
                        video.episode,
                        video.title,
                        null,
                        null,
                        video.runtime,
                        meta.resolveContentLanguage()
                    )
                }
                val playTitle: (String) -> Unit = playTitle@{ videoId ->
                    if (!playbackAvailability.canStream(meta.apiType, videoId, meta.id)) {
                        Toast.makeText(context, R.string.playback_unavailable_message, Toast.LENGTH_SHORT).show()
                        return@playTitle
                    }
                    onPlayClick(
                        videoId,
                        meta.apiType,
                        meta.id,
                        meta.name,
                        meta.poster,
                        meta.backdropUrl,
                        meta.logo,
                        null,
                        null,
                        null,
                        genresString,
                        yearString,
                        null,
                        meta.resolveContentLanguage()
                    )
                }
                val playTitleManually: (String) -> Unit = playTitleManually@{ videoId ->
                    if (!playbackAvailability.canStream(meta.apiType, videoId, meta.id)) {
                        Toast.makeText(context, R.string.playback_unavailable_message, Toast.LENGTH_SHORT).show()
                        return@playTitleManually
                    }
                    onPlayManuallyClick(
                        videoId,
                        meta.apiType,
                        meta.id,
                        meta.name,
                        meta.poster,
                        meta.backdropUrl,
                        meta.logo,
                        null,
                        null,
                        null,
                        genresString,
                        yearString,
                        null,
                        meta.resolveContentLanguage()
                    )
                }
                val isSeries = remember(meta.type, meta.videos) {
                    meta.type == ContentType.SERIES || meta.videos.isNotEmpty()
                }
                val playOnLoadVideo = remember(meta, uiState.nextToWatch, uiState.episodesForSeason) {
                    resolveHeroPlaybackVideo(
                        meta = meta,
                        nextToWatch = uiState.nextToWatch,
                        episodesForSeason = uiState.episodesForSeason
                    )
                }

                LaunchedEffect(
                    playOnLoad,
                    playOnLoadManually,
                    playOnLoadConsumed.value,
                    isSeries,
                    uiState.nextToWatch,
                    playOnLoadVideo?.id,
                    playbackAvailability
                ) {
                    if (!playOnLoad || playOnLoadConsumed.value || (isSeries && uiState.nextToWatch == null)) {
                        return@LaunchedEffect
                    }
                    if (!playbackAvailability.isLoaded) return@LaunchedEffect
                    playOnLoadConsumed.value = true
                    if (uiState.shufflePoolEmpty) {
                        playOnLoadReturnObserved.value = true
                        return@LaunchedEffect
                    }
                    if (!playbackAvailability.canStream(meta.apiType, playOnLoadVideo?.id ?: meta.id, meta.id, playOnLoadVideo)) {
                        playOnLoadReturnObserved.value = true
                        Toast.makeText(context, R.string.playback_unavailable_message, Toast.LENGTH_SHORT).show()
                        return@LaunchedEffect
                    }
                    playOnLoadHandoffDispatched.value = true
                    if (playOnLoadVideo != null) {
                        if (playOnLoadManually) {
                            playEpisodeManually(playOnLoadVideo)
                        } else {
                            playEpisode(playOnLoadVideo)
                        }
                    } else if (playOnLoadManually) {
                        playTitleManually(meta.id)
                    } else {
                        playTitle(meta.id)
                    }
                }

                if (suppressInitialPlayOnLoadContent) {
                    PlaybackHandoffBackdrop(backdropUrl = heroBackdropUrl ?: meta.backdropUrl)
                    return@Box
                }
                if (playOnLoad && !playOnLoadReturnContentRevealed) {
                    PlaybackHandoffBackdrop(backdropUrl = heroBackdropUrl ?: meta.backdropUrl)
                }
                var optionsEpisode by remember(meta.id) { mutableStateOf<Video?>(null) }
                val entryFocusConsumed = rememberSaveable(meta.id) { mutableStateOf(false) }
                val heroVideo = resolveHeroPlaybackVideo(meta, uiState.nextToWatch, uiState.episodesForSeason)
                val detailViewModel: VyroDetailViewModel = hiltViewModel()
                val heroReady = !isSeries || uiState.nextToWatch != null
                LaunchedEffect(meta.id, heroVideo?.id, heroReady, playbackAvailability) {
                    if (playOnLoad || !heroReady || !playbackAvailability.isLoaded) return@LaunchedEffect
                    val videoId = heroVideo?.id ?: meta.id
                    if (!playbackAvailability.canStream(meta.apiType, videoId, meta.id, heroVideo)) {
                        return@LaunchedEffect
                    }
                    detailViewModel.prefetchStreams(meta.apiType, videoId, heroVideo?.season, heroVideo?.episode)
                }
                val episodeFromStart: (Video) -> Unit = episodeFromStart@{ video ->
                    if (!playbackAvailability.canStream(meta.apiType, video.id, meta.id, video)) {
                        Toast.makeText(context, R.string.playback_unavailable_message, Toast.LENGTH_SHORT).show()
                        return@episodeFromStart
                    }
                    onPlayStartFromBeginningClick(
                        video.id, meta.apiType, meta.id, meta.name, video.thumbnail ?: meta.poster,
                        meta.backdropUrl, meta.logo, video.season, video.episode, video.title,
                        null, null, video.runtime, meta.resolveContentLanguage()
                    )
                }
                val titleFromStart: () -> Unit = titleFromStart@{
                    if (!playbackAvailability.canStream(meta.apiType, meta.id, meta.id)) {
                        Toast.makeText(context, R.string.playback_unavailable_message, Toast.LENGTH_SHORT).show()
                        return@titleFromStart
                    }
                    onPlayStartFromBeginningClick(
                        meta.id, meta.apiType, meta.id, meta.name, meta.poster, meta.backdropUrl, meta.logo,
                        null, null, null, genresString, yearString, null, meta.resolveContentLanguage()
                    )
                }
                val returnTarget = if (returnFocusSeason != null && returnFocusEpisode != null) {
                    VyroEpisodeTarget(returnFocusSeason, returnFocusEpisode)
                } else {
                    entryEpisodeFocus?.takeIf { !entryFocusConsumed.value }
                        ?.let { VyroEpisodeTarget(it.season, it.episode) }
                }
                VyroDetailContent(
                    modifier = Modifier.graphicsLayer { alpha = playOnLoadReturnContentAlpha },
                    meta = meta,
                    state = uiState,
                    episodeTarget = returnTarget,
                    onEpisodeTargetConsumed = {
                        entryFocusConsumed.value = true
                        onReturnFocusConsumed()
                    },
                    actions = VyroDetailActions(
                        play = { if (heroVideo != null) playEpisode(heroVideo) else playTitle(meta.id) },
                        playManually = if (effectiveAutoplayEnabled) {
                            { if (heroVideo != null) playEpisodeManually(heroVideo) else playTitleManually(meta.id) }
                        } else {
                            null
                        },
                        playFromStart = { if (heroVideo != null) episodeFromStart(heroVideo) else titleFromStart() },
                        playEpisode = playEpisode,
                        openEpisodeOptions = { optionsEpisode = it },
                        selectSeason = { viewModel.onEvent(MetaDetailsEvent.OnSeasonSelected(it)) },
                        selectTargetSeason = viewModel::selectEntryEpisodeSeason,
                        toggleSeasonWatched = { season ->
                            viewModel.onEvent(
                                if (viewModel.isSeasonFullyWatched(season)) {
                                    MetaDetailsEvent.OnMarkSeasonUnwatched(season)
                                } else {
                                    MetaDetailsEvent.OnMarkSeasonWatched(season)
                                }
                            )
                        },
                        toggleLibrary = { viewModel.onEvent(MetaDetailsEvent.OnToggleLibrary) },
                        libraryLongPress = { viewModel.onEvent(MetaDetailsEvent.OnLibraryLongPress) },
                        toggleMovieWatched = { viewModel.onEvent(MetaDetailsEvent.OnToggleMovieWatched) },
                        openTrailer = { viewModel.onEvent(MetaDetailsEvent.OnSharedTrailerSelected(it)) },
                        openPerson = { person ->
                            person.tmdbId?.let { onNavigateToCastDetail(it, person.name, false) }
                        },
                        openTitle = { onNavigateToDetail(it.id, it.apiType, null) },
                        posterOptions = { viewModel.posterOptions.show(it, null) }
                    )
                )

                optionsEpisode?.let { episode ->
                    val season = episode.season
                    val number = episode.episode
                    val key = if (season != null && number != null) season to number else null
                    val progress = key?.let(uiState.episodeProgressMap::get)
                    EpisodeOptionsOverlay(
                        episode = episode,
                        isWatched = progress?.isCompleted() == true || key in uiState.watchedEpisodes,
                        isRewatched = key in uiState.rewatchEpisodes,
                        hasActiveRewatch = uiState.rewatchEpisodes.isNotEmpty(),
                        blurUnwatchedEpisodes = uiState.blurUnwatchedEpisodes,
                        style = uiState.episodeOptionsOverlayStyle,
                        isPending = "${episode.id}:${season ?: -1}:${number ?: -1}" in uiState.episodeWatchedPendingKeys,
                        isSeasonFullyWatched = season != null && viewModel.isSeasonFullyWatched(season),
                        hasPreviousEpisodes = number != null &&
                            uiState.episodesForSeason.any { (it.episode ?: number) < number },
                        hasProgress = progress != null && !progress.isCompleted() && progress.position > 0,
                        onDismiss = { optionsEpisode = null },
                        onPlay = {
                            optionsEpisode = null
                            playEpisode(episode)
                        },
                        isPlayEnabled = playbackAvailability.canStream(meta.apiType, episode.id, meta.id, episode),
                        onStartFromBeginning = {
                            optionsEpisode = null
                            episodeFromStart(episode)
                        },
                        onPlayManually = {
                            optionsEpisode = null
                            playEpisodeManually(episode)
                        },
                        showPlayManually = effectiveAutoplayEnabled,
                        onToggleWatched = {
                            viewModel.onEvent(MetaDetailsEvent.OnToggleEpisodeWatched(episode))
                            optionsEpisode = null
                        },
                        onMarkRewatched = {
                            viewModel.onEvent(MetaDetailsEvent.OnMarkEpisodeRewatched(episode))
                            optionsEpisode = null
                        },
                        onUnmarkRewatched = {
                            viewModel.onEvent(MetaDetailsEvent.OnUnmarkEpisodeRewatched(episode))
                            optionsEpisode = null
                        },
                        onMarkSeasonWatched = {
                            season?.let { viewModel.onEvent(MetaDetailsEvent.OnMarkSeasonWatched(it)) }
                            optionsEpisode = null
                        },
                        onMarkSeasonUnwatched = {
                            season?.let { viewModel.onEvent(MetaDetailsEvent.OnMarkSeasonUnwatched(it)) }
                            optionsEpisode = null
                        },
                        onMarkPreviousEpisodesWatched = {
                            viewModel.onEvent(MetaDetailsEvent.OnMarkPreviousEpisodesWatched(episode))
                            optionsEpisode = null
                        }
                    )
                }

                if (uiState.isSharedTrailerOverlayVisible) {
                    SharedTrailerOverlay(
                        title = uiState.selectedSharedTrailer?.name?.takeIf { it.isNotBlank() }
                            ?: stringResource(R.string.detail_tab_trailer),
                        trailerUrl = uiState.sharedTrailerUrl,
                        trailerAudioUrl = uiState.sharedTrailerAudioUrl,
                        isLoading = uiState.isSharedTrailerLoading,
                        errorMessage = uiState.sharedTrailerErrorMessage,
                        onDismiss = { viewModel.onEvent(MetaDetailsEvent.OnDismissSharedTrailer) },
                        onRetry = { viewModel.onEvent(MetaDetailsEvent.OnRetrySharedTrailer) }
                    )
                }
            }
        }

        if (uiState.showListPicker) {
            val contentType = uiState.meta?.apiType?.lowercase().orEmpty()
            val providerTabs = uiState.libraryListTabs.filter { tab ->
                tab.supportsMembershipFor(contentType)
            }
            PosterListPickerDialog(
                title = uiState.meta?.name ?: stringResource(R.string.detail_lists_fallback),
                tabs = providerTabs,
                membership = uiState.pickerMembership,
                isPending = uiState.pickerPending,
                error = uiState.pickerError,
                onToggle = { key ->
                    viewModel.onEvent(MetaDetailsEvent.OnPickerMembershipToggled(key))
                },
                onSave = { viewModel.onEvent(MetaDetailsEvent.OnPickerSave) },
                onDismiss = { viewModel.onEvent(MetaDetailsEvent.OnPickerDismiss) },
                preferredSourceId = uiState.librarySourceMode.providerId?.storageId
            )
        }

        if (uiState.removalConfirmations.isNotEmpty()) {
            TrackingRemovalConfirmationDialog(
                itemTitle = uiState.meta?.name.orEmpty(),
                confirmations = uiState.removalConfirmations,
                isPending = uiState.pickerPending || uiState.defaultLibraryTogglePending,
                onConfirm = { viewModel.onEvent(MetaDetailsEvent.OnRemovalConfirmed) },
                onDismiss = { viewModel.onEvent(MetaDetailsEvent.OnRemovalCancelled) }
            )
        }

        val message = uiState.userMessage
        if (!message.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = NuvioTheme.spacing.xl)
                    .background(
                        color = if (uiState.userMessageIsError) {
                            Color(0xFF5A1C1C)
                        } else {
                            NuvioTheme.colors.BackgroundElevated
                        },
                        shape = RoundedCornerShape(10.dp)
                    )
                    .padding(horizontal = 18.dp, vertical = 10.dp)
            ) {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = NuvioTheme.colors.TextPrimary
                )
            }
        }

        if (uiState.isTrailerPlaying && uiState.showTrailerControls) {
            // This surface exists only to capture remote keys (back/play/pause/seek) while the
            // trailer is playing, so it has no visible label of its own to announce.
            val trailerControlsDescription = stringResource(R.string.cd_trailer_controls)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .focusRequester(trailerControllerFocusRequester)
                    .focusable()
                    .semantics { contentDescription = trailerControlsDescription }
            )
        }

        TrailerSeekOverlayHost(
            visible = uiState.isTrailerPlaying && uiState.showTrailerControls && trailerSeekOverlayVisible,
            overlayState = trailerSeekOverlayState,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }

    LaunchedEffect(trailerSeekOverlayVisible, uiState.isTrailerPlaying, uiState.showTrailerControls, trailerSeekToken) {
        if (trailerSeekOverlayVisible && uiState.isTrailerPlaying && uiState.showTrailerControls) {
            delay(3000)
            trailerSeekOverlayVisible = false
        }
    }

    LaunchedEffect(uiState.isTrailerPlaying, uiState.showTrailerControls) {
        if (!uiState.isTrailerPlaying || !uiState.showTrailerControls) {
            trailerSeekOverlayVisible = false
        }
    }

    val posterOptionsState by viewModel.posterOptions.state.collectAsStateWithLifecycle()
    com.nuvio.tv.ui.components.posteroptions.PosterOptionsHost(
        state = posterOptionsState,
        controller = viewModel.posterOptions,
        onNavigateToDetail = { id, type, addonBaseUrl ->
            onNavigateToDetail(id, type, addonBaseUrl.takeIf { it.isNotBlank() })
        }
    )
}

@Composable
private fun PlaybackHandoffBackdrop(backdropUrl: String?) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        if (!backdropUrl.isNullOrBlank()) {
            val context = LocalContext.current
            val density = LocalDensity.current
            val configuration = LocalConfiguration.current
            val widthPx = remember(configuration, density) {
                with(density) { configuration.screenWidthDp.dp.roundToPx() }
            }
            val heightPx = remember(configuration, density) {
                with(density) { configuration.screenHeightDp.dp.roundToPx() }
            }
            val request = remember(context, backdropUrl, widthPx, heightPx) {
                ImageRequest.Builder(context)
                    .data(backdropUrl)
                    .crossfade(false)
                    .size(width = widthPx, height = heightPx)
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopEnd
            )
        }
    }
}
