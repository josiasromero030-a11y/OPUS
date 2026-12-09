package app.podium.guide

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.DrawScope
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
import app.podium.core.designsystem.component.MiniPlayer
import app.podium.core.designsystem.shell.ScreenHeader
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.podium.core.designsystem.component.OverlayHost
import app.podium.core.designsystem.shell.ShellPlaybackLayout
import app.podium.core.designsystem.theme.CarbonColors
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
import app.podium.feature.library.HomeScreen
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
import app.podium.space.StickerGallery
import app.podium.stickers.StickerStore
import app.podium.stickers.StickerEditorState
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.ui.component.AppNavigationBar
import com.mochyy.mochymusic.ui.screens.Screens
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

private val GuideAccent = Color(0xFFABD9F7)

internal class GuidePractice(val step: GuideStep, tracks: List<NowPlayingItem>) {
    val router = InputRouter()
    val player = GuidePlayer(tracks)
    val volume = GuideVolume()
    val overlay = OverlayHost()
    var submenu by mutableStateOf(step == GuideStep.MENU)
    var playerOpen by mutableStateOf(false)
    var devices by mutableStateOf(false)
    var displayOff by mutableStateOf(false)
    var alternateLayout by mutableStateOf(false)
    var scan by mutableStateOf(0)

    fun input(input: PodiumInput) {
        if (displayOff) {
            if (input is PodiumInput.Press) displayOff = false
            return
        }
        if (input is PodiumInput.Release) {
            scan = 0
            return
        }
        if (input is PodiumInput.LongPress) {
            when (input.button) {
                WheelButton.MENU -> { submenu = false; devices = false; playerOpen = false }
                WheelButton.PLAY_PAUSE -> if (step == GuideStep.DISPLAY_OFF) displayOff = true
                WheelButton.NEXT -> if (step == GuideStep.PLAY) { scan = 1 }
                WheelButton.PREVIOUS -> if (step == GuideStep.PLAY) { scan = -1 }
                WheelButton.CENTER -> Unit
            }
            return
        }
        if (router.dispatch(input)) return
        if (input is PodiumInput.Press) when (input.button) {
            WheelButton.MENU -> { submenu = false; devices = false; playerOpen = false }
            WheelButton.PLAY_PAUSE -> if (step == GuideStep.PLAY) player.togglePlayPause()
            WheelButton.NEXT -> if (step == GuideStep.PLAY) player.next()
            WheelButton.PREVIOUS -> if (step == GuideStep.PLAY) player.previous()
            WheelButton.CENTER -> if (step == GuideStep.DESIGN) alternateLayout = !alternateLayout
        }
    }
}

@Composable
internal fun rememberGuidePractice(step: GuideStep?): GuidePractice? {
    val context = LocalContext.current
    val names = listOf(stringResource(R.string.opus_guide_demo_track), stringResource(R.string.opus_guide_demo_track_two))
    val artist = stringResource(R.string.app_name)
    val covers = listOf(R.drawable.tutorial_cover_rick, R.drawable.tutorial_cover_verity)
    return remember(step, names, artist, context.packageName) {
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
            })
        }
    }
}

@Composable
internal fun rememberGuideStickers(enabled: Boolean): StickerStore? {
    if (!enabled) return null
    val context = LocalContext.current.applicationContext
    val directory = remember(context) { java.io.File(context.cacheDir, "vintage-guide-${java.util.UUID.randomUUID()}") }
    val store = remember(directory) { StickerStore(directory, assets = context.assets, transient = true) }
    DisposableEffect(directory) { onDispose { directory.deleteRecursively() } }
    return store
}

