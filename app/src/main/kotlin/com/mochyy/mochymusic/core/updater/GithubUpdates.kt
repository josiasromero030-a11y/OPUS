package com.mochyy.mochymusic.core.updater

import android.content.Context
import android.os.Build
import android.os.SystemClock
import com.mochyy.mochymusic.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.time.Duration.Companion.minutes

// Upstream attribution and developer profiles also use these links.
const val GithubOwner = "realidkroo"
const val GithubRepo = "Mochy-Music"
const val GithubProfileUrl = "https://github.com/$GithubOwner"
const val GithubRepoUrl = "https://github.com/$GithubOwner/$GithubRepo"
const val InstagramUrl = "https://www.instagram.com/furfurrfoxx/"
const val ThreadsUrl = "https://www.threads.net/@furfurrfoxx"
const val DiscordUrl = "https://discord.gg/NTmqVphbRY"

data class GithubRelease(
    val title: String,
    val tag: String,
    val version: String,
    val versionCode: Long,
    val body: String,
    val htmlUrl: String,
    val publishedAt: String,
    val channel: UpdateChannel,
    val apk: OpusApk?,
) {
    val apkUrl: String? get() = apk?.let { releaseAssetUrl(tag, it.name) }
    val apkSizeBytes: Long get() = apk?.size ?: 0L
}

sealed interface UpdateState {
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data object NoCompatibleApk : UpdateState
    data object ManagedExternally : UpdateState
    data class Available(val release: GithubRelease) : UpdateState
    data class Failed(val message: String) : UpdateState
}

internal data class UpdateCatalog(val installedCode: Long, val releases: List<GithubRelease>) {
    fun latest(channel: UpdateChannel): UpdateState {
        val newer = releases.filter { channel.includes(it.channel) && it.versionCode > installedCode }
        val candidate = newer.filter { it.apk != null }.maxByOrNull { it.versionCode }
        return when {
            candidate != null -> UpdateState.Available(candidate)
            newer.isNotEmpty() -> UpdateState.NoCompatibleApk
            else -> UpdateState.UpToDate
        }
    }

    fun previous(channel: UpdateChannel): GithubRelease? = releases
        .filter { channel.includes(it.channel) && it.versionCode < installedCode }
        .maxByOrNull { it.versionCode }
        ?.copy(apk = null)
}

internal data class UpdateCheck(val state: UpdateState, val previous: GithubRelease? = null)

private val cacheTtlMs = 15.minutes.inWholeMilliseconds
private val cacheLock = Any()
private var cachedAt = 0L
private var cachedCatalog: UpdateCatalog? = null
private var inFlight: kotlinx.coroutines.Deferred<Result<UpdateCatalog>>? = null
private val observed = kotlinx.coroutines.flow.MutableStateFlow<UpdateState>(UpdateState.Checking)
internal val opusUpdateState: kotlinx.coroutines.flow.StateFlow<UpdateState> = observed
private val updateScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

internal suspend fun checkOpusUpdate(context: Context, force: Boolean = false): UpdateCheck {
    if (BuildConfig.OPUS_DISTRIBUTION != "foss" || updateChannel(context) == UpdateChannel.Development) {
        return UpdateCheck(UpdateState.ManagedExternally).also { observed.value = it.state }
    }
    return getCatalog(context.applicationContext, force).fold(
        onSuccess = {
            val channel = updateChannel(context)
            UpdateCheck(it.latest(channel), it.previous(channel))
        },
        onFailure = { UpdateCheck(UpdateState.Failed(it.message ?: "OPUS update check failed")) },
    ).also { observed.value = it.state }
}

private suspend fun getCatalog(context: Context, force: Boolean): Result<UpdateCatalog> {
    val deferred = synchronized(cacheLock) {
        val cached = cachedCatalog
        if (!force && cached != null && SystemClock.elapsedRealtime() - cachedAt < cacheTtlMs) {
            return Result.success(cached)
        }
        inFlight ?: updateScope.async {
            val result = runCatching { fetchCatalog(context) }
            synchronized(cacheLock) {
                result.getOrNull()?.let {
                    cachedCatalog = it
                    cachedAt = SystemClock.elapsedRealtime()
                }
                inFlight = null
            }
            result
        }.also { inFlight = it }
    }
    return deferred.await()
}

private data class ReleaseEntry(
    val tag: String,
    val channel: UpdateChannel,
    val title: String,
    val body: String,
    val publishedAt: String,
    val assets: Map<String, Long>,
)

