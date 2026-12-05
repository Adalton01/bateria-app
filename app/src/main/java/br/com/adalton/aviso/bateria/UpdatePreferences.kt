package br.com.adalton.aviso.bateria

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import java.io.File

internal data class UpdateHistoryEntry(
    val timestampMillis: Long,
    val event: String,
    val version: String?
)

internal class UpdatePreferences(context: Context) {
    private val preferences =
        context.getSharedPreferences("release_update_state", Context.MODE_PRIVATE)

    fun saveAvailable(release: PublishedRelease) {
        preferences.edit {
            putString(KEY_TAG, release.tagName)
            putString(KEY_VERSION, release.versionName)
            putString(KEY_URL, release.downloadUrl)
            putString(KEY_SHA256, release.sha256)
        }
    }

    fun availableRelease(): PublishedRelease? {
        val tag = preferences.getString(KEY_TAG, null) ?: return null
        val version = preferences.getString(KEY_VERSION, null) ?: return null
        val url = preferences.getString(KEY_URL, null) ?: return null
        val sha256 = preferences.getString(KEY_SHA256, null) ?: return null
        return PublishedRelease(tag, version, url, sha256)
    }

    fun clearAvailable() {
        preferences.edit {
            remove(KEY_TAG)
            remove(KEY_VERSION)
            remove(KEY_URL)
            remove(KEY_SHA256)
        }
    }

    fun defer(versionName: String, nowMillis: Long = System.currentTimeMillis()) {
        preferences.edit {
            putString(KEY_DEFERRED_VERSION, versionName)
            putLong(KEY_DEFERRED_UNTIL, nowMillis + DEFER_DURATION_MILLIS)
        }
    }

    fun shouldPrompt(
        release: PublishedRelease,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean =
        preferences.getString(KEY_DEFERRED_VERSION, null) != release.versionName ||
            nowMillis >= preferences.getLong(KEY_DEFERRED_UNTIL, 0L)

    fun setPendingInstaller(file: File) {
        preferences.edit {
            putString(KEY_PENDING_INSTALLER, file.absolutePath)
        }
    }

    fun pendingInstaller(): File? =
        preferences.getString(KEY_PENDING_INSTALLER, null)?.let(::File)

    fun clearPendingInstaller() {
        preferences.edit {
            remove(KEY_PENDING_INSTALLER)
        }
    }

    fun recordCheck(status: String, version: String? = null, nowMillis: Long = System.currentTimeMillis()) {
        preferences.edit {
            putLong(KEY_LAST_CHECK_AT, nowMillis)
            putString(KEY_LAST_CHECK_STATUS, status)
            if (status == UpdateCheckWorker.STATUS_AVAILABLE && version != null) {
                putString(KEY_AVAILABLE_VERSION, version)
            } else if (status != UpdateCheckWorker.STATUS_ERROR) {
                remove(KEY_AVAILABLE_VERSION)
            }
        }
        recordHistory("check_$status", version, nowMillis)
    }

    fun lastCheckAt(): Long? =
        preferences.getLong(KEY_LAST_CHECK_AT, 0L).takeIf { it > 0L }

    fun lastCheckStatus(): String? =
        preferences.getString(KEY_LAST_CHECK_STATUS, null)

    fun availableVersion(): String? =
        availableRelease()?.versionName ?: preferences.getString(KEY_AVAILABLE_VERSION, null)

    fun downloadStatus(): String? =
        preferences.getString(KEY_DOWNLOAD_STATUS, null)

    fun downloadProgress(): Int? =
        if (preferences.contains(KEY_DOWNLOAD_PROGRESS)) {
            preferences.getInt(KEY_DOWNLOAD_PROGRESS, 0).coerceIn(0, 100)
        } else {
            null
        }

    fun recordDownloadState(
        state: String,
        version: String?,
        progress: Int? = null,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        preferences.edit {
            putString(KEY_DOWNLOAD_STATUS, state)
            if (progress == null) remove(KEY_DOWNLOAD_PROGRESS)
            else putInt(KEY_DOWNLOAD_PROGRESS, progress.coerceIn(0, 100))
        }
        if (state in HISTORY_DOWNLOAD_EVENTS) recordHistory(state, version, nowMillis)
    }

    fun recordInstallRequested(version: String, nowMillis: Long = System.currentTimeMillis()) {
        recordHistory(EVENT_INSTALL_REQUESTED, version, nowMillis)
    }

    fun recordInstalledVersion(version: String, nowMillis: Long = System.currentTimeMillis()) {
        val previousVersion = preferences.getString(KEY_LAST_INSTALLED_VERSION, null)
        if (previousVersion != null && previousVersion != version) {
            recordHistory(EVENT_INSTALL_CONFIRMED, version, nowMillis)
        }
        preferences.edit {
            putString(KEY_LAST_INSTALLED_VERSION, version)
        }
    }

    fun history(): List<UpdateHistoryEntry> =
        preferences.getString(KEY_HISTORY, null)
            ?.lineSequence()
            ?.mapNotNull { encoded ->
                val parts = encoded.split(HISTORY_SEPARATOR, limit = 3)
                val timestamp = parts.firstOrNull()?.toLongOrNull()
                if (parts.size != 3 || timestamp == null) {
                    Log.w(TAG, "Ignorando registro de histórico de atualização inválido.")
                    null
                } else {
                    UpdateHistoryEntry(timestamp, parts[1], parts[2].ifEmpty { null })
                }
            }
            ?.toList()
            .orEmpty()
            .asReversed()

    private fun recordHistory(
        event: String,
        version: String?,
        nowMillis: Long
    ) {
        val entry = listOf(nowMillis, event, version.orEmpty()).joinToString(HISTORY_SEPARATOR)
        val history = preferences.getString(KEY_HISTORY, null)
            ?.lineSequence()
            ?.filter(String::isNotBlank)
            ?.toList()
            .orEmpty()
        preferences.edit {
            putString(KEY_HISTORY, (history + entry).takeLast(MAX_HISTORY_ENTRIES).joinToString("\n"))
        }
    }

    companion object {
        const val KEY_TAG = "available_tag"
        const val KEY_VERSION = "available_version"
        const val KEY_URL = "available_url"
        const val KEY_SHA256 = "available_sha256"
        const val KEY_DEFERRED_VERSION = "deferred_version"
        const val KEY_DEFERRED_UNTIL = "deferred_until"
        const val KEY_PENDING_INSTALLER = "pending_installer"
        const val KEY_LAST_CHECK_AT = "last_check_at"
        const val KEY_LAST_CHECK_STATUS = "last_check_status"
        const val KEY_AVAILABLE_VERSION = "available_version"
        const val KEY_DOWNLOAD_STATUS = "download_status"
        const val KEY_DOWNLOAD_PROGRESS = "download_progress"
        const val KEY_LAST_INSTALLED_VERSION = "last_installed_version"
        const val KEY_HISTORY = "update_history"
        const val DEFER_DURATION_MILLIS = 24 * 60 * 60 * 1000L
        const val EVENT_INSTALL_REQUESTED = "install_requested"
        const val EVENT_INSTALL_CONFIRMED = "install_confirmed"
        private const val HISTORY_SEPARATOR = "|"
        private const val MAX_HISTORY_ENTRIES = 20
        private const val TAG = "UpdatePreferences"
        private val HISTORY_DOWNLOAD_EVENTS = setOf(
            "download_started",
            "download_cancelled",
            "download_failed",
            "download_verified"
        )
    }
}
