package app.podium.guide

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.podium.AudioDevicesScreen
import app.podium.core.designsystem.component.LocalOverlayHost
import app.podium.core.designsystem.shell.ScreenHeader
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.podium.core.designsystem.component.OverlayHost
import app.podium.core.designsystem.shell.ShellPlaybackLayout
import app.podium.core.designsystem.theme.LocalPodiumColors
import app.podium.core.designsystem.theme.PodiumTheme
import app.podium.core.designsystem.type.PodiumText
import app.podium.core.interaction.InputRouter
import app.podium.core.interaction.LocalInputRouter
import app.podium.core.interaction.PodiumInput
import app.podium.core.interaction.WheelButton
import app.podium.core.model.QueueUid
import app.podium.core.model.TrackId
import app.podium.core.model.SourceId
import app.podium.core.designsystem.i18n.uiText
import app.podium.core.designsystem.symbol.PodiumSymbol
import app.podium.feature.library.EmptyState
import app.podium.feature.library.HomeScreen
import app.podium.feature.online.OnlineMenuScreen
import app.podium.feature.online.OnlineRepository
import app.podium.feature.settings.ShellSettingsRoot
import app.podium.feature.library.LibraryRepository
import app.podium.feature.library.MusicScreen
import app.podium.feature.nowplaying.NowPlayingScreen
import app.podium.player.api.FavoritesRepository
import app.podium.player.api.NowPlayingItem
import app.podium.player.api.PauseReason
import app.podium.player.api.PlayIntent
import app.podium.player.api.PlaybackController
import app.podium.player.api.PlaybackSnapshot
import app.podium.player.api.PlaybackStatus
import app.podium.player.api.QueueView
import app.podium.player.api.RepeatMode
import app.podium.player.api.VolumeController
import app.podium.player.api.VolumeState
import app.podium.player.service.AudioOutputState
import app.podium.player.service.AudioRoute
import app.podium.stickers.StickerStore
import com.mochyy.mochymusic.R
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.unit.Dp
import app.podium.NowPlayingBackdrop
import app.podium.VintageMiniPlayer
import app.podium.rememberVintagePlaybackPresentation
import app.podium.core.designsystem.component.GlassMenu
import app.podium.core.designsystem.component.ImmersiveHost
import app.podium.core.designsystem.component.LocalImmersiveHost
import app.podium.core.designsystem.shell.LocalPlaybackChrome
import app.podium.core.designsystem.shell.PlaybackChrome
import app.podium.core.designsystem.tonal.LocalAlbumTone
import app.podium.feature.nowplaying.LocalNostalgicTraySession
import app.podium.feature.nowplaying.LocalShellPlaybackSurface
import app.podium.feature.nowplaying.NostalgicTraySession
import app.podium.feature.settings.DeviceSettingsRepository
import com.mochyy.mochymusic.ui.component.AppNavigationBar
import com.mochyy.mochymusic.ui.screens.Screens
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

internal val GuideAccent = Color(0xFFFF434D)

internal enum class GuidePage(val title: Int) {
    FAVORITES(R.string.liked_songs),
    DISCOVER(R.string.opus_vintage_discover),
    LIBRARY(R.string.opus_vintage_library),
    SETTINGS(R.string.settings),
    CUSTOMIZATION(R.string.opus_vintage_customization),
    PLAYBACK_DESIGN(R.string.pc_hero_now_playing),
}

