package com.routinemed.app.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.routinemed.app.data.models.LogStatus
import com.routinemed.app.data.models.RoutineType
import com.routinemed.app.domain.usecases.ScheduledMedication
import com.routinemed.app.ui.components.routineDisplayLabel
import com.routinemed.app.ui.components.routineAccentColor
import com.routinemed.app.ui.theme.LuminaNavy
import com.routinemed.app.ui.theme.LuminaYellow
import com.routinemed.app.ui.theme.NavyHeaderGradient
import com.routinemed.app.ui.viewmodel.HomeViewModel

@Composable
fun ScheduleScreen(viewModel: HomeViewModel) {
    val schedule by viewModel.todaySchedule.collectAsStateWithLifecycle()
    val grouped   = schedule.groupBy { it.activeRoutineType }
    val taken     = schedule.count { it.todayLog?.status == LogStatus.TAKEN }

    LazyColumn(
        modifier       = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 96.dp)
    ) {
        // Header
        item {
            androidx.compose.foundation.layout.Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(NavyHeaderGradient)
                    .padding(start = 24.dp, end = 24.dp, top = 52.dp, bottom = 24.dp)
            ) {
                Text(
                    "Today's Schedule",
                    style = MaterialTheme.typography.headlineLarge.copy(color = LuminaYellow, fontWeight = FontWeight.Bold)
                )
                Text(
                    "$taken of ${schedule.size} taken",
                    style = MaterialTheme.typography.bodyLarge.copy(color = Color.White.copy(alpha = 0.75f))
                )
            }
        }

        // Groups by routine type
        RoutineType.values().forEach { routineType ->
            val group = grouped[routineType] ?: return@forEach

            item(key = "header_${routineType.name}") {
                RoutineGroupHeader(routineType)
            }

            items(items = group, key = { "${it.medication.id}_${it.slotKey}" }) { scheduled ->
                ScheduleItemCard(
                    scheduled   = scheduled,
                    onMarkTaken = { viewModel.markTaken(scheduled) }
                )
                Spacer(Modifier.height(4.dp))
            }

            item(key = "spacer_${routineType.name}") {
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun RoutineGroupHeader(routineType: RoutineType) {
    Row(
        modifier          = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        androidx.compose.foundation.layout.Box(
            modifier = Modifier
                .width(4.dp)
                .height(20.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(routineAccentColor(routineType))
        )
        Spacer(Modifier.width(10.dp))
        androidx.compose.foundation.layout.Column {
            Text(
                routineType.displayName,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, color = LuminaNavy)
            )
            Text(
                "%02d:%02d".format(routineType.defaultHour, routineType.defaultMinute),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ScheduleItemCard(
    scheduled: ScheduledMedication,
    onMarkTaken: () -> Unit
) {
    val isTaken     = scheduled.todayLog?.status == LogStatus.TAKEN
    val accentColor = routineAccentColor(scheduled.activeRoutineType)

    Row(
        modifier          = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surface),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left accent bar
        androidx.compose.foundation.layout.Box(
            modifier = Modifier
                .width(5.dp)
                .height(72.dp)
                .background(accentColor, RoundedCornerShape(topStart = 12.dp, bottomStart = 12.dp))
        )
        Spacer(Modifier.width(14.dp))
        androidx.compose.foundation.layout.Column(
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 14.dp)
        ) {
            Text(
                scheduled.medication.name,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
            Text(
                if (scheduled.activeRoutineType == RoutineType.CUSTOM) {
                    "${scheduled.medication.dose} • ${scheduled.routineDisplayLabel()}"
                } else {
                    scheduled.medication.dose
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (isTaken) {
            Icon(
                Icons.Default.CheckCircle, null,
                tint     = accentColor,
                modifier = Modifier.size(28.dp).padding(end = 4.dp)
            )
        } else {
            Button(
                onClick        = onMarkTaken,
                modifier       = Modifier.height(40.dp),
                shape          = RoundedCornerShape(10.dp),
                colors         = ButtonDefaults.buttonColors(containerColor = LuminaNavy, contentColor = LuminaYellow),
                contentPadding = PaddingValues(horizontal = 16.dp)
            ) {
                Text("TAKEN", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
            }
        }
        Spacer(Modifier.width(12.dp))
    }
}
