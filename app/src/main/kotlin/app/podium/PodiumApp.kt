package app.podium

import app.podium.core.designsystem.i18n.LocalAppLanguage
import app.podium.core.designsystem.i18n.uiText

import android.app.Activity
import android.content.Intent
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import kotlin.math.roundToInt
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.scene.Scene
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import androidx.navigation3.ui.NavDisplay
import app.podium.core.common.DiskActivity
import app.podium.core.common.Outcome
import app.podium.core.designsystem.artwork.BackgroundExtension
import app.podium.core.designsystem.artwork.LocalArtworkLoader
import app.podium.core.designsystem.artwork.rememberArtworkState
import app.podium.core.designsystem.component.GlassMenu
import app.podium.core.designsystem.component.ImmersiveHost
import app.podium.core.designsystem.component.KeyboardHost
import app.podium.core.designsystem.component.KeyboardStyle
import app.podium.core.designsystem.component.LocalImmersiveHost
import app.podium.core.designsystem.component.LocalKeyboardHost
import app.podium.core.designsystem.component.LocalKeyboardStyle
import app.podium.core.designsystem.component.LocalOverlayHost
import app.podium.core.designsystem.component.LocalPaperKey
import app.podium.core.designsystem.component.LocalColumnTransition
import app.podium.core.designsystem.component.LocalPaperLenses
import app.podium.core.designsystem.component.PaperLenses
import app.podium.core.designsystem.component.LocalScreenInsets
import app.podium.core.designsystem.component.MiniPlayer
import app.podium.core.designsystem.component.OverlayHost
import app.podium.core.designsystem.component.PaperGeometry
import app.podium.core.designsystem.component.paperBack
import app.podium.core.designsystem.component.paperForward
import app.podium.core.designsystem.component.PodWheel
import app.podium.core.designsystem.component.ScreenInsets
import app.podium.core.designsystem.component.WheelKeyboard
import app.podium.core.designsystem.glass.GlassHost
import app.podium.core.designsystem.glass.scrollEdgeFade
import app.podium.core.designsystem.shell.BootScreen
import app.podium.core.designsystem.shell.BootReveal
import app.podium.core.designsystem.shell.DeviceBody
import app.podium.core.designsystem.shell.MediaVolumeControl
import app.podium.core.designsystem.shell.DeviceHardware
import app.podium.core.designsystem.shell.LocalVolumeActivity
import app.podium.core.designsystem.shell.LocalShellDisplayColors
import app.podium.core.designsystem.shell.LocalShellRendering
import app.podium.core.designsystem.shell.ShellRendering
import app.podium.core.designsystem.shell.rememberVolumeVisibility
import app.podium.core.designsystem.symbol.PodiumSymbol
import app.podium.core.designsystem.shell.DeviceLayout
import app.podium.core.designsystem.shell.PowerButton
import app.podium.core.designsystem.shell.ScreenHeader
import app.podium.core.designsystem.shell.ScreenHeaderHeight
import app.podium.core.designsystem.shell.ShellPalette
import app.podium.core.designsystem.shell.StatusLeds
import app.podium.core.designsystem.shell.palette
import app.podium.core.designsystem.theme.Atmosphere
import app.podium.core.designsystem.theme.AtmosphereBackground
import app.podium.core.designsystem.theme.DisplayBackground
import app.podium.core.designsystem.theme.DisplayColors
import app.podium.core.designsystem.theme.DisplayStyle
import app.podium.core.designsystem.theme.DisplayTheme
import app.podium.core.designsystem.theme.LightColors
import app.podium.core.designsystem.tonal.AlbumAtmosphere
import app.podium.core.designsystem.tonal.LocalAlbumTone
import app.podium.core.designsystem.tonal.TonePalette
import app.podium.core.designsystem.tonal.defocus
import app.podium.core.designsystem.tonal.rememberAlbumTone
import app.podium.core.designsystem.tonal.rememberCoverAnalysis
import app.podium.core.designsystem.tonal.rememberResolvedAlbumTone
import app.podium.core.designsystem.theme.LocalDisplaySurface
import app.podium.core.designsystem.theme.LocalPodiumColors
import app.podium.core.designsystem.theme.PodiumMotion
import app.podium.core.designsystem.theme.PodiumTheme
import app.podium.core.designsystem.theme.LyricsTheme
import app.podium.core.designsystem.theme.LyricsBackground
import app.podium.core.designsystem.theme.LocalLyricsTheme
import app.podium.core.designsystem.theme.LocalLyricsBackground
import app.podium.core.designsystem.theme.Spacing
import app.podium.core.interaction.Clicker
import app.podium.core.interaction.DoublePress
import app.podium.core.interaction.Feedback
import app.podium.core.interaction.InputRouter
import app.podium.core.interaction.LocalFeedback
import app.podium.core.interaction.LocalInputRouter
import app.podium.core.interaction.PodiumHaptics
import app.podium.core.interaction.PodiumInput
import app.podium.core.interaction.WheelButton
import app.podium.core.model.AlbumId
import app.podium.core.model.ArtistId
import app.podium.core.model.PlaylistId
import app.podium.core.model.Track
import app.podium.core.model.TrackId
import app.podium.feature.library.AddSongsScreen
import app.podium.feature.library.AlbumScreen
import app.podium.feature.library.AlbumsScreen
import app.podium.feature.library.ArtistScreen
import app.podium.feature.library.ArtistsScreen
import app.podium.feature.library.CoverFlowScreen
import app.podium.feature.library.FavoritesScreen
import app.podium.feature.library.VintageSelectionResume
import app.podium.feature.library.HomeScreen
import app.podium.feature.library.LibraryIndex
import app.podium.feature.library.LibraryState
import app.podium.feature.library.LocalPlaylistPicker
import app.podium.feature.library.MusicScreen
import app.podium.feature.library.NamePlaylistScreen
import app.podium.feature.library.PlaylistPicker
import app.podium.feature.library.PlaylistScreen
import app.podium.feature.library.PlaylistsScreen
import app.podium.feature.library.SongsScreen
import app.podium.feature.nowplaying.LyricsScreen
import app.podium.feature.nowplaying.LocalNostalgicTraySession
import app.podium.feature.nowplaying.LocalShellPlaybackSurface
import app.podium.feature.nowplaying.ShellPlaybackSurface
import app.podium.player.api.supportsEqualizer
import app.podium.feature.nowplaying.NostalgicTraySession
import app.podium.feature.nowplaying.NowPlayingScreen
import app.podium.feature.nowplaying.sleepTimerMenu
import app.podium.feature.nowplaying.UpNextScreen
import app.podium.feature.online.OnlineActions
import app.podium.feature.online.OnlinePlace
import app.podium.feature.online.OnlineScreen
import app.podium.feature.online.showAddToPlaylist
import app.podium.feature.settings.AppearanceLevel
import app.podium.feature.settings.AppearanceScreen
import app.podium.feature.settings.BackgroundScreen
import app.podium.feature.settings.ColorTarget
import app.podium.feature.settings.CustomColorScreen
import app.podium.feature.settings.DeviceBodyScreen
import app.podium.feature.settings.FinishScreen
import app.podium.feature.settings.FontScreen
import app.podium.feature.settings.LevelScreen
import app.podium.feature.settings.LyricsFontScreen
import app.podium.feature.settings.LyricsThemeScreen
import app.podium.space.LocalPodiumSpace
import app.podium.space.HelpContent
import app.podium.space.StickerDetail
import app.podium.space.StickerGallery
import app.podium.stickers.Sticker
import app.podium.stickers.StickerEditor
import app.podium.stickers.StickerEditorBar
import app.podium.stickers.StickerEditorState
import app.podium.stickers.StickerLayer
import app.podium.core.designsystem.shell.ShellSurface
import app.podium.stickers.StickerMaker
import app.podium.guide.GuideDisplay
import app.podium.guide.GuideStep
import app.podium.guide.LessonPhase
import app.podium.guide.GuideContact
import app.podium.guide.GuideGesture
import app.podium.guide.demonstrateVintageLesson
import app.podium.guide.guideContact
import com.mochyy.mochymusic.ui.utils.AppMotion
import app.podium.guide.guideStickerCue
import app.podium.opus.opusId
import app.podium.guide.guideControlHighlight
import app.podium.guide.guideWheelHighlight
import app.podium.guide.rememberGuidePractice
import app.podium.guide.rememberGuideStickers
import app.podium.guide.rememberGuideIndicatorPhase
import app.podium.guide.guidePinchHighlight
import app.podium.guide.GuideSpaceNavigation
import app.podium.guide.GuideState
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import app.podium.core.interaction.LocalHapticEngine
import app.podium.core.interaction.HapticEngine
import app.podium.core.interaction.rememberPodiumHaptics
import app.podium.space.SpacePanel
import app.podium.space.SpacePhase
import app.podium.space.SpacePage
import app.podium.space.rememberPodiumSpaceState
import app.podium.space.PodiumSpace
import app.podium.feature.settings.MusicFoldersScreen
import app.podium.feature.settings.OnlineServiceScreen
import app.podium.feature.settings.SettingsScreen
import app.podium.feature.settings.ThemeScreen
import app.podium.feature.settings.VirtualDisplayScreen
import app.podium.player.api.PlaybackStatus
import app.podium.player.api.PlayIntent
import app.podium.player.api.PlaybackController
import app.podium.player.api.PlaybackSnapshot
import app.podium.sources.api.ArtistSummary
import app.podium.sources.api.CapabilityAction
import app.podium.sources.api.MusicEnvironment
import app.podium.sources.api.RemoteContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Places on the paper (D-29): the hierarchy inside the screen. Album and Artist carry their ids,
 * so they survive process death through [BackStackSaver] like everything else.
 */
sealed interface Dest {
    data object Home : Dest
    data object Music : Dest
    data object CoverFlow : Dest
    data object Albums : Dest
    data object Artists : Dest
    data object Songs : Dest
    data object Favorites : Dest
    data object LocalMusic : Dest
    data object DeviceSongs : Dest
    data object LocalScan : Dest
    data object LocalImportProgress : Dest
    data object LocalImportPlaylist : Dest
    data object SelectionPlaylist : Dest

    /** Music ▸ Playlists (D-106), one playlist, adding songs to it, and naming one. */
    data object Playlists : Dest
    data class Playlist(val id: String, val name: String) : Dest
    data class AddSongs(val playlistId: String) : Dest
    data class NamePlaylist(val playlistId: String? = null, val currentName: String = "") : Dest
    data object NowPlaying : Dest
    data object ModernOffline : Dest
    data object ModernImportProviders : Dest
    data object ModernImportCsv : Dest
    data object ModernAudioSettings : Dest
    data object AudioDevices : Dest
    data object UpNext : Dest

    /** Now Playing ▸ Lyrics: the whole display is the lyric (no header, no mini player). */
    data object Lyrics : Dest
    data object Settings : Dest
    data class SettingsCategory(val group: app.podium.feature.settings.SettingsGroup) : Dest
    data object Language : Dest

    /** Settings ▸ Appearance (D-41) and its two halves. */
    data object VolumeControl : Dest
    data object Appearance : Dest
    data object DeviceBody : Dest
    data object LyricsAppearance : Dest
    data object VirtualDisplay : Dest
    data object ShellPlaybackDesign : Dest
    data object Theme : Dest
    data object Font : Dest
    data object LyricsFont : Dest

    /** Settings ▸ Appearance ▸ Virtual display ▸ Lyrics theme (D-81). */
    data object LyricsTheme : Dest
    data object Background : Dest
    data object Finish : Dest
    data object CustomColor : Dest

    /** The display's background colour, in the colour editor. */
    data object DisplayColor : Dest

    /** A 0–1 level edited with the Wheel (grain, glitter, background opacity). */
    data class Level(val level: AppearanceLevel) : Dest

    /** Settings ▸ the online music service (D-38): account, the app that plays, hand-off. */
    data object OnlineSources : Dest

    /** Settings ▸ the online music service ▸ Channel (D-86). */
    data object OnlineChannel : Dest

    /** Settings ▸ Custom sources (D-91), adding one, one source, and one of its text settings. */
    data object CustomSources : Dest
    data object ImportPlaylist : Dest
    data object AddCustomSource : Dest
    data class CustomSource(val id: String) : Dest
    data class CustomSourceOption(val id: String, val key: String) : Dest
    data class Album(val id: AlbumId) : Dest
    data class Artist(val id: ArtistId) : Dest

