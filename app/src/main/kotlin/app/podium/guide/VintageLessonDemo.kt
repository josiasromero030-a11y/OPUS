package app.podium.guide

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

/** Acts on the tutorial's real views and input router. Only the listener's practice can pass. */
internal suspend fun demonstrateVintageLesson(
    practice: GuidePractice,
    originalLayout: ShellPlaybackLayout,
    reducedMotion: Boolean,
    space: PodiumSpaceState,
    stickers: StickerStore?,
    stickerEditor: StickerEditorState?,
) {
    suspend fun beat(duration: Long = 900L) {
        delay(if (reducedMotion) 100L else duration)
    }
    fun press(button: WheelButton) = practice.input(PodiumInput.Press(button))
    fun hold(button: WheelButton) = practice.input(PodiumInput.LongPress(button))

    beat(1_200)
    when (practice.step) {
        GuideStep.TURN -> practice.input(PodiumInput.Rotate(2))
        GuideStep.CENTER -> press(WheelButton.CENTER)
        GuideStep.MENU -> {
            press(WheelButton.MENU)
            beat()
            practice.page = GuidePage.LIBRARY
            beat()
            hold(WheelButton.MENU)
        }
        GuideStep.PLAY -> {
            press(WheelButton.PLAY_PAUSE)
            beat()
            press(WheelButton.NEXT)
            beat()
            hold(WheelButton.NEXT)
            if (reducedMotion) practice.seekPractice(1) else beat()
            practice.input(PodiumInput.Release(WheelButton.NEXT))
            press(WheelButton.PLAY_PAUSE)
        }
        GuideStep.CONTEXT -> {
            practice.router.centerDoubleTap?.invoke()
            beat()
            practice.input(PodiumInput.Rotate(1))
            beat()
            press(WheelButton.CENTER)
        }
        GuideStep.CONTROLS -> {
            practice.adjustVolume(.7f)
            beat()
            practice.showDevices()
        }
        GuideStep.DISPLAY_OFF -> {
            hold(WheelButton.PLAY_PAUSE)
            beat()
            press(WheelButton.PLAY_PAUSE)
        }
        GuideStep.DESIGN -> {
            press(WheelButton.CENTER)
            beat()
            if (originalLayout == ShellPlaybackLayout.entries.first()) practice.input(PodiumInput.Rotate(1))
            beat()
            press(WheelButton.CENTER)
        }
        GuideStep.PINCH -> space.enter()
        GuideStep.STICKERS -> {
            if (space.phase == SpacePhase.NORMAL || space.phase == SpacePhase.RETURNING) space.enter()
            snapshotFlow { space.phase }.first { it == SpacePhase.PHYSICAL }
            val sample = stickers?.stickers?.value?.firstOrNull()
            if (stickers != null && sample != null) {
                val placed = stickers.place(sample.id, x = .12f, y = .74f, scale = .15f)
                stickerEditor?.select(placed.id)
                space.startEditing()
                try {
                    beat(1_400)
                    stickers.update(placed.copy(x = .15f, y = .86f, scale = .18f, rotation = 12f))
                    beat(1_100)
                } finally {
                    space.stopEditing()
                }
            }
        }
        GuideStep.INTERFACES -> {
            practice.modernPreview = true
            beat(1_800)
            practice.modernPreview = false
        }
        GuideStep.OFFER, GuideStep.WELCOME -> Unit
    }
    beat(1_100)
}
