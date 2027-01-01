package com.rajiya.ai.ui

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import com.rajiya.ai.data.GitHubVideoClient
import com.rajiya.ai.data.SecureKeyStore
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
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val tokenStore = remember { SecureKeyStore(ctx) }
    var videoStatus by remember { mutableStateOf<String?>(null) }
    var activeAgent by remember { mutableStateOf<String?>(null) }
    val sendWithAgent: () -> Unit = {
        val current = state.inputText.trim()
        if (current.isNotBlank() && activeAgent != null) {
            val prefix = when (activeAgent) {
                "youtube" -> "[এজেন্ট ১: ইউটিউব অ্যানালিস্ট হিসেবে উত্তর দাও] "
                "writer" -> "[এজেন্ট ২: গল্পকার/স্টোরি রাইটার হিসেবে উত্তর দাও] "
                "editor" -> "[এজেন্ট ৩: এডিটর (টাইটেল, ডেসক্রিপশন, হ্যাশট্যাগ ও থাম্বনেইল) হিসেবে উত্তর দাও] "
                "rosie" -> "[এজেন্ট ৪: রোজি (YouTube Unlisted, Facebook/PipraTube Public আপলোডার) হিসেবে উত্তর দাও] "
                else -> ""
            }
            if (prefix.isNotEmpty() && !current.startsWith("[এজেন্ট")) {
                onInputChange(prefix + current)
            }
        }
        onSend()
    }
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

        Spacer(Modifier.height(8.dp))

        // 4 Robotic AI Agents Grid (2x2)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AgentRobotCard(
                emoji = "📊",
                title = "ইউটিউব",
                role = "অ্যানালিস্ট এজেন্ট",
                accent = CyanGlow,
                selected = activeAgent == "youtube",
                modifier = Modifier.weight(1f),
                onClick = { activeAgent = if (activeAgent == "youtube") null else "youtube" }
            )
            AgentRobotCard(
                emoji = "✍️",
                title = "গল্পকার",
                role = "স্টোরি রাইটার এজেন্ট",
                accent = Color(0xFFB388FF),
                selected = activeAgent == "writer",
                modifier = Modifier.weight(1f),
                onClick = { activeAgent = if (activeAgent == "writer") null else "writer" }
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AgentRobotCard(
                emoji = "✂️",
                title = "এডিটর",
                role = "এডিটিং ও টাইটেল এজেন্ট",
                accent = BlueGlow,
                selected = activeAgent == "editor",
                modifier = Modifier.weight(1f),
                onClick = { activeAgent = if (activeAgent == "editor") null else "editor" }
            )
            AgentRobotCard(
                emoji = "🚀",
                title = "রোজি",
                role = "আপলোডার এজেন্ট",
                accent = OkGreen,
                selected = activeAgent == "rosie",
                modifier = Modifier.weight(1f),
                onClick = { activeAgent = if (activeAgent == "rosie") null else "rosie" }
            )
        }
        if (activeAgent != null) {
            val activeLabel = when (activeAgent) {
                "youtube" -> "📊 ইউটিউব অ্যানালিস্ট"
                "writer" -> "✍️ গল্পকার এজেন্ট"
                "editor" -> "✂️ এডিটর এজেন্ট"
                "rosie" -> "🚀 রোজি (আপলোডার)"
                else -> ""
            }
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(CyanGlow.copy(alpha = 0.14f))
                    .border(1.dp, CyanGlow.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "সক্রিয়: $activeLabel — সরাসরি কথা বলো বা লেখো",
                    color = SoftText,
                    fontSize = 11.sp
                )
                Text(
                    text = "✕",
                    color = CyanGlow,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { activeAgent = null }
                )
            }
        }

        // Dual Video Studio Bar (Free Slideshow MP4 Plan + Motion Video Prompts for Gemini/Veo/Kling)
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(CardNavy)
                    .border(1.dp, Color(0xFFFFB74D).copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                    .clickable {
                        val topic = state.inputText.trim().ifBlank { "একজন গরিব বাবার স্বপ্ন ও ছেলের সাফল্য" }
                        val ghToken = tokenStore.getGithubToken()
                        if (ghToken.isNotBlank()) {
                            videoStatus = "⏳ ক্লাউডে MP4 ভিডিও তৈরি শুরু হচ্ছে..."
                            scope.launch {
                                val res = GitHubVideoClient.triggerStoryVideo(ghToken, topic, "shorts")
                                videoStatus = res.getOrElse { it.message ?: "ত্রুটি হয়েছে" }
                            }
                        } else {
                            videoStatus = "ℹ️ সরাসরি MP4 বানাতে Settings-এ GitHub Token দাও (এখন স্ক্রিপ্ট প্ল্যান দিচ্ছি)।"
                            onInputChange(
                                "ফ্রি ৫ দৃশ্যের ছবি ও বাংলা ভয়েস গল্প ভিডিওর সম্পূর্ণ প্ল্যান দাও (প্রতি দৃশ্যে বাংলা ভয়েসওভার + ইংরেজি AI ছবি প্রম্পট + YouTube টাইটেল ও ডেসক্রিপশন): $topic"
                            )
                            onSend()
                        }
                    }
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Text("📸 ছবি+ভয়েস গল্প", color = Color(0xFFFFD54F), fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(CardNavy)
                    .border(1.dp, Color(0xFFFF4081).copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                    .clickable {
                        val topic = state.inputText.trim().ifBlank { "একটি আবেগঘন বাংলা নাটকের দৃশ্য" }
                        onInputChange(
                            "মানুষের মতো নড়াচড়া ও কথা বলার জন্য Gemini/Veo/Kling-এ কপি-পেস্ট করার উপযোগী ৫টি সিনেম্যাটিক AI ভিডিও প্রম্পট (ক্যামেরা অ্যাঙ্গেল, অ্যাকশন, লাইটিং ও বাংলা ডায়ালগসহ) লিখে দাও: $topic"
                        )
                        onSend()
                    }
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Text("🎬 মোশন ভিডিও প্রম্পট", color = Color(0xFFFF80AB), fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
        if (videoStatus != null) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = videoStatus.orEmpty(),
                color = OkGreen,
                fontSize = 11.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { videoStatus = null }
                    .padding(horizontal = 4.dp)
            )
        }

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
                onClick = sendWithAgent,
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


@Composable
private fun AgentRobotCard(
    emoji: String,
    title: String,
    role: String,
    accent: Color,
    selected: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) accent.copy(alpha = 0.22f) else CardNavy)
            .border(if (selected) 2.dp else 1.dp, accent.copy(alpha = if (selected) 1f else 0.55f), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.16f))
                .border(1.dp, accent.copy(alpha = 0.7f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(text = emoji, fontSize = 15.sp)
        }
        Spacer(Modifier.width(8.dp))
        Column {
            Text(
                text = title,
                color = SoftText,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
            Text(
                text = role,
                color = accent.copy(alpha = 0.9f),
                fontSize = 10.sp,
                maxLines = 1
            )
        }
    }
}
