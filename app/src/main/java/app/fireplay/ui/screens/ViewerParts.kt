package app.fireplay.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Hd
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Sd
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import app.fireplay.api.Creator
import app.fireplay.api.Gif
import app.fireplay.data.DownloadItem
import app.fireplay.data.DownloadStatus
import app.fireplay.data.PlayMode
import app.fireplay.ui.components.GlassIconButton
import app.fireplay.ui.components.compactCount
import app.fireplay.ui.components.glass
import app.fireplay.ui.components.formatDuration
import app.fireplay.ui.theme.Ember
import app.fireplay.ui.theme.FlameGradient
import app.fireplay.ui.theme.FlameGradientHorizontal
import app.fireplay.ui.theme.Gold
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val textShadow = Shadow(Color.Black.copy(alpha = 0.6f), Offset(0f, 1f), blurRadius = 6f)
private val VerifiedBlue = Color(0xFF4FC3F7)

/** Back, play mode, shuffle and playback settings, over a top scrim. */
@Composable
fun ViewerTopBar(
    visible: Boolean,
    mode: PlayMode,
    shuffle: Boolean,
    onBack: () -> Unit,
    onMode: () -> Unit,
    onShuffle: () -> Unit,
    onTune: () -> Unit,
    showControls: Boolean = true,
) {
    Box(Modifier.fillMaxSize()) {
        AnimatedVisibility(visible, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.TopCenter)) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent)))
                    .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlassIconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White) }
                Spacer(Modifier.weight(1f))
                if (showControls) {
                    ModeChip(mode, onMode)
                    GlassIconButton(onClick = onShuffle) {
                        Icon(
                            Icons.Filled.Shuffle,
                            if (shuffle) "Shuffle on" else "Shuffle off",
                            tint = if (shuffle) Gold else Color.White.copy(alpha = 0.85f),
                        )
                    }
                    GlassIconButton(onClick = onTune) { Icon(Icons.Filled.Tune, "Playback settings", tint = Color.White) }
                }
            }
        }
    }
}

@Composable
private fun ModeChip(mode: PlayMode, onClick: () -> Unit) {
    val auto = mode == PlayMode.AUTO
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .then(
                if (auto) Modifier.background(FlameGradientHorizontal)
                else Modifier.glass(),
            )
            .clickable(onClick = onClick)
            .height(40.dp)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (auto) Icons.AutoMirrored.Filled.PlaylistPlay else Icons.Filled.RepeatOne,
            null, tint = Color.White, modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(mode.label, color = Color.White, style = MaterialTheme.typography.labelLarge)
    }
}

/**
 * Action rail, caption and seek bar for one clip. Ignores the (hidden) system bars, so
 * nothing shifts while they slide away.
 */
