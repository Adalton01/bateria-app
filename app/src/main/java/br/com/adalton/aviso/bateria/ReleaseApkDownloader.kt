package br.com.adalton.aviso.bateria

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.MalformedURLException
import java.net.URISyntaxException
import java.net.URL
import java.security.MessageDigest

internal class ReleaseApkDownloader(
    context: Context,
    private val connectionFactory: (URL) -> HttpURLConnection = {
        it.openConnection() as HttpURLConnection
    }
) {
    private val updateDirectory = File(context.filesDir, "updates")

    fun download(
        release: PublishedRelease,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit = { _, _ -> },
        isCancelled: () -> Boolean = { false }
    ): File {
        val initialUri = try {
            URL(release.downloadUrl).toURI()
        } catch (error: MalformedURLException) {
            throw IOException("O link de download não é válido.", error)
        } catch (error: URISyntaxException) {
            throw IOException("O link de download não é válido.", error)
        }
        if (!GitHubReleaseClient.isTrustedDownloadUri(initialUri)) {
            throw IOException("O download não aponta para um asset HTTPS do GitHub.")
        }
        val initialUrl = initialUri.toURL()
        if (!updateDirectory.exists() && !updateDirectory.mkdirs()) {
            throw IOException("Não foi possível criar o diretório privado de atualização.")
        }

        val temporaryFile = File(updateDirectory, "${release.versionName}.apk.part")
        val downloadedFile = File(updateDirectory, "bateria-app-${release.versionName}.apk")
        var completed = false
        var connection: HttpURLConnection? = null
        try {
            connection = openFollowingRedirects(initialUrl)
            val responseCode = connection.responseCode
            if (responseCode != HttpURLConnection.HTTP_OK) {
                throw IOException("O servidor do APK retornou HTTP $responseCode.")
            }
            val totalBytes = connection.contentLength.toLong()
            if (totalBytes > MAX_APK_BYTES) {
                throw IOException("O APK excede o limite de tamanho permitido.")
            }
            val digest = MessageDigest.getInstance("SHA-256")
            var downloadedBytes = 0L
            connection.inputStream.buffered().use { input ->
                FileOutputStream(temporaryFile).buffered().use { output ->
                    val buffer = ByteArray(BUFFER_SIZE)
                    while (true) {
                        if (isCancelled() || Thread.currentThread().isInterrupted) {
                            throw IOException("O download foi cancelado.")
                        }
                        val read = input.read(buffer)
                        if (read < 0) break
                        downloadedBytes += read
                        if (downloadedBytes > MAX_APK_BYTES) {
                            throw IOException("O APK excede o limite de tamanho permitido.")
                        }
                        digest.update(buffer, 0, read)
                        output.write(buffer, 0, read)
                        onProgress(downloadedBytes, totalBytes)
                    }
                }
            }
            if (totalBytes >= 0 && downloadedBytes != totalBytes) {
                throw IOException("O download terminou antes do tamanho informado pelo servidor.")
            }
            val actualSha256 = digest.digest().toHexString()
            if (!actualSha256.equals(release.sha256, ignoreCase = true)) {
                throw IOException("O SHA-256 baixado não corresponde ao digest do Release.")
            }
            if (downloadedFile.exists() && !downloadedFile.delete()) {
                throw IOException("Não foi possível substituir o APK anterior.")
            }
            if (!temporaryFile.renameTo(downloadedFile)) {
                throw IOException("Não foi possível finalizar o APK baixado.")
            }
            completed = true
            return downloadedFile
        } finally {
            connection?.disconnect()
            if (!completed) temporaryFile.delete()
        }
    }

    private fun openFollowingRedirects(initialUrl: URL): HttpURLConnection {
        var currentUrl = initialUrl
        repeat(MAX_REDIRECTS + 1) {
            if (!GitHubReleaseClient.isTrustedDownloadUri(currentUrl.toURI())) {
                throw IOException("O redirecionamento saiu dos hosts de download confiáveis.")
            }
            val connection = connectionFactory(currentUrl).apply {
                instanceFollowRedirects = false
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MILLIS
                readTimeout = READ_TIMEOUT_MILLIS
                setRequestProperty("Accept", "application/vnd.android.package-archive")
                setRequestProperty("User-Agent", "AvisoDeBateria-Android")
            }
            val responseCode = connection.responseCode
            if (responseCode in REDIRECT_CODES) {
                val location = connection.getHeaderField("Location")
                connection.disconnect()
                if (location.isNullOrBlank()) {
                    throw IOException("O servidor redirecionou sem informar o destino.")
                }
                currentUrl = URL(currentUrl, location)
            } else {
                return connection
            }
        }
        throw IOException("O servidor excedeu o limite de redirecionamentos.")
    }

    private fun ByteArray.toHexString(): String =
        joinToString(separator = "") { byte -> "%02x".format(byte) }

    private companion object {
        const val BUFFER_SIZE = 8 * 1024
        const val MAX_APK_BYTES = 150L * 1024L * 1024L
        const val MAX_REDIRECTS = 5
        const val CONNECT_TIMEOUT_MILLIS = 15_000
        const val READ_TIMEOUT_MILLIS = 30_000
        val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)
    }
}
