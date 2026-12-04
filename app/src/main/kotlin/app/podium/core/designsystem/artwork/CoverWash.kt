package app.podium.core.designsystem.artwork

import android.graphics.Bitmap
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A diffuse cover-color atmosphere. No readable image details, bounded luminance for white text. */
@Composable
fun rememberCoverWash(uri: String?): Brush {
    val art = rememberArtworkState(uri, 96.dp)
    val washes by produceState(listOf(Color(0xFF202020), Color(0xFF101010)), art.bitmap) {
        val image = art.bitmap ?: return@produceState
        value = withContext(Dispatchers.Default) {
            val original = image.asAndroidBitmap()
            val bitmap = if (original.config == Bitmap.Config.HARDWARE) original.copy(Bitmap.Config.ARGB_8888, false) else original
            try {
                (0..1).map { region ->
                    var red = 0f; var green = 0f; var blue = 0f
                    for (y in 0..3) for (x in 0..3) {
                        val pixel = bitmap.getPixel(((x + .5f) * bitmap.width / 4).toInt().coerceIn(0, bitmap.width - 1), ((region * 4 + y + .5f) * bitmap.height / 8).toInt().coerceIn(0, bitmap.height - 1))
                        red += android.graphics.Color.red(pixel); green += android.graphics.Color.green(pixel); blue += android.graphics.Color.blue(pixel)
                    }
                    Color(red / 4080f * .42f, green / 4080f * .42f, blue / 4080f * .42f)
                }
            } finally { if (bitmap !== original) bitmap.recycle() }
        }
    }
    return Brush.verticalGradient(washes)
}
