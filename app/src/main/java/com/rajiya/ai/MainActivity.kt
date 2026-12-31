package com.rajiya.ai

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.rajiya.ai.ui.HomeScreen
import com.rajiya.ai.ui.RajiyaViewModel
import com.rajiya.ai.ui.SettingsScreen
import com.rajiya.ai.ui.theme.RajiyaTheme

class MainActivity : ComponentActivity() {

    private val viewModel: RajiyaViewModel by viewModels()

    private val micPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) viewModel.toggleListening()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            RajiyaTheme {
                val state by viewModel.state.collectAsState()
                var showSettings by remember { mutableStateOf(false) }

                if (showSettings) {
                    SettingsScreen(
                        state = state,
                        onBack = { showSettings = false },
                        onSave = viewModel::saveSettings,
                        onTest = viewModel::testApiConnection,
                        onToggleAutoSpeak = viewModel::toggleAutoSpeak
                    )
                } else {
                    HomeScreen(
                        state = state,
                        onInputChange = viewModel::onInputChanged,
                        onSend = { viewModel.submitUserMessage() },
                        onMicClick = {
                            val ok = ContextCompat.checkSelfPermission(
                                this, Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (ok) viewModel.toggleListening()
                            else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        },
                        onStopSpeak = viewModel::stopSpeaking,
                        onOpenSettings = { showSettings = true },
                        onClearChat = viewModel::clearHistory,
                        onConfirmAction = viewModel::confirmPendingAction,
                        onCancelAction = viewModel::cancelPendingAction
                    )
                }
            }
        }
    }
}
