package app.podium.player.api

import kotlinx.coroutines.flow.StateFlow

/** What the sleep timer is waiting for (audio-architecture.md §9, D-75). */
sealed interface SleepTimerState {
    data object Off : SleepTimerState

    /** The music stops at [endsAtMs], on the timer's clock; [minutes] is what was chosen. */
    data class Counting(val endsAtMs: Long, val minutes: Int) : SleepTimerState

    /** The music stops when the song playing now ends. */
    data object EndOfSong : SleepTimerState

    /** The music stops when the last song of the album playing now ends. */
    data object EndOfAlbum : SleepTimerState
}

/** Presentation contract. OPUS keeps the only timer in its existing playback service. */
interface SleepTimer {
    val state: StateFlow<SleepTimerState>
    val supportsEndOfAlbum: Boolean
    fun start(minutes: Int)
    fun stopAtEndOfSong()
    fun stopAtEndOfAlbum() {}
    fun cancel()
    fun remainingMs(): Long?

    companion object {
        val CHOICES = listOf(15, 30, 45, 60, 90)
    }
}

object SleepTimerText {

    /** A countdown choice: "15 minutes", "1 hour", "1 hour 30 minutes". */
    fun choice(minutes: Int): String = when {
        minutes < 60 -> "$minutes minutes"
        minutes % 60 == 0 -> if (minutes == 60) "1 hour" else "${minutes / 60} hours"
        else -> "${minutes / 60} hour ${minutes % 60} minutes"
    }

    /** The timer at a glance (a Settings value): "Off", "23 min left", "After this song". */
    fun summary(state: SleepTimerState, remainingMs: Long?): String = when (state) {
        SleepTimerState.Off -> "Off"
        is SleepTimerState.Counting -> left(remainingMs ?: 0)
        SleepTimerState.EndOfSong -> "After this song"
        SleepTimerState.EndOfAlbum -> "After this album"
    }

    /** What Now Playing says while the timer is set; null when it's off. */
    fun note(state: SleepTimerState, remainingMs: Long?): String? = when (state) {
        SleepTimerState.Off -> null
        is SleepTimerState.Counting -> "Music stops in ${minutesLeft(remainingMs ?: 0)}"
        SleepTimerState.EndOfSong -> "Music stops after this song"
        SleepTimerState.EndOfAlbum -> "Music stops after this album"
    }

    private fun left(ms: Long): String = if (ms < 60_000) "Under a minute left" else "${minutesLeft(ms)} left"

    /** Rounded up, so "1 min" lasts until the last minute is over. */
    private fun minutesLeft(ms: Long): String {
        if (ms < 60_000) return "under a minute"
        val minutes = ((ms + 59_999) / 60_000).toInt()
        return if (minutes == 1) "1 min" else "$minutes min"
    }
}