internal class GuidePractice(
    val step: GuideStep,
    tracks: List<NowPlayingItem>,
    private val practicing: Boolean,
    private val onPassed: (GuideStep) -> Unit,
) {
    val router = InputRouter()
    val player = GuidePlayer(tracks)
    val volume = GuideVolume()
    val overlay = OverlayHost()
    private fun initialPage() = when {
        step == GuideStep.MENU -> GuidePage.LIBRARY
        step == GuideStep.DESIGN && practicing -> GuidePage.PLAYBACK_DESIGN
        step == GuideStep.DESIGN -> GuidePage.SETTINGS
        else -> null
    }
    var page by mutableStateOf(initialPage())
    var demoRevision by mutableStateOf(0)
        private set
    var playerOpen by mutableStateOf(false)
    var devices by mutableStateOf(false)
    var displayOff by mutableStateOf(false)
    var designLayout by mutableStateOf<ShellPlaybackLayout?>(null)
    var designSpectrum by mutableStateOf<Boolean?>(null)
    var showDesignResult by mutableStateOf(false)
    var modernPreview by mutableStateOf(false)
    var scan by mutableStateOf(0)
    private var played = false
    private var skippedTrack = false
    private var sought = false
    private var shortcutsRevealed = false
    private var shortcutsTurned = false
    private var raisedVolume = false
    private var sawDevices = false

    fun resetDemo() {
        page = initialPage()
        playerOpen = false
        devices = false
        displayOff = false
        designLayout = null
        designSpectrum = null
        showDesignResult = false
        modernPreview = false
        scan = 0
        overlay.dismiss()
        player.resetDemo()
        volume.set(.4f)
        demoRevision++
    }

    fun input(input: PodiumInput) {
        val oldPage = page
        val wasOff = displayOff
        val oldItem = player.snapshot.value.item?.uid
        val oldIntent = player.snapshot.value.intent
        val consumed = handleInput(input)
        when (step) {
            GuideStep.TURN -> if (consumed && input is PodiumInput.Rotate && input.detents != 0) onPassed(step)
            GuideStep.CENTER -> if (input == PodiumInput.Press(WheelButton.CENTER) && (page != oldPage || playerOpen)) onPassed(step)
            GuideStep.MENU -> if (oldPage != null && page == null &&
                (input == PodiumInput.Press(WheelButton.MENU) || input == PodiumInput.LongPress(WheelButton.MENU))) onPassed(step)
            GuideStep.PLAY -> {
                played = played || player.snapshot.value.intent != oldIntent
                skippedTrack = skippedTrack || player.snapshot.value.item?.uid != oldItem
                playbackPass()
            }
            GuideStep.CONTEXT -> if (shortcutsRevealed && consumed && input is PodiumInput.Rotate && input.detents != 0) shortcutsTurned = true
            GuideStep.DISPLAY_OFF -> if (wasOff && !displayOff && input is PodiumInput.Press) onPassed(step)
            else -> Unit
        }
    }

    private fun playbackPass() {
        if (played && skippedTrack && sought) onPassed(step)
    }

    fun seekPractice(direction: Int) {
        val position = player.positionMs()
        player.seekTo(position + direction * 5_000)
        if (kotlin.math.abs(player.positionMs() - position) >= 1_000L) {
            sought = true
            playbackPass()
        }
    }

    fun revealedShortcuts() {
        shortcutsRevealed = true
        shortcutsTurned = false
    }

    fun choseShortcut() {
        if (step == GuideStep.CONTEXT && shortcutsRevealed && shortcutsTurned) onPassed(step)
    }

    fun showDevices() {
        devices = !devices
        sawDevices = sawDevices || devices
        if (sawDevices && raisedVolume) onPassed(step)
    }

    fun adjustVolume(fraction: Float) {
        val before = volume.state.value.level
        volume.set(fraction)
        raisedVolume = raisedVolume || before != volume.state.value.level
        if (sawDevices && raisedVolume) onPassed(step)
    }

    private fun handleInput(input: PodiumInput): Boolean {
        if (displayOff) {
            if (input is PodiumInput.Press) displayOff = false
            return true
        }
        if (input is PodiumInput.Release) {
            scan = 0
            return false
        }
        if (input is PodiumInput.LongPress) {
            when (input.button) {
                WheelButton.MENU -> { page = null; devices = false; playerOpen = false }
                WheelButton.PLAY_PAUSE -> if (step == GuideStep.DISPLAY_OFF) displayOff = true
                WheelButton.NEXT -> if (step == GuideStep.PLAY) { scan = 1 }
                WheelButton.PREVIOUS -> if (step == GuideStep.PLAY) { scan = -1 }
                WheelButton.CENTER -> Unit
            }
            return true
        }
        if (router.dispatch(input)) return true
        if (input is PodiumInput.Press) when (input.button) {
            WheelButton.MENU -> { page = null; devices = false; playerOpen = false; showDesignResult = false }
            WheelButton.PLAY_PAUSE -> if (step == GuideStep.PLAY) player.togglePlayPause()
            WheelButton.NEXT -> if (step == GuideStep.PLAY) player.next()
            WheelButton.PREVIOUS -> if (step == GuideStep.PLAY) player.previous()
            WheelButton.CENTER -> Unit
        }
        return false
    }
}

