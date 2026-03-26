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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.routinemed.app.data.models.LogStatus
import com.routinemed.app.domain.usecases.ScheduledMedication
import com.routinemed.app.ui.components.MedicationCard
import com.routinemed.app.ui.components.routineDisplayLabel
import com.routinemed.app.ui.theme.LuminaNavy
import com.routinemed.app.ui.theme.LuminaYellow
import com.routinemed.app.ui.theme.NavyHeaderGradient
import com.routinemed.app.ui.theme.StatusMissed
import com.routinemed.app.ui.theme.StatusTaken
import com.routinemed.app.ui.viewmodel.HomeViewModel
import com.routinemed.app.ui.viewmodel.WeeklyStats

private data class ScheduleGroup(
    val label: String,
    val items: List<ScheduledMedication>,
    val sortMinutes: Int
)

@Composable
@Suppress("UNUSED_PARAMETER")
fun HomeScreen(
    onNavigateToAdd: () -> Unit,
    onNavigateToEdit: (Long) -> Unit = {},
    onNavigateToMissed: (String) -> Unit,
    onNavigateToLowStock: (String) -> Unit,
    onNavigateToWeeklyReport: () -> Unit,
    onNavigateToMessages: () -> Unit,
    onNavigateToCaregiverSupport: () -> Unit,
    viewModel: HomeViewModel
) {
    val schedule    by viewModel.todaySchedule.collectAsStateWithLifecycle()
    val nextMed     by viewModel.nextMedication.collectAsStateWithLifecycle()
    val weeklyStats by viewModel.weeklyStats.collectAsStateWithLifecycle()
    val groupedSchedule = schedule.toScheduleGroups()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            FloatingActionButton(
                onClick        = onNavigateToAdd,
                modifier       = Modifier.size(68.dp),
                containerColor = LuminaNavy
            ) {
                Icon(Icons.Default.Add, "Add Medication", tint = LuminaYellow, modifier = Modifier.size(32.dp))
            }
        }
    ) { padding ->
        LazyColumn(
            modifier       = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(bottom = 96.dp)
        ) {
            // App header (navy band)
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(NavyHeaderGradient)
                        .padding(start = 24.dp, end = 24.dp, top = 52.dp, bottom = 24.dp)
                ) {
                    Text(
                        "RoutineMed",
                        style = MaterialTheme.typography.headlineLarge.copy(
                            color = LuminaYellow, fontWeight = FontWeight.Bold
                        )
                    )
                    Text(
                        "Good morning",
                        style = MaterialTheme.typography.bodyLarge.copy(color = Color.White.copy(alpha = 0.75f))
                    )
                }
            }

            // "Up Next" hero card (still navy background, merges with header)
            item {
                Box(modifier = Modifier.fillMaxWidth().background(NavyHeaderGradient)) {
                    if (nextMed != null) {
                        UpNextCard(scheduled = nextMed!!, onTakeNow = { viewModel.markNextAsTaken() })
                    } else if (schedule.isNotEmpty()) {
                        AllDoneCard()
                    }
                }
            }

            // Weekly adherence card — tap to open full weekly report
            item { WeeklyAdherenceCard(stats = weeklyStats, onTap = onNavigateToWeeklyReport) }

            item { MessagesShortcutCard(onTap = onNavigateToMessages) }
            item { CaregiverSupportShortcutCard(onTap = onNavigateToCaregiverSupport) }

            // Today's schedule section header
            item {
                Row(
                    modifier              = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment     = Alignment.CenterVertically
                ) {
                    Text(
                        "Today's Schedule",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                    )
                    Text(
                        "${schedule.count { it.todayLog?.status == LogStatus.TAKEN }}/${schedule.size} done",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (schedule.isEmpty()) {
                item { EmptyScheduleHint(onNavigateToAdd) }
            } else {
                items(items = groupedSchedule, key = { it.label }) { group ->
                    ScheduleGroupHeader(group = group)
                    Column(modifier = Modifier.padding(bottom = 8.dp)) {
                        group.items.forEach { scheduled ->
                            MedicationCard(
                                scheduled   = scheduled,
                                onDelete    = { viewModel.deleteMedication(scheduled) },
                                onMarkTaken = { viewModel.markTaken(scheduled) },
                                onEdit      = { onNavigateToEdit(scheduled.medication.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun List<ScheduledMedication>.toScheduleGroups(): List<ScheduleGroup> {
    if (isEmpty()) return emptyList()
    val grouped = linkedMapOf<String, MutableList<ScheduledMedication>>()
    forEach { scheduled ->
        val label = scheduled.routineDisplayLabel()
        grouped.getOrPut(label) { mutableListOf() }.add(scheduled)
    }
    return grouped.map { (label, items) ->
        ScheduleGroup(
            label = label,
            items = items,
            sortMinutes = items.minOf { it.sortMinutes() }
        )
    }.sortedBy { it.sortMinutes }
}

private fun ScheduledMedication.sortMinutes(): Int {
    val hour = routine?.hour ?: activeRoutineType.defaultHour
    val minute = routine?.minute ?: activeRoutineType.defaultMinute
    return hour * 60 + minute
}

@Composable
private fun ScheduleGroupHeader(group: ScheduleGroup) {
    val completedCount = group.items.count { it.todayLog?.status == LogStatus.TAKEN }
    val subtitle = if (group.items.size == 1) {
        "1 medication"
    } else {
        "${group.items.size} medications"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                group.label,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            "$completedCount/${group.items.size} taken",
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = FontWeight.Bold,
                color = if (completedCount == group.items.size) StatusTaken else MaterialTheme.colorScheme.onSurfaceVariant
            )
        )
    }
}

@Composable
private fun UpNextCard(scheduled: ScheduledMedication, onTakeNow: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
            .background(NavyHeaderGradient)
            .padding(start = 24.dp, top = 12.dp, end = 24.dp, bottom = 32.dp)
    ) {
        Text(
            "UP NEXT",
            style = MaterialTheme.typography.labelLarge.copy(color = LuminaYellow, fontWeight = FontWeight.Bold)
        )
        Spacer(Modifier.height(6.dp))
        Text(
            scheduled.medication.name,
            style = MaterialTheme.typography.displayMedium.copy(color = Color.White, fontWeight = FontWeight.Bold)
        )
        Text(
            "${scheduled.medication.dose}  ·  ${scheduled.routineDisplayLabel()}",
            style = MaterialTheme.typography.bodyLarge.copy(color = Color.White.copy(alpha = 0.7f))
        )
        Spacer(Modifier.height(20.dp))
        Button(
            onClick  = onTakeNow,
            modifier = Modifier.fillMaxWidth().height(60.dp),
            shape    = RoundedCornerShape(14.dp),
            colors   = ButtonDefaults.buttonColors(containerColor = LuminaYellow, contentColor = LuminaNavy)
        ) {
            Text("TAKE NOW  →", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
        }
    }
}

@Composable
private fun AllDoneCard() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
            .background(NavyHeaderGradient)
            .padding(start = 24.dp, top = 20.dp, end = 24.dp, bottom = 28.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Default.CheckCircle, null, tint = LuminaYellow, modifier = Modifier.size(40.dp))
        Spacer(Modifier.width(12.dp))
        Column {
            Text("All done!", style = MaterialTheme.typography.headlineSmall.copy(color = LuminaYellow, fontWeight = FontWeight.Bold))
            Text("All medications taken today.", style = MaterialTheme.typography.bodyLarge.copy(color = Color.White.copy(alpha = 0.75f)))
        }
    }
}

@Composable
private fun WeeklyAdherenceCard(stats: WeeklyStats, onTap: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 16.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .clickable { onTap() }
            .padding(20.dp)
    ) {
        Row(
            modifier              = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment     = Alignment.CenterVertically
        ) {
            Text("Weekly Adherence", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${stats.adherencePercent}%",
                    style = MaterialTheme.typography.headlineMedium.copy(
                        color      = if (stats.adherencePercent >= 80) StatusTaken else StatusMissed,
                        fontWeight = FontWeight.Bold
                    )
                )
                Spacer(Modifier.width(4.dp))
                Icon(Icons.Default.ChevronRight, "View full report",
                    modifier = Modifier.size(22.dp),
                    tint     = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(12.dp))
        LinearProgressIndicator(
            progress   = { stats.adherencePercent / 100f },
            modifier   = Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(6.dp)),
            color      = LuminaYellow,
            trackColor = MaterialTheme.colorScheme.surfaceVariant
        )
        if (stats.streak > 0) {
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(LuminaYellow)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        "${stats.streak} Day Streak!",
                        style = MaterialTheme.typography.labelLarge.copy(color = LuminaNavy, fontWeight = FontWeight.Bold)
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text("Keep it up!", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun MessagesShortcutCard(onTap: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .clickable { onTap() }
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Default.Group, null, modifier = Modifier.size(28.dp), tint = LuminaNavy)
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                "Messages from caregiver",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
            Text(
                "Open and reply to support messages",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Icon(
            Icons.Default.ChevronRight,
            contentDescription = "Open messages",
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun CaregiverSupportShortcutCard(onTap: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .clickable { onTap() }
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Default.Group, null, modifier = Modifier.size(28.dp), tint = LuminaNavy)
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                "Caregiver support",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
            Text(
                "Invite someone or manage their access",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Icon(
            Icons.Default.ChevronRight,
            contentDescription = "Open caregiver support",
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun EmptyScheduleHint(
    onNavigateToAdd: () -> Unit
) {
    Column(
        modifier            = Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(Icons.Default.Medication, null, modifier = Modifier.size(80.dp), tint = LuminaNavy.copy(alpha = 0.2f))
        Spacer(Modifier.height(16.dp))
        Text("No medications yet", style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold))
        Spacer(Modifier.height(8.dp))
        Text("Tap + to add your first medication.", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = onNavigateToAdd,
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = LuminaNavy,
                contentColor = LuminaYellow
            )
        ) {
            Text(
                "Add medication",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "Use the Messages card above to read or reply to your caregiver.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
