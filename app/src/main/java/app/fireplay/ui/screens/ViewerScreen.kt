package app.fireplay.ui.screens

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.view.ViewGroup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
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
import app.fireplay.data.AdvanceRule
import app.fireplay.data.DownloadRepository
import app.fireplay.data.DownloadStatus
import app.fireplay.data.PlayMode
import app.fireplay.feed.FeedKey
import app.fireplay.player.PlaybackFactory
import app.fireplay.player.PlayerPool
import app.fireplay.ui.Navigator
import app.fireplay.ui.components.currentSettings
import app.fireplay.ui.components.parseColor
import app.fireplay.ui.components.rememberContainer
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** A bottom sheet the viewer can show. */
sealed interface ViewerSheet {
    data class Info(val gif: Gif) : ViewerSheet
    data object Playback : ViewerSheet
    data class Download(val gif: Gif) : ViewerSheet
}

/**
 * Full-screen, vertically swiped player over any feed.
 *
 * The visible page and its neighbours each hold a player from a small pool, so
 * the next clip is buffered (and its first frame drawn) before the swipe ends.
 * In Autoplay mode the viewer scrolls on by itself after the chosen number of
 * plays; Shuffle plays the loaded feed in random order and shuffles each new
 * page as it arrives.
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
    val downloadItems by c.downloads.items.collectAsState()
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    val pool = remember { PlayerPool(c.playback) }
    DisposableEffect(pool) { onDispose { pool.releaseAll(); c.stats.endSession() } }

    var muted by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { muted = c.settings.settings.first().startMuted }
    var userPaused by remember { mutableStateOf(false) }
    var controlsVisible by remember { mutableStateOf(true) }
    var sheet by remember { mutableStateOf<ViewerSheet?>(null) }
    val liked = remember { mutableStateMapOf<String, Boolean>() }

    var inForeground by remember { mutableStateOf(true) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_STOP -> inForeground = false
                Lifecycle.Event.ON_START -> inForeground = true
                else -> Unit
            }
        }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs) }
    }

    ImmersiveMode()

    fun notify(message: String, action: String? = null, onAction: () -> Unit = {}) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val r = snackbar.showSnackbar(message, action, duration = SnackbarDuration.Short)
            if (r == SnackbarResult.ActionPerformed) onAction()
        }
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
            ViewerTopBar(
                visible = true, mode = settings.playMode, shuffle = settings.shuffle,
                onBack = { nav.back() }, onMode = {}, onShuffle = {}, onTune = {}, showControls = false,
            )
        }
        return
    }

    // Play order: indices into state.items. Identity unless shuffling.
    val order = remember { mutableStateListOf<Int>().apply { addAll(state.items.indices) } }
    val pager = rememberPagerState(initialPage = startIndex.coerceIn(0, order.lastIndex)) { order.size }
    val items by rememberUpdatedState(state.items)
    val shuffle by rememberUpdatedState(settings.shuffle)

    // Append newly loaded items, shuffled as a block when shuffling.
    LaunchedEffect(state.items.size) {
        val n = items.size
        when {
            order.size < n -> order.addAll((order.size until n).toMutableList().also { if (shuffle) it.shuffle() })
            order.size > n -> { order.clear(); order.addAll(items.indices) } // feed was refreshed
        }
    }
    // Shuffle (or un-shuffle) everything after the current clip.
    LaunchedEffect(settings.shuffle) {
        val head = order.take(pager.currentPage + 1)
        val seen = head.toHashSet()
        val rest = items.indices.filterNot { it in seen }.let { if (settings.shuffle) it.shuffled() else it }
        if (head + rest != order.toList()) {
            order.clear()
            order.addAll(head + rest)
        }
    }

    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.distinctUntilChanged().collect { page ->
            controller.onVisible(page)
            if (order.isNotEmpty()) c.stats.clipViewed()
            userPaused = false
        }
    }

    // Download completions while the viewer is open.
    LaunchedEffect(Unit) {
        c.downloads.finished.collect { item ->
            when (item.status) {
                DownloadStatus.DONE -> notify("Saved to Downloads/${DownloadRepository.FOLDER}", "Play") {
                    item.localUri?.let(nav::local)
                }
                DownloadStatus.FAILED -> notify("Download failed", "Retry") { c.downloads.retry(item.record) }
                else -> Unit
            }
        }
    }

    /** Scrolls to the next clip. False when there is none yet (or a sheet is open). */
    val advance: () -> Boolean = advance@{
        if (sheet != null) return@advance false
        val next = pager.currentPage + 1
        if (next >= pager.pageCount) {
            controller.loadMore()
            return@advance false
        }
        scope.launch { pager.animateScrollToPage(next, animationSpec = tween(450)) }
        true
    }

    val needsLegacyPermission = Build.VERSION.SDK_INT <= Build.VERSION_CODES.P
    var pending by remember { mutableStateOf<Pair<Gif, Boolean>?>(null) }
    fun startDownload(gif: Gif, hd: Boolean) {
        val granted = !needsLegacyPermission || ContextCompat.checkSelfPermission(
            context, Manifest.permission.WRITE_EXTERNAL_STORAGE,
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            pending = gif to hd
            return
        }
        if (c.downloads.enqueue(gif, hd)) {
            c.stats.downloaded()
            notify("Saving ${if (hd) "HD" else "SD"} to Downloads/${DownloadRepository.FOLDER}…")
        } else {
            notify("This post has no downloadable file")
        }
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        val p = pending
        pending = null
        if (ok && p != null) startDownload(p.first, p.second)
        else if (!ok) notify("Storage permission is needed to save on this Android version")
    }
    LaunchedEffect(pending) { if (pending != null) permissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE) }

    fun onSave(gif: Gif) {
        val item = downloadItems.firstOrNull { it.record.gifId == gif.id }
        when {
            item?.status == DownloadStatus.DONE ->
                notify("Already saved in Downloads/${DownloadRepository.FOLDER}", "Play") { item.localUri?.let(nav::local) }
            item?.active == true -> notify("Downloading… ${(item.progress * 100).toInt()}%")
            settings.askDownloadQuality -> sheet = ViewerSheet.Download(gif)
            else -> startDownload(gif, settings.hdDownloads)
        }
    }

    fun toggleLike(gif: Gif, onlyLike: Boolean = false) {
        if (session == null) {
            notify("Sign in to like clips", "Sign in", nav::login)
            return
        }
        val now = if (onlyLike) true else liked[gif.id] != true
        if (onlyLike && liked[gif.id] == true) return
        liked[gif.id] = now
        scope.launch {
            runCatching { if (now) c.api.like(gif.id, key.apiSource) else c.api.unlike(gif.id) }
                .onSuccess { if (now) c.stats.liked() }
                .onFailure {
                    liked[gif.id] = !now
                    notify("Couldn't update like: ${it.message ?: it.javaClass.simpleName}")
                }
        }
    }

    fun share(gif: Gif) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, gif.pageUrl)
        context.startActivity(Intent.createChooser(send, "Share"))
    }

    val playing = inForeground && !userPaused

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        VerticalPager(
            state = pager,
            beyondViewportPageCount = 1,
            key = { page -> order.getOrNull(page)?.let { items.getOrNull(it)?.id } ?: "page-$page" },
            modifier = Modifier.fillMaxSize(),
        ) { page ->
            val gif = order.getOrNull(page)?.let { items.getOrNull(it) } ?: return@VerticalPager
            val active = page == pager.settledPage
            var player by remember { mutableStateOf<ExoPlayer?>(null) }
            var heartAt by remember { mutableStateOf<Offset?>(null) }
            Box(Modifier.fillMaxSize()) {
            ClipPage(
                gif = gif,
                active = active,
                playing = playing,
                pool = pool,
                playback = c.playback,
                hd = settings.hdPlayback,
                muted = muted,
                speed = settings.playbackSpeed,
                mode = settings.playMode,
                rule = settings.advanceRule,
                onPlayer = { player = it },
                onFinished = advance,
                onTap = { userPaused = !userPaused },
                onDoubleTap = { at ->
                    heartAt = at
                    toggleLike(gif, onlyLike = true)
                },
                onLongPress = { controlsVisible = !controlsVisible },
            )
            HeartBurst(heartAt) { heartAt = null }
            AnimatedVisibility(visible = active && userPaused, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.Center)) {
                Icon(
                    Icons.Filled.PlayArrow, "Paused", tint = Color.White.copy(alpha = 0.9f),
                    modifier = Modifier.size(84.dp).background(Color.Black.copy(alpha = 0.35f), CircleShape).padding(12.dp),
                )
            }
            AnimatedVisibility(visible = controlsVisible, enter = fadeIn(), exit = fadeOut()) {
                ClipOverlay(
                    gif = gif,
                    creator = gif.userName?.let { state.creators[it.lowercase()] },
                    player = if (active) player else null,
                    muted = muted,
                    liked = liked[gif.id] == true,
                    download = downloadItems.firstOrNull { it.record.gifId == gif.id },
                    onMute = { muted = !muted },
                    onLike = { toggleLike(gif) },
                    onSave = { onSave(gif) },
                    onShare = { share(gif) },
                    onInfo = { sheet = ViewerSheet.Info(gif) },
                    onCreator = { gif.userName?.let(nav::creator) },
                )
            }
            }
        }

        ViewerTopBar(
            visible = controlsVisible,
            mode = settings.playMode,
            shuffle = settings.shuffle,
            onBack = { nav.back() },
            onMode = {
                val next = if (settings.playMode == PlayMode.LOOP) PlayMode.AUTO else PlayMode.LOOP
                scope.launch { c.settings.setPlayMode(next) }
                notify(
                    if (next == PlayMode.AUTO) "Autoplay: next clip after ${settings.advanceRule.label}"
                    else "Loop: clips repeat until you swipe",
                )
            },
            onShuffle = {
                scope.launch { c.settings.setShuffle(!settings.shuffle) }
                notify(if (!settings.shuffle) "Shuffle on" else "Shuffle off")
            },
            onTune = { sheet = ViewerSheet.Playback },
        )

        if (state.loading && pager.currentPage >= pager.pageCount - 1) {
            CircularProgressIndicator(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 48.dp))
        }
        SnackbarHost(
            snackbar,
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 40.dp, start = 8.dp, end = 72.dp),
        )
    }

    when (val s = sheet) {
        is ViewerSheet.Info -> InfoSheet(
            gif = s.gif,
            creator = s.gif.userName?.let { state.creators[it.lowercase()] },
            onDismiss = { sheet = null },
            onCreator = { sheet = null; s.gif.userName?.let(nav::creator) },
            onTag = { sheet = null; nav.tag(it) },
            onNiche = { sheet = null; nav.niche(it) },
            onShare = { share(s.gif) },
            onCopy = {
                context.getSystemService(ClipboardManager::class.java)
                    ?.setPrimaryClip(ClipData.newPlainText("RedGIFs link", s.gif.pageUrl))
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) notify("Link copied")
            },
        )
        ViewerSheet.Playback -> PlaybackSheet(
            settings = settings,
            onDismiss = { sheet = null },
            onMode = { scope.launch { c.settings.setPlayMode(it) } },
            onRule = { scope.launch { c.settings.setAdvanceRule(it) } },
            onShuffle = { scope.launch { c.settings.setShuffle(it) } },
            onSpeed = { scope.launch { c.settings.setPlaybackSpeed(it) } },
            onHd = { scope.launch { c.settings.setHdPlayback(it) } },
        )
        is ViewerSheet.Download -> DownloadSheet(
            gif = s.gif,
            preferHd = settings.hdDownloads,
            loadOptions = { c.downloads.options(s.gif) },
            onDismiss = { sheet = null },
            onPick = { hd, remember ->
                sheet = null
                if (remember) scope.launch {
                    c.settings.setHdDownloads(hd)
                    c.settings.setAskDownloadQuality(false)
                }
                startDownload(s.gif, hd)
            },
        )
        null -> Unit
    }
}

