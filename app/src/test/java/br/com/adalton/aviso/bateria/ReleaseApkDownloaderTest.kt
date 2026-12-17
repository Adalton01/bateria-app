package br.com.adalton.aviso.bateria

import android.content.Context
import android.content.ContextWrapper
import androidx.test.core.app.ApplicationProvider
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.rules.TemporaryFolder
import org.robolectric.annotation.Config
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.io.IOException
import java.net.URL
import java.security.MessageDigest

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ReleaseApkDownloaderTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun `downloads bytes and accepts only matching SHA-256`() {
        MockWebServer().use { server ->
            server.start()
            val payload = "verified-test-apk".toByteArray()
            val digest = payload.sha256()
            server.enqueue(MockResponse().setBody(okio.Buffer().write(payload)))
            val downloader = ReleaseApkDownloader(testContext())

            val file = downloader.download(
                PublishedRelease(
                    "v1.2.0",
                    "1.2.0",
                    localUrl(server.port, "/bateria-app.apk"),
                    digest
                )
            )

            assertArrayEquals(payload, file.readBytes())
            assertTrue(file.name.endsWith(".apk"))
            assertFalse(File(file.parentFile, "1.2.0.apk.part").exists())
        }
    }

    @Test
    fun `removes partial APK when the digest does not match`() {
        MockWebServer().use { server ->
            server.start()
            server.enqueue(MockResponse().setBody("tampered"))
            val downloader = ReleaseApkDownloader(testContext())

            assertThrows(IOException::class.java) {
                downloader.download(
                    PublishedRelease(
                        "v1.2.0",
                        "1.2.0",
                        localUrl(server.port, "/bateria-app.apk"),
                        "0".repeat(64)
                    )
                )
            }

            val updateDirectory = File(temporaryFolder.root, "updates")
            assertFalse(File(updateDirectory, "1.2.0.apk.part").exists())
            assertFalse(File(updateDirectory, "bateria-app-1.2.0.apk").exists())
        }
    }

    @Test
    fun `cancellation aborts download and removes partial APK`() {
        MockWebServer().use { server ->
            server.start()
            val payload = ByteArray(32 * 1024) { 0x4A }
            server.enqueue(MockResponse().setBody(okio.Buffer().write(payload)))
            val downloader = ReleaseApkDownloader(testContext())
            var cancelled = false

            assertThrows(IOException::class.java) {
                downloader.download(
                    PublishedRelease(
                        "v1.2.0",
                        "1.2.0",
                        localUrl(server.port, "/bateria-app.apk"),
                        payload.sha256()
                    ),
                    onProgress = { _, _ -> cancelled = true },
                    isCancelled = { cancelled }
                )
            }

            val updateDirectory = File(temporaryFolder.root, "updates")
            assertFalse(File(updateDirectory, "1.2.0.apk.part").exists())
            assertFalse(File(updateDirectory, "bateria-app-1.2.0.apk").exists())
        }
    }

    @Test
    fun `interrupted response removes partial APK`() {
        MockWebServer().use { server ->
            server.start()
            server.enqueue(
                MockResponse()
                    .setBody(okio.Buffer().write(ByteArray(64 * 1024) { 0x3A }))
                    .setSocketPolicy(SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY)
            )

            assertThrows(IOException::class.java) {
                ReleaseApkDownloader(testContext()).download(
                    PublishedRelease(
                        "v1.2.1",
                        "1.2.1",
                        localUrl(server.port, "/bateria-app.apk"),
                        "a".repeat(64)
                    )
                )
            }

            val updateDirectory = File(temporaryFolder.root, "updates")
            assertFalse(File(updateDirectory, "1.2.1.apk.part").exists())
            assertFalse(File(updateDirectory, "bateria-app-1.2.1.apk").exists())
        }
    }

    @Test
    fun `follows a trusted redirect before validating the APK digest`() {
        MockWebServer().use { server ->
            server.start()
            val payload = "redirected-apk".toByteArray()
            server.enqueue(
                MockResponse()
                    .setResponseCode(302)
                    .addHeader("Location", "/storage/bateria-app.apk")
            )
            server.enqueue(MockResponse().setBody(okio.Buffer().write(payload)))

            val file = ReleaseApkDownloader(testContext()).download(
                PublishedRelease(
                    "v1.2.0",
                    "1.2.0",
                    localUrl(server.port, "/download"),
                    payload.sha256()
                )
            )

            assertArrayEquals(payload, file.readBytes())
            assertTrue(file.exists())
        }
    }

    @Test
    fun `rejects redirects outside trusted GitHub and loopback hosts`() {
        MockWebServer().use { server ->
            server.start()
            server.enqueue(
                MockResponse()
                    .setResponseCode(302)
                    .addHeader("Location", "https://evil.example/malware.apk")
            )

            assertThrows(IOException::class.java) {
                ReleaseApkDownloader(testContext()).download(
                    PublishedRelease(
                        "v1.2.0",
                        "1.2.0",
                        localUrl(server.port, "/download"),
                        "0".repeat(64)
                    )
                )
            }
        }
    }

    private fun testContext(): Context {
        val application = ApplicationProvider.getApplicationContext<Context>()
        return object : ContextWrapper(application) {
            override fun getFilesDir(): File = temporaryFolder.root
        }
    }

    private fun localUrl(port: Int, path: String): String =
        URL("http://127.0.0.1:$port$path").toString()

    private fun ByteArray.sha256(): String =
        MessageDigest.getInstance("SHA-256")
            .digest(this)
            .joinToString("") { byte -> "%02x".format(byte) }
}
