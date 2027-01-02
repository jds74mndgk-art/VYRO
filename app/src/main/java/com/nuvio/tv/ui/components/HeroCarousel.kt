package com.nuvio.tv.ui.components

import com.nuvio.tv.ui.theme.accentBrush
import com.nuvio.tv.R
import androidx.tv.material3.Icon
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.Card
import androidx.tv.material3.Border
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.BorderStroke

import com.nuvio.tv.ui.theme.NuvioTheme

import android.graphics.ColorSpace
import android.os.Build
import android.os.SystemClock
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.nuvio.tv.ui.util.StableList
import com.nuvio.tv.ui.util.recompositionHighlighter
import coil3.compose.AsyncImage
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.colorSpace
import coil3.request.crossfade
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.ui.screens.home.HERO_BACKDROP_HOLD_MS
import com.nuvio.tv.ui.screens.home.HeroBackdropSlotController
import com.nuvio.tv.ui.screens.home.HeroBackdropSlots
import com.nuvio.tv.ui.screens.home.heroBackdropFadeSpec
import com.nuvio.tv.ui.util.contentTextDirection
import com.nuvio.tv.ui.util.formatHeroRuntime
import com.nuvio.tv.ui.util.LocalRecompositionHighlighterEnabled
import com.nuvio.tv.ui.util.localizedContentType
import com.nuvio.tv.ui.util.localizedGenreLabel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.runtime.snapshotFlow

private const val AUTO_ADVANCE_INTERVAL_MS = 10000L
private const val HERO_PRELOAD_DELAY_MS = 2000L
private val YEAR_REGEX = Regex("""\b\d{4}\b""")

internal fun resolveHeroActiveIndex(activeIndex: Int, itemCount: Int): Int {
    if (itemCount <= 0) return -1
    return activeIndex.coerceIn(0, itemCount - 1)
}

internal fun resolveHeroNextIndex(activeIndex: Int, itemCount: Int, delta: Int): Int? {
    val current = resolveHeroActiveIndex(activeIndex, itemCount)
    if (current < 0) return null
    val target = current + delta
    return target.takeIf { it in 0 until itemCount }
}

private val HERO_HEIGHT = 380.dp
private val HERO_INFO_HEIGHT = 180.dp
private const val HERO_INFO_WIDTH_FRACTION = 0.5f

/**
 * The featured titles on top of the homepage. Left and right on the buttons browse the titles,
 * and they also rotate by themselves. Left on the first title leaves the carousel.
 */
