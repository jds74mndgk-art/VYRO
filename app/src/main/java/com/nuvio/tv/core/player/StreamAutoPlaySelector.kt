package com.nuvio.tv.core.player

import com.nuvio.tv.core.build.AppFeaturePolicy
import com.nuvio.tv.data.local.StreamAutoPlayMode
import com.nuvio.tv.data.local.StreamAutoPlaySource
import com.nuvio.tv.domain.model.AddonStreams
import com.nuvio.tv.domain.model.Stream

object StreamAutoPlaySelector {
    fun orderAddonStreams(
        streams: List<AddonStreams>,
        installedOrder: List<String>,
        firstAddonName: String? = null
    ): List<AddonStreams> {
        if (streams.isEmpty()) return streams
        // The addon being watched goes ahead of every other source.
        if (!firstAddonName.isNullOrBlank()) {
            val (first, rest) = streams.partition { isFromAddon(it, firstAddonName) }
            if (first.isNotEmpty()) return first + orderAddonStreams(rest, installedOrder)
        }

        val addonRankByName = HashMap<String, Int>(installedOrder.size)
        installedOrder.forEachIndexed { index, addonName ->
            if (addonName !in addonRankByName) {
                addonRankByName[addonName] = index
            }
        }

        if (installedOrder.isEmpty()) return streams
        val (addonEntries, otherEntries) = streams.partition { it.addonName in addonRankByName }
        return addonEntries.sortedBy { addonRankByName.getValue(it.addonName) } + otherEntries
    }

    fun isFromAddon(group: AddonStreams, name: String): Boolean =
        group.addonName == name || group.streams.any { it.addonName == name }

    private fun isPlayable(stream: Stream): Boolean {
        // External URL streams (e.g. error pages, web links) are not playable,
        // except nuvio:// links, which open a page inside Nuvio.
        if (stream.isExternal()) return stream.externalUrl?.startsWith("nuvio://", ignoreCase = true) == true
        if (stream.getStreamUrl() != null) return true
        // A YouTube id is resolved to a playable URL on the device when the stream is played.
        // Builds without in-app YouTube playback open the watch page instead, an external link.
        return AppFeaturePolicy.youTubeTrailerPlaybackEnabled && stream.youTubeIdToResolve() != null
    }

    /** Only playable streams are considered, matching the autoplay selector. */
    fun selectBingeGroupMatch(streams: List<Stream>, targetBingeGroup: String): Stream? {
        if (targetBingeGroup.isBlank()) return null
        val playableStreams = streams.filter { !it.isExternal() && isPlayable(it) }
        if (playableStreams.isEmpty()) return null

        return playableStreams.firstOrNull { it.behaviorHints?.bingeGroup == targetBingeGroup }
    }

    /**
     * Filename and info-hash binge matches run as soon as a stream arrives and check the
     * stream themselves, so the binge group is all that is matched here.
     */
    fun selectEarlyBingeGroupMatch(streams: List<Stream>, targetBingeGroup: String): Stream? {
        if (targetBingeGroup.isBlank()) return null
        val visible = streams.filter { !it.isExternal() && !SlowSources.isSlow(it) }
        return visible.firstOrNull { it.behaviorHints?.bingeGroup == targetBingeGroup }
    }

    fun selectAutoPlayStream(
        streams: List<Stream>,
        mode: StreamAutoPlayMode,
        regexPattern: String,
        source: StreamAutoPlaySource,
        installedAddonNames: Set<String>,
        selectedAddons: Set<String>,
        preferredBingeGroup: String? = null,
        preferBingeGroupInSelection: Boolean = false,
        bingeGroupOnly: Boolean = false
    ): Stream? {
        fun pick(from: List<Stream>) = pickAutoPlayStream(
            from, mode, regexPattern, source, installedAddonNames, selectedAddons,
            preferredBingeGroup, preferBingeGroupInSelection, bingeGroupOnly
        )
        val quick = streams.filterNot { SlowSources.isSlow(it) }
        if (quick.size == streams.size) return pick(streams)
        // A slow source is still better than none, but not for an early binge group match.
        return pick(quick) ?: if (bingeGroupOnly) null else pick(streams)
    }

