package app.podium.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.selection.selectable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.podium.core.designsystem.artwork.ArtworkImage
import app.podium.core.designsystem.i18n.uiText
import app.podium.core.designsystem.symbol.PodiumSymbol
import app.podium.core.designsystem.symbol.Symbol
import app.podium.core.designsystem.theme.PodiumTheme
import app.podium.core.designsystem.theme.Spacing
import app.podium.core.designsystem.tonal.ContinuousShape
import app.podium.core.designsystem.type.PodiumText
import androidx.compose.ui.graphics.compositeOver
import app.podium.core.interaction.InputTargetEffect
import app.podium.core.interaction.PodiumInput
import app.podium.core.interaction.WheelButton
import app.podium.core.interaction.WheelContext
import app.podium.core.interaction.rememberFocusListState
import app.podium.core.model.PlaylistCovers

/** The same name and optional artwork step for the two independent playlist libraries. */
@Composable
fun PlaylistEditor(
    currentName: String,
    currentCover: String?,
    editing: Boolean,
    canEditCover: Boolean,
    saving: Boolean,
    saveFailed: Boolean = false,
    onSave: (name: String, coverKey: String?) -> Unit,
) {
    val modern = LocalModernInterface.current
    var name by rememberSaveable { mutableStateOf(currentName) }
    var chosenCover by rememberSaveable { mutableStateOf<String?>(null) }
    val cover = chosenCover ?: currentCover ?: PlaylistCovers.DEFAULT.takeUnless { editing }
    val stage = LocalImmersiveHost.current
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val keyboardHost = LocalKeyboardHost.current
    val fieldFocus = remember { FocusRequester() }
    val focus = rememberFocusListState("playlist-editor")
    val rows = buildList {
        add("field")
        if (canEditCover) add("cover")
        if (saveFailed) add("error")
        add("done")
    }
    var pickerOpen by remember { mutableStateOf(false) }
    val closePicker: () -> Unit = {
        pickerOpen = false
        stage.close()
    }
    if (!LocalMiniature.current) {
        LaunchedEffect(Unit) {
            fieldFocus.requestFocus()
            if (!modern) focus.focus(rows.lastIndex)
        }
        KeyboardAwayOnLeave()
        DisposableEffect(stage) {
            onDispose { if (pickerOpen) closePicker() }
        }
    }
    val save = { if (name.isNotBlank() && !saving) onSave(name.trim(), chosenCover) }
    val activate: (Int) -> Unit = { index ->
        when (rows.getOrNull(index)) {
            "field" -> fieldFocus.requestFocus()
            "cover" -> {
                keyboardHost?.dismiss()
                focusManager.clearFocus(force = true)
                keyboard?.hide()
                pickerOpen = true
                stage.show(closePicker) {
                    PlaylistCoverPicker(cover, onClose = closePicker, onSelect = {
                        chosenCover = it
                        closePicker()
                    })
                }
            }
            "done" -> save()
        }
    }
    val render: @Composable (String, Boolean) -> Unit = { row, focused ->
        when (row) {
            "field" -> if (modern) ModernPlaylistName(name, { name = it }, fieldFocus, save)
                else PaperTextField(name, { name = it }, fieldFocus, save, placeholder = "Playlist name", description = "Playlist name")
            "cover" -> if (cover == null) {
                MenuRow("Choose cover", focused, leading = PodiumSymbol.PlaylistPlay)
            } else {
                TrackRow(uiText("Choose cover"), playlistCoverLabel(cover), focused, PlaylistCovers.uri(cover),
                    trailingContent = { Symbol(PodiumSymbol.ChevronRight, PodiumTheme.colors.labelSecondary, size = 16.dp) })
            }
            "error" -> PodiumText(uiText("Could not save the playlist. Try again."), PodiumTheme.type.caption,
                PodiumTheme.colors.critical, Modifier.padding(horizontal = Spacing.m))
            else -> {
                val label = if (editing) "Save playlist" else "Create playlist"
                val enabled = name.isNotBlank() && !saving
                if (modern) ModernPlaylistSave(label, enabled, save)
                else MenuRow(label, focused, enabled = enabled, showChevron = false)
            }
        }
    }
    val insets = LocalScreenInsets.current.listPadding()
    if (modern) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = insets) {
            items(rows, key = { it }) { row ->
                if (row == "cover") Box(Modifier.fillMaxWidth().clickable(role = Role.Button) {
                    activate(rows.indexOf(row))
                }) { render(row, false) } else render(row, false)
            }
        }
    } else {
        ListInputEffect(focus, onActivate = activate)
        FocusList(
            items = rows, state = focus, key = { it }, onActivate = activate,
            contentPadding = insets, focusable = { it != "field" && it != "error" },
            modifier = Modifier.fillMaxSize(),
        ) { row, _, focused -> render(row, focused) }
    }
}

