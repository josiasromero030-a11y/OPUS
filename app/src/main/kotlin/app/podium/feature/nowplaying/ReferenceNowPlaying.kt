package app.podium.feature.nowplaying

import app.podium.core.designsystem.i18n.uiText
import androidx.compose.runtime.remember
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn

import androidx.compose.runtime.key
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import app.podium.core.designsystem.tonal.ContinuousShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.getValue
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.semantics.Role
import app.podium.core.designsystem.shell.ShellPlaybackLayout
import app.podium.player.api.PlaybackStatus
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.podium.core.designsystem.theme.PodiumTheme
import app.podium.core.designsystem.theme.Spacing
import app.podium.core.designsystem.tonal.LocalAlbumTone
import app.podium.core.designsystem.type.PodiumText
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import app.podium.core.designsystem.tonal.spectrumInk
import app.podium.core.designsystem.tonal.TONE_MILLIS

/** Display-only composition. Transport remains on the device's physical Wheel. */
@Composable
internal fun ReferenceNowPlaying(
    p: NowPlayingParts,
    nostalgic: Boolean,
    spectrumHue: Float?,
    layout: ShellPlaybackLayout,
) {
    val colors = PodiumTheme.colors
    val type = PodiumTheme.type
    val tone = LocalAlbumTone.current
    val sharedAccent = LocalShellPlaybackSurface.current?.accent
    val accent = sharedAccent ?: if (colors.isDark) tone.accent else tone.accentContainer
    val spectrumColor = if (nostalgic) {
        val target = sharedAccent ?: spectrumInk(spectrumHue)
        animateColorAsState(target, tween(if (sharedAccent != null || PodiumTheme.motion.reduced) 0 else TONE_MILLIS), label = "spectrumColor")
    } else null
    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = Spacing.edge)) {
        val footerInset = ((maxHeight - 220.dp) * .1f).coerceIn(0.dp, 16.dp)
        val showCount = !p.queueHidden && p.item.indexInQueue >= 0 && p.item.queueSize > 0
        val countHeight = with(LocalDensity.current) { type.caption.lineHeight.toDp() } + 3.dp
        Column(Modifier.fillMaxSize().padding(bottom = 3.dp)) {
            Spacer(Modifier.height(if (layout == ShellPlaybackLayout.SIDE_BY_SIDE) 34.dp else 12.dp))
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
                val width = maxWidth
                val travel = artTravel(width, Spacing.edge)
                if (layout == ShellPlaybackLayout.SIDE_BY_SIDE) {
                    val countRoom = if (showCount) countHeight else 0.dp
                    val heightLimit = (maxHeight - maxOf(10.dp, countRoom * 2)).coerceAtLeast(0.dp)
                    val side = minOf(width * .51f, width - 190.dp, heightLimit)
                        .coerceAtLeast(minOf(width * .44f, heightLimit))
                    val lift = minOf(footerInset / 2, ((maxHeight - side) / 2 - countRoom).coerceAtLeast(0.dp))
                    Row(
                        Modifier.fillMaxSize().padding(bottom = lift * 2),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (side > 0.dp) Box(Modifier.size(side)) {
                            ArtworkStage(p, side, side, travel, origin = TransformOrigin(0f, .5f), square = true)
                            if (showCount) QueuePosition(p, Modifier.align(Alignment.TopStart).offset(y = -countHeight))
                        }
                        Spacer(Modifier.width(if (width < 340.dp) 10.dp else 14.dp))
                        PlaybackMetadata(p, Modifier.weight(1f), centered = false)
                    }
                } else {
                    val textSpace = 80.dp * fontScale
                    val coverRoom = (maxHeight - if (showCount) countHeight else 0.dp).coerceAtLeast(0.dp)
                    val side = minOf(width * .57f, (coverRoom - textSpace).coerceAtLeast(minOf(24.dp, coverRoom)))
                    Column(
                        Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        if (showCount) QueuePosition(p, Modifier.padding(bottom = 3.dp))
                        if (side >= 24.dp) {
                            Box(Modifier.size(side)) {
                                ArtworkStage(p, side, side, travel, origin = TransformOrigin(.5f, 0f), square = true)
                            }
                            Spacer(Modifier.height(6.dp))
                        }
                        PlaybackMetadata(p, Modifier.fillMaxWidth(), centered = true)
                    }
                }
            }
            NowPlayingProgress(p, seekHeight = 24.dp, timesAbove = true)
            Spacer(Modifier.height(4.dp))
            if (nostalgic) {
                NostalgicFooter(p) { requireNotNull(spectrumColor).value }
            } else {
                NowPlayingActions(p, away = rememberTrayAway(p))
            }
        }
        Box(Modifier.fillMaxWidth().height(34.dp), contentAlignment = Alignment.CenterEnd) {
            val focused = p.mode == WheelMode.Actions && p.actionFocus == Action.Shuffle.ordinal
            val (symbol, label, on) = actionLook(p, Action.Shuffle)
            // Align Shuffle optically with the trailing battery without moving the display header.
            Box(Modifier.offset(x = (40.dp - 23.dp) / 2).then(
                if (focused) Modifier.border(1.dp, accent, ContinuousShape(10.dp)) else Modifier,
            )) {
                ControlButton(symbol, label, 19.dp, 40.dp, { p.perform(Action.Shuffle) },
                    tint = if (!p.snapshot.controls.shuffle) colors.labelTertiary else if (on == true || focused) accent else colors.labelSecondary,
                    toggled = on)
            }
        }
    }
}

