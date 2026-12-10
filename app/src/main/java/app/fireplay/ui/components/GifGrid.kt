package app.fireplay.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import coil3.SingletonImageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.fireplay.api.Gif
import app.fireplay.feed.FeedController
import coil3.compose.AsyncImage
import kotlinx.coroutines.flow.distinctUntilChanged

private const val ApiPageSize = app.fireplay.api.RedGifsApi.PAGE_SIZE

/**
 * Two-column masonry grid of thumbnails for a [FeedController], with infinite
 * scroll, pull-to-refresh and error/sign-in states. [header] spans both columns.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GifGrid(
    controller: FeedController,
    onOpen: (index: Int) -> Unit,
    modifier: Modifier = Modifier,
    blur: Boolean = false,
    onSignIn: (() -> Unit)? = null,
    gridState: LazyStaggeredGridState = rememberLazyStaggeredGridState(),
    contentPadding: PaddingValues = PaddingValues(0.dp),
    header: (@Composable () -> Unit)? = null,
) {
    val state by controller.state.collectAsStateWithLifecycle()

    LaunchedEffect(gridState, controller) {
        snapshotFlow { gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
            .distinctUntilChanged()
            .collect { controller.onVisible(it) }
    }

    // Fetch thumbnails for each new page to disk ahead of scrolling, so tiles
    // further down appear without a visible load.
    val context = LocalContext.current
    LaunchedEffect(controller, state.items.size) {
        val loader = SingletonImageLoader.get(context)
        state.items.takeLast(ApiPageSize).forEach { g ->
            val url = g.urls.thumbnail ?: g.urls.poster ?: return@forEach
            loader.enqueue(
                ImageRequest.Builder(context).data(url).memoryCachePolicy(CachePolicy.DISABLED).build(),
            )
        }
    }

    var refreshing by remember { mutableStateOf(false) }
    LaunchedEffect(state.loading) { if (!state.loading) refreshing = false }

    val pull = rememberPullToRefreshState()
    PullToRefreshBox(
        state = pull,
        indicator = {
            PullToRefreshDefaults.Indicator(
                state = pull,
                isRefreshing = refreshing,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = contentPadding.calculateTopPadding()),
            )
        },
        isRefreshing = refreshing,
        onRefresh = { refreshing = true; controller.refresh() },
        modifier = modifier.fillMaxSize(),
    ) {
        LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Adaptive(160.dp),
            state = gridState,
            contentPadding = PaddingValues(
                start = 6.dp,
                end = 6.dp,
                top = contentPadding.calculateTopPadding() + 4.dp,
                bottom = contentPadding.calculateBottomPadding() + 6.dp,
            ),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalItemSpacing = 6.dp,
            modifier = Modifier.fillMaxSize(),
        ) {
            if (header != null) {
                item(span = StaggeredGridItemSpan.FullLine, key = "header") { header() }
            }
            itemsIndexed(state.items, key = { _, g -> g.id }) { index, gif ->
                GifThumb(gif, blur = blur, onClick = { onOpen(index) })
            }
            // No key while empty: the grid would stay anchored to the footer as clips load above it.
            item(span = StaggeredGridItemSpan.FullLine, key = if (state.items.isEmpty()) null else "footer") {
                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    when {
                        state.loading -> CircularProgressIndicator()
                        state.needsLogin && onSignIn != null -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Sign in to see this feed.", textAlign = TextAlign.Center)
                            Spacer(Modifier.height(12.dp))
                            GlassButton(onClick = onSignIn, prominent = true) { Text("Sign in") }
                        }
                        state.error != null -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(state.error ?: "", color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
                            Spacer(Modifier.height(12.dp))
                            GlassButton(onClick = controller::retry) { Text("Retry") }
                        }
                        !state.endReached -> GlassButton(onClick = controller::loadMore) { Text("Load more") }
                        state.items.isEmpty() -> Text("Nothing here yet.")
                        else -> Text("You've reached the end.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
fun GifThumb(gif: Gif, blur: Boolean, onClick: () -> Unit) {
    // Clamp extreme ratios so the masonry stays readable.
    val ratio = gif.aspectRatio.coerceIn(0.5f, 1.8f)
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(ratio)
            .clip(RoundedCornerShape(14.dp))
            // The clip's average colour shows instantly while the image loads.
            .background(parseColor(gif.avgColor)?.copy(alpha = 1f) ?: MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClick = onClick),
    ) {
        AsyncImage(
            model = gif.urls.thumbnail ?: gif.urls.poster,
            contentDescription = gif.description,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().then(if (blur) Modifier.blur(24.dp) else Modifier),
        )
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(56.dp)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.7f)))),
        )
        Row(
            Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                gif.userName ?: "",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (gif.isImage) {
                Icon(Icons.Filled.Image, null, tint = Color.White, modifier = Modifier.size(14.dp))
            } else {
                Row(
                    Modifier.clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.45f))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (gif.hasAudio) Icon(Icons.AutoMirrored.Filled.VolumeUp, null, tint = Color.White, modifier = Modifier.size(12.dp))
                    formatDuration(gif.duration)?.let {
                        Text(" $it", style = MaterialTheme.typography.labelSmall, color = Color.White)
                    }
                }
            }
        }
    }
}