    /** A level of the music-folder tree in Settings ("" is the top). */
    data class MusicFolders(val path: String) : Dest

    /** Settings ▸ Equaliser (D-76), and one of its bands. */
    data object Equalizer : Dest
    data class EqualizerBand(val band: Int) : Dest

    /** A place in the ONLINE section (D-34). */
    data class Online(val place: OnlinePlace) : Dest
}

private val fixedDests = listOf(
    Dest.Home, Dest.Music, Dest.CoverFlow, Dest.Albums, Dest.Artists, Dest.Songs, Dest.Favorites, Dest.LocalMusic, Dest.DeviceSongs, Dest.LocalScan, Dest.LocalImportProgress, Dest.LocalImportPlaylist, Dest.SelectionPlaylist, Dest.Playlists, Dest.NowPlaying,
    Dest.UpNext, Dest.AudioDevices, Dest.ModernOffline, Dest.ModernImportProviders, Dest.ModernAudioSettings, Dest.Lyrics, Dest.Settings, Dest.Language, Dest.VolumeControl, Dest.Appearance, Dest.DeviceBody, Dest.VirtualDisplay, Dest.ShellPlaybackDesign, Dest.LyricsAppearance, Dest.Theme, Dest.Font,
    Dest.LyricsFont, Dest.LyricsTheme, Dest.Background, Dest.Finish, Dest.CustomColor, Dest.DisplayColor, Dest.OnlineSources, Dest.OnlineChannel, Dest.Equalizer,
    Dest.CustomSources, Dest.AddCustomSource, Dest.ImportPlaylist, Dest.ModernImportCsv,
).associateBy { it.toString() }

internal fun Dest.encode(): String = when (this) {
    is Dest.SettingsCategory -> "SettingsCategory:${group.name}"
    is Dest.Album -> "Album:${id.value}"
    is Dest.Artist -> "Artist:${id.value}"
    is Dest.MusicFolders -> "MusicFolders:$path"
    is Dest.Online -> "Online:" + OnlinePlace.encode(place)
    is Dest.Level -> "Level:${level.name}"
    is Dest.EqualizerBand -> "EqualizerBand:$band"
    is Dest.CustomSource -> "CustomSource:$id"
    is Dest.CustomSourceOption -> "CustomSourceOption:$id\u0000$key"
    is Dest.Playlist -> "Playlist:$id\u0000$name"
    is Dest.AddSongs -> "AddSongs:$playlistId"
    is Dest.NamePlaylist -> "NamePlaylist:${playlistId.orEmpty()}\u0000$currentName"
    else -> toString()
}

private fun decodeDest(text: String): Dest? = when {
    text.startsWith("SettingsCategory:") -> app.podium.feature.settings.SettingsGroup.entries.firstOrNull { it.name == text.removePrefix("SettingsCategory:") }?.let(Dest::SettingsCategory)
    text.startsWith("Album:") -> Dest.Album(AlbumId(text.removePrefix("Album:")))
    text.startsWith("Artist:") -> Dest.Artist(ArtistId(text.removePrefix("Artist:")))
    text.startsWith("MusicFolders:") -> Dest.MusicFolders(text.removePrefix("MusicFolders:"))
    text.startsWith("Online:") -> OnlinePlace.decode(text.removePrefix("Online:"))?.let(Dest::Online)
    text.startsWith("Level:") -> AppearanceLevel.entries.firstOrNull { it.name == text.removePrefix("Level:") }?.let(Dest::Level)
    text.startsWith("EqualizerBand:") -> text.removePrefix("EqualizerBand:").toIntOrNull()
        ?.takeIf { it in app.podium.player.api.EqualizerSettings.BANDS_HZ.indices }?.let(Dest::EqualizerBand)
    text.startsWith("CustomSource:") -> Dest.CustomSource(text.removePrefix("CustomSource:"))
    text.startsWith("CustomSourceOption:") -> text.removePrefix("CustomSourceOption:").split('\u0000').takeIf { it.size == 2 }
        ?.let { (id, key) -> Dest.CustomSourceOption(id, key) }
    text.startsWith("Playlist:") -> text.removePrefix("Playlist:").split('\u0000', limit = 2).takeIf { it.size == 2 }
        ?.let { (id, name) -> Dest.Playlist(id, name) }
    text.startsWith("AddSongs:") -> Dest.AddSongs(text.removePrefix("AddSongs:"))
    text.startsWith("NamePlaylist:") -> text.removePrefix("NamePlaylist:").split('\u0000', limit = 2).takeIf { it.size == 2 }
        ?.let { (id, name) -> Dest.NamePlaylist(id.ifEmpty { null }, name) }
    else -> fixedDests[text]
}

internal fun restoreBackStack(names: List<String>, modern: Boolean): List<Dest> {
    val stack = ArrayList<Dest>(names.size)
    for (destination in names.mapNotNull(::decodeDest)) {
        val previous = stack.lastOrNull()
        if (!modern && destination == Dest.Online(OnlinePlace.Liked)) {
            return listOf(Dest.Home, Dest.Favorites)
        }
        val retired = if (modern) previous == Dest.ModernOffline && destination in setOf(Dest.Playlists, Dest.Artists)
        else (previous == Dest.Music && destination == Dest.Favorites) ||
            (previous == Dest.Online(OnlinePlace.Menu) && destination in setOf(Dest.Online(OnlinePlace.Library), Dest.Online(OnlinePlace.History)))
        if (retired) {
            if (!modern && destination == Dest.Favorites) return listOf(Dest.Home, Dest.Favorites)
            if (!modern && destination == Dest.Online(OnlinePlace.Library) && names.lastOrNull() == Dest.Online(OnlinePlace.Liked).encode()) {
                return listOf(Dest.Home, Dest.Favorites)
            }
            break
        }
        stack += destination
    }
    return stack.ifEmpty { listOf(Dest.Home) }
}

private fun backStackSaver(modern: Boolean) = listSaver<SnapshotStateList<Dest>, String>(
    save = { stack -> stack.map { it.encode() } },
    restore = { names -> mutableStateListOf(*restoreBackStack(names, modern).toTypedArray()) },
)
internal val BackStackSaver = backStackSaver(modern = true)
private val VintageBackStackSaver = backStackSaver(modern = false)

/** The header title for a place on the paper. */
@Composable
internal fun titleOf(dest: Dest, graph: AppGraph): String = when (dest) {
    Dest.Home -> if (app.podium.core.designsystem.component.LocalModernInterface.current) uiText("Podium")
        else if (app.podium.core.designsystem.i18n.LocalAppLanguage.current.isSpanish) "Menú" else "Menu"
    Dest.Music -> androidx.compose.ui.res.stringResource(com.mochyy.mochymusic.R.string.opus_vintage_library)
    Dest.LocalMusic -> app.podium.feature.library.localMusicLabel()
    Dest.DeviceSongs -> uiText("Songs")
    Dest.LocalScan -> androidx.compose.ui.res.stringResource(com.mochyy.mochymusic.R.string.lib_picker_add_music)
    Dest.LocalImportProgress -> androidx.compose.ui.res.stringResource(com.mochyy.mochymusic.R.string.lib_transfer_import_title)
    Dest.LocalImportPlaylist, Dest.SelectionPlaylist -> uiText("New playlist")
    Dest.CoverFlow -> uiText("Cover Flow")
    Dest.Albums -> uiText("Albums")
    Dest.Artists -> uiText("Artists")
    Dest.Songs -> uiText("Songs")
    Dest.Favorites -> uiText("Favorites")
    Dest.Playlists -> uiText("Playlists")
    Dest.ImportPlaylist, Dest.ModernImportProviders, Dest.ModernImportCsv -> uiText("Import playlist")
    is Dest.Playlist -> graph.playlists.playlists.collectAsStateWithLifecycle().value?.firstOrNull { it.id == dest.id }?.name ?: dest.name
    is Dest.AddSongs -> uiText("Add songs")
    is Dest.NamePlaylist -> uiText(if (dest.playlistId == null) "New playlist" else "Rename")
    Dest.NowPlaying -> uiText("Now Playing")
    Dest.ModernOffline -> uiText("Offline")
    Dest.ModernAudioSettings -> uiText("Audio")
    Dest.AudioDevices -> uiText("Dispositivos")
    Dest.UpNext -> uiText("Up Next")
    Dest.Lyrics -> uiText("Lyrics")
    Dest.Settings -> uiText("Settings")
    is Dest.SettingsCategory -> uiText(if (app.podium.core.designsystem.component.LocalModernInterface.current) dest.group.title else when (dest.group) { app.podium.feature.settings.SettingsGroup.DISPLAY_CONTROLS -> "Controls"; app.podium.feature.settings.SettingsGroup.SOUND_FEEDBACK -> "Audio"; else -> dest.group.title })
    Dest.Language -> uiText("Language")
    is Dest.MusicFolders -> if (dest.path.isEmpty()) uiText("Music folders") else dest.path.trimEnd('/').substringAfterLast('/')
    is Dest.Online -> when (val place = dest.place) {
        OnlinePlace.Menu -> if (app.podium.core.designsystem.component.LocalModernInterface.current) uiText(place.title)
            else androidx.compose.ui.res.stringResource(com.mochyy.mochymusic.R.string.opus_vintage_discover)
        is OnlinePlace.Collection, is OnlinePlace.Artist, is OnlinePlace.Shelf,
        is OnlinePlace.Genre, is OnlinePlace.LiveGenre, is OnlinePlace.MyPlaylist -> place.title
        else -> uiText(place.title)
    }
    Dest.VolumeControl -> uiText("Control de volumen")
    Dest.Appearance -> if (app.podium.core.designsystem.component.LocalModernInterface.current) uiText("Modern Design")
        else androidx.compose.ui.res.stringResource(com.mochyy.mochymusic.R.string.opus_vintage_customization)
    Dest.DeviceBody -> uiText("Device body")
    Dest.LyricsAppearance -> uiText("Lyrics")
    Dest.VirtualDisplay -> uiText("Virtual display")
    Dest.ShellPlaybackDesign -> uiText("Now Playing")
    Dest.Theme -> uiText("Theme")
    Dest.Font -> uiText("Font")
    Dest.LyricsFont -> uiText("Lyrics font")
    Dest.LyricsTheme -> uiText("Lyrics theme")
    Dest.Background -> uiText("Background")
    Dest.Finish -> uiText("Temas")
    Dest.CustomColor -> uiText("Custom color")
    Dest.DisplayColor -> uiText("Background color")
    is Dest.Level -> uiText(dest.level.label)
    Dest.Equalizer -> uiText("Equaliser")
    is Dest.EqualizerBand -> app.podium.feature.settings.bandLabel(dest.band)
    Dest.OnlineSources -> graph.onlineService.state.collectAsStateWithLifecycle().value?.name ?: uiText("Online music")
    Dest.OnlineChannel -> uiText("Channel")
    Dest.CustomSources -> uiText("Custom sources")
    Dest.AddCustomSource -> uiText("Add a source")
    is Dest.CustomSource -> uiText("Source")
    is Dest.CustomSourceOption -> uiText("Setting")
    is Dest.Album -> {
        val album by remember(dest) { graph.library.album(dest.id) }.collectAsStateWithLifecycle(initialValue = null)
        album?.album?.title ?: uiText("Album")
    }
    is Dest.Artist -> {
        val artist by remember(dest) { graph.library.artist(dest.id) }.collectAsStateWithLifecycle(initialValue = null)
        artist?.artist?.name ?: uiText("Artist")
    }
}

/**
 * The device (D-26). The window is the device's body in the chosen finish; a recessed virtual
 * screen above the Wheel holds the whole interface; a small power button sits beside the Wheel.
 * All input reaches screens through the [InputRouter]; anything a screen doesn't consume falls
 * through to the global handlers here.
 */
