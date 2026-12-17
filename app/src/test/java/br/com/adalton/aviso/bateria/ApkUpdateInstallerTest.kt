package br.com.adalton.aviso.bateria

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ApkUpdateInstallerTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun `rejects downloaded content that is not an APK`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = File(temporaryFolder.root, "invalid.apk").apply {
            writeText("not an Android package")
        }
        val release = PublishedRelease(
            tagName = "v1.2.1",
            versionName = "1.2.1",
            downloadUrl = "https://github.com/Adalton01/bateria-app/releases/download/v1.2.1/bateria-app.apk",
            sha256 = "a".repeat(64)
        )

        val error = assertThrows(IOException::class.java) {
            ApkUpdateInstaller.verify(context, file, release)
        }

        assertTrue(error.message?.contains("não reconheceu o arquivo como APK") == true)
    }
}
