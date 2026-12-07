package app.fireplay.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import app.fireplay.api.Gif
import app.fireplay.feed.FeedKey
import app.fireplay.ui.Navigator
import app.fireplay.ui.components.compactCount
import app.fireplay.ui.components.currentSettings
import app.fireplay.ui.components.rememberContainer
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Full-screen, vertically swiped player over any feed. One ExoPlayer is shared
 * by all pages and re-pointed at the settled page's media.
 */
@OptIn(UnstableApi::class)
@Composable
fun ViewerScreen(key: FeedKey, startIndex: Int, nav: Navigator) {
    val c = rememberContainer()
    val context = LocalContext.current
    val controller = remember(key) { c.feeds.get(key) }
    val state by controller.state.collectAsStateWithLifecycle()
    val settings = currentSettings()
    val session by c.auth.session.collectAsState()
    val scope = rememberCoroutineScope()
    val downloads by c.downloads.records.collectAsState()

    val player = remember { c.playback.newPlayer().apply { repeatMode = Player.REPEAT_MODE_ONE } }
    var muted by remember { mutableStateOf(false) }
    var userPaused by remember { mutableStateOf(false) }
    val liked = remember { mutableStateMapOf<String, Boolean>() }
    val progressiveFallback = remember { mutableStateMapOf<String, Boolean>() }

    LaunchedEffect(Unit) { muted = c.settings.settings.first().startMuted }
    LaunchedEffect(muted) { player.volume = if (muted) 0f else 1f }

    ImmersiveMode()
    DisposableEffect(player) { onDispose { player.release() } }

    // Pause in background, resume when visible again.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, player) {
        val obs = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_STOP -> player.pause()
                Lifecycle.Event.ON_START -> if (!userPaused) player.play()
                else -> Unit
            }
        }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs) }
    }

    if (state.items.isEmpty()) {
        Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
            when {
                state.loading -> CircularProgressIndicator()
                state.needsLogin -> Button(onClick = nav::login) { Text("Sign in to view") }
                state.error != null -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(state.error ?: "", color = Color.White)
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = controller::retry) { Text("Retry") }
                }
                else -> Text("Nothing to play", color = Color.White)
            }
            BackButton(nav)
        }
        return
    }

    val pager = rememberPagerState(initialPage = startIndex.coerceIn(0, state.items.lastIndex)) { state.items.size }
    val items by rememberUpdatedState(state.items)

    // Point the player at whatever page the user settled on.
    LaunchedEffect(pager, settings.hdPlayback) {
        snapshotFlow { items.getOrNull(pager.settledPage)?.id to pager.settledPage }
            .distinctUntilChanged()
            .collect { (_, page) ->
                controller.onVisible(page)
                val gif = items.getOrNull(page) ?: return@collect
                userPaused = false
                if (gif.isImage) {
                    player.stop()
                    player.clearMediaItems()
                    return@collect
                }
                val item = c.playback.mediaItem(gif, settings.hdPlayback, progressiveFallback[gif.id] == true)
                    ?: return@collect
                player.setMediaItem(item)
                player.prepare()
                player.playWhenReady = true
            }
    }

    // If an HLS stream fails, retry the same item as a progressive MP4.
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                val gif = items.getOrNull(pager.settledPage) ?: return
                if (gif.hls && progressiveFallback[gif.id] != true) {
                    progressiveFallback[gif.id] = true
                    c.playback.mediaItem(gif, settings.hdPlayback, forceProgressive = true)?.let {
                        player.setMediaItem(it)
                        player.prepare()
                        player.playWhenReady = true
                    }
                }
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    val needsLegacyPermission = Build.VERSION.SDK_INT <= Build.VERSION_CODES.P
    var pendingDownload by remember { mutableStateOf<Gif?>(null) }
    val download: (Gif) -> Unit = { gif ->
        val ok = c.downloads.enqueue(gif, settings.hdDownloads)
        Toast.makeText(context, if (ok) "Downloading…" else "No downloadable file", Toast.LENGTH_SHORT).show()
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val gif = pendingDownload
        pendingDownload = null
        if (granted && gif != null) download(gif)
        else if (!granted) Toast.makeText(context, "Storage permission is needed to save", Toast.LENGTH_SHORT).show()
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        VerticalPager(
            state = pager,
            beyondViewportPageCount = 1,
            key = { items.getOrNull(it)?.id ?: it },
            modifier = Modifier.fillMaxSize(),
        ) { page ->
            val gif = items.getOrNull(page) ?: return@VerticalPager
            val active = page == pager.settledPage
            GifPage(
                gif = gif,
                active = active,
                player = player,
                paused = active && userPaused,
                onTap = {
                    userPaused = !userPaused
                    if (userPaused) player.pause() else player.play()
                },
                onDoubleTap = {
                    if (session != null && liked[gif.id] != true) {
                        liked[gif.id] = true
                        scope.launch { runCatching { c.api.like(gif.id) }.onFailure { liked[gif.id] = false } }
                    }
                },
            )
            GifOverlay(
                gif = gif,
                active = active,
                player = player,
                muted = muted,
                liked = liked[gif.id] == true,
                canLike = session != null,
                downloaded = downloads.any { it.gifId == gif.id },
                onMute = { muted = !muted },
                onLike = {
                    val now = liked[gif.id] != true
                    liked[gif.id] = now
                    scope.launch {
                        runCatching { if (now) c.api.like(gif.id) else c.api.unlike(gif.id) }
                            .onFailure {
                                liked[gif.id] = !now
                                Toast.makeText(context, "Couldn't update like", Toast.LENGTH_SHORT).show()
                            }
                    }
                },
                onDownload = {
                    val granted = ContextCompat.checkSelfPermission(
                        context, Manifest.permission.WRITE_EXTERNAL_STORAGE,
                    ) == PackageManager.PERMISSION_GRANTED
                    if (needsLegacyPermission && !granted) {
                        pendingDownload = gif
                        permissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                    } else download(gif)
                },
                onShare = {
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, gif.pageUrl)
                    context.startActivity(Intent.createChooser(send, "Share"))
                },
                onCreator = { gif.userName?.let(nav::creator) },
                onTag = nav::search,
            )
        }
        if (state.loading && pager.currentPage >= items.lastIndex) {
            CircularProgressIndicator(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 24.dp))
        }
        BackButton(nav)
    }
}

