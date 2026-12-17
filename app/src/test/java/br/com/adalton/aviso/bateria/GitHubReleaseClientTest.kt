package br.com.adalton.aviso.bateria

import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.net.URL

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GitHubReleaseClientTest {
    @Test
    fun `compares numeric version components rather than strings`() {
        assertTrue(ReleaseVersion.compare("v1.10.0", "1.9.9") > 0)
        assertEquals(0, ReleaseVersion.compare("1.2.0", "1.2.0"))
        assertTrue(ReleaseVersion.compare("1.2.1", "1.2.0") > 0)
        assertEquals(0, ReleaseVersion.compare("v1.2.3", "1.2.3"))
        assertTrue(ReleaseVersion.compare("1.2.3", "1.2.4") < 0)
        assertTrue(ReleaseVersion.compare("1.1.0", "1.0") > 0)
    }

    @Test
    fun `fetches the latest stable APK and its digest`() {
        MockWebServer().use { server ->
            server.start()
            val digest = "a".repeat(64)
            server.enqueue(
                MockResponse().setBody(
                    releaseJson(
                        localUrl(server.port, "/bateria-app.apk").toString(),
                        digest
                    )
                )
            )

            val release = GitHubReleaseClient(
                localUrl(server.port, "/repos/test/releases/latest")
            ).fetchLatest()

            assertEquals("v1.2.0", release.tagName)
            assertEquals("1.2.0", release.versionName)
            assertEquals(digest, release.sha256)
            assertEquals("/repos/test/releases/latest", server.takeRequest().path)
        }
    }

    @Test
    fun `accepts a public APK asset with a versioned filename`() {
        MockWebServer().use { server ->
            server.start()
            val digest = "b".repeat(64)
            server.enqueue(
                MockResponse().setBody(
                    releaseJson(
                        localUrl(server.port, "/AvisoDeBateria-v1.2.0.apk").toString(),
                        digest,
                        "AvisoDeBateria-v1.2.0.apk"
                    )
                )
            )

            val release = GitHubReleaseClient(
                localUrl(server.port, "/repos/test/releases/latest")
            ).fetchLatest()

            assertEquals("v1.2.0", release.tagName)
            assertEquals("1.2.0", release.versionName)
            assertEquals(digest, release.sha256)
            assertEquals(
                "/AvisoDeBateria-v1.2.0.apk",
                URL(release.downloadUrl).path
            )
        }
    }

    @Test
    fun `prefers canonical asset when both canonical and versioned APKs exist`() {
        MockWebServer().use { server ->
            server.start()
            val digest = "c".repeat(64)
            val canonicalUrl = localUrl(server.port, "/bateria-app.apk")
            val versionedUrl = localUrl(server.port, "/AvisoDeBateria-v1.2.1.apk")
            server.enqueue(
                MockResponse().setBody(
                    """
                    {
                      "tag_name":"v1.2.1",
                      "draft":false,
                      "prerelease":false,
                      "assets":[
                        {"name":"AvisoDeBateria-v1.2.1.apk","digest":"sha256:$digest","browser_download_url":"$versionedUrl"},
                        {"name":"bateria-app.apk","digest":"sha256:$digest","browser_download_url":"$canonicalUrl"}
                      ]
                    }
                    """.trimIndent()
                )
            )

            val release = GitHubReleaseClient(
                localUrl(server.port, "/repos/test/releases/latest")
            ).fetchLatest()

            assertEquals("1.2.1", release.versionName)
            assertEquals(canonicalUrl.toString(), release.downloadUrl)
        }
    }

    @Test(expected = IOException::class)
    fun `rejects releases without a verifiable APK asset`() {
        MockWebServer().use { server ->
            server.start()
            server.enqueue(
                MockResponse().setBody(
                    """{"tag_name":"v1.2.0","draft":false,"prerelease":false,"assets":[]}"""
                )
            )
            GitHubReleaseClient(localUrl(server.port, "/releases/latest")).fetchLatest()
        }
    }

    @Test
    fun `rejects a release without an assets field`() {
        MockWebServer().use { server ->
            server.start()
            server.enqueue(
                MockResponse().setBody(
                    """{"tag_name":"v1.2.1","draft":false,"prerelease":false}"""
                )
            )

            val error = assertThrows(IOException::class.java) {
                GitHubReleaseClient(localUrl(server.port, "/releases/latest")).fetchLatest()
            }

            assertEquals("O GitHub Release não contém assets.", error.message)
        }
    }

    @Test
    fun `reports non-success HTTP response code`() {
        MockWebServer().use { server ->
            server.start()
            server.enqueue(MockResponse().setResponseCode(503))

            val error = assertThrows(IOException::class.java) {
                GitHubReleaseClient(localUrl(server.port, "/releases/latest")).fetchLatest()
            }

            assertEquals("GitHub Releases retornou HTTP 503.", error.message)
        }
    }

    @Test
    fun `reports malformed release JSON with parser cause`() {
        MockWebServer().use { server ->
            server.start()
            server.enqueue(MockResponse().setBody("{invalid"))

            val error = assertThrows(IOException::class.java) {
                GitHubReleaseClient(localUrl(server.port, "/releases/latest")).fetchLatest()
            }

            assertEquals("Resposta inválida da API do GitHub Releases.", error.message)
            assertTrue(error.cause is org.json.JSONException)
        }
    }

    @Test(expected = NoPublishedReleaseException::class)
    fun `reports when the repository has no public release yet`() {
        MockWebServer().use { server ->
            server.start()
            server.enqueue(MockResponse().setResponseCode(404))
            GitHubReleaseClient(localUrl(server.port, "/releases/latest")).fetchLatest()
        }
    }

    @Test(expected = IOException::class)
    fun `rejects prerelease tags`() {
        MockWebServer().use { server ->
            server.start()
            server.enqueue(
                MockResponse().setBody(
                    """{"tag_name":"v1.2.0-rc.1","draft":false,"prerelease":false,"assets":[]}"""
                )
            )
            GitHubReleaseClient(localUrl(server.port, "/releases/latest")).fetchLatest()
        }
    }

    private fun releaseJson(
        downloadUrl: String,
        digest: String,
        assetName: String = "bateria-app.apk"
    ): String =
        """
        {
          "tag_name": "v1.2.0",
          "draft": false,
          "prerelease": false,
          "assets": [{
            "name": "$assetName",
            "digest": "sha256:$digest",
            "browser_download_url": "$downloadUrl"
          }]
        }
        """.trimIndent()

    private fun localUrl(port: Int, path: String): URL =
        URL("http://127.0.0.1:$port$path")
}
