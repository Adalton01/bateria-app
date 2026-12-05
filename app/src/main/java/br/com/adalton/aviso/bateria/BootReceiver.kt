package br.com.adalton.aviso.bateria

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val settings = AppPreferences(context).load()
        if (!settings.monitoringEnabled) return
        BatteryMonitorService.start(context)
    }
}
