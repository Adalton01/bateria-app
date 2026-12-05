package br.com.adalton.aviso.bateria

import android.content.Context
import androidx.core.content.edit

data class AppSettings(
    val monitoringEnabled: Boolean = true,
    val connectedEnabled: Boolean = true,
    val disconnectedEnabled: Boolean = true,
    val lowBatteryEnabled: Boolean = true,
    val fullBatteryEnabled: Boolean = true,
    val lowBatteryThreshold: Int = 20,
    val repeatIntervalSeconds: Int = 5,
    val connectedRepetitions: Int = 2,
    val disconnectedRepetitions: Int = 2,
    val lowRepetitions: Int = 1,
    val fullRepetitions: Int = 1
)

fun AppSettings.enabledFor(type: AlertType): Boolean = when (type) {
    AlertType.CONNECTED -> connectedEnabled
    AlertType.DISCONNECTED -> disconnectedEnabled
    AlertType.LOW_BATTERY -> lowBatteryEnabled
    AlertType.FULL_BATTERY -> fullBatteryEnabled
}

fun AppSettings.withEnabled(type: AlertType, enabled: Boolean): AppSettings = when (type) {
    AlertType.CONNECTED -> copy(connectedEnabled = enabled)
    AlertType.DISCONNECTED -> copy(disconnectedEnabled = enabled)
    AlertType.LOW_BATTERY -> copy(lowBatteryEnabled = enabled)
    AlertType.FULL_BATTERY -> copy(fullBatteryEnabled = enabled)
}

fun AppSettings.repetitionsFor(type: AlertType): Int = when (type) {
    AlertType.CONNECTED -> connectedRepetitions
    AlertType.DISCONNECTED -> disconnectedRepetitions
    AlertType.LOW_BATTERY -> lowRepetitions
    AlertType.FULL_BATTERY -> fullRepetitions
}

fun AppSettings.withRepetitions(type: AlertType, repetitions: Int): AppSettings {
    val count = repetitions.coerceIn(1, 5)
    return when (type) {
        AlertType.CONNECTED -> copy(connectedRepetitions = count)
        AlertType.DISCONNECTED -> copy(disconnectedRepetitions = count)
        AlertType.LOW_BATTERY -> copy(lowRepetitions = count)
        AlertType.FULL_BATTERY -> copy(fullRepetitions = count)
    }
}

class AppPreferences(context: Context) {
    private val prefs = context.getSharedPreferences("aviso_bateria", Context.MODE_PRIVATE)

    fun load(): AppSettings = AppSettings(
        monitoringEnabled = prefs.getBoolean(KEY_MONITORING, true),
        connectedEnabled = prefs.getBoolean(KEY_CONNECTED_ENABLED, true),
        disconnectedEnabled = prefs.getBoolean(KEY_DISCONNECTED_ENABLED, true),
        lowBatteryEnabled = prefs.getBoolean(KEY_LOW_ENABLED, true),
        fullBatteryEnabled = prefs.getBoolean(KEY_FULL_ENABLED, true),
        lowBatteryThreshold = prefs.getInt(KEY_LOW_THRESHOLD, 20).coerceIn(5, 95),
        repeatIntervalSeconds = prefs.getInt(KEY_REPEAT_INTERVAL, 5).coerceIn(1, 30),
        connectedRepetitions = prefs.getInt(KEY_CONNECTED_REPS, 2).coerceIn(1, 5),
        disconnectedRepetitions = prefs.getInt(KEY_DISCONNECTED_REPS, 2).coerceIn(1, 5),
        lowRepetitions = prefs.getInt(KEY_LOW_REPS, 1).coerceIn(1, 5),
        fullRepetitions = prefs.getInt(KEY_FULL_REPS, 1).coerceIn(1, 5)
    )

    fun save(settings: AppSettings) {
        prefs.edit {
            putBoolean(KEY_MONITORING, settings.monitoringEnabled)
            putBoolean(KEY_CONNECTED_ENABLED, settings.connectedEnabled)
            putBoolean(KEY_DISCONNECTED_ENABLED, settings.disconnectedEnabled)
            putBoolean(KEY_LOW_ENABLED, settings.lowBatteryEnabled)
            putBoolean(KEY_FULL_ENABLED, settings.fullBatteryEnabled)
            putInt(KEY_LOW_THRESHOLD, settings.lowBatteryThreshold.coerceIn(5, 95))
            putInt(KEY_REPEAT_INTERVAL, settings.repeatIntervalSeconds.coerceIn(1, 30))
            putInt(KEY_CONNECTED_REPS, settings.connectedRepetitions.coerceIn(1, 5))
            putInt(KEY_DISCONNECTED_REPS, settings.disconnectedRepetitions.coerceIn(1, 5))
            putInt(KEY_LOW_REPS, settings.lowRepetitions.coerceIn(1, 5))
            putInt(KEY_FULL_REPS, settings.fullRepetitions.coerceIn(1, 5))
        }
    }

    companion object {
        private const val KEY_MONITORING = "monitoring"
        private const val KEY_CONNECTED_ENABLED = "connected_enabled"
        private const val KEY_DISCONNECTED_ENABLED = "disconnected_enabled"
        private const val KEY_LOW_ENABLED = "low_enabled"
        private const val KEY_FULL_ENABLED = "full_enabled"
        private const val KEY_LOW_THRESHOLD = "low_threshold"
        private const val KEY_REPEAT_INTERVAL = "repeat_interval"
        private const val KEY_CONNECTED_REPS = "connected_reps"
        private const val KEY_DISCONNECTED_REPS = "disconnected_reps"
        private const val KEY_LOW_REPS = "low_reps"
        private const val KEY_FULL_REPS = "full_reps"
    }
}
