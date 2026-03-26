package com.routinemed.app.ui.screens.caregiver

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.routinemed.app.data.remote.AuthService
import com.routinemed.app.ui.theme.LuminaNavy
import com.routinemed.app.ui.theme.LuminaYellow
import com.routinemed.app.ui.viewmodel.CaregiverViewModel
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

private val QUICK_REPLIES = listOf(
    "How are you feeling today?",
    "Did you take your morning medication?",
    "Remember to take your medication!",
    "Call me when you get a chance.",
    "I'll check in with you later."
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CaregiverMessagingScreen(
    patientId: String,
    currentUserId: String,
    onNavigateBack: () -> Unit,
    viewModel: CaregiverViewModel = hiltViewModel()
) {
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    var text by remember { mutableStateOf("") }
    var highlightedMessageId by remember(patientId) { mutableStateOf<String?>(null) }

    LaunchedEffect(patientId) { viewModel.observeMessages(patientId) }
    LaunchedEffect(patientId, messages.lastOrNull()?.messageId) {
        if (messages.isNotEmpty()) {
            listState.scrollToItem(messages.lastIndex)
            highlightedMessageId = messages.last().messageId
            delay(3500)
            if (highlightedMessageId == messages.last().messageId) {
                highlightedMessageId = null
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Message", color = LuminaYellow, fontWeight = FontWeight.Bold) },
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
        ) {
            // Messages list
            LazyColumn(
                state          = listState,
                modifier       = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(items = messages, key = { it.messageId }) { msg ->
                    val isMe = msg.senderId == currentUserId
                    val bubbleColor by animateColorAsState(
                        targetValue = when {
                            msg.messageId == highlightedMessageId && isMe -> LuminaNavy.copy(alpha = 0.88f)
                            msg.messageId == highlightedMessageId -> LuminaYellow.copy(alpha = 0.45f)
                            isMe -> LuminaNavy
                            else -> MaterialTheme.colorScheme.surface
                        },
                        animationSpec = tween(durationMillis = 500),
                        label = "caregiverMessageHighlight"
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = if (isMe) Arrangement.End else Arrangement.Start
                    ) {
                        Column(horizontalAlignment = if (isMe) Alignment.End else Alignment.Start) {
                            Box(
                                modifier = Modifier
                                    .widthIn(max = 280.dp)
                                    .clip(RoundedCornerShape(
                                        topStart = 16.dp, topEnd = 16.dp,
                                        bottomStart = if (isMe) 16.dp else 4.dp,
                                        bottomEnd   = if (isMe) 4.dp  else 16.dp
                                    ))
                                    .background(bubbleColor)
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    msg.text,
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        color = if (isMe) Color.White else MaterialTheme.colorScheme.onSurface
                                    )
                                )
                            }
                            Text(
                                SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(msg.timestamp)),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            // Quick-reply chips
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(QUICK_REPLIES) { reply ->
                    SuggestionChip(
                        onClick = { text = reply },
                        label   = { Text(reply, style = MaterialTheme.typography.labelMedium) },
                        colors  = SuggestionChipDefaults.suggestionChipColors(
                            containerColor = LuminaNavy.copy(alpha = 0.08f)
                        )
                    )
                }
            }

            // Input row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value         = text,
                    onValueChange = { text = it },
                    modifier      = Modifier.weight(1f),
                    placeholder   = { Text("Type a message…") },
                    shape         = RoundedCornerShape(24.dp),
                    maxLines      = 4
                )
                Spacer(Modifier.width(8.dp))
                IconButton(
                    onClick  = {
                        if (text.isNotBlank()) {
                            viewModel.sendMessage(patientId, text.trim())
                            text = ""
                        }
                    },
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(LuminaNavy)
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, "Send", tint = LuminaYellow, modifier = Modifier.size(24.dp))
                }
            }
        }
    }
}