@Composable
fun ClipOverlay(
    gif: Gif,
    creator: Creator?,
    player: Player?,
    muted: Boolean,
    hasSound: Boolean,
    liked: Boolean,
    download: DownloadItem?,
    hd: Boolean,
    onQuality: () -> Unit,
    onMute: () -> Unit,
    onLike: () -> Unit,
    onSave: () -> Unit,
    onShare: () -> Unit,
    onInfo: () -> Unit,
    onCreator: () -> Unit,
) {
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(300.dp)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f)))),
        )

        Column(
            Modifier.align(Alignment.BottomEnd).padding(end = 8.dp, bottom = 52.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            CreatorAvatar(creator?.profileImageUrl, onCreator)
            RailButton(
                if (liked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                compactCount(gif.likes + if (liked) 1 else 0),
                tint = if (liked) Ember else Color.White,
                onClick = onLike,
            )
            if (!gif.isImage) {
                RailButton(
                    if (muted || !hasSound) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                    if (!hasSound) "No sound" else if (muted) "Muted" else "Sound",
                    tint = if (hasSound) Color.White else Color.White.copy(alpha = 0.5f),
                    onClick = onMute,
                )
            }
            if (!gif.isImage) {
                RailButton(
                    if (hd) Icons.Filled.Hd else Icons.Filled.Sd,
                    if (hd) "HD" else "SD",
                    tint = if (hd) Ember else Color.White,
                    description = if (hd) "Streaming in HD, switch to SD" else "Streaming in SD, switch to HD",
                    onClick = onQuality,
                )
            }
            DownloadRailButton(download, onSave)
            RailButton(Icons.Filled.Share, "Share", onClick = onShare)
            RailButton(Icons.Outlined.Info, "Info", onClick = onInfo)
        }

        Column(
            Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                
                .padding(start = 14.dp, end = 84.dp, bottom = 40.dp)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onInfo),
        ) {
            gif.userName?.let { name ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "@$name",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleSmall.copy(shadow = textShadow),
                        modifier = Modifier.clickable(onClick = onCreator),
                    )
                    if (gif.verified || creator?.verified == true) {
                        Spacer(Modifier.width(4.dp))
                        Icon(Icons.Filled.Verified, "Verified", tint = VerifiedBlue, modifier = Modifier.size(16.dp))
                    }
                }
            }
            gif.description?.takeIf { it.isNotBlank() }?.let {
                Spacer(Modifier.height(4.dp))
                Text(
                    it,
                    color = Color.White,
                    style = MaterialTheme.typography.bodyMedium.copy(shadow = textShadow),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val meta = listOfNotNull(
                gif.views?.let { "${compactCount(it)} views" },
                formatDuration(gif.duration),
                gif.tags.take(3).joinToString(" ") { "#$it" }.takeIf { it.isNotEmpty() },
            ).joinToString("  ·  ")
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    meta,
                    color = Color.White.copy(alpha = 0.8f),
                    style = MaterialTheme.typography.labelMedium.copy(shadow = textShadow),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Text(
                    "  More",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.labelMedium.copy(shadow = textShadow),
                )
            }
        }

        if (player != null) {
            SeekBar(player, Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp))
        }
    }
}

