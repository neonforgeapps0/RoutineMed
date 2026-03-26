package com.routinemed.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.routinemed.app.data.models.LogStatus
import com.routinemed.app.ui.theme.LuminaNavy
import com.routinemed.app.ui.theme.LuminaYellow
import com.routinemed.app.ui.theme.NavyHeaderGradient
import com.routinemed.app.ui.theme.StatusMissed
import com.routinemed.app.ui.theme.StatusTaken
import com.routinemed.app.ui.viewmodel.HistoryEntry
import com.routinemed.app.ui.viewmodel.HistoryViewModel
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

// ── Data helpers ───────────────────────────────────────────────────────────

private data class DayStats(
    val label: String,        // "Mon", "Tue" etc.
    val shortLabel: String,   // "M", "T" etc.
    val takenCount: Int,
    val missedCount: Int,
    val totalCount: Int
)

private fun buildWeekStats(entries: List<HistoryEntry>): List<DayStats> {
    val now      = System.currentTimeMillis()
    val msPerDay = 24L * 60 * 60 * 1000
    val dayFmt   = SimpleDateFormat("EEE", Locale.getDefault())
    return (6 downTo 0).map { offset ->
        val dayStart = weekStartOfDay(now - offset * msPerDay)
        val dayEnd   = dayStart + msPerDay - 1
        val dayLogs  = entries.filter { it.log.timestamp in dayStart..dayEnd }
        val cal      = Calendar.getInstance().apply { timeInMillis = now - offset * msPerDay }
        val label    = when (offset) {
            0    -> "Today"
            1    -> "Yesterday"
            else -> dayFmt.format(Date(now - offset * msPerDay))
        }
        val shortLabel = when (cal.get(Calendar.DAY_OF_WEEK)) {
            Calendar.MONDAY    -> "M"
            Calendar.TUESDAY   -> "T"
            Calendar.WEDNESDAY -> "W"
            Calendar.THURSDAY  -> "T"
            Calendar.FRIDAY    -> "F"
            Calendar.SATURDAY  -> "S"
            else               -> "S"
        }
        DayStats(
            label      = label,
            shortLabel = shortLabel,
            takenCount = dayLogs.count { it.log.status == LogStatus.TAKEN },
            missedCount = dayLogs.count { it.log.status == LogStatus.MISSED },
            totalCount  = dayLogs.size
        )
    }
}

private fun weekStartOfDay(ts: Long) = Calendar.getInstance().apply {
    timeInMillis = ts
    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
}.timeInMillis

