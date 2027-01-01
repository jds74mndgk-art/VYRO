@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.nuvio.tv.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.nuvio.tv.R
import com.nuvio.tv.ui.screens.account.InputField
import com.nuvio.tv.ui.screens.addon.QrCodeOverlay
import com.nuvio.tv.ui.theme.NuvioTheme
import kotlinx.coroutines.delay

@Composable
internal fun AioStreamsSettingsContent(
    initialFocusRequester: FocusRequester,
    viewModel: AioStreamsSettingsViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var confirmUnlink by remember { mutableStateOf(false) }

    DisposableEffect(Unit) { onDispose(viewModel::hidePhoneCode) }
    LaunchedEffect(confirmUnlink) {
        if (confirmUnlink) {
            delay(4_000)
            confirmUnlink = false
        }
    }
    // The phone linked the TV: show the outcome shortly, then close the code.
    LaunchedEffect(state.phoneUrl, state.message, state.isError) {
        if (state.phoneUrl != null && state.message != null && !state.isError) {
            delay(1_500)
            viewModel.hidePhoneCode()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SettingsDetailHeader(
            title = stringResource(R.string.aiostreams_title),
            subtitle = stringResource(R.string.aiostreams_subtitle)
        )
        SettingsGroupCard(modifier = Modifier.fillMaxWidth(), title = stringResource(R.string.aiostreams_status)) {
            val host = state.linkedHost
            InfoText(
                if (host == null) stringResource(R.string.aiostreams_not_linked)
                else stringResource(R.string.aiostreams_linked_to, "${state.linkedName} ($host)")
            )
            if (state.isInsecure) InfoText(stringResource(R.string.aiostreams_insecure), isError = true)
            if (state.isReadOnly) InfoText(stringResource(R.string.aiostreams_read_only))
            val message = if (state.isBusy) stringResource(R.string.aiostreams_linking) else state.message
            if (message != null) {
                InfoText(message, isError = state.isError && !state.isBusy, modifier = Modifier.semantics {
                    liveRegion = LiveRegionMode.Polite
                })
            }
        }
        SettingsGroupCard(modifier = Modifier.fillMaxWidth()) {
            SettingsActionRow(
                title = stringResource(R.string.aiostreams_phone),
                subtitle = stringResource(R.string.aiostreams_phone_subtitle),
                onClick = viewModel::showPhoneCode,
                enabled = !state.isReadOnly,
                leadingIcon = Icons.Default.QrCode2,
                modifier = Modifier.focusRequester(initialFocusRequester)
            )
        }
        if (!state.isReadOnly) {
            SettingsGroupCard(modifier = Modifier.fillMaxWidth(), title = stringResource(R.string.aiostreams_manual)) {
                InputField(
                    value = state.url,
                    onValueChange = viewModel::onUrlChange,
                    placeholder = stringResource(R.string.addon_install_placeholder),
                    keyboardType = KeyboardType.Uri,
                    onImeAction = viewModel::linkTypedUrl,
                    modifier = Modifier.fillMaxWidth()
                )
                SettingsActionRow(
                    title = stringResource(R.string.aiostreams_link),
                    subtitle = null,
                    onClick = viewModel::linkTypedUrl,
                    enabled = state.url.isNotBlank() && !state.isBusy,
                    leadingIcon = Icons.Default.Link
                )
            }
            if (state.linkedHost != null) {
                SettingsGroupCard(modifier = Modifier.fillMaxWidth()) {
                    SettingsActionRow(
                        title = stringResource(
                            if (confirmUnlink) R.string.aiostreams_unlink_confirm else R.string.aiostreams_unlink
                        ),
                        subtitle = stringResource(R.string.aiostreams_unlink_subtitle),
                        onClick = {
                            if (confirmUnlink) viewModel.unlink()
                            confirmUnlink = !confirmUnlink
                        },
                        leadingIcon = Icons.Default.LinkOff
                    )
                }
            }
        }
    }

    state.phoneUrl?.let { phoneUrl ->
        Dialog(
            onDismissRequest = viewModel::hidePhoneCode,
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            QrCodeOverlay(
                qrBitmap = state.phoneQr,
                serverUrl = phoneUrl,
                instruction = stringResource(R.string.aiostreams_phone_instruction),
                onClose = viewModel::hidePhoneCode,
                status = if (state.isBusy) stringResource(R.string.aiostreams_linking) else state.message
            )
        }
    }
}

@Composable
private fun InfoText(text: String, modifier: Modifier = Modifier, isError: Boolean = false) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = if (isError) NuvioTheme.colors.Error else NuvioTheme.colors.TextPrimary,
        modifier = modifier.padding(horizontal = NuvioTheme.spacing.md, vertical = NuvioTheme.spacing.xs)
    )
}
