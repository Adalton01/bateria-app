package br.com.adalton.aviso.bateria

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.drawable.GradientDrawable
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.RadioButton
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.net.toUri
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import android.widget.Toast
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import br.com.adalton.aviso.bateria.databinding.ActivityMainBinding
import br.com.adalton.aviso.bateria.databinding.RepetitionRowBinding
import java.io.File
import java.io.IOException
import android.text.format.DateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainBinding
    private lateinit var preferences: AppPreferences
    private val updatePreferences by lazy { UpdatePreferences(this) }
    private val mainHandler = Handler(Looper.getMainLooper())
    @Volatile private var downloadCancelled = false
    private var downloadThread: Thread? = null
    private var downloadDialog: androidx.appcompat.app.AlertDialog? = null
    private var downloadDialogMessage: TextView? = null
    private var downloadProgressBar: ProgressBar? = null
    private var updateDialogShowing = false
    private var waitingForInstallPermission = false
    private var activityResumed = false

    private val statusReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == BatteryMonitorService.ACTION_SPEECH_ERROR) {
                Toast.makeText(
                    context,
                    getString(R.string.speech_unavailable),
                    Toast.LENGTH_LONG
                ).show()
                return
            }
            val percentage = intent.getIntExtra(BatteryMonitorService.EXTRA_PERCENTAGE, -1)
            if (percentage in 0..100) {
                updateBatteryDisplay(
                    BatterySnapshot(
                        percentage,
                        intent.getBooleanExtra(BatteryMonitorService.EXTRA_PLUGGED, false)
                    ),
                    includeHardwareDetails = false
                )
            }
        }
    }

    private val batteryDisplayReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != Intent.ACTION_BATTERY_CHANGED) return
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
            val snapshot = BatteryReadingParser.parse(
                level,
                scale,
                intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0),
                intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
                    .takeIf { intent.hasExtra(BatteryManager.EXTRA_TEMPERATURE) },
                intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0)
                    .takeIf { intent.hasExtra(BatteryManager.EXTRA_VOLTAGE) },
                intent.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY),
                intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                    .takeIf { intent.hasExtra(BatteryManager.EXTRA_STATUS) }
            )
            if (snapshot != null) {
                updateBatteryDisplay(snapshot, includeHardwareDetails = true)
            }
        }
    }

    private val updateCheckReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val isManual = intent.getBooleanExtra(UpdateCheckWorker.EXTRA_IS_MANUAL, false)
            binding.checkUpdatesButton.isEnabled = false
            binding.checkUpdatesButton.setText(R.string.update_checking)
            when (intent.getStringExtra(UpdateCheckWorker.EXTRA_STATUS)) {
                UpdateCheckWorker.STATUS_AVAILABLE -> showAvailableUpdate(isManual)
                UpdateCheckWorker.STATUS_NONE -> {
                    if (isManual) Toast.makeText(
                        context,
                        R.string.update_no_update,
                        Toast.LENGTH_LONG
                    ).show()
                }
                UpdateCheckWorker.STATUS_NO_RELEASE -> {
                    if (isManual) Toast.makeText(
                        context,
                        R.string.update_no_release,
                        Toast.LENGTH_LONG
                    ).show()
                }
                UpdateCheckWorker.STATUS_ERROR -> {
                    if (isManual) {
                        val detail = intent.getStringExtra(
                            UpdateCheckWorker.EXTRA_ERROR_MESSAGE
                        )
                        val message = if (detail.isNullOrBlank()) {
                            getString(R.string.update_check_failed)
                        } else {
                            getString(R.string.update_check_failed_detail, detail)
                        }
                        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                    }
                }
            }
            binding.checkUpdatesButton.isEnabled = true
            binding.checkUpdatesButton.setText(R.string.check_updates)
        }
    }

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            updateNotificationNotice()
        }

    private val installPermissionSettings =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            waitingForInstallPermission = false
            handlePendingInstaller()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(ThemePreferences(this).selectedPalette().themeResource)
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySystemBarInsets()
        preferences = AppPreferences(this)

        loadSettings()
        setupControls()
        val installedVersion = installedVersionName()
        binding.appVersion.text = getString(R.string.app_version, installedVersion)
        updatePreferences.recordInstalledVersion(installedVersion)
        updateAppearanceLabel()
        updateNotificationNotice()
        if (Build.VERSION.SDK_INT >= 33 && !hasNotificationPermission()) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        try {
            UpdateCheckScheduler.schedulePeriodic(this)
            UpdateCheckScheduler.checkNow(this, manual = false)
        } catch (error: IllegalStateException) {
            Toast.makeText(this, R.string.update_check_action_failed, Toast.LENGTH_LONG).show()
        }
        if (preferences.load().monitoringEnabled && !BatteryMonitorService.start(this)) {
            preferences.save(preferences.load().copy(monitoringEnabled = false))
            binding.monitoringSwitch.isChecked = false
            Toast.makeText(this, R.string.monitoring_start_failed, Toast.LENGTH_LONG).show()
        }
    }

    override fun onResume() {
        super.onResume()
        activityResumed = true
        val statusFilter = IntentFilter().apply {
            addAction(BatteryMonitorService.ACTION_STATUS_UPDATED)
            addAction(BatteryMonitorService.ACTION_SPEECH_ERROR)
        }
        ContextCompat.registerReceiver(
            this,
            statusReceiver,
            statusFilter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        ContextCompat.registerReceiver(
            this,
            batteryDisplayReceiver,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        ContextCompat.registerReceiver(
            this,
            updateCheckReceiver,
            IntentFilter(UpdateCheckWorker.ACTION_CHECK_COMPLETE),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        binding.checkUpdatesButton.isEnabled = true
        binding.checkUpdatesButton.setText(R.string.check_updates)
        showAvailableUpdate(force = false)
        if (!waitingForInstallPermission) handlePendingInstaller()
    }

    override fun onPause() {
        activityResumed = false
        unregisterReceiver(statusReceiver)
        unregisterReceiver(batteryDisplayReceiver)
        unregisterReceiver(updateCheckReceiver)
        super.onPause()
    }

    override fun onDestroy() {
        downloadCancelled = true
        if (downloadThread?.isAlive == true) {
            updatePreferences.recordDownloadState(
                "download_cancelled",
                updatePreferences.availableVersion()
            )
        }
        downloadThread?.interrupt()
        downloadDialog?.dismiss()
        super.onDestroy()
    }

    private fun loadSettings() {
        val settings = preferences.load()
        binding.monitoringSwitch.isChecked = settings.monitoringEnabled
        binding.lowThreshold.progress = settings.lowBatteryThreshold - MIN_THRESHOLD
        binding.lowThresholdValue.text = getString(
            R.string.threshold_percent,
            settings.lowBatteryThreshold
        )
        binding.repeatInterval.progress = settings.repeatIntervalSeconds - 1
        updateRepeatIntervalLabel(settings.repeatIntervalSeconds)
        setupRow(binding.connectedRow, AlertType.CONNECTED)
        setupRow(binding.disconnectedRow, AlertType.DISCONNECTED)
        setupRow(binding.lowRow, AlertType.LOW_BATTERY)
        setupRow(binding.fullRow, AlertType.FULL_BATTERY)
    }

    private fun setupControls() {
        binding.monitoringSwitch.setOnCheckedChangeListener { _, checked ->
            preferences.save(preferences.load().copy(monitoringEnabled = checked))
            if (checked) {
                if (!BatteryMonitorService.start(this)) {
                    preferences.save(preferences.load().copy(monitoringEnabled = false))
                    binding.monitoringSwitch.isChecked = false
                    Toast.makeText(this, R.string.monitoring_start_failed, Toast.LENGTH_LONG).show()
                }
            } else {
                BatteryMonitorService.stop(this)
            }
        }
        binding.checkUpdatesButton.setOnClickListener {
            binding.checkUpdatesButton.isEnabled = false
            binding.checkUpdatesButton.setText(R.string.update_checking)
            try {
                UpdateCheckScheduler.checkNow(this, manual = true)
            } catch (error: IllegalStateException) {
                binding.checkUpdatesButton.isEnabled = true
                binding.checkUpdatesButton.setText(R.string.check_updates)
                Toast.makeText(this, R.string.update_check_action_failed, Toast.LENGTH_LONG).show()
            }
        }
        binding.appearanceButton.setOnClickListener { showPalettePicker() }
        binding.informationButton.setOnClickListener {
            startActivity(Intent(this, UpdateInformationActivity::class.java))
        }
        binding.lowThreshold.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                val threshold = progress + MIN_THRESHOLD
                binding.lowThresholdValue.text = getString(R.string.threshold_percent, threshold)
                if (fromUser) {
                    preferences.save(preferences.load().copy(lowBatteryThreshold = threshold))
                }
            }

            override fun onStartTrackingTouch(seekBar: SeekBar) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar) = Unit
        })
        binding.repeatInterval.setOnSeekBarChangeListener(
            object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                    val seconds = progress + 1
                    updateRepeatIntervalLabel(seconds)
                    if (fromUser) {
                        preferences.save(
                            preferences.load().copy(repeatIntervalSeconds = seconds)
                        )
                    }
                }

                override fun onStartTrackingTouch(seekBar: SeekBar) = Unit
                override fun onStopTrackingTouch(seekBar: SeekBar) = Unit
            }
        )
    }

    private fun setupRow(row: RepetitionRowBinding, type: AlertType) {
        val settings = preferences.load()
        row.alertLabel.text = getString(type.labelResource)
        row.alertEnabled.contentDescription = getString(
            R.string.alert_toggle_accessibility,
            row.alertLabel.text
        )
        row.alertEnabled.isChecked = settings.enabledFor(type)
        val repetitions = settings.repetitionsFor(type)
        row.repetitionValue.setText(getString(R.string.repetition_numeric, repetitions))
        row.repetitionValue.contentDescription = resources.getQuantityString(
            R.plurals.repetition_count,
            repetitions,
            repetitions
        )
        row.alertEnabled.setOnCheckedChangeListener { _, checked ->
            preferences.save(preferences.load().withEnabled(type, checked))
        }
        val change = { delta: Int ->
            val current = preferences.load()
            val value = (current.repetitionsFor(type) + delta).coerceIn(MIN_REPETITIONS, MAX_REPETITIONS)
            preferences.save(current.withRepetitions(type, value))
            row.repetitionValue.setText(getString(R.string.repetition_numeric, value))
            row.repetitionValue.contentDescription = resources.getQuantityString(
                R.plurals.repetition_count,
                value,
                value
            )
        }
        row.decreaseButton.setOnClickListener { change(-1) }
        row.increaseButton.setOnClickListener { change(1) }
        row.testButton.setOnClickListener {
            if (!BatteryMonitorService.test(this, type)) {
                Toast.makeText(this, R.string.monitoring_start_failed, Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun updateBatteryDisplay(snapshot: BatterySnapshot, includeHardwareDetails: Boolean) {
        binding.batteryPercentage.text =
            getString(R.string.battery_percent_short, snapshot.percentage)
        binding.batteryProgress.contentDescription =
            getString(R.string.battery_gauge_accessibility, snapshot.percentage)
        binding.batteryProgress.setIndicatorColor(
            BatteryGaugeColors.colorForPercentage(snapshot.percentage)
        )
        binding.batteryProgress.setProgressCompat(snapshot.percentage, true)
        val status = when (snapshot.status) {
            BatteryManager.BATTERY_STATUS_CHARGING -> R.string.charging
            BatteryManager.BATTERY_STATUS_FULL -> R.string.fully_charged
            BatteryManager.BATTERY_STATUS_DISCHARGING -> R.string.discharging
            BatteryManager.BATTERY_STATUS_NOT_CHARGING -> R.string.not_charging
            else -> if (snapshot.plugged) R.string.charging else R.string.not_charging
        }
        binding.chargingStatus.setText(status)
        binding.lastUpdatedValue.text = getString(
            R.string.battery_updated_at,
            DateFormat.getTimeFormat(this).format(Date())
        )
        if (includeHardwareDetails) {
            binding.temperatureValue.text = snapshot.temperatureCelsius?.let {
                getString(
                    R.string.temperature_value,
                    String.format(Locale.getDefault(), "%.1f", it)
                )
            } ?: getString(R.string.temperature_unavailable)
            binding.voltageValue.text = snapshot.voltageVolts?.let {
                getString(
                    R.string.voltage_value,
                    String.format(Locale.getDefault(), "%.2f", it)
                )
            } ?: getString(R.string.voltage_unavailable)
            binding.technologyValue.text = snapshot.batteryTechnology?.let {
                getString(R.string.technology_value, it)
            } ?: getString(R.string.technology_unavailable)
        }
    }

    private fun updateRepeatIntervalLabel(seconds: Int) {
        binding.repeatIntervalValue.text = getString(R.string.repeat_interval_value, seconds)
    }

    private fun updateAppearanceLabel() {
        val palette = ThemePreferences(this).selectedPalette()
        binding.appearanceButton.text =
            getString(R.string.appearance_select, getString(palette.titleResource))
    }

    private fun showPalettePicker() {
        val current = ThemePreferences(this).selectedPalette()
        val paletteRows = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        val pickerContent = ScrollView(this).apply {
            isFillViewport = true
            addView(paletteRows)
        }
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.appearance_title)
            .setView(pickerContent)
            .setNegativeButton(android.R.string.cancel, null)
            .create()

        AppPalette.entries.forEach { palette ->
            val row = LinearLayout(this).apply {
                gravity = Gravity.CENTER_VERTICAL
                orientation = LinearLayout.HORIZONTAL
                setPadding(dp(8), dp(10), dp(8), dp(10))
                isClickable = true
                isFocusable = true
            }
            val radio = RadioButton(this).apply {
                text = getString(palette.titleResource)
                isChecked = palette == current
                setTextColor(themedColor(R.attr.paletteTextPrimary))
                isClickable = false
                isFocusable = false
            }
            row.addView(
                radio,
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            )
            palette.previewColors(this).forEachIndexed { index, color ->
                val swatch = View(this).apply {
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(color)
                    }
                    contentDescription = getString(R.string.palette_preview_color, index + 1)
                }
                val size = dp(20)
                row.addView(
                    swatch,
                    LinearLayout.LayoutParams(size, size).apply { marginStart = dp(5) }
                )
            }
            row.setOnClickListener {
                try {
                    ThemePreferences(this).savePalette(palette)
                    if (preferences.load().monitoringEnabled &&
                        !BatteryMonitorService.refreshNotification(this)
                    ) {
                        android.util.Log.w(TAG, "Não foi possível atualizar a cor da notificação persistente.")
                    }
                    dialog.dismiss()
                    recreate()
                } catch (error: IllegalStateException) {
                    android.util.Log.e(TAG, "Não foi possível aplicar a paleta escolhida.", error)
                    Toast.makeText(this, R.string.appearance_save_failed, Toast.LENGTH_LONG).show()
                }
            }
            paletteRows.addView(
                row,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )
        }
        dialog.show()
    }

    private fun themedColor(attribute: Int): Int {
        val value = TypedValue()
        check(theme.resolveAttribute(attribute, value, true)) {
            "O tema atual não definiu o atributo de cor solicitado."
        }
        return value.data
    }

    private fun showAvailableUpdate(force: Boolean) {
        if (isFinishing || isDestroyed || updateDialogShowing) return
        val release = updatePreferences.availableRelease() ?: return
        val installedVersion = installedVersionName()
        if (ReleaseVersion.compare(release.versionName, installedVersion) <= 0) {
            updatePreferences.clearAvailable()
            return
        }
        if (!force && !updatePreferences.shouldPrompt(release)) return

        updateDialogShowing = true
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.update_available_title)
            .setMessage(
                getString(
                    R.string.update_available_message,
                    release.versionName,
                    installedVersion
                )
            )
            .setPositiveButton(R.string.update_now) { _, _ ->
                startUpdateDownload(release)
            }
            .setNegativeButton(R.string.update_later) { _, _ ->
                updatePreferences.defer(release.versionName)
            }
            .create()
        dialog.setCancelable(false)
        dialog.setOnDismissListener { updateDialogShowing = false }
        dialog.show()
    }

    private fun startUpdateDownload(release: PublishedRelease) {
        downloadCancelled = false
        var lastProgress = -1
        var lastPersistedProgress = -5
        updatePreferences.recordDownloadState("download_started", release.versionName, 0)
        val message = TextView(this).apply {
            setText(R.string.update_download_indeterminate)
            setTextColor(themedColor(R.attr.paletteTextPrimary))
        }
        val progress = ProgressBar(
            this,
            null,
            android.R.attr.progressBarStyleHorizontal
        ).apply {
            max = 100
            isIndeterminate = true
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(12), dp(24), dp(8))
            addView(
                message,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )
            addView(
                progress,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    dp(32)
                )
            )
            addView(
                com.google.android.material.button.MaterialButton(this@MainActivity).apply {
                    setText(R.string.information_center)
                    setOnClickListener {
                        startActivity(Intent(this@MainActivity, UpdateInformationActivity::class.java))
                    }
                },
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )
        }
        downloadDialogMessage = message
        downloadProgressBar = progress
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.update_download_title)
            .setView(content)
            .setNegativeButton(R.string.update_download_cancel, null)
            .create()
        dialog.setCancelable(false)
        dialog.setOnShowListener {
            dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_NEGATIVE)
                .setOnClickListener {
                    downloadCancelled = true
                    updatePreferences.recordDownloadState(
                        "download_cancelled",
                        release.versionName
                    )
                    downloadThread?.interrupt()
                    dialog.dismiss()
                }
        }
        downloadDialog = dialog
        dialog.show()

        downloadThread = Thread({
            var downloadedFile: File? = null
            var downloadError: IOException? = null
            try {
                downloadedFile = ReleaseApkDownloader(this).download(
                    release,
                    onProgress = { downloadedBytes, totalBytes ->
                        if (totalBytes > 0) {
                            val percent = (downloadedBytes * 100 / totalBytes)
                                .toInt()
                                .coerceIn(0, 100)
                            if (percent != lastProgress) {
                                lastProgress = percent
                                if (percent == 100 || percent - lastPersistedProgress >= 5) {
                                    lastPersistedProgress = percent
                                    updatePreferences.recordDownloadState(
                                        "downloading",
                                        release.versionName,
                                        percent
                                    )
                                }
                                mainHandler.post {
                                    downloadProgressBar?.isIndeterminate = false
                                    downloadProgressBar?.progress = percent
                                    downloadDialogMessage?.text =
                                        getString(R.string.update_download_progress, percent)
                                }
                            }
                        }
                    },
                    isCancelled = { downloadCancelled }
                )
                mainHandler.post {
                    downloadDialogMessage?.setText(R.string.update_download_verifying)
                    downloadProgressBar?.isIndeterminate = true
                }
                ApkUpdateInstaller.verify(this, downloadedFile, release)
                updatePreferences.recordDownloadState(
                    "download_verified",
                    release.versionName,
                    100
                )
            } catch (error: IOException) {
                downloadError = error
                if (!downloadCancelled) {
                    updatePreferences.recordDownloadState(
                        "download_failed",
                        release.versionName
                    )
                }
            } catch (error: SecurityException) {
                downloadError = IOException("O acesso ao arquivo APK foi recusado.", error)
                updatePreferences.recordDownloadState("download_failed", release.versionName)
            }
            mainHandler.post {
                downloadDialog?.dismiss()
                downloadDialog = null
                downloadDialogMessage = null
                downloadProgressBar = null
                if (downloadCancelled) return@post
                if (downloadError != null || downloadedFile == null) {
                    android.util.Log.e(
                        TAG,
                        "A atualização baixada não pôde ser validada.",
                        downloadError
                    )
                    Toast.makeText(
                        this,
                        R.string.update_download_failed,
                        Toast.LENGTH_LONG
                    ).show()
                } else {
                    if (activityResumed) {
                        continueToInstaller(release, downloadedFile)
                    } else {
                        updatePreferences.setPendingInstaller(downloadedFile)
                    }
                }
            }
        }, "release-apk-download").also { it.start() }
    }

    private fun continueToInstaller(release: PublishedRelease, apkFile: File) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !packageManager.canRequestPackageInstalls()
        ) {
            updatePreferences.setPendingInstaller(apkFile)
            val permissionDialog = MaterialAlertDialogBuilder(this)
                .setTitle(R.string.update_install_permission_title)
                .setMessage(R.string.update_install_permission)
                .setPositiveButton(R.string.open_settings) { _, _ ->
                    waitingForInstallPermission = true
                    val settingsIntent = Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        "package:$packageName".toUri()
                    )
                    try {
                        installPermissionSettings.launch(settingsIntent)
                    } catch (error: ActivityNotFoundException) {
                        waitingForInstallPermission = false
                        updatePreferences.clearPendingInstaller()
                        Toast.makeText(
                            this,
                            R.string.update_installer_unavailable,
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
                .setNegativeButton(R.string.update_later) { _, _ ->
                    updatePreferences.defer(release.versionName)
                    updatePreferences.clearPendingInstaller()
                }
                .create()
            permissionDialog.setOnCancelListener {
                updatePreferences.defer(release.versionName)
                updatePreferences.clearPendingInstaller()
            }
            permissionDialog.show()
            return
        }
        launchSystemInstaller(release, apkFile)
    }

    private fun handlePendingInstaller() {
        val apkFile = updatePreferences.pendingInstaller() ?: return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            packageManager.canRequestPackageInstalls()
        ) {
            if (!apkFile.isFile) {
                updatePreferences.clearPendingInstaller()
                Toast.makeText(this, R.string.update_download_failed, Toast.LENGTH_LONG).show()
                return
            }
            val release = updatePreferences.availableRelease()
            if (release != null) {
                try {
                    ApkUpdateInstaller.verify(this, apkFile, release)
                    launchSystemInstaller(release, apkFile)
                } catch (error: IOException) {
                    updatePreferences.clearPendingInstaller()
                    Toast.makeText(this, R.string.update_download_failed, Toast.LENGTH_LONG).show()
                }
            } else {
                updatePreferences.clearPendingInstaller()
                Toast.makeText(this, R.string.update_download_failed, Toast.LENGTH_LONG).show()
            }
        } else {
            updatePreferences.clearPendingInstaller()
            Toast.makeText(this, R.string.update_install_permission_denied, Toast.LENGTH_LONG).show()
        }
    }

    private fun launchSystemInstaller(release: PublishedRelease, apkFile: File) {
        updatePreferences.clearPendingInstaller()
        try {
            startActivity(ApkUpdateInstaller.createInstallIntent(this, apkFile))
            updatePreferences.defer(release.versionName)
            updatePreferences.recordInstallRequested(release.versionName)
        } catch (error: ActivityNotFoundException) {
            Toast.makeText(this, R.string.update_installer_unavailable, Toast.LENGTH_LONG).show()
        } catch (error: IllegalArgumentException) {
            Toast.makeText(this, R.string.update_download_failed, Toast.LENGTH_LONG).show()
        }
    }

    private fun installedVersionName(): String {
        val packageInfo = if (Build.VERSION.SDK_INT >= 33) {
            packageManager.getPackageInfo(
                packageName,
                PackageManager.PackageInfoFlags.of(0)
            )
        } else {
            @Suppress("DEPRECATION")
            packageManager.getPackageInfo(packageName, 0)
        }
        return packageInfo.versionName ?: getString(R.string.unknown_version)
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    private fun updateNotificationNotice() {
        if (!hasNotificationPermission() || !NotificationManagerCompat.from(this).areNotificationsEnabled()) {
            binding.notificationNotice.visibility = android.view.View.VISIBLE
        } else {
            binding.notificationNotice.visibility = android.view.View.GONE
        }
    }

    private fun applySystemBarInsets() {
        applyPaletteSystemBars(window, ThemePreferences(this).selectedPalette())
        val initialLeft = binding.root.paddingLeft
        val initialTop = binding.root.paddingTop
        val initialRight = binding.root.paddingRight
        val initialBottom = binding.root.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, windowInsets ->
            val insets = windowInsets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            view.setPadding(
                initialLeft + insets.left,
                initialTop + insets.top,
                initialRight + insets.right,
                initialBottom + insets.bottom
            )
            windowInsets
        }
    }

    private fun hasNotificationPermission(): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    companion object {
        private const val TAG = "MainActivity"
        private const val MIN_THRESHOLD = 5
        private const val MIN_REPETITIONS = 1
        private const val MAX_REPETITIONS = 5
    }
}

private val AlertType.labelResource: Int
    get() = when (this) {
        AlertType.CONNECTED -> R.string.connected_alert
        AlertType.DISCONNECTED -> R.string.disconnected_alert
        AlertType.LOW_BATTERY -> R.string.low_alert
        AlertType.FULL_BATTERY -> R.string.full_alert
    }
