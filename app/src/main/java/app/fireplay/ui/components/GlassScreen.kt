package app.fireplay.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.union
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.layerBackdrop

/** Space at the bottom of a screen covered by the floating tab bar and system bars. */
val LocalBottomInset = compositionLocalOf { 0.dp }

/**
 * A screen whose [content] scrolls underneath a floating title and glass buttons.
 * [content] must apply the padding it is given. [below] is a row under the title
 * (tabs, sort chips); [overlay] holds other floating controls.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun GlassScreen(
    title: @Composable () -> Unit,
    onBack: (() -> Unit)? = null,
    backIcon: ImageVector = Icons.AutoMirrored.Filled.ArrowBack,
    actions: @Composable RowScope.() -> Unit = {},
    below: (@Composable () -> Unit)? = null,
    overlay: @Composable BoxScope.() -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    val night = MaterialTheme.colorScheme.background
    val backdrop = rememberGlassBackdrop(night)
    // "Ignoring visibility": the viewer hides the system bars, and a title that moves
    // when they come back reads as a flicker on the way out.
    val insets = WindowInsets.statusBarsIgnoringVisibility.union(WindowInsets.displayCutout)
    val belowHeight: Dp = if (below != null) 52.dp else 0.dp
    val top = insets.asPaddingValues().calculateTopPadding() + TopAppBarDefaults.TopAppBarExpandedHeight + belowHeight

    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().layerBackdrop(backdrop)) {
            CompositionLocalProvider(LocalGlassBackdrop provides null) {
                content(PaddingValues(top = top, bottom = LocalBottomInset.current))
            }
        }
        Box(
            Modifier.fillMaxWidth().height(top + 20.dp)
                .background(Brush.verticalGradient(0f to night.copy(alpha = 0.94f), 0.65f to night.copy(alpha = 0.7f), 1f to Color.Transparent)),
        )
        CompositionLocalProvider(LocalGlassBackdrop provides backdrop) {
            Column(Modifier.fillMaxWidth()) {
                TopAppBar(
                    title = title,
                    navigationIcon = {
                        if (onBack != null) GlassIconButton(onClick = onBack) { Icon(backIcon, "Back") }
                    },
                    actions = actions,
                    windowInsets = insets,
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        scrolledContainerColor = Color.Transparent,
                    ),
                )
                if (below != null) {
                    Box(Modifier.fillMaxWidth().height(belowHeight), contentAlignment = Alignment.CenterStart) { below() }
                }
            }
            overlay()
        }
    }
}
