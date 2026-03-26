package com.routinemed.app.ui.screens.caregiver

import android.app.TimePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.routinemed.app.data.models.RoutineType
import com.routinemed.app.ui.theme.LuminaNavy
import com.routinemed.app.ui.theme.LuminaYellow
import com.routinemed.app.ui.viewmodel.CaregiverMedicationEditorViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CaregiverMedicationEditorScreen(
    onNavigateBack: () -> Unit,
    viewModel: CaregiverMedicationEditorViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    var showDeleteDialog by remember { mutableStateOf(false) }

    LaunchedEffect(viewModel.shouldClose) {
        if (viewModel.shouldClose) {
            onNavigateBack()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (viewModel.existingMedicationName.isBlank()) "Add Medication" else "Edit Medication",
                        color = LuminaYellow
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = LuminaYellow)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = LuminaNavy)
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        if (!viewModel.isLoaded) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = LuminaNavy)
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(20.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                "These changes sync to the patient's reminders.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedTextField(
                value = viewModel.medicationName,
                onValueChange = { viewModel.medicationName = it },
                label = { Text("Medication name") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            OutlinedTextField(
                value = viewModel.dose,
                onValueChange = { viewModel.dose = it },
                label = { Text("Dose") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            OutlinedTextField(
                value = viewModel.notes,
                onValueChange = { viewModel.notes = it },
                label = { Text("Notes") },
                modifier = Modifier.fillMaxWidth(),
                minLines = 3
            )

            Text(
                "When should it be taken?",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )

            RoutineType.entries.forEach { routineType ->
                val isSelected = routineType in viewModel.selectedRoutines
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (isSelected) LuminaNavy else MaterialTheme.colorScheme.surface)
                        .clickable { viewModel.toggleRoutine(routineType) }
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            routineType.displayName,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (isSelected) LuminaYellow else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            if (routineType == RoutineType.CUSTOM) "Choose your own reminder times."
                            else "Uses the patient's saved ${routineType.displayName.lowercase()} time.",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isSelected) LuminaYellow.copy(alpha = 0.75f) else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (isSelected) {
                        Icon(Icons.Default.Check, contentDescription = null, tint = LuminaYellow)
                    }
                }

                if (routineType == RoutineType.CUSTOM && isSelected) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        viewModel.customTimesList().forEachIndexed { index, (hour, minute) ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Schedule, contentDescription = null, tint = LuminaNavy)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "%02d:%02d".format(hour, minute),
                                    modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold)
                                )
                                IconButton(onClick = { viewModel.removeCustomTime(index) }) {
                                    Icon(Icons.Default.Close, contentDescription = "Remove time")
                                }
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                val defaultHour = viewModel.customTimesList().lastOrNull()?.first ?: 9
                                val defaultMinute = viewModel.customTimesList().lastOrNull()?.second ?: 0
                                TimePickerDialog(
                                    context,
                                    { _, hour, minute -> viewModel.addCustomTime(hour, minute) },
                                    defaultHour,
                                    defaultMinute,
                                    true
                                ).show()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Add custom time")
                        }
                    }
                }
            }

            viewModel.errorMessage?.let { message ->
                Text(
                    message,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Button(
                onClick = { viewModel.save() },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                enabled = !viewModel.isLoading && viewModel.canSave(),
                colors = ButtonDefaults.buttonColors(containerColor = LuminaNavy, contentColor = LuminaYellow)
            ) {
                if (viewModel.isLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), color = LuminaYellow)
                } else {
                    Text("Save changes")
                }
            }

            if (viewModel.existingMedicationName.isNotBlank()) {
                OutlinedButton(
                    onClick = { showDeleteDialog = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Delete medication")
                }
            }
        }
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Delete this medication?") },
            text = { Text("This will remove it from the patient's reminders on all connected devices.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        viewModel.deleteMedication()
                    }
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
