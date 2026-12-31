package com.rajiya.ai.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rajiya.ai.data.ConnectionState
import com.rajiya.ai.data.RajiyaUiState
import com.rajiya.ai.data.Sender
import com.rajiya.ai.ui.components.AiOrb
import com.rajiya.ai.ui.components.VoiceWaveform
import com.rajiya.ai.ui.theme.BlueGlow
import com.rajiya.ai.ui.theme.CardNavy
import com.rajiya.ai.ui.theme.CyanGlow
import com.rajiya.ai.ui.theme.DeepSpace
import com.rajiya.ai.ui.theme.ErrorRed
import com.rajiya.ai.ui.theme.MutedText
import com.rajiya.ai.ui.theme.OkGreen
import com.rajiya.ai.ui.theme.SoftText

@Composable
fun HomeScreen(
    state: RajiyaUiState,
    onInputChange: (String) -> Unit,
    onSend: () -> Unit,
    onCameraClick: () -> Unit,
    onMicClick: () -> Unit,
    onStopSpeak: () -> Unit,
    onOpenSettings: () -> Unit,
    onClearChat: () -> Unit,
    onConfirmAction: () -> Unit,
    onCancelAction: () -> Unit
) {
    val listState = rememberLazyListState()
    LaunchedEffect(state.messages.size) {
        if (state.messages.isNotEmpty()) listState.animateScrollToItem(state.messages.lastIndex)
    }

    val statusText = when {
        state.isListening -> "শুনছি..."
        state.isThinking -> "ভাবছি..."
        state.isSpeaking -> "বলছি..."
        state.connectionState is ConnectionState.Connected -> "সংযুক্ত"
        state.connectionState is ConnectionState.Error -> "ত্রুটি"
        else -> "API কি দিন"
    }
    val statusColor = when {
        state.isListening || state.connectionState is ConnectionState.Connected -> OkGreen
        state.connectionState is ConnectionState.Error -> ErrorRed
        else -> CyanGlow
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .imePadding()
            .background(DeepSpace)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Top Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text("RAJIYA AI", color = SoftText, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(statusColor)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(statusText, color = MutedText, fontSize = 12.sp)
                }
            }
            Row {
                IconButton(onClick = onClearChat) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = "Clear", tint = MutedText)
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Default.Settings, contentDescription = "Settings", tint = CyanGlow)
                }
            }
        }

        // Animated Avatar Orb + Waveform
        AiOrb(
            isListening = state.isListening,
            isSpeaking = state.isSpeaking,
            isThinking = state.isThinking,
            micLevel = state.micLevel
        )
        VoiceWaveform(
            active = state.isListening || state.isSpeaking,
            micLevel = state.micLevel
        )

        Spacer(Modifier.height(10.dp))

        // Chat Messages
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(state.messages, key = { it.id }) { msg ->
                val isUser = msg.sender == Sender.USER
                val bg = when (msg.sender) {
                    Sender.USER -> BlueGlow.copy(alpha = 0.28f)
                    Sender.AI -> CardNavy
                    Sender.SYSTEM -> ErrorRed.copy(alpha = 0.16f)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(bg)
                            .border(
                                width = 1.dp,
                                color = if (isUser) CyanGlow.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.08f),
                                shape = RoundedCornerShape(16.dp)
                            )
                            .padding(horizontal = 12.dp, vertical = 9.dp)
                    ) {
                        Text(msg.text, color = SoftText, fontSize = 15.sp, lineHeight = 21.sp)
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Bottom Input Bar + Camera + Mic + Send
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedTextField(
                value = state.inputText,
                onValueChange = onInputChange,
                placeholder = { Text("বাংলায় বলো বা লেখো...", color = MutedText, fontSize = 13.sp) },
                modifier = Modifier.weight(1f),
                singleLine = true,
                shape = RoundedCornerShape(24.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = CyanGlow,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.16f),
                    focusedTextColor = SoftText,
                    unfocusedTextColor = SoftText,
                    focusedContainerColor = CardNavy,
                    unfocusedContainerColor = CardNavy
                )
            )
            IconButton(
                onClick = onCameraClick,
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(CardNavy)
                    .border(1.dp, CyanGlow.copy(alpha = 0.4f), CircleShape)
            ) {
                Icon(Icons.Default.CameraAlt, contentDescription = "Camera", tint = CyanGlow)
            }
            IconButton(
                onClick = if (state.isSpeaking) onStopSpeak else onMicClick,
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(if (state.isListening) ErrorRed else CyanGlow)
            ) {
                Icon(
                    imageVector = if (state.isListening || state.isSpeaking) Icons.Default.Stop else Icons.Default.Mic,
                    contentDescription = "Microphone",
                    tint = DeepSpace
                )
            }
            IconButton(
                onClick = onSend,
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(BlueGlow)
            ) {
                Icon(Icons.Default.Send, contentDescription = "Send", tint = Color.White)
            }
        }
    }

    state.pendingAction?.let { pending ->
        AlertDialog(
            onDismissRequest = onCancelAction,
            containerColor = CardNavy,
            title = { Text("অনুমতি নিশ্চিত করো", color = SoftText) },
            text = { Text(pending.descriptionBn, color = MutedText) },
            confirmButton = {
                TextButton(onClick = onConfirmAction) {
                    Text("হ্যাঁ, করো", color = CyanGlow)
                }
            },
            dismissButton = {
                TextButton(onClick = onCancelAction) {
                    Text("না", color = ErrorRed)
                }
            }
        )
    }
}
