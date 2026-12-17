package br.com.adalton.aviso.bateria

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.content.pm.PackageInfoCompat
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import java.io.IOException
import java.util.concurrent.TimeUnit

internal class UpdateCheckWorker(
    appContext: Context,
    workerParameters: WorkerParameters
) : Worker(appContext, workerParameters) {
    override fun doWork(): Result {
        val isManual = inputData.getBoolean(KEY_IS_MANUAL, false)
        return try {
            val release = GitHubReleaseClient().fetchLatest()
            val installedVersion = installedVersionName()
            if (ReleaseVersion.compare(release.versionName, installedVersion) > 0) {
                UpdatePreferences(applicationContext).saveAvailable(release)
                UpdatePreferences(applicationContext).recordCheck(
                    STATUS_AVAILABLE,
                    release.versionName
                )
                sendStatus(STATUS_AVAILABLE, isManual)
            } else {
                UpdatePreferences(applicationContext).clearAvailable()
                UpdatePreferences(applicationContext).recordCheck(STATUS_NONE)
                sendStatus(STATUS_NONE, isManual)
            }
            Result.success()
        } catch (error: NoPublishedReleaseException) {
            UpdatePreferences(applicationContext).clearAvailable()
            UpdatePreferences(applicationContext).recordCheck(STATUS_NO_RELEASE)
            sendStatus(STATUS_NO_RELEASE, isManual)
            Result.success()
        } catch (error: IOException) {
            Log.w(TAG, "Não foi possível verificar GitHub Releases.", error)
            UpdatePreferences(applicationContext).recordCheck(STATUS_ERROR)
            sendStatus(STATUS_ERROR, isManual, error.message)
            Result.success()
        }
    }

    private fun installedVersionName(): String {
        val packageManager = applicationContext.packageManager
        val packageInfo = if (Build.VERSION.SDK_INT >= 33) {
            packageManager.getPackageInfo(
                applicationContext.packageName,
                PackageManager.PackageInfoFlags.of(0)
            )
        } else {
            @Suppress("DEPRECATION")
            packageManager.getPackageInfo(applicationContext.packageName, 0)
        }
        return packageInfo.versionName
            ?: throw IOException("Não foi possível determinar a versão instalada.")
    }

    private fun sendStatus(
        status: String,
        isManual: Boolean,
        errorMessage: String? = null
    ) {
        val intent = Intent(ACTION_CHECK_COMPLETE)
            .setPackage(applicationContext.packageName)
            .putExtra(EXTRA_STATUS, status)
            .putExtra(EXTRA_IS_MANUAL, isManual)
        if (!errorMessage.isNullOrBlank()) {
            intent.putExtra(EXTRA_ERROR_MESSAGE, errorMessage.take(MAX_ERROR_MESSAGE_LENGTH))
        }
        applicationContext.sendBroadcast(intent)
    }

    companion object {
        const val ACTION_CHECK_COMPLETE =
            "br.com.adalton.aviso.bateria.action.UPDATE_CHECK_COMPLETE"
        const val EXTRA_STATUS = "status"
        const val EXTRA_IS_MANUAL = "is_manual"
        const val EXTRA_ERROR_MESSAGE = "error_message"
        const val STATUS_AVAILABLE = "available"
        const val STATUS_NONE = "none"
        const val STATUS_NO_RELEASE = "no_release"
        const val STATUS_ERROR = "error"
        const val KEY_IS_MANUAL = "is_manual"
        private const val MAX_ERROR_MESSAGE_LENGTH = 200

        private const val TAG = "UpdateCheckWorker"
    }
}

internal object UpdateCheckScheduler {
    private const val PERIODIC_WORK_NAME = "github-release-check-periodic"
    private const val ONE_TIME_WORK_NAME = "github-release-check-once"

    fun schedulePeriodic(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = PeriodicWorkRequestBuilder<UpdateCheckWorker>(24, TimeUnit.HOURS)
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            PERIODIC_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    fun checkNow(context: Context, manual: Boolean) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = OneTimeWorkRequestBuilder<UpdateCheckWorker>()
            .setConstraints(constraints)
            .setInputData(workDataOf(UpdateCheckWorker.KEY_IS_MANUAL to manual))
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            ONE_TIME_WORK_NAME,
            if (manual) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
            request
        )
    }
}
