package br.com.adalton.aviso.bateria

import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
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

    private fun releaseJson(downloadUrl: String, digest: String): String =
        """
        {
          "tag_name": "v1.2.0",
          "draft": false,
          "prerelease": false,
          "assets": [{
            "name": "bateria-app.apk",
            "digest": "sha256:$digest",
            "browser_download_url": "$downloadUrl"
          }]
        }
        """.trimIndent()

    private fun localUrl(port: Int, path: String): URL =
        URL("http://127.0.0.1:$port$path")
}
