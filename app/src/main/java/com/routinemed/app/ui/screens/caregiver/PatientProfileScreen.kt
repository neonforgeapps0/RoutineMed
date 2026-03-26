package com.routinemed.app.ui.screens.caregiver

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.Message
import androidx.compose.material.icons.filled.NotificationAdd
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.routinemed.app.data.models.LogStatus
import com.routinemed.app.data.models.RoutineType
import com.routinemed.app.data.remote.models.MedicationDocument
import com.routinemed.app.ui.theme.LuminaNavy
import com.routinemed.app.ui.theme.LuminaYellow
import com.routinemed.app.ui.theme.NavyHeaderGradient
import com.routinemed.app.ui.theme.StatusMissed
import com.routinemed.app.ui.theme.StatusTaken
import com.routinemed.app.ui.viewmodel.CaregiverViewModel
import kotlinx.coroutines.delay
import org.json.JSONArray
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PatientProfileScreen(
    patientId: String,
    onNavigateBack: () -> Unit,
    onNavigateToMedicationEditor: (String, String) -> Unit,
    onNavigateToMessages: (String) -> Unit,
    onNavigateToSendAlert: (String) -> Unit,
    viewModel: CaregiverViewModel = hiltViewModel()
) {
    val patient by viewModel.currentPatient.collectAsStateWithLifecycle()

    LaunchedEffect(patientId) {
        viewModel.loadPatient(patientId)
        while (true) {
            delay(8_000)
            viewModel.loadPatient(patientId)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", modifier = Modifier.size(28.dp))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = LuminaNavy)
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(bottom = 48.dp)
        ) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(NavyHeaderGradient)
                        .padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(LuminaYellow),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            patient?.user?.displayName?.firstOrNull()?.uppercase() ?: "?",
                            style = MaterialTheme.typography.headlineLarge.copy(
                                color = LuminaNavy,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        patient?.user?.displayName ?: "Loading...",
                        style = MaterialTheme.typography.headlineMedium.copy(
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    patient?.permission?.let { permission ->
                        Spacer(Modifier.height(8.dp))
                        Text(
                            permission.label,
                            style = MaterialTheme.typography.labelLarge.copy(
                                color = LuminaYellow,
                                fontWeight = FontWeight.Bold
                            )
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            permission.description,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = Color.White.copy(alpha = 0.8f)
                            )
                        )
                    }
                    Spacer(Modifier.height(20.dp))
                    Column(
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (patient?.permission?.canManageMedications == true) {
                            Button(
                                onClick = { onNavigateToMedicationEditor(patientId, "new") },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color.White,
                                    contentColor = LuminaNavy
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    "Add medication",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                            }
                            Spacer(Modifier.height(12.dp))
                        }
                        Button(
                            onClick = { onNavigateToMessages(patientId) },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = LuminaYellow,
                                contentColor = LuminaNavy
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Message, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "Message",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        OutlinedButton(
                            onClick = { onNavigateToSendAlert(patientId) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                Icons.Default.NotificationAdd,
                                null,
                                tint = LuminaYellow,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "Alert",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    color = LuminaYellow,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                    }
                }
            }

            item {
                Text(
                    "Medications",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp)
                )
            }

            val meds = patient?.medications ?: emptyList()
            if (meds.isEmpty()) {
                item {
                    Text(
                        "No medications on record.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 24.dp)
                    )
                }
            } else {
                items(items = meds, key = { it.medicationId }) { med ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(16.dp)
                    ) {
                        Text(
                            med.name,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            "${med.dose}  ·  ${med.scheduleDisplayLabel()}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (patient?.permission?.canManageMedications == true) {
                            Spacer(Modifier.height(10.dp))
                            OutlinedButton(
                                onClick = { onNavigateToMedicationEditor(patientId, med.medicationId) }
                            ) {
                                Text("Edit medication")
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    "Recent Activity",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp)
                )
            }

            val logs = patient?.recentLogs ?: emptyList()
            val medicationNameMap = meds.associateBy(
                keySelector = { it.medicationId },
                valueTransform = { it.name }
            )
            if (logs.isEmpty()) {
                item {
                    Text(
                        "No activity recorded yet.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 24.dp)
                    )
                }
            } else {
                items(items = logs.take(10), key = { it.logId }) { log ->
                    val isTaken = log.status == LogStatus.TAKEN.name
                    val statusColor = if (isTaken) StatusTaken else StatusMissed
                    val timeStr = SimpleDateFormat("d MMM  HH:mm", Locale.getDefault())
                        .format(Date(log.timestamp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 3.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            val medicationLabel = medicationNameMap[log.medicationId]
                                ?: log.medicationName.takeIf { it.isNotBlank() }
                                ?: "Medication ${log.medicationId}"
                            Text(
                                medicationLabel,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                timeStr,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(statusColor.copy(alpha = 0.12f))
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                log.status,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = statusColor,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun MedicationDocument.scheduleDisplayLabel(): String {
    val selectedTypes = selectedRoutineTypes()
    if (selectedTypes.isEmpty()) {
        if (routineType == RoutineType.CUSTOM.name) {
            val customLabels = customTimes()
                .sortedWith(compareBy<Pair<Int, Int>> { it.first }.thenBy { it.second })
                .map { (hour, minute) -> formatScheduleTime(hour, minute) }
            return customLabels.joinToString(", ").ifBlank { "Chosen time" }
        }
        return runCatching { RoutineType.valueOf(routineType).displayName }
            .getOrDefault(routineType.replaceFirstChar { it.uppercase() })
    }

    val labels = buildList {
        selectedTypes.forEach { type ->
            if (type == RoutineType.CUSTOM) {
                val customLabels = customTimes()
                    .sortedWith(compareBy<Pair<Int, Int>> { it.first }.thenBy { it.second })
                    .map { (hour, minute) -> formatScheduleTime(hour, minute) }
                if (customLabels.isEmpty()) {
                    add("Chosen time")
                } else {
                    addAll(customLabels)
                }
            } else {
                add(type.displayName)
            }
        }
    }

    return labels.joinToString(", ").ifBlank {
        routineType.replaceFirstChar { it.uppercase() }
    }
}

private fun MedicationDocument.selectedRoutineTypes(): List<RoutineType> {
    if (routineTypesJson.isBlank()) {
        return runCatching { listOf(RoutineType.valueOf(routineType)) }.getOrDefault(emptyList())
    }
    return runCatching {
        val arr = JSONArray(routineTypesJson)
        (0 until arr.length())
            .map { RoutineType.valueOf(arr.getString(it)) }
            .sortedBy { it.ordinal }
    }.getOrDefault(emptyList())
}

private fun MedicationDocument.customTimes(): List<Pair<Int, Int>> {
    if (customTimesJson.isBlank()) return emptyList()
    return customTimesJson.split(",").mapNotNull { token ->
        val parts = token.trim().split(":")
        if (parts.size != 2) return@mapNotNull null
        runCatching { parts[0].toInt() to parts[1].toInt() }.getOrNull()
    }
}

private fun formatScheduleTime(hour: Int, minute: Int): String {
    val calendar = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, minute)
    }
    return DateFormat.getTimeInstance(DateFormat.SHORT, Locale.getDefault()).format(calendar.time)
}
