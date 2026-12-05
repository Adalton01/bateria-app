package br.com.adalton.aviso.bateria

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import java.io.File
import java.io.IOException
import java.security.MessageDigest

internal object ApkUpdateInstaller {
    fun verify(context: Context, apkFile: File, release: PublishedRelease) {
        if (!apkFile.isFile || apkFile.length() == 0L) {
            throw IOException("O APK baixado está vazio ou não existe.")
        }
        val packageManager = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }
        val archiveInfo = packageManager.getPackageArchiveInfo(apkFile.absolutePath, flags)
            ?: throw IOException("O Android não reconheceu o arquivo como APK.")
        if (archiveInfo.packageName != context.packageName) {
            throw IOException("O APK pertence a outro aplicativo.")
        }
        if (archiveInfo.versionName != release.versionName) {
            throw IOException("A versão do APK não corresponde à tag do GitHub Release.")
        }
        val installedInfo = getInstalledPackageInfo(packageManager, context.packageName, flags)
        if (PackageInfoCompat.getLongVersionCode(archiveInfo) <=
            PackageInfoCompat.getLongVersionCode(installedInfo)
        ) {
            throw IOException("O APK não é uma versão mais recente que a instalada.")
        }
        val archiveSigners = signingCertificates(archiveInfo)
        val installedSigners = signingCertificates(installedInfo)
        if (archiveSigners.isEmpty() || archiveSigners != installedSigners) {
            throw IOException("A assinatura do APK não corresponde à assinatura instalada.")
        }
    }

    fun createInstallIntent(context: Context, apkFile: File): Intent {
        val uri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, APK_MIME_TYPE)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    private fun getInstalledPackageInfo(
        packageManager: PackageManager,
        packageName: String,
        flags: Int
    ): PackageInfo {
        if (Build.VERSION.SDK_INT >= 33) {
            return packageManager.getPackageInfo(
                packageName,
                PackageManager.PackageInfoFlags.of(flags.toLong())
            )
        }
        @Suppress("DEPRECATION")
        return packageManager.getPackageInfo(packageName, flags)
    }

    @Suppress("DEPRECATION")
    private fun signingCertificates(packageInfo: PackageInfo): Set<String> {
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            packageInfo.signingInfo?.apkContentsSigners
        } else {
            packageInfo.signatures
        }
        return signatures
            ?.map { signature -> MessageDigest.getInstance("SHA-256").digest(signature.toByteArray()).toHexString() }
            ?.toSet()
            .orEmpty()
    }

    private fun ByteArray.toHexString(): String =
        joinToString(separator = "") { byte -> "%02x".format(byte) }

    private const val APK_MIME_TYPE = "application/vnd.android.package-archive"
}
