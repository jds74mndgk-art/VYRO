@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.nuvio.tv.ui.screens.setup

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.Button
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.nuvio.tv.R
import com.nuvio.tv.core.logging.Log
import com.nuvio.tv.core.qr.QrCodeGenerator
import com.nuvio.tv.core.server.AioStreamsLinkServer
import com.nuvio.tv.core.server.DeviceIpAddress
import com.nuvio.tv.data.aiostreams.AioStreamsConnection
import com.nuvio.tv.data.aiostreams.AioStreamsLinkResult
import com.nuvio.tv.data.remote.api.TmdbApi
import com.nuvio.tv.data.tmdb.TmdbKey
import com.nuvio.tv.data.tmdb.TmdbKeyStore
import com.nuvio.tv.ui.components.BrandWordmark
import com.nuvio.tv.ui.screens.addon.QrCodeOverlay
import com.nuvio.tv.ui.screens.settings.message
import com.nuvio.tv.ui.theme.NuvioTheme
import com.nuvio.tv.ui.theme.pageBackground
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.ProviderException
import javax.inject.Inject

internal data class VyroSetupState(
    val aioLinked: Boolean = false,
    val hasTmdbKey: Boolean = false,
    val phoneUrl: String? = null,
    val phoneQr: Bitmap? = null,
    val status: String? = null,
    val noNetwork: Boolean = false
)

/** The phone page that fills in the AIOStreams address and the TMDB key. Neither is ever shown again. */
@HiltViewModel
internal class VyroSetupViewModel @Inject constructor(
    private val connection: AioStreamsConnection,
    private val keys: TmdbKeyStore,
    private val tmdb: TmdbApi,
    @ApplicationContext private val context: Context
) : ViewModel() {
    private val _uiState = MutableStateFlow(VyroSetupState())
    val uiState: StateFlow<VyroSetupState> = _uiState.asStateFlow()
    private var server: AioStreamsLinkServer? = null
    private var starting = false

    init {
        viewModelScope.launch {
            connection.linked.collect { addon -> _uiState.update { it.copy(aioLinked = addon != null) } }
        }
        viewModelScope.launch {
            TmdbKey.changes.collect { _uiState.update { it.copy(hasTmdbKey = TmdbKey.value.isNotBlank()) } }
        }
    }

    fun showPhoneCode() {
        if (server != null || starting) return
        starting = true
        viewModelScope.launch {
            val started = withContext(Dispatchers.IO) { startServer() }
            starting = false
            _uiState.update {
                it.copy(phoneUrl = started?.first, phoneQr = started?.second, noNetwork = started == null, status = null)
            }
        }
    }

    fun hidePhoneCode() {
        server?.stop()
        server = null
        _uiState.update { it.copy(phoneUrl = null, phoneQr = null, status = null) }
    }

    override fun onCleared() {
        server?.stop()
    }

    private fun startServer(): Pair<String, Bitmap>? {
        val ip = DeviceIpAddress.get(context) ?: return null
        val page = AioStreamsLinkServer.setupPage(
            title = context.getString(R.string.setup_web_title),
            hint = context.getString(R.string.setup_web_hint),
            button = context.getString(R.string.aiostreams_web_button),
            sending = context.getString(R.string.setup_busy),
            failed = context.getString(R.string.aiostreams_web_failed),
            addressLabel = context.getString(R.string.setup_address_label),
            keyLabel = context.getString(R.string.setup_key_label)
        )
        // Runs on a thread of the server, so the phone gets the outcome as its answer.
        val started = AioStreamsLinkServer.start(page) { body -> runBlocking { submit(body) } } ?: return null
        server = started
        val address = "http://$ip:${started.listeningPort}${started.path}"
        return address to QrCodeGenerator.generate(address)
    }

    private suspend fun submit(body: String): AioStreamsLinkServer.Reply {
        val address = body.substringBefore('\n').trim()
        val key = body.substringAfter('\n', "").trim()
        if (address.isEmpty() && key.isEmpty()) {
            return AioStreamsLinkServer.Reply(false, context.getString(R.string.setup_nothing))
        }
        _uiState.update { it.copy(status = context.getString(R.string.setup_busy)) }
        val replies = listOfNotNull(
            address.takeIf(String::isNotEmpty)?.let { link(it) },
            key.takeIf(String::isNotEmpty)?.let { saveKey(it) }
        )
        val message = replies.joinToString("\n") { it.message }
        _uiState.update { it.copy(status = message) }
        return AioStreamsLinkServer.Reply(replies.all { it.ok }, message)
    }

    private suspend fun link(address: String): AioStreamsLinkServer.Reply = try {
        val result = connection.link(address)
        AioStreamsLinkServer.Reply(result is AioStreamsLinkResult.Linked, result.message(context))
    } catch (e: GeneralSecurityException) {
        storageFailure(e)
    } catch (e: ProviderException) {
        storageFailure(e)
    }

    /** Asks TMDB for one film first, so a mistyped key never replaces a working one. */
    private suspend fun saveKey(key: String): AioStreamsLinkServer.Reply {
        val response = try {
            tmdb.getMovieDetails(CHECK_FILM_ID, key)
        } catch (e: IOException) {
            return AioStreamsLinkServer.Reply(false, context.getString(R.string.setup_key_unreachable))
        }
        if (!response.isSuccessful) {
            val text = if (response.code() == 401) R.string.setup_key_wrong else R.string.setup_key_unreachable
            return AioStreamsLinkServer.Reply(false, context.getString(text))
        }
        return try {
            keys.save(key)
            AioStreamsLinkServer.Reply(true, context.getString(R.string.setup_key_saved))
        } catch (e: GeneralSecurityException) {
            storageFailure(e)
        } catch (e: ProviderException) {
            storageFailure(e)
        }
    }

    private fun storageFailure(e: Exception): AioStreamsLinkServer.Reply {
        // Only the class: nothing typed on the phone may reach the log.
        Log.e("VyroSetup", "Could not save: ${e.javaClass.simpleName}")
        return AioStreamsLinkServer.Reply(false, context.getString(R.string.aiostreams_error_save))
    }

    private companion object {
        const val CHECK_FILM_ID = 550
    }
}