@Composable
internal fun PodiumApp(
    graph: AppGraph,
    onSourceAction: (CapabilityAction) -> Unit,
    onTurnOff: () -> Unit,
    onReturn: () -> Unit,
    onGuideModern: () -> Unit,
) {
    val language by graph.deviceSettings.language.collectAsStateWithLifecycle()
    val shellOpaque by graph.deviceSettings.shellReduceTransparency.collectAsStateWithLifecycle()
    val traySession = rememberSaveable(saver = NostalgicTraySession.Saver) { NostalgicTraySession() }
    CompositionLocalProvider(LocalNostalgicTraySession provides traySession, LocalAppLanguage provides language, LocalShellRendering provides ShellRendering.REALISTIC, app.podium.core.designsystem.glass.LocalShellMiniOpaque provides shellOpaque) {
        PodiumAppContent(graph, onSourceAction, onTurnOff, onReturn, onGuideModern)
    }
}

@Composable
private fun PodiumAppContent(
    graph: AppGraph,
    onSourceAction: (CapabilityAction) -> Unit,
    onTurnOff: () -> Unit,
    onReturn: () -> Unit,
    onGuideModern: () -> Unit,
) {
    val copyLanguage = LocalAppLanguage.current
    val appearance by graph.deviceSettings.appearance.collectAsStateWithLifecycle()
    val preview by graph.deviceSettings.preview.collectAsStateWithLifecycle()
    val effective = preview ?: appearance
    val displayImage by graph.displayImages.state.collectAsStateWithLifecycle()
    LaunchedEffect(effective.screen.imageUri) { graph.displayImages.show(effective.screen.imageUri) }
    val animations by graph.deviceSettings.animations.collectAsStateWithLifecycle()
    val blur by graph.deviceSettings.blur.collectAsStateWithLifecycle()
    val opaqueShell = app.podium.core.designsystem.glass.LocalShellMiniOpaque.current
    PodiumTheme(
        displayTheme = effective.display,
        animationsEnabled = animations,
        glassTier = if (blur) app.podium.core.designsystem.theme.deviceGlassTier()
            else app.podium.core.designsystem.glass.GlassTier.Solid,
        display = effective.screen,
        displayImage = displayImage.image?.takeIf { displayImage.uri == effective.screen.imageUri },
    ) {
        val controller = graph.playbackController
        val snapshot by controller.snapshot.collectAsStateWithLifecycle()
        val power by graph.power.collectAsStateWithLifecycle()
        // Where the music is heard (D-52). A route switched in the system's output picker sends no
        // event, so it's looked at again every few seconds while Podium is in front.
        val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
        LaunchedEffect(lifecycle) {
            lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
                while (true) {
                    graph.audioOutput.refresh()
                    kotlinx.coroutines.delay(OUTPUT_REFRESH_MS)
                }
            }
        }
        val colors = PodiumTheme.colors

        val backStack = rememberSaveable(saver = VintageBackStackSaver) { mutableStateListOf<Dest>(Dest.Home) }
        val navigator = remember(backStack) { Navigator(backStack) }
        val guide = remember(graph) { GuideState(graph.guide) }
        var pendingPracticePhoto by rememberSaveable { mutableStateOf<String?>(null) }
        val photoStep = GuideStep.entries.firstOrNull { it.name == pendingPracticePhoto }
        val guideStep = guide.step ?: photoStep
        val practice = rememberGuidePractice(guide, guideStep)
        val demoGesture = remember(guideStep, guide.phase) { GuideGesture() }
        val guidePracticing = guide.phase == LessonPhase.Practice
        val practiceFinish = guideStep == GuideStep.DESIGN && practice?.designLayout != null
        val guideStickers = rememberGuideStickers(guideStep == GuideStep.PINCH || guideStep == GuideStep.STICKERS, guidePracticing)
        val palette = (if (practiceFinish) effective.copy(preset = app.podium.core.designsystem.shell.FinishPreset.ANODIZED_BLUE)
            else effective).palette(colors.isDark)
        val outputState by graph.audioOutput.state.collectAsStateWithLifecycle()
        val mediaVolume by graph.volume.state.collectAsStateWithLifecycle()
        val volumeVisibility = rememberVolumeVisibility(mediaVolume.level)
        LaunchedEffect(graph.volume, volumeVisibility) {
            graph.volume.activity.collect { volumeVisibility.adjusted() }
        }
        val volumeControlSettings by graph.deviceSettings.volumeControl.collectAsStateWithLifecycle()
        val hardwareAccent = if (palette.isGlass) colors.highlightText else palette.accent
        val router = remember { InputRouter() }
        val overlay = remember { OverlayHost() }
        // A moment that takes the whole display (D-104): Now Playing's vinyl.
        val immersive = remember { ImmersiveHost() }
        // Typing (D-45): fields open the Podium keyboard where the Wheel is, or the phone's.
        val keyboard = remember { KeyboardHost() }
        val podiumKeyboard by graph.deviceSettings.podiumKeyboard.collectAsStateWithLifecycle()
        val hapticProfile by graph.deviceSettings.hapticProfile.collectAsStateWithLifecycle()
        val clicksOn by graph.deviceSettings.clicks.collectAsStateWithLifecycle()
        val feedback = remember(hapticProfile, clicksOn) { Feedback(profile = hapticProfile, clicker = if (clicksOn) graph.sounds else Clicker.Silent) }
        val view = LocalView.current
        // One haptic engine for the whole app (D-105): its capabilities found once, its effects kept.
        val hapticEngine = remember(view) { HapticEngine(view.context, view) }
        val haptics = remember(hapticEngine, feedback) { PodiumHaptics(hapticEngine, feedback) }
        // Add to playlist (D-106), from the library's song menus and Now Playing.
        val playlistPicker = remember(navigator, haptics) { PlaylistPicker(graph.playlists, haptics, graph.appScope) { navigator.push(Dest.NamePlaylist()) } }
        val scope = rememberCoroutineScope()

        val wheelTray = LocalNostalgicTraySession.current
        val guideVisible = guideStep != null
        BackHandler(enabled = !guideVisible) {
            if (!navigator.pop()) onReturn()
        }
        SystemBarIcons(darkIcons = palette.isLight)
        GlobalInput(router, navigator, overlay, haptics, controller, graph) { direction ->
            scope.launch {
                // Hold ⏮/⏭ to scan: 5 s steps, 5 per second (interaction-model.md §3).
                while (isActive) {
                    controller.seekTo((controller.positionMs() + direction * 5_000L).coerceAtLeast(0))
                    delay(200)
                }
            }
        }

        // The physical Podium (D-54, D-56): pinch it into its space; the settings page beside it.
        val space = rememberPodiumSpaceState()
        val guidePhase = rememberGuideIndicatorPhase(
            guideStep, active = (!space.isOut || guideStep == GuideStep.STICKERS) && practice?.displayOff != true &&
                guideStep?.let { it !in guide.passed } == true,
            haptics = hapticEngine, profile = hapticProfile,
        )
        var spacePage by remember { mutableStateOf(SpacePage.MAIN) }
        var openSticker by remember { mutableStateOf<String?>(null) }
        var makingFrom by remember { mutableStateOf<android.net.Uri?>(null) }
        var turningOff by remember { mutableStateOf(false) }
        val stickerSurface = remember { ShellSurface() }
        val ime = WindowInsets.ime
        val density = LocalDensity.current
        val keyboardVisible by remember(keyboard, ime, density) {
            derivedStateOf { keyboard.isOpen || ime.getBottom(density) > 0 }
        }
        var keyboardSettling by remember { mutableStateOf(false) }
        LaunchedEffect(keyboardVisible) {
            if (keyboardVisible) {
                keyboardSettling = true
            } else if (keyboardSettling) {
                delay(PodiumMotion.SpatialMillis.toLong())
                keyboardSettling = false
            }
        }
        val stickerEditor = remember(graph.stickers) { StickerEditorState(graph.stickers) }
        val practiceEditor = remember(guideStickers) { guideStickers?.let(::StickerEditorState) }
        var guidePhoto by rememberSaveable { mutableStateOf<android.net.Uri?>(null) }
        val practiceSpace = guideStep == GuideStep.PINCH || guideStep == GuideStep.STICKERS
        fun enterPracticeSpace() {
            spacePage = SpacePage.MAIN
            openSticker = null
            if (space.phase == SpacePhase.PHYSICAL) space.focusSettings() else space.enter()
        }
        val pickGuidePhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            val requestedStep = pendingPracticePhoto
            if (requestedStep != null) {
                guide.offer()
                if (guide.step?.name == requestedStep) {
                    guidePhoto = uri
                    enterPracticeSpace()
                }
                pendingPracticePhoto = null
            }
        }
        LaunchedEffect(guideStep, guidePracticing) {
            when (guideStep) {
                GuideStep.STICKERS -> if (guidePracticing) enterPracticeSpace() else {
                    spacePage = SpacePage.MAIN
                    openSticker = null
                }
                GuideStep.PINCH -> if (space.isOut) space.leave()
                else -> {
                    guidePhoto = null
                    if (space.isOut && guideStep != null) space.leave()
                }
            }
        }
        val reducedGuideMotion = PodiumTheme.motion.reduced || AppMotion.durationScale.scaleFactor == 0f
        LaunchedEffect(guide, practice, guide.phase, lifecycle, reducedGuideMotion) {
            if (practice == null || !practice.step.isCheckpoint || guide.phase != LessonPhase.Demonstration) return@LaunchedEffect
            lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) {
                demonstrateVintageLesson(
                    practice, demoGesture, graph.deviceSettings.shellPlaybackLayout.value, reducedGuideMotion,
                    space, guideStickers, practiceEditor,
                    showSticker = { id ->
                        openSticker = id
                        spacePage = if (id == null) SpacePage.MAIN else SpacePage.STICKER
                    },
                )
                guide.finishDemonstration(practice.step)
            }
        }
        DisposableEffect(practiceSpace) {
            onDispose { if (practiceSpace && guide.step == null && space.isOut) space.leave() }
        }
        LaunchedEffect(space.phase) {
            if (space.phase == SpacePhase.NORMAL) {
                spacePage = SpacePage.MAIN
                openSticker = null
            }
        }
        // The tour (D-57): offered once Podium has switched on for the first time.
        LaunchedEffect(power, lifecycle, guide) {
            if (power == Power.ON) lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) {
                if (pendingPracticePhoto == null) delay(GUIDE_DELAY_MS)
                guide.offer()
            }
        }
        val pickPicture = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) makingFrom = uri
        }
        fun stickOn(sticker: Sticker) {
            val placed = graph.stickers.place(sticker.id, x = 0.12f, y = 0.74f, scale = 0.15f)
            stickerEditor.select(placed.id)
            spacePage = SpacePage.MAIN
            space.startEditing()
        }

        CompositionLocalProvider(
            LocalInputRouter provides router,
            LocalOverlayHost provides overlay,
            LocalImmersiveHost provides immersive,
            LocalPlaylistPicker provides playlistPicker,
            LocalArtworkLoader provides graph.artworkLoader,
            LocalFeedback provides feedback,
            LocalHapticEngine provides hapticEngine,
            LocalKeyboardHost provides keyboard,
            LocalKeyboardStyle provides if (podiumKeyboard) KeyboardStyle.PODIUM else KeyboardStyle.PHONE,
            LocalPodiumSpace provides space,
            LocalShellCommands provides ShellCommands(
                help = { space.enter(); spacePage = SpacePage.HELP },
                turnOff = { controller.pause(); turningOff = true },
                tutorial = guide::begin,
            ),
            LocalVolumeActivity provides volumeVisibility::adjusted,
        ) {
         Box(Modifier.fillMaxSize()) {
         Box {
         val displayLight by graph.deviceSettings.displayLight.collectAsStateWithLifecycle()
         val image = displayImage.image?.takeIf { displayImage.uri == effective.screen.imageUri }
         val displayColors = remember(effective.display, effective.screen, displayLight, image) {
             if (effective.display == DisplayTheme.CARBON && displayLight) {
                 LightColors.copy(style = DisplayStyle.TONAL)
             } else {
                 DisplayColors.colors(effective.display, !displayLight, effective.screen, image)
             }
         }
         // The playing cover, read through the app's artwork loader (provided just above; read before
         // it, every cover came back empty and the artwork atmosphere never showed). Glass's
         // atmosphere and Carbon's palette and field (D-101) all come from it.
         val nowPlayingArtState = rememberArtworkState(snapshot.item?.artworkUri?.takeIf { power == Power.ON }, 96.dp)
         // Carbon's and Glass's colours from the cover (D-101, D-103); the matte instrument takes none.
         val lit = !colors.isIndustrial
         val cover = rememberCoverAnalysis(
             artwork = if (lit) nowPlayingArtState.bitmap else null,
             settled = !lit || nowPlayingArtState.settled,
         )
         val displayTone = rememberAlbumTone(
             if (displayColors.isTonal && !displayColors.isDark) {
                 TonePalette.Neutral.copy(
                     accent = displayColors.highlightText, onAccent = displayColors.onHighlight,
                     accentContainer = displayColors.canvasRaised, onAccentContainer = displayColors.labelPrimary,
                     surfaceLow = displayColors.canvas, surface = displayColors.canvasRaised,
                     surfaceHigh = displayColors.canvasRaised, surfaceHighest = displayColors.canvasRaised,
                 )
             } else cover?.palette,
         )
         CompositionLocalProvider(LocalShellDisplayColors provides displayColors) {
         DeviceHardware {
         Box(Modifier.fillMaxSize()) {
          PodiumSpace(
            state = space,
            edgeColor = if (palette.isGlass) GlassEdge else palette.bodyBottom,
            spaceTint = androidx.compose.ui.graphics.lerp(if (palette.isGlass) GlassEdge else palette.bodyBottom, Color.Black, 0.94f),
            faceModifier = stickerSurface.face(),
            pinchEnabled = !guideVisible || (practiceSpace && guidePracticing),
            onEnteredByPinch = { if (guideStep == GuideStep.PINCH && guidePracticing) guide.pass(GuideStep.PINCH) },
            stickers = {
                if (guideVisible) {
                    if (guideStickers != null && practiceEditor != null) StickerLayer(guideStickers, editor = practiceEditor, surface = stickerSurface)
                } else StickerLayer(graph.stickers, editor = stickerEditor, surface = stickerSurface, freezeGeometry = keyboardVisible || keyboardSettling)
            },
            stickerEditor = {
                if (guideVisible) {
                    if (guideStickers != null && practiceEditor != null) {
                        if (guidePracticing) StickerEditor(
                            guideStickers, practiceEditor, surface = stickerSurface,
                            onGestureApplied = { if (guideStep == GuideStep.STICKERS) guide.pass(GuideStep.STICKERS) },
                        )
                        if (GuideStep.STICKERS in guide.passed && guideStep == GuideStep.STICKERS) {
                            app.podium.guide.GuidePassedBadge(Modifier.align(Alignment.TopCenter).padding(12.dp))
                        }
                        if (guideStep == GuideStep.STICKERS && guide.phase == LessonPhase.Demonstration) {
                            val stickers by guideStickers.placements.collectAsStateWithLifecycle()
                            stickers.lastOrNull()?.let { sticker ->
                                Box(Modifier.fillMaxSize().guideStickerCue(sticker, stickerSurface, guidePhase, demoGesture))
                            }
                        }
                    }
                } else StickerEditor(graph.stickers, stickerEditor, surface = stickerSurface, freezeGeometry = keyboardVisible || keyboardSettling)
            },
            panel = {
                val store = if (guideVisible) guideStickers else graph.stickers
                val editor = if (guideVisible) practiceEditor else stickerEditor
                if (store != null && editor != null) {
                    fun place(sticker: Sticker) {
                        if (!guideVisible) stickOn(sticker)
                        else if (guidePracticing) {
                            editor.select(store.place(sticker.id, x = 0.12f, y = 0.74f, scale = 0.15f).id)
                            spacePage = SpacePage.MAIN
                            space.startEditing()
                        }
                    }
                    BackHandler {
                        when {
                            guideVisible && !guidePracticing -> guide.back()
                            space.phase == SpacePhase.STICKER_EDITING -> space.stopEditing()
                            spacePage != SpacePage.MAIN -> spacePage = SpacePage.MAIN
                            else -> space.leave()
                        }
                    }
                    SpacePanel(
                        state = space,
                        page = spacePage,
                        onPage = { spacePage = it },
                        stickers = {
                            StickerGallery(
                                store,
                                onAdd = {
                                    val request = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    if (practiceSpace && guideStep != null && guidePracticing) {
                                        pendingPracticePhoto = guideStep.name
                                        pickGuidePhoto.launch(request)
                                    } else if (!guideVisible) pickPicture.launch(request)
                                },
                                onOpen = {
                                    if (!guideVisible || guidePracticing) {
                                        openSticker = it.id
                                        spacePage = SpacePage.STICKER
                                    }
                                },
                                onArrange = { if (!guideVisible || guidePracticing) space.startEditing() },
                                firstStickerModifier = if (guideVisible) Modifier.guideContact(demoGesture, GuideContact.StickerTile) else Modifier,
                            )
                        },
                        sticker = {
                            StickerDetail(
                                store, openSticker, onStick = ::place,
                                onArrange = { if (!guideVisible || guidePracticing) space.startEditing() },
                                onDeleted = { spacePage = SpacePage.MAIN; openSticker = null },
                                applyModifier = if (guideVisible) Modifier.guideContact(demoGesture, GuideContact.ApplySticker) else Modifier,
                            )
                        },
                        help = { HelpContent(onReplayGuide = guide::begin) },
                        onTurnOff = {
                            if (guideVisible) space.leave() else {
                                controller.pause()
                                turningOff = true
                            }
                        },
                        tutorialFooter = guideStep?.takeIf { practiceSpace }?.let { step ->
                            { GuideSpaceNavigation(guide, step) }
                        },
                    )
                    val arranging by remember(space) { derivedStateOf { space.phase == SpacePhase.STICKER_EDITING || space.edit.value > 0.01f } }
                    if (arranging) StickerEditorBar(space, editor, store)
                    (if (guideVisible) guidePhoto else makingFrom)?.let { uri ->
                        StickerMaker(
                            source = uri,
                            cutter = graph.cutter,
                            store = store,
                            onSaved = { sticker ->
                                if (guideVisible) guidePhoto = null else makingFrom = null
                                place(sticker)
                            },
                            onCancel = { if (guideVisible) guidePhoto = null else makingFrom = null },
                        )
                    }
                }
            },
          ) {
            // One structure for every finish, so trying finishes on never rebuilds the screen.
            GlassHost(
                modifier = Modifier.fillMaxSize(),
                // The Glass body keeps its own neutral light: the album colours only the display (D-101).
                content = { Body(palette, remember(colors.isDark) { Atmosphere.neutral(colors) }, art = null) },
                functional = {
                    DeviceLayout(
                        modifier = Modifier.fillMaxSize(),
                        compact = navigator.current == Dest.NowPlaying || navigator.current.usesMenuFrame(),
                        hardwarePalette = palette,
                        surface = stickerSurface,
                        volumeVisible = true,
                        volumePosition = volumeControlSettings.position,
                        connectivityButton = {
                            PowerButton(true, palette, onToggle = {
                                if (practice != null) {
                                    if (guideStep == GuideStep.CONTROLS && guidePracticing) practice.showDevices()
                                } else {
                                    if (navigator.current == Dest.NowPlaying) {
                                        overlay.dismiss()
                                        immersive.close()
                                    }
                                    graph.audioOutput.refresh()
                                    if (navigator.current != Dest.AudioDevices) navigator.push(Dest.AudioDevices)
                                }
                            }, modifier = Modifier.guideControlHighlight(guideStep == GuideStep.CONTROLS, round = true, phase = guidePhase)
                                .guideContact(demoGesture, GuideContact.Devices),
                                description = if (guideStep == GuideStep.CONTROLS) {
                                    androidx.compose.ui.res.stringResource(com.mochyy.mochymusic.R.string.opus_guide_volume)
                                } else copyLanguage.text("Audio output"), symbol = PodiumSymbol.AudioOutput)
                        },
                        volumeControl = {
                            val demoVolume = practice?.volume?.state?.collectAsStateWithLifecycle()?.value
                            MediaVolumeControl((demoVolume ?: mediaVolume).fraction,
                                enabled = if (practice != null) guideStep == GuideStep.CONTROLS && guidePracticing else !mediaVolume.isFixed,
                                palette = palette,
                                modifier = stickerSurface.bounds(ShellSurface.Part.VOLUME)
                                    .guideControlHighlight(guideStep == GuideStep.CONTROLS, round = false, phase = guidePhase)
                                    .guideContact(demoGesture, GuideContact.Volume),
                                design = volumeControlSettings.design, active = volumeVisibility.visible || guideStep == GuideStep.CONTROLS,
                                digitalStyle = volumeControlSettings.digitalStyle, indicatorArgb = volumeControlSettings.indicatorArgb,
                                illumination = volumeControlSettings.illumination, idleOpacity = volumeControlSettings.idleOpacity,
                                accent = hardwareAccent, onInteraction = volumeVisibility::interaction, onChange = { fraction ->
                                volumeVisibility.adjusted()
                                if (practice != null) {
                                    practice.adjustVolume(fraction)
                                } else {
                                    val current = graph.volume.state.value
                                    graph.volume.step((fraction * current.max).roundToInt() - current.level)
                                }
                            })
                        },
                        screen = {
                          if (practice != null) {
                            GuideDisplay(
                                guide, practice, graph.library, graph.online, graph.deviceSettings, space.isOut, demoGesture,
                            )
                          } else CompositionLocalProvider(LocalAlbumTone provides displayTone) {
                            // Booting and on are one screen (D-102): the menu is there behind the boot, which
                            // dives through its mark into it, so the hand-over is one continuous move.
                            AnimatedContent(
                                targetState = power != Power.OFF,
                                transitionSpec = { powerTransition(on = targetState) },
                                label = "power",
                            ) { on ->
                                if (!on) {
                                    Box(Modifier.fillMaxSize().background(Color.Black).semantics { contentDescription = copyLanguage.text("Display off") })
                                } else {
                                    val booting = power == Power.BOOTING
                                    // A fresh one each time the display comes on.
                                    val boot = remember { BootReveal() }
                                    val idleRouter = remember { InputRouter() }
                                    Box(Modifier.fillMaxSize()) {
                                        // While it boots the menu takes no input (the boot does) and stays hidden
                                        // until the dive, then comes forward out of the distance, into focus.
                                        CompositionLocalProvider(LocalInputRouter provides if (booting) idleRouter else router) {
                                            if (!booting || boot.menuReady) {
                                                Box(
                                                    Modifier.fillMaxSize().graphicsLayer {
                                                        alpha = if (booting) boot.reveal else 1f
                                                    },
                                                ) {
                                                    ScreenOs(graph, snapshot, backStack, navigator, overlay, cover?.field, onSourceAction,
                                                        playbackMenuTier = if (blur && !opaqueShell) app.podium.core.designsystem.theme.deviceGlassTier()
                                                            else app.podium.core.designsystem.glass.GlassTier.Solid,
                                                    )
                                                }
                                            }
                                        }
                                        if (booting) BootScreen(
                                            boot, prepareChime = graph::prepareBootChime,
                                            onChime = graph::onBootChime, onFinished = graph::onBootFinished,
                                        )
                                    }
                                }
                            }
                          }
                        },
                        wheel = { diameter ->
                            WheelKeyboard(keyboard, diameter, palette, surface = stickerSurface) {
                                PodWheel(
                                    onInput = { input ->
                                        if (guidePracticing && guideStep == GuideStep.PINCH && space.phase == SpacePhase.PHYSICAL &&
                                            input == PodiumInput.Press(WheelButton.MENU)
                                        ) space.leave()
                                        else if (practice != null) {
                                            if (guidePracticing) practice.input(input)
                                        }
                                        else router.dispatch(input)
                                    },
                                    modifier = Modifier.guideWheelHighlight(guideStep, guidePhase, demoGesture),
                                    diameter = diameter,
                                    isPlaying = (practice?.player?.snapshot?.collectAsStateWithLifecycle()?.value ?: snapshot).intent == PlayIntent.PLAY,
                                    palette = palette,
                                    centerDoubleTapTarget = {
                                        if (practice != null) practice.router.centerDoubleTap.takeIf { guideStep == GuideStep.CONTEXT && guidePracticing }
                                        else if (navigator.current == Dest.NowPlaying && overlay.menu == null && immersive.content == null) router.centerDoubleTap
                                        else null
                                    },
                                    onContactChanged = wheelTray?.takeIf { practice == null }?.let { session -> session::wheelContact },
                                    onCenterContact = {
                                        if (practice != null) {
                                            if (guidePracticing) practice.router.contactCenter()
                                        } else if (navigator.current == Dest.NowPlaying && overlay.menu == null) router.contactCenter()
                                    },
                                )
                            }
                        },
                        keyboardOpen = keyboard.isOpen,
                        immersive = graph.deviceSettings.immersive.collectAsStateWithLifecycle().value,
                        powerButton = {
                            PowerButton(
                                on = power != Power.OFF && practice?.displayOff != true,
                                palette = palette,
                                onToggle = { if (guideVisible) guide.tryModern(onGuideModern) else onReturn() },
                                modifier = Modifier.guideControlHighlight(guideStep == GuideStep.INTERFACES, round = true, phase = guidePhase)
                                    .guideContact(demoGesture, GuideContact.Power),
                                description = if (guideStep == GuideStep.INTERFACES) {
                                    androidx.compose.ui.res.stringResource(
                                        com.mochyy.mochymusic.R.string.opus_guide_modes_help,
                                        androidx.compose.ui.res.stringResource(com.mochyy.mochymusic.R.string.opus_vintage_mode),
                                    )
                                } else uiText("Open Modern Mode"),
                            )
                        },
                        indicators = {
                            val battery by graph.battery.collectAsStateWithLifecycle()
                            StatusLeds(battery, DiskActivity.pulses, palette)
                        },
                    )
                    if (guideStep == GuideStep.PINCH && !space.isOut) {
                        Box(Modifier.fillMaxSize().guidePinchHighlight(stickerSurface, guidePhase, demoGesture))
                    }
                },
            )
          }
          if (turningOff) Farewell(onFinished = onTurnOff)
         }
         }
         }
         }
         }
        }
    }
}

