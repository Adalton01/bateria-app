package br.com.adalton.aviso.bateria

import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.MalformedURLException
import java.net.HttpURLConnection
import java.net.URISyntaxException
import java.net.URL

internal class NoPublishedReleaseException :
    IOException("Nenhum GitHub Release público foi encontrado.")

internal class GitHubReleaseClient(
    private val endpoint: URL = URL(LATEST_RELEASE_URL),
    private val connectionFactory: (URL) -> HttpURLConnection = {
        it.openConnection() as HttpURLConnection
    }
) {
    fun fetchLatest(): PublishedRelease {
        requireAllowedApiEndpoint(endpoint)
        val connection = connectionFactory(endpoint).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MILLIS
            readTimeout = READ_TIMEOUT_MILLIS
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            setRequestProperty("User-Agent", "AvisoDeBateria-Android")
        }
        try {
            val responseCode = connection.responseCode
            if (responseCode == HttpURLConnection.HTTP_NOT_FOUND) {
                throw NoPublishedReleaseException()
            }
            if (responseCode != HttpURLConnection.HTTP_OK) {
                throw IOException("GitHub Releases retornou HTTP $responseCode.")
            }
            val payload = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            return parseRelease(payload)
        } catch (error: JSONException) {
            throw IOException("Resposta inválida da API do GitHub Releases.", error)
        } finally {
            connection.disconnect()
        }
    }

    private fun parseRelease(payload: String): PublishedRelease {
        val release = JSONObject(payload)
        if (release.optBoolean("draft") || release.optBoolean("prerelease")) {
            throw IOException("A versão publicada não é um Release estável.")
        }
        val tag = release.optString("tag_name")
            .takeIf(String::isNotBlank)
            ?: throw IOException("O GitHub Release não contém tag_name.")
        val versionName = ReleaseVersion.normalize(tag)
        val assets = release.optJSONArray("assets")
            ?: throw IOException("O GitHub Release não contém assets.")
        val apkAssets = (0 until assets.length())
            .map(assets::getJSONObject)
        val apk = apkAssets.firstOrNull { it.optString("name") == APK_ASSET_NAME }
            ?: apkAssets.firstOrNull { it.optString("name").endsWith(".apk", ignoreCase = true) }
            ?: throw IOException("O GitHub Release não contém um asset APK.")
        val digest = SHA256_PREFIX.find(apk.optString("digest"))
            ?.groupValues
            ?.get(1)
            ?.lowercase()
            ?: throw IOException("O GitHub Release não informa o SHA-256 do APK.")
        val downloadUrl = apk.optString("browser_download_url")
            .takeIf(String::isNotBlank)
            ?: throw IOException("O asset do GitHub Release não contém browser_download_url.")
        val downloadUri = try {
            URL(downloadUrl).toURI()
        } catch (error: MalformedURLException) {
            throw IOException("O link do APK do GitHub Release é inválido.", error)
        } catch (error: URISyntaxException) {
            throw IOException("O link do APK do GitHub Release é inválido.", error)
        }
        if (!isTrustedDownloadUri(downloadUri)) {
            throw IOException("O link do APK não aponta para um host HTTPS confiável.")
        }

        return PublishedRelease(tag, versionName, downloadUri.toString(), digest)
    }

    private fun requireAllowedApiEndpoint(url: URL) {
        val isProductionEndpoint =
            url.protocol == "https" && url.host.equals("api.github.com", ignoreCase = true)
        if (!isProductionEndpoint && !isLoopback(url.host)) {
            throw IOException("A consulta de versões deve usar a API HTTPS do GitHub.")
        }
    }

    companion object {
        const val APK_ASSET_NAME = "bateria-app.apk"
        private const val LATEST_RELEASE_URL =
            "https://api.github.com/repos/Adalton01/bateria-app/releases/latest"
        private const val CONNECT_TIMEOUT_MILLIS = 10_000
        private const val READ_TIMEOUT_MILLIS = 20_000
        private val SHA256_PREFIX = Regex("^sha256:([a-fA-F0-9]{64})$")

        internal fun isTrustedDownloadUri(uri: java.net.URI): Boolean {
            val host = uri.host ?: return false
            val isHttps = uri.scheme.equals("https", ignoreCase = true)
            val isGithubAssetHost =
                host.equals("github.com", ignoreCase = true) ||
                    host.lowercase().endsWith(".githubusercontent.com")
            return (isHttps && isGithubAssetHost) ||
                (isLoopback(host) && uri.scheme.equals("http", ignoreCase = true))
        }

        private fun isLoopback(host: String): Boolean =
            host.equals("localhost", ignoreCase = true) ||
                host == "127.0.0.1" ||
                host == "[::1]" ||
                host == "::1"
    }
}