/** The one screen of the first start. */
@Composable
internal fun VyroWelcomeScreen(onDone: () -> Unit, viewModel: VyroSetupViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val buttonFocus = remember { FocusRequester() }
    val complete = state.aioLinked && state.hasTmdbKey

    DisposableEffect(Unit) {
        viewModel.showPhoneCode()
        onDispose(viewModel::hidePhoneCode)
    }
    LaunchedEffect(Unit) { runCatching { buttonFocus.requestFocus() } }

    Row(
        modifier = Modifier.fillMaxSize().pageBackground().padding(horizontal = 72.dp, vertical = 48.dp),
        horizontalArrangement = Arrangement.spacedBy(64.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            BrandWordmark(modifier = Modifier.height(44.dp))
            Text(
                text = stringResource(R.string.welcome_title),
                style = MaterialTheme.typography.headlineLarge,
                color = NuvioTheme.colors.TextPrimary
            )
            Text(
                text = stringResource(R.string.welcome_subtitle),
                style = MaterialTheme.typography.bodyLarge,
                color = NuvioTheme.colors.TextSecondary
            )
            SetupStep(stringResource(R.string.setup_address_label), state.aioLinked)
            SetupStep(stringResource(R.string.setup_key_label), state.hasTmdbKey)
            state.status?.let {
                Text(text = it, style = MaterialTheme.typography.bodyMedium, color = NuvioTheme.colors.TextPrimary)
            }
            Button(onClick = onDone, modifier = Modifier.focusRequester(buttonFocus)) {
                Text(stringResource(if (complete) R.string.welcome_start else R.string.welcome_later))
            }
        }
        Column(
            modifier = Modifier.width(280.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            state.phoneQr?.let { qr ->
                Box(Modifier.background(Color.White, RoundedCornerShape(16.dp)).padding(16.dp)) {
                    Image(bitmap = qr.asImageBitmap(), contentDescription = null, modifier = Modifier.size(220.dp))
                }
            }
            val below = state.phoneUrl ?: if (state.noNetwork) stringResource(R.string.error_network_required) else null
            below?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = NuvioTheme.colors.TextSecondary,
                    textAlign = TextAlign.Center
                )
            }
            if (state.noNetwork) {
                Button(onClick = viewModel::showPhoneCode) { Text(stringResource(R.string.action_retry)) }
            }
        }
    }
}

@Composable
private fun SetupStep(label: String, done: Boolean) {
    Text(
        text = (if (done) "✓  " else "○  ") + label,
        style = MaterialTheme.typography.titleMedium,
        color = if (done) NuvioTheme.colors.TextPrimary else NuvioTheme.colors.TextSecondary
    )
}

/** The same phone page as a dialog, opened from settings. */
@Composable
internal fun VyroSetupDialog(viewModel: VyroSetupViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    DisposableEffect(Unit) { onDispose(viewModel::hidePhoneCode) }
    val phoneUrl = state.phoneUrl ?: return
    Dialog(
        onDismissRequest = viewModel::hidePhoneCode,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        QrCodeOverlay(
            qrBitmap = state.phoneQr,
            serverUrl = phoneUrl,
            instruction = stringResource(R.string.aiostreams_phone_instruction),
            onClose = viewModel::hidePhoneCode,
            status = state.status
        )
    }
}