@Composable
internal fun GuideDisplay(
    guide: GuideState,
    practice: GuidePractice,
    library: LibraryRepository,
    stickers: StickerStore?,
    editor: StickerEditorState?,
    onSticker: (String) -> Unit,
    onPinchDemo: () -> Unit,
    onPhoto: () -> Unit,
) {
    val step = practice.step
    LaunchedEffect(practice.scan) {
        val direction = practice.scan
        if (direction == 0) return@LaunchedEffect
        while (true) {
            practice.player.seekTo(practice.player.positionMs() + direction * 5_000)
            kotlinx.coroutines.delay(200)
        }
    }
    val title = stringResource(R.string.opus_guide_title)
    BackHandler {
        when {
            practice.displayOff -> practice.displayOff = false
            practice.submenu -> practice.submenu = false
            practice.devices -> practice.devices = false
            practice.playerOpen -> practice.playerOpen = false
            else -> guide.back()
        }
    }
    CompositionLocalProvider(
        LocalInputRouter provides practice.router,
        LocalOverlayHost provides practice.overlay,
        LocalPodiumColors provides CarbonColors,
    ) {
        if (practice.displayOff) {
            val label = stringResource(R.string.opus_guide_display_off)
            Box(Modifier.fillMaxSize().background(Color.Black).semantics { contentDescription = label })
        } else {
            Column(
                Modifier.fillMaxSize().background(CarbonColors.canvas).padding(6.dp).semantics { paneTitle = title },
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (step.isCheckpoint) GuideProgress(step, guide::skip)
                val player = practice.playerOpen || step in listOf(GuideStep.PLAY, GuideStep.CONTEXT, GuideStep.DESIGN)
                val menu = !player && !practice.devices && step !in listOf(GuideStep.STICKERS, GuideStep.INTERFACES) && step.isCheckpoint
                val preview by practice.player.snapshot.collectAsStateWithLifecycle()
                if (player || menu || practice.devices) {
                    ScreenHeader(
                        title = stringResource(when {
                            player -> R.string.pc_hero_now_playing
                            practice.devices -> R.string.opus_guide_volume
                            practice.submenu -> R.string.music
                            else -> R.string.home
                        }),
                        canGoBack = practice.submenu || practice.playerOpen || practice.devices,
                        onBack = { practice.input(PodiumInput.Press(WheelButton.MENU)) },
                        playing = null,
                        centeredTitle = player,
                    )
                }
                if (step == GuideStep.CONTEXT) GuideInstruction(step)
                if (step.isCheckpoint) {
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        when {
                            player -> NowPlayingScreen(
                                controller = practice.player,
                                volume = practice.volume,
                                favorites = practice.player,
                                onUpNext = {},
                                nostalgic = step == GuideStep.CONTEXT || practice.alternateLayout,
                                displayLayout = if (practice.alternateLayout) ShellPlaybackLayout.CENTERED else ShellPlaybackLayout.SIDE_BY_SIDE,
                            )
                            practice.devices -> AudioDevicesScreen(
                                output = AudioOutputState(AudioRoute.SPEAKER, false, stringResource(R.string.opus_guide_demo_output)),
                                devices = emptyList(), pending = null, error = null, onSelect = {}, onMore = {},
                            )
                            step == GuideStep.STICKERS && stickers != null -> Column(Modifier.fillMaxSize()) {
                                StickerGallery(
                                    store = stickers,
                                    onAdd = onPhoto,
                                    onOpen = { onSticker(it.id) },
                                    onArrange = { if (editor?.selected == null) stickers.stickers.value.firstOrNull()?.let { onSticker(it.id) } },
                                )
                            }
                            step == GuideStep.INTERFACES -> Column(
                                Modifier.fillMaxSize().padding(vertical = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                PodiumText(stringResource(R.string.home), PodiumTheme.type.row, CarbonColors.labelPrimary)
                                AppNavigationBar(
                                    navigationItems = listOf(Screens.Home, Screens.Search, Screens.Library, Screens.Vintage),
                                    currentRoute = Screens.Home.route,
                                    selectedTabRoute = Screens.Vintage.route,
                                    onItemClick = { _, _ -> },
                                    obscured = { true },
                                )
                            }
                            practice.submenu -> MusicScreen(library, {}, {}, {}, {}, {}, {})
                            else -> HomeScreen(
                                repository = library, nowPlayingArtwork = null, nowPlayingActive = false,
                                onMusic = { practice.submenu = true }, onRecentlyPlayed = { practice.submenu = true },
                                onNowPlaying = { practice.playerOpen = true }, onSettings = { practice.submenu = true },
                                onOnline = { practice.submenu = true }, onFavorites = { practice.submenu = true },
                            )
                        }
                    }
                } else {
                    Box(Modifier.weight(1f))
                }
                if (step != GuideStep.CONTEXT) GuideInstruction(step)
                if (menu) {
                    preview.item?.let { item ->
                        MiniPlayer(
                            title = item.title, subtitle = item.artistDisplay, artworkUri = item.artworkUri,
                            isPlaying = preview.intent == PlayIntent.PLAY,
                            progress = { practice.player.positionMs() / (item.durationMs ?: 1L).toFloat() },
                            onOpen = { practice.playerOpen = true },
                            onPlayPause = practice.player::togglePlayPause,
                            onNext = practice.player::next,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    if (step.isCheckpoint) {
                        if (step.station > 1) GuideKey(stringResource(R.string.previous), guide::back)
                        when (step) {
                            GuideStep.DESIGN -> GuideKey(stringResource(R.string.opus_guide_preview), { practice.alternateLayout = !practice.alternateLayout })
                            GuideStep.PINCH -> GuideKey(stringResource(R.string.opus_guide_preview), onPinchDemo)
                            else -> Unit
                        }
                        GuideKey(
                            stringResource(if (step == GuideStep.INTERFACES) R.string.opus_guide_finish else R.string.next),
                            guide::next,
                            emphasized = step in guide.passed || step != GuideStep.INTERFACES,
                        )
                    } else {
                        GuideKey(stringResource(R.string.onb_skip), guide::skip)
                        GuideKey(stringResource(R.string.onb_continue_button), guide::begin)
                    }
                }
            }
        }
    }
}

@Composable
private fun GuideProgress(step: GuideStep, onSkip: () -> Unit) {
    val count = stringResource(R.string.opus_guide_count, step.station, GuideStep.CHECKPOINTS)
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
        PodiumText(count, PodiumTheme.type.caption, CarbonColors.labelPrimary, fontSize = 10.sp)
        Canvas(Modifier.weight(1f).height(4.dp)) {
            val gap = 2.dp.toPx()
            val width = ((size.width - gap * (GuideStep.CHECKPOINTS - 1)) / GuideStep.CHECKPOINTS).coerceAtLeast(0f)
            repeat(GuideStep.CHECKPOINTS) { index ->
                drawRoundRect(
                    if (index < step.station) GuideAccent else CarbonColors.labelTertiary.copy(alpha = 0.35f),
                    Offset(index * (width + gap), 0f), Size(width, size.height), CornerRadius(2.dp.toPx()),
                )
            }
        }
        GuideKey(stringResource(R.string.onb_skip), onSkip)
    }
}

@Composable
private fun GuideKey(label: String, action: () -> Unit, emphasized: Boolean = true) {
    androidx.compose.material3.TextButton(
        onClick = action,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 5.dp),
    ) {
        PodiumText(label, PodiumTheme.type.caption, if (emphasized) GuideAccent else CarbonColors.labelPrimary, fontSize = 10.sp)
    }
}

