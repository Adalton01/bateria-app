package br.com.adalton.aviso.bateria

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UpdatePreferencesTest {
    @Test
    fun `records update check progress and bounded history`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("release_update_state", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        val preferences = UpdatePreferences(context)

        preferences.recordCheck(UpdateCheckWorker.STATUS_AVAILABLE, "1.2.0", 10_000L)
        preferences.recordDownloadState("download_started", "1.2.0", 0, 11_000L)
        preferences.recordDownloadState("downloading", "1.2.0", 35, 12_000L)

        assertEquals(10_000L, preferences.lastCheckAt())
        assertEquals(UpdateCheckWorker.STATUS_AVAILABLE, preferences.lastCheckStatus())
        assertEquals("1.2.0", preferences.availableVersion())
        assertEquals("downloading", preferences.downloadStatus())
        assertEquals(35, preferences.downloadProgress())
        assertEquals(
            listOf("download_started", "check_available"),
            preferences.history().map { it.event }
        )
    }

    @Test
    fun `deferred version can be prompted again after one day`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("release_update_state", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        val preferences = UpdatePreferences(context)
        val release = PublishedRelease("v1.2.0", "1.2.0", "https://github.com/app.apk", "a".repeat(64))
        val now = 1_000_000L

        preferences.defer(release.versionName, now)

        assertFalse(preferences.shouldPrompt(release, now + 1))
        assertTrue(preferences.shouldPrompt(release, now + 24 * 60 * 60 * 1000L))
    }
}
