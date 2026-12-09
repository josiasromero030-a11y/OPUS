// PlaylistForm.kt

package com.mochyy.mochymusic.ui.component

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.playlistcover.CoverChoice
import com.mochyy.mochymusic.playlistcover.PlaylistCoverGenerator
import com.mochyy.mochymusic.playlistcover.PlaylistCoverStyle
import com.mochyy.mochymusic.playlistcover.PlaylistCovers
import com.mochyy.mochymusic.ui.player.menu.MenuRowSurface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private const val MaxNameLength = 80
private const val MaxDescriptionLength = 300

/** How far the carousel overflows the sheet's side padding - the sheet pads its content by 20dp. */
private val SheetSidePadding = 20.dp

/**
 * What the create and edit sheets are editing. Plain state held outside the composition: the sheet
 * body and its pinned button bar are composed separately by the popup host, and both read it.
 */
@Stable
internal class PlaylistFormState(name: String, description: String) {
    var name by mutableStateOf(name)
    var description by mutableStateOf(description)

    /** The cover picked in the carousel; null while there is nothing to change. */
    var choice by mutableStateOf<CoverChoice?>(null)

    /** Whether a new playlist is created on YouTube Music as well. */
    var sync by mutableStateOf(false)

    /** Set while the work runs after Create/Done - the button is off and the sheet can't be closed. */
    var busy by mutableStateOf(false)
}

/**
 * The body of the create and edit sheets, as in the reference mocks: the cover carousel, then
 * "Playlist title" and "Playlist desc". Scrolls when the screen is short or the text large; the
 * sheet's own button bar stays pinned underneath.
 *
 * @param seed what a playlist with no top song yet takes its colours from.
 * @param extra anything the caller wants below the fields (the create sheet's sync switch).
 */
@Composable
internal fun PlaylistFormContent(
    form: PlaylistFormState,
    seed: String,
    artworkUrl: String?,
    startPage: Int,
    existingImage: String?,
    keepAllowed: Boolean,
    extra: (@Composable ColumnScope.() -> Unit)? = null,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            // room for the sheet's handle inside the scroll, so the covers slide up under its fade
            .padding(top = sheetHandleRoom(), bottom = 12.dp)
    ) {
        PlaylistCoverCarousel(
            title = form.name.ifBlank { stringResource(R.string.pc_playlist_default_title) },
            seed = seed,
            artworkUrl = artworkUrl,
            startPage = startPage,
            existingImage = existingImage,
            keepAllowed = keepAllowed,
            onChoice = { form.choice = it },
            modifier = Modifier.bleedHorizontally(SheetSidePadding),
        )

        Spacer(Modifier.height(22.dp))

        SheetLabel(stringResource(R.string.pc_playlist_title))
        Spacer(Modifier.height(8.dp))
        SheetTextField(
            value = form.name,
            onValueChange = { form.name = it.take(MaxNameLength) },
            placeholder = stringResource(R.string.pc_playlist_name_hint),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Next,
            ),
        )

        Spacer(Modifier.height(18.dp))

        SheetLabel(stringResource(R.string.pc_playlist_desc))
        Spacer(Modifier.height(8.dp))
        SheetTextField(
            value = form.description,
            onValueChange = { form.description = it.take(MaxDescriptionLength) },
            placeholder = stringResource(R.string.pc_playlist_desc_hint),
            singleLine = false,
            maxLines = 4,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        )

        if (extra != null) {
            Spacer(Modifier.height(18.dp))
            extra()
        }
    }
}


@Composable
internal fun CompactPlaylistForm(
    form: PlaylistFormState,
    seed: String,
    artworkUrl: String?,
    popup: PopupSheetState,
    onBack: () -> Unit,
    extra: (@Composable ColumnScope.() -> Unit)?,
) {
    Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(top = sheetHandleRoom(), bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, enabled = !form.busy) {
                Icon(painterResource(R.drawable.arrow_back), stringResource(R.string.update_back_desc))
            }
            Text(
                stringResource(R.string.opus_new_playlist),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SheetLabel(stringResource(R.string.playlist_name))
            SheetTextField(
                value = form.name,
                onValueChange = { if (!form.busy) form.name = it.take(MaxNameLength) },
                placeholder = stringResource(R.string.pc_playlist_name_hint),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            )
        }
        val coverTitle = form.name.ifBlank { stringResource(R.string.pc_playlist_default_title) }
        SheetOptionRow(
            title = stringResource(R.string.opus_choose_playlist_cover),
            leading = { PlaylistFormCover(form.choice, coverTitle, seed, artworkUrl) },
            trailing = { SheetIcon(R.drawable.podium_chevron_right) },
            enabled = !form.busy,
            onClick = { popup.choosePlaylistCover(coverTitle, seed, artworkUrl, form.choice) { form.choice = it } },
        )
        extra?.invoke(this)
    }
}

private fun PopupSheetState.choosePlaylistCover(
    title: String,
    seed: String,
    artworkUrl: String?,
    initial: CoverChoice?,
    onApply: (CoverChoice) -> Unit,
) {
    val selected = mutableStateOf(initial ?: CoverChoice.Generated(PlaylistCoverStyle.GRADIENT_TOP))
    var sheet: PopupSheetHandle? = null
    sheet = showWithHandle(
        buttonBar = {
            SheetPillButton(
                text = stringResource(R.string.done),
                onClick = {
                    onApply(selected.value)
                    sheet?.dismiss()
                },
            )
        },
    ) {
        val initialImage = (initial as? CoverChoice.Picked)?.uri
        val initialStyle = (initial as? CoverChoice.Generated)?.style ?: PlaylistCoverStyle.GRADIENT_TOP
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(top = sheetHandleRoom(), bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(stringResource(R.string.opus_choose_playlist_cover), style = MaterialTheme.typography.titleLarge)
            PlaylistCoverCarousel(
                title = title,
                seed = seed,
                artworkUrl = artworkUrl,
                startPage = if (initialImage != null) PlaylistCoverStyle.entries.size else initialStyle.ordinal,
                existingImage = null,
                keepAllowed = false,
                onChoice = { if (it != null) selected.value = it },
                modifier = Modifier.bleedHorizontally(SheetSidePadding),
                initialImage = initialImage,
            )
        }
    }
}

@Composable
private fun PlaylistFormCover(choice: CoverChoice?, title: String, seed: String, artworkUrl: String?) {
    val context = LocalContext.current.applicationContext
    val shape = RoundedCornerShape(8.dp)
    val tile = Modifier.size(48.dp).clip(shape).background(MenuRowSurface)
    if (choice is CoverChoice.Picked) {
        AsyncImage(choice.uri, contentDescription = null, modifier = tile, contentScale = ContentScale.Crop)
    } else {
        val style = (choice as? CoverChoice.Generated)?.style ?: PlaylistCoverStyle.GRADIENT_TOP
        val artwork by produceState<android.graphics.Bitmap?>(null, artworkUrl) {
            value = PlaylistCovers.loadArtwork(context, artworkUrl)
        }
        val cover by produceState<ImageBitmap?>(null, style, title, seed, artwork) {
            delay(100)
            value = withContext(Dispatchers.Default) {
                val palette = PlaylistCovers.paletteFor(artwork, seed)
                PlaylistCoverGenerator.render(style, title, palette, artwork, size = 144).asImageBitmap()
            }
        }
        val preview = cover
        if (preview != null) {
            Image(preview, contentDescription = null, modifier = tile, contentScale = ContentScale.Crop)
        } else {
            Box(tile, contentAlignment = Alignment.Center) { SheetIcon(R.drawable.podium_playlist_play) }
        }
    }
}