@Composable
private fun QueuePosition(p: NowPlayingParts, modifier: Modifier = Modifier) {
    PodiumText(
        uiText("${p.item.indexInQueue + 1} of ${p.item.queueSize}"),
        PodiumTheme.type.caption, PodiumTheme.colors.labelSecondary, modifier, maxLines = 1,
    )
}

@Composable
private fun PlaybackMetadata(p: NowPlayingParts, modifier: Modifier, centered: Boolean) {
    val colors = PodiumTheme.colors
    val type = PodiumTheme.type
    val align = if (centered) TextAlign.Center else TextAlign.Start
    Column(
        modifier,
        horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
    ) {
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            PodiumText(
                p.item.title,
                type.nowPlayingTitle.copy(fontSize = 18.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold),
                colors.labelPrimary, Modifier.fillMaxWidth().semantics { heading() }, maxLines = 2, textAlign = align,
            )
            PodiumText(
                p.item.artistDisplay, type.nowPlayingSubtitle.copy(fontSize = 14.sp, lineHeight = 17.sp),
                colors.labelSecondary, Modifier.fillMaxWidth(), maxLines = 2, textAlign = align,
            )
            val source = p.environment ?: "Local".takeIf { p.snapshot.owner == app.podium.player.api.PlaybackOwner.Podium }
            val equalizer = p.equalizerEnabled?.let { uiText(if (it) "EQ on" else "EQ off") }
            if (source != null || equalizer != null) {
                val origin = if (source != null) uiText(source) else null
                PodiumText(listOfNotNull(origin, equalizer).joinToString("  |  "), type.caption,
                    colors.labelSecondary, Modifier.fillMaxWidth().padding(top = 2.dp), maxLines = 2, textAlign = align)
            }
        }
        StatusColumn(p, Modifier.fillMaxWidth(), showFacts = false, showEnvironment = false, textAlign = align)
        if (p.snapshot.status is PlaybackStatus.Error && p.snapshot.recovery == null) {
            PodiumText(
                uiText("Try again"), type.caption, colors.highlightText,
                Modifier.clickable(role = Role.Button, onClick = p.controller::play).padding(vertical = 5.dp),
            )
        }
    }
}

/** One stable slot: actions while using the player, the waveform after the player has been idle. */
@Composable
private fun NostalgicFooter(p: NowPlayingParts, ink: () -> Color) {
    val reduced = PodiumTheme.motion.reduced
    val held by androidx.compose.runtime.rememberUpdatedState(p.onTrayHeld)
    val levels = remember(p.item.uid) { SpectrumLevels() }
    androidx.compose.animation.AnimatedContent(
        targetState = p.actionsVisible,
        modifier = Modifier.fillMaxWidth().height(48.dp),
        transitionSpec = {
            if (reduced) androidx.compose.animation.EnterTransition.None togetherWith androidx.compose.animation.ExitTransition.None
            else fadeIn(tween(140, delayMillis = 130)) togetherWith fadeOut(tween(130))
        },
        label = "Nostalgic actions and waveform",
    ) { actions ->
        if (actions) {
            Box(Modifier.fillMaxWidth().height(48.dp).pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                    held(true)
                    try {
                        do {
                            val event = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                        } while (event.changes.any { it.pressed })
                    } finally { held(false) }
                }
            }) {
                NowPlayingActions(p, away = androidx.compose.runtime.rememberUpdatedState(0f))
            }
        } else if (!p.optionsInUse) {
            key(p.item.uid) {
                AudioSpectrum(p.controller, p.pulse,
                    playing = p.playing && p.snapshot.status == app.podium.player.api.PlaybackStatus.Playing &&
                        p.snapshot.owner == app.podium.player.api.PlaybackOwner.Podium && !p.vinyl.open,
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag(VisualiserTestTag),
                    levels = levels, ink = ink)
            }
        }
    }
}