/**
 * The display's power changes (D-26). Switching off dims the panel first, holds a beat, then goes
 * black — inside the screen only; the body and the Wheel stay as they are. Waking lights the black
 * panel straight into the boot, which hands over to the menu by itself (D-102).
 */
private fun AnimatedContentTransitionScope<Boolean>.powerTransition(on: Boolean): ContentTransform = if (!on) {
    fadeIn(
        keyframes {
            durationMillis = 520
            0f at 0
            0.55f at 150
            0.55f at 290
            1f at 520
        },
    ) togetherWith fadeOut(tween(durationMillis = 1, delayMillis = 520))
} else {
    fadeIn(tween(180)) togetherWith fadeOut(tween(1, delayMillis = 180))
}

/** The device body: the Glass finish shows the artwork's atmosphere for the Wheel to refract. */
@Composable
private fun BoxScope.Body(palette: ShellPalette, atmosphere: Atmosphere, art: ImageBitmap?) {
    if (palette.isGlass) {
        AtmosphereBackground(atmosphere, Modifier.fillMaxSize())
        BackgroundExtension(art, Modifier.fillMaxSize())
    } else {
        DeviceBody(palette, Modifier.fillMaxSize())
    }
}

internal data class VintagePlaybackPresentation(
    val field: PlaybackBackdropFrame?,
    val colors: app.podium.core.designsystem.theme.PodiumColors,
    val tone: app.podium.core.designsystem.tonal.AlbumTone,
    val backdrop: ShellPlaybackSurface?,
)

