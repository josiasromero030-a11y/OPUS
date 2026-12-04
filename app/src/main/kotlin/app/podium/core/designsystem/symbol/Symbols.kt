package app.podium.core.designsystem.symbol

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Semantic symbol identities. Legacy code points are retained for compatibility, not rendering. */
enum class PodiumSymbol(val codePoint: Int) {
    Radio(0xe905), Autoplay(0xe900), Share(0xe901), Sleep(0xe902), Credits(0xe903), SuggestLess(0xe904),
    Add(0xe145), Folder(0xe2c7), CheckCircle(0xe86c), Square(0xe835), SquareCheck(0xe834), SquareMixed(0xe909), Bluetooth(0xe1a7), PhoneOutput(0xe324), VolumeMuted(0xe04f), Artist(0xf130), Vinyl(0xe019), Home(0xe88a), Play(0xe037), Pause(0xe034), Next(0xe044), Previous(0xe045), FastForward(0xe01f), Rewind(0xe020),
    Shuffle(0xe043), Repeat(0xe040), RepeatOne(0xe041), ChevronRight(0xe5cc), ChevronLeft(0xe5cb),
    Search(0xef7a), More(0xe5d3), Queue(0xe03d), Equalizer(0xe1b8), VolumeUp(0xe050), VolumeDown(0xe04d),
    Note(0xe405), Album(0xe019), Person(0xf0d3), Library(0xe030), Lock(0xe899), Error(0xf8b6),
    Offline(0xe2c1), Check(0xe668), Close(0xe5cd), DragHandle(0xe25d), Settings(0xe8b8),
    ShuffleOn(0xe9e1), PlaylistPlay(0xe05f), Headphones(0xf01f), Speaker(0xe32d), Favorite(0xe87d), Power(0xe8ac),

    PortablePlayer(0xe90a),

    // Auxiliary editor roles remain outlined.
    Lyrics(0xec0b), Palette(0xe40a), Image(0xe3f4), TextFields(0xe262), Sparkle(0xe65f), Contrast(0xeb37),

    // Podium wheel keyboard roles.
    Backspace(0xe14a), Shift(0xe5f2), CapsLock(0xe318), KeyboardHide(0xe31a), Return(0xe31b),

    AudioOutput(0xe90b), FavoriteFilled(0xe90c), Retry(0xe90d), ListOrder(0xe90e),
}

/** Roles with no separate filled artwork. */
internal val OutlineOnly = setOf(
    PodiumSymbol.Lyrics, PodiumSymbol.Palette, PodiumSymbol.Image, PodiumSymbol.TextFields, PodiumSymbol.Sparkle, PodiumSymbol.Contrast,
    PodiumSymbol.Backspace, PodiumSymbol.KeyboardHide, PodiumSymbol.Return,
)

/** Shared vector renderer. Callers provide the current theme ink, dimensions and state. */
@Composable
fun Symbol(
    symbol: PodiumSymbol,
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    weight: Int = 500,
    filled: Boolean = false,
    shadow: Shadow? = null,
) {
    val painter = rememberVectorPainter(podiumVector(symbol, filled && symbol !in OutlineOnly, weight))
    Canvas(modifier.size(size)) {
        val bounds = this.size
        shadow?.let { shade ->
            translate(shade.offset.x, shade.offset.y) {
                with(painter) { draw(bounds, colorFilter = ColorFilter.tint(shade.color)) }
            }
        }
        with(painter) { draw(bounds, colorFilter = ColorFilter.tint(color)) }
    }
}
