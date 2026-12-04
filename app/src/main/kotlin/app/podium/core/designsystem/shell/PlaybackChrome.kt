package app.podium.core.designsystem.shell

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf

/** The existing tray animation supplies the title's opacity, without reserving or moving space. */
@Stable
class PlaybackChrome {
    var titleOpacity: () -> Float by mutableStateOf({ 1f })
}

val LocalPlaybackChrome = staticCompositionLocalOf<PlaybackChrome?> { null }
