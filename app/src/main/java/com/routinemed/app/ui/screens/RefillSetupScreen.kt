package com.routinemed.app.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.routinemed.app.ui.theme.LuminaNavy
import com.routinemed.app.ui.theme.LuminaYellow
import com.routinemed.app.ui.theme.NavyHeaderGradient

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RefillSetupScreen(
    medicationName: String,
    onNavigateBack: () -> Unit,
    onRefillSaved: () -> Unit = onNavigateBack
) {
    var totalQuantity by remember { mutableStateOf("") }
    var alertWhenLow  by remember { mutableStateOf("7") }
    val qty = totalQuantity.toIntOrNull()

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
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 24.dp)
        ) {
            Text(
                "SET UP REFILL",
                style = MaterialTheme.typography.displaySmall.copy(color = LuminaNavy, fontWeight = FontWeight.Bold)
            )
            Spacer(Modifier.height(4.dp))
            Text(
                medicationName,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(32.dp))

            // Total quantity
            Text("Total Quantity", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
            Spacer(Modifier.height(4.dp))
            Text(
                "How many pills are in your current supply?",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value         = totalQuantity,
                onValueChange = { totalQuantity = it.filter { c -> c.isDigit() } },
                label         = { Text("Number of pills") },
                placeholder   = { Text("e.g. 30") },
                modifier      = Modifier.fillMaxWidth().height(72.dp),
                textStyle     = MaterialTheme.typography.titleLarge,
                singleLine    = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                shape         = RoundedCornerShape(12.dp)
            )

            Spacer(Modifier.height(24.dp))

            // Alert when low
            Text("Alert When Low", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
            Spacer(Modifier.height(4.dp))
            Text(
                "Get notified when you have this many pills left.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value         = alertWhenLow,
                onValueChange = { alertWhenLow = it.filter { c -> c.isDigit() } },
                label         = { Text("Pills remaining") },
                modifier      = Modifier.fillMaxWidth().height(72.dp),
                textStyle     = MaterialTheme.typography.titleLarge,
                singleLine    = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                shape         = RoundedCornerShape(12.dp)
            )

            // Supply estimate card
            if (qty != null && qty > 0) {
                Spacer(Modifier.height(24.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(NavyHeaderGradient)
                        .padding(20.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "ESTIMATED SUPPLY",
                            style = MaterialTheme.typography.labelMedium.copy(color = LuminaYellow, fontWeight = FontWeight.Bold)
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "$qty days",
                            style = MaterialTheme.typography.headlineMedium.copy(color = Color.White, fontWeight = FontWeight.Bold)
                        )
                    }
                    Text(
                        if (qty >= 30) "${qty / 30} month${if (qty >= 60) "s" else ""}" else "$qty days left",
                        style = MaterialTheme.typography.bodyLarge.copy(color = Color.White.copy(alpha = 0.7f))
                    )
                }
            }

            Spacer(Modifier.height(40.dp))

            Button(
                onClick  = onRefillSaved,
                modifier = Modifier.fillMaxWidth().height(64.dp),
                shape    = RoundedCornerShape(14.dp),
                colors   = ButtonDefaults.buttonColors(containerColor = LuminaNavy, contentColor = LuminaYellow)
            ) {
                Text(
                    "SAVE REFILL SETTINGS  ✓",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
            }
        }
    }
}
