package br.com.adalton.aviso.bateria

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat

class BatteryMonitorService : Service() {
    private lateinit var preferences: AppPreferences
    private lateinit var speechManager: SpeechManager
    private var state = BatteryState()
    private var latestStartId = 0
    private var batteryReceiverRegistered = false
    private var latestSnapshot: BatterySnapshot? = null

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_POWER_CONNECTED ||
                intent.action == Intent.ACTION_POWER_DISCONNECTED
            ) {
                refreshFromStickyBatteryIntent(context)
                return
            }
            if (intent.action != Intent.ACTION_BATTERY_CHANGED) return
            val snapshot = parseBatteryIntent(intent)
            if (snapshot == null) {
                val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
                Log.w(TAG, "Ignorando leitura inválida da bateria: level=$level scale=$scale")
                return
            }
            latestSnapshot = snapshot

            val settings = preferences.load()
            if (!settings.monitoringEnabled) return

            val (nextState, alerts) = BatteryStateMachine.process(
                state,
                snapshot,
                settings
            )
            state = nextState
            saveState()
            alerts.forEach { alert ->
                val repetitions = settings.repetitionsFor(alert)
                Log.i(
                    TAG,
                    "Emitindo alerta $alert com $repetitions repetição(ões), " +
                        "bateria=${snapshot.percentage}%, conectado=${snapshot.plugged}."
                )
                speechManager.speak(alert, repetitions, settings.repeatIntervalSeconds)
            }
            sendBroadcast(Intent(ACTION_STATUS_UPDATED).apply {
                setPackage(packageName)
                putExtra(EXTRA_PERCENTAGE, snapshot.percentage)
                putExtra(EXTRA_PLUGGED, snapshot.plugged)
            })
            promoteForegroundWithSnapshot(snapshot)
        }
    }

    override fun onCreate() {
        super.onCreate()
        preferences = AppPreferences(this)
        speechManager = SpeechManager(
            context = this,
            onQueueIdle = { stopIfOnlyRunningForSpeech() },
            onUnavailable = { message ->
                Log.e(TAG, "Alertas por voz indisponíveis: $message")
                sendBroadcast(Intent(ACTION_SPEECH_ERROR).apply {
                    setPackage(packageName)
                    putExtra(EXTRA_SPEECH_ERROR, message)
                })
                stopIfOnlyRunningForSpeech()
            }
        )
        restoreState()
        createNotificationChannel()
        promoteToForeground()

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
        }
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(batteryReceiver, filter, RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(batteryReceiver, filter)
        }
        batteryReceiverRegistered = true
        refreshFromStickyBatteryIntent(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        latestStartId = startId
        val settings = preferences.load()
        if (intent?.action == ACTION_REFRESH_NOTIFICATION && settings.monitoringEnabled) {
            promoteToForeground()
            return START_STICKY
        }
        if (intent?.action == ACTION_TEST_ALERT) {
            val alertName = intent.getStringExtra(EXTRA_ALERT_TYPE)
            val alert = alertName?.let { runCatching { AlertType.valueOf(it) }.getOrNull() }
            if (alert == null) {
                Log.e(TAG, "Solicitação de teste de alerta inválida.")
                stopIfOnlyRunningForSpeech()
                return if (settings.monitoringEnabled) START_STICKY else START_NOT_STICKY
            }
            val repetitions = settings.repetitionsFor(alert)
            speechManager.speak(alert, repetitions, settings.repeatIntervalSeconds)
            return if (settings.monitoringEnabled) START_STICKY else START_NOT_STICKY
        }
        if (!settings.monitoringEnabled) {
            stopSelfResult(startId)
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onDestroy() {
        if (batteryReceiverRegistered) {
            try {
                unregisterReceiver(batteryReceiver)
            } catch (error: IllegalArgumentException) {
                Log.w(TAG, "Receptor da bateria já havia sido removido.", error)
            }
            batteryReceiverRegistered = false
        }
        if (this::speechManager.isInitialized) {
            speechManager.shutdown()
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun promoteToForeground() {
        val type = if (Build.VERSION.SDK_INT >= 34) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            notification(latestSnapshot),
            type
        )
    }

    private fun promoteForegroundWithSnapshot(snapshot: BatterySnapshot) {
        latestSnapshot = snapshot
        val type = if (Build.VERSION.SDK_INT >= 34) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            notification(snapshot),
            type
        )
    }

    private fun refreshFromStickyBatteryIntent(context: Context) {
        registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.let { intent ->
            batteryReceiver.onReceive(context, intent)
        }
    }

    private fun parseBatteryIntent(intent: Intent): BatterySnapshot? = BatteryReadingParser.parse(
        intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1),
        intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100),
        intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0),
        intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
            .takeIf { intent.hasExtra(BatteryManager.EXTRA_TEMPERATURE) },
        intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0)
            .takeIf { intent.hasExtra(BatteryManager.EXTRA_VOLTAGE) },
        intent.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY),
        intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            .takeIf { intent.hasExtra(BatteryManager.EXTRA_STATUS) }
    )

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT < 26) return
        val manager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.notification_channel_description)
        }
        manager.createNotificationChannel(channel)
    }

    private fun notification(snapshot: BatterySnapshot?): Notification {
        val activityIntent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            activityIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val contentText = snapshot?.let {
            val stateText = when (it.status) {
                BatteryManager.BATTERY_STATUS_FULL -> getString(R.string.fully_charged)
                BatteryManager.BATTERY_STATUS_CHARGING -> getString(R.string.charging)
                BatteryManager.BATTERY_STATUS_NOT_CHARGING -> getString(R.string.not_charging)
                else -> getString(if (it.plugged) R.string.charging else R.string.discharging)
            }
            "${getString(R.string.battery_percent, it.percentage)} — $stateText"
        } ?: getString(R.string.monitoring_notification)
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(contentText)
            .setSmallIcon(R.drawable.ic_stat_battery)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setColor(ThemePreferences(this).selectedPalette().primaryColor(this))
            .build()
    }

    private fun restoreState() {
        val prefs = getSharedPreferences(STATE_PREFERENCES, Context.MODE_PRIVATE)
        state = BatteryState(
            initialized = false,
            lastPlugged = prefs.getBoolean(KEY_LAST_PLUGGED, false),
            lowArmed = prefs.getBoolean(KEY_LOW_ARMED, true),
            fullArmed = prefs.getBoolean(KEY_FULL_ARMED, false)
        )
    }

    private fun saveState() {
        val saved = getSharedPreferences(STATE_PREFERENCES, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_LAST_PLUGGED, state.lastPlugged)
            .putBoolean(KEY_LOW_ARMED, state.lowArmed)
            .putBoolean(KEY_FULL_ARMED, state.fullArmed)
            .commit()
        if (!saved) Log.e(TAG, "Não foi possível persistir o estado dos alertas.")
    }

    private fun stopIfOnlyRunningForSpeech() {
        if (!preferences.load().monitoringEnabled &&
            latestStartId > 0 &&
            !speechManager.hasPendingWork
        ) {
            stopSelfResult(latestStartId)
        }
    }

    companion object {
        const val CHANNEL_ID = "battery_monitor"
        const val NOTIFICATION_ID = 1001
        const val ACTION_STATUS_UPDATED = "br.com.adalton.aviso.bateria.STATUS_UPDATED"
        const val ACTION_SPEECH_ERROR = "br.com.adalton.aviso.bateria.SPEECH_ERROR"
        const val ACTION_TEST_ALERT = "br.com.adalton.aviso.bateria.TEST_ALERT"
        const val ACTION_REFRESH_NOTIFICATION =
            "br.com.adalton.aviso.bateria.REFRESH_NOTIFICATION"
        const val EXTRA_PERCENTAGE = "percentage"
        const val EXTRA_PLUGGED = "plugged"
        const val EXTRA_ALERT_TYPE = "alert_type"
        const val EXTRA_SPEECH_ERROR = "speech_error"
        private const val STATE_PREFERENCES = "battery_state"
        private const val KEY_LAST_PLUGGED = "last_plugged"
        private const val KEY_LOW_ARMED = "low_armed"
        private const val KEY_FULL_ARMED = "full_armed"
        private const val TAG = "BatteryMonitorService"

        fun start(context: Context): Boolean = startService(context, Intent(context, BatteryMonitorService::class.java))

        fun test(context: Context, alert: AlertType): Boolean {
            val intent = Intent(context, BatteryMonitorService::class.java)
                .setAction(ACTION_TEST_ALERT)
                .putExtra(EXTRA_ALERT_TYPE, alert.name)
            return startService(context, intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, BatteryMonitorService::class.java))
        }

        fun refreshNotification(context: Context): Boolean =
            startService(
                context,
                Intent(context, BatteryMonitorService::class.java)
                    .setAction(ACTION_REFRESH_NOTIFICATION)
            )

        private fun startService(context: Context, intent: Intent): Boolean {
            return try {
                ContextCompat.startForegroundService(context, intent)
                true
            } catch (error: SecurityException) {
                Log.e(TAG, "O sistema bloqueou a inicialização do serviço de monitoramento.", error)
                false
            } catch (error: IllegalStateException) {
                Log.e(TAG, "Não foi permitido iniciar o serviço neste estado do aplicativo.", error)
                false
            }
        }
    }
}
