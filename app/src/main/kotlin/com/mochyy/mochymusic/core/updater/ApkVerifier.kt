// ApkVerifier.kt

package com.mochyy.mochymusic.core.updater

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import timber.log.Timber
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

object ApkVerifier {
    const val MaxApkBytes = 250L * 1024 * 1024
    private const val MaxRedirects = 5
    private const val UpdatesFolderName = "updates"

    private val GithubReleaseHosts = setOf(
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com",
        "github-releases.githubusercontent.com",
    )

    fun updatesDir(context: Context): File = File(context.cacheDir, UpdatesFolderName).apply { mkdirs() }

    /** Sanitizes a remote release filename and resolves it strictly inside [updatesDir]. */
    fun safeApkFile(context: Context, rawName: String?): File {
        val dir = updatesDir(context)
        return safeApkFileIn(dir, rawName)
    }

    internal fun safeApkFileIn(dir: File, rawName: String?): File {
        val base = rawName.orEmpty()
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .trim()
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .trimStart('.')
            .take(120)
        val withExt = when {
            base.isEmpty() -> "opus-update.apk"
            base.endsWith(".apk", ignoreCase = true) -> base
            else -> "$base.apk"
        }
        val file = File(dir, withExt)
        val root = dir.canonicalPath + File.separator
        check(file.canonicalPath.startsWith(root)) { "Refused update filename outside updates dir" }
        return file
    }

    internal fun isOfficialAssetUrl(url: String): Boolean {
        val parsed = url.toHttpUrlOrNull() ?: return false
        if (parsed.pathSegments.size != 6) return false
        return releaseAssetUrl(parsed.pathSegments[4], parsed.pathSegments[5]) == url
    }

    internal fun isAllowedUpdateUrl(url: String): Boolean {
        val parsed = url.toHttpUrlOrNull() ?: return false
        if (!parsed.isHttps || parsed.port != 443 || parsed.fragment != null ||
            parsed.username.isNotEmpty() || parsed.password.isNotEmpty()) return false
        return isOfficialAssetUrl(url) || parsed.host in GithubReleaseHosts
    }

    fun isSafeExternalWebUrl(url: String): Boolean {
        val parsed = url.trim().toHttpUrlOrNull() ?: return false
        return parsed.isHttps
    }

    /** Opens an HTTPS connection following redirects manually while validating every hop. */
    fun openVerifiedConnection(
        startUrl: String,
        connectTimeoutMs: Int = 15_000,
        readTimeoutMs: Int = 30_000,
    ): HttpURLConnection {
        require(isOfficialAssetUrl(startUrl)) { "Update must start at an official OPUS release asset" }
        var current = startUrl
        for (hop in 0..MaxRedirects) {
            if (!isAllowedUpdateUrl(current)) {
                throw SecurityException("Blocked untrusted OPUS update redirect")
            }
            val conn = (URL(current).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "OPUS-Android")
            }
            val code = try {
                conn.responseCode
            } catch (error: IOException) {
                conn.disconnect()
                throw error
            }
            if (code in listOf(301, 302, 303, 307, 308)) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) throw IOException("Redirect without Location header")
                current = URL(URL(current), location).toString()
                continue
            }
            if (code != HttpURLConnection.HTTP_OK) {
                conn.disconnect()
                throw IOException("Update server returned HTTP $code")
            }
            return conn
        }
        throw IOException("Too many redirects while downloading update")
    }

    internal data class InstalledIdentity(val versionCode: Long, val certificates: Set<String>)

    internal fun verifyUpdateApk(context: Context, apk: File, release: GithubRelease): Boolean = runCatching {
        val asset = requireNotNull(release.apk)
        val root = updatesDir(context).canonicalPath + File.separator
        require(apk.canonicalPath.startsWith(root) && apk.isFile && apk.length() == asset.size)
        require(asset.size in 1..MaxApkBytes && sha256(apk) == asset.sha256)

        val installed = installedIdentity(context)
        val archive = requireNotNull(readArchivePackageInfo(context.packageManager, apk.absolutePath))
        require(archive.packageName == context.packageName && archive.packageName == asset.applicationId)
        require(archive.versionCodeCompat == release.versionCode && release.versionCode > installed.versionCode)
        require(archive.versionName == release.version)
        require(archive.applicationInfo?.let {
            it.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE == 0 &&
                it.minSdkVersion == asset.minSdk && it.minSdkVersion <= Build.VERSION.SDK_INT
        } == true)
        require(installed.certificates == setOf(asset.certificateSha256) &&
            signingDigestsOf(archive) == installed.certificates)
    }.onFailure { Timber.w("Rejected APK that failed OPUS update validation") }.isSuccess

    @Suppress("DEPRECATION")
    internal fun installedIdentity(context: Context): InstalledIdentity {
        val flag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }
        val info = context.packageManager.getPackageInfo(context.packageName, flag)
        return InstalledIdentity(info.versionCodeCompat, signingDigestsOf(info))
    }

    @Suppress("DEPRECATION")
    private val PackageInfo.versionCodeCompat: Long
        get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) longVersionCode else versionCode.toLong()

    internal fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            var count = input.read(buffer)
            while (count >= 0) {
                digest.update(buffer, 0, count)
                count = input.read(buffer)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    @Suppress("DEPRECATION")
    private fun readArchivePackageInfo(pm: PackageManager, apkPath: String): PackageInfo? = runCatching {
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }
        pm.getPackageArchiveInfo(apkPath, flags)
    }.getOrNull()

    @Suppress("DEPRECATION")
    private fun signingDigestsOf(info: PackageInfo): Set<String> {
        val sigs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = info.signingInfo ?: return emptySet()
            signingInfo.apkContentsSigners
        } else {
            info.signatures
        } ?: return emptySet()
        val digest = MessageDigest.getInstance("SHA-256")
        return sigs.map { sig ->
            digest.digest(sig.toByteArray()).joinToString("") { "%02x".format(it) }
        }.toSet()
    }
}