@Composable
internal fun rememberGuidePractice(guide: GuideState, step: GuideStep?): GuidePractice? {
    val practicing = guide.phase == LessonPhase.Practice
    val context = LocalContext.current
    val names = listOf(stringResource(R.string.opus_guide_demo_track), stringResource(R.string.opus_guide_demo_track_two))
    val artist = stringResource(R.string.app_name)
    val covers = listOf(R.drawable.tutorial_cover_rick, R.drawable.tutorial_cover_verity)
    return remember(guide, step, practicing, names, artist, context.packageName) {
        step?.let {
            GuidePractice(it, names.mapIndexed { index, name ->
                NowPlayingItem(
                    uid = QueueUid("guide-$index"),
                    trackId = TrackId.of(SourceId("opus-guide"), "$index"),
                    title = name, artistDisplay = artist, albumTitle = null,
                    artworkUri = "android.resource://${context.packageName}/${covers[index]}",
                    durationMs = 180_000, indexInQueue = index, queueSize = names.size,
                    servedByDisplayName = null, resolutionPath = null,
                )
            }, practicing = practicing, onPassed = { completed -> if (practicing) guide.pass(completed) })
        }
    }
}

@Composable
internal fun rememberGuideStickers(enabled: Boolean, practicing: Boolean): StickerStore? {
    if (!enabled) return null
    val context = LocalContext.current.applicationContext
    val directory = remember(context, practicing) { java.io.File(context.cacheDir, "vintage-guide-${java.util.UUID.randomUUID()}") }
    val store = remember(directory) { StickerStore(directory, assets = context.assets, transient = true) }
    DisposableEffect(directory) { onDispose { directory.deleteRecursively() } }
    return store
}

