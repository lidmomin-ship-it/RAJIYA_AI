package com.rajiya.ai.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rajiya.ai.agent.RajiyaAccessibilityService
import com.rajiya.ai.data.ConnectionState
import com.rajiya.ai.data.RajiyaUiState
import com.rajiya.ai.data.SecureKeyStore
import com.rajiya.ai.service.FloatingOrbService
import com.rajiya.ai.ui.theme.CardNavy
import com.rajiya.ai.ui.theme.CyanGlow
import com.rajiya.ai.ui.theme.DeepSpace
import com.rajiya.ai.ui.theme.ErrorRed
import com.rajiya.ai.ui.theme.MutedText
import com.rajiya.ai.ui.theme.OkGreen
import com.rajiya.ai.ui.theme.SoftText

@Composable
fun SettingsScreen(
    state: RajiyaUiState,
    onBack: () -> Unit,
    onSave: (String, String) -> Unit,
    onTest: (String, String) -> Unit,
    onToggleAutoSpeak: () -> Unit
) {
    val context = LocalContext.current
    val ctx = LocalContext.current
    val tokenStore = remember { SecureKeyStore(ctx) }
    var githubToken by remember { mutableStateOf(tokenStore.getGithubToken()) }
    var apiKey by remember(state.apiKey) { mutableStateOf(state.apiKey) }
    var model by remember(state.selectedModel) { mutableStateOf(state.selectedModel) }
    var showKey by remember { mutableStateOf(false) }
    var bubbleRunning by remember { mutableStateOf(FloatingOrbService.isRunning) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .background(DeepSpace)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = CyanGlow)
            }
            Text("RAJIYA AI Settings", color = SoftText, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }

        OutlinedTextField(
            value = apiKey,
            onValueChange = { apiKey = it },
            label = { Text("Gemini API Key") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                IconButton(onClick = { showKey = !showKey }) {
                    Icon(
                        imageVector = if (showKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                        contentDescription = "Toggle API key visibility",
                        tint = CyanGlow
                    )
                }
            },
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = CyanGlow,
                unfocusedBorderColor = SoftText.copy(alpha = 0.25f),
                focusedTextColor = SoftText,
                unfocusedTextColor = SoftText,
                focusedContainerColor = CardNavy,
                unfocusedContainerColor = CardNavy
            )
        )

        OutlinedTextField(
            value = model,
            onValueChange = { model = it },
            label = { Text("Gemini Model") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = CyanGlow,
                unfocusedBorderColor = SoftText.copy(alpha = 0.25f),
                focusedTextColor = SoftText,
                unfocusedTextColor = SoftText,
                focusedContainerColor = CardNavy,
                unfocusedContainerColor = CardNavy
            )
        )

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = { tokenStore.saveGithubToken(githubToken); onSave(apiKey, model) },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = CyanGlow, contentColor = DeepSpace)
            ) {
                Text("Save API Key", fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = { onTest(apiKey, model) },
                modifier = Modifier.weight(1f)
            ) {
                Text("Test Connection", color = CyanGlow)
            }
        }

        val (label, color) = when (val cs = state.connectionState) {
            ConnectionState.NotConfigured -> "স্ট্যাটাস: API Key দেওয়া হয়নি" to MutedText
            ConnectionState.Testing -> "স্ট্যাটাস: যাচাই করা হচ্ছে..." to CyanGlow
            ConnectionState.Connected -> "স্ট্যাটাস: সংযুক্ত (Connected)" to OkGreen
            is ConnectionState.Error -> "ত্রুটি: ${cs.message}" to ErrorRed
        }
        Text(label, color = color, fontSize = 14.sp)

        OutlinedButton(
            onClick = {
                val i = Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/app/apikey"))
                context.startActivity(i)
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("GET FREE API KEY", color = CyanGlow, fontWeight = FontWeight.Bold)
        }

        Spacer(Modifier.height(4.dp))

        OutlinedTextField(
            value = githubToken,
            onValueChange = { githubToken = it },
            label = { Text("GitHub Token (অ্যাপ থেকে MP4 ভিডিও বানাতে)", color = MutedText) },
            placeholder = { Text("ghp_...", color = MutedText) },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = SoftText,
                unfocusedTextColor = SoftText,
                focusedBorderColor = CyanGlow,
                unfocusedBorderColor = MutedText
            )
        )
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("উত্তর মুখে বলে শোনাও (TTS)", color = SoftText, fontSize = 15.sp)
            Switch(checked = state.autoSpeak, onCheckedChange = { onToggleAutoSpeak() })
        }

        // Floating Bubble Control
        Button(
            onClick = {
                if (!Settings.canDrawOverlays(context)) {
                    val intent = Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:${context.packageName}")
                    )
                    context.startActivity(intent)
                } else {
                    val svc = Intent(context, FloatingOrbService::class.java)
                    if (bubbleRunning) {
                        context.stopService(svc)
                        bubbleRunning = false
                    } else {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            context.startForegroundService(svc)
                        } else {
                            context.startService(svc)
                        }
                        bubbleRunning = true
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (bubbleRunning) ErrorRed else CyanGlow,
                contentColor = DeepSpace
            )
        ) {
            Text(
                if (bubbleRunning) "ভাসমান ছবি বন্ধ করো" else "ভাসমান ছবি চালু করো (Floating Bubble)",
                fontWeight = FontWeight.Bold
            )
        }

        // Accessibility Screen Reader Control
        val accOn = RajiyaAccessibilityService.isEnabled()
        OutlinedButton(
            onClick = {
                context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                if (accOn) "স্ক্রিন দেখা চালু আছে (Accessibility ON)" else "স্ক্রিন দেখা চালু করো (Accessibility)",
                color = if (accOn) OkGreen else CyanGlow,
                fontWeight = FontWeight.Bold
            )
        }

        Text(
            "সতর্কতা: API Key ফোনে EncryptedSharedPreferences দিয়ে এনক্রিপ্টেড থাকে। bKash, Nagad, ব্যাংকিং বা পাসওয়ার্ড স্ক্রিনে RAJIYA AI কাজ করে না।",
            color = MutedText,
            fontSize = 12.sp,
            lineHeight = 18.sp
        )
    }
}
