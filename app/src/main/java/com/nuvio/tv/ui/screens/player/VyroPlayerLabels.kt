package com.nuvio.tv.ui.screens.player

import java.util.Locale

/** At most four badges for what is really playing, e.g. 4K, Dolby Vision, Dolby Atmos, 5.1. */
internal fun playerQualityBadges(info: PlayerMediaInfo, audioChannels: Int?): List<String> {
    val width = info.videoWidth ?: 0
    val height = info.videoHeight ?: 0
    val resolution = when {
        width >= 3200 || height >= 2000 -> "4K"
        width >= 1800 || height >= 1000 -> "1080p"
        width >= 1200 || height >= 700 -> "720p"
        else -> null
    }
    val hdr = when {
        "DV" in info.hdr -> "Dolby Vision"
        "HDR10+" in info.hdr -> "HDR10+"
        "HDR10" in info.hdr -> "HDR10"
        info.hdr.isNotEmpty() -> "HDR"
        else -> null
    }
    val format = when {
        "Atmos" in info.audioProfiles -> "Dolby Atmos"
        "DTS:X" in info.audioProfiles -> "DTS:X"
        "DTS-HD MA" in info.audioProfiles -> "DTS-HD MA"
        else -> null
    }
    val layout = when (audioChannels ?: info.audioChannels) {
        8 -> "7.1"
        6 -> "5.1"
        2 -> "Stereo"
        else -> null
    }
    return listOfNotNull(resolution, hdr, format, layout).take(4)
}

private val RESOLUTION_4K = Regex("""\b(2160p|4k|uhd)\b""", RegexOption.IGNORE_CASE)
private val RESOLUTION_HD = Regex("""\b(1080p|720p|480p)\b""", RegexOption.IGNORE_CASE)
private val DOLBY_VISION = Regex("""(?<![a-z])(dv|dovi|dolby[ ._-]?vision)(?![a-z])""", RegexOption.IGNORE_CASE)
private val HDR10_PLUS = Regex("""(?<![a-z])hdr10(\+|plus)""", RegexOption.IGNORE_CASE)
private val HDR10 = Regex("""(?<![a-z])hdr10(?![0-9+])""", RegexOption.IGNORE_CASE)
private val HDR = Regex("""(?<![a-z])hdr(?![a-z0-9])""", RegexOption.IGNORE_CASE)
private val ATMOS = Regex("""(?<![a-z])atmos(?![a-z])""", RegexOption.IGNORE_CASE)
private val DTS_X = Regex("""(?<![a-z])dts[ :._-]?x(?![a-z0-9])""", RegexOption.IGNORE_CASE)
// Not part of a longer number, and not a file size such as "5.1 GB".
private val SURROUND_71 = Regex("""(?<![0-9.])7\.1(?![0-9])(?!\s*[GM]i?B)""", RegexOption.IGNORE_CASE)
private val SURROUND_51 = Regex("""(?<![0-9.])5\.1(?![0-9])(?!\s*[GM]i?B)""", RegexOption.IGNORE_CASE)

/** Quality of a source as the addon or file name describes it; empty when it says nothing we know. */
internal fun streamQualityLabels(text: String): List<String> {
    val resolution = if (RESOLUTION_4K.containsMatchIn(text)) "4K"
    else RESOLUTION_HD.find(text)?.value?.lowercase(Locale.ROOT)
    val picture = when {
        DOLBY_VISION.containsMatchIn(text) -> "Dolby Vision"
        HDR10_PLUS.containsMatchIn(text) -> "HDR10+"
        HDR10.containsMatchIn(text) -> "HDR10"
        HDR.containsMatchIn(text) -> "HDR"
        else -> null
    }
    val sound = when {
        ATMOS.containsMatchIn(text) -> "Atmos"
        DTS_X.containsMatchIn(text) -> "DTS:X"
        SURROUND_71.containsMatchIn(text) -> "7.1"
        SURROUND_51.containsMatchIn(text) -> "5.1"
        else -> null
    }
    return listOfNotNull(resolution, picture, sound)
}

internal fun formatSourceSize(bytes: Long): String {
    val gigabytes = bytes / 1_073_741_824.0
    return if (gigabytes >= 1) String.format(Locale.getDefault(), "%.1f GB", gigabytes)
    else String.format(Locale.getDefault(), "%d MB", bytes / 1_048_576)
}

internal fun formatPlayerDelay(delayMs: Int): String {
    val sign = if (delayMs > 0) "+" else ""
    return sign + String.format(Locale.getDefault(), "%.2f s", delayMs / 1000.0)
}

internal fun remainingMinutes(durationMs: Long, positionMs: Long): Int =
    ((durationMs - positionMs).coerceAtLeast(0L) + 59_999L).div(60_000L).toInt()
