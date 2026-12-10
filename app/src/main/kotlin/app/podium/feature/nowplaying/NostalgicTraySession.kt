package app.podium.feature.nowplaying

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf

/** Owned by the activity's app content. Navigation and configuration changes share the introduction. */
class NostalgicTraySession(initiallyShown: Boolean = false) {
    var introShown = initiallyShown
        private set

    internal var wheelHeld by mutableStateOf(false)
        private set
    internal var wheelInteraction by mutableLongStateOf(0L)
        private set

    internal fun wheelContact(held: Boolean) {
        wheelHeld = held
        if (held) wheelInteraction++
    }

    internal fun takeIntro(): Boolean {
        if (introShown) return false
        introShown = true
        return true
    }

    companion object {
        val Saver = Saver<NostalgicTraySession, Boolean>(
            save = { it.introShown },
            restore = { NostalgicTraySession(it) },
        )
    }
}

val LocalNostalgicTraySession = staticCompositionLocalOf<NostalgicTraySession?> { null }
