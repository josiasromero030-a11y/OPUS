package com.mochyy.mochymusic.core.updater

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

internal const val OpusRepository = "josiasromero030-a11y/OPUS"
internal const val OpusReleasePage = "https://github.com/$OpusRepository/releases"
internal const val ManifestAssetName = "opus-update.json"
internal val Sha256Pattern = Regex("[0-9a-f]{64}")
private val VersionPattern = Regex("""(0|[1-9]\d*)\.(0|[1-9]\d*)\.(0|[1-9]\d*)(?:-(beta|dev)\.([1-9]\d*))?""")
private val AssetNamePattern = Regex("[A-Za-z0-9_-][A-Za-z0-9._-]{0,99}")
private val SupportedAbis = setOf("arm64-v8a", "armeabi-v7a", "x86", "x86_64")
private val manifestJson = Json { ignoreUnknownKeys = true }

@Serializable
internal data class OpusUpdateManifest(
    val schema: Int,
    val tag: String,
    val version: String,
    val versionCode: Long,
    val channel: String,
    val commit: String,
    val apks: List<OpusApk>,
)

@Serializable
data class OpusApk(
    val name: String,
    val applicationId: String,
    val distribution: String,
    val abis: List<String>,
    val minSdk: Int,
    val size: Long,
    val sha256: String,
    val certificateSha256: String,
)

internal data class UpdateDevice(
    val applicationId: String,
    val distribution: String,
    val abis: List<String>,
    val sdk: Int,
    val versionCode: Long,
    val certificates: Set<String>,
)

internal fun channelForTag(tag: String): UpdateChannel? {
    if (!tag.startsWith("opus-v")) return null
    val match = VersionPattern.matchEntire(tag.removePrefix("opus-v")) ?: return null
    return when (match.groupValues[4]) {
        "beta" -> UpdateChannel.Beta
        "dev" -> UpdateChannel.Development
        else -> UpdateChannel.Stable
    }
}

internal fun releaseAssetUrl(tag: String, name: String): String? {
    if (channelForTag(tag) == null || !AssetNamePattern.matches(name)) return null
    return "$OpusReleasePage/download/$tag/$name"
}

internal fun readManifest(text: String, tag: String, channel: UpdateChannel): OpusUpdateManifest {
    val manifest = manifestJson.decodeFromString<OpusUpdateManifest>(text)
    require(manifest.schema == 1 && manifest.tag == tag && manifest.version == tag.removePrefix("opus-v"))
    require(channelForTag(tag) == channel && manifest.channel == channel.id)
    require(manifest.versionCode in 1..2_100_000_000 && manifest.commit.matches(Regex("[0-9a-f]{40}")))
    require(manifest.apks.isNotEmpty() && manifest.apks.map { it.name }.distinct().size == manifest.apks.size)
    return manifest
}

internal fun selectApk(
    manifest: OpusUpdateManifest,
    device: UpdateDevice,
    publishedAssets: Map<String, Long>,
): OpusApk? = manifest.apks.asSequence()
    .filter { it.applicationId == device.applicationId && it.distribution == device.distribution }
    .filter { it.minSdk in 24..device.sdk && it.abis.isNotEmpty() && it.abis.all(SupportedAbis::contains) }
    .filter { it.abis.any(device.abis::contains) && device.certificates == setOf(it.certificateSha256) }
    .filter {
        it.name.endsWith(".apk") && releaseAssetUrl(manifest.tag, it.name) != null &&
            it.size in 1..ApkVerifier.MaxApkBytes && publishedAssets[it.name] == it.size &&
            Sha256Pattern.matches(it.sha256) && Sha256Pattern.matches(it.certificateSha256)
    }
    .minByOrNull { it.size }
