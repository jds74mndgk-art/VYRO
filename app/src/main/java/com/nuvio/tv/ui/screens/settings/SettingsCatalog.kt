package com.nuvio.tv.ui.screens.settings

/** VYRO shows no Nuvio sign-in. The account and sync code stays in place. */
internal const val NUVIO_LOGIN_VISIBLE = false

internal enum class SettingsRailGroup {
    YOU,
    LOOK,
    WATCH,
    SERVICES,
    SYSTEM
}

internal enum class SettingsCategory(val group: SettingsRailGroup) {
    ACCOUNT(SettingsRailGroup.YOU),
    PROFILES(SettingsRailGroup.YOU),
    APPEARANCE(SettingsRailGroup.LOOK),
    LAYOUT(SettingsRailGroup.LOOK),
    CONTENT_DISCOVERY(SettingsRailGroup.WATCH),
    PLAYBACK(SettingsRailGroup.WATCH),
    INTEGRATION(SettingsRailGroup.SERVICES),
    TRACKING(SettingsRailGroup.SERVICES),
    ADVANCED(SettingsRailGroup.SYSTEM),
    ABOUT(SettingsRailGroup.SYSTEM),
    DEBUG(SettingsRailGroup.SYSTEM),
    EXPERIENCE(SettingsRailGroup.SYSTEM)
}

internal fun visibleSettingsCategories(
    isPrimaryProfile: Boolean,
): List<SettingsCategory> = SettingsCategory.entries.filter { category ->
    // VYRO keeps the menu small. The other screens stay in the code but have no entry.
    when (category) {
        SettingsCategory.ACCOUNT -> NUVIO_LOGIN_VISIBLE && isPrimaryProfile
        SettingsCategory.PROFILES -> isPrimaryProfile
        SettingsCategory.CONTENT_DISCOVERY,
        SettingsCategory.PLAYBACK,
        SettingsCategory.ABOUT -> true
        else -> false
    }
}

internal fun List<SettingsCategory>.startsNewGroup(index: Int): Boolean =
    index > 0 && this[index - 1].group != this[index].group
