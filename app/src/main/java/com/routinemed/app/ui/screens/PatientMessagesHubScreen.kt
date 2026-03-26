package com.routinemed.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Message
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import com.routinemed.app.ui.theme.LuminaNavy
import com.routinemed.app.ui.theme.LuminaYellow
import com.routinemed.app.ui.theme.NavyHeaderGradient
import com.routinemed.app.ui.viewmodel.LinkedPersonUiModel
import com.routinemed.app.ui.viewmodel.PatientCommunicationViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PatientMessagesHubScreen(
    onNavigateBack: () -> Unit,
    onOpenConversation: (String) -> Unit,
    viewModel: PatientCommunicationViewModel = hiltViewModel()
) {
    val caregivers by viewModel.linkedCaregivers.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.loadLinkedCaregivers()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Caregiver messages", color = LuminaYellow, fontWeight = FontWeight.Bold) },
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
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(NavyHeaderGradient)
                        .padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 24.dp)
                ) {
                    Text(
                        "Messages",
                        style = MaterialTheme.typography.headlineLarge.copy(
                            color = LuminaYellow,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    Text(
                        "Read messages from the people helping you.",
                        style = MaterialTheme.typography.bodyLarge.copy(color = Color.White.copy(alpha = 0.75f))
                    )
                }
            }

            if (caregivers.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                Icons.Default.Message,
                                null,
                                tint = LuminaNavy.copy(alpha = 0.2f),
                                modifier = Modifier.size(72.dp)
                            )
                            Spacer(Modifier.height(16.dp))
                            Text(
                                "No caregiver messages yet",
                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "When a caregiver sends you a message, it will appear here.",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(caregivers, key = { it.userId }) { caregiver ->
                    CaregiverConversationCard(caregiver = caregiver, onOpenConversation = onOpenConversation)
                }
            }
        }
    }
}

@Composable
private fun CaregiverConversationCard(
    caregiver: LinkedPersonUiModel,
    onOpenConversation: (String) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .clickable { onOpenConversation(caregiver.userId) }
            .padding(16.dp)
    ) {
        Column {
            Text(
                caregiver.displayName,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
            Text(
                "Open conversation",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
