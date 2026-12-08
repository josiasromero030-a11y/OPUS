package com.mochyy.mochymusic.ui.component.detail

import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import app.podium.NowPlayingBackdrop
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.mochyy.mochymusic.LocalPlayerAwareWindowInsets
import com.mochyy.mochymusic.ui.component.GlassState
import com.mochyy.mochymusic.ui.component.containerTransformTarget
import com.mochyy.mochymusic.ui.component.glassRoot
import com.mochyy.mochymusic.ui.utils.resize
import com.mochyy.mochymusic.ui.utils.stableSystemBars
import kotlinx.coroutines.launch

// the cover's share of the width on its side, and the least and most it takes
private const val SideCoverShare = 0.46f
private val SideCoverMin = 280.dp
private val SideCoverMax = 560.dp

// the room the back button's row keeps above the first song
private val SideListTop = 62.dp

// tells the header item it's on its side, where it heads the songs at the right with no cover band of its own
internal val LocalPlaylistSideBySide = staticCompositionLocalOf { false }

// a playlist on its side: the cover down the left fading into the page, the title and the songs scrolling on the right
@Composable
internal fun PlaylistSideBySide(
    sharedElementKey: String?,
    coverUrl: String?,
    cover: (@Composable (Modifier) -> Unit)?,
    background: State<Color>,
    artworkBase: State<Color>,
    ambientColors: State<List<Color>>,
    fieldUrl: String?,
    fade: State<Float>,
    fieldShade: Float,
    artworkText: Color?,
    interpolateForeground: Boolean,
    lazyListState: LazyListState,
    contentPadding: PaddingValues,
    onBackClick: () -> Unit,
    onBackLongClick: () -> Unit,
    onMoreClick: (() -> Unit)?,
    topBarOverride: (@Composable () -> Unit)?,
    modeBar: PlaylistModeBar?,
    title: String?,
    shareText: String?,
    coverFillsViewport: Boolean,
    modifier: Modifier,
    overlay: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit,
    content: LazyListScope.() -> Unit,
) {
    val surface = androidx.compose.material3.MaterialTheme.colorScheme.background
    val albumHeaderInset = if (title != null && topBarOverride == null) collectionTopBarHeight() else 0.dp
    val glassState = remember { GlassState() }
    val scope = rememberCoroutineScope()
    val direction = LocalLayoutDirection.current
    val density = LocalDensity.current
    val statusTop = WindowInsets.stableSystemBars.asPaddingValues().calculateTopPadding()
    val sides = WindowInsets.stableSystemBars.only(WindowInsetsSides.Horizontal).asPaddingValues()
    val bottomInset = LocalPlayerAwareWindowInsets.current.asPaddingValues().calculateBottomPadding()
    // the song search bar sits over the songs; they start under its measured height while it's up
    val overrideBarHeightPx = remember { mutableIntStateOf(0) }
    val overrideBarHeight = with(density) { overrideBarHeightPx.intValue.toDp() }

    CompositionLocalProvider(
        com.mochyy.mochymusic.ui.theme.LocalArtworkForeground provides artworkText,
        LocalPlaylistSideBySide provides true,
        LocalCollectionInterpolatesForeground provides interpolateForeground,
        LocalAlbumArtwork provides (title != null),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .containerTransformTarget(sharedElementKey)
                .then(
                    if (fieldUrl == null) {
                        Modifier.ambientArtworkBackdrop(artworkBase, ambientColors, surface, strength = { 1f - fade.value })
                    } else Modifier.background(surface)
                )
                .then(modifier),
        ) {
            val coverWidth = (maxWidth * SideCoverShare).coerceIn(SideCoverMin, SideCoverMax)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .glassRoot(glassState, isActive = { modeBar != null }),
            ) {
                if (fieldUrl != null) {
                    NowPlayingBackdrop(fieldUrl, Modifier.matchParentSize().graphicsLayer { alpha = 1f - fade.value * fieldShade })
                }
                if (coverFillsViewport && cover != null) {
                    cover(Modifier.matchParentSize())
                } else {
                    Box(modifier = Modifier.width(coverWidth).fillMaxHeight().padding(top = albumHeaderInset)) {
                        SideCover(coverUrl = coverUrl, cover = cover, background = background, vintageField = fieldUrl != null)
                    }
                }
                LazyColumn(
                    state = lazyListState,
                    contentPadding = PaddingValues(
                        start = if (coverFillsViewport) 0.dp else coverWidth,
                        top = contentPadding.calculateTopPadding() + if (coverFillsViewport) 0.dp
                            else (statusTop + SideListTop - albumHeaderInset).coerceAtLeast(0.dp) +
                                if (topBarOverride != null) overrideBarHeight else 0.dp,
                        end = contentPadding.calculateEndPadding(direction) + sides.calculateEndPadding(direction),
                        bottom = contentPadding.calculateBottomPadding().coerceAtLeast(bottomInset),
                    ),
                    modifier = Modifier.fillMaxSize().padding(top = albumHeaderInset).clipToBounds(),
                    content = content,
                )
            }

            if (topBarOverride != null) {
                Box(
                    modifier = Modifier
                        .padding(start = coverWidth)
                        .onSizeChanged { overrideBarHeightPx.intValue = it.height },
                ) {
                    topBarOverride()
                }
            } else {
                PlaylistTopBar(
                    glassState = glassState,
                    // the cover never scrolls away on its side, so the bar stays open
                    morph = { 0f },
                    coverUrl = coverUrl,
                    cover = cover,
                    background = background,
                    onBackClick = onBackClick,
                    onBackLongClick = onBackLongClick,
                    onMoreClick = onMoreClick,
                    onMiniCoverClick = { scope.launch { lazyListState.animateScrollToItem(0) } },
                    mode = modeBar,
                    title = title,
                    shareText = shareText,
                    albumActions = title != null,
                )
            }

            overlay()
        }
    }
}

