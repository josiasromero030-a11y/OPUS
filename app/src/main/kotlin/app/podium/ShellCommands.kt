package app.podium

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.staticCompositionLocalOf

internal data class ShellCommands(
    val help: () -> Unit = {},
    val turnOff: () -> Unit = {},
    val tutorial: () -> Unit = {},
)

internal val LocalShellCommands = staticCompositionLocalOf { ShellCommands() }

internal const val ORIGINAL_PROJECT_URL = "https://github.com/GHOSTxASR/podium-music-player"
internal const val MODIFIED_PROJECT_URL = "https://github.com/josiasromero030-a11y/Podium-no-official"

internal fun openProject(context: Context, url: String) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE)
    try {
        context.startActivity(intent)
        return
    } catch (_: ActivityNotFoundException) {
        // There is no browser for this link.
    } catch (_: SecurityException) {
        // The system can prevent an external app from handling the intent.
    }
    context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Podium", url))
}
