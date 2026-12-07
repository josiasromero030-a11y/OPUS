package com.mochyy.mochymusic.core.updater

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.mochyy.mochymusic.BuildConfig
import com.mochyy.mochymusic.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

private val downloadLock = Mutex()

internal suspend fun downloadApk(
    context: Context,
    release: GithubRelease,
    onProgress: (Float) -> Unit,
): Result<File> = downloadApk(context, release, { ApkVerifier.openVerifiedConnection(it) }, onProgress)

internal suspend fun downloadApk(
    context: Context,
    release: GithubRelease,
    openConnection: (String) -> java.net.HttpURLConnection,
    onProgress: (Float) -> Unit,
): Result<File> = withContext(Dispatchers.IO) {
    downloadLock.withLock {
        try {
            check(BuildConfig.OPUS_DISTRIBUTION == "foss")
            val asset = requireNotNull(release.apk)
            val url = requireNotNull(release.apkUrl)
            check(asset.size in 1..ApkVerifier.MaxApkBytes && Sha256Pattern.matches(asset.sha256))
            val target = ApkVerifier.safeApkFile(context, "opus-${release.versionCode}-${asset.sha256}.apk")
            if (ApkVerifier.verifyUpdateApk(context, target, release)) {
                onProgress(1f)
                return@withLock Result.success(target)
            }
            target.delete()
            val temporary = File(target.parentFile, "${target.nameWithoutExtension}.part.apk")
            try {
                val connection = openConnection(url)
                try {
                    val contentLength = connection.contentLengthLong
                    check(contentLength < 0L || contentLength == asset.size)
                    connection.inputStream.use { input ->
                        temporary.outputStream().use { output ->
                            val buffer = ByteArray(64 * 1024)
                            var written = 0L
                            var lastPercent = -1
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val count = input.read(buffer)
                                if (count == -1) break
                                written += count
                                check(written <= asset.size && written <= ApkVerifier.MaxApkBytes)
                                output.write(buffer, 0, count)
                                val percent = (written * 100 / asset.size).toInt()
                                if (percent != lastPercent) {
                                    onProgress(percent / 100f)
                                    lastPercent = percent
                                }
                            }
                        }
                    }
                } finally {
                    connection.disconnect()
                }
                check(ApkVerifier.verifyUpdateApk(context, temporary, release)) {
                    context.getString(R.string.opus_update_invalid_apk)
                }
                check(temporary.renameTo(target))
                Result.success(target)
            } finally {
                temporary.delete()
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Result.failure(error)
        }
    }
}

internal suspend fun installApk(context: Context, apk: File, release: GithubRelease): Int? {
    val valid = withContext(Dispatchers.IO) { ApkVerifier.verifyUpdateApk(context, apk, release) }
    if (!valid) return R.string.opus_update_invalid_apk
    if (BuildConfig.OPUS_DISTRIBUTION != "foss") return R.string.opus_update_managed
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
        val pages = listOf(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + context.packageName)),
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES),
            Intent(Settings.ACTION_SECURITY_SETTINGS),
        )
        val opened = pages.any { page ->
            runCatching { context.startActivity(page.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
        }
        return if (opened) R.string.update_allow_unknown_apps else R.string.opus_update_installer_unavailable
    }
    return runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.FileProvider", apk)
        context.startActivity(Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        })
        null
    }.getOrElse { R.string.opus_update_installer_unavailable }
}

fun formatBytes(bytes: Long): String = when {
    bytes <= 0 -> "—"
    bytes >= 1_000_000 -> String.format(Locale.getDefault(), "%.1f MB", bytes / 1_000_000f)
    else -> String.format(Locale.getDefault(), "%.0f KB", bytes / 1000f)
}
