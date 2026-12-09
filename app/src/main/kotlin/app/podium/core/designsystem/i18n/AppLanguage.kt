package app.podium.core.designsystem.i18n

import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import com.mochyy.mochymusic.R
import java.util.Locale

/** The application's language is independent of catalogue metadata. */
class AppLanguage private constructor(
    val tag: String,
    val nativeName: String,
    internal val sharedCopy: Map<String, String> = emptyMap(),
) {
    internal val isSpanish: Boolean get() = tag.substringBefore('-') == "es"

    fun text(copy: String): String = UiCatalog.text(this, copy)

    companion object {
        val ENGLISH = restore("en")

        fun restore(tag: String?): AppLanguage {
            val locale = Locale.forLanguageTag(tag.orEmpty()).takeIf { it.language.isNotEmpty() } ?: Locale.ENGLISH
            return AppLanguage(locale.toLanguageTag(), locale.getDisplayName(locale))
        }

        fun fromResources(resources: Resources): AppLanguage {
            val language = restore(resources.configuration.locales[0]?.toLanguageTag())
            return AppLanguage(language.tag, language.nativeName, sharedLabels.mapValues { resources.getString(it.value) })
        }

        private val sharedLabels = mapOf(
            "Home" to R.string.home,
            "Search" to R.string.search,
            "Settings" to R.string.settings,
            "Songs" to R.string.songs,
            "Artists" to R.string.artists,
            "Albums" to R.string.albums,
            "Playlists" to R.string.playlists,
            "History" to R.string.history,
            "Play" to R.string.play,
            "Pause" to R.string.pause,
            "Next" to R.string.next,
            "Shuffle" to R.string.shuffle,
            "Repeat" to R.string.repeat,
            "Queue" to R.string.queue,
            "Lyrics" to R.string.lyrics,
            "Now playing" to R.string.pc_hero_now_playing,
            "Add" to R.string.add_to_an_playlist,
            "More options" to R.string.more_options,
            "Open" to R.string.open,
            "Cancel" to R.string.cancel,
            "Continue" to R.string.onb_continue_button,
            "Unknown artist" to R.string.unknown_artist,
            "About" to R.string.about,
            "Language" to R.string.app_language,
        )
    }
}

val LocalAppLanguage = staticCompositionLocalOf { AppLanguage.ENGLISH }

/** Only for Podium-authored interface copy; never pass track, artist or user-entered names. */
@Composable
fun uiText(copy: String): String = LocalAppLanguage.current.text(copy)
