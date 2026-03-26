package com.routinemed.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.routinemed.app.ui.theme.LuminaNavy
import com.routinemed.app.ui.theme.LuminaYellow
import com.routinemed.app.ui.theme.StatusMissed

@Composable
fun MissedDoseAlertScreen(
    medicationName: String,
    onLogAsTaken:   () -> Unit,
    onAcknowledge:  () -> Unit,
    onNavigateBack: () -> Unit
) {
    Column(
        modifier            = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Spacer(Modifier.height(48.dp))

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            // RoutineMed branding
            Text(
                "RoutineMed",
                style = MaterialTheme.typography.titleLarge.copy(color = LuminaNavy, fontWeight = FontWeight.Bold)
            )
            Spacer(Modifier.height(32.dp))

            // Warning icon
            Icon(
                imageVector        = Icons.Default.Warning,
                contentDescription = null,
                modifier           = Modifier.size(96.dp),
                tint               = LuminaYellow
            )
            Spacer(Modifier.height(24.dp))

            // All-caps alert heading
            Text(
                text      = "MISSED DOSE",
                style     = MaterialTheme.typography.displayMedium.copy(
                    color      = LuminaNavy,
                    fontWeight = FontWeight.Bold
                ),
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text      = "You missed your $medicationName",
                style     = MaterialTheme.typography.bodyLarge,
                color     = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }

        // Action buttons
        Column(modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick  = onLogAsTaken,
                modifier = Modifier.fillMaxWidth().height(64.dp),
                shape    = RoundedCornerShape(14.dp),
                colors   = ButtonDefaults.buttonColors(containerColor = LuminaYellow, contentColor = LuminaNavy)
            ) {
                Text("LOG AS TAKEN", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
            }
            Spacer(Modifier.height(12.dp))
            Button(
                onClick  = onAcknowledge,
                modifier = Modifier.fillMaxWidth().height(64.dp),
                shape    = RoundedCornerShape(14.dp),
                colors   = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor   = MaterialTheme.colorScheme.onSurface
                )
            ) {
                Text("ACKNOWLEDGE", style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(12.dp))
            OutlinedButton(
                onClick  = onNavigateBack,
                modifier = Modifier.fillMaxWidth().height(64.dp),
                shape    = RoundedCornerShape(14.dp)
            ) {
                Text(
                    "CALL CAREGIVER",
                    style = MaterialTheme.typography.titleMedium.copy(color = StatusMissed, fontWeight = FontWeight.Bold)
                )
            }
        }
    }
}