@Composable
internal fun rememberVintagePlaybackPresentation(
    snapshot: PlaybackSnapshot,
    showField: Boolean,
    nowPlaying: Boolean,
): VintagePlaybackPresentation {
    val colors = PodiumTheme.colors
    val artwork = snapshot.item?.artworkUri
    val field = if (showField) rememberPlaybackBackdrop(artwork) else null
    val palette = if (nowPlaying && snapshot.isActive) rememberModernPalette(artwork) else null
    val backdrop = palette?.let {
        ShellPlaybackSurface(it.accent) { field?.let { field -> NowPlayingBackdrop(field, Modifier.fillMaxSize()) } }
    }
    val tone = if (palette != null) {
        rememberResolvedAlbumTone(TonePalette.Neutral.copy(
            accent = palette.accent, onAccent = palette.top,
            accentContainer = palette.side, onAccentContainer = Color.White,
            surfaceLow = palette.top, surface = palette.side, surfaceHigh = palette.bottom,
            surfaceHighest = androidx.compose.ui.graphics.lerp(palette.bottom, palette.accent, .24f),
        ))
    } else LocalAlbumTone.current
    return VintagePlaybackPresentation(field, palette?.shellDisplayColors(colors) ?: colors, tone, backdrop)
}

@Composable
internal fun VintageMiniPlayer(snapshot: PlaybackSnapshot, controller: PlaybackController, onOpen: () -> Unit) {
    val item = snapshot.item ?: return
    MiniPlayer(
        title = item.title,
        subtitle = item.artistDisplay,
        artworkUri = item.artworkUri,
        isPlaying = snapshot.intent == PlayIntent.PLAY,
        progress = {
            val duration = item.durationMs ?: 0L
            if (duration <= 0) 0f else (controller.positionMs().toFloat() / duration).coerceIn(0f, 1f)
        },
        onOpen = onOpen,
        onPlayPause = controller::togglePlayPause,
        onNext = controller::next,
        modifier = Modifier.padding(Spacing.edge).fillMaxWidth(),
    )
}

/** Everything shown on the virtual screen while the device is on. */
@Composable
private fun ScreenOs(
    graph: AppGraph,
    snapshot: PlaybackSnapshot,
    backStack: SnapshotStateList<Dest>,
    navigator: Navigator,
    overlay: OverlayHost,
    /** Carbon's atmosphere field for the playing cover (D-101), or null. */
    albumField: ImageBitmap?,
    onSourceAction: (CapabilityAction) -> Unit,
    playbackMenuTier: app.podium.core.designsystem.glass.GlassTier,
) {
    val controller = graph.playbackController
    val motion = PodiumTheme.motion
    val colors = PodiumTheme.colors
    // Full screen (D-85): the title bar takes over the time and the battery from the hidden status bar.
    val immersive by graph.deviceSettings.immersive.collectAsStateWithLifecycle()
    val titleBarBattery by graph.deviceSettings.titleBarBattery.collectAsStateWithLifecycle()
    val battery by graph.battery.collectAsStateWithLifecycle()
    val top = backStack.last()
    val playbackContext = if (top == Dest.NowPlaying) {
        controller.queue.collectAsStateWithLifecycle().value.playbackContext(snapshot.item?.uid)
    } else null
    val dynamicLyrics = snapshot.isActive && LocalLyricsBackground.current == LyricsBackground.AUTOMATIC &&
        LocalLyricsTheme.current != LyricsTheme.CONTINUOUS_LINE
    val showPlaybackField = snapshot.isActive && (top == Dest.NowPlaying || (top == Dest.Lyrics && dynamicLyrics))
    val playback = rememberVintagePlaybackPresentation(snapshot, showPlaybackField, top == Dest.NowPlaying)
    val (playbackField, playbackColors, playbackTone, backdrop) = playback
    // Navigation retains entry content. Its palette must still follow the active track and theme.
    val currentPlaybackColors by androidx.compose.runtime.rememberUpdatedState(playbackColors)
    val currentPlaybackTone by androidx.compose.runtime.rememberUpdatedState(playbackTone)
    val currentBackdrop by androidx.compose.runtime.rememberUpdatedState(backdrop)
    val playbackChrome = remember { app.podium.core.designsystem.shell.PlaybackChrome() }
    val miniPlayerVisible = snapshot.isActive && top.showsMiniPlayer()
    // Lyrics take the whole display: no header, no fading edges.
    val fullScreen = top == Dest.Lyrics
    // Carbon (D-101): an open menu or notice puts the display behind it out of focus.
    val overlayOpen = overlay.menu != null
    val playbackMenu = overlayOpen && top == Dest.NowPlaying
    val defocused = animateFloatAsState(
        if (colors.isTonal && overlayOpen && !playbackMenu) 1f else 0f,
        if (overlayOpen) tween(220, easing = PodiumMotion.Standard) else tween(140, easing = PodiumMotion.Standard),
        label = "defocus",
    )
    // A moment that takes the whole display (D-104) puts everything behind it out of focus, on every
    // theme, as deep as it says.
    val stage = LocalImmersiveHost.current
    val behindOverlay = Modifier.defocus { maxOf(defocused.value, stage.depth * ImmersiveDefocus) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        // The mini player sits the edge margin above the display's bottom, with the same margin
        // above it to the content (D-103).
        val miniBlock = if (miniPlayerVisible) Spacing.miniPlayer + Spacing.edge * 2 else Spacing.edge
        val insets = ScreenInsets(top = ScreenHeaderHeight, bottom = if (top == Dest.NowPlaying) 5.dp else miniBlock)
        val density = LocalDensity.current
        val screenHeight = maxHeight
        // The same geometry the lists use, so a screen moving away lands exactly in its box.
        val listPadding = insets.listPadding()
        val paper = PaperGeometry(maxWidth, maxHeight, listPadding.calculateTopPadding(), listPadding.calculateBottomPadding())
        // Where each column's lit row sits, and which column was in front before this move (D-61).
        val lenses = remember { PaperLenses() }
        // The column in front now, and the one in front before it. The move may be set up before or
        // after this records the change, so the column leaving is whichever of the two isn't in front.
        val fronts = remember { arrayOfNulls<Dest>(2) }
        SideEffect {
            val now = backStack.last()
            if (fronts[1] != now) {
                fronts[0] = fronts[1]
                fronts[1] = now
            }
        }
        val leavingLens: () -> Float? = {
            val now = backStack.last()
            lenses.centreOf(if (fronts[1] == now) fronts[0] else fronts[1])
        }
        val comingLens: () -> Float? = { lenses.centreOf(backStack.last()) }

        GlassHost(
            modifier = Modifier.fillMaxSize(),
            captureForOverlay = playbackMenu && playbackMenuTier != app.podium.core.designsystem.glass.GlassTier.Solid,
            content = {
                // Glass tints the display with the artwork's atmosphere; Carbon lights it with the playing
                // album, strongest on Now Playing (D-101); Bone stays matte, and a background the
                // listener chose (D-41) shows as it is.
                if (playbackField != null) {
                    NowPlayingBackdrop(playbackField, Modifier.fillMaxSize(), lyrics = top == Dest.Lyrics)
                } else if (colors.isTonal && colors.isDark) {
                    val level = animateFloatAsState(top.atmosphereLevel(), tween(PaperTransitionMillis, easing = PodiumMotion.Spatial), label = "atmosphereLevel")
                    AlbumAtmosphere(
                        albumField,
                        level = { level.value },
                        Modifier.fillMaxSize(),
                        moving = { false },
                    )
                } else if (!colors.isIndustrial && LocalDisplaySurface.current == null) {
                    val neutral = remember(colors.isDark) { Atmosphere.neutral(colors) }
                    AtmosphereBackground(neutral, Modifier.fillMaxSize())
                }
                CompositionLocalProvider(LocalScreenInsets provides insets, LocalPaperLenses provides lenses,
                    app.podium.core.designsystem.shell.LocalPlaybackChrome provides playbackChrome) {
                    NavDisplay(
                        backStack = backStack,
                        modifier = Modifier.fillMaxSize().then(behindOverlay).scrollEdgeFade(
                            topFadePx = if (fullScreen) 0f else with(density) { insets.top.toPx() },
                            bottomStartPx = with(density) { (if (fullScreen) screenHeight else screenHeight - insets.bottom.coerceAtLeast(24.dp)).toPx() },
                        ),
                        onBack = { navigator.pop() },
                        // Forward: the column in front leaves for the left box, the new one comes from the right.
                        // Back: the column in front leaves for the right box, the one behind comes from the left.
                        transitionSpec = { paperForward(paper, density, motion.reduced, leaving = leavingLens()) },
                        popTransitionSpec = { paperBack(paper, density, motion.reduced, coming = comingLens()) },
                        predictivePopTransitionSpec = { paperBack(paper, density, motion.reduced, coming = comingLens()) },
                        entryProvider = { key ->
                            // Glass lets Now Playing rise from the mini player; Carbon and Bone keep the whole
                            // hierarchy on one horizontal sheet of paper (D-29).
                            val rise = key == Dest.NowPlaying && colors.style == DisplayStyle.GLASS
                            NavEntry(key, metadata = if (rise) riseFromMiniPlayer(motion) else emptyMap()) { screen ->
                                val scope = LocalNavAnimatedContentScope.current
                                CompositionLocalProvider(
                                    LocalPaperKey provides screen,
                                    LocalColumnTransition provides scope,
                                ) {
                                    Box(Modifier.fillMaxSize()) {
                                        if (screen == Dest.NowPlaying) {
                                            CompositionLocalProvider(
                                                LocalPodiumColors provides currentPlaybackColors,
                                                LocalAlbumTone provides currentPlaybackTone,
                                                LocalShellPlaybackSurface provides currentBackdrop,
                                            ) {
                                                ScreenContent(screen, graph, navigator, onSourceAction)
                                            }
                                        } else {
                                            ScreenContent(screen, graph, navigator, onSourceAction)
                                        }
                                    }
                                }
                            }
                        },
                    )
                }
            },
            functional = {
                if (!fullScreen) CompositionLocalProvider(
                    LocalPodiumColors provides playbackColors,
                    LocalAlbumTone provides playbackTone,
                ) { ScreenHeader(
                    title = titleOf(top, graph),
                    centeredTitle = top == Dest.NowPlaying,
                    subtitle = playbackContext,
                    titleOpacity = { if (top == Dest.NowPlaying) playbackChrome.titleOpacity() else 1f },
                    depth = backStack.size,
                    canGoBack = backStack.size > 1,
                    onBack = { navigator.pop() },
                    playing = null,
                    clock = immersive,
                    battery = if (immersive && titleBarBattery) battery else null,
                    modifier = Modifier.align(Alignment.TopCenter).then(behindOverlay),
                ) }
                AnimatedVisibility(
                    visible = miniPlayerVisible,
                    modifier = Modifier.align(Alignment.BottomCenter).then(behindOverlay),
                    enter = fadeIn(motion.fadeStandard()) + slideInVertically(motion.navigateOffset()) { it / 2 },
                    exit = fadeOut(motion.fadeFast()) + slideOutVertically(motion.navigateOffset()) { it / 2 },
                ) {
                    VintageMiniPlayer(snapshot, controller, navigator::showNowPlaying)
                }
                // Over the title bar and the mini player, under menus and notices (D-104). The system's
                // back goes to it, not to the screen behind.
                stage.content?.let { moment ->
                    moment()
                    BackHandler { stage.onBack() }
                }
                // Back folds the keyboard away before it goes anywhere (D-45). Registered when it
                // opens, so it comes after the navigation's own handler and wins.
                val keyboard = LocalKeyboardHost.current
                if (keyboard != null && keyboard.isOpen) BackHandler { keyboard.dismiss() }
                overlay.menu?.let { spec ->
                    GlassMenu(
                        spec, onDismiss = overlay::dismiss, panelPadding = PaddingValues(top = ScreenHeaderHeight),
                        playbackGlass = playbackMenuTier.takeIf { playbackMenu },
                    )
                    BackHandler { overlay.dismiss() }
                }
            },
        )
    }
}

