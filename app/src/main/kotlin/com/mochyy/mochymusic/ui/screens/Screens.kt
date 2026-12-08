// Screens.kt

package com.mochyy.mochymusic.ui.screens

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import com.mochyy.mochymusic.R

@Immutable
sealed class Screens(
    @StringRes val titleId: Int,
    val iconIdInactive: Int,
    val iconIdActive: Int,
    val route: String,
) {
    object Home : Screens(
        titleId = R.string.home,
        iconIdInactive = R.drawable.podium_home,
        iconIdActive = R.drawable.podium_home_filled,
        route = "home"
    )

    object Search : Screens(
        titleId = R.string.search,
        iconIdInactive = R.drawable.podium_search,
        iconIdActive = R.drawable.podium_search,
        route = "search_input"
    )

    object Library : Screens(
        titleId = R.string.your_library,
        iconIdInactive = R.drawable.podium_library,
        iconIdActive = R.drawable.podium_library_filled,
        route = "library"
    )

    object Settings : Screens(
        titleId = R.string.settings,
        iconIdInactive = R.drawable.podium_settings,
        iconIdActive = R.drawable.podium_settings,
        route = "settings"
    )

    object Vintage : Screens(
        titleId = R.string.opus_vintage_mode,
        iconIdInactive = R.drawable.opus_vintage_navigation,
        iconIdActive = R.drawable.opus_vintage_navigation,
        route = "vintage",
    )

    companion object {
        val MainScreens = listOf(Home, Search, Library, Settings)
    }
}

enum class NavigationTab {
    HOME, SEARCH
}

enum class DarkMode {
    AUTO, ON, OFF;

    fun usesDarkColors(systemDark: Boolean): Boolean = when (this) {
        AUTO -> systemDark
        ON -> true
        OFF -> false
    }
}

enum class LyricsPosition {
    LEFT, CENTER, RIGHT
}

enum class OptionStats {
    WEEKS, MONTHS, YEARS, CONTINUOUS
}
