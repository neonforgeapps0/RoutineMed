package com.routinemed.app.ui.components

import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.routinemed.app.data.models.LogStatus
import com.routinemed.app.data.models.RoutineType
import com.routinemed.app.domain.usecases.ScheduledMedication
import com.routinemed.app.ui.theme.BedtimeAccent
import com.routinemed.app.ui.theme.BreakfastAccent
import com.routinemed.app.ui.theme.CustomAccent
import com.routinemed.app.ui.theme.DinnerAccent
import com.routinemed.app.ui.theme.LuminaNavy
import com.routinemed.app.ui.theme.LuminaYellow
import com.routinemed.app.ui.theme.LunchAccent
import com.routinemed.app.ui.theme.StatusMissed
import com.routinemed.app.ui.theme.StatusPending
import com.routinemed.app.ui.theme.StatusSnoozed
import com.routinemed.app.ui.theme.StatusTaken
import java.text.DateFormat
import java.util.Calendar
import java.util.Locale

@Composable
fun MedicationCard(
    scheduled:   ScheduledMedication,
    onDelete:    () -> Unit,
    onMarkTaken: () -> Unit,
    onEdit:      () -> Unit = {},
    modifier:    Modifier = Modifier
) {
    val accentColor = routineAccentColor(scheduled.activeRoutineType)
    val statusColor = when (scheduled.todayLog?.status) {
        LogStatus.TAKEN   -> StatusTaken
        LogStatus.MISSED  -> StatusMissed
        LogStatus.SNOOZED -> StatusSnoozed
        LogStatus.SKIPPED -> StatusMissed
        null              -> StatusPending
    }
    val statusLabel = when (scheduled.todayLog?.status) {
        LogStatus.TAKEN   -> "Taken"
        LogStatus.MISSED  -> "Missed"
        LogStatus.SNOOZED -> "Snoozed"
        LogStatus.SKIPPED -> "Skipped"
        null              -> "Pending"
    }
    val alreadyActioned = scheduled.todayLog?.status == LogStatus.TAKEN ||
            scheduled.todayLog?.status == LogStatus.SKIPPED
    val routineLabel = scheduled.routineDisplayLabel()
    val compactRoutineLabel = scheduled.compactRoutineDisplayLabel()

    var showEditConfirm by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    val isMultiRoutineMedication = scheduled.medication.selectedRoutineTypes().size > 1

    if (showEditConfirm) {
        AlertDialog(
            onDismissRequest = { showEditConfirm = false },
            title = {
                Text(
                    "Edit ${scheduled.medication.name}?",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                )
            },
            text = {
                Text(
                    "You can change the name, dose, timing and other details. " +
                    "Your reminders will be updated when you save.",
                    style = MaterialTheme.typography.bodyLarge
                )
            },
            confirmButton = {
                Button(
                    onClick = { showEditConfirm = false; onEdit() },
                    colors  = ButtonDefaults.buttonColors(containerColor = LuminaNavy, contentColor = LuminaYellow)
                ) {
                    Text("Edit", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showEditConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = {
                Text(
                    if (isMultiRoutineMedication) {
                        "Remove $routineLabel?"
                    } else {
                        "Delete ${scheduled.medication.name}?"
                    },
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                )
            },
            text = {
                Text(
                    if (isMultiRoutineMedication) {
                        "${scheduled.medication.name} will stay on your other selected times. " +
                            "Only $routineLabel will be removed."
                    } else {
                        "This will remove ${scheduled.medication.name} and stop its reminders."
                    },
                    style = MaterialTheme.typography.bodyLarge
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        Log.d(
                            "MedicationDeleteUi",
                            "Confirm tapped: id=${scheduled.medication.id}, name=${scheduled.medication.name}, routine=${scheduled.activeRoutineType.name}"
                        )
                        showDeleteConfirm = false
                        onDelete()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text(
                        if (isMultiRoutineMedication) "Remove time" else "Delete",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    Card(
        modifier  = modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 6.dp),
        shape     = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        colors    = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            // Left accent bar — height adapts to whether the TAKEN button is shown
            Box(
                modifier = Modifier
                    .width(5.dp)
                    .height(if (alreadyActioned) 90.dp else 136.dp)
                    .background(accentColor)
            )

            // Content stacks vertically — chips always have full available width
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 12.dp)
            ) {
                // Row 1: name  |  edit  delete
                Row(
                    modifier          = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        scheduled.medication.name,
                        style    = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick  = { showEditConfirm = true },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            Icons.Default.Edit,
                            contentDescription = "Edit ${scheduled.medication.name} at $routineLabel",
                            tint               = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                            modifier           = Modifier.size(17.dp)
                        )
                    }
                    IconButton(
                        onClick  = { showDeleteConfirm = true },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = "Delete ${scheduled.medication.name} at $routineLabel",
                            tint               = MaterialTheme.colorScheme.error,
                            modifier           = Modifier.size(20.dp)
                        )
                    }
                }

                // Row 2: dose
                Text(
                    scheduled.medication.dose,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(Modifier.height(8.dp))

                // Row 3: routine chip + status chip — always full-width, never squished
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RoutineChip(
                        routineType = scheduled.activeRoutineType,
                        label = compactRoutineLabel
                    )
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(statusColor.copy(alpha = 0.12f))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            statusLabel,
                            style = MaterialTheme.typography.labelMedium.copy(
                                color      = statusColor,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                }

                // Row 4: TAKEN button — full width, only when action still needed
                if (!alreadyActioned) {
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick  = onMarkTaken,
                        modifier = Modifier.fillMaxWidth().height(44.dp),
                        shape    = RoundedCornerShape(10.dp),
                        colors   = ButtonDefaults.buttonColors(
                            containerColor = LuminaNavy,
                            contentColor   = LuminaYellow
                        )
                    ) {
                        Text(
                            "TAKEN",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun RoutineChip(
    routineType: RoutineType,
    label: String = routineType.displayName,
    modifier: Modifier = Modifier
) {
    val accent = routineAccentColor(routineType)
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(accent.copy(alpha = 0.12f))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium.copy(color = accent, fontWeight = FontWeight.Medium)
        )
    }
}

fun ScheduledMedication.routineDisplayLabel(): String {
    return if (activeRoutineType == RoutineType.CUSTOM) {
        routine?.let { formatRoutineTime(it.hour, it.minute) }
            ?: routineLabel.takeIf { it.isNotBlank() }
            ?: "Chosen time"
    } else {
        activeRoutineType.displayName
    }
}

fun ScheduledMedication.compactRoutineDisplayLabel(): String {
    if (activeRoutineType != RoutineType.CUSTOM) return routineDisplayLabel()
    return routineDisplayLabel()
}

private fun formatRoutineTime(hour: Int, minute: Int): String {
    val calendar = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, minute)
    }
    return DateFormat.getTimeInstance(DateFormat.SHORT, Locale.getDefault())
        .format(calendar.time)
}

fun routineAccentColor(routineType: RoutineType): Color = when (routineType) {
    RoutineType.BREAKFAST -> BreakfastAccent
    RoutineType.LUNCH     -> LunchAccent
    RoutineType.DINNER    -> DinnerAccent
    RoutineType.BEDTIME   -> BedtimeAccent
    RoutineType.CUSTOM    -> CustomAccent
}
