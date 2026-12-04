package app.podium.core.designsystem.i18n

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf

/** The application's language is independent of Android's locale and of catalogue metadata. */
enum class AppLanguage(val tag: String, val nativeName: String) {
    ENGLISH("en", "English"), SPANISH("es", "Español");

    fun text(copy: String): String = UiCatalog.text(this, copy)

    companion object {
        fun restore(tag: String?): AppLanguage = entries.firstOrNull { it.tag == tag } ?: ENGLISH
    }
}

val LocalAppLanguage = staticCompositionLocalOf { AppLanguage.ENGLISH }

/** Only for Podium-authored interface copy; never pass track, artist or user-entered names. */
@Composable
fun uiText(copy: String): String = LocalAppLanguage.current.text(copy)
