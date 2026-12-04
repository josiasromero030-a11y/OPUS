package app.podium.core.designsystem.shell

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.podium.core.designsystem.symbol.PodiumSymbol
import app.podium.core.designsystem.symbol.Symbol

/** What the status bar says about the music's output (D-52). Muted outranks where it goes. */
enum class OutputIndicator(val description: String) {
    MUTED("Muted"),
    BLUETOOTH("Playing through Bluetooth"),
    HEADPHONES("Playing through headphones"),
    PHONE_SPEAKER("Playing through the phone speaker"),
}

/** Output status uses the same reusable vector family as both playback interfaces. */
@Composable
fun OutputIcon(indicator: OutputIndicator, color: Color, modifier: Modifier = Modifier, size: Dp = 16.dp) {
    val glyph = when (indicator) {
        OutputIndicator.MUTED -> PodiumSymbol.VolumeMuted
        OutputIndicator.BLUETOOTH -> PodiumSymbol.Bluetooth
        OutputIndicator.HEADPHONES -> PodiumSymbol.Headphones
        OutputIndicator.PHONE_SPEAKER -> PodiumSymbol.PhoneOutput
    }
    Symbol(glyph, color, modifier.semantics { contentDescription = indicator.description }, size = size, weight = 600)
}
