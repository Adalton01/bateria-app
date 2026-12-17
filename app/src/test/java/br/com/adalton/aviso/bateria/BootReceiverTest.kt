package br.com.adalton.aviso.bateria

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BootReceiverTest {
    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("aviso_bateria", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun `boot starts monitoring when enabled`() {
        AppPreferences(context).save(AppSettings(monitoringEnabled = true))

        BootReceiver().onReceive(context, Intent(Intent.ACTION_BOOT_COMPLETED))

        assertTrue(shadowOf(context as android.app.Application).nextStartedService != null)
    }

    @Test
    fun `boot does not start monitoring when disabled`() {
        AppPreferences(context).save(AppSettings(monitoringEnabled = false))

        BootReceiver().onReceive(context, Intent(Intent.ACTION_BOOT_COMPLETED))

        assertEquals(null, shadowOf(context as android.app.Application).nextStartedService)
    }

    @Test
    fun `app replacement restores monitoring when enabled`() {
        AppPreferences(context).save(AppSettings(monitoringEnabled = true))

        BootReceiver().onReceive(context, Intent(Intent.ACTION_MY_PACKAGE_REPLACED))

        assertTrue(shadowOf(context as android.app.Application).nextStartedService != null)
    }
}