@Composable
private fun CreatorAvatar(url: String?, onClick: () -> Unit) {
    Box(
        Modifier
            .size(46.dp)
            .clip(CircleShape)
            .border(2.dp, Color.White, CircleShape)
            .background(Color.Black.copy(alpha = 0.3f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (url != null) {
            AsyncImage(url, "Creator", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Icon(Icons.Filled.Person, "Creator", tint = Color.White)
        }
    }
}

@Composable
private fun RailButton(
    icon: ImageVector,
    label: String,
    tint: Color = Color.White,
    description: String = label,
    onClick: () -> Unit,
) {
    // The whole column (icon and label) is the touch target.
    val source = remember { MutableInteractionSource() }
    Column(
        Modifier.clickable(source, indication = null, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(48.dp).glass(interactionSource = source),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, description, tint = tint, modifier = Modifier.size(26.dp))
        }
        Text(
            label,
            color = Color.White,
            style = MaterialTheme.typography.labelSmall.copy(shadow = textShadow),
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

/** Save button that shows download progress, then a check once saved. */
@Composable
private fun DownloadRailButton(item: DownloadItem?, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Column(
        Modifier.clickable(source, indication = null, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(48.dp).glass(interactionSource = source),
            contentAlignment = Alignment.Center,
        ) {
            when {
                item?.active == true -> {
                    if (item.progress > 0f) {
                        CircularProgressIndicator(
                            progress = { item.progress },
                            modifier = Modifier.size(40.dp),
                            color = Gold,
                            trackColor = Color.White.copy(alpha = 0.2f),
                            strokeWidth = 3.dp,
                        )
                    } else {
                        CircularProgressIndicator(Modifier.size(40.dp), color = Gold, strokeWidth = 3.dp)
                    }
                    Icon(Icons.Filled.Download, "Downloading", tint = Color.White, modifier = Modifier.size(20.dp))
                }
                item?.status == DownloadStatus.DONE ->
                    Icon(Icons.Filled.CheckCircle, "Saved", tint = Gold, modifier = Modifier.size(28.dp))
                item?.status == DownloadStatus.FAILED ->
                    Icon(Icons.Filled.ErrorOutline, "Download failed", tint = Ember, modifier = Modifier.size(28.dp))
                else -> Icon(Icons.Filled.Download, "Save", tint = Color.White, modifier = Modifier.size(28.dp))
            }
        }
        Text(
            when {
                item?.active == true -> if (item.progress > 0f) "${(item.progress * 100).roundToInt()}%" else "Queued"
                item?.status == DownloadStatus.DONE -> "Saved"
                item?.status == DownloadStatus.FAILED -> "Failed"
                else -> "Save"
            },
            color = Color.White,
            style = MaterialTheme.typography.labelSmall.copy(shadow = textShadow),
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

/** Thin progress line; tap or drag sideways to seek. Grows and shows times while dragging. */
@Composable
fun SeekBar(player: Player, modifier: Modifier = Modifier) {
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var drag by remember { mutableStateOf<Float?>(null) }
    val dur by rememberUpdatedState(duration)

    LaunchedEffect(player) {
        while (true) {
            position = player.currentPosition
            duration = player.duration.takeIf { it > 0 } ?: 0L
            delay(50)
        }
    }
    val fraction = drag ?: if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
    val track by animateDpAsState(if (drag != null) 6.dp else 3.dp, label = "track")

    Column(modifier.fillMaxWidth().padding(horizontal = 10.dp)) {
        if (drag != null && duration > 0) {
            Text(
                "${formatMs((fraction * duration).toLong())} / ${formatMs(duration)}",
                color = Color.White,
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.titleMedium.copy(shadow = textShadow),
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            )
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(28.dp)
                .pointerInput(player) {
                    detectTapGestures { o ->
                        if (dur > 0) player.seekTo((o.x / size.width * dur).toLong().coerceIn(0, dur))
                    }
                }
                .pointerInput(player) {
                    detectHorizontalDragGestures(
                        onDragStart = { o -> drag = (o.x / size.width).coerceIn(0f, 1f) },
                        onDragEnd = {
                            drag?.let { if (dur > 0) player.seekTo((it * dur).toLong()) }
                            drag = null
                        },
                        onDragCancel = { drag = null },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            drag = (change.position.x / size.width).coerceIn(0f, 1f)
                        },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            val dragging = drag != null
            Canvas(Modifier.fillMaxWidth().height(track)) {
                val r = CornerRadius(size.height / 2)
                drawRoundRect(Color.White.copy(alpha = 0.25f), cornerRadius = r)
                drawRoundRect(FlameGradientHorizontal, size = Size(size.width * fraction, size.height), cornerRadius = r)
                if (dragging) drawCircle(Color.White, radius = size.height * 1.4f, center = Offset(size.width * fraction, size.height / 2))
            }
        }
    }
}

private fun formatMs(ms: Long): String = formatDuration(ms / 1000.0) ?: "0:00"

/** A heart that pops where the user double-tapped. */
@Composable
fun HeartBurst(at: Offset?, onDone: () -> Unit) {
    if (at == null) return
    val scale = remember(at) { Animatable(0.4f) }
    val alpha = remember(at) { Animatable(1f) }
    LaunchedEffect(at) {
        launch { scale.animateTo(1.3f, tween(260)) }
        delay(380)
        alpha.animateTo(0f, tween(320))
        onDone()
    }
    val half = with(LocalDensity.current) { 48.dp.toPx() }
    Box(
        Modifier
            .offset { IntOffset((at.x - half).roundToInt(), (at.y - half).roundToInt()) }
            .size(96.dp)
            .scale(scale.value)
            .graphicsLayer { this.alpha = alpha.value },
    ) {
        Icon(
            Icons.Filled.Favorite, null,
            tint = Color.White,
            modifier = Modifier.fillMaxSize().gradientTint(FlameGradient),
        )
    }
}

/** Paints whatever the element draws with [brush], keeping its shape. */
private fun Modifier.gradientTint(brush: Brush): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            drawRect(brush, blendMode = BlendMode.SrcAtop)
        }