@Composable
private fun GuideInstruction(step: GuideStep) {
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
    Column(
        Modifier.fillMaxWidth().heightIn(max = 94.dp).background(CarbonColors.canvasRaised, RoundedCornerShape(10.dp))
            .verticalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 4.dp)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
    ) {
        PodiumText(stringResource(title), PodiumTheme.type.row, CarbonColors.labelPrimary, fontSize = 12.sp)
        val copy = if (step == GuideStep.INTERFACES) stringResource(line, stringResource(R.string.opus_vintage_mode)) else stringResource(line)
        PodiumText(copy, PodiumTheme.type.caption, CarbonColors.labelSecondary, fontSize = 11.sp, maxLines = Int.MAX_VALUE)
    }
}

/** Draw only the pilot's indicator over the already laid out, fully interactive hardware. */
internal fun Modifier.guideWheelHighlight(step: GuideStep?): Modifier = when (step) {
    GuideStep.TURN, GuideStep.CENTER, GuideStep.MENU, GuideStep.PLAY, GuideStep.CONTEXT, GuideStep.DISPLAY_OFF -> drawWithContent {
        drawContent()
        val diameter = size.minDimension
        fun halo(at: Offset, radius: Float) = drawCircle(GuideAccent, radius, at, style = Stroke(1.6.dp.toPx()))
        val middle = diameter * 0.345f
        when (step) {
            GuideStep.CENTER, GuideStep.CONTEXT -> halo(center, diameter * 0.19f + 1.dp.toPx())
            GuideStep.PLAY -> {
                halo(center.copy(x = center.x - middle), 17.dp.toPx())
                halo(center.copy(x = center.x + middle), 17.dp.toPx())
                halo(center.copy(y = center.y + middle), 17.dp.toPx())
            }
            GuideStep.DISPLAY_OFF -> halo(center.copy(y = center.y + middle), 17.dp.toPx())
            else -> {
                val offset = 7.dp.toPx()
                drawArc(
                    GuideAccent, if (step == GuideStep.MENU) 239f else 208f, if (step == GuideStep.MENU) 62f else 125f,
                    false, Offset(offset, offset), Size(size.width - offset * 2, size.height - offset * 2), style = Stroke(1.5.dp.toPx()),
                )
            }
        }
    }
    GuideStep.PINCH -> drawWithContent {
        drawContent()
        pinchArrow(Offset(size.width * .10f, size.height * .80f), Offset(size.width * .25f, size.height * .85f))
        pinchArrow(Offset(size.width * .90f, size.height * .80f), Offset(size.width * .75f, size.height * .85f))
    }
    else -> this
}

