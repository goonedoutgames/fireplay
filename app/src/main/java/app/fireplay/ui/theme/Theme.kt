package app.fireplay.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// Palette taken from the FirePlay logo: a plum-black tile and a flame running
// gold -> orange -> red -> magenta.
val Gold = Color(0xFFFFC21A)
val Flame = Color(0xFFFF7A1A)
val Ember = Color(0xFFFF3B4E)
val Magenta = Color(0xFFFF2D8A)

private val Night = Color(0xFF0B0510)
private val Plum = Color(0xFF1B0A1A)

/** The logo's flame, bottom (gold) to top (magenta). */
val FlameGradient: Brush = Brush.linearGradient(listOf(Gold, Flame, Ember, Magenta))
val FlameGradientHorizontal: Brush = Brush.horizontalGradient(listOf(Flame, Ember, Magenta))

private val Scheme = darkColorScheme(
    primary = Ember,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF5A1022),
    onPrimaryContainer = Color(0xFFFFD9DE),
    secondary = Flame,
    onSecondary = Color(0xFF2A1100),
    secondaryContainer = Color(0xFF3D1631),
    onSecondaryContainer = Color(0xFFFFD7EC),
    tertiary = Gold,
    onTertiary = Color(0xFF2A1E00),
    background = Night,
    onBackground = Color(0xFFF4E9F0),
    surface = Night,
    onSurface = Color(0xFFF4E9F0),
    surfaceVariant = Color(0xFF2A1A2C),
    onSurfaceVariant = Color(0xFFD3BFCF),
    surfaceContainerLowest = Color(0xFF07030A),
    surfaceContainerLow = Color(0xFF120914),
    surfaceContainer = Plum,
    surfaceContainerHigh = Color(0xFF261426),
    surfaceContainerHighest = Color(0xFF311C31),
    outline = Color(0xFF6F5670),
    outlineVariant = Color(0xFF3A2839),
    error = Color(0xFFFF6B6B),
)

@Composable
fun FirePlayTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Scheme, content = content)
}
