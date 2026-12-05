package br.com.adalton.aviso.bateria

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.format.DateFormat
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import br.com.adalton.aviso.bateria.databinding.ActivityUpdateInformationBinding
import java.util.Date

class UpdateInformationActivity : AppCompatActivity() {
    private lateinit var binding: ActivityUpdateInformationBinding
    private val updatePreferences by lazy { UpdatePreferences(this) }
    private val mainHandler = Handler(Looper.getMainLooper())
    private val refreshRunnable = object : Runnable {
        override fun run() {
            if (!isFinishing && !isDestroyed) {
                renderInformation()
                mainHandler.postDelayed(this, INFORMATION_REFRESH_MILLIS)
            }
        }
    }

    private val updateStatusReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            renderInformation()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(ThemePreferences(this).selectedPalette().themeResource)
        super.onCreate(savedInstanceState)
        binding = ActivityUpdateInformationBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applyPaletteSystemBars(window, ThemePreferences(this).selectedPalette())
        binding.informationBackButton.setOnClickListener { finish() }
    }

    override fun onResume() {
        super.onResume()
        ContextCompat.registerReceiver(
            this,
            updateStatusReceiver,
            IntentFilter(UpdateCheckWorker.ACTION_CHECK_COMPLETE),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        renderInformation()
        mainHandler.postDelayed(refreshRunnable, INFORMATION_REFRESH_MILLIS)
    }

    override fun onPause() {
        mainHandler.removeCallbacks(refreshRunnable)
        unregisterReceiver(updateStatusReceiver)
        super.onPause()
    }

    private fun renderInformation() {
        binding.infoAppVersion.text = getString(
            R.string.information_installed_version,
            installedVersionName()
        )
        binding.infoMonitoring.text = getString(
            if (AppPreferences(this).load().monitoringEnabled) {
                R.string.information_monitoring_on
            } else {
                R.string.information_monitoring_off
            }
        )
        val checkedAt = updatePreferences.lastCheckAt()
        binding.infoLastCheck.text = checkedAt?.let {
            getString(
                R.string.information_last_check,
                java.text.DateFormat.getDateTimeInstance().format(Date(it))
            )
        } ?: getString(R.string.information_never_checked)
        binding.infoCheckResult.text = checkResultText()
        binding.infoAvailableUpdate.text = updatePreferences.availableVersion()?.let {
            getString(R.string.information_available_version, it)
        } ?: getString(R.string.information_no_update)
        binding.infoDownloadState.text = getString(
            R.string.information_download,
            downloadStateText()
        )
        binding.infoHistory.text = historyText()
    }

    private fun checkResultText(): String = when (updatePreferences.lastCheckStatus()) {
        UpdateCheckWorker.STATUS_AVAILABLE ->
            getString(
                R.string.information_check_available,
                updatePreferences.availableVersion().orEmpty()
            )
        UpdateCheckWorker.STATUS_NONE -> getString(R.string.information_check_current)
        UpdateCheckWorker.STATUS_NO_RELEASE -> getString(R.string.information_check_no_release)
        UpdateCheckWorker.STATUS_ERROR -> getString(R.string.information_check_failed)
        else -> getString(R.string.information_check_unknown)
    }

    private fun downloadStateText(): String {
        val state = updatePreferences.downloadStatus() ?: return getString(R.string.information_no_download)
        val progress = updatePreferences.downloadProgress()
        return when (state) {
            "downloading" -> getString(
                R.string.information_download_progress,
                progress ?: 0
            )
            "download_started" -> getString(R.string.information_download_started)
            "download_cancelled" -> getString(R.string.information_download_cancelled)
            "download_failed" -> getString(R.string.information_download_failed)
            "download_verified" -> getString(R.string.information_download_verified)
            else -> state
        }
    }

    private fun historyText(): String {
        val records = updatePreferences.history()
        if (records.isEmpty()) return getString(R.string.information_history_empty)
        return records.joinToString(separator = "\n") { entry ->
            val eventText = getString(
                when (entry.event) {
                    "check_${UpdateCheckWorker.STATUS_AVAILABLE}" -> R.string.history_available
                    "check_${UpdateCheckWorker.STATUS_NONE}" -> R.string.history_current
                    "check_${UpdateCheckWorker.STATUS_NO_RELEASE}" -> R.string.history_no_release
                    "check_${UpdateCheckWorker.STATUS_ERROR}" -> R.string.history_check_failed
                    "download_started" -> R.string.history_download_started
                    "download_cancelled" -> R.string.history_download_cancelled
                    "download_failed" -> R.string.history_download_failed
                    "download_verified" -> R.string.history_download_verified
                    UpdatePreferences.EVENT_INSTALL_REQUESTED -> R.string.history_install_requested
                    UpdatePreferences.EVENT_INSTALL_CONFIRMED -> R.string.history_install_confirmed
                    else -> R.string.information_check_unknown
                }
            )
            val suffix = entry.version?.let {
                getString(R.string.history_version_suffix, it)
            }.orEmpty()
            getString(
                R.string.history_entry,
                java.text.DateFormat.getDateTimeInstance(
                    java.text.DateFormat.SHORT,
                    java.text.DateFormat.SHORT
                ).format(Date(entry.timestampMillis)),
                eventText,
                suffix
            )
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

    private companion object {
        const val INFORMATION_REFRESH_MILLIS = 1_000L
    }
}
