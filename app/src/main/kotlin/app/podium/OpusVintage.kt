package app.podium

import android.app.Activity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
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
    @Synchronized fun claimBoot(): Boolean {
        if (bootClaimed) return false
        bootClaimed = true
        return true
    }
}

private val VintageSession = VintageSessionGate()

internal val LocalVintageLaunch = staticCompositionLocalOf<(() -> Unit)?> { null }

@Composable
internal fun OpusVintage(
    activity: Activity,
    database: MusicDatabase,
    connection: PlayerConnection,
    onClose: () -> Unit,
    onModernRoute: (String) -> Unit,
) {
    val navigate = rememberUpdatedState(onModernRoute)
    val view = LocalView.current
    val locale = LocalConfiguration.current.locales[0]?.language
    val sync = LocalSyncUtils.current
    val graph = remember(activity, database, connection, sync) {
        val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
        AppGraph(activity, scope, database, connection, sync, initialBoot = VintageSession.claimBoot()) { navigate.value(it) }
    }
    SideEffect { graph.deviceSettings.updateLanguage(locale) }
    DisposableEffect(graph, view) {
        val controller = WindowCompat.getInsetsController(activity.window, view)
        val originalStatus = controller.isAppearanceLightStatusBars
        val originalNavigation = controller.isAppearanceLightNavigationBars
        onDispose {
            graph.appScope.cancel()
            graph.close()
            controller.isAppearanceLightStatusBars = originalStatus
            controller.isAppearanceLightNavigationBars = originalNavigation
        }
    }
    PodiumApp(graph, onSourceAction = {}, onTurnOff = onClose, onReturn = onClose)
}