@Composable
internal fun GuideDisplay(
    guide: GuideState,
    practice: GuidePractice,
    library: LibraryRepository,
    online: OnlineRepository,
    settings: DeviceSettingsRepository,
    inSpace: Boolean,
    gesture: GuideGesture,
) {
    val step = practice.step
    LaunchedEffect(practice, practice.scan) {
        val direction = practice.scan
        if (direction == 0) return@LaunchedEffect
        while (true) {
            practice.seekPractice(direction)
            kotlinx.coroutines.delay(200)
        }
    }
    val title = stringResource(R.string.opus_guide_title)
    BackHandler(enabled = !inSpace) {
        when {
            guide.phase != LessonPhase.Practice -> guide.back()
            practice.displayOff -> practice.displayOff = false
            practice.overlay.menu != null -> practice.overlay.dismiss()
            practice.page != null -> practice.page = null
            practice.devices -> practice.devices = false
            practice.playerOpen -> practice.playerOpen = false
            else -> guide.back()
        }
    }
    val immersive = remember(practice) { ImmersiveHost() }
    val tray = remember(practice, practice.demoRevision) { NostalgicTraySession(initiallyShown = step == GuideStep.CONTEXT) }
    val chrome = remember(practice) { PlaybackChrome() }
    CompositionLocalProvider(
        LocalInputRouter provides practice.router,
        LocalOverlayHost provides practice.overlay,
        LocalImmersiveHost provides immersive,
        LocalNostalgicTraySession provides tray,
        LocalPlaybackChrome provides chrome,
    ) {
        val player = practice.playerOpen || step == GuideStep.PLAY || step == GuideStep.CONTEXT ||
            (step == GuideStep.DESIGN && practice.showDesignResult)
        val designPractice = step == GuideStep.DESIGN && guide.phase == LessonPhase.Practice && practice.page == GuidePage.PLAYBACK_DESIGN
        val menu = !player && !designPractice && !practice.devices && !practice.modernPreview &&
            step != GuideStep.STICKERS && step.isCheckpoint
        val practiceSettings = remember(practice, practice.demoRevision, settings) { object : DeviceSettingsRepository by settings {
            override val shellPlaybackLayout = MutableStateFlow(settings.shellPlaybackLayout.value)
            override val nostalgicNowPlaying = MutableStateFlow(settings.nostalgicNowPlaying.value)
            override val shellReduceTransparency = MutableStateFlow(settings.shellReduceTransparency.value)

            override fun setShellReduceTransparency(value: Boolean) { shellReduceTransparency.value = value }
            override fun resetFinish() = Unit

            override fun setShellPlaybackLayout(value: ShellPlaybackLayout) {
                if (shellPlaybackLayout.value == value) return
                shellPlaybackLayout.value = value
                practice.designLayout = value
                practice.showDesignResult = true
                guide.pass(step)
            }

            override fun setNostalgicNowPlaying(enabled: Boolean) {
                nostalgicNowPlaying.value = enabled
                practice.designSpectrum = enabled
                practice.showDesignResult = true
                guide.pass(step)
            }
        } }
        val page = practice.page
        val preview by practice.player.snapshot.collectAsStateWithLifecycle()
        val presentation = rememberVintagePlaybackPresentation(preview, player, player)
        BoxWithConstraints(Modifier.fillMaxSize().semantics { paneTitle = title }) {
            if (!step.isCheckpoint) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        GuideInstruction(step)
                        GuideNavigation(guide, step)
                    }
                }
                return@BoxWithConstraints
            }
            val instructionHeight = maxHeight * .33f
            val sideInset = (maxWidth * .035f).coerceIn(8.dp, 14.dp)
            Column(
                Modifier.fillMaxSize().padding(start = sideInset, end = sideInset, top = 9.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (!inSpace) {
                    GuideProgress(step, guide::skip)
                    GuideInstruction(step, instructionHeight, guide)
                }
                Box(
                    Modifier.weight(1f).fillMaxWidth().pointerInput(guide.phase) {
                        if (guide.phase != LessonPhase.Practice) {
                            awaitPointerEventScope {
                                while (true) {
                                    awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                                }
                            }
                        }
                    }
                ) {
                    if (practice.displayOff) {
                        val label = stringResource(R.string.opus_guide_display_off)
                        Box(Modifier.fillMaxSize().background(Color.Black).semantics { contentDescription = label })
                    } else key(practice, practice.demoRevision) {
                        Column(Modifier.fillMaxSize()) {
                            if (player || menu || practice.devices) {
                                CompositionLocalProvider(LocalPodiumColors provides presentation.colors, LocalAlbumTone provides presentation.tone) {
                                    ScreenHeader(
                                        title = when {
                                            player -> stringResource(R.string.pc_hero_now_playing)
                                            practice.devices -> stringResource(R.string.opus_guide_volume)
                                            page == GuidePage.FAVORITES -> uiText("Favorites")
                                            else -> stringResource(page?.title ?: R.string.home)
                                        },
                                        canGoBack = step != GuideStep.MENU && (page != null || practice.playerOpen || practice.devices),
                                        onBack = { practice.input(PodiumInput.Press(WheelButton.MENU)) },
                                        playing = null,
                                        centeredTitle = player,
                                        titleOpacity = { if (player) chrome.titleOpacity() else 1f },
                                    )
                                }
                            }
                            Box(Modifier.weight(1f).fillMaxWidth()) {
                                when {
                                    player -> {
                                        val normalLayout by settings.shellPlaybackLayout.collectAsStateWithLifecycle()
                                        val spectrum by settings.nostalgicNowPlaying.collectAsStateWithLifecycle()
                                        val effects by settings.effects.collectAsStateWithLifecycle()
                                        presentation.field?.let { NowPlayingBackdrop(it, Modifier.fillMaxSize()) }
                                        CompositionLocalProvider(
                                            LocalPodiumColors provides presentation.colors,
                                            LocalAlbumTone provides presentation.tone,
                                            LocalShellPlaybackSurface provides presentation.backdrop,
                                        ) {
                                            NowPlayingScreen(
                                                controller = practice.player,
                                                volume = practice.volume,
                                                favorites = practice.player,
                                                onUpNext = {},
                                                nostalgic = step == GuideStep.CONTEXT || (practice.designSpectrum ?: spectrum),
                                                displayLayout = practice.designLayout ?: normalLayout,
                                                equalizer = effects.equalizer,
                                                onActionsRevealed = practice::revealedShortcuts,
                                                onActionPerformed = practice::choseShortcut,
                                            )
                                        }
                                    }
                                    practice.devices -> AudioDevicesScreen(
                                        output = AudioOutputState(AudioRoute.SPEAKER, false, stringResource(R.string.opus_guide_demo_output)),
                                        devices = emptyList(), pending = null, error = null, onSelect = {}, onMore = {},
                                    )
                                    page == GuidePage.PLAYBACK_DESIGN -> app.podium.feature.settings.ShellPlaybackSettings(practiceSettings)
                                    step == GuideStep.INTERFACES && practice.modernPreview -> Column(
                                        Modifier.fillMaxSize().padding(vertical = 4.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center,
                                    ) {
                                        PodiumText(stringResource(R.string.home), PodiumTheme.type.row, PodiumTheme.colors.labelPrimary)
                                        AppNavigationBar(
                                            navigationItems = listOf(Screens.Home, Screens.Search, Screens.Library, Screens.Vintage),
                                            currentRoute = Screens.Home.route,
                                            selectedTabRoute = Screens.Home.route,
                                            onItemClick = { _, _ -> },
                                            modifier = Modifier.guideContact(gesture, GuideContact.VintageTab),
                                            obscured = { true },
                                        )
                                    }
                                    step == GuideStep.STICKERS -> Unit
                                    page == GuidePage.LIBRARY -> MusicScreen(library, {}, {}, {}, {}, {}, {})
                                    page == GuidePage.FAVORITES -> EmptyState(
                                        PodiumSymbol.Favorite, "No favorites yet", "On Now Playing, choose the heart or More to add a song.",
                                    )
                                    page == GuidePage.DISCOVER -> OnlineMenuScreen(online, onSignIn = {}, navigate = {})
                                    page == GuidePage.SETTINGS -> ShellSettingsRoot(
                                        onGroup = {},
                                        onAppearance = { if (step == GuideStep.DESIGN) practice.page = GuidePage.CUSTOMIZATION },
                                    )
                                    page == GuidePage.CUSTOMIZATION -> app.podium.feature.settings.AppearanceScreen(
                                        repository = practiceSettings,
                                        onDeviceBody = {},
                                        onVirtualDisplay = {},
                                        onPlayback = { practice.page = GuidePage.PLAYBACK_DESIGN },
                                        onStickers = {},
                                        focusPlayback = true,
                                    )
                                    step.isCheckpoint -> HomeScreen(
                                        repository = library, nowPlayingArtwork = preview.item?.artworkUri,
                                        onMusic = { practice.page = GuidePage.LIBRARY },
                                        onNowPlaying = { if (step != GuideStep.INTERFACES) practice.playerOpen = true },
                                        onSettings = { practice.page = GuidePage.SETTINGS },
                                        onOnline = { practice.page = GuidePage.DISCOVER },
                                        onFavorites = { practice.page = GuidePage.FAVORITES },
                                    )
                                }
                            }
                            if (menu) VintageMiniPlayer(preview, practice.player) { practice.playerOpen = true }
                        }
                        immersive.content?.invoke()
                        practice.overlay.menu?.let { GlassMenu(it, onDismiss = practice.overlay::dismiss, panelPadding = PaddingValues()) }
                    }
                }
                if (!inSpace) {
                    GuideNavigation(guide, step)
                }
            }
        }
    }
}

