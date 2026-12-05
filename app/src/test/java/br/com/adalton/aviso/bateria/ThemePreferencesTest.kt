package br.com.adalton.aviso.bateria

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ThemePreferencesTest {
    @Test
    fun `defaults to graphite blue and preserves each palette`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("visual_preferences", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        val preferences = ThemePreferences(context)

        assertEquals(AppPalette.GRAPHITE_BLUE, preferences.selectedPalette())
        AppPalette.entries.forEach { palette ->
            preferences.savePalette(palette)
            assertEquals(palette, ThemePreferences(context).selectedPalette())
        }
    }
}
