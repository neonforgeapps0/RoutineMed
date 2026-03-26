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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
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
import com.routinemed.app.ui.theme.NavyHeaderGradient
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DoseSuccessScreen(
    medicationName: String,
    streak:         Int,
    onReturnHome:   () -> Unit,
    onViewHistory:  () -> Unit
) {
    val timeLogged = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date())

    Column(
        modifier            = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Spacer(Modifier.height(32.dp))

        // Big yellow checkmark
        Box(contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .size(140.dp)
                    .clip(CircleShape)
                    .background(LuminaYellow)
            )
            // Decorative offset square (per design)
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(LuminaNavy.copy(alpha = 0.15f))
                    .align(Alignment.BottomEnd)
            )
            Icon(
                imageVector        = Icons.Default.Check,
                contentDescription = null,
                modifier           = Modifier.size(80.dp),
                tint               = LuminaNavy
            )
        }

        // Main message
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text      = "GREAT JOB!",
                style     = MaterialTheme.typography.displayMedium.copy(
                    color      = LuminaNavy,
                    fontWeight = FontWeight.Bold
                ),
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text      = "$medicationName logged at $timeLogged",
                style     = MaterialTheme.typography.bodyLarge,
                color     = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            // Streak gamification card
            if (streak > 0) {
                Spacer(Modifier.height(24.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(NavyHeaderGradient)
                        .padding(20.dp),
                    verticalAlignment     = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Text(
                        text  = "🔥",
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            "$streak Day Streak!",
                            style = MaterialTheme.typography.titleLarge.copy(
                                color      = LuminaYellow,
                                fontWeight = FontWeight.Bold
                            )
                        )
                        Text(
                            "Keep it up, you're on a roll!",
                            style = MaterialTheme.typography.bodyLarge.copy(color = Color.White.copy(alpha = 0.75f))
                        )
                    }
                }
            }
        }

        // Action buttons
        Column(modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick  = onReturnHome,
                modifier = Modifier.fillMaxWidth().height(60.dp),
                shape    = RoundedCornerShape(14.dp),
                colors   = ButtonDefaults.buttonColors(containerColor = LuminaNavy, contentColor = LuminaYellow),
            ) {
                Text("RETURN HOME", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
            }
            Spacer(Modifier.height(12.dp))
            OutlinedButton(
                onClick  = onViewHistory,
                modifier = Modifier.fillMaxWidth().height(60.dp),
                shape    = RoundedCornerShape(14.dp)
            ) {
                Text("VIEW HISTORY", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}