// ── Screen ─────────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeeklyAdherenceReportScreen(
    onNavigateBack: () -> Unit,
    viewModel: HistoryViewModel = hiltViewModel()
) {
    val entries by viewModel.historyEntries.collectAsStateWithLifecycle()
    val weekStats = buildWeekStats(entries)

    val weekTaken  = weekStats.sumOf { it.takenCount }
    val weekTotal  = weekStats.sumOf { it.takenCount + it.missedCount }
    val adherencePct = if (weekTotal > 0) (weekTaken * 100 / weekTotal) else 0

    // Streak: consecutive days with at least one TAKEN
    var streak = 0
    for (day in weekStats.reversed()) {
        if (day.takenCount > 0) streak++ else break
    }

    // Today's entries + this week's entries for the log
    val now      = System.currentTimeMillis()
    val msPerDay = 24L * 60 * 60 * 1000
    val weekAgo  = weekStartOfDay(now - 6 * msPerDay)
    val weekEntries = entries
        .filter { it.log.timestamp >= weekAgo }
        .sortedByDescending { it.log.timestamp }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.Default.ArrowBack, "Go back",
                            modifier = Modifier.size(32.dp), tint = LuminaYellow)
                    }
                },
                actions = {
                    // Export placeholder — caregiver sharing is Phase 2
                    IconButton(onClick = { /* Phase 2: share report */ }) {
                        Icon(Icons.Default.Share, "Share report",
                            modifier = Modifier.size(28.dp), tint = LuminaYellow.copy(alpha = 0.5f))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = LuminaNavy)
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        LazyColumn(
            modifier       = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(bottom = 40.dp)
        ) {
            // Header band
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(NavyHeaderGradient)
                        .padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 28.dp)
                ) {
                    Text(
                        "Weekly Report",
                        style = MaterialTheme.typography.headlineLarge.copy(
                            color = LuminaYellow, fontWeight = FontWeight.Bold
                        )
                    )
                    Text(
                        "Your medication adherence this week",
                        style = MaterialTheme.typography.bodyLarge.copy(
                            color = Color.White.copy(alpha = 0.75f)
                        )
                    )
                    Spacer(Modifier.height(20.dp))

                    // Big adherence number
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            "$adherencePct",
                            style = MaterialTheme.typography.displayLarge.copy(
                                color = LuminaYellow, fontWeight = FontWeight.Bold
                            )
                        )
                        Text(
                            "%",
                            style = MaterialTheme.typography.headlineLarge.copy(
                                color = LuminaYellow.copy(alpha = 0.7f), fontWeight = FontWeight.Bold
                            ),
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                        Spacer(Modifier.width(16.dp))
                        Column {
                            Text(
                                "adherence",
                                style = MaterialTheme.typography.bodyLarge.copy(color = Color.White.copy(alpha = 0.75f))
                            )
                            Text(
                                "$weekTaken of $weekTotal doses taken",
                                style = MaterialTheme.typography.bodyMedium.copy(color = Color.White.copy(alpha = 0.55f))
                            )
                        }
                    }
                }
            }

            // 7-day bar chart
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 16.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(20.dp)
                ) {
                    Text(
                        "Day by Day",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold, color = LuminaNavy
                        )
                    )
                    Spacer(Modifier.height(16.dp))
                    Row(
                        modifier              = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment     = Alignment.Bottom
                    ) {
                        weekStats.forEach { day ->
                            DayBarColumn(day = day)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    // Legend
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        LegendDot(color = StatusTaken,  label = "Taken")
                        LegendDot(color = StatusMissed, label = "Missed")
                        LegendDot(color = MaterialTheme.colorScheme.surfaceVariant, label = "No data")
                    }
                }
            }

            // Streak card
            if (streak > 0) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(LuminaNavy)
                            .padding(horizontal = 20.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.EmojiEvents, null,
                            tint = LuminaYellow, modifier = Modifier.size(36.dp))
                        Spacer(Modifier.width(14.dp))
                        Column {
                            Text(
                                "🔥 $streak Day Streak!",
                                style = MaterialTheme.typography.titleLarge.copy(
                                    color = LuminaYellow, fontWeight = FontWeight.Bold
                                )
                            )
                            Text(
                                "You're on a roll — keep it up!",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = Color.White.copy(alpha = 0.75f)
                                )
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }

            // Per-day log entries
            if (weekEntries.isEmpty()) {
                item {
                    Box(
                        modifier         = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "No medication logs this week yet.",
                            style     = MaterialTheme.typography.bodyLarge,
                            color     = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                // Section header
                item {
                    Text(
                        "This Week's Log",
                        style    = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold, color = LuminaNavy
                        ),
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
                    )
                }
                items(items = weekEntries, key = { "week_${it.log.id}" }) { entry ->
                    WeekLogRow(entry)
                }
            }

            // Caregiver sharing note
            item {
                Spacer(Modifier.height(8.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(20.dp)
                ) {
                    Text(
                        "Share with Caregiver",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold, color = LuminaNavy
                        )
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Caregiver report sharing is coming soon. Connect a caregiver account in Settings to enable this feature.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

// ── Sub-components ─────────────────────────────────────────────────────────

@Composable
private fun DayBarColumn(day: DayStats) {
    val maxBarHeight = 56.dp
    val barFraction  = if (day.totalCount > 0) day.takenCount.toFloat() / day.totalCount else 0f
    val barColor     = when {
        day.totalCount == 0  -> MaterialTheme.colorScheme.surfaceVariant
        day.takenCount == day.totalCount -> StatusTaken
        day.takenCount > 0   -> LuminaYellow
        else                 -> StatusMissed
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier            = Modifier.width(36.dp)
    ) {
        // Bar
        Box(
            modifier         = Modifier
                .width(20.dp)
                .height(maxBarHeight)
                .clip(RoundedCornerShape(4.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.BottomCenter
        ) {
            val fillHeight = if (day.totalCount == 0) maxBarHeight else maxBarHeight * barFraction
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(fillHeight.coerceAtLeast(4.dp))
                    .clip(RoundedCornerShape(4.dp))
                    .background(barColor)
            )
        }
        Spacer(Modifier.height(6.dp))
        // Day label
        Box(
            modifier         = Modifier.size(24.dp).clip(CircleShape)
                .background(if (day.label == "Today") LuminaNavy else Color.Transparent),
            contentAlignment = Alignment.Center
        ) {
            Text(
                day.shortLabel,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    color      = if (day.label == "Today") LuminaYellow
                                 else MaterialTheme.colorScheme.onSurfaceVariant
                )
            )
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier.size(10.dp).clip(CircleShape).background(color)
        )
        Spacer(Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun WeekLogRow(entry: HistoryEntry) {
    val isTaken     = entry.log.status == LogStatus.TAKEN
    val statusColor = if (isTaken) StatusTaken else StatusMissed
    val statusLabel = if (isTaken) "TAKEN" else "MISSED"
    val timeStr     = SimpleDateFormat("EEE HH:mm", Locale.getDefault()).format(Date(entry.log.timestamp))

    Row(
        modifier          = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 3.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                entry.medicationName,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
            Text(
                "${entry.log.routineType.displayName}  ·  $timeStr",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(statusColor.copy(alpha = 0.12f))
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Text(
                statusLabel,
                style = MaterialTheme.typography.labelMedium.copy(
                    color = statusColor, fontWeight = FontWeight.Bold
                )
            )
        }
    }
}
