package com.mochyy.mochymusic.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import java.text.Normalizer
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.constants.SYSTEM_DEFAULT
import com.mochyy.mochymusic.ui.component.PopupSheetHandle
import com.mochyy.mochymusic.ui.component.PopupSheetState
import com.mochyy.mochymusic.ui.component.SheetLabel
import com.mochyy.mochymusic.ui.component.SheetOptionRow
import com.mochyy.mochymusic.ui.component.SheetSearchField
import com.mochyy.mochymusic.ui.utils.stableSystemBars
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

internal class LanguageOption(val tag: String, val nativeName: String, val englishName: String, localizedName: String) {
    // "in" and "id" are both indonesian, so tags are compared the way locale writes them
    val normalized: String = Locale.forLanguageTag(tag).toLanguageTag()
    private val searchable = listOf(nativeName, englishName, localizedName, tag).map(::languageSearchText)

    fun matches(needle: String) = searchable.any { needle in it }
}

private val languageDiacritics = Regex("""\p{M}+""")
internal fun languageSearchText(value: String): String =
    languageDiacritics.replace(Normalizer.normalize(value.trim().lowercase(Locale.ROOT), Normalizer.Form.NFD), "")

internal fun languageOptions(tags: Array<String>, displayLocale: Locale): List<LanguageOption> =
    tags.map { tag ->
        val locale = Locale.forLanguageTag(tag)
        LanguageOption(tag, appLanguageNativeName(tag), locale.getDisplayName(Locale.ENGLISH), locale.getDisplayName(displayLocale))
    }.sortedBy { it.nativeName.lowercase(Locale.ROOT) }


internal fun appLanguageNativeName(tag: String): String {
    if (tag == "id" || tag == "in") return "Bahasa Indonesia"
    val locale = Locale.forLanguageTag(tag)
    return locale.getDisplayName(locale).ifBlank { tag }
}

// the app's own language, searchable by its own name, its english name or its code
fun PopupSheetState.showAppLanguageSheet(selected: String, onSelect: (String) -> Unit) {
    var sheet: PopupSheetHandle? = null
    sheet = showWithHandle {
        AppLanguagePicker(selected) { tag ->
            // picking a language can restart the screen, so the sheet is on its way out first
            sheet?.dismiss()
            onSelect(tag)
        }
    }
}

@Composable
internal fun AppLanguagePicker(
    selected: String,
    modifier: Modifier = Modifier,
    setup: Boolean = false,
    onPick: (String) -> Unit,
) {
    val context = LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    // every language named in its own words, worked out off the main thread so the sheet opens without a hitch
    val locale = LocalConfiguration.current.locales[0]
    val options by produceState(initialValue = emptyList<LanguageOption>(), locale) {
        value = withContext(Dispatchers.Default) {
            languageOptions(context.resources.getStringArray(R.array.app_language_tags), locale)
        }
    }
    val chosen = remember(selected) { Locale.forLanguageTag(selected).toLanguageTag() }
    val systemDefault = stringResource(R.string.system_default)
    val followDevice = if (setup) {
        val device = com.mochyy.mochymusic.i18n.AppLanguage.systemLocale(context)
        device.getDisplayName(device)
    } else stringResource(R.string.app_language_follow_device)
    val needle = languageSearchText(query)
    val filtered = remember(options, needle) { options.filter { it.matches(needle) } }
    val showSystem = needle in languageSearchText(systemDefault) || needle in languageSearchText(followDevice)
    // the list runs to the screen's bottom edge, so its last row clears the gesture bar
    val navBottom = WindowInsets.stableSystemBars.asPaddingValues().calculateBottomPadding()

    Column(modifier.fillMaxWidth().fillMaxHeight()) {
        SheetLabel(stringResource(R.string.app_language), Modifier.padding(start = 4.dp))
        if (!setup) Text(
            text = stringResource(R.string.app_language_incomplete),
            color = Color.White.copy(alpha = 0.55f),
            fontSize = 13.sp,
            lineHeight = 18.sp,
            modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 14.dp),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            SheetSearchField(query, { query = it }, stringResource(R.string.app_language_search), Modifier.weight(1f))
            if (query.isNotEmpty()) {
                IconButton(onClick = { query = "" }) {
                    Icon(painterResource(R.drawable.close), stringResource(R.string.settings_clear_search), tint = Color.White)
                }
            }
        }
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(top = 14.dp, bottom = 12.dp + navBottom),
            modifier = Modifier.fillMaxWidth().weight(1f),
        ) {
            if (needle.isNotEmpty() && !showSystem && filtered.isEmpty()) {
                item { Text(stringResource(R.string.no_results_found), Modifier.padding(12.dp), color = Color.White) }
            }
            if (showSystem) {
                item(key = SYSTEM_DEFAULT, contentType = "language") {
                    SheetOptionRow(
                        title = systemDefault,
                        subtitle = followDevice,
                        onClick = { onPick(SYSTEM_DEFAULT) },
                        leading = { ChoiceMark(selected == SYSTEM_DEFAULT) },
                    )
                }
            }
            items(filtered, key = { it.tag }, contentType = { "language" }) { option ->
                SheetOptionRow(
                    title = option.nativeName,
                    subtitle = option.englishName.takeUnless { setup || it.equals(option.nativeName, ignoreCase = true) },
                    onClick = { onPick(option.tag) },
                    leading = { ChoiceMark(selected != SYSTEM_DEFAULT && option.normalized == chosen) },
                )
            }
        }
    }
}
