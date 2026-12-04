package app.podium.core.interaction

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue

/** Something that handles semantic input: a screen or an overlay. */
fun interface InputTarget {
    /** @return true if consumed; otherwise the router falls through to targets below and then globals. */
    fun onInput(input: PodiumInput): Boolean
}

/**
 * Routes [PodiumInput]s to the top-most registered target (overlays above screens), falling back to
 * global handlers: Menu = back, long-press Menu = Home, transport buttons = playback (ADR-011).
 */
@Stable
class InputRouter {
    private class Registration(
        val target: () -> InputTarget,
        val context: WheelContext,
        val centerDoubleTap: (() -> Unit)?,
        val centerContact: (() -> Unit)?,
    )

    private val stack = mutableListOf<Registration>()

    /** Called when no target consumes the input. */
    var global: (PodiumInput) -> Boolean = { false }

    /** The wheel context of the top-most target (drives acceleration and small visual hints). */
    var activeContext: WheelContext by mutableStateOf(WheelContext.LIST_FOCUS)
        private set

    /** A stable token and callback for the top target only. Overlays block the screen beneath. */
    var centerDoubleTap by mutableStateOf<(() -> Unit)?>(null)
        private set

    fun contactCenter() { stack.lastOrNull()?.centerContact?.invoke() }

    fun dispatch(input: PodiumInput): Boolean {
        for (i in stack.indices.reversed()) {
            if (stack[i].target().onInput(input)) return true
        }
        return global(input)
    }

    internal fun register(
        target: () -> InputTarget,
        context: WheelContext,
        centerDoubleTap: (() -> Unit)? = null,
        centerContact: (() -> Unit)? = null,
    ): Any {
        val registration = Registration(target, context, centerDoubleTap, centerContact)
        stack += registration
        updateTop()
        return registration
    }

    internal fun unregister(handle: Any) {
        stack.remove(handle)
        updateTop()
    }

    private fun updateTop() {
        val top = stack.lastOrNull()
        activeContext = top?.context ?: WheelContext.LIST_FOCUS
        centerDoubleTap = top?.centerDoubleTap
    }
}

val LocalInputRouter = compositionLocalOf<InputRouter> { error("No InputRouter provided") }

/** Registers [target] while this composable is in the composition. Later registrations are on top. */
@Composable
fun InputTargetEffect(
    context: WheelContext,
    onCenterDoubleTap: (() -> Unit)? = null,
    onCenterContact: (() -> Unit)? = null,
    target: InputTarget,
) {
    val router = LocalInputRouter.current
    val current by rememberUpdatedState(target)
    val doubleTap by rememberUpdatedState(onCenterDoubleTap)
    val contact by rememberUpdatedState(onCenterContact)
    val hasDoubleTap = onCenterDoubleTap != null
    DisposableEffect(router, context, hasDoubleTap) {
        val callback: (() -> Unit)? = if (hasDoubleTap) ({ doubleTap?.invoke() }) else null
        val handle = router.register({ current }, context, callback) { contact?.invoke() }
        onDispose { router.unregister(handle) }
    }
}
