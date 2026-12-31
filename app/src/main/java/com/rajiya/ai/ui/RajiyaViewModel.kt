package com.rajiya.ai.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.rajiya.ai.agent.ActionExecutor
import com.rajiya.ai.agent.CommandParser
import com.rajiya.ai.agent.ParsedCommand
import com.rajiya.ai.data.ChatMessage
import com.rajiya.ai.data.ConnectionState
import com.rajiya.ai.data.GeminiClient
import com.rajiya.ai.data.PendingAction
import com.rajiya.ai.data.RajiyaUiState
import com.rajiya.ai.data.SecureKeyStore
import com.rajiya.ai.data.Sender
import com.rajiya.ai.voice.VoiceInputManager
import com.rajiya.ai.voice.VoiceOutputManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class RajiyaViewModel(app: Application) : AndroidViewModel(app) {

    private val keyStore = SecureKeyStore(app)
    private val gemini = GeminiClient()
    private val executor = ActionExecutor(app)

    private val _state = MutableStateFlow(RajiyaUiState())
    val state: StateFlow<RajiyaUiState> = _state.asStateFlow()

    private val voiceOut = VoiceOutputManager(app) { speaking ->
        _state.update { it.copy(isSpeaking = speaking) }
    }

    private val voiceIn = VoiceInputManager(
        context = app,
        onReady = { _state.update { it.copy(isListening = true) } },
        onLevelChanged = { lvl -> _state.update { it.copy(micLevel = lvl) } },
        onResult = { text ->
            _state.update { it.copy(isListening = false, inputText = "") }
            submitUserMessage(text)
        },
        onError = { msg ->
            _state.update { it.copy(isListening = false) }
            addMessage(Sender.SYSTEM, msg)
        },
        onStopped = { _state.update { it.copy(isListening = false, micLevel = 0f) } }
    )

    init {
        val savedKey = keyStore.getApiKey()
        val savedModel = keyStore.getModel()
        _state.update {
            it.copy(
                apiKey = savedKey,
                selectedModel = savedModel,
                connectionState = if (savedKey.isBlank()) ConnectionState.NotConfigured else ConnectionState.Connected
            )
        }
    }

    fun onInputChanged(text: String) {
        _state.update { it.copy(inputText = text) }
    }

    fun saveSettings(apiKey: String, model: String) {
        val cleanKey = apiKey.trim()
        val cleanModel = model.trim().ifBlank { SecureKeyStore.DEFAULT_MODEL }
        keyStore.saveApiKey(cleanKey)
        keyStore.saveModel(cleanModel)
        _state.update {
            it.copy(
                apiKey = cleanKey,
                selectedModel = cleanModel,
                connectionState = if (cleanKey.isBlank()) ConnectionState.NotConfigured else ConnectionState.Connected
            )
        }
    }

    fun testApiConnection(apiKey: String, model: String) {
        _state.update { it.copy(connectionState = ConnectionState.Testing) }
        viewModelScope.launch {
            val result = gemini.testConnection(apiKey.trim(), model.trim())
            _state.update {
                it.copy(
                    connectionState = result.fold(
                        onSuccess = { ConnectionState.Connected },
                        onFailure = { e -> ConnectionState.Error(e.message ?: "সংযোগ ব্যর্থ") }
                    )
                )
            }
        }
    }

    fun toggleListening() {
        if (_state.value.isListening) {
            voiceIn.stop()
            _state.update { it.copy(isListening = false) }
        } else {
            voiceOut.stop()
            voiceIn.startListening(_state.value.voiceLanguage)
        }
    }

    fun stopSpeaking() = voiceOut.stop()

    fun toggleAutoSpeak() {
        _state.update { it.copy(autoSpeak = !it.autoSpeak) }
    }

    fun submitUserMessage(overrideText: String? = null) {
        val text = (overrideText ?: _state.value.inputText).trim()
        if (text.isBlank()) return

        _state.update { it.copy(inputText = "") }
        addMessage(Sender.USER, text)

        val parsed = CommandParser.parse(text)
        if (parsed !is ParsedCommand.AskGemini) {
            when (val res = executor.execute(parsed)) {
                is ActionExecutor.ExecResult.Done -> replyAndSpeak(res.replyBn)
                is ActionExecutor.ExecResult.NeedsConfirmation -> {
                    _state.update { it.copy(pendingAction = res.action) }
                }
                is ActionExecutor.ExecResult.Unsupported -> replyAndSpeak(res.replyBn)
            }
            return
        }

        val currentKey = _state.value.apiKey
        val currentModel = _state.value.selectedModel
        val history = _state.value.messages

        _state.update { it.copy(isThinking = true) }
        viewModelScope.launch {
            val result = gemini.sendMessage(currentKey, currentModel, history, text)
            _state.update { it.copy(isThinking = false) }
            result.fold(
                onSuccess = { reply -> replyAndSpeak(reply) },
                onFailure = { err ->
                    addMessage(Sender.SYSTEM, err.message ?: "উত্তর আনতে সমস্যা হয়েছে।")
                }
            )
        }
    }

    fun confirmPendingAction() {
        val action = _state.value.pendingAction ?: return
        _state.update { it.copy(pendingAction = null) }
        val msg = executor.confirmAndRun(action)
        replyAndSpeak(msg)
    }

    fun cancelPendingAction() {
        _state.update { it.copy(pendingAction = null) }
        addMessage(Sender.SYSTEM, "কাজটি বাতিল করা হয়েছে।")
    }

    fun clearHistory() {
        _state.update {
            it.copy(
                messages = listOf(
                    ChatMessage(sender = Sender.AI, text = "নতুন চ্যাট শুরু হলো! বলো, কী সাহায্য লাগবে?")
                )
            )
        }
    }

    private fun replyAndSpeak(text: String) {
        addMessage(Sender.AI, text)
        if (_state.value.autoSpeak) voiceOut.speak(text)
    }

    private fun addMessage(sender: Sender, text: String) {
        _state.update { it.copy(messages = it.messages + ChatMessage(sender = sender, text = text)) }
    }

    override fun onCleared() {
        voiceIn.stop()
        voiceOut.shutdown()
        super.onCleared()
    }
}
