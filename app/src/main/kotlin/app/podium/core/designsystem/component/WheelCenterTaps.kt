package app.podium.core.designsystem.component

import app.podium.core.interaction.PodiumInput
import app.podium.core.interaction.WheelButton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Defers a single touch only for the screen that requests a pair of center taps. */
internal class WheelCenterTaps(
    private val scope: CoroutineScope,
    private val target: () -> (() -> Unit)?,
    private val emit: (PodiumInput.Press) -> Unit,
) {
    private data class Tap(val upAt: Long, val action: () -> Unit)

    private var pending: Tap? = null
    private var timeout: Job? = null

    fun down(button: WheelButton?, time: Long, minGap: Long, maxGap: Long): Boolean {
        val previous = pending ?: return false
        val compatible = button == WheelButton.CENTER && previous.action === target() &&
            time - previous.upAt in minGap..maxGap
        if (compatible) timeout?.cancel() else flush()
        return compatible
    }

    fun up(second: Boolean, time: Long, maxGap: Long, gestureTarget: (() -> Unit)?) {
        val action = target()
        if (action !== gestureTarget) {
            clear()
            return
        }
        if (second && action != null && pending?.action === action) {
            clear()
            action()
        } else if (action != null) {
            pending = Tap(time, action)
            timeout = scope.launch {
                delay(maxGap)
                val tap = pending
                pending = null
                if (tap != null && tap.action === target()) emit(Center)
            }
        } else {
            emit(Center)
        }
    }

    fun flush() {
        val tap = pending
        clear()
        if (tap != null && tap.action === target()) emit(Center)
    }

    private fun clear() {
        pending = null
        timeout?.cancel()
        timeout = null
    }

    private companion object {
        val Center = PodiumInput.Press(WheelButton.CENTER)
    }
}
