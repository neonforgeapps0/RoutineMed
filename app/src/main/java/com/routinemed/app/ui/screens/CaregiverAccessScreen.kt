package com.routinemed.app.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Key
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.routinemed.app.data.remote.models.CaregiverPermission
import com.routinemed.app.ui.theme.LuminaNavy
import com.routinemed.app.ui.theme.LuminaYellow
import com.routinemed.app.ui.viewmodel.CaregiverAccessViewModel
import com.routinemed.app.ui.viewmodel.LinkedCaregiverUiModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CaregiverAccessScreen(
    onNavigateBack: () -> Unit,
    onNavigateToConnect: () -> Unit,
    viewModel: CaregiverAccessViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var editingCaregiver by remember { mutableStateOf<LinkedCaregiverUiModel?>(null) }
    var removingCaregiver by remember { mutableStateOf<LinkedCaregiverUiModel?>(null) }

    LaunchedEffect(uiState.message) {
        uiState.message?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearMessage()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Caregiver Support", color = LuminaYellow) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = LuminaYellow)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = LuminaNavy)
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            when {
                uiState.isLoading && uiState.linkedCaregivers.isEmpty() -> {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center), color = LuminaNavy)
                }

                uiState.linkedCaregivers.isEmpty() -> {
                    Column(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        ConnectCaregiverCard(onNavigateToConnect = onNavigateToConnect)
                        EmptyStateCard(
                            title = "No caregivers linked yet",
                            description = "When you connect a caregiver, they will appear here so you can manage their access."
                        )
                    }
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp)
                    ) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                ConnectCaregiverCard(onNavigateToConnect = onNavigateToConnect)
                                Text(
                                    "Choose how much support each caregiver can provide.",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        item {
                            Spacer(Modifier.height(4.dp))
                        }
                        items(uiState.linkedCaregivers, key = { it.userId }) { caregiver ->
                            CaregiverCard(
                                caregiver = caregiver,
                                onChangePermission = { editingCaregiver = caregiver },
                                onRemove = { removingCaregiver = caregiver }
                            )
                        }
                    }
                }
            }
        }
    }

    editingCaregiver?.let { caregiver ->
        PermissionPickerDialog(
            caregiver = caregiver,
            onDismiss = { editingCaregiver = null },
            onSelect = {
                editingCaregiver = null
                viewModel.updatePermission(caregiver.userId, it)
            }
        )
    }

    removingCaregiver?.let { caregiver ->
        AlertDialog(
            onDismissRequest = { removingCaregiver = null },
            title = { Text("Remove caregiver access?") },
            text = {
                Text("This will stop ${caregiver.displayName} from seeing your medication schedule, history, and alerts until you invite them again.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        removingCaregiver = null
                        viewModel.removeCaregiver(caregiver.userId)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text("Remove access")
                }
            },
            dismissButton = {
                TextButton(onClick = { removingCaregiver = null }) {
                    Text("Keep access")
                }
            }
        )
    }
}

@Composable
private fun ConnectCaregiverCard(
    onNavigateToConnect: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp))
            .padding(20.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.Default.Key,
            contentDescription = null,
            tint = LuminaNavy,
            modifier = Modifier.size(28.dp)
        )
        Spacer(Modifier.size(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                "Connect a caregiver",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
            Text(
                "Generate a 6-digit code to invite someone you trust.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Button(
            onClick = onNavigateToConnect,
            colors = ButtonDefaults.buttonColors(
                containerColor = LuminaNavy,
                contentColor = LuminaYellow
            )
        ) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.size(6.dp))
            Text("Invite")
        }
    }
}

@Composable
private fun CaregiverCard(
    caregiver: LinkedCaregiverUiModel,
    onChangePermission: () -> Unit,
    onRemove: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp))
            .padding(20.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Group, contentDescription = null, tint = LuminaNavy, modifier = Modifier.size(28.dp))
            Spacer(Modifier.size(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(caregiver.displayName, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                Text(
                    "Linked caregiver",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            "Current access: ${caregiver.permission.label}",
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
            color = LuminaNavy
        )
        Spacer(Modifier.height(4.dp))
        Text(
            caregiver.permission.description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(
                onClick = onChangePermission,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = LuminaNavy, contentColor = LuminaYellow)
            ) {
                Text("Change access")
            }
            OutlinedButton(
                onClick = onRemove,
                modifier = Modifier.weight(1f)
            ) {
                Text("Remove")
            }
        }
    }
}

@Composable
private fun PermissionPickerDialog(
    caregiver: LinkedCaregiverUiModel,
    onDismiss: () -> Unit,
    onSelect: (CaregiverPermission) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Choose access level") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Select the support level for ${caregiver.displayName}.")
                CaregiverPermission.entries.forEach { permission ->
                    Button(
                        onClick = { onSelect(permission) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (permission == caregiver.permission) LuminaNavy else MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = if (permission == caregiver.permission) LuminaYellow else MaterialTheme.colorScheme.onSurface
                        )
                    ) {
                        Column(horizontalAlignment = Alignment.Start, modifier = Modifier.fillMaxWidth()) {
                            Text(permission.label, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                            Text(permission.description, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}

@Composable
private fun EmptyStateCard(title: String, description: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp))
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
        Spacer(Modifier.height(8.dp))
        Text(description, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