    private fun pickAutoPlayStream(
        streams: List<Stream>,
        mode: StreamAutoPlayMode,
        regexPattern: String,
        source: StreamAutoPlaySource,
        installedAddonNames: Set<String>,
        selectedAddons: Set<String>,
        preferredBingeGroup: String?,
        preferBingeGroupInSelection: Boolean,
        bingeGroupOnly: Boolean
    ): Stream? {
        if (streams.isEmpty()) return null

        fun isAddonStream(stream: Stream) = stream.addonName in installedAddonNames
        val sourceScopedStreams = when (source) {
            StreamAutoPlaySource.ALL_SOURCES -> streams
            StreamAutoPlaySource.INSTALLED_ADDONS_ONLY -> streams.filter(::isAddonStream)
        }
        val candidateStreams = sourceScopedStreams.filter { stream ->
            !isAddonStream(stream) || selectedAddons.isEmpty() || stream.addonName in selectedAddons
        }
        // Binge group matching takes priority over mode and source filters — even in MANUAL mode,
        // a persisted binge group should auto-play without showing the picker.
        // Search ALL streams, not just candidateStreams, since binge group reuse should
        // not be limited by autoplay source/addon selection filters. An installed-addons-only
        // filter would otherwise drop a plugin result set and open the sidebar.
        val targetBingeGroup = preferredBingeGroup?.trim().orEmpty()
        if (preferBingeGroupInSelection && targetBingeGroup.isNotEmpty()) {
            val bingeGroupMatch = selectBingeGroupMatch(streams, targetBingeGroup)
            if (bingeGroupMatch != null) return bingeGroupMatch
            // When bingeGroupOnly is set (MANUAL mode with only binge-group
            // preference enabled), don't fall back to a non-matching stream —
            // return null so the caller shows the stream picker instead.
            if (bingeGroupOnly) return null
        }

        if (bingeGroupOnly) return null

        if (candidateStreams.isEmpty()) return null

        if (mode == StreamAutoPlayMode.MANUAL) return null

        return when (mode) {
            StreamAutoPlayMode.MANUAL -> null
            StreamAutoPlayMode.FIRST_STREAM -> candidateStreams.firstOrNull { isPlayable(it) }
            StreamAutoPlayMode.REGEX_MATCH -> {
                val pattern = regexPattern.trim()

                // Try to compile the user regex
                val userRegex = runCatching { Regex(pattern, RegexOption.IGNORE_CASE) }.getOrNull()
                if (userRegex == null) return null

                // Auto-extract exclusion patterns from negative lookaheads
                val exclusionMatches = Regex("\\(\\?![^)]*?\\(([^)]+)\\)").findAll(pattern)

                val exclusionWords = exclusionMatches
                    .flatMap { match -> match.groupValues[1].split("|") }
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                    .toList()

                val excludeRegex = if (exclusionWords.isNotEmpty()) {
                    runCatching {
                        Regex("\\b(${exclusionWords.joinToString("|")})\\b", RegexOption.IGNORE_CASE)
                    }.getOrNull()
                } else null

                // 1. Build list of ALL regex‑matching streams
                val matchingStreams = candidateStreams.filter { stream ->
                    if (!isPlayable(stream)) return@filter false

                    val searchableText = buildString {
                        append(stream.addonName).append(' ')
                        append(stream.name.orEmpty()).append(' ')
                        append(stream.title.orEmpty()).append(' ')
                        append(stream.description.orEmpty()).append(' ')
                        append(stream.getStreamUrl().orEmpty())
                    }

                    // Must match include pattern
                    if (!userRegex.containsMatchIn(searchableText)) return@filter false

                    // Must NOT match exclusion pattern
                    if (excludeRegex != null && excludeRegex.containsMatchIn(searchableText)) {
                        return@filter false
                    }

                    true
                }

                if (matchingStreams.isEmpty()) return null
                matchingStreams.firstOrNull { isPlayable(it) }
            }

        }
    }
}
