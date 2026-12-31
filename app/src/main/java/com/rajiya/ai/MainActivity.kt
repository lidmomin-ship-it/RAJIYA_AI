package com.rajiya.ai

import android.Manifest
import android.content.Intent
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
import com.rajiya.ai.service.FloatingOrbService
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

    private val cameraPreviewLauncher = registerForActivityResult(
        ActivityResultContracts.TakePicturePreview()
    ) { bitmap ->
        if (bitmap != null) viewModel.analyzeCameraPhoto(bitmap)
    }

    private val cameraPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) cameraPreviewLauncher.launch(null)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleStartVoiceIntent(intent)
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
                        onCameraClick = {
                            val ok = ContextCompat.checkSelfPermission(
                                this, Manifest.permission.CAMERA
                            ) == PackageManager.PERMISSION_GRANTED
                            if (ok) cameraPreviewLauncher.launch(null)
                            else cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                        },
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

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleStartVoiceIntent(intent)
    }

    private fun handleStartVoiceIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(FloatingOrbService.EXTRA_START_VOICE, false) == true) {
            intent.removeExtra(FloatingOrbService.EXTRA_START_VOICE)
            val ok = ContextCompat.checkSelfPermission(
                this, Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (ok) viewModel.startListeningIfIdle()
            else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
}