@Composable
private fun BackButton(nav: Navigator) {
    Box(Modifier.fillMaxSize()) {
        IconButton(
            onClick = { nav.back() },
            modifier = Modifier.statusBarsPadding().padding(4.dp).align(Alignment.TopStart),
        ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White)
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun GifPage(
    gif: Gif,
    active: Boolean,
    player: ExoPlayer,
    paused: Boolean,
    onTap: () -> Unit,
    onDoubleTap: () -> Unit,
) {
    val tap by rememberUpdatedState(onTap)
    val doubleTap by rememberUpdatedState(onDoubleTap)
    Box(
        Modifier.fillMaxSize().pointerInput(Unit) {
            detectTapGestures(onTap = { tap() }, onDoubleTap = { doubleTap() })
        },
        contentAlignment = Alignment.Center,
    ) {
        AsyncImage(
            model = if (gif.isImage) gif.urls.hd ?: gif.urls.poster else gif.urls.poster ?: gif.urls.thumbnail,
            contentDescription = gif.description,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
        )
        if (active && !gif.isImage) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                        setKeepContentOnPlayerReset(false)
                        setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                        this.player = player
                    }
                },
                update = { it.player = player },
                onRelease = { it.player = null },
                modifier = Modifier.fillMaxSize(),
            )
        }
        AnimatedVisibility(paused, enter = fadeIn(), exit = fadeOut()) {
            Icon(
                Icons.Filled.PlayArrow, "Paused", tint = Color.White.copy(alpha = 0.85f),
                modifier = Modifier.size(84.dp).background(Color.Black.copy(alpha = 0.35f), RoundedCornerShape(50)),
            )
        }
    }
}

