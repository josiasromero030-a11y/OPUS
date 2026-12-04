package app.podium.opus

import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.edit
import app.podium.feature.settings.MusicFolderSettings
import app.podium.sources.api.FolderSelection
import app.podium.sources.api.MusicFolder
import com.mochyy.mochymusic.db.MusicDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext

internal class OpusFolders(
    context: Context,
    database: MusicDatabase,
    scope: CoroutineScope,
) : MusicFolderSettings {
    private val prefs = context.getSharedPreferences("opus_vintage_folders", Context.MODE_PRIVATE)
    private val current = MutableStateFlow(
        FolderSelection(
            prefs.getStringSet("include", emptySet()).orEmpty(),
            prefs.getStringSet("exclude", emptySet()).orEmpty(),
        ),
    )
    override val selection = current
    val paths = database.localSongsByCreateDateAsc().map { songs ->
        withContext(Dispatchers.IO) {
            songs.associate { song ->
                val path = song.song.localUri?.let(Uri::parse)?.let { uri ->
                    if (uri.scheme == "file") uri.path?.substringBeforeLast('/')
                    else if (Build.VERSION.SDK_INT >= 29) runCatching {
                        context.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.RELATIVE_PATH), null, null, null)
                            ?.use { if (it.moveToFirst()) it.getString(0) else null }
                    }.getOrNull() else null
                }
                song.id to path
            }
        }
    }.stateIn(scope, SharingStarted.Eagerly, emptyMap())

    override val folders = paths.map { paths ->
        paths.values.filterNotNull().groupingBy(FolderSelection.Companion::normalize)
            .eachCount().map { MusicFolder(it.key, it.value) }
    }.stateIn<List<MusicFolder>?>(scope, SharingStarted.Eagerly, null)

    override fun select(selection: FolderSelection) {
        prefs.edit {
            putStringSet("include", selection.included)
            putStringSet("exclude", selection.excluded)
        }
        current.value = selection
    }
}
