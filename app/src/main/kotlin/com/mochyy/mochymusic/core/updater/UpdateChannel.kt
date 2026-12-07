package com.mochyy.mochymusic.core.updater

import android.content.Context
import com.mochyy.mochymusic.BuildConfig

enum class UpdateChannel(val id: String) {
    Stable("stable"), Beta("beta"), Development("development");

    fun includes(channel: UpdateChannel): Boolean =
        channel == this || channel == Stable && this == Beta
}

private const val KeyUpdateChannel = "opus_update_channel"

val installedUpdateChannel: UpdateChannel
    get() = UpdateChannel.entries.firstOrNull { it.id == BuildConfig.OPUS_BUILD_CHANNEL }
        ?: UpdateChannel.Development

fun updateChannel(context: Context): UpdateChannel {
    if (installedUpdateChannel == UpdateChannel.Development && BuildConfig.OPUS_QA_BUILD) {
        return UpdateChannel.Development
    }
    val saved = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KeyUpdateChannel, null)
    return if (saved == UpdateChannel.Beta.id) UpdateChannel.Beta else UpdateChannel.Stable
}

fun saveUpdateChannel(context: Context, channel: UpdateChannel) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .edit().putString(KeyUpdateChannel, channel.id).apply()
}
