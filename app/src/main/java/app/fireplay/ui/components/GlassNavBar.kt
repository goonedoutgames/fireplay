package app.fireplay.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class GlassTab(val route: String, val label: String, val icon: ImageVector)

/** Floating glass tab bar. The selected tab sits under a lens that slides between tabs. */
@Composable
fun GlassNavBar(tabs: List<GlassTab>, selected: Int, onSelect: (GlassTab) -> Unit, badge: (GlassTab) -> Int, modifier: Modifier = Modifier) {
    val haptics = LocalHapticFeedback.current
    BoxWithConstraints(
        modifier.padding(horizontal = 16.dp).widthIn(max = 520.dp).fillMaxWidth().height(GlassNavBarHeight)
            .glass(tint = SolidColor(MaterialTheme.colorScheme.background.copy(alpha = 0.34f)), blur = 2.dp),
    ) {
        val w = maxWidth / tabs.size
        val x by animateDpAsState(w * selected.coerceAtLeast(0), spring(dampingRatio = 0.68f, stiffness = 420f), label = "tab")
        Box(Modifier.offset(x = x).width(w).fillMaxHeight().padding(5.dp).clip(CircleShape)
            // Tint only: the bar's own glass already bends what is behind it.
            .background(Color.White.copy(alpha = 0.13f)))
        Row(Modifier.fillMaxSize()) {
            tabs.forEachIndexed { i, tab ->
                val on = i == selected
                val color = if (on) Color.White else Color.White.copy(alpha = 0.92f)
                Column(
                    Modifier.weight(1f).fillMaxHeight().selectable(
                        selected = on, role = Role.Tab, indication = null,
                        interactionSource = remember { MutableInteractionSource() },
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                            onSelect(tab)
                        },
                    ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    val n = badge(tab)
                    BadgedBox(badge = { if (n > 0) Badge { Text("$n") } }) {
                        Icon(tab.icon, null, tint = if (on) MaterialTheme.colorScheme.primary else color)
                    }
                    Text(
                        tab.label, color = color, fontSize = 10.5.sp, lineHeight = 14.sp, maxLines = 1,
                        style = LocalTextStyle.current.copy(shadow = Shadow(Color.Black.copy(alpha = 0.7f), Offset(0f, 1f), 6f)),
                        fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                    )
                }
            }
        }
    }
}

/** Height of the floating tab bar. */
val GlassNavBarHeight = 64.dp
