package com.routinemed.app.ui.screens.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.PeopleAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.routinemed.app.ui.theme.LuminaNavy
import com.routinemed.app.ui.theme.LuminaYellow
import com.routinemed.app.ui.theme.NavyHeaderGradient
import com.routinemed.app.ui.viewmodel.AuthUiState
import com.routinemed.app.ui.viewmodel.AuthViewModel

private enum class RoleOption(val title: String, val subtitle: String, val icon: ImageVector, val roles: List<String>) {
    PATIENT(
        title = "I take medication",
        subtitle = "Track your own medications\nand get reminders",
        icon = Icons.Default.Medication,
        roles = listOf("PATIENT")
    ),
    CAREGIVER(
        title = "I care for someone",
        subtitle = "Monitor a loved one's\nmedication adherence",
        icon = Icons.Default.PeopleAlt,
        roles = listOf("CAREGIVER")
    ),
    BOTH(
        title = "Both",
        subtitle = "I take medication and also\ncare for someone else",
        icon = Icons.Default.FavoriteBorder,
        roles = listOf("PATIENT", "CAREGIVER")
    )
}

@Composable
fun RoleSelectionScreen(
    onRoleSelected: () -> Unit,
    viewModel: AuthViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var selected by remember { mutableStateOf<RoleOption?>(null) }

    LaunchedEffect(state) {
        if (state is AuthUiState.Success && !(state as AuthUiState.Success).needsRoleSelection) {
            onRoleSelected()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NavyHeaderGradient)
            .padding(horizontal = 32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            "How will you\nuse RoutineMed?",
            style     = MaterialTheme.typography.headlineLarge.copy(
                color = LuminaYellow, fontWeight = FontWeight.Bold
            ),
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "You can switch modes later in Settings.",
            style     = MaterialTheme.typography.bodyMedium.copy(color = Color.White.copy(alpha = 0.65f)),
            textAlign = TextAlign.Center
        )

        Spacer(Modifier.height(40.dp))

        RoleOption.entries.forEach { option ->
            RoleCard(
                option   = option,
                isSelected = selected == option,
                onClick  = { selected = option }
            )
            Spacer(Modifier.height(12.dp))
        }

        Spacer(Modifier.height(32.dp))

        Button(
            onClick  = { selected?.let { viewModel.saveRoles(it.roles) } },
            enabled  = selected != null,
            modifier = Modifier.fillMaxWidth().height(64.dp),
            shape    = RoundedCornerShape(14.dp),
            colors   = ButtonDefaults.buttonColors(containerColor = LuminaYellow, contentColor = LuminaNavy)
        ) {
            Text("CONTINUE  →", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
        }
    }
}

@Composable
private fun RoleCard(option: RoleOption, isSelected: Boolean, onClick: () -> Unit) {
    val bg     = if (isSelected) LuminaYellow.copy(alpha = 0.15f) else Color.White.copy(alpha = 0.06f)
    val border = if (isSelected) LuminaYellow else Color.White.copy(alpha = 0.2f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .border(1.5.dp, border, RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .padding(20.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(if (isSelected) LuminaYellow else Color.White.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                option.icon, null,
                tint = if (isSelected) LuminaNavy else Color.White,
                modifier = Modifier.size(28.dp)
            )
        }
        Column(modifier = Modifier.padding(start = 16.dp)) {
            Text(
                option.title,
                style = MaterialTheme.typography.titleMedium.copy(
                    color = if (isSelected) LuminaYellow else Color.White,
                    fontWeight = FontWeight.Bold
                )
            )
            Text(
                option.subtitle,
                style = MaterialTheme.typography.bodySmall.copy(color = Color.White.copy(alpha = 0.65f))
            )
        }
    }
}
