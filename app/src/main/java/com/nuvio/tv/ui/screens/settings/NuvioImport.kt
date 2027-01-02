package com.nuvio.tv.ui.screens.settings

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.nuvio.tv.R
import com.nuvio.tv.core.logging.Log
import com.nuvio.tv.core.qr.QrCodeGenerator
import com.nuvio.tv.core.server.AioStreamsLinkServer
import com.nuvio.tv.core.server.DeviceIpAddress
import com.nuvio.tv.data.nuvioimport.NuvioImporter
import com.nuvio.tv.ui.screens.addon.QrCodeOverlay
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext

internal data class NuvioImportUiState(
    val phoneUrl: String? = null,
    val phoneQr: Bitmap? = null,
    val status: String? = null
)

@HiltViewModel
internal class NuvioImportViewModel @Inject constructor(
    private val importer: NuvioImporter,
    @ApplicationContext private val context: Context
) : ViewModel() {
    private val _uiState = MutableStateFlow(NuvioImportUiState())
    val uiState: StateFlow<NuvioImportUiState> = _uiState.asStateFlow()
    private var server: AioStreamsLinkServer? = null

    fun showPhoneCode() {
        if (server != null) return
        viewModelScope.launch {
            val started = withContext(Dispatchers.IO) { startServer() }
            _uiState.value = if (started == null) {
                NuvioImportUiState(status = context.getString(R.string.error_network_required))
            } else {
                NuvioImportUiState(phoneUrl = started.first, phoneQr = started.second)
            }
        }
    }

    fun hidePhoneCode() {
        server?.stop()
        server = null
        _uiState.value = NuvioImportUiState()
    }

    override fun onCleared() {
        server?.stop()
    }

    private fun startServer(): Pair<String, Bitmap>? {
        val ip = DeviceIpAddress.get(context) ?: return null
        val page = AioStreamsLinkServer.page(
            title = context.getString(R.string.nuvio_import_title),
            hint = context.getString(R.string.nuvio_import_web_hint),
            button = context.getString(R.string.nuvio_import_web_button),
            sending = context.getString(R.string.nuvio_import_busy),
            failed = context.getString(R.string.aiostreams_web_failed),
            placeholder = context.getString(R.string.nuvio_import_web_placeholder)
        )
        val started = AioStreamsLinkServer.start(page, MAX_PASTE_BYTES) { text -> runBlocking { import(text) } }
            ?: return null
        server = started
        val address = "http://$ip:${started.listeningPort}${started.path}"
        return address to QrCodeGenerator.generate(address)
    }

    private suspend fun import(text: String): AioStreamsLinkServer.Reply {
        _uiState.update { it.copy(status = context.getString(R.string.nuvio_import_busy)) }
        val reply = try {
            val result = importer.import(text)
            if (result.isEmpty) {
                AioStreamsLinkServer.Reply(false, context.getString(R.string.nuvio_import_nothing))
            } else {
                var message = context.getString(
                    R.string.nuvio_import_result, result.added, result.alreadyThere, result.progress
                )
                if (result.incomplete > 0) {
                    message += " " + context.getString(R.string.nuvio_import_result_incomplete, result.incomplete)
                }
                AioStreamsLinkServer.Reply(true, message)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Only the class: the message can hold titles from the pasted list.
            Log.e("NuvioImport", "Import failed: ${e.javaClass.simpleName}")
            AioStreamsLinkServer.Reply(false, context.getString(R.string.nuvio_import_failed))
        }
        _uiState.update { it.copy(status = reply.message) }
        return reply
    }

    private companion object {
        const val MAX_PASTE_BYTES = 512 * 1024L
    }
}

/** The QR code stays up after an import, so the outcome can be read on the TV too. */
@Composable
internal fun NuvioImportDialog(viewModel: NuvioImportViewModel) {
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
            instruction = stringResource(R.string.nuvio_import_instruction),
            onClose = viewModel::hidePhoneCode,
            status = state.status
        )
    }
}
