package com.rajiya.ai.voice

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale
import java.util.UUID

class VoiceOutputManager(
    context: Context,
    private val onSpeakingChanged: (Boolean) -> Unit
) : TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = TextToSpeech(context.applicationContext, this)
    private var ready = false

    override fun onInit(status: Int) {
        ready = status == TextToSpeech.SUCCESS
        if (ready) {
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) = onSpeakingChanged(true)
                override fun onDone(utteranceId: String?) = onSpeakingChanged(false)
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) = onSpeakingChanged(false)
            })
        }
    }

    fun speak(text: String) {
        if (!ready || text.isBlank()) return
        val hasBangla = text.any { it in '\u0980'..'\u09FF' }
        val locale = if (hasBangla) Locale("bn", "BD") else Locale.US
        val voices = tts?.voices?.filter { it.locale.language == locale.language }.orEmpty()
        val femaleVoice = voices.firstOrNull {
            val n = it.name.lowercase()
            (n.contains("female") || n.contains("ban") || n.contains("bna") || n.contains("bnc") || n.contains("bnd")) &&
                !n.contains("bgb") && !n.contains("bnb")
        } ?: voices.firstOrNull {
            val n = it.name.lowercase()
            !n.contains("male") && !n.contains("bgb") && !n.contains("bnb")
        }
        if (femaleVoice != null) tts?.voice = femaleVoice else tts?.language = locale
        tts?.setSpeechRate(0.98f)
        tts?.setPitch(1.15f)
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, UUID.randomUUID().toString())
    }

    fun stop() {
        tts?.stop()
        onSpeakingChanged(false)
    }

    fun shutdown() {
        tts?.stop()
        tts?.shutdown()
        tts = null
    }
}
