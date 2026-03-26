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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.Warning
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.routinemed.app.ui.theme.LuminaNavy
import com.routinemed.app.ui.theme.LuminaYellow
import com.routinemed.app.ui.theme.StatusMissed

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LowStockAlertScreen(
    medicationName: String,
    onSetupRefill:  () -> Unit,
    onNavigateBack: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title           = {},
                navigationIcon  = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.Default.ArrowBack, "Go back", modifier = Modifier.size(32.dp))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = LuminaNavy)
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Column(
            modifier            = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 32.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(16.dp))

                // Pill icon with LOW STOCK badge
                Box(contentAlignment = Alignment.BottomEnd) {
                    Box(
                        modifier          = Modifier
                            .size(100.dp)
                            .clip(CircleShape)
                            .background(LuminaYellow),
                        contentAlignment  = Alignment.Center
                    ) {
                        Icon(Icons.Default.Medication, null, modifier = Modifier.size(56.dp), tint = LuminaNavy)
                    }
                    Box(
                        modifier         = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(StatusMissed)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text("LOW STOCK", style = MaterialTheme.typography.labelMedium.copy(color = Color.White, fontWeight = FontWeight.Bold))
                    }
                }

                Spacer(Modifier.height(28.dp))
                Text(
                    "ORDER MORE PILLS",
                    style     = MaterialTheme.typography.displayMedium.copy(color = LuminaNavy, fontWeight = FontWeight.Bold),
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    "You only have a few $medicationName pills left.",
                    style     = MaterialTheme.typography.bodyLarge,
                    color     = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(24.dp))

                // Info card
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(LuminaNavy)
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Warning, null, tint = LuminaYellow, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(12.dp))
                    Text(
                        "Running out of medication can interrupt your routine and affect your health.",
                        style = MaterialTheme.typography.bodyMedium.copy(color = Color.White)
                    )
                }
            }

            Column(modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick  = onSetupRefill,
                    modifier = Modifier.fillMaxWidth().height(64.dp),
                    shape    = RoundedCornerShape(14.dp),
                    colors   = ButtonDefaults.buttonColors(containerColor = LuminaYellow, contentColor = LuminaNavy)
                ) {
                    Text("MARK AS ORDERED  ✓", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                }
                Spacer(Modifier.height(12.dp))
                OutlinedButton(
                    onClick  = onNavigateBack,
                    modifier = Modifier.fillMaxWidth().height(64.dp),
                    shape    = RoundedCornerShape(14.dp)
                ) {
                    Text("REMIND ME LATER", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}
