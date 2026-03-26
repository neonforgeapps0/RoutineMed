package com.routinemed.app.ui.screens.linking

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.routinemed.app.ui.theme.LuminaNavy
import com.routinemed.app.ui.theme.LuminaYellow
import com.routinemed.app.ui.viewmodel.CaregiverViewModel
import com.routinemed.app.ui.viewmodel.InviteUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EnterInviteScreen(
    onLinked: () -> Unit,
    onNavigateBack: () -> Unit,
    viewModel: CaregiverViewModel = hiltViewModel()
) {
    val inviteState by viewModel.inviteState.collectAsStateWithLifecycle()
    var code by remember { mutableStateOf("") }

    LaunchedEffect(inviteState) {
        if (inviteState is InviteUiState.Linked) {
            viewModel.resetInviteState()
            onLinked()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.Default.ArrowBack, "Back", modifier = Modifier.size(28.dp))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = LuminaNavy)
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .padding(horizontal = 32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(Icons.Default.PersonAdd, null, tint = LuminaNavy, modifier = Modifier.size(64.dp))
            Spacer(Modifier.height(24.dp))
            Text(
                "ADD PATIENT",
                style = MaterialTheme.typography.displaySmall.copy(
                    color = LuminaNavy, fontWeight = FontWeight.Bold
                ),
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Enter the 6-digit invite code\nyour patient shared with you.",
                style     = MaterialTheme.typography.bodyLarge,
                color     = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(40.dp))

            OutlinedTextField(
                value         = code,
                onValueChange = { if (it.length <= 6) code = it.filter { c -> c.isDigit() } },
                label         = { Text("6-digit code") },
                modifier      = Modifier.fillMaxWidth().height(88.dp),
                textStyle     = MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = FontWeight.Bold, textAlign = TextAlign.Center
                ),
                singleLine    = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                shape         = RoundedCornerShape(14.dp),
                isError       = inviteState is InviteUiState.Error
            )

            if (inviteState is InviteUiState.Error) {
                Spacer(Modifier.height(8.dp))
                Text(
                    (inviteState as InviteUiState.Error).message,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            Spacer(Modifier.height(32.dp))

            if (inviteState is InviteUiState.Loading) {
                CircularProgressIndicator(color = LuminaNavy)
            } else {
                Button(
                    onClick  = { viewModel.enterInviteCode(code) },
                    enabled  = code.length == 6,
                    modifier = Modifier.fillMaxWidth().height(64.dp),
                    shape    = RoundedCornerShape(14.dp),
                    colors   = ButtonDefaults.buttonColors(containerColor = LuminaNavy, contentColor = LuminaYellow)
                ) {
                    Text("CONNECT PATIENT", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                }
            }
        }
    }
}
