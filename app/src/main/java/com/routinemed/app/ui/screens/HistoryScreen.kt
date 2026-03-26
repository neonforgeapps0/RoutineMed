package com.routinemed.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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

@Composable
fun HistoryScreen(
    onNavigateToWeeklyReport: () -> Unit = {},
    viewModel: HistoryViewModel = hiltViewModel()
) {
    val entries by viewModel.historyEntries.collectAsStateWithLifecycle()

    // Build 7-day adherence grid
    val now      = System.currentTimeMillis()
    val msPerDay = 24L * 60 * 60 * 1000
    val days7    = (6 downTo 0).map { offset ->
        val dayStart = startOfDay(now - offset * msPerDay)
        val dayEnd   = dayStart + msPerDay - 1
        val dayLogs  = entries.filter { it.log.timestamp in dayStart..dayEnd }
        val hasTaken = dayLogs.any { it.log.status == LogStatus.TAKEN }
        val hasMissed = dayLogs.any { it.log.status == LogStatus.MISSED }
        val label = when (offset) {
            0 -> "T"
            else -> dayLabel(now - offset * msPerDay)
        }
        Triple(label, hasTaken, hasMissed)
    }

    // Group entries by date section
    val today = startOfDay(now)
    val yesterday = today - msPerDay
    val todayEntries     = entries.filter { it.log.timestamp >= today }
    val yesterdayEntries = entries.filter { it.log.timestamp in yesterday until today }
    val olderEntries     = entries.filter { it.log.timestamp < yesterday }

    LazyColumn(
        modifier       = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 96.dp)
    ) {
        // Header
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(NavyHeaderGradient)
                    .padding(start = 24.dp, end = 24.dp, top = 52.dp, bottom = 24.dp)
            ) {
                Row(
                    modifier              = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment     = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            "History",
                            style = MaterialTheme.typography.headlineLarge.copy(
                                color = LuminaYellow, fontWeight = FontWeight.Bold
                            )
                        )
                        Text(
                            "Your medication log",
                            style = MaterialTheme.typography.bodyLarge.copy(
                                color = Color.White.copy(alpha = 0.75f)
                            )
                        )
                    }
                    // Weekly report shortcut
                    Row(
                        modifier          = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(LuminaYellow.copy(alpha = 0.15f))
                            .clickable { onNavigateToWeeklyReport() }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.BarChart, null,
                            tint = LuminaYellow, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "Report",
                            style = MaterialTheme.typography.labelLarge.copy(
                                color = LuminaYellow, fontWeight = FontWeight.Bold
                            )
                        )
                    }
                }
            }
        }

        // 7-day grid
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
                    "Past 7 Days",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, color = LuminaNavy)
                )
                Spacer(Modifier.height(16.dp))
                Row(
                    modifier              = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    days7.forEach { (label, hasTaken, hasMissed) ->
                        DayDot(label = label, hasTaken = hasTaken, hasMissed = hasMissed)
                    }
                }
            }
        }

        // Today
        if (todayEntries.isNotEmpty()) {
            item(key = "section_today") {
                SectionHeader("Today")
            }
            items(items = todayEntries, key = { "today_${it.log.id}" }) { entry ->
                LogEntryRow(entry)
            }
        }

        // Yesterday
        if (yesterdayEntries.isNotEmpty()) {
            item(key = "section_yesterday") {
                SectionHeader("Yesterday")
            }
            items(items = yesterdayEntries, key = { "yesterday_${it.log.id}" }) { entry ->
                LogEntryRow(entry)
            }
        }

        // Older entries grouped by date
        if (olderEntries.isNotEmpty()) {
            val grouped = olderEntries.groupBy {
                SimpleDateFormat("d MMM", Locale.getDefault()).format(Date(it.log.timestamp))
            }
            grouped.forEach { (dateLabel, dayEntries) ->
                item(key = "section_$dateLabel") {
                    SectionHeader(dateLabel)
                }
                items(items = dayEntries, key = { "older_${it.log.id}" }) { entry ->
                    LogEntryRow(entry)
                }
            }
        }

        if (entries.isEmpty()) {
            item {
                Box(
                    modifier         = Modifier.fillMaxWidth().padding(48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "No history yet.\nStart taking your medications!",
                        style     = MaterialTheme.typography.bodyLarge,
                        color     = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun DayDot(label: String, hasTaken: Boolean, hasMissed: Boolean) {
    val color = when {
        hasTaken  -> StatusTaken
        hasMissed -> StatusMissed
        else      -> MaterialTheme.colorScheme.surfaceVariant
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(color),
            contentAlignment = Alignment.Center
        ) {
            Text(
                label,
                style = MaterialTheme.typography.labelMedium.copy(
                    color = if (hasTaken || hasMissed) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Bold
                )
            )
        }
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        title,
        style    = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, color = LuminaNavy),
        modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
    )
}

@Composable
private fun LogEntryRow(entry: HistoryEntry) {
    val isTaken = entry.log.status == LogStatus.TAKEN
    val statusColor = if (isTaken) StatusTaken else StatusMissed
    val statusLabel = if (isTaken) "TAKEN" else "MISSED"
    val timeStr = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(entry.log.timestamp))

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
                style = MaterialTheme.typography.labelMedium.copy(color = statusColor, fontWeight = FontWeight.Bold)
            )
        }
    }
}

private fun startOfDay(ts: Long) = Calendar.getInstance().apply {
    timeInMillis = ts
    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
}.timeInMillis

private fun dayLabel(ts: Long): String {
    val cal = Calendar.getInstance().apply { timeInMillis = ts }
    return when (cal.get(Calendar.DAY_OF_WEEK)) {
        Calendar.MONDAY    -> "M"
        Calendar.TUESDAY   -> "T"
        Calendar.WEDNESDAY -> "W"
        Calendar.THURSDAY  -> "T"
        Calendar.FRIDAY    -> "F"
        Calendar.SATURDAY  -> "S"
        else               -> "S"
    }
}
