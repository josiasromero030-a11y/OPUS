package app.podium.core.designsystem.shell

import androidx.compose.runtime.staticCompositionLocalOf

enum class ShellRendering(val label: String) { STANDARD("Standard"), REALISTIC("Realistic") }
val LocalShellRendering = staticCompositionLocalOf { ShellRendering.STANDARD }
