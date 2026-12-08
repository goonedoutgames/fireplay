package app.fireplay.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.fireplay.data.Stats
import app.fireplay.data.formatWatchTime
import app.fireplay.ui.Navigator
import app.fireplay.ui.components.compactCount
import app.fireplay.ui.components.rememberContainer
import app.fireplay.ui.theme.FlameGradient
import java.text.DateFormat
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Date
import java.util.Locale

/** Local-only viewing stats for the Account page. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StatsSection(nav: Navigator) {
    val c = rememberContainer()
    val s by c.stats.stats.collectAsState()
    var confirmReset by remember { mutableStateOf(false) }
    val today = LocalDate.now()

    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Headline: total watch time.
        Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                Text("Total watch time", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(formatWatchTime(s.watchMs), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Today ${formatWatchTime(s.watchOn(today))} · This week ${formatWatchTime(s.watchSince(today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))))}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                WeekBars(s, today)
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatTile("Clips watched", compactCount(s.clipsViewed), Modifier.weight(1f))
            StatTile("Loops", compactCount(s.loops), Modifier.weight(1f))
            StatTile("Avg per clip", formatWatchTime(s.averageClipMs), Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatTile("Streak", "${s.currentStreak(today)}d", Modifier.weight(1f), "best ${s.longestStreak()}d")
            StatTile("Longest session", formatWatchTime(s.longestSessionMs), Modifier.weight(1f))
            StatTile("Active days", "${s.activeDays}", Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatTile("Likes", compactCount(s.likes), Modifier.weight(1f))
            StatTile("Downloads", compactCount(s.downloads), Modifier.weight(1f))
            StatTile("Playlist plays", compactCount(s.playlistPlays), Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatTile("Searches", compactCount(s.searches), Modifier.weight(1f))
            StatTile("App opens", compactCount(s.appOpens), Modifier.weight(1f))
            StatTile("Peak hour", peakHour(s) ?: "–", Modifier.weight(1f))
        }

        val topTags = s.topTags(10)
        if (topTags.isNotEmpty()) {
            Text("Most watched tags", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                topTags.forEach { (tag, ms) ->
                    AssistChip(onClick = { nav.tag(tag) }, label = { Text("$tag · ${formatWatchTime(ms)}") })
                }
            }
        }
        val topCreators = s.topCreators(5)
        if (topCreators.isNotEmpty()) {
            Text("Most watched creators", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                topCreators.forEach { (user, ms) ->
                    AssistChip(onClick = { nav.creator(user) }, label = { Text("@$user · ${formatWatchTime(ms)}") })
                }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Kept on this device only, never synced. Since ${DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(s.since))}.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { confirmReset = true }) { Text("Reset") }
        }
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Reset stats?") },
            text = { Text("All watch time, streaks and counters on this device are cleared. This can't be undone.") },
            confirmButton = {
                TextButton(onClick = { c.stats.reset(); confirmReset = false }) {
                    Text("Reset", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier = Modifier, sub: String? = null) {
    Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = modifier) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            sub?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1) }
        }
    }
}

/** Watch time for the last seven days, today on the right. */
@Composable
private fun WeekBars(s: Stats, today: LocalDate) {
    val days = (6 downTo 0).map { today.minusDays(it.toLong()) }
    val values = days.map { s.watchOn(it) }
    val max = values.max().coerceAtLeast(1)
    Row(Modifier.fillMaxWidth().height(72.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        days.zip(values).forEach { (day, ms) ->
            Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                    val fraction = (ms.toFloat() / max).coerceIn(0f, 1f)
                    Box(
                        Modifier.fillMaxWidth().fillMaxHeight(if (ms > 0) fraction.coerceAtLeast(0.04f) else 0.02f)
                            .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                            .then(
                                if (ms > 0) Modifier.background(FlameGradient)
                                else Modifier.background(MaterialTheme.colorScheme.outlineVariant),
                            ),
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    day.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (day == today) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    Spacer(Modifier.width(0.dp))
}

private fun peakHour(s: Stats): String? {
    val hour = s.hourly.indices.maxByOrNull { s.hourly[it] } ?: return null
    if (s.hourly[hour] == 0L) return null
    val h12 = if (hour % 12 == 0) 12 else hour % 12
    return "$h12${if (hour < 12) "am" else "pm"}"
}
