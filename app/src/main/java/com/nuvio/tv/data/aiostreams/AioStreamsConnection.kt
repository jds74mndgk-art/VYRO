package com.nuvio.tv.data.aiostreams

import com.nuvio.tv.core.network.NetworkResult
import com.nuvio.tv.data.local.AddonPreferences
import com.nuvio.tv.domain.model.Addon
import com.nuvio.tv.domain.repository.AddonRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

sealed interface AioStreamsLinkResult {
    data class Linked(val name: String) : AioStreamsLinkResult
    data object InvalidUrl : AioStreamsLinkResult
    data object ConfigurePage : AioStreamsLinkResult
    data object NotConfigured : AioStreamsLinkResult
    data object NoStreams : AioStreamsLinkResult
    data object BadCertificate : AioStreamsLinkResult
    data class Rejected(val code: Int) : AioStreamsLinkResult
    data object Unreachable : AioStreamsLinkResult
}

/** The one AIOStreams server VYRO gets its streams from. */
@Singleton
class AioStreamsConnection @Inject constructor(
    private val addonRepository: AddonRepository,
    private val preferences: AddonPreferences
) {
    private val linkLock = Mutex()

    val linked: Flow<Addon?> =
        combine(addonRepository.getInstalledAddons(), preferences.aioStreamsUrl) { addons, url ->
            addons.firstOrNull { it.baseUrl == url } ?: addons.firstOrNull(Addon::looksLikeAioStreams)
        }

    /** Checks the manifest first: an address that does not work never replaces a working one. */
    suspend fun link(input: String): AioStreamsLinkResult = linkLock.withLock {
        val baseUrl = when (val url = AioStreamsUrl.parse(input)) {
            is AioStreamsUrl.Valid -> url.baseUrl
            AioStreamsUrl.Invalid -> return AioStreamsLinkResult.InvalidUrl
            AioStreamsUrl.ConfigurePage -> return AioStreamsLinkResult.ConfigurePage
        }
        val addon = when (val result = addonRepository.fetchAddon(baseUrl)) {
            is NetworkResult.Success -> result.data
            is NetworkResult.Error -> return result.toLinkResult()
            NetworkResult.Loading -> return AioStreamsLinkResult.Unreachable
        }
        if (addon.behaviorHints?.configurationRequired == true) return AioStreamsLinkResult.NotConfigured
        if (addon.resources.none { it.name == "stream" }) return AioStreamsLinkResult.NoStreams

        val previous = linked.first()
        addonRepository.addAddon(addon.baseUrl)
        preferences.setAioStreamsUrl(addon.baseUrl)
        if (previous != null && previous.baseUrl != addon.baseUrl) addonRepository.removeAddon(previous.baseUrl)
        AioStreamsLinkResult.Linked(addon.displayName)
    }

    suspend fun unlink() = linkLock.withLock {
        linked.first()?.let { addonRepository.removeAddon(it.baseUrl) }
        preferences.setAioStreamsUrl(null)
    }

    private fun NetworkResult.Error.toLinkResult(): AioStreamsLinkResult {
        val status = code
        return when {
            status != null -> AioStreamsLinkResult.Rejected(status)
            CERTIFICATE_ERRORS.any { message.contains(it, ignoreCase = true) } -> AioStreamsLinkResult.BadCertificate
            else -> AioStreamsLinkResult.Unreachable
        }
    }

    private companion object {
        val CERTIFICATE_ERRORS = listOf("trust anchor", "certpath", "certificate", "not verified")
    }
}