@Composable
internal fun GuidePassedBadge(modifier: Modifier = Modifier) {
    val colors = PodiumTheme.colors
    PodiumText(
        "✓  ${stringResource(R.string.done)}",
        PodiumTheme.type.caption.copy(fontWeight = FontWeight.Bold),
        colors.labelPrimary,
        modifier.background(colors.canvasRaised, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 6.dp),
    )
}

@Composable
internal fun GuideSpaceNavigation(guide: GuideState, step: GuideStep) {
    GuideProgress(step, guide::skip)
    GuideInstruction(step, 92.dp, guide)
    GuideNavigation(guide, step)
}

@Composable
private fun GuideNavigation(guide: GuideState, step: GuideStep) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        if (step.isCheckpoint) {
            if (step.station > 1) GuideKey(stringResource(R.string.previous), guide::back, Modifier.weight(1f))
            else Box(Modifier.weight(1f))
            if (guide.phase == LessonPhase.Ready) {
                GuideKey(stringResource(R.string.opus_guide_preview), { guide.practice(step) }, Modifier.weight(1f))
            }
            GuideKey(
                stringResource(if (step == GuideStep.INTERFACES) R.string.opus_guide_finish else R.string.next),
                guide::next, Modifier.weight(1f),
            )
        } else {
            GuideKey(stringResource(R.string.onb_skip), guide::skip, Modifier.weight(1f))
            GuideKey(stringResource(R.string.onb_continue_button), guide::begin, Modifier.weight(1f))
        }
    }
}