@Composable
private fun ModernPlaylistName(name: String, edit: (String) -> Unit, focus: FocusRequester, save: () -> Unit) {
    val colors = PodiumTheme.colors
    val shape = ContinuousShape(12.dp)
    var focused by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth().padding(horizontal = Spacing.m, vertical = Spacing.s)
        .background(colors.canvasRaised, shape)
        .border(1.dp, if (focused) colors.highlightText else colors.separator, shape)
        .padding(horizontal = Spacing.m).heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) {
        if (name.isEmpty()) PodiumText(uiText("Playlist name"), PodiumTheme.type.row, colors.labelSecondary)
        CompositionLocalProvider(LocalTextSelectionColors provides TextSelectionColors(
            handleColor = colors.highlightText,
            backgroundColor = colors.highlightText.copy(alpha = .25f),
        )) {
            PodiumTextField(name, edit, PodiumTheme.type.row.copy(color = colors.labelPrimary), "Playlist name",
                Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }, focusRequester = focus,
                onAction = save, cursorColor = colors.highlightText)
        }
    }
}

@Composable
private fun ModernPlaylistSave(label: String, enabled: Boolean, save: () -> Unit) {
    val colors = PodiumTheme.colors
    val shape = ContinuousShape(14.dp)
    val fill = if (enabled) colors.highlightText else colors.highlightText.copy(alpha = .14f).compositeOver(colors.canvas)
    val ink = if (enabled) colors.canvas else colors.labelSecondary
    Box(Modifier.fillMaxWidth().padding(Spacing.m).heightIn(min = 48.dp)
        .background(fill, shape).clickable(enabled = enabled, role = Role.Button, onClick = save)
        .padding(horizontal = Spacing.m, vertical = Spacing.s), contentAlignment = Alignment.Center) {
        PodiumText(uiText(label), PodiumTheme.type.rowFocused, ink)
    }
}

@Composable
private fun playlistCoverLabel(key: String): String = if (key == PlaylistCovers.DEFAULT) {
    uiText("Default cover")
} else {
    uiText("Cover %d").format(PlaylistCovers.keys.indexOf(key) + 1)
}

@Composable
internal fun PlaylistCoverPicker(selectedKey: String?, onClose: () -> Unit, onSelect: (String) -> Unit) {
    val keys = PlaylistCovers.keys
    val colors = PodiumTheme.colors
    val initial = keys.indexOf(selectedKey).coerceAtLeast(0)
    val scroll = rememberLazyGridState(initialFirstVisibleItemIndex = initial)
    var focused by remember { mutableIntStateOf(initial) }
    var wheelUsed by remember { mutableStateOf(false) }
    InputTargetEffect(WheelContext.OVERLAY) { input ->
        when (input) {
            is PodiumInput.Rotate -> {
                val visible = scroll.layoutInfo.visibleItemsInfo
                val start = if (visible.any { it.index == focused }) focused else visible.firstOrNull()?.index ?: focused
                focused = (start + input.detents).coerceIn(0, keys.lastIndex)
                wheelUsed = true
                true
            }
            is PodiumInput.Press -> when (input.button) {
                WheelButton.CENTER -> { onSelect(keys[focused]); true }
                WheelButton.MENU -> { onClose(); true }
                else -> false
            }
            else -> false
        }
    }
    LaunchedEffect(focused, wheelUsed) {
        if (wheelUsed && scroll.layoutInfo.visibleItemsInfo.none {
                it.index == focused && it.offset.y >= 0 && it.offset.y + it.size.height <= scroll.layoutInfo.viewportEndOffset
            }) scroll.scrollToItem(focused)
    }
    Column(
        Modifier.fillMaxSize().background(colors.canvas).windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = Spacing.m),
    ) {
        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
            val back = uiText("Back")
            Box(Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClickLabel = back, onClick = onClose)
                .padding(horizontal = Spacing.s).semantics { contentDescription = back },
                contentAlignment = Alignment.Center) {
                Symbol(PodiumSymbol.ChevronLeft, colors.labelPrimary, size = 19.dp)
            }
            PodiumText(uiText("Choose cover"), PodiumTheme.type.rowFocused, colors.labelPrimary,
                Modifier.weight(1f).padding(horizontal = Spacing.s))
            if (selectedKey != null) ArtworkImage(PlaylistCovers.uri(selectedKey), 38.dp, playlistCoverLabel(selectedKey))
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(56.dp),
            state = scroll,
            modifier = Modifier.weight(1f).fillMaxWidth().testTag("playlist-cover-grid"),
            contentPadding = PaddingValues(top = Spacing.s, bottom = Spacing.m),
            horizontalArrangement = Arrangement.spacedBy(Spacing.s),
            verticalArrangement = Arrangement.spacedBy(Spacing.s),
        ) {
            itemsIndexed(keys, key = { _, key -> key }) { index, key ->
                val selected = key == selectedKey
                val label = playlistCoverLabel(key)
                val shape = ContinuousShape(9.dp)
                BoxWithConstraints(
                    Modifier.aspectRatio(1f)
                        .border(if (selected || (wheelUsed && index == focused)) 2.dp else 1.dp,
                            if (selected || (wheelUsed && index == focused)) colors.highlightText else colors.separator, shape)
                        .selectable(selected, role = Role.RadioButton) { onSelect(key) }
                        .semantics { contentDescription = label }
                        .padding(4.dp),
                ) {
                    ArtworkImage(PlaylistCovers.uri(key), maxWidth, label)
                    if (selected) {
                        Box(Modifier.align(Alignment.BottomEnd).background(colors.canvas, ContinuousShape(7.dp)).padding(2.dp)) {
                            Symbol(PodiumSymbol.CheckCircle, colors.highlightText, size = 16.dp)
                        }
                    }
                }
            }
        }
    }
}
