package app.podium.guide

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import app.podium.core.designsystem.shell.ShellPlaybackLayout
import app.podium.core.interaction.PodiumInput
import app.podium.core.interaction.WheelButton
import app.podium.space.PodiumSpaceState
import app.podium.space.SpacePhase
import app.podium.stickers.StickerEditorState
import app.podium.stickers.StickerStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

internal enum class GuideContact {
    Wheel, Center, Menu, Play, Next, Volume, Devices, Power, Pinch, StickerTile, ApplySticker, Drag, Resize, VintageTab,
}

internal class GuideGesture {
    var contact by mutableStateOf<GuideContact?>(null)
        private set
    var held by mutableStateOf(false)
        private set
    val progress = Animatable(0f)

    /** The contact and its effect use the same clock so the focus follows the finger. */
    suspend fun show(
        target: GuideContact,
        millis: Int,
        reduced: Boolean,
        hold: Boolean = false,
        onFrame: (Float) -> Unit = {},
    ) {
        contact = null
        held = hold
        progress.snapTo(0f)
        contact = target
        try {
            if (reduced) {
                progress.snapTo(1f)
                onFrame(1f)
                delay(250)
            } else {
                progress.animateTo(1f, tween(millis, easing = LinearEasing)) { onFrame(value) }
            }
        } finally {
            contact = null
        }
    }
}

/** Drives only the tutorial's router, preview player and transient sticker store. */
internal suspend fun demonstrateVintageLesson(
    practice: GuidePractice,
    gesture: GuideGesture,
    originalLayout: ShellPlaybackLayout,
    reducedMotion: Boolean,
    space: PodiumSpaceState,
    stickers: StickerStore?,
    stickerEditor: StickerEditorState?,
    showSticker: (String?) -> Unit,
) {
    suspend fun showResult(duration: Long = 650L) = delay(if (reducedMotion) 350L else duration)

    suspend fun contact(target: GuideContact, hold: Boolean = false, millis: Int = if (hold) 950 else 480, action: () -> Unit) {
        var triggered = false
        gesture.show(target, millis, reducedMotion, hold) { progress ->
            if (!triggered && progress >= (if (hold) .83f else .5f)) {
                triggered = true
                action()
            }
        }
    }

    suspend fun press(target: GuideContact, button: WheelButton, hold: Boolean = false) =
        contact(target, hold) {
            practice.input(if (hold) PodiumInput.LongPress(button) else PodiumInput.Press(button))
        }

    suspend fun turn(detents: Int) {
        var previous = 0
        gesture.show(GuideContact.Wheel, 1_050, reducedMotion) { progress ->
            val next = (detents * progress).toInt()
            if (next != previous) practice.input(PodiumInput.Rotate(next - previous))
            previous = next
        }
    }

    practice.resetDemo()
    showResult()
    when (practice.step) {
        GuideStep.TURN -> turn(3)
        GuideStep.CENTER -> press(GuideContact.Center, WheelButton.CENTER)
        GuideStep.MENU -> {
            press(GuideContact.Menu, WheelButton.MENU)
            showResult()
            press(GuideContact.Center, WheelButton.CENTER)
            showResult()
            press(GuideContact.Menu, WheelButton.MENU, hold = true)
        }
        GuideStep.PLAY -> {
            press(GuideContact.Play, WheelButton.PLAY_PAUSE)
            showResult()
            press(GuideContact.Next, WheelButton.NEXT)
            showResult()
            press(GuideContact.Next, WheelButton.NEXT, hold = true)
            practice.seekPractice(1)
            practice.input(PodiumInput.Release(WheelButton.NEXT))
            showResult()
            press(GuideContact.Play, WheelButton.PLAY_PAUSE)
        }
        GuideStep.CONTEXT -> {
            contact(GuideContact.Center, millis = 190) {}
            contact(GuideContact.Center, millis = 190) { practice.router.centerDoubleTap?.invoke() }
            showResult()
            turn(1)
            showResult()
            press(GuideContact.Center, WheelButton.CENTER)
        }
        GuideStep.CONTROLS -> {
            gesture.show(GuideContact.Volume, 900, reducedMotion) { progress -> practice.adjustVolume(.4f + .4f * progress) }
            showResult()
            contact(GuideContact.Devices, action = practice::showDevices)
        }
        GuideStep.DISPLAY_OFF -> {
            press(GuideContact.Play, WheelButton.PLAY_PAUSE, hold = true)
            showResult(950)
            press(GuideContact.Play, WheelButton.PLAY_PAUSE)
        }
        GuideStep.DESIGN -> {
            press(GuideContact.Center, WheelButton.CENTER)
            showResult()
            press(GuideContact.Center, WheelButton.CENTER)
            showResult()
            press(GuideContact.Center, WheelButton.CENTER)
            showResult()
            if (originalLayout == ShellPlaybackLayout.entries.first()) {
                turn(1)
                showResult(450)
            }
            press(GuideContact.Center, WheelButton.CENTER)
        }
        GuideStep.PINCH -> {
            gesture.show(GuideContact.Pinch, 1_100, reducedMotion)
            space.enter()
            snapshotFlow { space.phase }.first { it == SpacePhase.PHYSICAL || it == SpacePhase.NORMAL }
        }
        GuideStep.STICKERS -> {
            if (space.phase != SpacePhase.PHYSICAL) space.enter()
            snapshotFlow { space.phase }.first { it == SpacePhase.PHYSICAL || it == SpacePhase.NORMAL }
            val sample = stickers?.stickers?.value?.maxByOrNull { it.createdAt }
            if (stickers != null && sample != null && space.phase == SpacePhase.PHYSICAL) {
                stickers.placements.value.forEach { stickers.removePlacement(it.id) }
                showSticker(null)
                contact(GuideContact.StickerTile) { showSticker(sample.id) }
                showResult()
                var placedId: String? = null
                contact(GuideContact.ApplySticker) {
                    val placed = stickers.place(sample.id, x = .12f, y = .74f, scale = .15f)
                    placedId = placed.id
                    stickerEditor?.select(placed.id)
                    showSticker(null)
                    space.startEditing()
                }
                try {
                    val placed = stickers.placements.value.firstOrNull { it.id == placedId } ?: return
                    showResult()
                    gesture.show(GuideContact.Drag, 950, reducedMotion) { progress ->
                        stickers.update(placed.copy(x = placed.x + .03f * progress, y = placed.y + .12f * progress), persistNow = false)
                    }
                    showResult(300)
                    val moved = stickers.placements.value.firstOrNull { it.id == placed.id } ?: return
                    gesture.show(GuideContact.Resize, 950, reducedMotion) { progress ->
                        stickers.update(moved.copy(scale = moved.scale + .03f * progress, rotation = 20f * progress), persistNow = false)
                    }
                    showResult()
                } finally {
                    space.stopEditing()
                }
            }
        }
        GuideStep.INTERFACES -> {
            contact(GuideContact.Power) { practice.modernPreview = true }
            showResult(1_050)
            contact(GuideContact.VintageTab) { practice.modernPreview = false }
        }
        GuideStep.OFFER, GuideStep.WELCOME -> Unit
    }
    showResult(950)
}