@Composable
private fun GuideProgress(step: GuideStep, onSkip: () -> Unit) {
    val count = stringResource(R.string.opus_guide_count, step.station, GuideStep.CHECKPOINTS)
    val colors = PodiumTheme.colors
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically) {
        PodiumText(count, PodiumTheme.type.caption, PodiumTheme.colors.labelPrimary, fontSize = 12.sp)
        Canvas(Modifier.weight(1f).height(4.dp)) {
            val gap = 2.dp.toPx()
            val width = ((size.width - gap * (GuideStep.CHECKPOINTS - 1)) / GuideStep.CHECKPOINTS).coerceAtLeast(0f)
            repeat(GuideStep.CHECKPOINTS) { index ->
                drawRoundRect(
                    if (index < step.station) colors.highlightText else colors.labelTertiary.copy(alpha = 0.35f),
                    Offset(index * (width + gap), 0f), Size(width, size.height), CornerRadius(2.dp.toPx()),
                )
            }
        }
        GuideKey(stringResource(R.string.onb_skip), onSkip, Modifier.fillMaxWidth(.38f))
    }
}

@Composable
private fun GuideKey(label: String, action: () -> Unit, modifier: Modifier = Modifier) {
    val colors = PodiumTheme.colors
    val dark = colors.canvasRaised.luminance() < .345f
    val ink = if (dark) Color.White else Color.Black
    val surface = if (dark) Color(0xFF35343C) else Color(0xFFE4E5EB)
    androidx.compose.material3.OutlinedButton(
        onClick = action,
        modifier = modifier.defaultMinSize(minHeight = 44.dp),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, lerp(colors.canvasRaised, ink, .59f)),
        contentPadding = PaddingValues(horizontal = 5.dp, vertical = 4.dp),
        colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(
            containerColor = lerp(colors.canvasRaised, surface, .75f),
            contentColor = ink,
        ),
    ) {
        PodiumText(label, PodiumTheme.type.caption.copy(fontWeight = FontWeight.SemiBold),
            ink, fontSize = 12.sp, maxLines = Int.MAX_VALUE, textAlign = TextAlign.Center)
    }
}

@Composable
private fun GuideInstruction(step: GuideStep, maxHeight: Dp? = null, guide: GuideState? = null) {
    val (title, line) = when (step) {
        GuideStep.OFFER, GuideStep.WELCOME -> R.string.opus_guide_title to R.string.opus_guide_intro
        GuideStep.TURN -> R.string.opus_guide_wheel to R.string.opus_guide_wheel_help
        GuideStep.CENTER -> R.string.opus_guide_center to R.string.opus_guide_center_help
        GuideStep.MENU -> R.string.opus_guide_menu to R.string.opus_guide_menu_help
        GuideStep.PLAY -> R.string.opus_guide_play to R.string.opus_guide_play_help
        GuideStep.CONTEXT -> R.string.opus_guide_shortcuts to R.string.opus_guide_shortcuts_help
        GuideStep.CONTROLS -> R.string.opus_guide_volume to R.string.opus_guide_volume_help
        GuideStep.DISPLAY_OFF -> R.string.opus_guide_display to R.string.opus_guide_display_help
        GuideStep.DESIGN -> R.string.opus_guide_design to R.string.opus_guide_design_help
        GuideStep.PINCH -> R.string.opus_guide_space to R.string.opus_guide_space_help
        GuideStep.STICKERS -> R.string.opus_guide_stickers to R.string.opus_guide_stickers_help
        GuideStep.INTERFACES -> R.string.opus_guide_modes to R.string.opus_guide_modes_help
    }
    val colors = PodiumTheme.colors
    val bounded = if (maxHeight == null) Modifier else Modifier.heightIn(max = maxHeight)
    val scroll = if (maxHeight == null) Modifier else Modifier.verticalScroll(rememberScrollState())
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 6.dp).then(bounded)
            .background(colors.canvasRaised, RoundedCornerShape(10.dp))
            .then(scroll).padding(horizontal = 9.dp, vertical = 6.dp)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
    ) {
        PodiumText(stringResource(title), PodiumTheme.type.row.copy(fontWeight = FontWeight.Bold),
            colors.labelPrimary, modifier = Modifier.semantics { heading() }, fontSize = 14.sp, maxLines = Int.MAX_VALUE)
        if (guide != null) {
            val passed = step in guide.passed
            val label = stringResource(when {
                passed -> R.string.done
                guide.phase == LessonPhase.Practice -> R.string.opus_guide_preview
                else -> R.string.opus_guide_demonstration
            })
            PodiumText(
                if (passed) "✓  $label" else label,
                PodiumTheme.type.caption.copy(fontWeight = FontWeight.SemiBold), colors.labelPrimary,
                fontSize = 12.sp, maxLines = Int.MAX_VALUE,
            )
        }
        val copy = if (step == GuideStep.INTERFACES) stringResource(line, stringResource(R.string.opus_vintage_mode)) else stringResource(line)
        PodiumText(copy, PodiumTheme.type.caption, colors.labelPrimary, fontSize = 12.sp, maxLines = Int.MAX_VALUE)
    }
}

