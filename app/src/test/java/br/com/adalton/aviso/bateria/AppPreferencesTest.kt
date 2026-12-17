package br.com.adalton.aviso.bateria

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppPreferencesTest {
    private lateinit var preferences: AppPreferences

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("aviso_bateria", Context.MODE_PRIVATE).edit().clear().commit()
        preferences = AppPreferences(context)
    }

    @Test
    fun `defaults match project requirements`() {
        val settings = preferences.load()
        assertEquals(20, settings.lowBatteryThreshold)
        assertEquals(2, settings.connectedRepetitions)
        assertEquals(2, settings.disconnectedRepetitions)
        assertEquals(1, settings.lowRepetitions)
        assertEquals(1, settings.fullRepetitions)
        assertEquals(5, settings.repeatIntervalSeconds)
    }

    @Test
    fun `settings persist independently`() {
        preferences.save(AppSettings(
            monitoringEnabled = false,
            lowBatteryEnabled = false,
            fullBatteryEnabled = false,
            lowBatteryThreshold = 35,
            repeatIntervalSeconds = 12,
            connectedRepetitions = 5,
            disconnectedRepetitions = 3,
            lowRepetitions = 2,
            fullRepetitions = 4
        ))
        val loaded = preferences.load()
        assertFalse(loaded.monitoringEnabled)
        assertFalse(loaded.lowBatteryEnabled)
        assertFalse(loaded.fullBatteryEnabled)
        assertEquals(35, loaded.lowBatteryThreshold)
        assertEquals(12, loaded.repeatIntervalSeconds)
        assertEquals(5, loaded.connectedRepetitions)
        assertEquals(3, loaded.disconnectedRepetitions)
        assertEquals(2, loaded.lowRepetitions)
        assertEquals(4, loaded.fullRepetitions)
    }

    @Test
    fun `invalid repetition values are constrained`() {
        preferences.save(AppSettings(
            connectedRepetitions = 99,
            disconnectedRepetitions = 0,
            lowRepetitions = -4,
            fullRepetitions = 100
        ))
        val loaded = preferences.load()
        assertEquals(5, loaded.connectedRepetitions)
        assertEquals(1, loaded.disconnectedRepetitions)
        assertEquals(1, loaded.lowRepetitions)
        assertEquals(5, loaded.fullRepetitions)
    }

    @Test
    fun `all four alert enabled settings persist independently`() {
        preferences.save(AppSettings(
            connectedEnabled = false,
            disconnectedEnabled = true,
            lowBatteryEnabled = false,
            fullBatteryEnabled = true
        ))
        val loaded = preferences.load()
        assertFalse(loaded.connectedEnabled)
        assertEquals(true, loaded.disconnectedEnabled)
        assertFalse(loaded.lowBatteryEnabled)
        assertEquals(true, loaded.fullBatteryEnabled)
    }

    @Test
    fun `threshold is constrained to supported range`() {
        preferences.save(AppSettings(lowBatteryThreshold = 100))
        assertEquals(95, preferences.load().lowBatteryThreshold)
        preferences.save(AppSettings(lowBatteryThreshold = 0))
        assertEquals(5, preferences.load().lowBatteryThreshold)
    }

    @Test
    fun `default repetition counts are independent per alert`() {
        val settings = preferences.load()
        assertEquals(2, settings.repetitionsFor(AlertType.CONNECTED))
        assertEquals(2, settings.repetitionsFor(AlertType.DISCONNECTED))
        assertEquals(1, settings.repetitionsFor(AlertType.LOW_BATTERY))
        assertEquals(1, settings.repetitionsFor(AlertType.FULL_BATTERY))

        preferences.save(settings.withRepetitions(AlertType.LOW_BATTERY, 4))
        val updated = preferences.load()
        assertEquals(2, updated.repetitionsFor(AlertType.CONNECTED))
        assertEquals(2, updated.repetitionsFor(AlertType.DISCONNECTED))
        assertEquals(4, updated.repetitionsFor(AlertType.LOW_BATTERY))
        assertEquals(1, updated.repetitionsFor(AlertType.FULL_BATTERY))
    }

    @Test
    fun `cache cleanup does not erase persisted settings`() {
        preferences.save(AppSettings(
            monitoringEnabled = true,
            lowBatteryThreshold = 27,
            repeatIntervalSeconds = 9
        ))
        val cacheFile = java.io.File(ApplicationProvider.getApplicationContext<Context>().cacheDir, "temporary.tmp")
        cacheFile.writeText("temporary")
        ApplicationProvider.getApplicationContext<Context>().cacheDir.deleteRecursively()

        val loaded = preferences.load()
        assertEquals(27, loaded.lowBatteryThreshold)
        assertEquals(9, loaded.repeatIntervalSeconds)
        assertEquals(true, loaded.monitoringEnabled)
    }

    @Test
    fun `clearing application data removes settings by design`() {
        preferences.save(AppSettings(lowBatteryThreshold = 33, repeatIntervalSeconds = 14))
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("aviso_bateria", Context.MODE_PRIVATE).edit().clear().commit()

        val loaded = preferences.load()
        assertEquals(20, loaded.lowBatteryThreshold)
        assertEquals(5, loaded.repeatIntervalSeconds)
    }
}
