package com.nuvio.tv.ui.screens.cast

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.nuvio.tv.ui.theme.pageBackground
import com.nuvio.tv.R
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.domain.model.PersonDetail
import com.nuvio.tv.ui.components.ErrorState
import com.nuvio.tv.ui.components.LoadingIndicator
import com.nuvio.tv.ui.components.posteroptions.PosterOptionsHost
import com.nuvio.tv.ui.screens.detail.PosterTile
import com.nuvio.tv.ui.screens.detail.SectionTitle
import com.nuvio.tv.ui.screens.detail.VyroPill
import com.nuvio.tv.ui.screens.detail.rememberFocusMemory
import com.nuvio.tv.ui.screens.detail.requestFocusAfterFrames
import com.nuvio.tv.ui.theme.NuvioTheme
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun CastDetailScreen(
    viewModel: CastDetailViewModel = hiltViewModel(),
    onBackPress: () -> Unit,
    onNavigateToDetail: (itemId: String, itemType: String, addonBaseUrl: String?) -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    BackHandler(onBack = onBackPress)

    Box(Modifier.fillMaxSize().pageBackground()) {
        when (val state = uiState) {
            CastDetailUiState.Loading -> LoadingIndicator(Modifier.align(Alignment.Center))
            is CastDetailUiState.Error -> ErrorState(message = state.message, onRetry = viewModel::retry)
            is CastDetailUiState.Success -> PersonPage(
                person = state.personDetail,
                onBackPress = onBackPress,
                onTitle = { onNavigateToDetail(it.id, it.apiType, null) },
                onTitleLongPress = { viewModel.posterOptions.show(it, null) }
            )
        }
    }

    val posterOptionsState by viewModel.posterOptions.state.collectAsStateWithLifecycle()
    PosterOptionsHost(
        state = posterOptionsState,
        controller = viewModel.posterOptions,
        onNavigateToDetail = { id, type, addonBaseUrl ->
            onNavigateToDetail(id, type, addonBaseUrl.takeIf { it.isNotBlank() })
        }
    )
}

@Composable
private fun PersonPage(
    person: PersonDetail,
    onBackPress: () -> Unit,
    onTitle: (MetaPreview) -> Unit,
    onTitleLongPress: (MetaPreview) -> Unit
) {
    val known = (person.movieCredits + person.tvCredits).sortedByDescending { it.voteCount }
    val focus = rememberFocusMemory("person-${person.tmdbId}", if (known.isEmpty()) "back" else "known-0")
    LaunchedEffect(person.tmdbId) {
        if (!focus.requester(focus.last).requestFocusAfterFrames()) focus.requester("back").requestFocusAfterFrames()
    }

    Row(
        Modifier.fillMaxSize().padding(start = 40.dp, end = 40.dp, top = 32.dp),
        horizontalArrangement = Arrangement.spacedBy(35.dp)
    ) {
        Column(Modifier.width(210.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            AsyncImage(
                person.profilePhoto,
                contentDescription = person.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .width(210.dp)
                    .height(280.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(NuvioTheme.colors.BackgroundElevated)
            )
            VyroPill(
                onClick = onBackPress,
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                label = stringResource(R.string.action_back),
                modifier = focus.track("back")
            )
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
            Text(person.name, fontSize = 40.sp, fontWeight = FontWeight.Bold, color = NuvioTheme.colors.TextPrimary)
            val born = personDates(person)
            Text(
                listOfNotNull(person.knownFor, born, person.placeOfBirth).joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                color = NuvioTheme.colors.TextSecondary,
                modifier = Modifier.padding(top = 4.dp, bottom = 12.dp)
            )
            person.biography?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = NuvioTheme.colors.TextPrimary,
                    maxLines = 7,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
            }
            if (known.isNotEmpty()) {
                SectionTitle(stringResource(R.string.detail_known_for))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(11.dp), contentPadding = PaddingValues(4.dp)) {
                    itemsIndexed(known) { index, title ->
                        PosterTile(
                            title,
                            onClick = { onTitle(title) },
                            onLongClick = { onTitleLongPress(title) },
                            modifier = focus.track("known-$index")
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun personDates(person: PersonDetail): String? {
    fun format(raw: String): String = runCatching {
        LocalDate.parse(raw).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG))
    }.getOrDefault(raw)
    val birthday = person.birthday?.let(::format) ?: return null
    val deathday = person.deathday?.let(::format)
    return if (deathday == null) {
        stringResource(R.string.cast_detail_born, birthday)
    } else {
        stringResource(R.string.cast_detail_born_died, birthday, deathday)
    }
}
