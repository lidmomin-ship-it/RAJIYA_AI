package com.rajiya.ai.ui

import android.app.Application
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.rajiya.ai.agent.ActionExecutor
import com.rajiya.ai.agent.CommandParser
import com.rajiya.ai.agent.ParsedCommand
import com.rajiya.ai.agent.RajiyaAccessibilityService
import com.rajiya.ai.data.ChatMessage
import com.rajiya.ai.data.ConnectionState
import com.rajiya.ai.data.GeminiClient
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
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _state = MutableStateFlow(RajiyaUiState())
    val state: StateFlow<RajiyaUiState> = _state.asStateFlow()

    @Volatile private var continuousVoice = false

    private val voiceOut = VoiceOutputManager(app) { speaking ->
        _state.update { it.copy(isSpeaking = speaking) }
        if (!speaking) {
            continuousVoice = false
        }
    }

    private val voiceIn = VoiceInputManager(
        context = app,
        onReady = { _state.update { it.copy(isListening = true) } },
        onLevelChanged = { lvl -> _state.update { it.copy(micLevel = lvl) } },
        onResult = { text ->
            _state.update { it.copy(isListening = false, inputText = "") }
            submitUserMessage(text)
        },
        onError = { msg, retryable ->
            _state.update { it.copy(isListening = false) }
            continuousVoice = false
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

    private fun scheduleNextListen(delayMs: Long) { if (delayMs >= 0L) return
        mainHandler.removeCallbacksAndMessages(null)
        mainHandler.postDelayed({
            if (continuousVoice && !_state.value.isListening && !_state.value.isSpeaking && !_state.value.isThinking) {
                voiceIn.startListening(_state.value.voiceLanguage)
            }
        }, delayMs)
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
        if (continuousVoice || _state.value.isListening) {
            continuousVoice = false
            mainHandler.removeCallbacksAndMessages(null)
            voiceIn.stop()
            _state.update { it.copy(isListening = false) }
        } else {
            continuousVoice = true
            voiceOut.stop()
            voiceIn.startListening(_state.value.voiceLanguage)
        }
    }

    fun startListeningIfIdle() {
        continuousVoice = true
        if (!_state.value.isListening && !_state.value.isSpeaking) {
            voiceOut.stop()
            voiceIn.startListening(_state.value.voiceLanguage)
        }
    }

    fun stopSpeaking() {
        continuousVoice = false
        mainHandler.removeCallbacksAndMessages(null)
        voiceOut.stop()
    }

    fun toggleAutoSpeak() {
        _state.update { it.copy(autoSpeak = !it.autoSpeak) }
    }

    fun analyzeCameraPhoto(bitmap: Bitmap) {
        addMessage(Sender.USER, "📷 ছবিটি দেখো এবং সংক্ষেপে বলো")
        val currentKey = _state.value.apiKey
        val currentModel = _state.value.selectedModel
        _state.update { it.copy(isThinking = true) }
        viewModelScope.launch {
            val res = gemini.sendImageMessage(
                currentKey,
                currentModel,
                bitmap,
                "এই ছবিতে কী দেখা যাচ্ছে তা সহজ বাংলায় ২টি ছোট বাক্যে বর্ণনা করো।"
            )
            _state.update { it.copy(isThinking = false) }
            res.fold(
                onSuccess = { replyAndSpeak(it) },
                onFailure = { e -> addMessage(Sender.SYSTEM, e.message ?: "ছবি বিশ্লেষণ করতে পারিনি।") }
            )
        }
    }

    fun submitUserMessage(overrideText: String? = null) {
        val text = (overrideText ?: _state.value.inputText).trim()
        if (text.isBlank()) return

        _state.update { it.copy(inputText = "") }
        addMessage(Sender.USER, text)

        val low = text.lowercase()
        if (low == "থামো" || low == "চুপ করো" || low == "stop" || low == "বন্ধ করো") {
            continuousVoice = false
            mainHandler.removeCallbacksAndMessages(null)
            replyAndSpeak("ঠিক আছে, থেমে গেলাম।")
            return
        }

        if (handleAccessibilityCommand(text)) return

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

        askGeminiText(text)
    }

    private fun handleAccessibilityCommand(text: String): Boolean {
        val low = text.lowercase()
        val asksScreen = low.contains("স্ক্রিন") || low.contains("স্কিন") || low.contains("screen") ||
            low.contains("কী দেখা") || low.contains("কি দেখা") || low.contains("কী আছে") ||
            low.contains("কি আছে") || low.contains("পড়ে দাও") || low.contains("পড়ে দাও") ||
            low.contains("এটা কী") || low.contains("এটা কি") || low.contains("দেখ") || low.contains("ডিসপ্লে") || low.contains("display") || low.contains("পড়") || low.contains("পড়") || low.contains("লেখা") || low.contains("মেসেজ") || low.contains("সামনে") || low.contains("ভুল") || low.contains("সাজেশন") || low.contains("টিপস") || low.contains("পরামর্শ") || low.contains("চেক") || low.contains("থাম্বনেইল") || low.contains("টাইটেল") || low.contains("চ্যানেল") || low.contains("ভাইরাল") || low.contains("viral") || low.contains("ট্রেন্ড") || low.contains("trend") || low.contains("নাটক") || low.contains("এনালাইস") || low.contains("অ্যানালাইজ")
        val asksBack = low == "ব্যাক" || low.contains("পিছনে যাও") || low == "back"
        val asksHome = low.contains("হোমে যাও") || low == "go home"
        val asksDown = low.contains("নিচে স্ক্রল") || low.contains("scroll down")
        val asksUp = low.contains("উপরে স্ক্রল") || low.contains("scroll up")
        val asksClick = low.startsWith("ক্লিক ") || low.startsWith("ট্যাপ ") || low.startsWith("click ")

        if (!asksScreen && !asksBack && !asksHome && !asksDown && !asksUp && !asksClick) return false

        val acc = RajiyaAccessibilityService.instance
        if (acc == null) {
            replyAndSpeak("আগে Settings-এ গিয়ে 'স্ক্রিন দেখা (Accessibility)' অন করে দাও।")
            return true
        }
        if (acc.isBlockedApp()) {
            replyAndSpeak("নিরাপত্তার জন্য ব্যাংকিং, পেমেন্ট বা পাসওয়ার্ড স্ক্রিনে আমি কাজ করি না।")
            return true
        }

        when {
            asksBack -> { acc.goBack(); replyAndSpeak("পিছনে যাচ্ছি।") }
            asksHome -> { acc.goHome(); replyAndSpeak("হোম স্ক্রিনে যাচ্ছি।") }
            asksDown -> { acc.scrollForward(); replyAndSpeak("নিচে স্ক্রল করছি।") }
            asksUp -> { acc.scrollBackward(); replyAndSpeak("উপরে স্ক্রল করছি।") }
            asksClick -> {
                val target = text.substringAfter(" ").trim()
                val ok = acc.clickByText(target)
                replyAndSpeak(if (ok) "'$target'-এ ট্যাপ করেছি।" else "'$target' বাটনটি খুঁজে পাইনি।")
            }
            asksScreen -> {
                _state.update { it.copy(isThinking = true) }
                val screenText = acc.readVisibleScreenText()
                acc.captureScreenshot { bmp ->
                    viewModelScope.launch {
                        val res = if (bmp != null) {
                            gemini.sendImageMessage(
                                _state.value.apiKey,
                                _state.value.selectedModel,
                                bmp,
                                "এই ফোনের স্ক্রিনশটে কী আছে সম্পূর্ণ স্পষ্ট বাংলায় পড়ে শোনাও ও কোনো ভুল থাকলে তার সাজেশন দাও এবং ইউটিউব স্ক্রিন হলে কোন ভিডিও বা কোন ধরনের নাটক/কনটেন্ট ভাইরাল যাচ্ছে তার বিশ্লেষণ ও পরামর্শ দাও, কোনো লাইন বাদ দেবে না। ব্যবহারকারীর প্রশ্ন: $text"
                            )
                        } else {
                            gemini.sendMessage(
                                _state.value.apiKey,
                                _state.value.selectedModel,
                                emptyList(),
                                "স্ক্রিনের লেখা: $screenText\nপ্রশ্ন: $text (কোনো লাইন বাদ না দিয়ে সম্পূর্ণ লেখা স্পষ্ট বাংলায় পড়ে শোনাও এবং প্রয়োজন হলে সাজেশন দাও)"
                            )
                        }
                        _state.update { it.copy(isThinking = false) }
                        res.fold(
                            onSuccess = { replyAndSpeak(it) },
                            onFailure = { e -> addMessage(Sender.SYSTEM, e.message ?: "স্ক্রিন বুঝতে পারিনি।") }
                        )
                    }
                }
            }
        }
        return true
    }

    private fun askGeminiText(text: String) {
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
        if (_state.value.autoSpeak) voiceOut.speak(text, _state.value.apiKey)
        else if (continuousVoice) scheduleNextListen(500L)
    }

    private fun addMessage(sender: Sender, text: String) {
        _state.update { it.copy(messages = it.messages + ChatMessage(sender = sender, text = text)) }
    }

    override fun onCleared() {
        continuousVoice = false
        mainHandler.removeCallbacksAndMessages(null)
        voiceIn.stop()
        voiceOut.shutdown()
        super.onCleared()
    }
}
