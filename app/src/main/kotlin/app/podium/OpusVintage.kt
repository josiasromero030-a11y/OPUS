package app.podium

import android.app.Activity
import android.media.AudioManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import com.mochyy.mochymusic.LocalSyncUtils
import com.mochyy.mochymusic.db.MusicDatabase
import com.mochyy.mochymusic.playback.PlayerConnection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

/** Process lifetime, not a composable/activity lifetime. Returning to Vintage never replays boot. */
internal class VintageSessionGate {
    private var bootClaimed = false
    @Synchronized fun claimBoot(playbackStartingOrActive: Boolean = false): Boolean {
        if (bootClaimed) return false
        bootClaimed = true
        return !playbackStartingOrActive
    }
}

private val VintageSession = VintageSessionGate()

internal fun PlayerConnection.blocksVintageBoot(): Boolean {
    val casting = service.castConnectionHandler
    if (casting?.isCasting?.value == true) {
        return casting.castIsPlaying.value || casting.castIsBuffering.value
    }
    if (isEffectivelyPlayingNow || service.transport.playIntent.value == true) return true
    val current = service.playerFlow.value ?: return false
    return current.playWhenReady && current.mediaItemCount > 0 && current.playbackState != Player.STATE_ENDED
}

internal val LocalVintageLaunch = staticCompositionLocalOf<(() -> Unit)?> { null }

@Composable
internal fun OpusVintage(
    activity: Activity,
    database: MusicDatabase,
    connection: PlayerConnection,
    onClose: () -> Unit,
    onGuideModern: () -> Unit,
    onModernRoute: (String) -> Unit,
) {
    val navigate = rememberUpdatedState(onModernRoute)
    val view = LocalView.current
    val locale = LocalConfiguration.current.locales[0]?.toLanguageTag()
    val resources = LocalContext.current.resources
    val sync = LocalSyncUtils.current
    val graph = remember(activity, database, connection, sync) {
        val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
        val boot = VintageSession.claimBoot(connection.blocksVintageBoot())
        AppGraph(activity, scope, database, connection, sync, initialBoot = boot) { navigate.value(it) }
    }
    LaunchedEffect(graph, locale) { graph.deviceSettings.updateLanguage(resources) }
    DisposableEffect(graph, view) {
        val controller = WindowCompat.getInsetsController(activity.window, view)
        val originalVolumeStream = activity.volumeControlStream
        activity.volumeControlStream = AudioManager.STREAM_MUSIC
        val originalStatus = controller.isAppearanceLightStatusBars
        val originalNavigation = controller.isAppearanceLightNavigationBars
        onDispose {
            graph.appScope.cancel()
            graph.close()
            activity.volumeControlStream = originalVolumeStream
            controller.isAppearanceLightStatusBars = originalStatus
            controller.isAppearanceLightNavigationBars = originalNavigation
        }
    }
    val immersive = graph.deviceSettings.immersive.collectAsStateWithLifecycle().value
    DisposableEffect(activity, view, immersive) {
        if (!immersive) return@DisposableEffect onDispose {}
        val controller = WindowCompat.getInsetsController(activity.window, view)
        val previousBehavior = controller.systemBarsBehavior
        val status = WindowInsetsCompat.Type.statusBars()
        val navigation = WindowInsetsCompat.Type.navigationBars()
        val insets = ViewCompat.getRootWindowInsets(view)
        val originallyVisible = (if (insets?.isVisible(status) != false) status else 0) or
            (if (insets?.isVisible(navigation) != false) navigation else 0)
        val bars = status or navigation
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(bars)
        onDispose {
            controller.systemBarsBehavior = previousBehavior
            if (originallyVisible != 0) controller.show(originallyVisible)
            val originallyHidden = bars and originallyVisible.inv()
            if (originallyHidden != 0) controller.hide(originallyHidden)
        }
    }
    PodiumApp(graph, onSourceAction = {}, onTurnOff = onClose, onReturn = onClose, onGuideModern = onGuideModern)
}
