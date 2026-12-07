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
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.fireplay.api.Gif
import app.fireplay.feed.FeedController
import coil3.compose.AsyncImage
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * Two-column masonry grid of thumbnails for a [FeedController], with infinite
 * scroll, pull-to-refresh and error/sign-in states. [header] spans both columns.
 */
@Composable
fun GifGrid(
    controller: FeedController,
    onOpen: (index: Int) -> Unit,
    modifier: Modifier = Modifier,
    blur: Boolean = false,
    onSignIn: (() -> Unit)? = null,
    gridState: LazyStaggeredGridState = rememberLazyStaggeredGridState(),
    contentPadding: PaddingValues = PaddingValues(6.dp),
    header: (@Composable () -> Unit)? = null,
) {
    val state by controller.state.collectAsStateWithLifecycle()

    LaunchedEffect(gridState, controller) {
        snapshotFlow { gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
            .distinctUntilChanged()
            .collect { controller.onVisible(it) }
    }

    var refreshing by remember { mutableStateOf(false) }
    LaunchedEffect(state.loading) { if (!state.loading) refreshing = false }

    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = { refreshing = true; controller.refresh() },
        modifier = modifier.fillMaxSize(),
    ) {
        LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Adaptive(160.dp),
            state = gridState,
            contentPadding = contentPadding,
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
            item(span = StaggeredGridItemSpan.FullLine, key = "footer") {
                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    when {
                        state.loading -> CircularProgressIndicator()
                        state.needsLogin && onSignIn != null -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Sign in to see this feed.", textAlign = TextAlign.Center)
                            Spacer(Modifier.height(12.dp))
                            Button(onClick = onSignIn) { Text("Sign in") }
                        }
                        state.error != null -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(state.error ?: "", color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
                            Spacer(Modifier.height(12.dp))
                            OutlinedButton(onClick = controller::retry) { Text("Retry") }
                        }
                        state.endReached && state.items.isEmpty() -> Text("Nothing here yet.")
                        state.endReached -> Text("You've reached the end.", color = MaterialTheme.colorScheme.onSurfaceVariant)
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
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClick = onClick),
    ) {
        AsyncImage(
            model = gif.urls.thumbnail ?: gif.urls.poster,
            contentDescription = gif.description,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().then(if (blur) Modifier.blur(24.dp) else Modifier),
        )
        Row(
            Modifier.align(Alignment.BottomStart).fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.45f))
                .padding(horizontal = 6.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                gif.userName ?: "",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (gif.isImage) {
                Icon(Icons.Filled.Image, null, tint = Color.White, modifier = Modifier.size(14.dp))
            } else {
                if (gif.hasAudio) Icon(Icons.Filled.VolumeUp, null, tint = Color.White, modifier = Modifier.size(14.dp))
                formatDuration(gif.duration)?.let {
                    Text(" $it", style = MaterialTheme.typography.labelSmall, color = Color.White)
                }
            }
        }
    }
}
