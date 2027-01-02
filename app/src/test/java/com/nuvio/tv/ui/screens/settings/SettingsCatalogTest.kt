package com.nuvio.tv.ui.screens.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class SettingsCatalogTest {

    @Test
    fun `primary profile sees the short menu`() {
        assertEquals(
            listOf(
                SettingsCategory.PROFILES,
                SettingsCategory.CONTENT_DISCOVERY,
                SettingsCategory.PLAYBACK,
                SettingsCategory.ABOUT
            ),
            visibleSettingsCategories(isPrimaryProfile = true)
        )
    }

    @Test
    fun `secondary profile does not see profiles`() {
        assertFalse(SettingsCategory.PROFILES in visibleSettingsCategories(isPrimaryProfile = false))
    }

    @Test
    fun `dividers are placed only where the group changes`() {
        val categories = visibleSettingsCategories(isPrimaryProfile = true)
        val dividerBefore = categories.indices.filter { categories.startsNewGroup(it) }.map { categories[it] }

        assertEquals(listOf(SettingsCategory.CONTENT_DISCOVERY, SettingsCategory.ABOUT), dividerBefore)
    }
}
