package com.mochyy.mochymusic.core.updater

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.mochyy.mochymusic.BuildConfig
import com.mochyy.mochymusic.ui.screens.update.maybeNotifyUpdate
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

@RunWith(AndroidJUnit4::class)
class OpusUpdateDeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val settings = context.getSharedPreferences("opus_update_qa", Context.MODE_PRIVATE)

    @Test fun offerDownloadAndOpenInstaller() = runBlocking {
        assumeTrue(BuildConfig.OPUS_QA_BUILD)
        val installed = ApkVerifier.installedIdentity(context)
        assertEquals(1000L, installed.versionCode)
        assertTrue(settings.edit().putString("library_marker", "opus-qa").commit())
        saveAutoUpdateCheckSetting(context, false)

        // Check Android's real archive parser against signed APK fixtures. The catalog
        // that ships in OPUS continues to allow only canonical GitHub URLs.
        val valid = fixture("next.apk")
        val asset = valid.asAsset("OPUS-1.0.1-dev.1-universal-foss.apk", installed.certificates.single())
        val manifest = OpusUpdateManifest(
            1, "opus-v1.0.1-dev.1", "1.0.1-dev.1", 1001, "development", "a".repeat(40), listOf(asset),
        )
        val device = UpdateDevice(context.packageName, "foss", Build.SUPPORTED_ABIS.toList(),
            Build.VERSION.SDK_INT, installed.versionCode, installed.certificates)
        val parsed = readManifest(Json.encodeToString(manifest), manifest.tag, UpdateChannel.Development)
        val candidate = selectApk(parsed, device, mapOf(asset.name to asset.size))
        val release = GithubRelease("OPUS 1.0.1-dev.1", manifest.tag, manifest.version, manifest.versionCode,
            "Notas OPUS de prueba", "$OpusReleasePage/tag/${manifest.tag}", "", UpdateChannel.Development, candidate)
        assertEquals(UpdateState.Available(release), UpdateCatalog(installed.versionCode, listOf(release)).latest(UpdateChannel.Development))

        for (name in listOf("different-key.apk", "wrong-package.apk", "previous.apk")) {
            val file = fixture(name)
            val metadata = release.copy(apk = file.asAsset(asset.name, installed.certificates.single()))
            assertFalse(name, ApkVerifier.verifyUpdateApk(context, file, metadata))
            file.delete()
        }
        assertFalse(ApkVerifier.verifyUpdateApk(context, valid, release.copy(apk = asset.copy(sha256 = "0".repeat(64)))))
        val damaged = valid.copyTo(ApkVerifier.safeApkFile(context, "damaged.apk"), overwrite = true)
        java.io.RandomAccessFile(damaged, "rw").use { archive ->
            archive.seek(damaged.length() / 2)
            val original = archive.read()
            archive.seek(damaged.length() / 2)
            archive.write(original xor 1)
        }
        assertFalse(ApkVerifier.verifyUpdateApk(context, damaged, release))
        damaged.delete()

        val downloaded = downloadApk(context, release, { url ->
            assertEquals(releaseAssetUrl(release.tag, asset.name), url)
            FixtureConnection(URL(url), valid)
        }) {}.getOrThrow()
        assertTrue(ApkVerifier.verifyUpdateApk(context, downloaded, release))

        maybeNotifyUpdate(context, release)
        val notifications = requireNotNull(context.getSystemService(NotificationManager::class.java)).activeNotifications
        assertTrue(notifications.any {
            it.notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.contains("1.0.1") == true
        })

        assertNull(installApk(context, downloaded, release))
        valid.delete()
        Unit
    }

    @Test fun verifyInstalledVersionAndPreservedPreferences() {
        assumeTrue(BuildConfig.OPUS_QA_BUILD)
        assertEquals(1001L, ApkVerifier.installedIdentity(context).versionCode)
        assertEquals("opus-qa", settings.getString("library_marker", null))
        assertFalse(getAutoUpdateCheckSetting(context))
    }

    private fun fixture(name: String): File = ApkVerifier.safeApkFile(context, name).apply {
        instrumentation.context.assets.open(name).use { input ->
            outputStream().use { output -> input.copyTo(output) }
        }
    }

    private fun File.asAsset(assetName: String, certificateSha256: String) =
        OpusApk(assetName, context.packageName, "foss", listOf("arm64-v8a", "x86_64"), 24,
            length(), ApkVerifier.sha256(this), certificateSha256)

    private class FixtureConnection(url: URL, private val apk: File) : HttpURLConnection(url) {
        override fun connect() = Unit
        override fun disconnect() = Unit
        override fun usingProxy(): Boolean = false
        override fun getContentLengthLong(): Long = apk.length()
        override fun getInputStream(): InputStream = apk.inputStream()
    }
}
