package com.nuvio.tv.updater

import com.nuvio.tv.BuildConfig
import com.nuvio.tv.core.build.AppFeaturePolicy
import com.nuvio.tv.data.remote.api.GitHubReleaseApi
import io.mockk.Called
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdatesDisabledTest {

    @Test
    fun `updates are off and never point at Nuvio`() {
        assertFalse(AppFeaturePolicy.inAppUpdatesEnabled)
        assertNotEquals("nuviomedia", BuildConfig.GITHUB_OWNER.lowercase())
    }

    @Test
    fun `a check fails without contacting GitHub`() = runTest {
        val api = mockk<GitHubReleaseApi>()
        val repository = UpdateRepository(api)

        UpdateChannel.entries.forEach { channel ->
            assertTrue(repository.getLatestUpdate(channel).exceptionOrNull() is UpdatesDisabledException)
        }

        verify { api wasNot Called }
    }
}