/**
 * How strongly the playing album lights Carbon's display behind each screen (D-101): fully behind Now
 * Playing, where the music is the subject; enough to feel alive behind menus; quiet behind long lists
 * and faint behind Settings, where reading comes first. Lyrics draw their own paper.
 */
private fun Dest.atmosphereLevel(): Float = when (this) {
    Dest.NowPlaying -> 1f
    Dest.Lyrics -> 0f
    Dest.UpNext -> 0.6f
    Dest.Home, Dest.Music, Dest.CoverFlow -> 0.55f
    Dest.Albums, Dest.Artists, Dest.Songs, Dest.Favorites, Dest.LocalMusic, Dest.DeviceSongs, Dest.Playlists, is Dest.Playlist, is Dest.AddSongs,
    is Dest.Album, is Dest.Artist, is Dest.Online -> 0.4f
    else -> 0.22f
}

/** List-based pages share the physical Now Playing frame. Editors, lyrics and Cover Flow retain their own layout. */
private val FixedMenuFrameScreens = setOf(
    Dest.Home, Dest.Music, Dest.Albums, Dest.Artists, Dest.Songs, Dest.Favorites, Dest.LocalMusic, Dest.DeviceSongs, Dest.Playlists,
    Dest.UpNext, Dest.AudioDevices, Dest.Settings, Dest.Language, Dest.Appearance, Dest.DeviceBody, Dest.VirtualDisplay, Dest.ShellPlaybackDesign, Dest.LyricsAppearance, Dest.VolumeControl,
    Dest.Theme, Dest.Font, Dest.LyricsFont, Dest.LyricsTheme, Dest.Background, Dest.Finish,
    Dest.OnlineSources, Dest.OnlineChannel, Dest.CustomSources, Dest.Equalizer,
)
private fun Dest.usesMenuFrame(): Boolean = this in FixedMenuFrameScreens || this is Dest.SettingsCategory || this is Dest.Album || this is Dest.Artist || this is Dest.Playlist || this is Dest.AddSongs ||
    this is Dest.MusicFolders || this is Dest.CustomSource || (this is Dest.Online && place !is OnlinePlace.Search && place !is OnlinePlace.NamePlaylist)

private val MiniPlayerScreens = setOf(Dest.Home, Dest.Music, Dest.Albums, Dest.Artists, Dest.Songs, Dest.Favorites, Dest.LocalMusic, Dest.DeviceSongs, Dest.Playlists)

/** How far out of focus a full-display moment puts what's behind it: twice a menu's (D-104). */
private const val ImmersiveDefocus = 2f

private fun Dest.showsMiniPlayer() = this in MiniPlayerScreens || this is Dest.Album || this is Dest.Artist || this is Dest.Playlist || this is Dest.AddSongs ||
    (this is Dest.Online && place !is OnlinePlace.Search && place !is OnlinePlace.NamePlaylist)

