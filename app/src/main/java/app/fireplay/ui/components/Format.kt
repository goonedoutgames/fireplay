package app.fireplay.ui.components

import kotlin.math.roundToInt

/** 1234 -> "1.2K", 3_400_000 -> "3.4M". */
fun compactCount(n: Long): String = when {
    n >= 1_000_000_000 -> trim(n / 1_000_000_000.0) + "B"
    n >= 1_000_000 -> trim(n / 1_000_000.0) + "M"
    n >= 1_000 -> trim(n / 1_000.0) + "K"
    else -> n.toString()
}

private fun trim(v: Double): String {
    val r = (v * 10).roundToInt() / 10.0
    return if (r % 1.0 == 0.0) r.toInt().toString() else r.toString()
}

/** 75.4 -> "1:15". */
fun formatDuration(seconds: Double?): String? {
    if (seconds == null || seconds <= 0) return null
    val s = seconds.roundToInt()
    return "%d:%02d".format(s / 60, s % 60)
}

/** "#2A1B14" -> Color, or null when missing or malformed. */
fun parseColor(hex: String?): androidx.compose.ui.graphics.Color? {
    if (hex.isNullOrBlank()) return null
    return runCatching { androidx.compose.ui.graphics.Color(android.graphics.Color.parseColor(hex)) }.getOrNull()
}
