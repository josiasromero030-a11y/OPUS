package app.podium.core.designsystem.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.delay

/** Lets the existing Wheel announce a volume gesture, including adjustments at either limit. */
val LocalVolumeActivity = staticCompositionLocalOf<(() -> Unit)?> { null }

@Stable
class VolumeVisibility internal constructor() {
    var visible by mutableStateOf(false)
        internal set
    var interacting by mutableStateOf(false)
        private set
    internal var activity by mutableLongStateOf(0L)
        private set

    fun adjusted() { visible = true; activity++ }
    fun interaction(active: Boolean) {
        interacting = active
        adjusted()
    }
}

/** Active content lingers 3 s after the last adjustment, never resting while a finger is held down.
 * The shell keeps the control mounted regardless of this activity flag. */
@Composable
fun rememberVolumeVisibility(level: Int): VolumeVisibility {
    val state = remember { VolumeVisibility() }
    var previous by remember { mutableStateOf(level) }
    LaunchedEffect(level) {
        if (previous != level) {
            previous = level
            state.adjusted()
        }
    }
    LaunchedEffect(state.activity, state.interacting) {
        if (state.visible && !state.interacting) {
            delay(3_000)
            state.visible = false
        }
    }
    return state
}