@Composable
internal fun ScreenContent(
    screen: Dest,
    graph: AppGraph,
    navigator: Navigator,
    onSourceAction: (CapabilityAction) -> Unit,
    onOpenPodiumSpace: (() -> Unit)? = null,
) {
    val podiumSpace = app.podium.space.LocalPodiumSpace.current
    val overlay = LocalOverlayHost.current
    val haptics = rememberPodiumHaptics()
    val controller = graph.playbackController
    val settings = graph.deviceSettings
    val onlineRecent by graph.online.recentlyPlayed.collectAsStateWithLifecycle(initialValue = emptyList())
    val play: (List<Track>, Int, String) -> Unit = { tracks, index, label ->
        controller.playContext(tracks.map { it.id }, index, label)
        navigator.showNowPlaying()
    }
    val playNext: (Track) -> Unit = { controller.playNext(listOf(it.id)) }
    val addToQueue: (Track) -> Unit = { controller.addToQueue(listOf(it.id)) }
    when (screen) {
        Dest.ModernOffline, Dest.ModernImportProviders, Dest.ModernImportCsv, Dest.ModernAudioSettings -> Unit
        Dest.AudioDevices -> AudioDevicesRoute(graph.audioOutput)
        Dest.Home -> {
            val snapshot by controller.snapshot.collectAsStateWithLifecycle()
            HomeScreen(
                repository = graph.library,
                nowPlayingArtwork = snapshot.item?.artworkUri,
                onMusic = { navigator.push(Dest.Music) },
                onNowPlaying = navigator::showNowPlaying,
                onSettings = { navigator.push(Dest.Settings) },
                onOnline = { navigator.push(Dest.Online(OnlinePlace.Menu)) },
                onlineArtwork = onlineRecent.mapNotNull { it.artwork?.uri }.distinct().take(10),
                onFavorites = { navigator.push(Dest.Favorites) },
            )
        }
        Dest.Music -> MusicScreen(
            repository = graph.library,
            onCoverFlow = { navigator.push(Dest.CoverFlow) },
            onAlbums = { navigator.push(Dest.Albums) },
            onArtists = { navigator.push(Dest.Artists) },
            onPlaylists = { navigator.push(Dest.Playlists) },
            onSongs = { navigator.push(Dest.Songs) },
            onSourceAction = onSourceAction,
            onLocalMusic = { navigator.push(Dest.LocalMusic) },
        )
        Dest.LocalMusic -> app.podium.feature.library.LocalMusicMenu(
            onSongs = { navigator.push(Dest.DeviceSongs) },
            onScan = { if (navigator.current == Dest.LocalMusic) navigator.push(Dest.LocalScan) },
            onProgress = { if (navigator.current == Dest.LocalMusic) navigator.push(Dest.LocalImportProgress) },
        )
        Dest.LocalScan -> app.podium.feature.library.LocalScanScreen(
            androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel(),
            onDone = {
                if (navigator.current == Dest.LocalScan) navigator.pop()
            },
            onImport = {
                if (navigator.current == Dest.LocalScan) {
                    navigator.pop()
                    navigator.push(Dest.LocalImportProgress)
                }
            },
        )
        Dest.LocalImportProgress -> {
            val importer = androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel<com.mochyy.mochymusic.viewmodels.LibraryImportViewModel>()
            DisposableEffect(importer, navigator) {
                onDispose {
                    if (navigator.current != Dest.LocalImportPlaylist) importer.clearLocalImport()
                }
            }
            app.podium.feature.library.LocalImportProgressScreen(
                importer,
                onDone = { if (navigator.current == Dest.LocalImportProgress) navigator.pop() },
                onCreate = { if (navigator.current == Dest.LocalImportProgress) navigator.push(Dest.LocalImportPlaylist) },
            )
        }
        Dest.LocalImportPlaylist -> {
            val importer = androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel<com.mochyy.mochymusic.viewmodels.LibraryImportViewModel>()
            val batch by importer.localImports.collectAsStateWithLifecycle()
            NamePlaylistScreen(
                graph.playlists, null, "", onRenamed = {},
                songsToCreate = batch.finishedSongIds.map { TrackId.of(app.podium.opus.OpusLocal, it) },
                onCreated = { _, _, _ ->
                    if (navigator.current == Dest.LocalImportPlaylist) navigator.popTo(Dest.LocalMusic)
                    importer.clearLocalImport()
                },
            )
        }
        Dest.CoverFlow -> CoverFlowScreen(graph.library, onOpen = { navigator.push(Dest.Album(it)) })
        Dest.Albums -> AlbumsScreen(graph.library, onOpen = { navigator.push(Dest.Album(it)) })
        Dest.Artists -> ArtistsScreen(graph.library, onOpen = { navigator.push(Dest.Artist(it)) })
        is Dest.Album -> AlbumScreen(graph.library, screen.id,
            onPlay = collectionControls(graph, navigator, localAlbumId(screen.id)).selectTrack,
            onPlayNext = playNext, onAddToQueue = addToQueue)
        is Dest.Artist -> ArtistScreen(graph.library, screen.id, onOpenAlbum = { navigator.push(Dest.Album(it)) }, onPlay = play)
        Dest.Favorites, Dest.Online(OnlinePlace.Liked) -> {
            val collection = favoriteCollection(graph)
            val online = rememberValidatedInternet()
            refreshFavoriteCollection(graph, collection.account, online)
            val playable = remember(collection.tracks, online) { collection.playable(graph, online) }
            val overlay = app.podium.core.designsystem.component.LocalOverlayHost.current
            val actions = rememberOnlineActions(graph, navigator)
            FavoritesScreen(collection.tracks, playable, collection.loading, favoriteControls(graph, navigator, collection.account),
                playNext, addToQueue, onUnlike = { graph.favorites.toggle(it.id) }, showSourceOptions = { track, collectionActions ->
                    val remote = graph.environments.isOnline(track.id)
                    if (remote) app.podium.feature.online.showTrackMenu(overlay, track, graph.online, actions, graph.appScope, collectionActions) {
                        navigator.push(Dest.Online(it))
                    }
                    remote
                },
                unavailableLabel = { graph.favoriteUnavailableLabel(it, online) },
                playlists = graph.playlists, selectionOperations = graph.collectionSelection,
                onRemoveSelection = { tracks -> graph.collectionSelection.removeLikes(tracks.map { it.id.opusId }) },
                onCreateWithSelection = { tracks, selection ->
                    navigator.createPlaylistFromSelection(tracks, selection, collection.account)
                },
                restoredSelection = navigator.selectionToRestore(screen, collection.account),
                onSelectionRestored = navigator::clearSelectionToRestore,
                selectionAccount = collection.account,
            )
        }
        Dest.Playlists -> PlaylistsScreen(
            graph.playlists,
            onOpen = { navigator.push(Dest.Playlist(it.id, it.name)) },
            onNew = { navigator.push(Dest.NamePlaylist()) },
        )
        is Dest.Playlist -> PlaylistScreen(
            graph.playlists,
            screen.id,
            screen.name,
            onPlay = play,
            onShuffle = { tracks, label ->
                controller.playContext(tracks.map { it.id }, 0, label, shuffle = true)
                navigator.showNowPlaying()
            },
            onPlayNext = playNext,
            onAddToQueue = addToQueue,
            onAddSongs = { navigator.push(Dest.AddSongs(screen.id)) },
            onRename = { navigator.push(Dest.NamePlaylist(screen.id, it)) },
            onDeleted = { navigator.pop() },
            selectionOperations = graph.collectionSelection,
            onCreateWithSelection = { tracks, selection -> navigator.createPlaylistFromSelection(tracks, selection) },
            restoredSelection = navigator.selectionToRestore(screen),
            onSelectionRestored = navigator::clearSelectionToRestore,
            controls = collectionControls(graph, navigator, localPlaylistId(screen.id)),
        )
        is Dest.AddSongs -> AddSongsScreen(graph.library, graph.playlists, screen.playlistId)
        Dest.SelectionPlaylist -> {
            val picked = navigator.playlistSelectionTracks()
            if (picked.isEmpty()) {
                LaunchedEffect(navigator) { if (navigator.current == Dest.SelectionPlaylist) navigator.pop() }
            } else {
                NamePlaylistScreen(
                    graph.playlists, null, "", onRenamed = {},
                    onCreated = { _, _, _ -> navigator.completePlaylistSelection() },
                    songsToCreate = picked, createSelection = true,
                )
            }
        }
        is Dest.NamePlaylist -> NamePlaylistScreen(
            graph.playlists,
            screen.playlistId,
            screen.currentName,
            onRenamed = { navigator.pop() },
            onCreated = { id, name, withSongs ->
                navigator.pop()
                // A new, empty playlist opens, ready for its songs; one made for songs goes back to them.
                if (!withSongs && navigator.current == Dest.Playlists) navigator.push(Dest.Playlist(id, name))
            },
        )
        Dest.Songs -> SongsScreen(
            repository = graph.library,
            onPlay = { tracks, index -> play(tracks, index, "Songs") },
            onPlayNext = playNext,
            onAddToQueue = addToQueue,
        )
        Dest.DeviceSongs -> {
            val state by graph.library.songs.collectAsStateWithLifecycle()
            val tracks = remember(state) {
                (state as? app.podium.feature.library.LibraryState.Ready)?.tracks.orEmpty()
                    .filter { it.id.sourceId == app.podium.opus.OpusLocal }
            }
            val label = app.podium.feature.library.localMusicLabel()
            app.podium.feature.library.VintageSongList(
                tracks, "device-songs", state is app.podium.feature.library.LibraryState.Loading,
                "No songs yet", androidx.compose.ui.res.stringResource(com.mochyy.mochymusic.R.string.lib_picker_no_local_files),
                { songs, index -> play(songs, index, label) }, playNext, addToQueue,
            )
        }
        Dest.NowPlaying -> NowPlayingScreen(
            controller,
            graph.volume,
            graph.favorites,
            onUpNext = { navigator.push(Dest.UpNext) },
            environmentOf = { id -> if (graph.environments.isOnline(id)) "Online" else null },
            // A song of the library goes into one of its playlists (D-106); an online song into one of
            // ONLINE's own (D-109). The two environments never share a playlist (D-34).
            onAddToPlaylist = LocalPlaylistPicker.current?.let { picker -> { id -> if (!graph.environments.isOnline(id)) picker.show(overlay, listOf(id)) } },
            onAddOnlineToPlaylist = { track ->
                // Already there: the add takes nothing and the reject says so (D-110).
                showAddToPlaylist(overlay, listOf(track), graph.online, graph.appScope, haptics) { place -> navigator.push(Dest.Online(place)) }
            },
            onLyrics = { navigator.push(Dest.Lyrics) },
            trackOf = { id -> graph.songPages.of(id) },
            sleepTimer = graph.sleepTimer,
            pulse = graph.audioPulse,
            // Settings ▸ Now Playing's tray (D-108) and Settings ▸ Now Playing (D-109).
            nostalgic = graph.deviceSettings.nostalgicNowPlaying.collectAsStateWithLifecycle().value,
            isPlayerVisible = {
                navigator.current == Dest.NowPlaying && graph.power.value == Power.ON && podiumSpace?.isOut != true
            },
            displayLayout = settings.shellPlaybackLayout.collectAsStateWithLifecycle().value,
            equalizer = settings.effects.collectAsStateWithLifecycle().value.equalizer,
            // Each page in the song's own environment (D-34): the library's, or online's.
            onOpenAlbum = { track ->
                val album = track.album
                val id = album?.id
                if (id != null) when (graph.environments.of(id.sourceId)) {
                    MusicEnvironment.LOCAL -> navigator.push(Dest.Album(id))
                    MusicEnvironment.ONLINE -> navigator.push(Dest.Online(OnlinePlace.Collection(PlaylistId(id.value), album.title, isAlbum = true)))
                    null -> Unit
                }
            },
            onOpenArtist = { artist ->
                val id = artist.id
                if (id != null) when (graph.environments.of(id.sourceId)) {
                    MusicEnvironment.LOCAL -> navigator.push(Dest.Artist(id))
                    MusicEnvironment.ONLINE -> navigator.push(Dest.Online(OnlinePlace.Artist(id, artist.name)))
                    null -> Unit
                }
            },
        )
        Dest.Lyrics -> {
            val offsetMs by graph.lyricsOffsetMs.collectAsStateWithLifecycle()
            LyricsScreen(
                controller, graph.lyricsGateway, graph.audioPulse,
                artworkBackdrop = LocalLyricsBackground.current == LyricsBackground.AUTOMATIC &&
                    LocalLyricsTheme.current != LyricsTheme.CONTINUOUS_LINE,
                offsetMs = offsetMs,
            )
        }
        Dest.ImportPlaylist -> LaunchedEffect(Unit) { graph.openImport() }
        is Dest.Online -> {
            val account by graph.online.accountKey.collectAsStateWithLifecycle()
            val controls = when (val place = screen.place) {
                is OnlinePlace.MyPlaylist -> collectionControls(graph, navigator, onlineSavedPlaylistId(graph.collectionProvider, account, place.id))
                is OnlinePlace.Collection -> collectionControls(graph, navigator, onlineCollectionId(place.id, place.isAlbum, account),
                    origin = RemoteContext.Collection(place.id))
                else -> null
            }
            OnlineScreen(
                place = screen.place,
                repository = graph.online,
                actions = rememberOnlineActions(graph, navigator),
                navigate = { navigator.push(Dest.Online(it)) },
                back = { navigator.pop() },
                onImportPlaylist = { navigator.push(Dest.ImportPlaylist) },
                controls = controls,
            )
        }
        Dest.UpNext -> UpNextScreen(controller)
        Dest.Language -> app.podium.feature.settings.LanguageScreen(settings)
        Dest.Settings, is Dest.SettingsCategory -> {
            val context = androidx.compose.ui.platform.LocalContext.current
            SettingsScreen(
                group = (screen as? Dest.SettingsCategory)?.group,
                onGroup = { navigator.push(Dest.SettingsCategory(it)) },
                onLanguage = { navigator.push(Dest.Language) },
                onVolumeControl = { navigator.push(Dest.VolumeControl) },
                onHelp = LocalShellCommands.current.help,
                onTutorial = LocalShellCommands.current.tutorial,
                onOriginalProject = { openProject(context, ORIGINAL_PROJECT_URL) },
                onModifiedProject = { openProject(context, MODIFIED_PROJECT_URL) },
                onTurnOff = LocalShellCommands.current.turnOff,
                onAudioOutput = { graph.audioOutput.refresh(); navigator.push(Dest.AudioDevices) },
                onPodiumSpace = { if (onOpenPodiumSpace != null) onOpenPodiumSpace() else podiumSpace?.enter() },
                repository = settings,
                folders = graph.musicFolders,
                onlineService = graph.onlineService,
                onAppearance = { navigator.push(Dest.Appearance) },
                onMusicFolders = { navigator.push(Dest.MusicFolders("")) },
                onOnlineService = { navigator.push(Dest.OnlineSources) },
                onEqualizer = { navigator.push(Dest.Equalizer) },
                sleepTimer = graph.sleepTimer,
                onSleepTimer = { overlay.show(sleepTimerMenu(graph.sleepTimer)) },
                showCustomSources = true,
                allowRecommendationOptions = false,
                onCustomSources = graph::openModules,
            )
        }
        Dest.Equalizer -> {
            val current by controller.snapshot.collectAsStateWithLifecycle()
            if (app.podium.core.designsystem.component.LocalModernInterface.current) {
                app.podium.feature.settings.EqualizerScreen(settings, onBand = { navigator.push(Dest.EqualizerBand(it)) })
            } else {
                app.podium.feature.settings.ShellEqualizerScreen(
                    settings, current.supportsEqualizer, current.quality.actualMedia?.sampleRateHz,
                )
            }
        }
        is Dest.EqualizerBand -> app.podium.feature.settings.EqualizerBandScreen(settings, screen.band, onDone = { navigator.pop() })
        Dest.OnlineSources -> OnlineServiceScreen(graph.onlineService, onChannels = { navigator.push(Dest.OnlineChannel) })
        Dest.OnlineChannel -> app.podium.feature.settings.ServiceChannelScreen(graph.onlineService)
        Dest.CustomSources, Dest.AddCustomSource, is Dest.CustomSource, is Dest.CustomSourceOption ->
            LaunchedEffect(screen) { graph.openModules() }
        is Dest.MusicFolders -> MusicFoldersScreen(graph.musicFolders, screen.path, onOpen = { navigator.push(Dest.MusicFolders(it)) })
        Dest.LyricsAppearance -> app.podium.feature.settings.ShellLyricsSettings(settings, { navigator.push(Dest.LyricsFont) }, { navigator.push(Dest.LyricsTheme) })
        Dest.Appearance -> AppearanceScreen(
            settings,
            onDeviceBody = { navigator.push(Dest.DeviceBody) },
            onVirtualDisplay = { navigator.push(Dest.VirtualDisplay) },
            onVolumeControl = { navigator.push(Dest.VolumeControl) },
            onFinish = { navigator.push(Dest.Finish) },
            onLyrics = { navigator.push(Dest.LyricsAppearance) },
            onPlayback = { navigator.push(Dest.ShellPlaybackDesign) },
            onStickers = { if (onOpenPodiumSpace != null) onOpenPodiumSpace() else podiumSpace?.enter() },
        )
        Dest.VolumeControl -> app.podium.feature.settings.VolumeControlScreen(settings)
        Dest.ShellPlaybackDesign -> app.podium.feature.settings.ShellPlaybackSettings(settings)
        Dest.DeviceBody -> DeviceBodyScreen(
            settings,
            onFinish = { navigator.push(Dest.Finish) },
            onCustomColor = { navigator.push(Dest.CustomColor) },
            onLevel = { navigator.push(Dest.Level(it)) },
        )
        Dest.VirtualDisplay -> {
            val image by graph.displayImages.state.collectAsStateWithLifecycle()
            VirtualDisplayScreen(
                settings,
                imageStatus = image.status,
                onTheme = { navigator.push(Dest.Theme) },
                onFont = { navigator.push(Dest.Font) },
                onLyricsFont = { navigator.push(Dest.LyricsFont) },
                onLyricsTheme = { navigator.push(Dest.LyricsTheme) },
                onBackground = { navigator.push(Dest.Background) },
                onBackgroundColor = {},
                onLevel = { navigator.push(Dest.Level(it)) },
            )
        }
        Dest.Theme -> ThemeScreen(settings)
        Dest.Font -> FontScreen(settings)
        Dest.LyricsFont -> LyricsFontScreen(settings)
        Dest.LyricsTheme -> LyricsThemeScreen(settings)
        Dest.Background -> {
            val image by graph.displayImages.state.collectAsStateWithLifecycle()
            // The system photo picker: no storage permission; Podium keeps only the URI.
            val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
                if (uri != null) {
                    val current = settings.appearance.value
                    graph.displayImages.adopt(uri, previous = current.screen.imageUri)
                    settings.setAppearance(current.copy(screen = current.screen.copy(background = DisplayBackground.IMAGE, imageUri = uri.toString())))
                    settings.setPreview(null)
                }
            }
            BackgroundScreen(settings, image.status, onChooseImage = {
                pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            })
        }
        Dest.Finish -> FinishScreen(settings, onCustomColor = { navigator.push(Dest.CustomColor) })
        Dest.CustomColor -> CustomColorScreen(settings)
        Dest.DisplayColor -> LaunchedEffect(navigator) { navigator.pop() }
        is Dest.Level -> LevelScreen(settings, screen.level)
    }
}

