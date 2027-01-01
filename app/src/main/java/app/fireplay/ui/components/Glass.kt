package app.fireplay.ui.components

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import app.fireplay.ui.theme.Ember
import app.fireplay.ui.theme.Flame
import app.fireplay.ui.theme.Magenta
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens

/**
 * "Liquid glass": controls that blur and refract whatever is behind them, drawn
 * by the Backdrop library (io.github.kyant0:backdrop).
 *
 * A screen marks its content with [layerBackdrop]; anything drawn over it with
 * [glass] samples that content. Android 13+ bends it at the edges like a lens,
 * Android 12 blurs it, and older versions, or glass with nothing behind it to
 * sample, get a translucent tint with the same lit rim.
 *
 * A glass element must never sit inside the content it samples.
 */
val LocalGlassBackdrop = compositionLocalOf<LayerBackdrop?> { null }

/** A backdrop whose transparent areas read as [background]. Pair with [layerBackdrop]. */
@Composable
fun rememberGlassBackdrop(background: Color): LayerBackdrop {
    val draw = remember(background) {
        val block: ContentDrawScope.() -> Unit = {
            drawRect(background)
            drawContent()
        }
        block
    }
    return rememberLayerBackdrop(onDraw = draw)
}

/** The default, see-through tint. */
val GlassTint: Brush = SolidColor(Color.Black.copy(alpha = 0.18f))
/** For the one main action on a screen. */
val GlassFlame: Brush =
    Brush.linearGradient(listOf(Flame.copy(alpha = 0.78f), Ember.copy(alpha = 0.78f), Magenta.copy(alpha = 0.78f)))

/** Draws this element as a piece of glass. [radius] defaults to a capsule or circle. */
@Composable
fun Modifier.glass(
    radius: Dp = Dp.Infinity,
    tint: Brush = GlassTint,
    blur: Dp = 0.dp,
    interactionSource: InteractionSource? = null,
): Modifier {
    val backdrop = LocalGlassBackdrop.current
    val shape = if (radius == Dp.Infinity) RoundedCornerShape(50) else RoundedCornerShape(radius)
    // Read while drawing: the library does not redraw when only the tint passed to it
    // changes, which left deselected chips looking selected.
    val currentTint by rememberUpdatedState(tint)
    val haptics = LocalHapticFeedback.current
    // Glass swells and lights up under the finger, then wobbles back. A quick tap still
    // plays the whole swell, and a completed click ticks.
    val pressAnim = remember { Animatable(0f) }
    if (interactionSource != null) {
        LaunchedEffect(interactionSource) {
            interactionSource.interactions.collectLatest {
                when (it) {
                    is PressInteraction.Press -> pressAnim.animateTo(1f, tween(90))
                    is PressInteraction.Release -> {
                        haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                        pressAnim.animateTo(1f, tween(90))
                        pressAnim.animateTo(0f, GlassRelease)
                    }
                    is PressInteraction.Cancel -> pressAnim.animateTo(0f, GlassRelease)
                }
            }
        }
    }
    val scale: GraphicsLayerScope.() -> Unit = remember {
        {
            scaleX = 1f + 0.14f * pressAnim.value
            scaleY = 1f + 0.14f * pressAnim.value
        }
    }
    if (backdrop == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
        return graphicsLayer(scale).clip(shape).drawBehind {
            drawRect(Color.White.copy(alpha = 0.09f))
            drawSheen(currentTint, pressAnim.value)
            drawRim(radius)
        }
    }
    return drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        effects = {
            if (blur > 0.dp) blur(blur.toPx())
            // Clear in the middle, bending hard towards the rim like a drop of water.
            val edge = minOf(20.dp.toPx(), size.minDimension * 0.36f)
            lens(edge, minOf(84.dp.toPx(), size.minDimension * 1.35f), depthEffect = true, chromaticAberration = true)
        },
        // Per-button blurred highlights and shadows cost frames over video; drawRim stands in.
        highlight = null,
        shadow = null,
        layerBlock = scale,
        onDrawSurface = {
            drawSheen(currentTint, pressAnim.value)
            drawRim(radius)
        },
    ).clip(shape)
}

private val GlassRelease = spring<Float>(dampingRatio = 0.35f, stiffness = Spring.StiffnessMediumLow)

private fun DrawScope.cornerPx(radius: Dp): Float =
    if (radius == Dp.Infinity) size.minDimension / 2 else minOf(radius.toPx(), size.minDimension / 2)

private fun DrawScope.drawSheen(tint: Brush, press: Float) {
    drawRect(tint)
    drawRect(
        Brush.verticalGradient(
            0f to Color.White.copy(alpha = 0.07f),
            0.4f to Color.Transparent,
            0.75f to Color.Transparent,
            1f to Color.White.copy(alpha = 0.06f),
        ),
    )
    if (press > 0.01f) {
        drawRect(
            Brush.radialGradient(
                0f to Color.White.copy(alpha = (0.5f * press).coerceIn(0f, 1f)),
                1f to Color.White.copy(alpha = (0.16f * press).coerceIn(0f, 1f)),
                radius = size.maxDimension / 2,
            ),
        )
    }
}

/** The lit edge: bright at the top left, dimmer at the bottom right. */
private fun DrawScope.drawRim(radius: Dp) {
    val w = 1.dp.toPx()
    drawRoundRect(
        brush = Brush.linearGradient(
            0f to Color.White.copy(alpha = 0.75f),
            0.35f to Color.White.copy(alpha = 0.12f),
            0.65f to Color.White.copy(alpha = 0.08f),
            1f to Color.White.copy(alpha = 0.40f),
            start = Offset.Zero,
            end = Offset(size.width, size.height),
        ),
        topLeft = Offset(w / 2, w / 2),
        size = Size(size.width - w, size.height - w),
        cornerRadius = CornerRadius(cornerPx(radius) - w / 2),
        style = Stroke(w),
    )
}

/** A capsule glass button. [prominent] fills it with the flame tint, for a screen's main action. */
@Composable
fun GlassButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    prominent: Boolean = false,
    enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
    content: @Composable RowScope.() -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    Row(
        modifier
            .alpha(if (enabled) 1f else 0.4f)
            .glass(tint = if (prominent) GlassFlame else GlassTint, interactionSource = source)
            .clickable(source, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .defaultMinSize(minWidth = 48.dp, minHeight = 40.dp)
            .padding(contentPadding),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CompositionLocalProvider(LocalContentColor provides Color.White) {
            ProvideTextStyle(MaterialTheme.typography.labelLarge) { content() }
        }
    }
}

/** A round glass button for one icon. */
@Composable
fun GlassIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 42.dp,
    tint: Brush = GlassTint,
    content: @Composable () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    Box(
        modifier
            .padding(horizontal = 4.dp)
            .size(size)
            .glass(tint = tint, interactionSource = source)
            .clickable(source, indication = null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides Color.White) { content() }
    }
}

/** A small selectable glass capsule. */
@Composable
fun GlassChip(selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, label: @Composable () -> Unit) {
    GlassButton(
        onClick = onClick,
        modifier = modifier,
        prominent = selected,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
    ) { label() }
}