private fun DrawScope.pinchArrow(from: Offset, to: Offset) {
    val stroke = 1.5.dp.toPx()
    val direction = (to - from) / (to - from).getDistance().coerceAtLeast(1f)
    val back = to - direction * 6.dp.toPx()
    val side = Offset(-direction.y, direction.x) * 3.dp.toPx()
    drawCircle(GuideAccent, 5.dp.toPx(), from, style = Stroke(stroke))
    drawLine(GuideAccent, from + direction * 7.dp.toPx(), to, stroke)
    drawLine(GuideAccent, back + side, to, stroke)
    drawLine(GuideAccent, back - side, to, stroke)
}

internal fun Modifier.guideControlHighlight(show: Boolean, round: Boolean): Modifier = if (!show) this else drawWithContent {
    drawContent()
    if (round) drawCircle(GuideAccent, size.minDimension * 0.41f, style = Stroke(1.6.dp.toPx()))
    else drawRoundRect(GuideAccent, cornerRadius = CornerRadius(size.height / 2), style = Stroke(1.5.dp.toPx()))
}

/** Same UI/controller contract as Now Playing, with no connection to the user's player. */
internal class GuidePlayer(private val tracks: List<NowPlayingItem>) : PlaybackController, FavoritesRepository {
    override val snapshot = MutableStateFlow(PlaybackSnapshot(item = tracks.first(), status = PlaybackStatus.Paused(PauseReason.USER)))
    override val queue = MutableStateFlow(QueueView())
    override val favorites = MutableStateFlow(emptySet<TrackId>())
    private var position = 14_000L
    private var startedAt = 0L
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
