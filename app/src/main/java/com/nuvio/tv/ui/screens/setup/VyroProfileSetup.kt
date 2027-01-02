@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.nuvio.tv.ui.screens.setup

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.nuvio.tv.R
import com.nuvio.tv.core.profile.ProfileManager
import com.nuvio.tv.data.profile.VyroAvatar
import com.nuvio.tv.data.profile.VyroAvatars
import com.nuvio.tv.ui.theme.NuvioTheme
import com.nuvio.tv.ui.theme.pageBackground
import androidx.compose.foundation.Image
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
internal class VyroProfileSetupViewModel @Inject constructor(
    private val profileManager: ProfileManager
) : ViewModel() {
    private var saving = false

    /** Gives the default profile its name and picture. An empty name keeps the default one. */
    fun save(name: String, avatar: VyroAvatar, onDone: () -> Unit) {
        if (saving) return
        saving = true
        viewModelScope.launch {
            profileManager.activeProfile?.let { profile ->
                profileManager.updateProfile(
                    profile.copy(
                        name = name.trim().ifEmpty { profile.name },
                        avatarColorHex = avatar.colorHex,
                        avatarId = avatar.id
                    )
                )
            }
            onDone()
        }
    }
}

/** "Maak je profiel": the second and last screen of the first start. */
@Composable
internal fun VyroProfileSetupScreen(onDone: () -> Unit, viewModel: VyroProfileSetupViewModel = hiltViewModel()) {
    var name by rememberSaveable { mutableStateOf("") }
    var selectedKey by rememberSaveable { mutableStateOf(VyroAvatars.first().key) }
    val selected = VyroAvatars.first { it.key == selectedKey }
    val firstAvatarFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) { runCatching { firstAvatarFocus.requestFocus() } }

    Row(
        modifier = Modifier.fillMaxSize().pageBackground().padding(horizontal = 56.dp, vertical = 40.dp),
        horizontalArrangement = Arrangement.spacedBy(48.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.width(260.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Text(
                text = stringResource(R.string.profile_setup_title),
                style = MaterialTheme.typography.headlineMedium,
                color = NuvioTheme.colors.TextPrimary,
                textAlign = TextAlign.Center
            )
            Image(
                painter = painterResource(selected.imageRes),
                contentDescription = stringResource(selected.nameRes),
                modifier = Modifier
                    .size(160.dp)
                    .border(3.dp, NuvioTheme.colors.TextPrimary, CircleShape)
                    .padding(3.dp)
                    .clip(CircleShape)
            )
            NameField(name = name, onNameChange = { name = it.take(MAX_NAME_LENGTH) })
            Button(onClick = { viewModel.save(name, selected, onDone) }) {
                Text(stringResource(R.string.profile_setup_done))
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            VyroAvatars.groupBy { it.category }.forEach { (category, avatars) ->
                Text(
                    text = stringResource(categoryTitle(category)),
                    style = MaterialTheme.typography.titleSmall,
                    color = NuvioTheme.colors.TextSecondary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    avatars.forEach { avatar ->
                        AvatarChoice(
                            avatar = avatar,
                            selected = avatar.key == selectedKey,
                            onClick = { selectedKey = avatar.key },
                            modifier = if (avatar == VyroAvatars.first()) {
                                Modifier.focusRequester(firstAvatarFocus)
                            } else {
                                Modifier
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AvatarChoice(avatar: VyroAvatar, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val ring = NuvioTheme.colors.TextPrimary
    Surface(
        onClick = onClick,
        modifier = modifier.size(68.dp),
        shape = ClickableSurfaceDefaults.shape(CircleShape),
        border = ClickableSurfaceDefaults.border(
            border = if (selected) Border(BorderStroke(2.dp, ring.copy(alpha = 0.6f)), shape = CircleShape) else Border.None,
            focusedBorder = Border(BorderStroke(3.dp, ring), shape = CircleShape)
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.15f)
    ) {
        Image(
            painter = painterResource(avatar.imageRes),
            contentDescription = stringResource(avatar.nameRes),
            modifier = Modifier.fillMaxSize()
        )
    }
}

/** Select opens the keyboard; until then the d-pad just passes over the field. */
@Composable
private fun NameField(name: String, onNameChange: (String) -> Unit) {
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    var focused by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    val style = MaterialTheme.typography.titleMedium.copy(color = NuvioTheme.colors.TextPrimary, textAlign = TextAlign.Center)

    LaunchedEffect(editing) {
        if (editing) {
            withFrameNanos { }
            keyboard?.show()
        }
    }

    BasicTextField(
        value = name,
        onValueChange = onNameChange,
        readOnly = !editing,
        singleLine = true,
        textStyle = style,
        cursorBrush = SolidColor(NuvioTheme.colors.TextPrimary),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = {
            editing = false
            keyboard?.hide()
            focusManager.moveFocus(FocusDirection.Down)
        }),
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged {
                focused = it.isFocused
                if (!it.isFocused) editing = false
            }
            .onPreviewKeyEvent { event ->
                val down = event.type == KeyEventType.KeyDown
                when (event.key) {
                    Key.DirectionCenter, Key.Enter -> if (editing) false else {
                        if (!down) editing = true
                        true
                    }
                    Key.DirectionUp -> down && focusManager.moveFocus(FocusDirection.Up)
                    Key.DirectionDown -> down && focusManager.moveFocus(FocusDirection.Down)
                    else -> false
                }
            }
            .border(
                if (focused) 3.dp else 1.dp,
                if (focused) NuvioTheme.colors.TextPrimary else NuvioTheme.colors.TextSecondary,
                RoundedCornerShape(12.dp)
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        decorationBox = { field ->
            if (name.isEmpty()) {
                Text(
                    text = stringResource(R.string.profile_setup_name),
                    style = style.copy(color = NuvioTheme.colors.TextSecondary),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            field()
        }
    )
}

private fun categoryTitle(category: String): Int = when (category) {
    "animals" -> R.string.profile_avatar_category_animals
    "creatures" -> R.string.profile_avatar_category_creatures
    else -> R.string.profile_avatar_category_movienight
}

private const val MAX_NAME_LENGTH = 20
