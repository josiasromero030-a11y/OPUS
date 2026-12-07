package com.mochyy.mochymusic.core.updater

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OpusUpdateManifestTest {
    private val hash = "a".repeat(64)
    private val arm = OpusApk("arm64.apk", "app.opus.music", "foss", listOf("arm64-v8a"), 24, 31, hash, hash)
    private val universal = arm.copy(name = "universal.apk", abis = listOf("arm64-v8a", "x86_64"), size = 40)
    private val device = UpdateDevice("app.opus.music", "foss", listOf("arm64-v8a"), 35, 1000, setOf(hash))
    private val manifest = OpusUpdateManifest(1, "opus-v1.0.1", "1.0.1", 1001, "stable", "b".repeat(40), listOf(arm, universal))
    private val assets = mapOf(arm.name to arm.size, universal.name to universal.size)

    @Test fun makesSmallestCompatibleAssetTheDefault() {
        assertEquals(arm, selectApk(manifest, device, assets))
        assertEquals(universal, selectApk(manifest, device.copy(abis = listOf("x86_64")), assets))
        assertEquals(universal, selectApk(manifest, device, assets - arm.name))
        assertNull(selectApk(manifest, device.copy(abis = listOf("x86")), assets))
    }

    @Test fun rejectsUnboundOrIncompatibleAssets() {
        val invalid = listOf(
            arm.copy(applicationId = "com.mochyy.mochymusic"),
            arm.copy(distribution = "gms"),
            arm.copy(minSdk = 36),
            arm.copy(certificateSha256 = "b".repeat(64)),
            arm.copy(sha256 = "invalid"),
            arm.copy(size = arm.size + 1),
        )
        for (apk in invalid) assertNull(selectApk(manifest.copy(apks = listOf(apk)), device, assets))
    }

    @Test fun verifiesSemverTagAndManifest() {
        assertEquals(UpdateChannel.Stable, channelForTag("opus-v1.0.1"))
        assertEquals(UpdateChannel.Beta, channelForTag("opus-v1.1.0-beta.1"))
        assertEquals(UpdateChannel.Development, channelForTag("opus-v1.1.0-dev.1"))
        assertNull(channelForTag("mochy-10.0.0"))
        assertNull(channelForTag("opus-v01.0.0"))
        assertEquals(manifest, readManifest(Json.encodeToString(manifest), manifest.tag, UpdateChannel.Stable))
        assertTrue(runCatching {
            readManifest(Json.encodeToString(manifest.copy(versionCode = 0)), manifest.tag, UpdateChannel.Stable)
        }.isFailure)
        assertTrue(runCatching {
            readManifest(Json.encodeToString(manifest), manifest.tag, UpdateChannel.Beta)
        }.isFailure)
    }

    @Test fun offersOnlyNewCodesOnEligibleChannelsAndKeepsOlderNotes() {
        val stable = release(1001, UpdateChannel.Stable, arm)
        val beta = release(1002, UpdateChannel.Beta, arm)
        val incompatible = release(1003, UpdateChannel.Stable, null)
        val old = release(999, UpdateChannel.Stable, arm)
        val equal = release(1000, UpdateChannel.Stable, arm)
        val catalog = UpdateCatalog(1000, listOf(stable, beta, incompatible, old, equal))
        assertEquals(UpdateState.Available(stable), catalog.latest(UpdateChannel.Stable))
        assertEquals(UpdateState.Available(beta), catalog.latest(UpdateChannel.Beta))
        assertEquals(UpdateState.UpToDate, catalog.latest(UpdateChannel.Development))
        assertEquals(old.copy(apk = null), catalog.previous(UpdateChannel.Stable))
        assertEquals(UpdateState.NoCompatibleApk, UpdateCatalog(1000, listOf(incompatible)).latest(UpdateChannel.Stable))
        assertEquals(UpdateState.UpToDate, UpdateCatalog(1000, listOf(old, equal)).latest(UpdateChannel.Stable))
        assertFalse(UpdateChannel.Stable.includes(UpdateChannel.Beta))
    }

    private fun release(code: Long, channel: UpdateChannel, apk: OpusApk?) =
        GithubRelease("OPUS", manifest.tag, manifest.version, code, "Notas", OpusReleasePage, "", channel, apk)
}
