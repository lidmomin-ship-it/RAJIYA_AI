package com.rajiya.ai.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Base64
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class VoiceOutputManager(
    context: Context,
    private val onSpeakingChanged: (Boolean) -> Unit
) : TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = TextToSpeech(context.applicationContext, this)
    private var ready = false
    private val mainHandler = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor()
    private val playbackId = AtomicInteger(0)
    @Volatile private var activeTrack: AudioTrack? = null

    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    private val ttsModels = listOf(
        "gemini-2.5-flash-preview-tts",
        "gemini-3.8-flash-lite-tts"
    )
    private val femaleVoiceName = "Aoede"

    override fun onInit(status: Int) {
        ready = status == TextToSpeech.SUCCESS
        if (ready) {
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) = notifySpeaking(true)
                override fun onDone(utteranceId: String?) = notifySpeaking(false)
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) = notifySpeaking(false)
            })
        }
    }

    fun speak(text: String, apiKey: String = "") {
        val clean = text.trim()
        if (clean.isBlank()) return
        val myId = playbackId.incrementAndGet()
        stopAudioOnly()

        if (apiKey.isNotBlank()) {
            executor.execute {
                val pcm = fetchGeminiFemaleVoice(clean, apiKey)
                if (myId != playbackId.get()) return@execute
                if (pcm != null && pcm.size > 100) {
                    playPcm24k(pcm, myId)
                } else {
                    mainHandler.post {
                        if (myId == playbackId.get()) speakLocalFallback(clean)
                    }
                }
            }
        } else {
            speakLocalFallback(clean)
        }
    }

    private fun fetchGeminiFemaleVoice(text: String, apiKey: String): ByteArray? {
        val payload = JSONObject().apply {
            put("contents", JSONArray().put(JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", text)))
            }))
            put("generationConfig", JSONObject().apply {
                put("responseModalities", JSONArray().put("AUDIO"))
                put("speechConfig", JSONObject().apply {
                    put("voiceConfig", JSONObject().apply {
                        put("prebuiltVoiceConfig", JSONObject().apply {
                            put("voiceName", femaleVoiceName)
                        })
                    })
                })
            })
        }

        val bodyStr = payload.toString()
        for (model in ttsModels) {
            try {
                val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey"
                val req = Request.Builder()
                    .url(url)
                    .post(bodyStr.toRequestBody(jsonType))
                    .build()
                http.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use
                    val raw = resp.body?.string().orEmpty()
                    val root = JSONObject(raw)
                    val b64 = root.optJSONArray("candidates")
                        ?.optJSONObject(0)
                        ?.optJSONObject("content")
                        ?.optJSONArray("parts")
                        ?.optJSONObject(0)
                        ?.optJSONObject("inlineData")
                        ?.optString("data")
                        .orEmpty()
                    if (b64.isNotBlank()) {
                        val bytes = Base64.decode(b64, Base64.DEFAULT)
                        // Strip 44-byte WAV header if server returned RIFF/WAVE
                        return if (bytes.size > 44 &&
                            bytes[0] == 'R'.code.toByte() &&
                            bytes[1] == 'I'.code.toByte() &&
                            bytes[2] == 'F'.code.toByte() &&
                            bytes[3] == 'F'.code.toByte()
                        ) {
                            bytes.copyOfRange(44, bytes.size)
                        } else {
                            bytes
                        }
                    }
                }
            } catch (_: Exception) {
                // Try next model or fallback
            }
        }
        return null
    }

    private fun playPcm24k(pcm: ByteArray, myId: Int) {
        try {
            val sampleRate = 24000
            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            val bufSize = maxOf(minBuf, pcm.size)
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(sampleRate)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(bufSize)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            activeTrack = track
            notifySpeaking(true)
            track.play()
            var offset = 0
            val chunk = 4096
            while (offset < pcm.size && myId == playbackId.get()) {
                val len = minOf(chunk, pcm.size - offset)
                val written = track.write(pcm, offset, len)
                if (written <= 0) break
                offset += written
            }
            if (myId == playbackId.get()) {
                val durationMs = (pcm.size.toLong() * 1000L) / (sampleRate * 2L)
                Thread.sleep(minOf(durationMs + 600L, 300000L))
            }
            try {
                track.stop()
                track.release()
            } catch (_: Exception) {}
            if (activeTrack === track) activeTrack = null
        } catch (_: Exception) {
            // Ignore audio playback errors safely
        } finally {
            if (myId == playbackId.get()) notifySpeaking(false)
        }
    }

    private fun speakLocalFallback(text: String) {
        if (!ready || text.isBlank()) return
        val hasBangla = text.any { it in '\u0980'..'\u09FF' }
        val locale = if (hasBangla) Locale("bn", "BD") else Locale.US
        tts?.language = locale
        tts?.setSpeechRate(0.98f)
        tts?.setPitch(1.18f)
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, UUID.randomUUID().toString())
    }

    private fun stopAudioOnly() {
        tts?.stop()
        activeTrack?.let { t ->
            try {
                t.pause()
                t.flush()
                t.stop()
                t.release()
            } catch (_: Exception) {}
        }
        activeTrack = null
    }

    private fun notifySpeaking(speaking: Boolean) {
        mainHandler.post { onSpeakingChanged(speaking) }
    }

    fun stop() {
        playbackId.incrementAndGet()
        stopAudioOnly()
        notifySpeaking(false)
    }

    fun shutdown() {
        playbackId.incrementAndGet()
        stopAudioOnly()
        tts?.shutdown()
        tts = null
        executor.shutdownNow()
    }
}