@OptIn(ExperimentalTvMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
fun HeroCarousel(
    items: StableList<MetaPreview>,
    onItemClick: (MetaPreview) -> Unit,
    onPlayClick: (MetaPreview) -> Unit = onItemClick,
    onItemFocus: (MetaPreview) -> Unit = {},
    onActiveItemChanged: (MetaPreview) -> Unit = {},
    onFocusChanged: (Boolean) -> Unit = {},
    focusRequester: FocusRequester? = null,
    showImdbRatings: Boolean = true,
    showBackdrop: Boolean = true,
    showRank: Boolean = false,
    fullWidth: Dp = Dp.Unspecified,
    initialActiveIndex: Int = 0,
    mdbListShowOnHero: Boolean = false,
    mdbListRatingOrder: List<String> = com.nuvio.tv.domain.model.MDBListSettings.DEFAULT_RATING_ORDER,
    descriptionAutoScrollEnabled: Boolean = false,
    modifier: Modifier = Modifier
) {
    if (items.isEmpty()) return

    val currentOnItemFocus by rememberUpdatedState(onItemFocus)
    val currentOnActiveItemChanged by rememberUpdatedState(onActiveItemChanged)
    val currentOnFocusChanged by rememberUpdatedState(onFocusChanged)
    var activeIndex by remember { mutableIntStateOf(resolveHeroActiveIndex(initialActiveIndex, items.size)) }
    val safeActiveIndex = resolveHeroActiveIndex(activeIndex, items.size)
    var isFocused by remember { mutableStateOf(false) }
    // Slide whose description is still on its first scroll pass, or -1.
    var descriptionScrollHoldIndex by remember { mutableIntStateOf(-1) }
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val playRequester = remember { FocusRequester() }

    LaunchedEffect(items.size) {
        val coerced = resolveHeroActiveIndex(activeIndex, items.size)
        if (coerced >= 0 && activeIndex != coerced) {
            activeIndex = coerced
        }
    }

    LaunchedEffect(safeActiveIndex, isFocused) {
        if (!isFocused) return@LaunchedEffect
        items.getOrNull(safeActiveIndex)?.let { currentOnItemFocus(it) }
    }

    LaunchedEffect(safeActiveIndex, items) {
        items.getOrNull(safeActiveIndex)?.let { currentOnActiveItemChanged(it) }
    }

    // Auto-advance, focused or not; each slide change restarts the interval.
    LaunchedEffect(safeActiveIndex, items.size) {
        if (items.size <= 1) return@LaunchedEffect
        delay(AUTO_ADVANCE_INTERVAL_MS)
        // Let a long description finish scrolling before the slide is replaced.
        snapshotFlow { descriptionScrollHoldIndex == safeActiveIndex }.first { !it }
        activeIndex = (safeActiveIndex + 1) % items.size
    }

    fun activeItem(): MetaPreview? = items.getOrNull(resolveHeroActiveIndex(activeIndex, items.size))

    Box(
        modifier = modifier
            .then(
                if (fullWidth != Dp.Unspecified)
                    Modifier.requiredWidth(fullWidth)
                else
                    Modifier.fillMaxWidth()
            )
            .height(HERO_HEIGHT)
            .onFocusChanged {
                if (isFocused != it.hasFocus) {
                    isFocused = it.hasFocus
                    currentOnFocusChanged(it.hasFocus)
                }
            }
    ) {
        if (showBackdrop) {
            // The next title's picture is fetched ahead, so the change does not show an empty screen.
            val next = heroBackdropRequest(items[(safeActiveIndex + 1) % items.size].withChosenArtwork(), fullPage = true)
            val context = LocalContext.current
            LaunchedEffect(next) {
                if (items.size <= 1) return@LaunchedEffect
                delay(HERO_PRELOAD_DELAY_MS)
                context.imageLoader.enqueue(next)
            }
            HeroCarouselBackdrop(
                item = items[safeActiveIndex].withChosenArtwork(),
                fullPage = true,
                modifier = Modifier.fillMaxSize()
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = NuvioTheme.spacing.xxxl, bottom = NuvioTheme.spacing.lg)
                .fillMaxWidth(HERO_INFO_WIDTH_FRACTION)
        ) {
            // A fixed height keeps the buttons in place while the titles change.
            Crossfade(
                targetState = safeActiveIndex,
                animationSpec = tween(300),
                label = "heroSlide",
                modifier = Modifier.height(HERO_INFO_HEIGHT)
            ) { index ->
                val item = items.getOrNull(index) ?: return@Crossfade
                HeroCarouselSlide(
                    item = item,
                    rank = null,
                    showImdbRatings = showImdbRatings,
                    mdbListShowOnHero = mdbListShowOnHero,
                    mdbListRatingOrder = mdbListRatingOrder,
                    descriptionAutoScrollEnabled = descriptionAutoScrollEnabled,
                    onDescriptionScrollHoldChanged = { hold ->
                        // A slide can only clear its own hold, so the outgoing slide in the
                        // crossfade can't release the new one, and a slide without a
                        // description never blocks the advance.
                        when {
                            hold -> descriptionScrollHoldIndex = index
                            descriptionScrollHoldIndex == index -> descriptionScrollHoldIndex = -1
                        }
                    }
                )
            }

            Row(
                modifier = Modifier
                    .padding(top = NuvioTheme.spacing.lg)
                    .focusRestorer(playRequester)
                    .focusGroup(),
                horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.md)
            ) {
                HeroButton(
                    label = stringResource(R.string.hero_play),
                    icon = Icons.Default.PlayArrow,
                    primary = true,
                    onClick = { activeItem()?.let(onPlayClick) },
                    modifier = Modifier
                        .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                        .focusRequester(playRequester)
                        .onPreviewKeyEvent { event ->
                            // Towards the start: the previous title. On the first one focus moves on.
                            val back = if (isRtl) Key.DirectionRight else Key.DirectionLeft
                            if (event.type != KeyEventType.KeyDown || event.key != back) {
                                return@onPreviewKeyEvent false
                            }
                            val previous = resolveHeroNextIndex(activeIndex, items.size, delta = -1)
                                ?: return@onPreviewKeyEvent false
                            activeIndex = previous
                            true
                        }
                )
                HeroButton(
                    label = stringResource(R.string.hero_more_info),
                    icon = Icons.Outlined.Info,
                    primary = false,
                    onClick = { activeItem()?.let(onItemClick) },
                    modifier = Modifier.onPreviewKeyEvent { event ->
                        val forward = if (isRtl) Key.DirectionLeft else Key.DirectionRight
                        if (event.type != KeyEventType.KeyDown || event.key != forward) {
                            return@onPreviewKeyEvent false
                        }
                        activeIndex = resolveHeroNextIndex(activeIndex, items.size, delta = 1) ?: 0
                        true
                    }
                )
            }
        }

        // Bottom right: the place in the top list, and where the carousel is.
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = NuvioTheme.spacing.xxl, bottom = NuvioTheme.spacing.xl),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.md)
        ) {
            // The announced series is not part of the ranking, so it takes no number.
            if (showRank && items[safeActiveIndex].notice == null) {
                val type = items[safeActiveIndex].apiType
                val isSeries = type.equals("series", ignoreCase = true) || type.equals("tv", ignoreCase = true)
                Text(
                    text = stringResource(
                        if (isSeries) R.string.hero_rank_series else R.string.hero_rank_movie,
                        safeActiveIndex + 1 - (0 until safeActiveIndex).count { items[it].notice != null }
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier
                        .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                        .padding(horizontal = NuvioTheme.spacing.md, vertical = NuvioTheme.spacing.sm)
                )
            }
            if (items.size > 1) HeroIndicators(count = items.size, active = safeActiveIndex)
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun HeroButton(
    label: String,
    icon: ImageVector,
    primary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(percent = 50)
    val content = if (primary) NuvioTheme.colors.OnSecondary else NuvioTheme.colors.TextPrimary
    val fill = if (primary) {
        Modifier.background(NuvioTheme.palette.accentBrush())
    } else {
        Modifier.background(Color.White.copy(alpha = 0.16f))
    }
    Card(
        onClick = onClick,
        modifier = modifier,
        shape = CardDefaults.shape(shape = shape),
        colors = CardDefaults.colors(containerColor = Color.Transparent, focusedContainerColor = Color.Transparent),
        border = CardDefaults.border(
            focusedBorder = Border(
                border = BorderStroke(2.dp, NuvioTheme.colors.TextPrimary),
                inset = (-3).dp,
                shape = shape
            )
        ),
        scale = CardDefaults.scale(focusedScale = 1.06f)
    ) {
        Row(
            modifier = fill.height(40.dp).padding(horizontal = NuvioTheme.spacing.xl),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.sm)
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = content, modifier = Modifier.size(20.dp))
            Text(text = label, style = MaterialTheme.typography.labelLarge, color = content, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun HeroIndicators(count: Int, active: Int, modifier: Modifier = Modifier) {
    val activeBrush = NuvioTheme.palette.accentBrush()
    val inactive = remember { Color.White.copy(alpha = 0.35f) }
    val shape = remember { RoundedCornerShape(3.dp) }
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.xs)) {
        repeat(count) { index ->
            Box(
                modifier = Modifier
                    .size(width = if (index == active) 22.dp else 12.dp, height = 5.dp)
                    .clip(shape)
                    .then(if (index == active) Modifier.background(activeBrush) else Modifier.background(inactive))
            )
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun HeroCarouselSlide(
    item: MetaPreview,
    rank: Int?,
    showImdbRatings: Boolean,
    mdbListShowOnHero: Boolean = false,
    mdbListRatingOrder: List<String> = com.nuvio.tv.domain.model.MDBListSettings.DEFAULT_RATING_ORDER,
    descriptionAutoScrollEnabled: Boolean = false,
    onDescriptionScrollHoldChanged: (Boolean) -> Unit = {}
) {
    val highlighterEnabled = LocalRecompositionHighlighterEnabled.current
    val context = LocalContext.current
    val density = LocalDensity.current
    val logoRequestWidthPx = remember(density) {
        with(density) { 220.dp.roundToPx() }.coerceAtLeast(1)
    }
    val logoRequestHeightPx = remember(density) { with(density) { 100.dp.roundToPx() }.coerceAtLeast(1) }

    val logoModel = remember(context, item.logo, logoRequestWidthPx, logoRequestHeightPx) {
        item.logo?.let {
            ImageRequest.Builder(context)
                .data(it)
                .crossfade(true)
                .size(width = logoRequestWidthPx, height = logoRequestHeightPx)
                .build()
        }
    }
    var logoLoadFailed by remember(item.logo) { mutableStateOf(false) }
    val showLogo = !item.logo.isNullOrBlank() && !logoLoadFailed
    val contentTypeText = remember(context, item.apiType) {
        localizedContentType(context, item.apiType).takeIf { it.isNotBlank() }
    }
    val primaryGenreText = remember(context, item.genres) {
        item.genres.firstOrNull()
            ?.takeIf { it.isNotBlank() }
            ?.let { localizedGenreLabel(context, it) }
    }
    val runtimeText = remember(item.runtime) { formatHeroRuntime(item.runtime) }
    val releaseYear = remember(item.releaseInfo) {
        item.releaseInfo?.let { releaseInfo ->
            YEAR_REGEX.find(releaseInfo)?.value ?: releaseInfo.split("-").firstOrNull()
        }?.trim()?.takeIf { it.isNotEmpty() }
    }
    val leadingMetaText = remember(contentTypeText, primaryGenreText) {
        listOfNotNull(contentTypeText, primaryGenreText).joinToString(separator = " • ")
    }
    val trailingMetadata = remember(runtimeText, releaseYear) {
        listOfNotNull(runtimeText, releaseYear)
    }
    val ageRatingBadge = remember(item.ageRating) { heroAgeRatingBadgeText(item.ageRating) }
    val statusBadge = rememberHeroStatusBadgeText(
        status = item.status,
        isSeries = item.apiType.equals("series", ignoreCase = true) || item.apiType.equals("tv", ignoreCase = true)
    )
    val ratingText = remember(item.imdbRating, showImdbRatings) {
        item.imdbRating
            ?.takeIf { showImdbRatings }
            ?.let { String.format("%.1f", it) }
    }
    val hasMdbListRatings = mdbListShowOnHero && item.mdbListRatings?.isEmpty() == false
    val hasMetaBadge = ageRatingBadge != null || statusBadge != null
    // As in the Modern hero: MDBList replaces the IMDb entry, and badges pull IMDb into the second row.
    val showImdb = ratingText != null && !hasMdbListRatings
    val showImdbInPrimary = showImdb && !hasMetaBadge

    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(if (highlighterEnabled) Modifier.recompositionHighlighter() else Modifier)
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.sm)
        ) {
            item.notice?.let { notice ->
                Text(
                    text = notice,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = NuvioTheme.palette.accentGradient.last(),
                    maxLines = 2
                )
            }
            if (rank != null) {
                val isSeries = item.apiType.equals("series", ignoreCase = true) || item.apiType.equals("tv", ignoreCase = true)
                Text(
                    text = stringResource(
                        if (isSeries) R.string.hero_rank_series else R.string.hero_rank_movie,
                        rank
                    ).uppercase(),
                    style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 2.sp),
                    fontWeight = FontWeight.ExtraBold,
                    color = NuvioTheme.palette.accentGradient.last(),
                    maxLines = 1
                )
            }
            if (showLogo) {
                AsyncImage(
                    model = logoModel,
                    contentDescription = item.name,
                    onError = { logoLoadFailed = true },
                    modifier = Modifier
                        .height(100.dp)
                        .widthIn(min = 100.dp, max = 220.dp)
                        .fillMaxWidth(),
                    contentScale = ContentScale.Fit,
                    alignment = Alignment.CenterStart
                )
            } else {
                Text(
                    text = item.name.uppercase(),
                    style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.ExtraBold),
                    color = NuvioTheme.colors.TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (leadingMetaText.isNotBlank() || trailingMetadata.isNotEmpty() || showImdbInPrimary) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.sm),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val hasTrailingMeta = trailingMetadata.isNotEmpty() || showImdbInPrimary
                    if (leadingMetaText.isNotBlank()) {
                        Text(
                            text = leadingMetaText,
                            style = MaterialTheme.typography.labelMedium,
                            color = NuvioTheme.colors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = if (hasTrailingMeta) {
                                Modifier.weight(1f, fill = false)
                            } else {
                                Modifier
                            }
                        )
                    }
                    if (hasTrailingMeta) {
                        if (leadingMetaText.isNotBlank()) HeroCarouselMetaDivider()
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.sm)
                        ) {
                            trailingMetadata.forEachIndexed { index, value ->
                                if (index > 0) HeroCarouselMetaDivider()
                                Text(
                                    text = value,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = NuvioTheme.colors.TextSecondary,
                                    maxLines = 1
                                )
                            }
                            if (showImdbInPrimary) {
                                if (trailingMetadata.isNotEmpty()) HeroCarouselMetaDivider()
                                HeroCarouselImdbMeta(ratingText.orEmpty())
                            }
                        }
                    }
                }
            }

            if (hasMetaBadge || hasMdbListRatings) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.sm)
                ) {
                    HeroAgeRatingStatusBadges(
                        ageRatingBadge = ageRatingBadge,
                        statusBadge = statusBadge,
                        textStyle = MaterialTheme.typography.labelMedium,
                        contentColor = NuvioTheme.colors.TextPrimary
                    )
                    if (hasMetaBadge && (showImdb || hasMdbListRatings)) HeroCarouselMetaDivider()
                    if (showImdb) HeroCarouselImdbMeta(ratingText.orEmpty())
                    if (hasMdbListRatings) {
                        MDBListRatingsRow(
                            ratings = item.mdbListRatings!!,
                            order = mdbListRatingOrder,
                            maxItems = 3
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroCarouselImdbMeta(ratingText: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.xs)
    ) {
        ImdbRatingSourceLabel(
            logoModifier = Modifier.size(NuvioTheme.spacing.xl),
            textStyle = MaterialTheme.typography.labelMedium,
            textColor = NuvioTheme.colors.TextSecondary
        )
        Text(
            text = ratingText,
            style = MaterialTheme.typography.labelMedium,
            color = NuvioTheme.colors.TextSecondary,
            maxLines = 1
        )
    }
}

@Composable
private fun HeroCarouselMetaDivider() {
    Box(
        modifier = Modifier
            .size(NuvioTheme.spacing.xs.coerceAtLeast(NuvioTheme.spacing.xxs))
            .clip(RoundedCornerShape(percent = 50))
            .background(NuvioTheme.colors.TextTertiary.copy(alpha = 0.78f))
    )
}

@Composable
internal fun HeroCarouselBackdrop(
    item: MetaPreview,
    fullPage: Boolean,
    modifier: Modifier = Modifier
) {
    val backgroundModel = heroBackdropRequest(item, fullPage)
    val bgColor = NuvioTheme.colors.Background
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    Box(
        modifier = modifier
            .graphicsLayer {
                compositingStrategy = CompositingStrategy.Offscreen
            }
            .drawWithCache {
            val bottomStartFraction = if (fullPage) 0.55f else 0.30f
            val leftEndFraction = if (fullPage) 0.66f else 0.72f
            val bottomStartY = size.height * bottomStartFraction
            val leftEndX = size.width * leftEndFraction
            val bottomGradient = Brush.verticalGradient(
                colorStops = if (fullPage) {
                    arrayOf(
                        0.0f to Color.Transparent,
                        0.4222f to bgColor.copy(alpha = 0.32f),
                        0.7778f to bgColor.copy(alpha = 0.62f),
                        1.0f to bgColor.copy(alpha = 0.78f)
                    )
                } else {
                    arrayOf(
                        0.0f to Color.Transparent,
                        0.4286f to bgColor.copy(alpha = 0.5f),
                        0.7143f to bgColor.copy(alpha = 0.85f),
                        1.0f to bgColor
                    )
                },
                startY = bottomStartY,
                endY = size.height
            )
            val leftGradient = Brush.horizontalGradient(
                colorStops = if (fullPage) {
                    arrayOf(
                        0.0f to bgColor.copy(alpha = 0.98f),
                        0.2424f to bgColor.copy(alpha = 0.88f),
                        0.5152f to bgColor.copy(alpha = 0.56f),
                        0.7879f to bgColor.copy(alpha = 0.20f),
                        1.0f to Color.Transparent
                    )
                } else {
                    arrayOf(
                        0.0f to bgColor.copy(alpha = 0.98f),
                        0.2222f to bgColor.copy(alpha = 0.88f),
                        0.4722f to bgColor.copy(alpha = 0.56f),
                        0.7778f to bgColor.copy(alpha = 0.20f),
                        1.0f to Color.Transparent
                    )
                },
                startX = if (isRtl) size.width else 0f,
                endX = if (isRtl) size.width - leftEndX else leftEndX
            )
            onDrawWithContent {
                drawContent()
                drawRect(
                    brush = bottomGradient,
                    topLeft = Offset(0f, bottomStartY),
                    size = Size(size.width, size.height - bottomStartY)
                )
                drawRect(
                    brush = leftGradient,
                    topLeft = Offset(if (isRtl) size.width - leftEndX else 0f, 0f),
                    size = Size(leftEndX, size.height)
                )
            }
        }
    ) {
        HeroCarouselPicture(backgroundModel)
    }
}

@Composable
private fun HeroCarouselPicture(model: ImageRequest) {
    val slots = remember { HeroBackdropSlotController(initialModel = model) }
    val blend = remember { Animatable(0f) }
    LaunchedEffect(model) {
        val requestedAt = SystemClock.uptimeMillis()
        slots.applyTransition(
            newModel = model,
            currentBlend = { blend.value },
            isTrailerOverlayVisible = { false },
            snapBlend = { target -> blend.snapTo(target) },
            animateBlend = { target ->
                withTimeoutOrNull(HERO_BACKDROP_HOLD_MS) {
                    snapshotFlow { slots.activeModel == null || slots.loadedImageModel == model }.first { it }
                }
                blend.animateTo(targetValue = target, animationSpec = heroBackdropFadeSpec(requestedAt))
            }
        )
    }
    HeroBackdropSlots(slots, Alignment.TopCenter) { slot -> slots.slotAlpha(slot, blend.value) }
}

/** The request for a hero picture, the same for showing it and for fetching it ahead. */
@Composable
private fun heroBackdropRequest(item: MetaPreview, fullPage: Boolean): ImageRequest {
    val context = LocalContext.current
    val density = LocalDensity.current
    val configuration = LocalConfiguration.current
    val requestWidthPx = remember(configuration.screenWidthDp, density) {
        with(density) { configuration.screenWidthDp.dp.roundToPx() }.coerceAtLeast(1)
    }
    val requestHeightPx = remember(configuration.screenHeightDp, density, fullPage) {
        val height = if (fullPage) configuration.screenHeightDp.dp else 400.dp
        with(density) { height.roundToPx() }.coerceAtLeast(1)
    }
    val backdropUrl = item.backdropUrl
    return remember(context, backdropUrl, requestWidthPx, requestHeightPx, fullPage) {
        ImageRequest.Builder(context)
            .data(backdropUrl)
            .crossfade(false)
            .size(width = requestWidthPx, height = requestHeightPx)
            .apply {
                if (fullPage && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    colorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
                }
            }
            .build()
    }
}
