package app.fireplay.ui.screens

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import android.content.Context
import android.view.LayoutInflater
import android.widget.FrameLayout
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.key
import com.kyant.backdrop.backdrops.LayerBackdrop
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList
import app.fireplay.R
import app.fireplay.ui.components.GlassButton
import app.fireplay.ui.components.LocalGlassBackdrop
import app.fireplay.ui.components.glass
import app.fireplay.ui.components.rememberGlassBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.Tracks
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

    var muted by rememberSaveable { mutableStateOf(settings.startMuted) }
    var userPaused by remember { mutableStateOf(false) }
    var controlsVisible by remember { mutableStateOf(true) }
    var sheet by remember { mutableStateOf<ViewerSheet?>(null) }
    val liked = c.pages.liked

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
                state.needsLogin -> GlassButton(onClick = nav::login, prominent = true) { Text("Sign in to view") }
                state.error != null -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(state.error ?: "", color = Color.White)
                    Spacer(Modifier.height(12.dp))
                    GlassButton(onClick = controller::retry) { Text("Retry") }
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

    // The queue: gif ids in play order. Saved, along with the clip being watched, so
    // coming back from a profile or tag returns to the same clip in the same shuffle.
    val order = rememberSaveable(saver = IdListSaver) { state.items.map { it.id }.toMutableStateList() }
    var currentId by rememberSaveable { mutableStateOf<String?>(null) }
    var shuffled by rememberSaveable { mutableStateOf(false) }

    val items by rememberUpdatedState(state.items)
    val shuffle by rememberUpdatedState(settings.shuffle)
    val byId by remember { derivedStateOf { items.associateBy { it.id } } }
    // Ids with no clip are blocked ones; they keep their place in case they are unblocked.
    val queue by remember { derivedStateOf { order.filter { it in byId }.ifEmpty { items.map { it.id } } } }
    val pager = remember {
        val start = currentId?.let { id ->
            // If that clip has since been blocked, carry on from the one after it.
            order.dropWhile { it != id }.firstOrNull { it in byId }?.let(queue::indexOf)
        } ?: startIndex
        PagerState(currentPage = start.coerceIn(0, queue.lastIndex.coerceAtLeast(0))) { queue.size }
    }

    // Append newly loaded clips, shuffled as a block when shuffling.
    LaunchedEffect(state.items) {
        if (order.none { it in byId }) order.clear() // the feed was refreshed
        val known = order.toHashSet()
        val fresh = items.map { it.id }.filterNot { it in known }
        order.addAll(if (shuffle && known.isNotEmpty()) fresh.shuffled() else fresh)
    }
    // Shuffle (or un-shuffle) everything after the current clip, only when the setting changes.
    LaunchedEffect(settings.shuffle) {
        if (shuffled == settings.shuffle) return@LaunchedEffect
        shuffled = settings.shuffle
        val head = queue.take(pager.currentPage + 1)
        val played = head.toHashSet()
        val rest = items.map { it.id }.filterNot { it in played }.let { if (settings.shuffle) it.shuffled() else it }
        order.clear()
        order.addAll(head + rest)
    }

    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage to queue.getOrNull(pager.settledPage) }.distinctUntilChanged().collect { (page, id) ->
            controller.onVisible(page)
            if (id != null && id != currentId) {
                currentId = id
                c.stats.clipViewed()
                userPaused = false
            }
        }
    }

    fun block(what: String, block: () -> Unit, undo: () -> Unit) {
        sheet = null
        block()
        notify("Blocked $what", "Undo", undo)
    }

    // Download completions while the viewer is open.
    LaunchedEffect(Unit) {
        c.downloads.finished.collect { item ->
            when (item.status) {
                DownloadStatus.DONE -> notify(
                    "Saved to Downloads/${DownloadRepository.FOLDER}" +
                        if (c.pages.sound[item.record.gifId] == false) " (this clip has no sound)" else "",
                    "Play",
                ) {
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

    fun hasSound(gif: Gif) = c.pages.sound[gif.id] ?: gif.hasAudio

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
            val note = if (!gif.isImage && !hasSound(gif)) " (this clip has no sound)" else ""
            notify("Saving ${if (hd) "HD" else "SD"} to Downloads/${DownloadRepository.FOLDER}…$note")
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
        // The top bar samples the current video only. Sampling the whole pager would redraw
        // every rail button's lens again inside each top bar button.
        var topBackdrop by remember { mutableStateOf<LayerBackdrop?>(null) }
        VerticalPager(
            state = pager,
            beyondViewportPageCount = 1,
            key = { page -> queue.getOrNull(page) ?: "page-$page" },
            modifier = Modifier.fillMaxSize(),
        ) { page ->
            val gif = queue.getOrNull(page)?.let { byId[it] } ?: return@VerticalPager
            val clipBackdrop = rememberGlassBackdrop(Color.Black)
            val active = page == pager.settledPage
            if (active) SideEffect { topBackdrop = clipBackdrop }
            var player by remember { mutableStateOf<ExoPlayer?>(null) }
            val wantHd = c.pages.quality[gif.id] ?: settings.hdPlayback
            var streamingHd by remember { mutableStateOf<Boolean?>(null) }
            var heartAt by remember { mutableStateOf<Offset?>(null) }
            Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().layerBackdrop(clipBackdrop)) {
            ClipPage(
                gif = gif,
                active = active,
                playing = playing,
                pool = pool,
                playback = c.playback,
                hd = wantHd,
                onQuality = { streamingHd = it },
                onSound = { c.pages.sound[gif.id] = it },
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
            }
            CompositionLocalProvider(LocalGlassBackdrop provides clipBackdrop) {
            HeartBurst(heartAt) { heartAt = null }
            AnimatedVisibility(visible = active && userPaused, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.Center)) {
                Icon(
                    Icons.Filled.PlayArrow, "Paused", tint = Color.White.copy(alpha = 0.9f),
                    modifier = Modifier.size(84.dp).glass().padding(16.dp),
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
                    hd = streamingHd ?: wantHd,
                    onQuality = {
                        val next = !(streamingHd ?: wantHd)
                        when {
                            gif.urls.hd == null || gif.urls.sd == null || gif.urls.hd == gif.urls.sd ->
                                notify("This clip only comes in one quality")
                            // Already asked for, but the server fell back to the other one.
                            next == wantHd -> notify("${if (next) "HD" else "SD"} isn't available for this clip right now")
                            else -> c.pages.quality[gif.id] = next
                        }
                    },
                    hasSound = hasSound(gif),
                    onMute = { if (hasSound(gif)) muted = !muted else notify("This clip has no sound") },
                    onLike = { toggleLike(gif) },
                    onSave = { onSave(gif) },
                    onShare = { share(gif) },
                    onInfo = { sheet = ViewerSheet.Info(gif) },
                    onCreator = { gif.userName?.let(nav::creator) },
                )
            }
            }
            }
        }

        // Keyed: the glass has to be built anew once it has something to sample.
        key(topBackdrop == null) {
        CompositionLocalProvider(LocalGlassBackdrop provides topBackdrop) {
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
        }
        }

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
            hasSound = hasSound(s.gif),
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
            onBlockCreator = {
                s.gif.userName?.let { u -> block("@$u", { c.blocks.blockCreator(u) }, { c.blocks.unblockCreator(u) }) }
            },
            onBlockTag = { t -> block("#$t", { c.blocks.blockTag(t) }, { c.blocks.unblockTag(t) }) },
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
    onQuality: (Boolean) -> Unit,
    onSound: (Boolean) -> Unit,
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
        var attempt by remember(gif.id, hd) { mutableIntStateOf(0) }
        var loaded by remember(gif.id) { mutableStateOf(false) }
        LaunchedEffect(gif.id, attempt, hd) {
            val item = playback.mediaItem(gif, hd, attempt) ?: return@LaunchedEffect
            // Switching quality carries on from the same moment.
            player.setMediaItem(item, if (loaded) player.currentPosition else 0L)
            loaded = true
            onQuality(playback.isHd(gif, hd, item))
            player.prepare()
        }
        DisposableEffect(player, hd) {
            val l = object : Player.Listener {
                override fun onPlayerError(error: PlaybackException) {
                    attempt++ // next source: other quality, then HLS
                }
                override fun onTracksChanged(tracks: Tracks) {
                    if (!tracks.isEmpty) onSound(tracks.containsType(C.TRACK_TYPE_AUDIO))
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
                    texturePlayerView(ctx).apply {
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

/** A [PlayerView] that can fade with transitions and show through glass. */
fun texturePlayerView(context: Context): PlayerView =
    LayoutInflater.from(context).inflate(R.layout.player_texture, FrameLayout(context), false) as PlayerView

private val IdListSaver = listSaver<SnapshotStateList<String>, String>(
    save = { it.toList() },
    restore = { it.toMutableStateList() },
)

/** Hides system bars and keeps the screen on while [on]. */
@Composable
fun ImmersiveMode(on: Boolean) {
    val view = LocalView.current
    // Driven by the route, so the bars return as a back swipe starts, not after it.
    DisposableEffect(view, on) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        if (on) {
            controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller?.hide(WindowInsetsCompat.Type.systemBars())
            view.keepScreenOn = true
        }
        onDispose {
            if (on) {
                controller?.show(WindowInsetsCompat.Type.systemBars())
                view.keepScreenOn = false
            }
        }
    }
}
