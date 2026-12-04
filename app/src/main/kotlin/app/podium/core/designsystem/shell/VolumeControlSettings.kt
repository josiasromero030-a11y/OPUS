package app.podium.core.designsystem.shell

import androidx.compose.runtime.Immutable

enum class VolumeControlDesign(val label: String) { CAPSULE("Pantalla de volumen"), PHYSICAL("Deslizador físico") }
enum class VolumeControlPosition(val label: String) { ABOVE_WHEEL("Encima de la rueda"), BELOW_WHEEL("Debajo de la rueda") }
enum class DigitalVolumeStyle(val label: String) { CLASSIC("Clásico"), RETRO_LCD("Retro LCD") }
@Immutable
data class VolumeControlSettings(
    val design: VolumeControlDesign = VolumeControlDesign.CAPSULE,
    val capsulePosition: VolumeControlPosition = VolumeControlPosition.ABOVE_WHEEL,
    val digitalStyle: DigitalVolumeStyle = DigitalVolumeStyle.RETRO_LCD,
    /** Null follows the active body finish; an explicit colour is independent of theme changes. */
    val indicatorArgb: Int? = null,
    val illumination: Float = 0.45f,
    val idleOpacity: Float = 0.20f,
) {
    val position: VolumeControlPosition get() = if (design == VolumeControlDesign.PHYSICAL) VolumeControlPosition.BELOW_WHEEL else capsulePosition
}