/** The back stack's only writer. */
internal class Navigator(private val stack: SnapshotStateList<Dest>) {
    private data class PlaylistDraft(
        val source: Dest,
        val account: String?,
        val tracks: List<TrackId>,
        val selection: VintageSelectionResume,
    )

    private var playlistDraft: PlaylistDraft? = null
    private var canceledDraft by mutableStateOf<PlaylistDraft?>(null)

    fun createPlaylistFromSelection(tracks: List<TrackId>, selection: VintageSelectionResume, account: String? = null) {
        if (tracks.isEmpty()) return
        playlistDraft = PlaylistDraft(current, account, tracks, selection)
        push(Dest.SelectionPlaylist)
    }

    fun playlistSelectionTracks(): List<TrackId> = playlistDraft?.tracks.orEmpty()

    fun completePlaylistSelection() {
        playlistDraft = null
        if (current == Dest.SelectionPlaylist) pop()
    }

    fun selectionToRestore(screen: Dest, account: String? = null): VintageSelectionResume? =
        canceledDraft?.takeIf { it.source == screen && it.account == account }?.selection

    fun clearSelectionToRestore() { canceledDraft = null }

    fun push(screen: Dest) {
        if (stack.last() != screen) {
            stack.add(screen)
            DiskActivity.pulse() // opening a folder on the paper
        }
    }

    /** @return false at the root. */
    fun pop(): Boolean {
        if (stack.size <= 1) return false
        if (current == Dest.SelectionPlaylist) {
            canceledDraft = playlistDraft
            playlistDraft = null
        } else if (canceledDraft?.source == current) {
            canceledDraft = null
        }
        stack.removeAt(stack.lastIndex)
        DiskActivity.pulse()
        return true
    }

    fun popToRoot(): Boolean {
        if (stack.size <= 1) return false
        playlistDraft = null
        canceledDraft = null
        while (stack.size > 1) stack.removeAt(stack.lastIndex)
        return true
    }

    /** Back to [screen] if it's in the stack; otherwise one level. */
    fun popTo(screen: Dest) {
        if (screen !in stack) {
            pop()
            return
        }
        while (stack.last() != screen) {
            if (current == Dest.SelectionPlaylist) playlistDraft = null
            if (canceledDraft?.source == current) canceledDraft = null
            stack.removeAt(stack.lastIndex)
        }
    }

    /** The screen on top. */
    val current: Dest get() = stack.last()

    /** Now Playing is a single instance: return to it if it's already in the stack. */
    fun showNowPlaying() {
        val existing = stack.indexOf(Dest.NowPlaying)
        if (existing >= 0) {
            while (stack.lastIndex > existing) stack.removeAt(stack.lastIndex)
        } else {
            stack.add(Dest.NowPlaying)
        }
    }
}

/**
 * Menu = back, long Menu = Home, transport buttons = playback, hold ⏮/⏭ to scan (ADR-011), double
 * ⏯ = Now Playing (D-68). Switched off, any press wakes the device; while it boots, input is ignored.
 */
@Composable
private fun GlobalInput(
    router: InputRouter,
    navigator: Navigator,
    overlay: OverlayHost,
    haptics: PodiumHaptics,
    controller: PlaybackController,
    graph: AppGraph,
    startScan: (direction: Int) -> Job,
) {
    DisposableEffect(router, navigator) {
        var scan: Job? = null
        val playPause = DoublePress()
        router.global = handler@{ input ->
            when (graph.power.value) {
                Power.OFF -> {
                    if (input is PodiumInput.Press) graph.wake()
                    return@handler true
                }
                Power.BOOTING -> return@handler true
                Power.ON -> Unit
            }
            when (input) {
                is PodiumInput.Press -> when (input.button) {
                    WheelButton.MENU -> {
                        if (!navigator.pop()) haptics.boundary()
                        true
                    }
                    WheelButton.PLAY_PAUSE -> {
                        controller.togglePlayPause()
                        // Two quick presses: show what's playing, from anywhere. The first press
                        // already toggled at once (⏯ never waits); the second undoes it, so the
                        // music is as it was. On Now Playing itself both presses simply toggle.
                        val double = playPause.press(SystemClock.uptimeMillis())
                        if (double && navigator.current != Dest.NowPlaying && controller.snapshot.value.item != null) {
                            overlay.dismiss()
                            navigator.showNowPlaying()
                        }
                        true
                    }
                    WheelButton.NEXT -> { controller.next(); true }
                    WheelButton.PREVIOUS -> { controller.previous(); true }
                    WheelButton.CENTER -> false
                }
                is PodiumInput.LongPress -> when (input.button) {
                    // Hold ⏯ to switch off, as on the original.
                    WheelButton.PLAY_PAUSE -> {
                        graph.togglePower()
                        true
                    }
                    WheelButton.MENU -> {
                        if (!navigator.popToRoot()) haptics.boundary()
                        true
                    }
                    WheelButton.NEXT, WheelButton.PREVIOUS -> {
                        scan?.cancel()
                        scan = startScan(if (input.button == WheelButton.NEXT) 1 else -1)
                        true
                    }
                    else -> false
                }
                is PodiumInput.Release -> {
                    scan?.cancel()
                    scan = null
                    true
                }
                is PodiumInput.Rotate -> false
            }
        }
        onDispose {
            scan?.cancel()
            router.global = { false }
        }
    }
}

/** Status- and navigation-bar icons follow the body: dark icons on Silver and Glacier blue. */
@Composable
internal fun SystemBarIcons(darkIcons: Boolean) {
    val view = LocalView.current
    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = darkIcons
            isAppearanceLightNavigationBars = darkIcons
        }
    }
}

/** One move along the paper (SPATIAL, D-65). */
private const val PaperTransitionMillis = PodiumMotion.SpatialMillis

/**
 * Now Playing rises from where the mini player sits and sinks back into it, so library → mini
 * player → Now Playing reads as one gesture. Its siblings keep the horizontal strip.
 */
private fun riseFromMiniPlayer(motion: PodiumMotion): Map<String, Any> {
    val sink: AnimatedContentTransitionScope<Scene<*>>.() -> ContentTransform = {
        if (motion.reduced) {
            fadeIn(motion.fadeStandard()) togetherWith fadeOut(motion.fadeFast())
        } else {
            (fadeIn(tween(240)) + scaleIn(tween(320), initialScale = 0.97f)) togetherWith
                (slideOutVertically(motion.navigateOffset()) { it } + fadeOut(tween(220, delayMillis = 80)))
        }.apply { targetContentZIndex = -1f }
    }
    return NavDisplay.transitionSpec {
        if (motion.reduced) {
            fadeIn(motion.fadeStandard()) togetherWith fadeOut(motion.fadeFast())
        } else {
            (slideInVertically(motion.navigateOffset()) { it } + fadeIn(tween(200))) togetherWith
                (fadeOut(tween(260)) + scaleOut(tween(320), targetScale = 0.97f))
        }
    } + NavDisplay.popTransitionSpec(sink) + NavDisplay.predictivePopTransitionSpec { sink() }
}

/**
 * What ONLINE asks of the player and the system (D-34). Songs go into the catalog first, so the
 * service can play them by id; radios start as RADIO items from the source's own recommendations.
 */
@Composable
internal fun rememberOnlineActions(graph: AppGraph, navigator: Navigator): OnlineActions {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    return remember(graph, navigator, context) {
        val controller = graph.playbackController
        object : OnlineActions {
            private fun startRadio(seed: List<Track>, label: String) {
                if (seed.isEmpty()) return
                graph.catalog.remember(seed)
                controller.playContext(seed.map { it.id }, 0, label, radio = true)
                navigator.showNowPlaying()
            }

            override fun play(tracks: List<Track>, index: Int, label: String) {
                if (tracks.isEmpty()) return
                graph.catalog.remember(tracks)
                controller.playContext(tracks.map { it.id }, index.coerceIn(0, tracks.lastIndex), label)
                navigator.showNowPlaying()
            }

            override fun shuffle(tracks: List<Track>, label: String) {
                if (tracks.isEmpty()) return
                graph.catalog.remember(tracks)
                controller.playContext(tracks.map { it.id }, tracks.indices.random(), label, shuffle = true)
                navigator.showNowPlaying()
            }

            override fun playNext(track: Track) {
                graph.catalog.remember(listOf(track))
                controller.playNext(listOf(track.id))
            }

            override fun addToQueue(track: Track) {
                graph.catalog.remember(listOf(track))
                controller.addToQueue(listOf(track.id))
            }

            override fun playAlone(track: Track) {
                graph.catalog.remember(listOf(track))
                controller.playSearchTrack(track.id, track.title)
                navigator.showNowPlaying()
            }

            override fun startRadio(track: Track) {
                graph.catalog.remember(listOf(track))
                graph.startRadio(track)
                navigator.showNowPlaying()
            }

            override fun startArtistRadio(artist: ArtistSummary) {
                graph.startArtistRadio(artist)
                navigator.showNowPlaying()
            }

            override fun signIn() = graph.onlineService.signIn()

            override fun startGenreRadio(genre: String) {
                scope.launch {
                    val tracks = (graph.online.genre(genre, 0, RADIO_SIZE) as? Outcome.Success)?.value.orEmpty().shuffled()
                    startRadio(tracks, "$genre radio")
                }
            }

            override fun share(track: Track) {
                val link = track.source.providerUri ?: return
                val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, "${track.title} by ${track.artistDisplay}\n$link")
                context.startActivity(Intent.createChooser(send, "Share ${track.title}").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }

            override val nowPlaying: StateFlow<Track?> = controller.snapshot
                .map { snap -> snap.item?.trackId?.takeIf { graph.environments.isOnline(it) }?.let { graph.catalog.cached(it) } }
                .stateIn(scope, SharingStarted.Eagerly, null)
        }
    }
}

private const val RADIO_SIZE = 30

private const val OUTPUT_REFRESH_MS = 4_000L

/** The guide waits a moment after switching on, for the display to settle. */
private const val GUIDE_DELAY_MS = 900L

/** The update check waits this long after the display switches on: the screen settles first. */
private const val UPDATE_DELAY_MS = 2_500L

/** The slab's edge for the Glass finish (its body is the artwork's atmosphere, not a colour). */
private val GlassEdge = Color(0xFF1C1E22)

/** The status bar's output glyph: muted first, then where the music goes (none for other outputs). */
private fun app.podium.player.service.AudioOutputState.indicator(): app.podium.core.designsystem.shell.OutputIndicator? = when {
    muted -> app.podium.core.designsystem.shell.OutputIndicator.MUTED
    route == app.podium.player.service.AudioRoute.BLUETOOTH -> app.podium.core.designsystem.shell.OutputIndicator.BLUETOOTH
    route == app.podium.player.service.AudioRoute.WIRED -> app.podium.core.designsystem.shell.OutputIndicator.HEADPHONES
    route == app.podium.player.service.AudioRoute.SPEAKER -> app.podium.core.designsystem.shell.OutputIndicator.PHONE_SPEAKER
    else -> null
}
