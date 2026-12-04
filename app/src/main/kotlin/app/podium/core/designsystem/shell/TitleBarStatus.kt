package app.podium.core.designsystem.shell

import app.podium.core.designsystem.i18n.LocalAppLanguage

import android.text.format.DateFormat
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.podium.core.designsystem.theme.PodiumTheme
import kotlinx.coroutines.delay
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * The time, in the title bar (D-85): shown when Podium is full screen and the phone's own status bar
 * is hidden. The phone's 12- or 24-hour choice, without seconds; it changes on the minute.
 */
@Composable
fun TitleBarClock(color: Color, modifier: Modifier = Modifier) {
    val copyLanguage = LocalAppLanguage.current
    val context = LocalContext.current
    val format = remember(context) { DateTimeFormatter.ofPattern(if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm") }
    var now by remember { mutableStateOf(LocalTime.now()) }
    LaunchedEffect(format) {
        while (true) {
            now = LocalTime.now()
            // Wake just after the next minute begins.
            delay((60 - now.second) * 1000L - now.nano / 1_000_000 + 50)
        }
    }
    val text = now.format(format)
    BasicText(
        text,
        modifier.semantics { contentDescription = copyLanguage.text("Time $text") },
        style = PodiumTheme.type.caption.copy(color = color),
        maxLines = 1,
    )
}

/**
 * The phone's battery, in the title bar (D-85): a small outline filled to the charge, with a bolt
 * while charging, in the display's quiet ink (album art stays the only colour, D-29).
 */
@Composable
fun TitleBarBattery(level: BatteryLevel, color: Color, modifier: Modifier = Modifier) {
    val copyLanguage = LocalAppLanguage.current
    val paper = PodiumTheme.colors.canvas
    val vector = remember(level.percent, level.charging, color, paper) {
        app.podium.core.designsystem.symbol.batteryVector(level.percent, level.charging, color, paper)
    }
    androidx.compose.foundation.Image(
        painter = androidx.compose.ui.graphics.vector.rememberVectorPainter(vector),
        contentDescription = copyLanguage.text("Battery ${level.percent} percent") + if (level.charging) ", charging" else "",
        modifier = modifier.size(width = 23.dp, height = 11.dp),
    )
}