/** Same UI/controller contract as Now Playing, with no connection to the user's player. */
internal class GuidePlayer(private val tracks: List<NowPlayingItem>) : PlaybackController, FavoritesRepository {
    override val snapshot = MutableStateFlow(PlaybackSnapshot(item = tracks.first(), status = PlaybackStatus.Paused(PauseReason.USER)))
    override val queue = MutableStateFlow(QueueView())
    override val favorites = MutableStateFlow(emptySet<TrackId>())
    private var position = 14_000L
    private var startedAt = 0L
    fun resetDemo() {
        position = 14_000L
        startedAt = 0L
        snapshot.value = PlaybackSnapshot(item = tracks.first(), status = PlaybackStatus.Paused(PauseReason.USER))
        favorites.value = emptySet()
    }
    override fun positionMs(): Long {
        val elapsed = if (snapshot.value.intent == PlayIntent.PLAY) android.os.SystemClock.elapsedRealtime() - startedAt else 0L
        return (position + elapsed).coerceAtMost(snapshot.value.item?.durationMs ?: 180_000)
    }
    override fun play() {
        if (snapshot.value.intent == PlayIntent.PLAY) return
        startedAt = android.os.SystemClock.elapsedRealtime()
        snapshot.update { it.copy(intent = PlayIntent.PLAY, status = PlaybackStatus.Playing) }
    }
    override fun pause() {
        position = positionMs()
        snapshot.update { it.copy(intent = PlayIntent.PAUSE, status = PlaybackStatus.Paused(PauseReason.USER)) }
    }
    override fun togglePlayPause() { if (snapshot.value.intent == PlayIntent.PLAY) pause() else play() }
    override fun seekTo(positionMs: Long) {
        position = positionMs.coerceIn(0, snapshot.value.item?.durationMs ?: 180_000)
        startedAt = android.os.SystemClock.elapsedRealtime()
    }
    override fun previous() = changeTrack(-1)
    override fun next() = changeTrack(1)
    private fun changeTrack(direction: Int) {
        seekTo(0)
        snapshot.update { it.copy(item = tracks[((it.item?.indexInQueue ?: 0) + direction).mod(tracks.size)]) }
    }
    override fun setRepeat(mode: RepeatMode) = snapshot.update { it.copy(repeatMode = mode) }
    override fun setShuffle(enabled: Boolean) = snapshot.update { it.copy(shuffleEnabled = enabled) }
    override fun toggle(id: TrackId) = favorites.update { if (id in it) it - id else it + id }
    override fun playContext(tracks: List<TrackId>, startIndex: Int, contextLabel: String?, shuffle: Boolean, radio: Boolean) = Unit
    override fun playNext(tracks: List<TrackId>) = Unit
    override fun addToQueue(tracks: List<TrackId>) = Unit
    override fun move(uid: QueueUid, toIndex: Int) = Unit
    override fun remove(uids: Set<QueueUid>) = Unit
    override fun skipTo(uid: QueueUid) = Unit
    override fun clearUpcoming() = Unit
}

internal class GuideVolume : VolumeController {
    override val state = MutableStateFlow(VolumeState(4, 10, false))
    override fun step(delta: Int) = state.update { it.copy(level = (it.level + delta).coerceIn(0, it.max)) }
    fun set(fraction: Float) = state.update { it.copy(level = (fraction.coerceIn(0f, 1f) * it.max).toInt()) }
}