/** One page: thumbnail placeholder, the video surface, and its own player. */
@OptIn(UnstableApi::class)
@Composable
private fun ClipPage(
    gif: Gif,
    active: Boolean,
    playing: Boolean,
    pool: PlayerPool,
    playback: PlaybackFactory,
    hd: Boolean,
    muted: Boolean,
    speed: Float,
    mode: PlayMode,
    rule: AdvanceRule,
    onPlayer: (ExoPlayer?) -> Unit,
    onFinished: () -> Boolean,
    onTap: () -> Unit,
    onDoubleTap: (Offset) -> Unit,
    onLongPress: () -> Unit,
) {
    val tap by rememberUpdatedState(onTap)
    val doubleTap by rememberUpdatedState(onDoubleTap)
    val longPress by rememberUpdatedState(onLongPress)
    val finished by rememberUpdatedState(onFinished)
    val stats = rememberContainer().stats
    var firstFrame by remember(gif.id) { mutableStateOf(false) }

    val player: ExoPlayer? = if (gif.isImage) null else remember(gif.id) { pool.acquire() }
    DisposableEffect(player) {
        onPlayer(player)
        onDispose {
            onPlayer(null)
            player?.let(pool::recycle)
        }
    }

    if (player != null) {
        var attempt by remember(gif.id) { mutableIntStateOf(0) }
        LaunchedEffect(gif.id, attempt, hd) {
            val item = playback.mediaItem(gif, hd, attempt) ?: return@LaunchedEffect
            player.setMediaItem(item)
            player.prepare()
        }
        DisposableEffect(player) {
            val l = object : Player.Listener {
                override fun onPlayerError(error: PlaybackException) {
                    attempt++ // next source: other quality, then HLS
                }
                override fun onRenderedFirstFrame() {
                    firstFrame = true
                }
                override fun onPositionDiscontinuity(
                    oldPosition: Player.PositionInfo,
                    newPosition: Player.PositionInfo,
                    reason: Int,
                ) {
                    if (reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION) stats.looped()
                }
            }
            player.addListener(l)
            onDispose { player.removeListener(l) }
        }
        LaunchedEffect(active, playing) {
            if (!active && player.currentPosition > 0) player.seekTo(0)
            player.playWhenReady = active && playing
        }
        // Watch time: wall-clock time this clip is actually playing on screen.
        LaunchedEffect(player, active) {
            if (!active) return@LaunchedEffect
            var last = android.os.SystemClock.elapsedRealtime()
            try {
                while (true) {
                    delay(1_000)
                    val now = android.os.SystemClock.elapsedRealtime()
                    if (player.isPlaying) stats.watched(gif, now - last)
                    last = now
                }
            } finally {
                val now = android.os.SystemClock.elapsedRealtime()
                if (player.isPlaying) stats.watched(gif, (now - last).coerceAtMost(1_000))
            }
        }
        LaunchedEffect(muted) { player.volume = if (muted) 0f else 1f }
        LaunchedEffect(speed) { player.setPlaybackSpeed(speed) }

        // Autoplay: repeat until the last required play, then let it end and move on.
        DisposableEffect(player, active, mode, rule) {
            if (!active || mode != PlayMode.AUTO) {
                player.repeatMode = Player.REPEAT_MODE_ONE
                return@DisposableEffect onDispose { }
            }
            val needed = rule.playsFor(gif.duration)
            var plays = 0
            fun applyRepeat() {
                player.repeatMode = if (plays + 1 >= needed) Player.REPEAT_MODE_OFF else Player.REPEAT_MODE_ONE
            }
            applyRepeat()
            val l = object : Player.Listener {
                override fun onPositionDiscontinuity(
                    oldPosition: Player.PositionInfo,
                    newPosition: Player.PositionInfo,
                    reason: Int,
                ) {
                    if (reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION) {
                        plays++
                        applyRepeat()
                    }
                }
                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_ENDED && !finished()) {
                        // Nowhere to go yet (end of feed, or a sheet is open): play again.
                        player.seekTo(0)
                    }
                }
            }
            player.addListener(l)
            onDispose {
                player.removeListener(l)
                player.repeatMode = Player.REPEAT_MODE_ONE
            }
        }
    } else if (active && playing && mode == PlayMode.AUTO) {
        // Still images stay up for a while, then move on.
        LaunchedEffect(gif.id, rule) {
            delay(rule.imageSeconds * 1000L)
            while (!finished()) delay(2_000)
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(parseColor(gif.avgColor) ?: Color.Black)
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { tap() },
                    onDoubleTap = { doubleTap(it) },
                    onLongPress = { longPress() },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        if (gif.isImage || !firstFrame) {
            AsyncImage(
                // The grid already cached the thumbnail, so it appears instantly.
                model = if (gif.isImage) gif.urls.hd ?: gif.urls.poster else gif.urls.thumbnail ?: gif.urls.poster,
                contentDescription = gif.description,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (player != null) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                        setKeepContentOnPlayerReset(true)
                        setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                        this.player = player
                    }
                },
                update = { if (it.player !== player) it.player = player },
                onRelease = { it.player = null },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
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
