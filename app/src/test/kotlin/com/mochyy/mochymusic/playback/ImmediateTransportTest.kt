package com.mochyy.mochymusic.playback

import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

class ImmediateTransportTest {
    @Test
    fun transportChangesPlaybackImmediatelyAndLeavesSkipFadeAvailable() {
        val scope = CoroutineScope(Job())
        var playing = false
        val calls = mutableListOf<String>()
        val player = Proxy.newProxyInstance(
            ExoPlayer::class.java.classLoader,
            arrayOf(ExoPlayer::class.java),
        ) { _, method, arguments ->
            when (method.name) {
                "getPlayWhenReady" -> playing
                "getPlaybackState" -> Player.STATE_READY
                "getMediaItemCount" -> 2
                "setPlayWhenReady" -> {
                    playing = arguments[0] as Boolean
                    calls.add("ready=$playing")
                    null
                }
                "pause" -> {
                    playing = false
                    calls.add("pause")
                    null
                }
                else -> error("Unexpected player call ${method.name}")
            }
        } as ExoPlayer
        val host = object : TransportTransitions.Host {
            override val player = player
            override fun processorFor(player: ExoPlayer) = null
            override fun targetVolume() = 0.65f
            override fun beatMsFor(mediaId: String?) = null
            override fun canFade() = true
        }
        val transport = TransportTransitions({ scope }, host)

        transport.play()
        assertTrue(playing)
        assertTrue(transport.skipDelayMs() > 0)

        transport.togglePlayPause()
        assertFalse(playing)
        transport.togglePlayPause()
        assertTrue(playing)

        assertEquals(listOf("ready=true", "pause", "ready=true"), calls)
        assertFalse(transport.isFading)
        assertNull(transport.playIntent.value)
    }
}
