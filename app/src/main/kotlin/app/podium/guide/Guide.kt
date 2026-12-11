package app.podium.guide

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

internal class GuideStore(
    private val prefs: SharedPreferences,
) {
    constructor(context: Context) : this(
        context.getSharedPreferences("podium_guide", Context.MODE_PRIVATE),
    )

    fun initialStep(): GuideStep? {
        if (prefs.getInt("version", 0) == VERSION) {
            return prefs.getString("step", null)?.let { name ->
                if (name == "LANGUAGE") GuideStep.OFFER else GuideStep.entries.find { it.name == name }
            }
        }
        return GuideStep.OFFER
    }

    fun hasReturnedFromModern(): Boolean = prefs.getBoolean("returned_modes", false)

    fun returnedFromModern(): Boolean {
        if (!prefs.getBoolean("tried_modes", false)) return false
        if ((replayStep() ?: initialStep()) != GuideStep.INTERFACES) return false
        prefs.edit().putBoolean("returned_modes", true).apply()
        return true
    }

    fun triedModes(tried: Boolean) {
        prefs.edit().putBoolean("tried_modes", tried).remove("returned_modes").apply()
    }

    fun checkpoint(step: GuideStep) {
        prefs.edit().putInt("version", VERSION).putString("step", step.name).apply()
    }

    fun finish(skipped: Boolean) {
        prefs.edit().putInt("version", VERSION).remove("step")
            .putString("result", if (skipped) "skipped" else "completed").putBoolean("seen", true).apply()
    }

    fun replayStep(): GuideStep? =
        prefs.getString("replay_step", null)?.let { name -> GuideStep.entries.find { it.name == name && it.isCheckpoint } }

    fun replay(step: GuideStep?) {
        prefs.edit().putString("replay_step", step?.name).apply()
    }

    fun markSeen() = finish(skipped = false)

    /** Debug only. */
    fun forget() {
        prefs.edit().clear().apply()
    }

    private companion object {
        const val VERSION = 2
    }
}

internal enum class GuideStep(val station: Int, val title: String, val line: String, val demo: String = title) {
    OFFER(0, "Explore the updated tutorial", "Try the current Podium controls whenever you like. You can also open Tutorial from System."),
    WELCOME(0, "Welcome to Podium", "Discover the Wheel, the controls and both interfaces in six steps.", "A model of your Podium."),
    TURN(1, "Turn the Wheel", "Slide a finger around the Wheel to move the focus. Try it on the model.", "The Wheel moves the focus through a menu."),
    CENTER(2, "Press the center", "Press the center to open the highlighted item.", "The center opens the highlighted item."),
    MENU(3, "Press Menu to go back", "Press Menu to go back, or hold it to return Home.", "Menu goes back. Holding Menu returns Home."),
    PLAY(4, "Playback controls", "Press Play/Pause. Use the sides of the Wheel to skip, or hold them to scan in a seekable track.", "Practice Play/Pause and skip on the Wheel."),
    CONTEXT(5, "Spectrum shortcuts", "In Now Playing with Spectrum active, double-tap the center to reveal and focus the controls. Then turn the Wheel and confirm a choice.", "The center reveals the contextual controls."),
    CONTROLS(6, "Volume, devices and power", "Change the volume and open Devices. Paired devices, connected devices and the actual or estimated output are shown separately. Hold Play/Pause to switch off the Podium display. Any Wheel press wakes it. Locking Android can leave audio playing. Turn off Podium in System closes the app.", "Practice changing the volume, viewing the output and switching the display off."),
    DISPLAY_OFF(7, "Display", "Hold Play/Pause to switch off the display."),
    DESIGN(8, "Personalize Podium", "Try the available finishes, display and playback layouts. Spectrum and the controls bar keep their existing behavior."),
    PINCH(9, "Step outside", "Pinch two fingers together on the shell to open Space. You can also open Stickers from Customization.", "Two fingers pinch together to open Space."),
    STICKERS(10, "Make it yours", "Choose a sticker, then move it. Use two fingers to rotate or resize it. It settles in a free part of the shell. You can use your own photos in Podium.", "Choose and position a demo sticker."),
    INTERFACES(11, "Two modes", "Press the power-off button to open Modern Mode. Use the Vintage tab to return. Each mode keeps its own design settings.", "Switch modes and try the Modern Mode tabs."),
    ;

    val isCheckpoint: Boolean get() = station != 0

    companion object {
        const val CHECKPOINTS = 11
    }
}

internal enum class LessonPhase { Demonstration, Ready, Practice }

@Stable
internal class GuideState(
    private val store: GuideStore,
) {
    var step: GuideStep? by mutableStateOf(null)
        private set
    var passed: Set<GuideStep> by mutableStateOf(emptySet())
        private set
    var phase by mutableStateOf(LessonPhase.Demonstration)
        private set
    private var replaying = false

    fun finishDemonstration(step: GuideStep) {
        if (this.step == step && phase == LessonPhase.Demonstration) phase = LessonPhase.Ready
    }

    fun practice(step: GuideStep) {
        if (this.step == step && phase == LessonPhase.Ready) phase = LessonPhase.Practice
    }

    fun offer() {
        if (step != null) return
        val savedReplay = store.replayStep()
        replaying = savedReplay != null
        step = savedReplay ?: store.initialStep()?.also(store::checkpoint)
        phase = LessonPhase.Demonstration
        if (step == GuideStep.INTERFACES && store.hasReturnedFromModern()) {
            phase = LessonPhase.Practice
            pass(GuideStep.INTERFACES)
        }
    }

    /** A welcome starts onboarding. System and Help open the same tour as a replay. */
    fun begin() {
        replaying = step != GuideStep.WELCOME && step != GuideStep.OFFER
        store.triedModes(false)
        passed = emptySet()
        if (step == GuideStep.OFFER) {
            show(GuideStep.WELCOME)
        } else {
            show(GuideStep.TURN)
        }
    }

    fun next() {
        val current = step ?: return
        if (!current.isCheckpoint) return
        val next = GuideStep.entries.getOrNull(current.ordinal + 1)
        if (next == null) close(skipped = false) else show(next)
    }

    fun back() {
        val current = step ?: return
        when (current) {
            GuideStep.OFFER -> skip()
            GuideStep.WELCOME -> skip()
            GuideStep.TURN -> if (replaying) skip() else show(GuideStep.WELCOME)
            else -> show(GuideStep.entries[current.ordinal - 1])
        }
    }

    fun pass(current: GuideStep) {
        if (step == current && current.isCheckpoint && phase == LessonPhase.Practice) passed = passed + current
    }

    fun tryModern(onOpen: () -> Unit) {
        if (step != GuideStep.INTERFACES || phase != LessonPhase.Practice) return
        store.triedModes(true)
        onOpen()
    }

    fun skip() = close(skipped = true)

    private fun show(next: GuideStep) {
        phase = if (next in passed) LessonPhase.Practice else LessonPhase.Demonstration
        step = next
        if (replaying) store.replay(next) else store.checkpoint(next)
    }

    private fun close(skipped: Boolean) {
        step = null
        store.triedModes(false)
        if (replaying) store.replay(null) else store.finish(skipped)
        replaying = false
    }
}
