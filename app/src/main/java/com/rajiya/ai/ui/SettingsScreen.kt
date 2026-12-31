package com.rajiya.ai.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize; import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.rajiya.ai.data.ConnectionState
import com.rajiya.ai.data.RajiyaUiState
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
    var apiKey by remember(state.apiKey) { mutableStateOf(state.apiKey) }
    var model by remember(state.selectedModel) { mutableStateOf(state.selectedModel) }
    var showKey by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize().systemBarsPadding()
            .background(DeepSpace)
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
                        if (showKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                        contentDescription = "Toggle key",
                        tint = CyanGlow
                    )
                }
            },
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = CyanGlow,
                unfocusedBorderColor = MutedText.copy(alpha = 0.4f),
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
                unfocusedBorderColor = MutedText.copy(alpha = 0.4f),
                focusedTextColor = SoftText,
                unfocusedTextColor = SoftText,
                focusedContainerColor = CardNavy,
                unfocusedContainerColor = CardNavy
            )
        )

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = { onSave(apiKey, model) },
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

        // Connection Status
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

        Spacer(Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("উত্তর মুখে বলে শোনাও (TTS)", color = SoftText, fontSize = 15.sp)
            Switch(checked = state.autoSpeak, onCheckedChange = { onToggleAutoSpeak() })
        }

        Text(
            "সতর্কতা: API Key ফোনে EncryptedSharedPreferences দিয়ে এনক্রিপ্টেড থাকে। কোনো কোডে হার্ডকোড করা নেই।",
            color = MutedText,
            fontSize = 12.sp,
            lineHeight = 18.sp
        )
    }
}
