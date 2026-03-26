package com.routinemed.app.ui.screens.caregiver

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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.platform.LocalLifecycleOwner
import com.routinemed.app.data.models.LogStatus
import com.routinemed.app.data.remote.models.LogDocument
import com.routinemed.app.ui.theme.LuminaNavy
import com.routinemed.app.ui.theme.LuminaYellow
import com.routinemed.app.ui.theme.NavyHeaderGradient
import com.routinemed.app.ui.theme.StatusMissed
import com.routinemed.app.ui.theme.StatusTaken
import com.routinemed.app.ui.viewmodel.CaregiverViewModel
import com.routinemed.app.ui.viewmodel.PatientSummary

@Composable
fun CaregiverDashboardScreen(
    onNavigateToPatient: (String) -> Unit,
    onNavigateToAddPatient: () -> Unit,
    viewModel: CaregiverViewModel = hiltViewModel()
) {
    val patients by viewModel.linkedPatients.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(Unit) {
        viewModel.loadLinkedPatients()
        while (true) {
            delay(4_000)
            viewModel.refreshLinkedPatients()
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshLinkedPatients()
                patients.forEach { patient ->
                    viewModel.refreshPatientCountOnly(patient.user.userId)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            FloatingActionButton(
                onClick        = onNavigateToAddPatient,
                modifier       = Modifier.size(68.dp),
                containerColor = LuminaNavy
            ) {
                Icon(Icons.Default.Add, "Add Patient", tint = LuminaYellow, modifier = Modifier.size(32.dp))
            }
        }
    ) { padding ->
        LazyColumn(
            modifier       = Modifier.fillMaxSize().padding(padding),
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
                    Text(
                        "Dashboard",
                        style = MaterialTheme.typography.headlineLarge.copy(
                            color = LuminaYellow, fontWeight = FontWeight.Bold
                        )
                    )
                    Text(
                        "Monitoring ${patients.size} patient${if (patients.size != 1) "s" else ""}",
                        style = MaterialTheme.typography.bodyLarge.copy(color = Color.White.copy(alpha = 0.75f))
                    )
                }
            }

            if (patients.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.Person, null, modifier = Modifier.size(72.dp), tint = LuminaNavy.copy(alpha = 0.2f))
                            Spacer(Modifier.height(16.dp))
                            Text("No patients yet", style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold))
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "Tap + to add a patient using\ntheir invite code.",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                items(items = patients, key = { it.user.userId }) { patient ->
                    PatientCard(patient = patient, onClick = { onNavigateToPatient(patient.user.userId) })
                }
            }
        }
    }
}

@Composable
private fun PatientCard(patient: PatientSummary, onClick: () -> Unit) {
    val recentLog = patient.recentLogs.firstOrNull()
    val lastStatus = recentLog?.status
    val statusColor = when (lastStatus) {
        LogStatus.TAKEN.name  -> StatusTaken
        LogStatus.MISSED.name -> StatusMissed
        else                  -> MaterialTheme.colorScheme.surfaceVariant
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .clickable { onClick() }
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(LuminaNavy),
            contentAlignment = Alignment.Center
        ) {
            val patientInitial = patient.user.displayName.trim().firstOrNull()?.uppercase()
            if (patientInitial != null) {
                Text(
                    patientInitial,
                    style = MaterialTheme.typography.titleLarge.copy(
                        color = LuminaYellow,
                        fontWeight = FontWeight.Bold
                    )
                )
            } else {
                Icon(
                    imageVector = Icons.Default.Person,
                    contentDescription = null,
                    tint = LuminaYellow,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(patient.user.displayName, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
            Text(
                "${patient.medicationCount} medication${if (patient.medicationCount != 1) "s" else ""}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (lastStatus != null) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(statusColor.copy(alpha = 0.12f))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(lastStatus, style = MaterialTheme.typography.labelSmall.copy(color = statusColor, fontWeight = FontWeight.Bold))
            }
            Spacer(Modifier.width(8.dp))
        }
        Icon(Icons.Default.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
    }
}
