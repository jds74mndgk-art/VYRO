package com.nuvio.tv.ui.screens.settings

import android.content.Context
import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nuvio.tv.R
import com.nuvio.tv.core.logging.Log
import com.nuvio.tv.core.profile.ProfileManager
import com.nuvio.tv.core.qr.QrCodeGenerator
import com.nuvio.tv.core.server.AioStreamsLinkServer
import com.nuvio.tv.core.server.DeviceIpAddress
import com.nuvio.tv.data.aiostreams.AioStreamsConnection
import com.nuvio.tv.data.aiostreams.AioStreamsLinkResult
import com.nuvio.tv.ui.screens.addon.AddonManagementAccess
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.GeneralSecurityException
import java.security.ProviderException
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

internal data class AioStreamsUiState(
    val linkedName: String? = null,
    /** Only the host: the rest of the address is secret. */
    val linkedHost: String? = null,
    val isInsecure: Boolean = false,
    val isReadOnly: Boolean = false,
    val url: String = "",
    val isBusy: Boolean = false,
    val message: String? = null,
    val isError: Boolean = false,
    val phoneUrl: String? = null,
    val phoneQr: Bitmap? = null
)

@HiltViewModel
internal class AioStreamsSettingsViewModel @Inject constructor(
    private val connection: AioStreamsConnection,
    profileManager: ProfileManager,
    @ApplicationContext private val context: Context
) : ViewModel() {
    private val _uiState = MutableStateFlow(
        AioStreamsUiState(isReadOnly = AddonManagementAccess.isReadOnly(profileManager.activeProfile))
    )
    val uiState: StateFlow<AioStreamsUiState> = _uiState.asStateFlow()
    private var server: AioStreamsLinkServer? = null

    init {
        viewModelScope.launch {
            connection.linked.collect { addon ->
                val address = addon?.baseUrl?.toHttpUrlOrNull()
                _uiState.update {
                    it.copy(linkedName = addon?.displayName, linkedHost = address?.host, isInsecure = address?.isHttps == false)
                }
            }
        }
    }

    fun onUrlChange(url: String) = _uiState.update { it.copy(url = url, message = null) }

    fun linkTypedUrl() {
        val url = _uiState.value.url
        if (_uiState.value.isBusy || url.isBlank()) return
        viewModelScope.launch {
            if (link(url).ok) _uiState.update { it.copy(url = "") }
        }
    }

    fun unlink() {
        viewModelScope.launch {
            connection.unlink()
            _uiState.update { it.copy(message = context.getString(R.string.aiostreams_unlinked), isError = false) }
        }
    }

    fun showPhoneCode() {
        if (server != null || _uiState.value.isReadOnly) return
        viewModelScope.launch {
            val started = withContext(Dispatchers.IO) { startServer() }
            if (started == null) {
                _uiState.update { it.copy(message = context.getString(R.string.error_network_required), isError = true) }
            } else {
                _uiState.update { it.copy(phoneUrl = started.first, phoneQr = started.second, message = null) }
            }
        }
    }

    fun hidePhoneCode() {
        server?.stop()
        server = null
        _uiState.update { it.copy(phoneUrl = null, phoneQr = null) }
    }

    override fun onCleared() {
        server?.stop()
    }

    private fun startServer(): Pair<String, Bitmap>? {
        val ip = DeviceIpAddress.get(context) ?: return null
        val page = AioStreamsLinkServer.page(
            title = context.getString(R.string.aiostreams_web_title),
            hint = context.getString(R.string.aiostreams_web_hint),
            button = context.getString(R.string.aiostreams_web_button),
            sending = context.getString(R.string.aiostreams_linking),
            failed = context.getString(R.string.aiostreams_web_failed)
        )
        // Runs on a thread of the server, so the phone gets the outcome as its answer.
        val started = AioStreamsLinkServer.start(page) { url -> runBlocking { link(url) } } ?: return null
        server = started
        val address = "http://$ip:${started.listeningPort}${started.path}"
        return address to QrCodeGenerator.generate(address)
    }

    private suspend fun link(url: String): AioStreamsLinkServer.Reply {
        _uiState.update { it.copy(isBusy = true, message = null) }
        val reply = try {
            val result = connection.link(url)
            AioStreamsLinkServer.Reply(result is AioStreamsLinkResult.Linked, result.message())
        } catch (e: GeneralSecurityException) {
            storageFailure(e)
        } catch (e: ProviderException) {
            storageFailure(e)
        }
        _uiState.update { it.copy(isBusy = false, message = reply.message, isError = !reply.ok) }
        return reply
    }

    private fun storageFailure(e: Exception): AioStreamsLinkServer.Reply {
        Log.e("AioStreamsSettings", "Could not encrypt the address", e)
        return AioStreamsLinkServer.Reply(false, context.getString(R.string.aiostreams_error_save))
    }

    private fun AioStreamsLinkResult.message(): String = when (this) {
        is AioStreamsLinkResult.Linked -> context.getString(R.string.aiostreams_result_linked, name)
        AioStreamsLinkResult.InvalidUrl -> context.getString(R.string.aiostreams_error_invalid)
        AioStreamsLinkResult.ConfigurePage -> context.getString(R.string.aiostreams_error_configure_page)
        AioStreamsLinkResult.NotConfigured -> context.getString(R.string.aiostreams_error_not_configured)
        AioStreamsLinkResult.NoStreams -> context.getString(R.string.aiostreams_error_no_streams)
        AioStreamsLinkResult.BadCertificate -> context.getString(R.string.aiostreams_error_certificate)
        is AioStreamsLinkResult.Rejected -> context.getString(R.string.aiostreams_error_rejected, code)
        AioStreamsLinkResult.Unreachable -> context.getString(R.string.aiostreams_error_unreachable)
    }
}