@Composable
private fun GifOverlay(
    gif: Gif,
    active: Boolean,
    player: ExoPlayer,
    muted: Boolean,
    liked: Boolean,
    canLike: Boolean,
    downloaded: Boolean,
    onMute: () -> Unit,
    onLike: () -> Unit,
    onDownload: () -> Unit,
    onShare: () -> Unit,
    onCreator: () -> Unit,
    onTag: (String) -> Unit,
) {
    Box(Modifier.fillMaxSize().navigationBarsPadding()) {
        // Right-hand action rail.
        Column(
            Modifier.align(Alignment.BottomEnd).padding(end = 8.dp, bottom = 96.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            RailButton(Icons.Filled.Person, "Creator", onClick = onCreator)
            if (canLike) {
                RailButton(
                    if (liked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    compactCount(gif.likes + if (liked) 1 else 0),
                    tint = if (liked) MaterialTheme.colorScheme.primary else Color.White,
                    onClick = onLike,
                )
            } else {
                RailButton(Icons.Filled.FavoriteBorder, compactCount(gif.likes), onClick = null)
            }
            if (!gif.isImage && gif.hasAudio) {
                RailButton(
                    if (muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                    if (muted) "Muted" else "Sound",
                    onClick = onMute,
                )
            }
            RailButton(
                if (downloaded) Icons.Filled.CheckCircle else Icons.Filled.Download,
                if (downloaded) "Saved" else "Save",
                onClick = onDownload,
            )
            RailButton(Icons.Filled.Share, "Share", onClick = onShare)
        }

        // Caption block.
        Column(
            Modifier.align(Alignment.BottomStart).fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.35f))
                .padding(start = 12.dp, end = 72.dp, top = 8.dp, bottom = 12.dp),
        ) {
            gif.userName?.let {
                Text(
                    "@$it", color = Color.White, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable(onClick = onCreator),
                )
            }
            gif.description?.takeIf { it.isNotBlank() }?.let {
                var expanded by remember(gif.id) { mutableStateOf(false) }
                Text(
                    it, color = Color.White, style = MaterialTheme.typography.bodyMedium,
                    maxLines = if (expanded) 10 else 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clickable { expanded = !expanded },
                )
            }
            if (gif.tags.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    gif.tags.forEach { tag ->
                        Text(
                            "#$tag",
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier
                                .background(Color.White.copy(alpha = 0.15f), RoundedCornerShape(50))
                                .clickable { onTag(tag) }
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }
            gif.views?.let {
                Spacer(Modifier.height(4.dp))
                Text("${compactCount(it)} views", color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.labelSmall)
            }
        }

        if (active && !gif.isImage) {
            PlaybackProgress(player, Modifier.align(Alignment.BottomCenter).fillMaxWidth())
        }
    }
}

@Composable
private fun RailButton(icon: ImageVector, label: String, tint: Color = Color.White, onClick: (() -> Unit)?) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(
            onClick = { onClick?.invoke() },
            enabled = onClick != null,
            modifier = Modifier.size(48.dp).background(Color.Black.copy(alpha = 0.3f), RoundedCornerShape(50)),
        ) {
            Icon(icon, label, tint = tint, modifier = Modifier.size(28.dp))
        }
        Spacer(Modifier.width(2.dp))
        Text(label, color = Color.White, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun PlaybackProgress(player: Player, modifier: Modifier) {
    var progress by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(player) {
        while (true) {
            val d = player.duration
            progress = if (d > 0) (player.currentPosition.toFloat() / d).coerceIn(0f, 1f) else 0f
            delay(100)
        }
    }
    LinearProgressIndicator(
        progress = { progress },
        modifier = modifier.height(2.dp),
        color = MaterialTheme.colorScheme.primary,
        trackColor = Color.White.copy(alpha = 0.2f),
        drawStopIndicator = {},
    )
}

/** Hides system bars and keeps the screen on while the viewer is shown. */
@Composable
fun ImmersiveMode() {
    val view = LocalView.current
    DisposableEffect(view) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        view.keepScreenOn = true
        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
            view.keepScreenOn = false
        }
    }
}
