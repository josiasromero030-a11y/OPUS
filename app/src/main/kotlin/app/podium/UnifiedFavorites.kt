package app.podium

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.podium.core.model.Availability
import app.podium.core.model.Track
import app.podium.core.model.TrackId
import app.podium.feature.library.LibraryState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.Flow

internal data class FavoriteCollection(val account: String, val tracks: List<Track>, val loading: Boolean)

@OptIn(ExperimentalCoroutinesApi::class)
internal fun favoriteCollections(
    accounts: Flow<String>, library: Flow<LibraryState>, liked: Flow<Set<TrackId>>,
    onlineLikes: (String) -> Flow<List<Track>>, isLocal: (TrackId) -> Boolean,
): Flow<FavoriteCollection> = accounts.flatMapLatest { account ->
    combine(library, liked, onlineLikes(account)) { state, favorites, remote ->
        val local = (state as? LibraryState.Ready)?.tracks.orEmpty().filter { it.id in favorites && isLocal(it.id) }
        FavoriteCollection(account, (local + remote).distinctBy { it.id }, state is LibraryState.Loading)
    }
}

@Composable
internal fun favoriteCollection(graph: AppGraph): FavoriteCollection {
    val account by graph.online.accountKey.collectAsStateWithLifecycle()
    val collection by graph.unifiedFavorites.collectAsStateWithLifecycle()
    return collection?.takeIf { it.account == account } ?: FavoriteCollection(account, emptyList(), loading = true)
}

@Composable
internal fun refreshFavoriteCollection(graph: AppGraph, account: String, connected: Boolean) {
    LaunchedEffect(graph, account, connected) { if (connected) graph.online.refreshLibrary() }
}

internal fun FavoriteCollection.playable(graph: AppGraph, connected: Boolean): List<Track> = tracks.filter {
    it.availability !is Availability.Unavailable && (connected || !graph.environments.isOnline(it.id))
}

internal fun AppGraph.favoriteUnavailableLabel(track: Track, connected: Boolean): String =
    if (!connected && environments.isOnline(track.id) && track.availability !is Availability.Unavailable) "No internet"
    else "Unavailable"

@Composable
internal fun favoriteControls(graph: AppGraph, nav: Navigator, account: String) = collectionControls(
    graph, nav, unifiedFavoritesId(graph.collectionProvider, account),
    previousIds = setOf(localFavoritesId, onlineFavoritesId(graph.collectionProvider, account)),
)