// the cover filling the left side, its right edge and its foot under the bottom bar sinking into the page
@Composable
private fun SideCover(
    coverUrl: String?,
    cover: (@Composable (Modifier) -> Unit)?,
    background: State<Color>,
    vintageField: Boolean,
) {
    val context = LocalContext.current
    // the card already holds the 544px copy in memory, so that shows at once while the sharp one loads
    val request = remember(coverUrl) {
        ImageRequest.Builder(context)
            .data(coverUrl?.resize(1200, 1200))
            .placeholderMemoryCacheKey(coverUrl?.resize(544, 544))
            .build()
    }
    Box(
        modifier = Modifier.fillMaxSize().then(
            if (vintageField) Modifier
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithCache {
                    val edge = Brush.horizontalGradient(0.55f to Color.Black, 1f to Color.Transparent)
                    val foot = Brush.verticalGradient(0.4f to Color.Black, 1f to Color.Transparent)
                    onDrawWithContent {
                        drawContent()
                        drawRect(edge, blendMode = BlendMode.DstIn)
                        drawRect(foot, blendMode = BlendMode.DstIn)
                    }
                }
            else Modifier,
        ),
    ) {
        when {
            cover != null -> cover(Modifier.fillMaxSize())
            !coverUrl.isNullOrEmpty() -> AsyncImage(
                model = request,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (vintageField) Modifier else Modifier.drawWithCache {
                    val bg = background.value
                    val top = Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.34f),
                        1f to Color.Transparent,
                        endY = size.height * 0.24f,
                    )
                    val foot = Brush.verticalGradient(
                        0.4f to Color.Transparent,
                        0.78f to bg.copy(alpha = 0.72f),
                        1f to bg.copy(alpha = 0.94f),
                    )
                    // eased in and out, so the cover melts into the songs with no line where the fade starts
                    val edge = Brush.horizontalGradient(
                        0.55f to Color.Transparent,
                        0.75f to bg.copy(alpha = 0.35f),
                        0.9f to bg.copy(alpha = 0.82f),
                        1f to bg,
                    )
                    onDrawBehind {
                        drawRect(top)
                        drawRect(foot)
                        drawRect(edge)
                    }
                }),
        )
    }
}
