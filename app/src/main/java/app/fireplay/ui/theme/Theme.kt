package app.fireplay.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Ember = Color(0xFFFF4D2E)
val Flame = Color(0xFFFFB547)
private val Coal = Color(0xFF0E0909)
private val Ash = Color(0xFF1C1414)
private val Smoke = Color(0xFF2A2020)

private val Scheme = darkColorScheme(
    primary = Ember,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF5C1A0F),
    onPrimaryContainer = Color(0xFFFFDAD3),
    secondary = Flame,
    onSecondary = Color(0xFF2A1700),
    secondaryContainer = Color(0xFF4A3000),
    onSecondaryContainer = Color(0xFFFFDDB3),
    background = Coal,
    onBackground = Color(0xFFF1E6E4),
    surface = Coal,
    onSurface = Color(0xFFF1E6E4),
    surfaceVariant = Smoke,
    onSurfaceVariant = Color(0xFFD8C2BE),
    surfaceContainer = Ash,
    surfaceContainerHigh = Smoke,
    surfaceContainerLow = Color(0xFF160F0F),
    outline = Color(0xFF6E5A57),
)

@Composable
fun FirePlayTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Scheme, content = content)
}
