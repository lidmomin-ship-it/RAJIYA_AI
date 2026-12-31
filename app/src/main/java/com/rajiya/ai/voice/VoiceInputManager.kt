package com.rajiya.ai.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

class VoiceInputManager(
    context: Context,
    private val onReady: () -> Unit,
    private val onLevelChanged: (Float) -> Unit,
    private val onResult: (String) -> Unit,
    private val onError: (String) -> Unit,
    private val onStopped: () -> Unit
) {
    private val appContext = context.applicationContext
    private var recognizer: SpeechRecognizer? = null

    fun startListening(languageTag: String = "bn-BD") {
        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            onError("এই ফোনে স্পিচ রিকগনিশন চালু নেই।")
            return
        }
        stop()
        recognizer = SpeechRecognizer.createSpeechRecognizer(appContext).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) = onReady()
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {
                    val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                    onLevelChanged(normalized)
                }
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {
                    onLevelChanged(0f)
                }
                override fun onError(error: Int) {
                    onLevelChanged(0f)
                    onStopped()
                    val msg = when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH -> "কথা বোঝা যায়নি, আবার বলো।"
                        SpeechRecognizer.ERROR_AUDIO -> "মাইক্রোফোনে সমস্যা হয়েছে।"
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "মাইক্রোফোনের অনুমতি (Allow) দাও।"
                        SpeechRecognizer.ERROR_NETWORK -> "ইন্টারনেট সংযোগ চেক করো।"
                        else -> "ভয়েস ইনপুট বন্ধ হয়েছে।"
                    }
                    onError(msg)
                }
                override fun onResults(results: Bundle?) {
                    onLevelChanged(0f)
                    onStopped()
                    val text = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        .orEmpty()
                    if (text.isNotBlank()) onResult(text)
                }
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, languageTag)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            }
            startListening(intent)
        }
    }

    fun stop() {
        recognizer?.run {
            try { stopListening() } catch (_: Exception) {}
            try { destroy() } catch (_: Exception) {}
        }
        recognizer = null
        onLevelChanged(0f)
    }
}