private suspend fun fetchCatalog(context: Context): UpdateCatalog = coroutineScope {
    val installed = ApkVerifier.installedIdentity(context)
    val device = UpdateDevice(context.packageName, BuildConfig.OPUS_DISTRIBUTION, Build.SUPPORTED_ABIS.toList(),
        Build.VERSION.SDK_INT, installed.versionCode, installed.certificates)
    val entries = mutableListOf<ReleaseEntry>()
    for (page in 1..3) {
        val connection = releaseApiConnection("releases?per_page=20&page=$page")
        val releases = JSONArray(connection.readBoundedText(2 * 1024 * 1024))
        for (index in 0 until releases.length()) {
            val release = releases.getJSONObject(index)
            if (release.optBoolean("draft") || release.isNull("published_at")) continue
            val tag = release.optString("tag_name")
            val channel = channelForTag(tag) ?: continue
            if (channel == UpdateChannel.Development ||
                release.optBoolean("prerelease") != (channel == UpdateChannel.Beta)) continue
            val assets = release.optJSONArray("assets") ?: continue
            val boundAssets = buildMap {
                for (assetIndex in 0 until assets.length()) {
                    val asset = assets.getJSONObject(assetIndex)
                    val name = asset.optString("name")
                    val url = releaseAssetUrl(tag, name) ?: continue
                    if (asset.optString("browser_download_url") == url && asset.optString("state") == "uploaded") {
                        put(name, asset.optLong("size"))
                    }
                }
            }
            if ((boundAssets[ManifestAssetName] ?: 0L) !in 1L..MaxManifestBytes.toLong()) continue
            entries += ReleaseEntry(tag, channel, release.optString("name").ifBlank { tag },
                release.optString("body"), release.optString("published_at"), boundAssets)
        }
        if (releases.length() < 20 || entries.count { it.channel == UpdateChannel.Stable } >= 6 &&
            entries.count { it.channel == UpdateChannel.Beta } >= 6) break
    }
    val candidates = entries.groupBy { it.channel }.values.flatMap { it.take(6) }.distinctBy { it.tag }
    val releases = candidates.chunked(4).flatMap { batch ->
        batch.map { entry ->
            async {
                val url = requireNotNull(releaseAssetUrl(entry.tag, ManifestAssetName))
                val body = ApkVerifier.openVerifiedConnection(url, readTimeoutMs = 8_000).readBoundedText(MaxManifestBytes)
                // Out-of-contract publications are ignored. Transport failures surface as a retry.
                val manifest = runCatching { readManifest(body, entry.tag, entry.channel) }.getOrNull()
                    ?: return@async null
                GithubRelease(entry.title, entry.tag, manifest.version, manifest.versionCode, entry.body,
                    "$OpusReleasePage/tag/${entry.tag}", entry.publishedAt, entry.channel,
                    selectApk(manifest, device, entry.assets))
            }
        }.awaitAll().filterNotNull()
    }
    UpdateCatalog(device.versionCode, releases)
}

internal data class InstalledReleaseNotes(val markdown: String, val url: String)

private val versionCodeComment = Regex("""^<!-- opus-version-code: [0-9]+ -->[ 	]*?$""", RegexOption.MULTILINE)

internal suspend fun fetchInstalledReleaseNotes(version: String): InstalledReleaseNotes? = withContext(Dispatchers.IO) {
    val tag = "opus-v$version"
    val channel = channelForTag(tag) ?: return@withContext null
    if (channel == UpdateChannel.Development) return@withContext null

    val connection = releaseApiConnection("releases/tags/$tag")
    try {
        if (connection.responseCode == HttpURLConnection.HTTP_NOT_FOUND) return@withContext null
        readInstalledReleaseNotes(connection.readBoundedText(2 * 1024 * 1024), tag)
    } finally {
        connection.disconnect()
    }
}

internal fun readInstalledReleaseNotes(body: String, tag: String): InstalledReleaseNotes? {
    val channel = channelForTag(tag) ?: return null
    if (channel == UpdateChannel.Development) return null
    val release = JSONObject(body)
    if (release.optString("tag_name") != tag || release.optBoolean("draft") ||
        release.isNull("published_at") || release.optString("published_at").isBlank() ||
        release.optBoolean("prerelease") != (channel == UpdateChannel.Beta)
    ) return null

    val markdown = if (release.isNull("body")) "" else release.optString("body")
    return InstalledReleaseNotes(
        markdown = versionCodeComment.replace(markdown, "").trim(),
        url = "$OpusReleasePage/tag/$tag",
    )
}

private fun releaseApiConnection(path: String): HttpURLConnection =
    (URL("https://api.github.com/repos/$OpusRepository/$path").openConnection() as HttpURLConnection).apply {
        connectTimeout = 8_000
        readTimeout = 8_000
        instanceFollowRedirects = false
        setRequestProperty("Accept", "application/vnd.github+json")
        setRequestProperty("User-Agent", "OPUS-Android")
    }

private const val MaxManifestBytes = 64 * 1024

private fun HttpURLConnection.readBoundedText(maxBytes: Int): String = try {
    check(responseCode == HttpURLConnection.HTTP_OK) { "GitHub returned HTTP $responseCode" }
    inputStream.use { source ->
        val bytes = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var count = source.read(buffer)
        while (count >= 0) {
            check(bytes.size() + count <= maxBytes) { "Update metadata exceeds the allowed size" }
            bytes.write(buffer, 0, count)
            count = source.read(buffer)
        }
        bytes.toString(Charsets.UTF_8.name())
    }
} finally {
    disconnect()
}
